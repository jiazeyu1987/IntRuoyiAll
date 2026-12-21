package cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStage;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializationCommand;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializationResult;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializer;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportSnapshots;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCandidates;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import jakarta.annotation.Resource;
import com.alibaba.fastjson.JSON;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class MesProductionReleaseManagerStageInitializerImpl
        implements MesProductionReleaseManagerStageInitializer {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi approvalAuthority;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskService workTaskService;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard lifecycleGuard;

    private final MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    private final MesProEdhrBatchExecutionMapper batchExecutionMapper;
    private final MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    private final MesProEdhrWorkTaskMapper workTaskMapper;
    private final MesProductionReleaseRequiredCandidateResolver candidateResolver;
    private final MesProductionReleaseBusinessReadinessService businessReadinessService;
    @Resource private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService audit;
    @Resource private MesProEdhrReleaseServiceImpl releaseFacts;
    @Resource private MesEdhrManagedHandoffMaterialAssociationStore handoffAssociations;
    @Resource private MesEdhrActiveOrderReleaseFactService activeOrderFacts;

    public MesProductionReleaseManagerStageInitializerImpl(
            MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper,
            MesProEdhrBatchExecutionMapper batchExecutionMapper,
            MesProEdhrReleaseTransactionMapper releaseTransactionMapper,
            MesProEdhrWorkTaskMapper workTaskMapper,
            MesProductionReleaseRequiredCandidateResolver candidateResolver,
            MesProductionReleaseBusinessReadinessService businessReadinessService) {
        this.applicationMapper = applicationMapper;
        this.batchExecutionMapper = batchExecutionMapper;
        this.releaseTransactionMapper = releaseTransactionMapper;
        this.workTaskMapper = workTaskMapper;
        this.candidateResolver = candidateResolver;
        this.businessReadinessService = businessReadinessService;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public MesProductionReleaseManagerStageInitializationResult initializeManagerReleaseStage(
            MesProductionReleaseManagerStageInitializationCommand command) {
        requireCommand(command);
        if (command.getReportEvidences() == null || command.getSourceWorkTaskId() == null
                || command.getSourceActorId() == null || command.getSourceExpectedApplicationVersion() == null
                || StrUtil.isBlank(command.getSourceIdempotencyKey()) || StrUtil.isBlank(command.getSourcePayloadHash())
                || !("MANAGED_PQC_APPROVE".equals(command.getSourceMethod()) || "MANAGED_REPORT_COMPLETE".equals(command.getSourceMethod()))
                || ("MANAGED_PQC_APPROVE".equals(command.getSourceMethod()) != isActiveOrderFormalFacts(command))
                || command.getReportEvidences().size() != (isActiveOrderFormalFacts(command) ? 0 : 4))
            throw new IllegalStateException("MANAGER_HANDOFF_SOURCE_DECLARATION_REQUIRED");
        audit.acquireLedgerLock();
        approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        var lockedBatch = batchExecutionMapper.selectByTenantIdAndIdForUpdate(TenantContextHolder.getRequiredTenantId(), command.getBatchExecutionId());
        if (lockedBatch == null || !Objects.equals(lockedBatch.getTenantId(), TenantContextHolder.getRequiredTenantId()))
            throw new IllegalStateException("MANAGER_STAGE_BATCH_REQUIRED");
        lifecycleGuard.requireReleaseAllowed(command.getBatchExecutionId());
        MesProcessPoolActiveOrderReleaseApplicationDO application = applicationMapper.selectById(command.getApplicationId());
        String expectedApplicationStatus = isActiveOrderFormalFacts(command)
                ? MesReleaseFlowStatus.MANAGER_RELEASE_PENDING
                : MesReleaseFlowStatus.REPORT_UPLOAD_PENDING;
        if (application == null
                || !Objects.equals(application.getBatchExecutionId(), command.getBatchExecutionId())
                || !Objects.equals(application.getVersion(), command.getExpectedApplicationVersion())
                || !Objects.equals(application.getApplicationStatus(), expectedApplicationStatus)) {
            throw blocker(application, MesReleaseFlowBlockerType.STATE_VERSION_CONFLICT,
                    "release application changed before manager-stage initialization",
                    isActiveOrderFormalFacts(command)
                            ? "refresh the active-order PQC release receipt before retrying"
                            : "refresh the report completion receipt before retrying");
        }
        String recomputedSnapshotHash = isActiveOrderFormalFacts(command)
                ? application.getReportSnapshotHash()
                : MesProductionReleaseReportSnapshots.hash(application, command.getReportEvidences());
        if (!Objects.equals(recomputedSnapshotHash, command.getReportSnapshotHash())) {
            throw blocker(application, MesReleaseFlowBlockerType.REPORT_SNAPSHOT_CHANGED,
                    "report snapshot changed before manager-stage initialization",
                    isActiveOrderFormalFacts(command)
                            ? "reload and verify the active-order formal fact receipt"
                            : "reload and verify all four completed report evidences");
        }
        MesProEdhrReleaseTransactionDO existingTransaction =
                releaseTransactionMapper.selectCurrentByBatchExecutionId(command.getBatchExecutionId());
        if (existingTransaction != null) {
            existingTransaction = releaseTransactionMapper.selectByIdForUpdate(existingTransaction.getId());
            if (existingTransaction == null
                    || !Objects.equals(existingTransaction.getBatchExecutionId(), command.getBatchExecutionId())
                    || !isStandalonePrecheckStatus(existingTransaction.getReleaseStatus())
                    || existingTransaction.getVersion() == null) {
                throw blocker(application, MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE,
                        "release transaction changed before formal manager-stage promotion",
                        "use the current authoritative release transaction");
            }
        }
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(command.getBatchExecutionId());
        if (batch == null) {
            throw blocker(application, MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE,
                    "release batch execution is missing",
                    "restore the authoritative batch execution before continuing");
        }
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            throw new IllegalStateException("tenantId is required for manager release stage initialization");
        }
        MesProductionReleaseRoleCandidates candidates = candidateResolver.resolveRequiredCandidates(
                tenantId, MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE);
        requireCandidates(application, candidates);
        MesProductionReleaseBusinessReadiness businessReadiness = resolveBusinessReadinessChecks(
                application, batch, isActiveOrderFormalFacts(command));

        MesProEdhrReleaseTransactionDO transaction = buildTransaction(
                batch, application, command.getReportSnapshotHash(), businessReadiness);
        String priorRaw = existingTransaction == null ? null : releaseFacts.captureManagerPriorPrecheck(existingTransaction);
        String priorState = existingTransaction == null ? "ABSENT" : existingTransaction.getReleaseStatus();
        String priorVersion = existingTransaction == null ? null : existingTransaction.getVersion().toString();
        if (existingTransaction != null) {
            transaction.setId(existingTransaction.getId())
                    .setReleaseCode(existingTransaction.getReleaseCode())
                    .setVersion(Math.addExact(existingTransaction.getVersion(), 1));
            if (releaseTransactionMapper.updateById(transaction) != 1) {
                throw new IllegalStateException("standalone precheck promotion failed");
            }
        } else if (releaseTransactionMapper.insert(transaction) != 1 || transaction.getId() == null) {
            throw new IllegalStateException("manager release transaction insert failed");
        }
        MesEdhrVerifiedActiveOrderReleaseFact activeFact = isActiveOrderFormalFacts(command)
                ? activeOrderFacts.require(application.getId(),batch.getId(),command.getReportSnapshotHash()) : null;
        transaction = isActiveOrderFormalFacts(command)
                ? releaseFacts.produceActiveOrderManagerPrecheck(transaction,batch,businessReadiness,activeFact)
                : releaseFacts.produceManagerPrecheck(transaction, batch);
        transaction.setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL);
        if (releaseTransactionMapper.updateById(transaction) != 1) throw new IllegalStateException("manager pending transition failed");
        var material = isActiveOrderFormalFacts(command) ? null : releaseFacts.requireManagerReadyMaterialFact(batch);
        MesProEdhrWorkTaskDO workTask = buildWorkTask(batch, application, transaction, candidates);
        if (workTaskMapper.insert(workTask) != 1 || workTask.getId() == null) {
            throw new IllegalStateException("manager release work task insert failed");
        }
        workTaskService.syncRuntimeTaskEntitlement(workTask);
        appendHandoff(command, application, transaction, workTask, candidates, businessReadiness, material, activeFact, priorRaw, priorState, priorVersion);
        if (isActiveOrderFormalFacts(command)) {
            workTask.setActionUrl("/mes/pro/feedback/edhr-batch-execution?batchExecutionId=" + batch.getId()
                    + "&releaseTransactionId=" + transaction.getId() + "&workTaskId=" + workTask.getId()
                    + "&action=marketRelease");
            if (workTaskMapper.updateById(new MesProEdhrWorkTaskDO().setId(workTask.getId())
                    .setActionUrl(workTask.getActionUrl())) != 1) {
                throw new IllegalStateException("manager release task navigation binding failed");
            }
        }
        return new MesProductionReleaseManagerStageInitializationResult()
                .setReleaseTransactionId(transaction.getId())
                .setManagerReleaseWorkTaskId(workTask.getId())
                .setManagerCandidateSnapshotHash(candidates.candidateSnapshotHash());
    }

    private MesProductionReleaseBusinessReadiness resolveBusinessReadinessChecks(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProEdhrBatchExecutionDO batch,
            boolean activeOrderFormalFacts) {
        MesProductionReleaseBusinessReadiness businessReadiness = activeOrderFormalFacts
                ? businessReadinessService.resolveActiveOrderFormalFactsReadiness(batch, application)
                : businessReadinessService.resolveBusinessReadinessChecks(batch);
        if (businessReadiness.hasBlockingChecks()) {
            if (activeOrderFormalFacts
                    && !MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS.equals(businessReadiness.inspectionStatus())) {
                throw blocker(application, MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED,
                        "必检未完成或缺少正式处置证据，不能放行",
                        "请退回补正，完成检验复核或适用的 QA 正式让步处置后重新提交；附件不能代替检验");
            }
            throw blocker(application, MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE,
                    "business readiness checks block manager-stage initialization",
                    "complete DHR, inspection, deviation, rework, scrap and inventory checks before final release");
        }
        return businessReadiness;
    }

    private void requireCommand(MesProductionReleaseManagerStageInitializationCommand command) {
        if (command == null || command.getApplicationId() == null || command.getBatchExecutionId() == null
                || command.getExpectedApplicationVersion() == null || command.getExpectedApplicationVersion() < 0
                || StrUtil.isBlank(command.getReportSnapshotHash())) {
            throw blocker(null, MesReleaseFlowBlockerType.REPORT_SNAPSHOT_CHANGED,
                    "complete manager-stage command is required",
                    "complete and freeze the release evidence first");
        }
        if (command.getSourceActorId() == null || command.getSourceActorId() <= 0 || command.getSourceWorkTaskId() == null
                || command.getSourceWorkTaskId() <= 0 || command.getSourceExpectedApplicationVersion() == null
                || command.getSourceExpectedApplicationVersion() < 0 || command.getSourceIdempotencyKey() == null
                || command.getSourceIdempotencyKey().isBlank() || command.getSourcePayloadHash() == null
                || !command.getSourcePayloadHash().matches("[0-9a-f]{64}")
                || !Objects.equals(command.getSourceActorId(), cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId())
                || !(isActiveOrderFormalFacts(command) ? "MANAGED_PQC_APPROVE" : "MANAGED_REPORT_COMPLETE").equals(command.getSourceMethod()))
            throw new IllegalStateException("HANDOFF_SOURCE_CONTEXT_REQUIRED");
        if (isActiveOrderFormalFacts(command)) {
            if (!MesProductionReleaseFormalFactSnapshots.isActiveOrderFactsSnapshot(command.getReportSnapshotHash())) {
                throw blocker(null, MesReleaseFlowBlockerType.REPORT_SNAPSHOT_CHANGED,
                        "active-order formal fact snapshot is required",
                        "complete the PQC release receipt from the active-order detail facts first");
            }
            return;
        }
        if (command.getReportEvidences() == null || command.getReportEvidences().size() != 4) {
            throw blocker(null, MesReleaseFlowBlockerType.REPORT_SNAPSHOT_CHANGED,
                    "complete four-report manager-stage command is required",
                    "complete and freeze all four report evidences first");
        }
    }

    private boolean isActiveOrderFormalFacts(MesProductionReleaseManagerStageInitializationCommand command) {
        return command != null && Boolean.TRUE.equals(command.getActiveOrderFormalFacts());
    }

    private void requireCandidates(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProductionReleaseRoleCandidates candidates) {
        if (candidates == null || candidates.roleId() == null
                || !Objects.equals(candidates.roleCode(), MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE)
                || candidates.candidateUserIds().isEmpty() || StrUtil.isBlank(candidates.candidateSnapshotHash())) {
            throw blocker(application, MesReleaseFlowBlockerType.MANAGEMENT_REPRESENTATIVE_ROLE_REQUIRED,
                    "enabled management representative candidates are required",
                    "configure the tenant management representative role and enabled members");
        }
    }

    private boolean isStandalonePrecheckStatus(String status) {
        return MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_REQUIRED.equals(status)
                || MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_FAILED.equals(status)
                || MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED.equals(status);
    }

    private MesProEdhrReleaseTransactionDO buildTransaction(
            MesProEdhrBatchExecutionDO batch,
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            String reportSnapshotHash,
            MesProductionReleaseBusinessReadiness businessReadiness) {
        LocalDateTime now = LocalDateTime.now();
        return new MesProEdhrReleaseTransactionDO()
                .setReleaseCode("EDHR-REL-" + batch.getId() + "-" + application.getId())
                .setBatchExecutionId(batch.getId())
                .setBatchExecutionCode(batch.getBatchExecutionCode())
                .setWorkOrderId(batch.getWorkOrderId())
                .setWorkOrderCode(batch.getWorkOrderCode())
                .setBatchCode(batch.getBatchCode())
                .setProductId(batch.getProductId())
                .setProductCode(batch.getProductCode())
                .setProductName(batch.getProductName())
                .setRouteId(batch.getRouteId())
                .setRouteCode(batch.getRouteCode())
                .setRouteName(batch.getRouteName())
                .setDhrStatus(businessReadiness.dhrStatus())
                .setInspectionStatus(businessReadiness.inspectionStatus())
                .setDeviationStatus(businessReadiness.deviationStatus())
                .setReworkStatus(businessReadiness.reworkStatus())
                .setScrapStatus(businessReadiness.scrapStatus())
                .setInventoryStatus(businessReadiness.inventoryStatus())
                .setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_REQUIRED)
                .setRequiredCheckCount(businessReadiness.requiredCheckCount())
                .setFailedCheckCount(businessReadiness.failedCheckCount())
                .setBlockingCheckCount(businessReadiness.blockingCheckCount())
                .setVersion(1)
                .setRemark(MesProductionReleaseFormalFactSnapshots.isActiveOrderFactsSnapshot(reportSnapshotHash)
                        ? "active order formal fact manager approval"
                        : "production release manager approval");
    }

    private MesProEdhrWorkTaskDO buildWorkTask(
            MesProEdhrBatchExecutionDO batch,
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProEdhrReleaseTransactionDO transaction,
            MesProductionReleaseRoleCandidates candidates) {
        String candidateSnapshot = candidates.candidateUserIds().stream()
                .map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
        return new MesProEdhrWorkTaskDO()
                .setTaskCode("MANAGER-RELEASE-" + application.getId())
                .setTaskType("RELEASE_APPROVE")
                .setBatchExecutionId(batch.getId())
                .setBusinessScopeType("RELEASE_TRANSACTION")
                .setBusinessScopeId(transaction.getId())
                .setWorkOrderId(batch.getWorkOrderId())
                .setWorkOrderCode(batch.getWorkOrderCode())
                .setBatchCode(batch.getBatchCode())
                .setRouteId(batch.getRouteId())
                .setProcessName("管理者代表最终放行")
                .setAssigneeUserId(candidates.candidateUserIds().get(0))
                .setCandidateSourceType("ROLE_GROUP")
                .setCandidateSourceId(candidates.roleId())
                .setCandidateUserSnapshot(candidateSnapshot)
                .setSourceUserId(application.getAppliedBy())
                .setResponsibilitySourceType("ROLE")
                .setResponsibilitySourceKey(candidates.roleCode())
                .setResponsibilitySourceVersion(candidates.candidateSnapshotHash())
                .setResponsibilitySourceDigest(candidates.candidateSnapshotHash())
                .setOwnershipLocked(true)
                .setStatus(MesProEdhrWorkTaskStatus.TODO)
                .setActionUrl("/mes/pro/feedback/edhr-batch-execution/detail?id=" + batch.getId()
                        + "&releaseTransactionId=" + transaction.getId() + "&focus=manager-release")
                .setRemark("管理者代表生产放行待办");
    }

    private MesReleaseFlowBlockerException blocker(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesReleaseFlowBlockerType type,
            String reason,
            String suggestion) {
        return new MesReleaseFlowBlockerException(reason, new MesReleaseFlowFailureRespVO()
                .setStage(MesReleaseFlowStage.SP_4)
                .setCurrentStatus(application == null ? null : application.getApplicationStatus())
                .setBlockers(List.of(new MesReleaseFlowBlocker()
                        .setBlockerType(type)
                        .setObjectType("RELEASE_APPLICATION")
                        .setObjectId(application == null ? null : String.valueOf(application.getId()))
                        .setReason(reason)
                        .setSuggestion(suggestion))));
    }

    private void appendHandoff(MesProductionReleaseManagerStageInitializationCommand c,
            MesProcessPoolActiveOrderReleaseApplicationDO app, MesProEdhrReleaseTransactionDO tx,
            MesProEdhrWorkTaskDO task, MesProductionReleaseRoleCandidates candidates,
            MesProductionReleaseBusinessReadiness readiness,
            cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrVerifiedMaterialGateFact material,
            MesEdhrVerifiedActiveOrderReleaseFact activeFact, String priorRaw, String priorState, String priorVersion) {
        var nodes = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance;
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var request = nodes.objectNode().put("codecVersion", "MES-OC-JSON-V1").put("sourceMethod", c.getSourceMethod())
                .put("tenantId", tenant).put("applicationId", app.getId()).put("batchExecutionId", app.getBatchExecutionId())
                .put("sourceWorkTaskId", c.getSourceWorkTaskId()).put("sourceActorId", c.getSourceActorId())
                .put("sourceExpectedApplicationVersion", c.getSourceExpectedApplicationVersion())
                .put("sourceIdempotencyKey", c.getSourceIdempotencyKey()).put("sourcePayloadHash", c.getSourcePayloadHash())
                .put("initializedApplicationVersion", c.getExpectedApplicationVersion()).put("reportSnapshotHash", c.getReportSnapshotHash());
        var reportHashes = nodes.arrayNode();
        c.getReportEvidences().stream().sorted(java.util.Comparator.comparing(e -> e.getNodeType())).forEach(e ->
                reportHashes.add(nodes.objectNode().put("type", e.getNodeType()).put("ownerHash", cn.hutool.crypto.digest.DigestUtil.sha256Hex(e.toPayloadJson()))));
        request.set("reportEvidenceOwnerHashes", reportHashes);
        var requestEncoded = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationCodec.encodeManagedHandoffRequestV1(request);
        String associationId = java.util.UUID.randomUUID().toString();
        if ((activeFact!=null) != isActiveOrderFormalFacts(c) || (material!=null) == isActiveOrderFormalFacts(c))
            throw new IllegalStateException("MANAGER_HANDOFF_FACT_BRANCH_MISMATCH");
        var payload = nodes.objectNode().put("codecVersion", "MES-OC-JSON-V1")
                .put("associationProtocol", isActiveOrderFormalFacts(c)?"MANAGED_ACTIVE_ORDER_ASSOCIATION_V1":"MANAGED_HANDOFF_MATERIAL_ASSOCIATION_V1").put("associationId", associationId).put("associationVersion", 1)
                .put("tenantId", tenant).put("applicationId", app.getId()).put("batchExecutionId", app.getBatchExecutionId())
                .put("releaseTransactionId", tx.getId()).put("releaseTransactionVersion", tx.getVersion()).put("managerWorkTaskId", task.getId())
                .put("sourceActorId", c.getSourceActorId()).put("sourceWorkTaskId", c.getSourceWorkTaskId())
                .put("sourceExpectedApplicationVersion", c.getSourceExpectedApplicationVersion()).put("initializedApplicationVersion", c.getExpectedApplicationVersion())
                .put("sourceMethod", c.getSourceMethod()).put("sourceIdempotencyKey", c.getSourceIdempotencyKey()).put("sourcePayloadHash", c.getSourcePayloadHash())
                .put("handoffRequestHash", requestEncoded.sha256()).put("reportSnapshotHash", c.getReportSnapshotHash())
                .put("businessReadinessSnapshotJsonRaw", readiness.snapshotJson()).put("businessReadinessSnapshotHash", cn.hutool.crypto.digest.DigestUtil.sha256Hex(readiness.snapshotJson()))
                .put("managerCandidateSnapshotHash", candidates.candidateSnapshotHash()).put("precheckSnapshotHash", cn.hutool.crypto.digest.DigestUtil.sha256Hex(tx.getPrecheckSnapshotJson()));
        var sourceLinks=new java.util.ArrayList<cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation>();
        if(isActiveOrderFormalFacts(c)) {
            var proof=activeFact.completionCreation();
            payload.put("completionSourceRowId",proof.sourceRowId()).put("completionReceiptId",proof.sourceReceiptId())
                .put("completionVersion",proof.sourceVersion()).put("completionReceiptHash",proof.sourceHash())
                .put("sourceSnapshotHash",activeFact.sourceSnapshotHash()).put("completionCreationEventId",proof.creationEventId())
                .put("completionCreationEventHash",proof.creationEventHash()).put("pqcSignatureId",activeFact.pqcSignatureId())
                .put("pqcEvidenceHash",activeFact.pqcEvidenceHash()).put("pqcCreationEventId",activeFact.pqcCreationEventId());
            sourceLinks.add(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","COMPLETION_BACKFILL_RECEIPT",proof.sourceRowId().toString(),proof.sourceVersion(),proof.sourceHash()));
            sourceLinks.add(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","GXP_AUDIT_EVENT",proof.creationEventId().toString(),null,proof.creationEventHash()));
            sourceLinks.add(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SIGNATURE","SIGNATURE",activeFact.pqcSignatureId().toString(),null,activeFact.pqcEvidenceHash()));
        } else {
            var proof=material.provenance();var receipt=material.ownerReceipt();
            payload.put("materialSourceRowId",proof.sourceRowId()).put("materialReceiptId",receipt.getReceiptId()).put("materialVersion",receipt.getVersion())
                .put("materialReceiptHash",receipt.getReceiptHash()).put("materialManifestHash",receipt.getManifestHash()).put("sourceSnapshotHash",receipt.getSourceSnapshotHash())
                .put("materialCreationEventId",proof.creationEventId()).put("materialCreationEventHash",proof.creationEventHash());
            sourceLinks.add(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","EDHR_MATERIAL_GATE_RECEIPT",proof.sourceRowId().toString(),proof.sourceVersion(),proof.sourceHash()));
            sourceLinks.add(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","GXP_AUDIT_EVENT",proof.creationEventId().toString(),null,proof.creationEventHash()));
        }
        var encoded = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationCodec.encodeManagedHandoffAssociation(payload);
        var before = nodes.objectNode().put("codecVersion", "MES-OC-JSON-V1");
        if(priorRaw==null)before.putNull("priorReleaseStateRaw");else before.put("priorReleaseStateRaw", priorRaw);
        var after = nodes.objectNode().put("codecVersion", "MES-OC-JSON-V1").put("associationHash", encoded.sha256()); after.set("associationPayload", payload);
        String key = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationCodec.managedHandoffAuditKey(tenant, app.getId(),
                c.getSourceMethod(), c.getSourceWorkTaskId(), c.getSourceExpectedApplicationVersion(), c.getSourceIdempotencyKey());
        sourceLinks.addAll(List.of(
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SUBJECT","RELEASE_TRANSACTION",tx.getId().toString(),tx.getVersion().toString(),null),
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","RELEASE_APPLICATION",app.getId().toString(),c.getExpectedApplicationVersion().toString(),
                        isActiveOrderFormalFacts(c) ? cn.hutool.crypto.digest.DigestUtil.sha256Hex(c.getReportSnapshotHash()) : c.getReportSnapshotHash()),
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","WORK_TASK",c.getSourceWorkTaskId().toString(),null,c.getSourcePayloadHash()),
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","MANAGER_RELEASE_WORK_TASK",task.getId().toString(),null,candidates.candidateSnapshotHash()),
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE","MANAGED_HANDOFF_MATERIAL_ASSOCIATION",associationId,"1",encoded.sha256())));
        var event = audit.append(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.builder()
                .eventSchemaVersion(2).operationId("mes.market-release.manager-stage.initialize").subjectId("RELEASE_TRANSACTION:"+tx.getId())
                .subjectVersion(tx.getVersion().toString()).reason("正式上游证据移交管理者审批").reasonCode("MES_MANAGER_STAGE_INITIALIZE").reasonSource("SYSTEM")
                .requestId(key).idempotencyKey(key).resultStatus("SUCCESS").sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerStageInitializerImpl#initializeManagerReleaseStage")
                .beforeState(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope.builder().state(priorState).objectVersion(priorVersion)
                        .canonicalJson(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationCodec.encodeDedicatedObject(before).canonicalJson()).build())
                .afterState(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope.builder().state("PENDING_APPROVAL").objectVersion(tx.getVersion().toString())
                        .canonicalJson(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationCodec.encodeDedicatedObject(after).canonicalJson()).build())
                .links(sourceLinks)
                .evidences(List.of(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence("MANAGED_HANDOFF_MATERIAL_ASSOCIATION",associationId,"1",encoded.sha256(),"MANAGER_HANDOFF"))).build());
        handoffAssociations.insert(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesEdhrManagedHandoffMaterialAssociationDO()
                .setTenantId(tenant).setAssociationId(associationId).setApplicationId(app.getId()).setReleaseTransactionId(tx.getId()).setManagerWorkTaskId(task.getId())
                .setSourceMethod(c.getSourceMethod()).setSourceWorkTaskId(c.getSourceWorkTaskId()).setSourceExpectedApplicationVersion(c.getSourceExpectedApplicationVersion())
                .setSourceIdempotencyKey(c.getSourceIdempotencyKey()).setHandoffKey(key).setHandoffRequestJson(requestEncoded.canonicalJson())
                .setAssociationPayloadJson(encoded.canonicalJson()).setAssociationHash(encoded.sha256()),event);
    }
}
