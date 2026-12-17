package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import cn.iocoder.yudao.module.infra.framework.runtimecontrol.config.RuntimeControlProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpugTestReleaseCoordinatorTest {

    @TempDir
    Path tempDir;

    private RuntimeControlProperties properties;
    private FakeClient client;
    private SpugTestReleaseStore store;
    private SpugTestReleaseCoordinator coordinator;

    @BeforeEach
    void setUp() {
        properties = RuntimeControlProperties.createDefaultForTests(tempDir);
        properties.getReleaseWorkflow().setApprovedApplicationCommit("a".repeat(40));
        properties.getReleaseWorkflow().setApprovedFrontendCommit("a".repeat(40));
        properties.getReleaseWorkflow().setApprovedMaintenanceCommit("");
        RuntimeControlProperties.SpugTestRelease spug = new RuntimeControlProperties.SpugTestRelease();
        spug.setBridgeUrl("https://spug.example.invalid/release-center/api");
        spug.setApplicationId("intruoyi");
        spug.setServiceKey("k".repeat(32));
        properties.setSpugTestRelease(spug);
        store = new SpugTestReleaseStore(properties);
        client = new FakeClient();
        coordinator = new SpugTestReleaseCoordinator(properties, store, client,
                new ReleaseWorkflowLease(properties));
    }

    @Test
    void schedulerCannotReconcileAnInFlightSubmission() throws Exception {
        var submitting = new CompletableFuture<Void>();
        var resume = new CompletableFuture<Void>();
        client.beforeSubmitResponse = () -> {
            submitting.complete(null);
            resume.join();
        };
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        var start = CompletableFuture.supplyAsync(() ->
                coordinator.start("operator", "approved-source", "routine release", true));
        submitting.get(5, TimeUnit.SECONDS);
        var intent = coordinator.list().get(0);
        var accepted = job("JOB-0123456789", "build-release", "running", null);
        accepted.put("requestId", intent.getBuildRequestId());
        client.jobs.put("JOB-0123456789", accepted);
        var scheduled = CompletableFuture.supplyAsync(coordinator::reconcileActive);
        try {
            assertThrows(TimeoutException.class, () -> scheduled.get(500, TimeUnit.MILLISECONDS));
        } finally {
            resume.complete(null);
        }
        assertEquals("JOB-0123456789", start.get(5, TimeUnit.SECONDS).getBuildJobId());
        scheduled.get(5, TimeUnit.SECONDS);
        assertTrue(client.requestLookups.isEmpty());
        assertEquals(1, client.submitted.size());
    }

    @Test
    void runningProgressSurvivesRefreshAndUnavailableChecksDoNotResubmit() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        var started = coordinator.start("operator", "approved-source", "routine release", true);
        var running = job(started.getBuildJobId(), "build-release", "running", "2026-12-16-10-11-12");
        running.put("requestId", started.getBuildRequestId());
        running.put("currentStep", "build-parallel-pipelines");
        running.put("testPreparation", Map.of("status", "preparing"));
        client.jobs.put(started.getBuildJobId(), running);
        coordinator.reconcileActive();
        var refreshed = new SpugTestReleaseStore(properties).require(started.getWorkflowId());
        assertEquals("build-parallel-pipelines", refreshed.getCurrentStep());
        assertEquals("preparing", refreshed.getPreparationStatus());
        assertEquals("2026-12-16-10-11-12", refreshed.getReleaseTag());
        assertEquals(1, client.submitted.size());
    }

    @Test
    void failedBuildRetainsPreparationEvidenceAndNeverPublishes() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        var started = coordinator.start("operator", "approved-source", "routine release", true);
        var failed = job(started.getBuildJobId(), "build-release", "failed", null);
        failed.put("requestId", started.getBuildRequestId());
        failed.put("testPreparation", Map.of("status", "recovery-required"));
        client.jobs.put(started.getBuildJobId(), failed);
        var blocked = coordinator.reconcile(started.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, blocked.getState());
        assertEquals("recovery-required", blocked.getPreparationStatus());
        failed.put("testPreparation", Map.of("status", "aborted"));
        var resolved = coordinator.reconcile(started.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.FAILED, resolved.getState());
        assertEquals("aborted", resolved.getPreparationStatus());
        assertEquals(1, client.submitted.size());
    }

    @Test
    void legacyCreationContextRemainsReadableAndSpugRequiresTheApprovedPair() throws Exception {
        var controller = new cn.iocoder.yudao.module.infra.controller.admin.runtimecontrol.RuntimeControlController();
        var field = controller.getClass().getDeclaredField("runtimeControlProperties");
        field.setAccessible(true);
        field.set(controller, properties);
        assertEquals("a".repeat(40), controller.getReleaseWorkflowCreationContext().getData().get("approvedApplicationCommit"));
        for (String different : List.of("", "b".repeat(40))) {
            properties.getReleaseWorkflow().setApprovedFrontendCommit(different);
            assertEquals(Map.of("sourceSelectionId", "approved-source"),
                    controller.getReleaseWorkflowCreationContext().getData());
            assertFalse(coordinator.capability().isAvailable());
        }
        for (var method : controller.getClass().getDeclaredMethods()) {
            if (!method.getName().contains("SpugTestRelease")) continue;
            var annotation = method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class);
            String permission = method.getName().equals("createSpugTestRelease")
                    || method.getName().endsWith("Capability") ? "operate" : "query";
            assertEquals("@ss.hasPermission('infra:runtime-control:" + permission + "')", annotation.value());
        }
    }

    @Test
    void placeholderServiceKeyCannotEnableDispatch() {
        properties.getSpugTestRelease().setServiceKey("REPLACE_WITH_RANDOM_PRIVATE_SERVICE_KEY_AT_LEAST_32_CHARS");
        assertFalse(coordinator.capability().isAvailable());
        assertThrows(IllegalStateException.class,
                () -> coordinator.start("operator", "approved-source", "routine release", true));
        assertTrue(client.submitted.isEmpty());
    }

    @Test
    void refusesSplitFrontendBackendCommitBeforeAnySpugRequest() {
        properties.getReleaseWorkflow().setApprovedFrontendCommit("b".repeat(40));

        assertThrows(IllegalStateException.class,
                () -> coordinator.start("operator", "approved-source", "routine release", true));

        assertTrue(client.submitted.isEmpty());
        assertTrue(store.list().isEmpty());
    }

    @Test
    void refusesIfDisplayedApprovedCommitChangedBeforePost() {
        assertThrows(IllegalStateException.class,
                () -> coordinator.start("operator", "approved-source", "b".repeat(40),
                        "routine release", true));
        assertTrue(client.submitted.isEmpty());
        assertTrue(store.list().isEmpty());
    }

    @Test
    void capabilityFailsClosedWhenSpugCannotAllocateItsCanonicalTag() {
        client.identityOverrides.put("reservedTagAllocation", false);

        assertThrows(IllegalStateException.class,
                () -> coordinator.start("operator", "approved-source", "routine release", true));
        assertTrue(client.submitted.isEmpty());
        assertTrue(store.list().isEmpty());
    }

    @Test
    void spugReleaseRefusesAnUnfinishedLegacyReadyWorkflow() {
        properties.getReleaseWorkflow().setApprovedMaintenanceCommit("b".repeat(40));
        ReleaseWorkflowService legacy = new ReleaseWorkflowService(properties);
        var workflow = legacy.create("operator", "legacy release", "approved-source");
        workflow = legacy.verifyAdvance(workflow.workflowId(), workflow.stateVersion(),
                ReleaseWorkflowRecord.State.PREFLIGHTING, "PREFLIGHTING", true, true);
        workflow = legacy.verifyAdvance(workflow.workflowId(), workflow.stateVersion(),
                ReleaseWorkflowRecord.State.TESTING, "TESTING", true, true);
        workflow = legacy.verifyAdvance(workflow.workflowId(), workflow.stateVersion(),
                ReleaseWorkflowRecord.State.BUILDING, "BUILDING", true, false);
        workflow = legacy.verifyAdvance(workflow.workflowId(), workflow.stateVersion(),
                ReleaseWorkflowRecord.State.READY, "READY", true, true);
        properties.getReleaseWorkflow().setApprovedMaintenanceCommit("");
        coordinator = new SpugTestReleaseCoordinator(properties, store, client,
                new ReleaseWorkflowLease(properties), legacy);

        assertThrows(IllegalStateException.class,
                () -> coordinator.start("operator", "approved-source", "routine release", true));
        assertTrue(client.submitted.isEmpty());
        assertTrue(store.list().isEmpty());
    }

    @Test
    void persistsIntentBeforeSubmittingBuildWithoutClientReleaseTag() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));

        SpugTestReleaseRecord record = coordinator.start("operator", "approved-source", "routine release", true);

        assertEquals(SpugTestReleaseRecord.State.BUILD_RUNNING, record.getState());
        assertNull(record.getReleaseTag()); // Spug owns and returns the canonical timestamp tag.
        assertEquals("a".repeat(40), client.submitted.get(0).get("commit"));
        assertEquals(Boolean.TRUE, client.submitted.get(0).get("prepareTest"));
        assertEquals(Boolean.TRUE, client.submitted.get(0).get("synchronizeApprovedSource"));
        assertFalse(client.submitted.get(0).containsKey("releaseTag"));
        assertEquals(record.getWorkflowId(), store.require(record.getWorkflowId()).getWorkflowId());
    }

    @Test
    void holdsSharedTestLeaseForEntireExternalReleaseLifetime() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));

        SpugTestReleaseRecord record = coordinator.start("operator", "approved-source", "routine release", true);

        assertEquals(SpugTestReleaseRecord.State.BUILD_RUNNING, record.getState());
        assertTrue(new ReleaseWorkflowLease(properties).tryAcquire("build", "legacy-build",
                properties.getReleaseWorkflow().getLeaseTtl()).isEmpty());
        assertTrue(new ReleaseWorkflowLease(properties).tryAcquire("test", "legacy-publish",
                properties.getReleaseWorkflow().getLeaseTtl()).isEmpty());
    }

    @Test
    void recoveryRequiredRemainsAnActiveInterlockAndBlocksAnotherStart() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        SpugTestReleaseRecord active = coordinator.start("operator", "approved-source", "routine release", true);
        store.update(active.getWorkflowId(), active.getVersion(), current -> {
            current.setState(SpugTestReleaseRecord.State.RECOVERY_REQUIRED);
            current.setErrorCode("SPUG_TEST_UNRESOLVED");
        });

        assertThrows(IllegalStateException.class,
                () -> coordinator.start("operator", "approved-source", "second release", true));
        assertTrue(new ReleaseWorkflowLease(properties).tryAcquire("test", "legacy-publish",
                properties.getReleaseWorkflow().getLeaseTtl()).isEmpty());
    }

    @Test
    void recoveryLooksUpOnlyThePersistedOriginalBuildRequestId() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        SpugTestReleaseRecord active = coordinator.start("operator", "approved-source", "routine release", true);
        Map<String, Object> originalJob = new HashMap<>(job("JOB-0123456789", "build-release", "running", null));
        originalJob.put("requestId", active.getBuildRequestId());
        client.requestResults.put(active.getBuildRequestId(), originalJob);
        SpugTestReleaseRecord recovery = store.update(active.getWorkflowId(), active.getVersion(), current -> {
            current.setState(SpugTestReleaseRecord.State.RECOVERY_REQUIRED);
            current.setBuildJobId(null);
            current.setErrorCode("SPUG_BUILD_RESPONSE_UNKNOWN_UNRESOLVED");
        });

        SpugTestReleaseRecord reconciled = coordinator.reconcile(recovery.getWorkflowId());

        assertEquals(SpugTestReleaseRecord.State.BUILD_RUNNING, reconciled.getState());
        assertEquals(active.getBuildRequestId(), reconciled.getBuildRequestId());
        assertEquals(List.of(active.getBuildRequestId()), client.requestLookups);
        assertEquals(1, client.submitted.size());
    }

    @Test
    void bindsSpugTagAndNativeDigestsOnceBeforeSubmittingBoundPublish() {
        SpugTestReleaseRecord publishing = startPublish();
        Map<String, Object> result = successfulPublish(publishing);
        client.jobs.put(publishing.getPublishJobId(), result);
        assertEquals(SpugTestReleaseRecord.State.TEST_DEPLOYED,
                coordinator.reconcile(publishing.getWorkflowId()).getState());
        assertTrue(coordinator.reconcileActive().isEmpty());
        assertEquals(2, client.submitted.size());
    }

    @Test
    void restartedSchedulerNeverUsesBuildRecoveryToResolveUnknownPublish() {
        var original = store.create("operator", "routine release", "approved-source",
                "a".repeat(40), "SpugRuntimeControl/v1");
        var intent = store.update(original.getWorkflowId(), original.getVersion(), current -> {
            current.setBuildJobId("JOB-0123456789");
            current.setReleaseTag("2026-12-16-10-11-12");
            current.setExternalPackageSha256("c".repeat(64));
            current.setExternalManifestSha256("d".repeat(64));
            current.setPublishRequestId("publish-intent-1234");
            current.setPublishRequestCreatedAt(java.time.Instant.now().minusSeconds(3600));
            current.setState(SpugTestReleaseRecord.State.TEST_PUBLISH_SUBMITTING);
        });
        var priorBuild = job(intent.getBuildJobId(), "build-release", "succeeded", intent.getReleaseTag());
        priorBuild.put("requestId", intent.getBuildRequestId());
        priorBuild.put("testPreparation", Map.of("status", "recovered"));
        client.jobs.put(intent.getBuildJobId(), priorBuild);
        var restarted = new SpugTestReleaseCoordinator(properties, new SpugTestReleaseStore(properties), client);
        var scheduler = new SpugTestReleaseRecoveryScheduler(restarted);
        scheduler.reconcile();
        scheduler.reconcile();
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, store.require(intent.getWorkflowId()).getState());
        assertTrue(client.jobLookups.isEmpty());
        assertThrows(IllegalStateException.class,
                () -> restarted.start("operator", "approved-source", "duplicate", true));
        var found = successfulPublish(intent);
        found.put("id", "JOB-9876543210");
        client.requestResults.put(intent.getPublishRequestId(), found);
        scheduler.reconcile();
        var finished = store.require(intent.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.TEST_DEPLOYED, finished.getState());
        assertEquals("JOB-9876543210", finished.getPublishJobId());
        assertEquals(java.util.Collections.nCopies(3, intent.getPublishRequestId()), client.requestLookups);
        assertTrue(client.submitted.isEmpty());
    }

    @Test
    void missingBuildStatusCannotCrashTheSchedulerOrLaunchAPublish() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        var started = coordinator.start("operator", "approved-source", "routine release", true);
        var malformed = job(started.getBuildJobId(), "build-release", null, null);
        malformed.put("requestId", started.getBuildRequestId());
        client.jobs.put(started.getBuildJobId(), malformed);
        new SpugTestReleaseRecoveryScheduler(coordinator).reconcile();
        var failed = store.require(started.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, failed.getState());
        assertEquals("BUILD", failed.getFailedStage());
        assertEquals(1, client.submitted.size());
    }

    @Test
    void malformedPublishStatusDoesNotLoseRecoveryOwnershipOnSubsequentPolls() {
        var publishing = startPublish();
        var result = successfulPublish(publishing);
        result.remove("status");
        client.jobs.put(publishing.getPublishJobId(), result);
        var scheduler = new SpugTestReleaseRecoveryScheduler(coordinator);
        scheduler.reconcile();
        scheduler.reconcile();
        var failed = store.require(publishing.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, failed.getState());
        assertEquals("TEST_PUBLISH", failed.getFailedStage());
        assertEquals(2, client.submitted.size());
    }

    @Test
    void missingTechnicalProofRetainsRecoveryResponsibility() {
        SpugTestReleaseRecord publishing = startPublish();
        Map<String, Object> result = successfulPublish(publishing);
        result.remove("technicalChecks");
        client.jobs.put(publishing.getPublishJobId(), result);
        SpugTestReleaseRecord failed = coordinator.reconcile(publishing.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, failed.getState());
        assertEquals("TECHNICAL_VERIFICATION", failed.getFailedStage());
        assertEquals(2, client.submitted.size());
    }

    @Test
    void onlyBoundIndependentRecheckCanCloseFailedLoginAndReleaseLease() {
        var active = startPublish();
        var original = successfulPublish(active);
        original.remove("technicalChecks");
        original.put("status", "failed");
        original.put("currentStep", "technical-login");
        client.jobs.put(active.getPublishJobId(), original);
        var blocked = coordinator.reconcile(active.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, blocked.getState());
        Map<String, Object> receipt = Map.of(
                "version", "TestLoginRecheck/v1", "jobId", "JOB-abcdef1234",
                "originalJobId", active.getPublishJobId(), "requestId", active.getPublishRequestId(),
                "releaseTag", active.getReleaseTag(), "packageSha256", active.getExternalPackageSha256(),
                "manifestSha256", active.getExternalManifestSha256(), "target", "test",
                "checks", Map.of("version", "passed", "upgrade", "passed", "login", "passed"));
        for (String key : receipt.keySet()) {
            Map<String, Object> wrong = new HashMap<>(receipt);
            wrong.put(key, "wrong");
            original.put("testLoginRecheck", wrong);
            assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                    coordinator.reconcile(active.getWorkflowId()).getState(), key);
        }
        original.put("testLoginRecheck", receipt);
        original.put("currentStep", "deploy");
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, coordinator.reconcile(active.getWorkflowId()).getState());
        original.put("currentStep", "technical-login");
        var done = coordinator.reconcile(active.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.TEST_DEPLOYED, done.getState());
        assertEquals("deployed", done.getPreparationStatus());
        assertEquals(active.getPublishJobId(), done.getPublishJobId());
        assertEquals("JOB-abcdef1234", coordinator.get(active.getWorkflowId()).getLoginRecheckJobId());
        assertEquals("failed", original.get("status"));
        assertEquals(done.getVersion(), coordinator.reconcile(active.getWorkflowId()).getVersion());
        assertEquals(2, client.submitted.size());
    }

    private Map<String, Object> successfulPublish(SpugTestReleaseRecord record) {
        Map<String, Object> result = new HashMap<>(job(record.getPublishJobId(), "publish-test",
                "succeeded", record.getReleaseTag()));
        result.put("target", "test");
        result.put("requestId", record.getPublishRequestId());
        result.put("externalPackageBinding", Map.of("buildJobId", record.getBuildJobId(),
                "packageSha256", record.getExternalPackageSha256(), "manifestSha256",
                record.getExternalManifestSha256(), "releaseTag", record.getReleaseTag()));
        result.put("technicalChecks", Map.of("version", "passed", "upgrade", "passed", "login", "passed"));
        return result;
    }

    private SpugTestReleaseRecord startPublish() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        SpugTestReleaseRecord started = coordinator.start("operator", "approved-source", "routine release", true);
        String tag = "2026-12-16-10-11-12";
        Map<String, Object> binding = Map.of("version", "TestBuildPreparation/v1",
                "buildJobId", "JOB-0123456789", "releaseTag", tag, "gitCommit", "a".repeat(40));
        Map<String, Object> completedBuild = new HashMap<>(job("JOB-0123456789", "build-release", "succeeded", null));
        completedBuild.put("releaseTag", tag);
        completedBuild.put("requestId", started.getBuildRequestId());
        completedBuild.put("sourceCommit", "a".repeat(40));
        completedBuild.put("sourceSync", Map.of("status", "passed", "commit", "a".repeat(40), "headPreserved", true));
        completedBuild.put("sealedPackage", Map.of("releaseTag", tag, "gitCommit", "a".repeat(40),
                "packageSha256", "c".repeat(64), "manifestSha256", "d".repeat(64)));
        completedBuild.put("testPreparation", Map.of("status", "prepared", "binding", binding));
        client.jobs.put("JOB-0123456789", completedBuild);
        client.submitResponses.add(job("JOB-9876543210", "publish-test", "running", tag));

        SpugTestReleaseRecord updated = coordinator.reconcile(started.getWorkflowId());

        assertEquals(tag, updated.getReleaseTag());
        assertEquals("c".repeat(64), updated.getExternalPackageSha256());
        assertEquals("d".repeat(64), updated.getExternalManifestSha256());
        assertEquals("JOB-0123456789", updated.getExternalBindingBuildJobId());
        assertEquals("SpugRuntimeControl/v1", updated.getExecutorContractVersion());
        assertEquals(2, client.submitted.size());
        Map<String, Object> publish = client.submitted.get(1);
        assertEquals("JOB-0123456789", publish.get("expectedBuildJobId"));
        assertEquals("c".repeat(64), publish.get("expectedExternalPackageSha256"));
        assertEquals("d".repeat(64), publish.get("expectedExternalManifestSha256"));
        assertEquals(tag, publish.get("releaseTag"));
        return updated;
    }

    @Test
    void recoveryRemainsBlockedUntilOriginalPublishJobProvesTestPreparationWasRecovered() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        SpugTestReleaseRecord started = coordinator.start("operator", "approved-source", "routine release", true);
        String tag = "2026-12-16-10-11-12";
        Map<String, Object> preparation = Map.of("status", "prepared", "binding", Map.of(
                "version", "TestBuildPreparation/v1", "buildJobId", "JOB-0123456789",
                "releaseTag", tag, "gitCommit", "a".repeat(40)));
        Map<String, Object> build = new HashMap<>(job("JOB-0123456789", "build-release", "succeeded", tag));
        build.put("requestId", started.getBuildRequestId());
        build.put("sourceCommit", "a".repeat(40));
        build.put("sourceSync", Map.of("status", "passed", "commit", "a".repeat(40), "headPreserved", true));
        build.put("sealedPackage", Map.of("releaseTag", tag, "gitCommit", "a".repeat(40),
                "packageSha256", "c".repeat(64), "manifestSha256", "d".repeat(64)));
        build.put("testPreparation", preparation);
        client.jobs.put("JOB-0123456789", build);
        client.submitResponses.add(job("JOB-9876543210", "publish-test", "running", tag));
        SpugTestReleaseRecord publishing = coordinator.reconcile(started.getWorkflowId());
        Map<String, Object> publish = new HashMap<>(job("JOB-9876543210", "publish-test", "failed", tag));
        publish.put("requestId", publishing.getPublishRequestId());
        publish.put("target", "test");
        publish.put("externalPackageBinding", Map.of("buildJobId", "JOB-0123456789",
                "packageSha256", "c".repeat(64), "manifestSha256", "d".repeat(64), "releaseTag", tag));
        publish.put("status", "failed");
        publish.put("testPreparation", Map.of("status", "prepared"));
        client.jobs.put("JOB-9876543210", publish);
        SpugTestReleaseRecord isolated = coordinator.reconcile(publishing.getWorkflowId());

        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, isolated.getState());
        assertTrue(new ReleaseWorkflowLease(properties).tryAcquire("test", "legacy-publish",
                properties.getReleaseWorkflow().getLeaseTtl()).isEmpty());
        publish.put("testPreparation", Map.of("status", "recovered"));
        client.jobs.put("JOB-9876543210", publish);
        SpugTestReleaseRecord prepOnly = coordinator.reconcile(isolated.getWorkflowId());
        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, prepOnly.getState());
        publish.put("testEnvironmentRecovery", Map.of("version", "TestEnvironmentRecovery/v1",
                "status", "recovered", "target", "test", "releaseTag", tag,
                "requestId", isolated.getPublishRequestId(), "baselineRestored", true));
        client.jobs.put("JOB-9876543210", publish);

        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED,
                coordinator.reconcile(prepOnly.getWorkflowId()).getState());
        publish.put("testEnvironmentRecovery", Map.of("version", "TestEnvironmentRecovery/v1",
                "status", "recovered", "target", "test", "releaseTag", tag,
                "requestId", isolated.getPublishRequestId(), "baselineRestored", true,
                "recoveryJobId", "JOB-7777777777", "receipt", Map.of("jobId", "JOB-8888888888",
                        "originalJobId", publishing.getPublishJobId(), "phase", "opened",
                        "confirmedByJobId", "JOB-7777777777")));
        SpugTestReleaseRecord closed = coordinator.reconcile(prepOnly.getWorkflowId());

        assertEquals(SpugTestReleaseRecord.State.FAILED, closed.getState());
        var testLease = new ReleaseWorkflowLease(properties).tryAcquire("test", "legacy-publish",
                properties.getReleaseWorkflow().getLeaseTtl());
        assertTrue(testLease.isPresent());
        testLease.orElseThrow().close();
        var buildLease = new ReleaseWorkflowLease(properties).tryAcquire("build", "legacy-build",
                properties.getReleaseWorkflow().getLeaseTtl());
        assertTrue(buildLease.isPresent());
        buildLease.orElseThrow().close();
    }

    @Test
    void knownPublishJobMustMatchOriginalRequestActionTargetTagAndPackageBinding() {
        client.submitResponses.add(job("JOB-0123456789", "build-release", "running", null));
        SpugTestReleaseRecord started = coordinator.start("operator", "approved-source", "routine release", true);
        String tag = "2026-12-16-10-11-12";
        Map<String, Object> build = new HashMap<>(job("JOB-0123456789", "build-release", "succeeded", tag));
        build.put("requestId", started.getBuildRequestId());
        build.put("sourceCommit", "a".repeat(40));
        build.put("sourceSync", Map.of("status", "passed", "commit", "a".repeat(40), "headPreserved", true));
        build.put("sealedPackage", Map.of("releaseTag", tag, "gitCommit", "a".repeat(40),
                "packageSha256", "c".repeat(64), "manifestSha256", "d".repeat(64)));
        build.put("testPreparation", Map.of("status", "prepared", "binding", Map.of(
                "version", "TestBuildPreparation/v1", "buildJobId", "JOB-0123456789",
                "releaseTag", tag, "gitCommit", "a".repeat(40))));
        client.jobs.put("JOB-0123456789", build);
        client.submitResponses.add(job("JOB-9876543210", "publish-test", "running", tag));
        SpugTestReleaseRecord publishing = coordinator.reconcile(started.getWorkflowId());
        Map<String, Object> publish = new HashMap<>(job("JOB-9876543210", "publish-test", "succeeded", tag));
        publish.put("requestId", "other-request");
        publish.put("target", "test");
        publish.put("externalPackageBinding", Map.of("buildJobId", "JOB-0123456789",
                "packageSha256", "c".repeat(64), "manifestSha256", "d".repeat(64), "releaseTag", tag));
        publish.put("technicalChecks", Map.of("version", "passed", "upgrade", "passed", "login", "passed"));
        client.jobs.put("JOB-9876543210", publish);

        SpugTestReleaseRecord isolated = coordinator.reconcile(publishing.getWorkflowId());

        assertEquals(SpugTestReleaseRecord.State.RECOVERY_REQUIRED, isolated.getState());
        assertEquals("SPUG_PUBLISH_PACKAGE_BINDING_MISMATCH", isolated.getErrorCode());
        publish.put("requestId", publishing.getPublishRequestId());
        client.jobs.put("JOB-9876543210", publish);

        SpugTestReleaseRecord deployed = coordinator.reconcile(isolated.getWorkflowId());

        assertEquals(SpugTestReleaseRecord.State.TEST_DEPLOYED, deployed.getState());
        assertEquals("deployed", deployed.getPreparationStatus());
        assertNull(deployed.getCurrentStep());
    }

    private static Map<String, Object> job(String id, String action, String status, String releaseTag) {
        Map<String, Object> value = new HashMap<>();
        value.put("id", id);
        value.put("action", action);
        value.put("status", status);
        value.put("requestId", "request-1234567890");
        if (releaseTag != null) value.put("releaseTag", releaseTag);
        return value;
    }

    private static final class FakeClient implements SpugTestReleaseClient {
        private Runnable beforeSubmitResponse = () -> {};
        private final List<Map<String, Object>> submitted = new ArrayList<>();
        private final List<Map<String, Object>> submitResponses = new ArrayList<>();
        private final Map<String, Map<String, Object>> jobs = new HashMap<>();
        private final Map<String, Map<String, Object>> requestResults = new HashMap<>();
        private final List<String> requestLookups = new ArrayList<>();
        private final List<String> jobLookups = new ArrayList<>();
        private final Map<String, Object> identityOverrides = new HashMap<>();

        @Override
        public Map<String, Object> verifyIdentity() {
            Map<String, Object> identity = new HashMap<>();
            identity.putAll(Map.of("schemaVersion", "ReleaseExecutorIdentity/v1",
                    "contractVersion", "SpugRuntimeControl/v1",
                    "application", Map.of("id", "intruoyi"), "sourceSyncConfigured", true,
                    "requestLookup", true, "reservedTagAllocation", true,
                    "prepareTest", true, "parallelTestPreparation", true,
                    "externalPublishBinding", true));
            identity.putAll(identityOverrides);
            return identity;
        }

        @Override
        public Map<String, Object> submit(String action, Map<String, Object> payload) {
            submitted.add(new HashMap<>(payload));
            beforeSubmitResponse.run();
            Map<String, Object> response = new HashMap<>(submitResponses.remove(0));
            response.put("requestId", payload.get("requestId"));
            response.put("action", action);
            response.put("payload", new HashMap<>(payload));
            if ("publish-test".equals(action)) {
                response.put("target", "test");
                response.put("externalPackageBinding", Map.of(
                        "buildJobId", payload.get("expectedBuildJobId"),
                        "packageSha256", payload.get("expectedExternalPackageSha256"),
                        "manifestSha256", payload.get("expectedExternalManifestSha256"),
                        "releaseTag", payload.get("releaseTag")));
            }
            return response;
        }

        @Override
        public Map<String, Object> findByRequestId(String requestId) {
            requestLookups.add(requestId);
            return requestResults.get(requestId);
        }

        @Override
        public Map<String, Object> getJob(String jobId) {
            jobLookups.add(jobId);
            return jobs.get(jobId);
        }
    }
}
