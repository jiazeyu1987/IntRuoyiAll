package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import cn.iocoder.yudao.module.infra.framework.runtimecontrol.config.RuntimeControlProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Main-app coordinator for a test-only Spug release. It never invokes local release scripts. */
@Service
public class SpugTestReleaseCoordinator {
    private static final Duration UNKNOWN_REQUEST_WINDOW = Duration.ofMinutes(2);
    private static final Pattern COMMIT = Pattern.compile("[0-9a-fA-F]{40}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern TAG = Pattern.compile("\\d{4}(-\\d{2}){5}");
    private final RuntimeControlProperties properties;
    private final SpugTestReleaseStore store;
    private final SpugTestReleaseClient client;
    private final ReleaseWorkflowLease lease;
    private final ReleaseWorkflowService legacyWorkflows;
    private final Map<String, List<ReleaseWorkflowLease.Handle>> heldLeases = new ConcurrentHashMap<>();

    @Autowired
    public SpugTestReleaseCoordinator(RuntimeControlProperties properties, SpugTestReleaseStore store,
                                      SpugTestReleaseClient client, ReleaseWorkflowService legacyWorkflows) {
        this(properties, store, client, new ReleaseWorkflowLease(properties), legacyWorkflows);
    }

    public SpugTestReleaseCoordinator(RuntimeControlProperties properties, SpugTestReleaseStore store,
                                      SpugTestReleaseClient client) {
        this(properties, store, client, new ReleaseWorkflowLease(properties), new ReleaseWorkflowService(properties));
    }

    SpugTestReleaseCoordinator(RuntimeControlProperties properties, SpugTestReleaseStore store,
                               SpugTestReleaseClient client, ReleaseWorkflowLease lease) {
        this(properties, store, client, lease, new ReleaseWorkflowService(properties));
    }

    SpugTestReleaseCoordinator(RuntimeControlProperties properties, SpugTestReleaseStore store,
                               SpugTestReleaseClient client, ReleaseWorkflowLease lease,
                               ReleaseWorkflowService legacyWorkflows) {
        this.properties = properties;
        this.store = store;
        this.client = client;
        this.lease = lease;
        this.legacyWorkflows = legacyWorkflows;
    }

    public SpugTestReleaseRecord start(String requestedBy, String sourceSelectionId,
                                       String reason, boolean impactConfirmed) {
        return start(requestedBy, sourceSelectionId,
                properties.getReleaseWorkflow().getApprovedApplicationCommit(), reason, impactConfirmed);
    }

    // Serialize dispatch with recovery while the first HTTP response is in flight.
    public synchronized SpugTestReleaseRecord start(String requestedBy, String sourceSelectionId,
                                                    String expectedSourceCommit, String reason, boolean impactConfirmed) {
        RuntimeControlProperties.SpugTestRelease spug = properties.getSpugTestRelease();
        spug.validate();
        RuntimeControlProperties.ReleaseWorkflow approved = properties.getReleaseWorkflow();
        approved.validateApprovedApplicationSource();
        if (!approved.getApprovedSourceSelectionId().equals(sourceSelectionId)) {
            throw new IllegalArgumentException("SPUG_TEST_RELEASE_SOURCE_NOT_APPROVED");
        }
        if (!impactConfirmed) throw new IllegalArgumentException("SPUG_TEST_RELEASE_IMPACT_CONFIRMATION_REQUIRED");
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new IllegalArgumentException("SPUG_TEST_RELEASE_REASON_INVALID");
        }
        String applicationCommit = approved.getApprovedApplicationCommit().toLowerCase();
        if (!applicationCommit.equals(approved.getApprovedFrontendCommit().toLowerCase())) {
            throw new IllegalStateException("SPUG_TEST_RELEASE_SOURCE_COMMITS_MUST_MATCH");
        }
        requireCommit(applicationCommit);
        if (expectedSourceCommit == null || !applicationCommit.equalsIgnoreCase(expectedSourceCommit.trim())) {
            throw new IllegalStateException("SPUG_TEST_RELEASE_APPROVED_COMMIT_CHANGED");
        }
        Map<String, Object> identity = assertIdentity();
        requireExecutorCapabilities(identity, true);
        List<ReleaseWorkflowLease.Handle> handles = acquireForWorkflow("new-intent");
        SpugTestReleaseRecord record;
        try {
            store.assertNoActive();
            assertNoLegacyWorkflowExecution();
            record = store.create(safeActor(requestedBy), reason.trim(),
                    sourceSelectionId, applicationCommit, requiredText(identity, "contractVersion"));
            heldLeases.put(record.getWorkflowId(), handles);
        } catch (RuntimeException ex) {
            closeLeases(handles);
            throw ex;
        }
        Map<String, Object> payload = basePayload(record, record.getBuildRequestId());
        payload.put("commit", applicationCommit);
        payload.put("synchronizeApprovedSource", true);
        payload.put("prepareTest", true);
        Map<String, Object> accepted;
        try {
            accepted = client.submit("build-release", payload);
        } catch (RuntimeException ex) {
            return store.update(record.getWorkflowId(), record.getVersion(), current -> {
                current.setErrorCode("SPUG_BUILD_RESPONSE_UNKNOWN");
                current.setFailedStage("BUILD_SUBMITTING");
            });
        }
        try { return acceptBuildSubmission(record, accepted, false); }
        catch (RuntimeException ex) { return unknown(record, "BUILD_SUBMITTING", "SPUG_BUILD_RESPONSE_UNKNOWN"); }
    }

    /** Reconciliation is invoked only by the background scheduler, never by read APIs. */
    public List<SpugTestReleaseRecord> reconcileActive() {
        return store.list().stream().filter(record -> !record.getState().terminal())
                .map(record -> reconcile(record.getWorkflowId())).toList();
    }

    public synchronized SpugTestReleaseRecord reconcile(String workflowId) {
        SpugTestReleaseRecord initial = store.require(workflowId);
        if (initial.getState().terminal()) return initial;
        ensureLeaseHeld(initial);
        try { requireExecutorCapabilities(assertIdentity(), false); }
        catch (RuntimeException ex) {
            return switch (initial.getState()) {
                case BUILD_SUBMITTING -> unknown(initial, "BUILD_SUBMITTING", "SPUG_EXECUTOR_STATUS_UNKNOWN");
                case TEST_PUBLISH_SUBMITTING -> unknown(initial, "TEST_PUBLISH_SUBMITTING", "SPUG_EXECUTOR_STATUS_UNKNOWN");
                case BUILD_RUNNING -> readUnavailable(initial, "BUILD", "SPUG_EXECUTOR_STATUS_UNKNOWN");
                case TEST_PUBLISH_RUNNING -> readUnavailable(initial, "TEST_PUBLISH", "SPUG_EXECUTOR_STATUS_UNKNOWN");
                default -> initial;
            };
        }
        SpugTestReleaseRecord record = store.require(workflowId);
        SpugTestReleaseRecord result = switch (record.getState()) {
            case BUILD_SUBMITTING -> reconcileBuildSubmission(record);
            case BUILD_RUNNING -> reconcileBuildJob(record);
            case TEST_PUBLISH_SUBMITTING -> reconcilePublishSubmission(record);
            case TEST_PUBLISH_RUNNING -> reconcilePublishJob(record);
            case RECOVERY_REQUIRED -> reconcileRecovery(record);
            default -> record;
        };
        if (result.getState().terminal()) releaseLease(result.getWorkflowId());
        return result;
    }

    public List<SpugTestReleaseRecord> list() { return store.list(); }

    public SpugTestReleaseRecord get(String workflowId) { return store.require(workflowId); }

    private SpugTestReleaseRecord reconcileBuildSubmission(SpugTestReleaseRecord record) {
        Map<String, Object> job;
        try { job = client.findByRequestId(record.getBuildRequestId()); }
        catch (RuntimeException ex) { return unknown(record, "BUILD_SUBMITTING", "SPUG_BUILD_REQUEST_UNKNOWN"); }
        if (job == null) return unknownOrRecovery(record, "BUILD_SUBMITTING", "SPUG_BUILD_REQUEST_UNKNOWN");
        try { return acceptBuildSubmission(record, job, true); }
        catch (RuntimeException ex) { return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                safeCode(ex), "BUILD_REQUEST_RECONCILIATION"); }
    }

    private SpugTestReleaseRecord acceptBuildSubmission(SpugTestReleaseRecord record,
                                                        Map<String, Object> job,
                                                        boolean fromLookup) {
        requireJob(job, record.getBuildRequestId(), "build-release");
        String id = requiredText(job, "id");
        String status = requiredText(job, "status");
        if (fromLookup && !record.getBuildRequestId().equals(requiredText(job, "requestId"))) {
            throw new IllegalStateException("SPUG_BUILD_REQUEST_BINDING_MISMATCH");
        }
        SpugTestReleaseRecord updated = store.update(record.getWorkflowId(), record.getVersion(), current -> {
            if (current.getBuildJobId() != null && !current.getBuildJobId().equals(id)) {
                throw new IllegalStateException("SPUG_BUILD_JOB_ALREADY_BOUND");
            }
            current.setBuildJobId(id);
            current.setState(SpugTestReleaseRecord.State.BUILD_RUNNING);
            current.setCurrentStep(textOrNull(job.get("currentStep")));
            current.setErrorCode(null);
            current.setFailedStage(null);
        });
        if ("succeeded".equals(status)) return processBuildJob(updated, job);
        if ("running".equals(status)) return recordProgress(updated, job);
        if ("interrupted".equals(status) || "failed".equals(status)) return buildStopped(updated, job);
        return mark(updated, SpugTestReleaseRecord.State.RECOVERY_REQUIRED, "SPUG_BUILD_STATUS_UNKNOWN", "BUILD");
    }

    private SpugTestReleaseRecord reconcileBuildJob(SpugTestReleaseRecord record) {
        Map<String, Object> job;
        try { job = client.getJob(record.getBuildJobId()); }
        catch (RuntimeException ex) { return readUnavailable(record, "BUILD", "SPUG_BUILD_STATUS_UNAVAILABLE"); }
        record = resetReadFailures(record);
        try {
            requireJob(job, record.getBuildRequestId(), "build-release");
            if (!record.getBuildJobId().equals(requiredText(job, "id"))) {
                throw new IllegalStateException("SPUG_BUILD_JOB_IDENTITY_MISMATCH");
            }
        } catch (RuntimeException ex) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    safeCode(ex), "BUILD");
        }
        String status = textOrNull(job.get("status"));
        if ("running".equals(status)) return recordProgress(record, job);
        if ("interrupted".equals(status) || "failed".equals(status)) return buildStopped(record, job);
        if (!"succeeded".equals(status)) return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                "SPUG_BUILD_STATUS_UNKNOWN", "BUILD");
        return processBuildJob(record, job);
    }

    private SpugTestReleaseRecord buildStopped(SpugTestReleaseRecord record, Map<String, Object> job) {
        SpugTestReleaseRecord stopped = recordProgress(record, job);
        if (stopped.getState() == SpugTestReleaseRecord.State.RECOVERY_REQUIRED) return stopped;
        if ("failed".equals(job.get("status"))) {
            var resolved = closeRecoveryIfPreparationSafe(stopped, job, "BUILD");
            if (resolved.getState().terminal()) return resolved;
        }
        return mark(stopped, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                "interrupted".equals(job.get("status")) ? "SPUG_BUILD_INTERRUPTED"
                        : "SPUG_BUILD_FAILED_REQUIRES_PREPARATION_REVIEW", "BUILD");
    }

    private SpugTestReleaseRecord recordProgress(SpugTestReleaseRecord record, Map<String, Object> job) {
        String step = textOrNull(job.get("currentStep"));
        String tag = textOrNull(job.get("releaseTag"));
        String preparation = job.get("testPreparation") instanceof Map<?, ?> prep
                ? textOrNull(prep.get("status")) : record.getPreparationStatus();
        if (tag != null && (!TAG.matcher(tag).matches()
                || record.getReleaseTag() != null && !record.getReleaseTag().equals(tag))) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED, "SPUG_RELEASE_TAG_CHANGED", "BUILD");
        }
        if (Objects.equals(record.getCurrentStep(), step) && Objects.equals(record.getPreparationStatus(), preparation)
                && (tag == null || tag.equals(record.getReleaseTag()))) return record;
        return store.update(record.getWorkflowId(), record.getVersion(), current -> {
            if (tag != null) current.setReleaseTag(tag);
            current.setCurrentStep(step);
            current.setPreparationStatus(preparation);
        });
    }

    private SpugTestReleaseRecord processBuildJob(SpugTestReleaseRecord record, Map<String, Object> job) {
        try {
            String tag = requiredText(job, "releaseTag");
            if (!TAG.matcher(tag).matches()) throw new IllegalStateException("SPUG_RELEASE_TAG_INVALID");
            String commit = requiredText(job, "sourceCommit").toLowerCase();
            if (!record.getSourceCommit().equals(commit)) throw new IllegalStateException("SPUG_SOURCE_COMMIT_MISMATCH");
            Map<String, Object> sourceSync = object(job.get("sourceSync"), "sourceSync");
            if (!"passed".equals(requiredText(sourceSync, "status"))
                    || !record.getSourceCommit().equals(requiredText(sourceSync, "commit"))
                    || !Boolean.TRUE.equals(sourceSync.get("headPreserved"))) {
                throw new IllegalStateException("SPUG_SOURCE_SYNC_EVIDENCE_INVALID");
            }
            Map<String, Object> sealed = object(job.get("sealedPackage"), "sealedPackage");
            requireEquals(tag, sealed, "releaseTag", "SPUG_PACKAGE_TAG_MISMATCH");
            requireEquals(commit, sealed, "gitCommit", "SPUG_PACKAGE_COMMIT_MISMATCH");
            String packageSha = requiredText(sealed, "packageSha256");
            String manifestSha = requiredText(sealed, "manifestSha256");
            if (!SHA.matcher(packageSha).matches() || !SHA.matcher(manifestSha).matches()) {
                throw new IllegalStateException("SPUG_PACKAGE_DIGEST_INVALID");
            }
            Map<String, Object> prep = object(job.get("testPreparation"), "testPreparation");
            if (!"prepared".equals(requiredText(prep, "status"))) {
                throw new IllegalStateException("SPUG_TEST_PREPARATION_NOT_READY");
            }
            Map<String, Object> binding = object(prep.get("binding"), "testPreparation.binding");
            requireEquals(record.getBuildJobId(), binding, "buildJobId", "SPUG_PREPARATION_JOB_MISMATCH");
            requireEquals(tag, binding, "releaseTag", "SPUG_PREPARATION_TAG_MISMATCH");
            requireEquals(commit, binding, "gitCommit", "SPUG_PREPARATION_COMMIT_MISMATCH");
            if (!"TestBuildPreparation/v1".equals(requiredText(binding, "version"))) {
                throw new IllegalStateException("SPUG_PREPARATION_SCHEMA_INVALID");
            }
            SpugTestReleaseRecord ready = store.update(record.getWorkflowId(), record.getVersion(), current -> {
                if (current.getReleaseTag() != null && !current.getReleaseTag().equals(tag)) {
                    throw new IllegalStateException("SPUG_RELEASE_TAG_ALREADY_BOUND");
                }
                current.setReleaseTag(tag);
                current.setExternalPackageSha256(packageSha);
                current.setExternalManifestSha256(manifestSha);
                current.setExternalBindingBuildJobId(record.getBuildJobId());
                current.setPreparationStatus("prepared");
                current.setPreparationBindingJobId(record.getBuildJobId());
                current.setCurrentStep("publish-test");
                current.setPublishRequestId(UUID.randomUUID().toString());
                current.setPublishRequestCreatedAt(Instant.now());
                current.setRequestLookupAttempts(0);
                current.setState(SpugTestReleaseRecord.State.TEST_PUBLISH_SUBMITTING);
                current.setErrorCode(null);
                current.setFailedStage(null);
            });
            return submitPublish(ready);
        } catch (RuntimeException ex) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    safeCode(ex), "BUILD_VERIFICATION");
        }
    }

    private SpugTestReleaseRecord submitPublish(SpugTestReleaseRecord record) {
        Map<String, Object> payload = basePayload(record, record.getPublishRequestId());
        payload.put("releaseTag", record.getReleaseTag());
        payload.put("expectedBuildJobId", record.getBuildJobId());
        payload.put("expectedExternalPackageSha256", record.getExternalPackageSha256());
        payload.put("expectedExternalManifestSha256", record.getExternalManifestSha256());
        try {
            Map<String, Object> job = client.submit("publish-test", payload);
            try { return acceptPublishSubmission(record, job, false); }
            catch (RuntimeException ex) { return unknown(record, "TEST_PUBLISH_SUBMITTING", "SPUG_PUBLISH_RESPONSE_UNKNOWN"); }
        } catch (RuntimeException ex) {
            return store.update(record.getWorkflowId(), record.getVersion(), current -> {
                current.setErrorCode("SPUG_PUBLISH_RESPONSE_UNKNOWN");
                current.setFailedStage("TEST_PUBLISH_SUBMITTING");
            });
        }
    }

    private SpugTestReleaseRecord reconcilePublishSubmission(SpugTestReleaseRecord record) {
        Map<String, Object> job;
        try { job = client.findByRequestId(record.getPublishRequestId()); }
        catch (RuntimeException ex) { return unknown(record, "TEST_PUBLISH_SUBMITTING", "SPUG_PUBLISH_REQUEST_UNKNOWN"); }
        if (job == null) return unknownOrRecovery(record, "TEST_PUBLISH_SUBMITTING", "SPUG_PUBLISH_REQUEST_UNKNOWN");
        try { return acceptPublishSubmission(record, job, true); }
        catch (RuntimeException ex) { return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                safeCode(ex), "TEST_PUBLISH_REQUEST_RECONCILIATION"); }
    }

    private SpugTestReleaseRecord acceptPublishSubmission(SpugTestReleaseRecord record,
                                                          Map<String, Object> job,
                                                          boolean fromLookup) {
        requireJob(job, record.getPublishRequestId(), "publish-test");
        String id = requiredText(job, "id");
        if (fromLookup && !record.getPublishRequestId().equals(requiredText(job, "requestId"))) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    "SPUG_PUBLISH_REQUEST_BINDING_MISMATCH", "TEST_PUBLISH");
        }
        if (!record.getReleaseTag().equals(requiredText(job, "releaseTag"))
                || !"test".equals(requiredText(job, "target"))
                || !publishPayloadBound(record, job)) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    "SPUG_PUBLISH_PACKAGE_BINDING_MISMATCH", "TEST_PUBLISH");
        }
        SpugTestReleaseRecord updated = store.update(record.getWorkflowId(), record.getVersion(), current -> {
            if (current.getPublishJobId() != null && !current.getPublishJobId().equals(id)) {
                throw new IllegalStateException("SPUG_PUBLISH_JOB_ALREADY_BOUND");
            }
            current.setPublishJobId(id);
            current.setState(SpugTestReleaseRecord.State.TEST_PUBLISH_RUNNING);
            current.setErrorCode(null);
            current.setFailedStage(null);
        });
        return processPublishStatus(updated, job);
    }

    private SpugTestReleaseRecord reconcilePublishJob(SpugTestReleaseRecord record) {
        Map<String, Object> job;
        try { job = client.getJob(record.getPublishJobId()); }
        catch (RuntimeException ex) { return readUnavailable(record, "TEST_PUBLISH", "SPUG_PUBLISH_STATUS_UNAVAILABLE"); }
        record = resetReadFailures(record);
        try {
            if (job == null || !record.getPublishJobId().equals(requiredText(job, "id"))) {
                throw new IllegalStateException("SPUG_PUBLISH_JOB_IDENTITY_MISMATCH");
            }
            if (!record.getPublishRequestId().equals(requiredText(job, "requestId"))
                    || !"publish-test".equals(requiredText(job, "action"))
                    || !"test".equals(requiredText(job, "target"))
                    || !record.getReleaseTag().equals(requiredText(job, "releaseTag"))
                    || !publishPayloadBound(record, job)) {
                throw new IllegalStateException("SPUG_PUBLISH_PACKAGE_BINDING_MISMATCH");
            }
        } catch (RuntimeException ex) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    safeCode(ex), "TEST_PUBLISH");
        }
        return processPublishStatus(record, job);
    }

    private SpugTestReleaseRecord processPublishStatus(SpugTestReleaseRecord record, Map<String, Object> job) {
        String status = textOrNull(job.get("status"));
        if (status == null) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    "SPUG_PUBLISH_STATUS_UNKNOWN", "TEST_PUBLISH");
        }
        if ("running".equals(status)) return recordProgress(record, job);
        if ("succeeded".equals(status)) {
            if (!(job.get("technicalChecks") instanceof Map<?, ?> checks)) {
                return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                        "SPUG_TEST_TECHNICAL_PROOF_MISSING", "TECHNICAL_VERIFICATION");
            }
            for (String check : List.of("version", "upgrade", "login")) {
                if (!"passed".equals(checks.get(check))) {
                    return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                            "SPUG_TEST_TECHNICAL_CHECK_FAILED", "TECHNICAL_VERIFICATION");
                }
            }
            SpugTestReleaseRecord deployed = store.update(record.getWorkflowId(), record.getVersion(), current -> {
                current.setState(SpugTestReleaseRecord.State.TEST_DEPLOYED);
                current.setPreparationStatus("deployed");
                current.setCurrentStep(null);
                current.setErrorCode(null);
                current.setFailedStage(null);
            });
            releaseLease(deployed.getWorkflowId());
            return deployed;
        }
        return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                "SPUG_PUBLISH_TERMINAL_NOT_SUCCESS", "TEST_PUBLISH");
    }

    private boolean publishPayloadBound(SpugTestReleaseRecord record, Map<String, Object> job) {
        if (!(job.get("externalPackageBinding") instanceof Map<?, ?> binding)) return false;
        return record.getBuildJobId().equals(binding.get("buildJobId"))
                && record.getExternalPackageSha256().equals(binding.get("packageSha256"))
                && record.getExternalManifestSha256().equals(binding.get("manifestSha256"))
                && record.getReleaseTag().equals(binding.get("releaseTag"));
    }

    // The bridge verifies both immutable job records. This never accepts a business release.
    private SpugTestReleaseRecord reconcileTestLogin(SpugTestReleaseRecord record, Map<String, Object> job) {
        if (!"technical-login".equals(job.get("currentStep")) || job.containsKey("testEnvironmentRecovery")
                || !(job.get("testLoginRecheck") instanceof Map<?, ?> proof)
                || !"TestLoginRecheck/v1".equals(proof.get("version")) || !"test".equals(proof.get("target"))
                || !(proof.get("jobId") instanceof String id) || !id.matches("JOB-[a-f0-9]{10}")
                || id.equals(record.getPublishJobId()) || id.equals(record.getBuildJobId())
                || !record.getPublishJobId().equals(proof.get("originalJobId"))
                || !record.getPublishRequestId().equals(proof.get("requestId"))
                || !record.getReleaseTag().equals(proof.get("releaseTag"))
                || !record.getExternalPackageSha256().equals(proof.get("packageSha256"))
                || !record.getExternalManifestSha256().equals(proof.get("manifestSha256"))
                || !Map.of("version", "passed", "upgrade", "passed", "login", "passed").equals(proof.get("checks"))) {
            return record;
        }
        return store.update(record.getWorkflowId(), record.getVersion(), current -> {
            current.setState(SpugTestReleaseRecord.State.TEST_DEPLOYED);
            current.setPreparationStatus("deployed");
            current.setLoginRecheckJobId(id);
            current.setCurrentStep(null);
            current.setErrorCode(null);
            current.setFailedStage(null);
        });
    }

    private SpugTestReleaseRecord reconcileRecovery(SpugTestReleaseRecord record) {
        if (record.getPublishJobId() != null) {
            Map<String, Object> job;
            try { job = client.getJob(record.getPublishJobId()); }
            catch (RuntimeException ex) { return readUnavailable(record, "RECOVERY", "SPUG_RECOVERY_STATUS_UNAVAILABLE"); }
            record = resetReadFailures(record);
            if (job == null || !record.getPublishJobId().equals(job.get("id"))) return record;
            if (!record.getPublishRequestId().equals(job.get("requestId"))
                    || !"publish-test".equals(job.get("action"))
                    || !"test".equals(job.get("target"))
                    || !record.getReleaseTag().equals(job.get("releaseTag"))
                    || !publishPayloadBound(record, job)) return record;
            String status = textOrNull(job.get("status"));
            if ("succeeded".equals(status)) return processPublishStatus(record, job);
            if ("failed".equals(status) && job.containsKey("testLoginRecheck")) {
                return reconcileTestLogin(record, job);
            }
            if ("running".equals(status) || !("failed".equals(status) || "interrupted".equals(status))) {
                return record;
            }
            return closeRecoveryIfEnvironmentRestored(record, job);
        }
        if (record.getPublishRequestId() != null) {
            Map<String, Object> job;
            try { job = client.findByRequestId(record.getPublishRequestId()); }
            catch (RuntimeException ex) { return readUnavailable(record, "RECOVERY", "SPUG_RECOVERY_STATUS_UNAVAILABLE"); }
            if (job != null) {
                try { return acceptPublishSubmission(record, job, true); }
                catch (RuntimeException ex) {
                    return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                            safeCode(ex), "TEST_PUBLISH_REQUEST_RECONCILIATION");
                }
            }
            // A recovered build cannot prove that an unknown publish never ran.
            return record;
        }
        if (record.getBuildJobId() != null) {
            Map<String, Object> job;
            try { job = client.getJob(record.getBuildJobId()); }
            catch (RuntimeException ex) { return readUnavailable(record, "RECOVERY", "SPUG_RECOVERY_STATUS_UNAVAILABLE"); }
            record = resetReadFailures(record);
            if (job == null || !record.getBuildJobId().equals(job.get("id"))
                    || !record.getBuildRequestId().equals(job.get("requestId"))
                    || !"build-release".equals(job.get("action"))) return record;
            String status = textOrNull(job.get("status"));
            if (!"failed".equals(status) && !"interrupted".equals(status) && !"succeeded".equals(status)) return record;
            return closeRecoveryIfPreparationSafe(record, job, "BUILD");
        }
        if (record.getBuildRequestId() != null) {
            Map<String, Object> job;
            try { job = client.findByRequestId(record.getBuildRequestId()); }
            catch (RuntimeException ex) { return readUnavailable(record, "RECOVERY", "SPUG_RECOVERY_STATUS_UNAVAILABLE"); }
            if (job != null) {
                try { return acceptBuildSubmission(record, job, true); }
                catch (RuntimeException ex) {
                    return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                            safeCode(ex), "BUILD_REQUEST_RECONCILIATION");
                }
            }
        }
        return record;
    }

    private SpugTestReleaseRecord closeRecoveryIfPreparationSafe(SpugTestReleaseRecord record,
                                                                  Map<String, Object> job, String stage) {
        Object prepValue = job.get("testPreparation");
        if (!(prepValue instanceof Map<?, ?> preparation)) return record;
        Object status = preparation.get("status");
        if (!(status instanceof String value) || !List.of("not-started", "aborted", "recovered").contains(value)) return record;
        var closed = store.update(record.getWorkflowId(), record.getVersion(), current -> {
            current.setState(SpugTestReleaseRecord.State.FAILED);
            current.setPreparationStatus(value);
            current.setCurrentStep(null);
            current.setErrorCode("SPUG_RECOVERY_VERIFIED_NO_ACTIVE_TEST_PREPARATION");
            current.setFailedStage(stage);
        });
        releaseLease(closed.getWorkflowId());
        return closed;
    }

    private SpugTestReleaseRecord closeRecoveryIfEnvironmentRestored(SpugTestReleaseRecord record,
                                                                     Map<String, Object> job) {
        Object evidenceValue = job.get("testEnvironmentRecovery");
        if (!(evidenceValue instanceof Map<?, ?> evidence)
                || !"TestEnvironmentRecovery/v1".equals(evidence.get("version"))
                || !"recovered".equals(evidence.get("status"))
                || !"test".equals(evidence.get("target"))
                || !record.getReleaseTag().equals(evidence.get("releaseTag"))
                || !record.getPublishRequestId().equals(evidence.get("requestId"))
                || !Boolean.TRUE.equals(evidence.get("baselineRestored"))
                || !(evidence.get("recoveryJobId") instanceof String recoveryId)
                || !recoveryId.matches("JOB-[a-f0-9]{10}")
                || !(evidence.get("receipt") instanceof Map<?, ?> receipt)
                || !(receipt.get("jobId") instanceof String attempt) || !attempt.matches("JOB-[a-f0-9]{10}")
                || !record.getPublishJobId().equals(receipt.get("originalJobId"))
                || !"opened".equals(receipt.get("phase"))
                || !recoveryId.equals(receipt.get("confirmedByJobId"))) return record;
        return store.update(record.getWorkflowId(), record.getVersion(), current -> {
            current.setState(SpugTestReleaseRecord.State.FAILED);
            current.setPreparationStatus("recovered");
            current.setCurrentStep(null);
            current.setErrorCode("SPUG_RECOVERY_VERIFIED_TEST_BASELINE_RESTORED");
            current.setFailedStage("TEST_PUBLISH");
        });
    }

    private SpugTestReleaseRecord mark(SpugTestReleaseRecord record, SpugTestReleaseRecord.State state,
                                       String errorCode, String stage) {
        SpugTestReleaseRecord updated = store.update(record.getWorkflowId(), record.getVersion(), current -> {
            current.setState(state);
            current.setCurrentStep(null);
            current.setErrorCode(errorCode);
            current.setFailedStage(stage);
        });
        if (updated.getState().terminal()) releaseLease(updated.getWorkflowId());
        return updated;
    }

    private SpugTestReleaseRecord unknownOrRecovery(SpugTestReleaseRecord record, String stage, String errorCode) {
        return unknown(record, stage, errorCode);
    }

    private SpugTestReleaseRecord unknown(SpugTestReleaseRecord record, String stage, String errorCode) {
        Instant since = "BUILD_SUBMITTING".equals(stage) ? record.getBuildRequestCreatedAt()
                : record.getPublishRequestCreatedAt();
        int nextAttempts = record.getRequestLookupAttempts() + 1;
        if ((since != null && since.plus(UNKNOWN_REQUEST_WINDOW).isBefore(Instant.now())) || nextAttempts >= 12) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    errorCode + "_UNRESOLVED", stage);
        }
        return store.update(record.getWorkflowId(), record.getVersion(), current -> {
            current.setRequestLookupAttempts(nextAttempts);
            current.setErrorCode(errorCode);
            current.setFailedStage(stage);
        });
    }

    private SpugTestReleaseRecord readUnavailable(SpugTestReleaseRecord record, String stage, String errorCode) {
        int nextAttempts = record.getRequestLookupAttempts() + 1;
        if (nextAttempts >= 12) {
            return mark(record, SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    errorCode + "_UNRESOLVED", stage);
        }
        return store.update(record.getWorkflowId(), record.getVersion(), current -> {
            current.setRequestLookupAttempts(nextAttempts);
            current.setErrorCode(errorCode);
            current.setFailedStage(stage);
        });
    }

    private SpugTestReleaseRecord resetReadFailures(SpugTestReleaseRecord record) {
        if (record.getRequestLookupAttempts() == 0) return record;
        return store.update(record.getWorkflowId(), record.getVersion(), current -> {
            current.setRequestLookupAttempts(0);
            current.setErrorCode(null);
            current.setFailedStage(null);
        });
    }

    public SpugTestReleaseCapability capability() {
        try {
            properties.getSpugTestRelease().validate();
            properties.getReleaseWorkflow().validateApprovedApplicationSource();
            if (!properties.getReleaseWorkflow().getApprovedApplicationCommit()
                    .equalsIgnoreCase(properties.getReleaseWorkflow().getApprovedFrontendCommit())) {
                return SpugTestReleaseCapability.unavailable("SPUG_TEST_RELEASE_SOURCE_COMMITS_MUST_MATCH");
            }
            Map<String, Object> identity = assertIdentity();
            requireExecutorCapabilities(identity, true);
            return SpugTestReleaseCapability.available();
        } catch (RuntimeException ex) {
            return SpugTestReleaseCapability.unavailable(safeCode(ex));
        }
    }

    private Map<String, Object> assertIdentity() {
        Map<String, Object> identity = client.verifyIdentity();
        if (!"ReleaseExecutorIdentity/v1".equals(identity.get("schemaVersion"))) {
            throw new IllegalStateException("SPUG_EXECUTOR_IDENTITY_SCHEMA_INVALID");
        }
        if (!"SpugRuntimeControl/v1".equals(identity.get("contractVersion"))) {
            throw new IllegalStateException("SPUG_EXECUTOR_CONTRACT_VERSION_INVALID");
        }
        Map<String, Object> application = object(identity.get("application"), "application identity");
        if (!"intruoyi".equals(application.get("id"))) {
            throw new IllegalStateException("SPUG_EXECUTOR_APPLICATION_IDENTITY_MISMATCH");
        }
        return identity;
    }

    private void requireExecutorCapabilities(Map<String, Object> identity, boolean requireSourceSync) {
        if (requireSourceSync && !Boolean.TRUE.equals(identity.get("sourceSyncConfigured"))) {
            throw new IllegalStateException("SPUG_SOURCE_SYNC_NOT_CONFIGURED");
        }
        if (!Boolean.TRUE.equals(identity.get("requestLookup"))) {
            throw new IllegalStateException("SPUG_REQUEST_LOOKUP_UNAVAILABLE");
        }
        if (!Boolean.TRUE.equals(identity.get("reservedTagAllocation"))) {
            throw new IllegalStateException("SPUG_RESERVED_TAG_ALLOCATION_UNAVAILABLE");
        }
        if (!Boolean.TRUE.equals(identity.get("prepareTest"))) {
            throw new IllegalStateException("SPUG_TEST_PREPARATION_UNAVAILABLE");
        }
        if (!Boolean.TRUE.equals(identity.get("parallelTestPreparation"))) {
            throw new IllegalStateException("SPUG_PARALLEL_TEST_PREPARATION_UNAVAILABLE");
        }
        if (!Boolean.TRUE.equals(identity.get("externalPublishBinding"))) {
            throw new IllegalStateException("SPUG_EXTERNAL_PUBLISH_BINDING_UNAVAILABLE");
        }
    }

    private List<ReleaseWorkflowLease.Handle> acquireForWorkflow(String owner) {
        Duration ttl = properties.getReleaseWorkflow().getLeaseTtl();
        ReleaseWorkflowLease.Handle dispatch = lease.tryAcquire("release-dispatch", owner, ttl)
                .orElseThrow(() -> new IllegalStateException("SPUG_TEST_RELEASE_DISPATCH_LEASE_BUSY"));
        try {
            ReleaseWorkflowLease.Handle build = lease.tryAcquire("build", owner, ttl)
                    .orElseThrow(() -> new IllegalStateException("SPUG_TEST_RELEASE_BUILD_LEASE_BUSY"));
            try {
                ReleaseWorkflowLease.Handle test = lease.tryAcquire("test", owner, ttl)
                        .orElseThrow(() -> new IllegalStateException("SPUG_TEST_RELEASE_TEST_LEASE_BUSY"));
                return List.of(dispatch, build, test);
            } catch (RuntimeException ex) {
                build.close();
                throw ex;
            }
        } catch (RuntimeException ex) {
            dispatch.close();
            throw ex;
        }
    }

    private synchronized void ensureLeaseHeld(SpugTestReleaseRecord record) {
        if (heldLeases.containsKey(record.getWorkflowId())) return;
        assertNoLegacyWorkflowExecution();
        heldLeases.put(record.getWorkflowId(), acquireForWorkflow(record.getWorkflowId()));
    }

    private void assertNoLegacyWorkflowExecution() {
        if (legacyWorkflows.list().stream().anyMatch(record -> !record.state().isTerminal())) {
            throw new IllegalStateException("SPUG_TEST_RELEASE_LEGACY_WORKFLOW_ACTIVE");
        }
    }

    private synchronized void releaseLease(String workflowId) {
        List<ReleaseWorkflowLease.Handle> handles = heldLeases.remove(workflowId);
        if (handles != null) closeLeases(handles);
    }

    private static void closeLeases(List<ReleaseWorkflowLease.Handle> handles) {
        for (int index = handles.size() - 1; index >= 0; index--) handles.get(index).close();
    }

    private Map<String, Object> basePayload(SpugTestReleaseRecord record, String requestId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("applicationId", "intruoyi");
        payload.put("requestId", requestId);
        return payload;
    }

    private static void requireJob(Map<String, Object> job, String requestId, String action) {
        if (job == null || !requestId.equals(job.get("requestId")) || !action.equals(job.get("action"))) {
            throw new IllegalStateException("SPUG_JOB_REQUEST_BINDING_INVALID");
        }
        Object jobId = job.get("id");
        if (!(jobId instanceof String id) || !id.matches("JOB-[a-f0-9]{10}")) {
            throw new IllegalStateException("SPUG_JOB_ID_INVALID");
        }
    }

    private static void requireCommit(String commit) {
        if (commit == null || !COMMIT.matcher(commit).matches()) throw new IllegalStateException("SPUG_SOURCE_COMMIT_INVALID");
    }

    private static void requireEquals(String expected, Map<String, Object> value, String key, String code) {
        if (!expected.equals(value.get(key))) throw new IllegalStateException(code);
    }

    private static Map<String, Object> object(Object value, String field) {
        if (!(value instanceof Map<?, ?> raw)) throw new IllegalStateException("SPUG_RESPONSE_" + field.replaceAll("[^A-Za-z]", "_").toUpperCase() + "_INVALID");
        Map<String, Object> typed = new HashMap<>();
        raw.forEach((key, item) -> {
            if (!(key instanceof String)) throw new IllegalStateException("SPUG_RESPONSE_FIELD_INVALID");
            typed.put((String) key, item);
        });
        return typed;
    }

    private static String requiredText(Map<String, Object> value, String key) {
        Object item = value.get(key);
        if (!(item instanceof String text) || text.isBlank() || !text.equals(text.trim())) {
            throw new IllegalStateException("SPUG_RESPONSE_" + key.toUpperCase() + "_INVALID");
        }
        return text;
    }

    private static String textOrNull(Object item) {
        return item instanceof String text && !text.isBlank() ? text : null;
    }

    private static String safeActor(String actor) {
        return actor == null ? "unknown" : actor.replaceAll("[^A-Za-z0-9_.@-]", "_");
    }

    private static String safeCode(RuntimeException ex) {
        String message = ex.getMessage();
        return message != null && message.matches("[A-Z0-9_]{4,100}")
                ? message : "SPUG_BUILD_VERIFICATION_FAILED";
    }
}
