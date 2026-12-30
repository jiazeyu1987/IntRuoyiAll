package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditCommand;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditEventType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditRecorder;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowIdempotency;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStage;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseOrderExceptionReader;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseFormalFactSnapshots;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializationCommand;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializationResult;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializer;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleResolutionException;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import jakarta.annotation.Resource;
import com.alibaba.fastjson.JSON;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class MesPqcProductionReleaseServiceImpl implements MesPqcProductionReleaseService {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi approvalAuthority;

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard lifecycleGuard;

    private static final String TASK_TYPE_PQC_RELEASE = "PQC_PRODUCTION_RELEASE";
    private static final String BUSINESS_SCOPE_RELEASE_APPLICATION = "RELEASE_APPLICATION";
    private static final String VIEW_STATUS_PENDING = "PENDING";
    private static final String VIEW_STATUS_COMPLETED = "COMPLETED";
    private static final String VIEW_STATUS_PRODUCTION_RELEASED = "PRODUCTION_RELEASED";
    private static final String VIEW_STATUS_SIGNATURE_FLOW_COMPLETED = "SIGNATURE_FLOW_COMPLETED";
    private static final String VIEW_STATUS_RELEASED = "RELEASED";
    private static final String VIEW_STATUS_VOIDED = "VOIDED";
    private static final String VIEW_STATUS_REWORKED = "REWORKED";
    private static final String VIEW_STATUS_CONCESSION_RELEASED = "CONCESSION_RELEASED";
    private static final Set<String> ACTIVE_TASK_STATUSES = Set.of(
            MesProEdhrWorkTaskStatus.TODO,
            MesProEdhrWorkTaskStatus.DOING,
            MesProEdhrWorkTaskStatus.OVERDUE);
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesProEdhrWorkTaskMapper workTaskMapper;
    private final MesPqcReleaseDossierPort dossierPort;
    private final MesProductionReleaseBatchExecutionPort batchExecutionPort;
    private final MesProductionReleaseManagerStageInitializer managerStageInitializer;
    private final MesReleaseFlowAuditRecorder auditRecorder;
    private final MesProBatchRecordExecutionSignatureService signatureService;
    private final MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    private final MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;
    private final Clock clock;

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesPqcReleaseTraceRecovery traceRecovery;

    @Resource
    private GxpAuditService gxpAuditService;
    @Resource
    private MesProductionReleaseRequiredCandidateResolver candidateResolver;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector affectedStates;

    @Autowired
    public MesPqcProductionReleaseServiceImpl(
            MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper,
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProWorkOrderMapper workOrderMapper,
            MesProEdhrWorkTaskMapper workTaskMapper,
            MesPqcReleaseDossierPort dossierPort,
            MesProductionReleaseBatchExecutionPort batchExecutionPort,
            MesProductionReleaseManagerStageInitializer managerStageInitializer,
            MesReleaseFlowAuditRecorder auditRecorder,
            MesProBatchRecordExecutionSignatureService signatureService,
            MesProEdhrNonconformanceReviewService nonconformanceReviewService,
            MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper) {
        this(applicationMapper, activeOrderMapper, workOrderMapper, workTaskMapper, dossierPort, batchExecutionPort,
                managerStageInitializer, auditRecorder, signatureService, nonconformanceReviewService,
                nonconformanceReviewMapper, Clock.systemUTC());
    }

    public MesPqcProductionReleaseServiceImpl(
            MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper,
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProWorkOrderMapper workOrderMapper,
            MesProEdhrWorkTaskMapper workTaskMapper,
            MesPqcReleaseDossierPort dossierPort,
            MesProductionReleaseBatchExecutionPort batchExecutionPort,
            MesProductionReleaseManagerStageInitializer managerStageInitializer,
            MesReleaseFlowAuditRecorder auditRecorder,
            MesProBatchRecordExecutionSignatureService signatureService,
            MesProEdhrNonconformanceReviewService nonconformanceReviewService,
            MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper,
            Clock clock) {
        this.applicationMapper = applicationMapper;
        this.activeOrderMapper = activeOrderMapper;
        this.workOrderMapper = workOrderMapper;
        this.workTaskMapper = workTaskMapper;
        this.dossierPort = dossierPort;
        this.batchExecutionPort = batchExecutionPort;
        this.managerStageInitializer = managerStageInitializer;
        this.auditRecorder = auditRecorder;
        this.signatureService = signatureService;
        this.nonconformanceReviewService = nonconformanceReviewService;
        this.nonconformanceReviewMapper = nonconformanceReviewMapper;
        this.clock = clock;
    }

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService signatureAuthentication;
    @jakarta.annotation.Resource private org.springframework.transaction.PlatformTransactionManager transactionManager;
    @jakarta.annotation.Resource private MesPqcReleaseAuthenticatedSignatureService authenticatedSignatures;
    @jakarta.annotation.Resource private MesPqcReleaseCorrectionService correctionService;
    @Resource private MesReleaseAttachmentUploadService attachmentUploads;
    @Resource private MesReleaseOrderExceptionReader orderExceptionReader;
    @Resource @org.springframework.context.annotation.Lazy
    private cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService signatureFlows;

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @MesWorkflowOperation("PQC_RELEASE_APPROVE")
    public MesPqcProductionReleaseDecisionResult approve(
            Long actorUserId, MesPqcProductionReleaseApproveCommand command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actorUserId", actorUserId);
        MesWorkflowDiagnostics.reference("applicationId", command == null ? null : command.getApplicationId());
        MesWorkflowDiagnostics.reference("expectedVersion", command == null ? null : command.getExpectedVersion());

        requireApproveCommand(actorUserId, command);
        var tenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        var outcome = signatureAuthentication.authenticate(new cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationRequest(
                tenant, "SYSTEM_USER", actorUserId, actorUserId, java.util.UUID.randomUUID().toString(), command.getSignaturePassword()));
        if (outcome.signer() == null) {
            var failure = blocker(MesReleaseFlowBlockerType.SIGNATURE_AUTHENTICATION_FAILED,
                    null, "SYSTEM_USER", String.valueOf(actorUserId),
                    "签名认证失败：" + outcome.rejectionCode(), "请更正签名认证信息后重新提交");
            // Authentication audit has committed independently; no release decision transaction started.
            attachRejectedDecision(failure, actorUserId, command, "NOT_STARTED");
            throw failure;
        }
        var roleFailure = new java.util.concurrent.atomic.AtomicReference<MesProductionReleaseRoleResolutionException>();
        var decisionFailure = new java.util.concurrent.atomic.AtomicReference<MesReleaseFlowBlockerException>();
        try {
            return new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(status -> {
                MesWorkflowDiagnostics.transaction();
                MesWorkflowDiagnostics.stage("PQC_RELEASE_TRANSACTION");
                try {
                    return approveAuthenticated(actorUserId, command, outcome.signer());
                } catch (CannotAcquireLockException exception) {
                    var conflict = blocker(MesReleaseFlowBlockerType.PQC_RELEASE_LOCK_CONFLICT,
                            null, "RELEASE_APPLICATION", String.valueOf(command.getApplicationId()),
                            "其他操作正在占用生产放行所需的数据", "请刷新列表，确认仍待放行后重新签名");
                    conflict.initCause(exception);
                    decisionFailure.set(conflict);
                    throw conflict;
                } catch (MesProductionReleaseRoleResolutionException exception) {
                    roleFailure.set(exception);
                    throw exception;
                } catch (MesReleaseFlowBlockerException exception) {
                    decisionFailure.set(exception);
                    throw exception;
                }
            });
        } catch (MesReleaseFlowBlockerException exception) {
            // A matching callback failure reaches this point only after rollback completed.
            // Never label commit/after-commit failures as safe to correct and resubmit.
            if (exception != decisionFailure.get()) throw exception;
            attachRejectedDecision(exception, actorUserId, command);
            throw exception;
        } catch (MesProductionReleaseRoleResolutionException exception) {
            // Only a failure from inside the decision callback is a rollback rejection.
            // Exceptions during commit/after-commit must retain uncertain outcome handling.
            if (exception != roleFailure.get()
                    || !MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE.equals(exception.getRoleCode())) {
                throw exception;
            }
        }
        // Only reached after TransactionTemplate successfully rolls back. Rollback failures propagate unchanged.
        var failure = blocker(MesReleaseFlowBlockerType.MANAGEMENT_REPRESENTATIVE_ROLE_REQUIRED,
                null, "SYSTEM_ROLE", roleFailure.get().getRoleCode(), managementRoleBlockerReason(roleFailure.get()),
                "请在权限管理中为当前租户的管理者代表角色分配启用账号，再重新放行");
        attachRejectedDecision(failure, actorUserId, command);
        throw failure;
    }

    private void attachRejectedDecision(MesReleaseFlowBlockerException failure, Long actorUserId,
                                       MesPqcProductionReleaseApproveCommand command) {
        attachRejectedDecision(failure, actorUserId, command, "ROLLED_BACK");
    }

    private void attachRejectedDecision(MesReleaseFlowBlockerException failure, Long actorUserId,
                                       MesPqcProductionReleaseApproveCommand command, String outcome) {
        failure.getFailure().setRejectedDecision(new MesReleaseFlowFailureRespVO.RejectedDecision()
                .setOutcome(outcome).setApplicationId(String.valueOf(command.getApplicationId()))
                .setWorkTaskId(String.valueOf(command.getPqcReleaseWorkTaskId()))
                .setActorId(String.valueOf(actorUserId)).setExpectedVersion(command.getExpectedVersion())
                .setIdempotencyKey(command.getIdempotencyKey())
                .setPayloadHash(decisionPayloadHash("APPROVE", command.getApplicationId(),
                        command.getPqcReleaseWorkTaskId(), command.getExpectedVersion(), actorUserId,
                        StrUtil.trim(command.getApprovalOpinion()))));
    }

    private MesPqcProductionReleaseDecisionResult approveAuthenticated(Long actorUserId,
            MesPqcProductionReleaseApproveCommand command, cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner signer) {
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesWorkflowDiagnostics.stage("SIGNER_REVALIDATE");
        signatureAuthentication.lockAndRevalidate(signer, clock.instant());
        MesWorkflowDiagnostics.stage("TENANT_AUTHORITY_LOCK");
        approvalAuthority.lockTenantApprovalAuthority(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        String idempotencyKey = MesReleaseFlowIdempotency.requireKey(command.getIdempotencyKey());
        String opinion = trimAndValidateOptionalText(command.getApprovalOpinion(), "approvalOpinion");
        String payloadHash = decisionPayloadHash("APPROVE", command.getApplicationId(),
                command.getPqcReleaseWorkTaskId(), command.getExpectedVersion(), actorUserId,
                opinion);
        MesWorkflowDiagnostics.stage("LOCK_APPLICATION_SOURCE");
        LockedDecisionSource source = lockDecisionSource(command.getApplicationId());
        MesProcessPoolActiveOrderReleaseApplicationDO application = source.application();
        if (cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService.eligible(application)
                && signatureFlows.enabled(actorUserId)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "放行设置已变化，请刷新后重新核对");
        }
        MesPqcProductionReleaseDecisionResult replay = replayOrRejectProcessedApplication(
                application, actorUserId, "APPROVE", idempotencyKey, payloadHash);
        if (replay != null) {
            return replay;
        }
        MesProEdhrWorkTaskDO workTask = requireProcessableTask(
                application, command.getPqcReleaseWorkTaskId(), command.getExpectedVersion(), actorUserId);
        if (!cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchProvisioningStatus.BATCH_READY.name()
                .equals(source.provisioningStatus())) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application,
                    "BATCH_EXECUTION", String.valueOf(application.getBatchExecutionId()),
                    "完工批次追溯尚未就绪，不能签署", "请重新打开该任务核对批次来源");
        }
        nonconformanceReviewService.ensureWorkOrderNotFrozen(application.getWorkOrderId(), "PQC放行");
        MesWorkflowDiagnostics.stage("CHECK_NCR_DISPOSITION");
        ensureNoClosedNonconformanceOutcome(application);
        MesWorkflowDiagnostics.stage("LIFECYCLE_GATE");
        lifecycleGuard.requireReleaseAllowed(requireExistingBatchExecutionId(application));

        Long batchExecutionId = requireExistingBatchExecutionId(application);
        Map<String, Object> affectedBefore = affectedStates.capture(
                batchExecutionId, application.getId(), application.getReleaseTransactionId(), null, false);
        MesWorkflowDiagnostics.stage("CREATE_SIGNATURE");
        Long signatureId = authenticatedSignatures.record(signer, batchExecutionId, application.getId(), opinion, payloadHash);
        LocalDateTime decidedAt = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
        String activeOrderFactsSnapshotHash = MesProductionReleaseFormalFactSnapshots.activeOrderFactsSnapshotHash(
                application, "APPROVE", actorUserId, decidedAt);
        MesPqcProductionReleaseDecisionResult result = baseResult(application, workTask)
                .setDecision("APPROVE")
                .setStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING)
                .setBatchExecutionId(batchExecutionId)
                .setSignatureId(signatureId)
                .setBatchRecordEvidenceIds(List.of())
                .setProcessInspectionEvidenceIds(List.of())
                .setProcessInspectionFormCenterInstanceIds(List.of())
                .setLossReportEvidenceIds(List.of())
                .setLossReportFormCenterInstanceIds(List.of())
                .setLossReportFieldAuditIds(List.of())
                .setLossReportFieldAuditHeadHashes(List.of())
                .setReportSnapshotHash(activeOrderFactsSnapshotHash)
                .setVersion(command.getExpectedVersion() + 2)
                .setDecidedBy(actorUserId)
                .setDecidedAt(decidedAt)
                .setDecisionIdempotencyKey(idempotencyKey)
                .setDecisionPayloadHash(payloadHash);
        int updated = applicationMapper.approveFromPending(application.getId(), command.getExpectedVersion(),
                batchExecutionId, actorUserId, decidedAt, activeOrderFactsSnapshotHash,
                JSON.toJSONString(result));
        requireCasSuccess(updated, application);
        requireTaskCompletion(workTaskMapper.completePqcApprovedTask(workTask.getId(), batchExecutionId, decidedAt), application);
        MesProductionReleaseManagerStageInitializationResult managerStage = managerStageInitializer
                .initializeManagerReleaseStage(new MesProductionReleaseManagerStageInitializationCommand()
                        .setApplicationId(application.getId())
                        .setBatchExecutionId(batchExecutionId)
                        .setReportSnapshotHash(activeOrderFactsSnapshotHash)
                        .setReportEvidences(List.of())
                        .setExpectedApplicationVersion(command.getExpectedVersion() + 1)
                        .setActiveOrderFormalFacts(true)
                        .setSourceMethod("MANAGED_PQC_APPROVE").setSourceWorkTaskId(workTask.getId())
                        .setSourceActorId(actorUserId).setSourceExpectedApplicationVersion(command.getExpectedVersion())
                        .setSourceIdempotencyKey(idempotencyKey).setSourcePayloadHash(payloadHash));
        requireManagerHandoff(application, command.getExpectedVersion() + 1,
                activeOrderFactsSnapshotHash, managerStage);
        batchExecutionPort.markReadyForMarketRelease(batchExecutionId, actorUserId);
        attachmentUploads.initialize(applicationMapper.selectById(application.getId()), actorUserId);
        recordDecisionAudit(application, workTask, result, idempotencyKey,
                MesReleaseFlowAuditEventType.PQC_PRODUCTION_RELEASE_APPROVED);
        appendPqcProductionReleaseGxpAudit(application, workTask, result,
                "mes.pqc.production-release.approve",
                "MesPqcProductionReleaseServiceImpl#approve", affectedBefore);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_RELEASE_REJECT")
    public MesPqcProductionReleaseDecisionResult reject(
            Long actorUserId, MesPqcProductionReleaseRejectCommand command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actorUserId", actorUserId);
        MesWorkflowDiagnostics.reference("applicationId", command == null ? null : command.getApplicationId());
        MesWorkflowDiagnostics.reference("expectedVersion", command == null ? null : command.getExpectedVersion());

        requireRejectCommand(actorUserId, command);
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesWorkflowDiagnostics.stage("TENANT_AUTHORITY_LOCK");
        approvalAuthority.lockTenantApprovalAuthority(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        String idempotencyKey = MesReleaseFlowIdempotency.requireKey(command.getIdempotencyKey());
        String reason = StrUtil.trim(command.getRejectReason());
        if (StrUtil.isBlank(reason) || reason.length() > 500) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, null,
                    "REJECT_REASON", null, "rejectReason must contain 1 to 500 characters",
                    "provide the formal PQC rejection reason");
        }
        String payloadHash = decisionPayloadHash("REJECT", command.getApplicationId(),
                command.getPqcReleaseWorkTaskId(), command.getExpectedVersion(), actorUserId, reason);
        MesWorkflowDiagnostics.stage("LOCK_APPLICATION_SOURCE");
        MesProcessPoolActiveOrderReleaseApplicationDO application = lockDecisionSource(command.getApplicationId()).application();
        MesPqcProductionReleaseDecisionResult replay = replayOrRejectProcessedApplication(
                application, actorUserId, "REJECT", idempotencyKey, payloadHash);
        if (replay != null) {
            return replay;
        }
        MesProEdhrWorkTaskDO workTask = requireProcessableTask(
                application, command.getPqcReleaseWorkTaskId(), command.getExpectedVersion(), actorUserId);
        nonconformanceReviewService.ensureWorkOrderNotFrozen(application.getWorkOrderId(), "PQC放行");
        Long batchExecutionId = requireExistingBatchExecutionId(application);
        nonconformanceReviewService.ensureBatchNotFrozen(batchExecutionId, "PQC放行");
        LocalDateTime decidedAt = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
        MesPqcProductionReleaseDecisionResult result = baseResult(application, workTask)
                .setDecision("REJECT")
                .setStatus(MesReleaseFlowStatus.PQC_RELEASE_REJECTED)
                .setRejectReason(reason)
                .setVersion(command.getExpectedVersion() + 1)
                .setDecidedBy(actorUserId)
                .setDecidedAt(decidedAt)
                .setDecisionIdempotencyKey(idempotencyKey)
                .setDecisionPayloadHash(payloadHash);
        int updated = applicationMapper.rejectFromPending(application.getId(), command.getExpectedVersion(),
                actorUserId, decidedAt, reason, JSON.toJSONString(result));
        requireCasSuccess(updated, application);
        requireTaskCompletion(workTaskMapper.completePqcDecisionTask(workTask.getId(), decidedAt, "REJECT"), application);
        correctionService.create(application, actorUserId, reason);
        recordDecisionAudit(application, workTask, result, idempotencyKey,
                MesReleaseFlowAuditEventType.PQC_PRODUCTION_RELEASE_REJECTED);
        appendPqcProductionReleaseGxpAudit(application, workTask, result,
                "mes.pqc.production-release.reject",
                "MesPqcProductionReleaseServiceImpl#reject", null);
        return result;
    }

    private void appendPqcProductionReleaseGxpAudit(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProEdhrWorkTaskDO workTask,
            MesPqcProductionReleaseDecisionResult result,
            String operationId,
            String methodName, Map<String, Object> affectedBefore) {
        String signatureId = result.getSignatureId() == null ? null : String.valueOf(result.getSignatureId());
        Map<String, Object> before = new java.util.LinkedHashMap<>();
        before.put("applicationId", application.getId());
        before.put("status", MesReleaseFlowStatus.PQC_RELEASE_PENDING);
        before.put("version", application.getVersion());
        Map<String, Object> after = new java.util.LinkedHashMap<>();
        after.put("applicationId", application.getId());
        after.put("activeOrderId", application.getActiveOrderId());
        after.put("workOrderId", application.getWorkOrderId());
        after.put("batchCode", application.getBatchCode());
        after.put("batchExecutionId", result.getBatchExecutionId());
        after.put("pqcReleaseWorkTaskId", workTask.getId());
        after.put("decision", result.getDecision());
        after.put("status", result.getStatus());
        after.put("version", result.getVersion());
        after.put("decidedBy", result.getDecidedBy());
        after.put("decidedAt", result.getDecidedAt());
        after.put("rejectReason", result.getRejectReason());
        if ("REJECT".equals(result.getDecision())) {
            after.put("correctionTask", correctionService.find(application.getId()));
        }
        after.put("sourceSnapshotHash", result.getSourceSnapshotHash());
        after.put("reportSnapshotHash", result.getReportSnapshotHash());
        if ("APPROVE".equals(result.getDecision())) {
            before.put("affectedState", Objects.requireNonNull(affectedBefore));
            after.put("affectedState", affectedStates.capture(result.getBatchExecutionId(),
                    application.getId(), null, null, false));
        }
        List<GxpAuditRelation> links = new java.util.ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                String.valueOf(application.getActiveOrderId()), null, null));
        links.add(new GxpAuditRelation("SOURCE", "RELEASE_APPLICATION",
                String.valueOf(application.getId()), String.valueOf(result.getVersion()),
                application.getSourceSnapshotHash()));
        links.add(new GxpAuditRelation("WORK_TASK", "EDHR_WORK_TASK",
                String.valueOf(workTask.getId()), null, null));
        if (result.getBatchExecutionId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "BATCH_EXECUTION",
                    String.valueOf(result.getBatchExecutionId()), null, null));
        }
        if (signatureId != null) {
            links.add(new GxpAuditRelation("SIGNATURE", "SIGNATURE", signatureId, null, null));
        }
        gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId(operationId)
                .subjectId("MES_PQC_RELEASE_APPLICATION:" + application.getId())
                .subjectVersion(String.valueOf(result.getVersion()))
                .reason(result.getRejectReason() == null ? "PQC生产放行已完成正式决策" : result.getRejectReason())
                .reasonCode("APPROVE".equals(result.getDecision())
                        ? "MES_PQC_PRODUCTION_RELEASE_APPROVE" : "MES_PQC_PRODUCTION_RELEASE_REJECT")
                .reasonSource(result.getRejectReason() == null ? "SYSTEM" : "USER")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .objectVersion(String.valueOf(application.getVersion()))
                        .canonicalJson(JsonUtils.toJsonString(before))
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state(result.getStatus())
                        .objectVersion(String.valueOf(result.getVersion()))
                        .canonicalJson(JsonUtils.toJsonString(after))
                        .build())
                .idempotencyKey("PQC_PRODUCTION_RELEASE:" + application.getId() + ":" + result.getDecision())
                .requestId("MES-PQC-PRODUCTION-RELEASE:" + application.getId() + ":" + result.getDecision())
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc."
                        + methodName)
                .signatureRecordId(signatureId)
                .links(links)
                .evidences(List.of(new GxpAuditEvidence("FORMAL_PQC_RELEASE_DECISION",
                        String.valueOf(application.getId()), String.valueOf(result.getVersion()),
                        result.getDecisionPayloadHash(), "PQC_RELEASE")))
                .build());
    }

    @Override
    public MesPqcProductionReleaseDecisionResult prepare(Long actorUserId, Long applicationId, Long workTaskId) {
        var application = requireApplication(actorUserId, applicationId);
        if (!Objects.equals(workTaskId, application.getPqcReleaseWorkTaskId()) || workTaskId == null) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, application,
                    "WORK_TASK", String.valueOf(workTaskId), "任务与当前放行申请不一致", "请刷新放行列表");
        }
        if (!MesReleaseFlowStatus.PQC_RELEASE_PENDING.equals(application.getApplicationStatus())) {
            return get(actorUserId, applicationId);
        }
        var task = requireProcessableTask(application, workTaskId, application.getVersion(), actorUserId);
        requireExistingBatchExecutionId(application);
        if (!traceRecovery.resumeIfMissing(application, actorUserId)) return readDecision(application, task);
        // Re-read the committed graph and current decision, never build a receipt from a retry result.
        return get(actorUserId, applicationId);
    }

    @Override
    public MesPqcProductionReleaseDecisionResult get(Long actorUserId, Long applicationId) {
        var application = requireApplication(actorUserId, applicationId);
        MesProEdhrWorkTaskDO workTask = workTaskMapper.selectById(application.getPqcReleaseWorkTaskId());
        requireFrozenPqcTask(application, workTask, actorUserId);
        return readDecision(application, workTask);
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO requireApplication(Long actorUserId, Long applicationId) {
        if (actorUserId == null || applicationId == null || applicationId <= 0) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, null,
                    "RELEASE_APPLICATION", applicationId == null ? null : String.valueOf(applicationId),
                    "release application query identity is invalid", "provide a valid applicationId");
        }
        MesProcessPoolActiveOrderReleaseApplicationDO application = applicationMapper.selectById(applicationId);
        if (application == null) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, null,
                    "RELEASE_APPLICATION", String.valueOf(applicationId),
                    "production release application does not exist", "query an existing release application");
        }
        return application;
    }

    private MesPqcProductionReleaseDecisionResult readDecision(MesProcessPoolActiveOrderReleaseApplicationDO application,
                                                                MesProEdhrWorkTaskDO workTask) {
        MesPqcProductionReleaseDecisionResult stored = parseStoredDecision(application);
        if (MesReleaseFlowStatus.PQC_APPROVAL_REVOKED.equals(application.getApplicationStatus()) && stored != null) {
            stored.setStatus(application.getApplicationStatus()).setVersion(application.getVersion());
        }
        var result = stored == null ? baseResult(application, workTask)
                .setDecision(application.getPqcDecision())
                .setStatus(application.getApplicationStatus())
                .setRejectReason(application.getPqcRejectReason())
                .setBatchExecutionId(application.getBatchExecutionId())
                .setReportSnapshotHash(application.getReportSnapshotHash())
                .setVersion(application.getVersion())
                .setDecidedBy(application.getPqcDecidedBy())
                .setDecidedAt(application.getPqcDecidedAt()) : stored;
        try {
            return result.setOrderExceptions(orderExceptionReader.read(requireExistingBatchExecutionId(application),
                    application.getActiveOrderId(), application.getWorkOrderId()));
        } catch (MesReleaseOrderExceptionReader.MissingBatchOrigin missing) {
            var failure = blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application,
                    "BATCH_EXECUTION", String.valueOf(application.getBatchExecutionId()),
                    "该批次尚未关联完工来源，不能放行", "请从当前待办重新打开放行，仍失败请核对批次追溯记录");
            failure.initCause(missing);
            throw failure;
        }
    }

    @Override
    public PageResult<MesPqcProductionReleasePageItem> getPqcReleasePage(
            Long actorUserId, MesPqcProductionReleasePageQuery query) {
        requirePqcPageQuery(actorUserId, query);
        // Resolve the tenant's management role once for this page request. Every pending
        // row uses the same tenant and role, including the same configuration blocker.
        String managementBlocker = null;
        if (VIEW_STATUS_PENDING.equals(query.getViewStatus())) {
            try {
                candidateResolver.resolveRequiredCandidates(TenantContextHolder.getRequiredTenantId(),
                        MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE);
            } catch (MesProductionReleaseRoleResolutionException exception) {
                managementBlocker = managementRoleBlockerReason(exception);
            }
        }
        cn.iocoder.yudao.framework.common.pojo.PageParam pageParam =
                new cn.iocoder.yudao.framework.common.pojo.PageParam();
        pageParam.setPageNo(query.getPageNo());
        pageParam.setPageSize(query.getPageSize());
        pageParam.setListFilters(query.getListFilters());
        PageResult<MesProcessPoolActiveOrderReleaseApplicationDO> applicationPage =
                query.getSignedApplicationIds().isEmpty() ? applicationMapper.selectPqcReleasePage(
                        pageParam, TenantContextHolder.getTenantId(), actorUserId, query.getViewStatus(),
                        StrUtil.trim(query.getWorkOrderCode()), StrUtil.trim(query.getBatchCode()),
                        query.getApplicationId(), query.getPqcReleaseWorkTaskId(), managementBlocker)
                : applicationMapper.selectPqcReleasePageWithSignatures(pageParam, TenantContextHolder.getTenantId(),
                        actorUserId, query.getViewStatus(), StrUtil.trim(query.getWorkOrderCode()), StrUtil.trim(query.getBatchCode()),
                        query.getApplicationId(), query.getPqcReleaseWorkTaskId(), managementBlocker, query.getSignedApplicationIds());
        if (applicationPage == null) {
            throw new IllegalStateException("PQC release page query returned no page result");
        }
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications = applicationPage.getList();
        if (applications == null || applications.isEmpty()) {
            return new PageResult<>(List.of(), applicationPage.getTotal());
        }
        Map<Long, MesProEdhrNonconformanceReviewDO> reviewsByApplicationId = new java.util.HashMap<>();
        nonconformanceReviewMapper.selectLatestBySourceIds(
                        MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_RELEASE,
                        applications.stream().map(MesProcessPoolActiveOrderReleaseApplicationDO::getId).toList(),
                        TenantContextHolder.getTenantId())
                .forEach(review -> reviewsByApplicationId.putIfAbsent(review.getSourceId(), review));
        List<Long> unresolvedApplicationIds = applications.stream()
                .filter(application -> !reviewsByApplicationId.containsKey(application.getId()))
                .map(MesProcessPoolActiveOrderReleaseApplicationDO::getId).toList();
        if (!unresolvedApplicationIds.isEmpty()) {
            applicationMapper.selectPqcPageRoundReviews(unresolvedApplicationIds, TenantContextHolder.getTenantId())
                    .forEach(review -> reviewsByApplicationId.put(review.getApplicationId(), review));
        }
        List<MesPqcProductionReleasePageItem> pageRows = new java.util.ArrayList<>();
        for (MesProcessPoolActiveOrderReleaseApplicationDO application : applications) {
            MesProEdhrNonconformanceReviewDO review = reviewsByApplicationId.get(application.getId());
            String viewStatus = (VIEW_STATUS_COMPLETED.equals(query.getViewStatus())
                    || VIEW_STATUS_PRODUCTION_RELEASED.equals(query.getViewStatus()))
                    ? resolveCompletedViewStatus(application, review, query.getSignedApplicationIds()) : query.getViewStatus();
            MesPqcProductionReleasePageItem item = toPageItem(application, review, viewStatus);
            if (VIEW_STATUS_PENDING.equals(viewStatus)) {
                item.setApprovalReady(managementBlocker == null);
                if (managementBlocker != null) {
                    item.setApprovalBlockerReason(managementBlocker)
                            .setApprovalBlockerSuggestion("请为当前租户的管理者代表角色分配启用账号后刷新列表");
                }
            }
            pageRows.add(item);
        }
        return new PageResult<>(pageRows, applicationPage.getTotal());
    }

    private String managementRoleBlockerReason(MesProductionReleaseRoleResolutionException exception) {
        return switch (exception.getReason()) {
            case ROLE_NOT_FOUND, CANDIDATE_EMPTY -> "未配置管理者代表，无法完成生产放行";
            case ROLE_DISABLED -> "管理者代表角色已停用，无法完成生产放行";
            case CANDIDATE_USER_DISABLED -> "管理者代表账号已停用，请调整角色人员";
            case CANDIDATE_USER_NOT_IN_TENANT -> "管理者代表人员不属于当前租户，请调整角色人员";
            case ROLE_NOT_UNIQUE, ROLE_DATA_INCONSISTENT -> "管理者代表角色配置不唯一或数据异常，请检查角色配置";
            case TENANT_CONTEXT_MISMATCH -> "管理者代表角色的租户上下文不一致，无法完成生产放行";
        };
    }

    private void requireApproveCommand(Long actorUserId, MesPqcProductionReleaseApproveCommand command) {
        if (actorUserId == null || command == null || command.getApplicationId() == null
                || command.getApplicationId() <= 0 || command.getPqcReleaseWorkTaskId() == null
                || command.getPqcReleaseWorkTaskId() <= 0 || command.getExpectedVersion() == null
                || command.getExpectedVersion() <= 0 || StrUtil.isBlank(command.getSignaturePassword())) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, null,
                    "PQC_RELEASE_DECISION", null, "PQC approval command is incomplete",
                    "provide applicationId, pqcReleaseWorkTaskId, expectedVersion and signaturePassword");
        }
    }

    private void requirePqcPageQuery(Long actorUserId, MesPqcProductionReleasePageQuery query) {
        if (actorUserId == null || TenantContextHolder.getTenantId() == null || query == null
                || query.getPageNo() == null || query.getPageSize() == null
                || query.getPageNo() <= 0 || query.getPageSize() <= 0
                || !Set.of(VIEW_STATUS_PENDING, VIEW_STATUS_PRODUCTION_RELEASED, VIEW_STATUS_COMPLETED, VIEW_STATUS_RELEASED, VIEW_STATUS_VOIDED,
                        VIEW_STATUS_REWORKED, VIEW_STATUS_CONCESSION_RELEASED).contains(query.getViewStatus())) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, null,
                    "PQC_RELEASE_PAGE", null, "PQC release page query is invalid",
                    "provide a valid authenticated page query and view status");
        }
        if ((query.getApplicationId() == null) != (query.getPqcReleaseWorkTaskId() == null)
                || (query.getApplicationId() != null && query.getApplicationId() <= 0)
                || (query.getPqcReleaseWorkTaskId() != null && query.getPqcReleaseWorkTaskId() <= 0)) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, null,
                    "PQC_RELEASE_PAGE", null, "PQC release exact query identity is invalid",
                    "provide positive applicationId and pqcReleaseWorkTaskId together");
        }
    }

    private void ensureNoClosedNonconformanceOutcome(
            MesProcessPoolActiveOrderReleaseApplicationDO application) {
        List<MesProEdhrNonconformanceReviewDO> reviews = nonconformanceReviewMapper.selectLatestBySourceIds(
                MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_RELEASE, List.of(application.getId()),
                TenantContextHolder.getTenantId());
        if (!reviews.isEmpty() && MesProEdhrNonconformanceReviewService.STATUS_CLOSED
                .equals(reviews.get(0).getReviewStatus())
                && !MesProEdhrNonconformanceReviewService.DISPOSITION_CONCESSION_RELEASE
                .equals(reviews.get(0).getDisposition())) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, application,
                    "NONCONFORMANCE_REVIEW", String.valueOf(reviews.get(0).getId()),
                    "nonconformance review already produced a terminal PQC disposition",
                    "view the disposition in the matching production release status tab");
        }
    }

    private String resolveCompletedViewStatus(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProEdhrNonconformanceReviewDO review, List<Long> completedIds) {
        if ("BATCH_VOIDED".equals(application.getApplicationStatus())) {
            return VIEW_STATUS_VOIDED;
        }
        if (MesReleaseFlowStatus.PQC_APPROVAL_REVOKED.equals(application.getApplicationStatus())) {
            return MesReleaseFlowStatus.PQC_APPROVAL_REVOKED;
        }
        boolean flowCompleted = "PQC_RELEASE_PENDING".equals(application.getApplicationStatus())
                && completedIds.contains(application.getId());
        if (review != null && MesProEdhrNonconformanceReviewService.STATUS_CLOSED.equals(review.getReviewStatus())
                && review.getClosedAt() != null && application.getAppliedAt() != null
                && !review.getClosedAt().isBefore(application.getAppliedAt())) {
            return switch (review.getDisposition()) {
                case "void" -> VIEW_STATUS_VOIDED;
                case "rework" -> VIEW_STATUS_REWORKED;
                case "concession_release" -> flowCompleted ? VIEW_STATUS_SIGNATURE_FLOW_COMPLETED : VIEW_STATUS_CONCESSION_RELEASED;
                default -> throw new IllegalStateException("已处理生产放行记录的处置类型不正确");
            };
        }
        if (flowCompleted) return VIEW_STATUS_SIGNATURE_FLOW_COMPLETED;
        if (Set.of("REPORT_UPLOAD_PENDING", "MANAGER_RELEASE_PENDING", "RELEASED")
                .contains(application.getApplicationStatus())) {
            return VIEW_STATUS_RELEASED;
        }
        throw new IllegalStateException("已处理生产放行记录缺少正式结果");
    }

    private MesPqcProductionReleasePageItem toPageItem(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProEdhrNonconformanceReviewDO review,
            String viewStatus) {
        var batchVoid = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                StrUtil.isBlank(application.getDossierSummaryJson()) ? "{}" : application.getDossierSummaryJson()).path("batchVoid");
        if ("BATCH_VOIDED".equals(application.getApplicationStatus()) && !batchVoid.path("changeEventId").isIntegralNumber()) {
            throw new IllegalStateException("独立批次作废历史缺少正式变更事件");
        }
        return new MesPqcProductionReleasePageItem()
                .setApplicationId(application.getId())
                .setPqcReleaseWorkTaskId(application.getPqcReleaseWorkTaskId())
                .setVersion(application.getVersion())
                .setViewStatus(viewStatus)
                .setApplicationStatus(application.getApplicationStatus())
                .setBatchVoidChangeEventId(batchVoid.path("changeEventId").isIntegralNumber() ? batchVoid.path("changeEventId").longValue() : null)
                .setBatchVoidReason(batchVoid.path("reason").isTextual() ? batchVoid.path("reason").textValue() : null)
                .setActiveOrderId(application.getActiveOrderId())
                .setWorkOrderId(application.getWorkOrderId())
                .setWorkOrderCode(application.getWorkOrderCode())
                .setBatchCode(application.getBatchCode())
                .setProjectCode(application.getProjectCode())
                .setRegulationFileName(application.getRegulationFileName())
                .setProductId(application.getProductId())
                .setBatchExecutionId(application.getBatchExecutionId())
                .setAppliedAt(application.getAppliedAt())
                .setAppliedBy(application.getAppliedBy())
                .setDecidedAt(application.getPqcDecidedAt())
                .setDecidedBy(application.getPqcDecidedBy())
                .setUnderReview(review != null && MesProEdhrNonconformanceReviewService.STATUS_PENDING_REVIEW
                        .equals(review.getReviewStatus()))
                .setNonconformanceReviewId(review == null ? null : review.getId())
                .setNonconformanceDisposition(review == null ? null : review.getDisposition())
                .setNonconformanceReason(review == null ? null : review.getNonconformanceReason())
                .setNonconformanceClosedAt(review == null ? null : review.getClosedAt());
    }

    private void requireRejectCommand(Long actorUserId, MesPqcProductionReleaseRejectCommand command) {
        if (actorUserId == null || command == null || command.getApplicationId() == null
                || command.getApplicationId() <= 0 || command.getPqcReleaseWorkTaskId() == null
                || command.getPqcReleaseWorkTaskId() <= 0 || command.getExpectedVersion() == null
                || command.getExpectedVersion() <= 0) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, null,
                    "PQC_RELEASE_DECISION", null, "PQC rejection command is incomplete",
                    "provide applicationId, pqcReleaseWorkTaskId and expectedVersion");
        }
    }

    private String trimAndValidateOptionalText(String value, String fieldName) {
        String trimmed = StrUtil.trim(value);
        if (trimmed != null && trimmed.length() > 500) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, null,
                    "PQC_RELEASE_DECISION", null, fieldName + " exceeds 500 characters",
                    "shorten " + fieldName + " to at most 500 characters");
        }
        return trimmed;
    }

    private MesProcessPoolActiveOrderDO requireActiveOrderForUpdate(Long activeOrderId) {
        if (activeOrderId == null || activeOrderId <= 0) {
            throw blocker(MesReleaseFlowBlockerType.AUTHORITATIVE_RECEIPT_CONTEXT_REQUIRED, null,
                    "ACTIVE_ORDER", activeOrderId == null ? null : String.valueOf(activeOrderId),
                    "缺少正式活跃订单来源",
                    "provide the release application's formal activeOrderId");
        }
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null) {
            throw blocker(MesReleaseFlowBlockerType.AUTHORITATIVE_RECEIPT_CONTEXT_REQUIRED, null,
                    "ACTIVE_ORDER", String.valueOf(activeOrderId),
                    "正式活跃订单来源不存在",
                    "use the active order referenced by the release application");
        }
        return activeOrder;
    }

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper contentBatchMapper;
    private LockedDecisionSource lockDecisionSource(Long applicationId) {
        // The first read locates the formal identity only; decisions use the locked rows below.
        MesProcessPoolActiveOrderReleaseApplicationDO source = applicationMapper.selectById(applicationId);
        if (source == null) {
            throw blocker(MesReleaseFlowBlockerType.LEGACY_RELEASE_APPLICATION_MIGRATION_REQUIRED, null,
                    "RELEASE_APPLICATION", String.valueOf(applicationId),
                    "release application is missing", "query an existing release application");
        }
        var batch = contentBatchMapper.selectByTenantIdAndIdForUpdate(TenantContextHolder.getRequiredTenantId(), requireExistingBatchExecutionId(source));
        if (batch == null || !Objects.equals(batch.getTenantId(), TenantContextHolder.getRequiredTenantId()))
            throw new IllegalStateException("PQC_RELEASE_BATCH_REQUIRED");
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrderForUpdate(source.getActiveOrderId());
        if (source.getWorkOrderId() == null || !Objects.equals(source.getWorkOrderId(), activeOrder.getWorkOrderId())) {
            throw blocker(MesReleaseFlowBlockerType.AUTHORITATIVE_RECEIPT_CONTEXT_REQUIRED, source,
                    "ACTIVE_ORDER", String.valueOf(source.getActiveOrderId()),
                    "release application and active order have different work order identities",
                    "reload the authoritative application source");
        }
        // Acquire the work order row before the application, without applying mutable freeze guards.
        // Successful decision replays must remain readable after a later NCR freezes the work order.
        MesProWorkOrderDO workOrder = workOrderMapper.selectByIdForUpdate(source.getWorkOrderId());
        if (workOrder == null) {
            throw blocker(MesReleaseFlowBlockerType.AUTHORITATIVE_RECEIPT_CONTEXT_REQUIRED, source,
                    "WORK_ORDER", String.valueOf(source.getWorkOrderId()),
                    "release application's formal work order does not exist",
                    "reload the authoritative application source");
        }
        MesProcessPoolActiveOrderReleaseApplicationDO application = requireApplicationForUpdate(applicationId);
        if (!Objects.equals(application.getActiveOrderId(), activeOrder.getId())
                || !Objects.equals(requireExistingBatchExecutionId(application), batch.getId())
                || !Objects.equals(application.getWorkOrderId(), workOrder.getId())) {
            throw blocker(MesReleaseFlowBlockerType.STATE_VERSION_CONFLICT, application,
                    "RELEASE_APPLICATION", String.valueOf(applicationId),
                    "release application source changed while acquiring its locks",
                    "reload the authoritative application source");
        }
        return new LockedDecisionSource(application, activeOrder, batch.getProvisioningStatus());
    }

    /** Administrative personnel handover; the caller owns document validation and its audit transaction. */
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_RELEASE_HANDOVER")
    public void lifecycleHandover(Long taskId, Long previous, Long recipient, String reason) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("taskId", taskId);

        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        var observed = workTaskMapper.selectById(taskId);
        if (observed == null || !BUSINESS_SCOPE_RELEASE_APPLICATION.equals(observed.getBusinessScopeType()))
            throw new IllegalStateException("PQC_RELEASE_TASK_REQUIRED");
        MesWorkflowDiagnostics.stage("LOCK_APPLICATION_SOURCE");
        var source = lockDecisionSource(observed.getBusinessScopeId());
        var application = source.application();
        var task = workTaskMapper.selectByIdAndTenantForUpdate(taskId, TenantContextHolder.getRequiredTenantId());
        MesWorkflowDiagnostics.stage("AUTHORIZE_RELEASE_TASK");
        requireProcessableTask(application, taskId, application.getVersion(), previous);
        if (task == null || Objects.equals(previous,recipient)
                || !"ROLE".equals(task.getResponsibilitySourceType())
                || !MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER.equals(task.getResponsibilitySourceKey())
                || StrUtil.isNotBlank(task.getBpmTaskId())
                || (task.getBatchExecutionId()!=null && !Objects.equals(task.getBatchExecutionId(),application.getBatchExecutionId()))
                || !Objects.equals(task.getWorkOrderId(),application.getWorkOrderId()))
            throw new IllegalStateException("PQC_RELEASE_OWNERSHIP_CHANGED_OR_LOCKED");
        if (!"ACTIVE".equals(source.activeOrder().getActiveStatus())
                || !"COMPLETED".equals(source.activeOrder().getBusinessStatus()))
            throw blocker(MesReleaseFlowBlockerType.STATE_VERSION_CONFLICT, application,
                    "ACTIVE_ORDER", String.valueOf(source.activeOrder().getId()),
                    "PQC责任交接要求订单仍处于活跃且生产已完工状态",
                    "请刷新订单状态，确认正式完工记录及待PQC放行申请后再交接");
        var batch = contentBatchMapper.selectById(application.getBatchExecutionId());
        if (batch == null || batch.getStatus()==null || Set.of(15,40,50,60).contains(batch.getStatus()))
            throw new IllegalStateException("PQC_RELEASE_BATCH_NOT_PROCESSABLE");
        nonconformanceReviewService.ensureWorkOrderNotFrozen(application.getWorkOrderId(), "PQC责任交接");
        nonconformanceReviewService.ensureBatchNotFrozen(application.getBatchExecutionId(), "PQC责任交接");
        if (!candidateResolver.resolveRequiredCandidates(TenantContextHolder.getRequiredTenantId(),
                MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER).candidateUserIds().contains(recipient))
            throw new IllegalStateException("PQC_RELEASE_RECIPIENT_NOT_QUALIFIED");
        var owners = new java.util.LinkedHashSet<>(java.util.Arrays.asList(task.getCandidateUserSnapshot().split(",")));
        owners.removeIf(id -> id.trim().equals(previous.toString()));
        owners.add(recipient.toString());
        var update = new MesProEdhrWorkTaskDO().setId(taskId).setCandidateUserSnapshot(String.join(",", owners))
                .setSourceUserId(previous).setReason(reason).setOwnershipLastTransferredAt(java.time.LocalDateTime.now())
                .setOwnershipLastTransferredBy(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (Objects.equals(task.getAssigneeUserId(),previous)) update.setAssigneeUserId(recipient);
        if (workTaskMapper.updateById(update)!=1) throw new IllegalStateException("PQC_RELEASE_HANDOVER_UPDATE_FAILED");
        if (applicationMapper.update(new MesProcessPoolActiveOrderReleaseApplicationDO().setVersion(application.getVersion()+1),
                new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProcessPoolActiveOrderReleaseApplicationDO>()
                        .eq(MesProcessPoolActiveOrderReleaseApplicationDO::getId,application.getId())
                        .eq(MesProcessPoolActiveOrderReleaseApplicationDO::getVersion,application.getVersion())
                        .eq(MesProcessPoolActiveOrderReleaseApplicationDO::getApplicationStatus,MesReleaseFlowStatus.PQC_RELEASE_PENDING))!=1)
            throw new IllegalStateException("PQC_RELEASE_VERSION_CHANGED");
    }

    private record LockedDecisionSource(MesProcessPoolActiveOrderReleaseApplicationDO application,
                                        MesProcessPoolActiveOrderDO activeOrder, String provisioningStatus) {
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO requireApplicationForUpdate(Long applicationId) {
        MesProcessPoolActiveOrderReleaseApplicationDO application = applicationMapper.selectByIdForUpdate(applicationId);
        if (application == null || !MesReleaseFlowStatus.isPersistentStatus(application.getApplicationStatus())
                || application.getVersion() == null || application.getVersion() <= 0) {
            throw blocker(MesReleaseFlowBlockerType.LEGACY_RELEASE_APPLICATION_MIGRATION_REQUIRED, application,
                    "RELEASE_APPLICATION", String.valueOf(applicationId),
                    "release application is missing or uses a legacy lifecycle",
                    "migrate the application with approved evidence before retrying");
        }
        return application;
    }

    private MesProEdhrWorkTaskDO requireProcessableTask(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            Long workTaskId,
            Integer expectedVersion,
            Long actorUserId) {
        if (!MesReleaseFlowStatus.PQC_RELEASE_PENDING.equals(application.getApplicationStatus())
                || !Objects.equals(expectedVersion, application.getVersion())) {
            throw blocker(MesReleaseFlowBlockerType.STATE_VERSION_CONFLICT, application,
                    "RELEASE_APPLICATION", String.valueOf(application.getId()),
                    "application status or version no longer matches the PQC decision command",
                    "reload the authoritative receipt before deciding");
        }
        if (!Objects.equals(workTaskId, application.getPqcReleaseWorkTaskId())) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, application,
                    "WORK_TASK", String.valueOf(workTaskId), "PQC work task does not belong to the application",
                    "use the frozen PQC work task from the application receipt");
        }
        MesProEdhrWorkTaskDO workTask = workTaskMapper.selectById(workTaskId);
        if (workTask == null || !TASK_TYPE_PQC_RELEASE.equals(workTask.getTaskType())
                || !BUSINESS_SCOPE_RELEASE_APPLICATION.equals(workTask.getBusinessScopeType())
                || !Objects.equals(application.getId(), workTask.getBusinessScopeId())
                || !ACTIVE_TASK_STATUSES.contains(workTask.getStatus())) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, application,
                    "WORK_TASK", String.valueOf(workTaskId), "PQC work task is not processable",
                    "reload the current PQC work task receipt");
        }
        requireAuthorized(application, workTask, actorUserId);
        return workTask;
    }

    private void requireAuthorized(MesProcessPoolActiveOrderReleaseApplicationDO application,
                                   MesProEdhrWorkTaskDO workTask,
                                   Long actorUserId) {
        if (workTask == null || !containsCandidate(workTask.getCandidateUserSnapshot(), actorUserId)) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, application,
                    "WORK_TASK", workTask == null ? null : String.valueOf(workTask.getId()),
                    "current user is not in the frozen PQC candidate snapshot",
                    "use an authorized frozen PQC candidate");
        }
    }

    private void requireFrozenPqcTask(MesProcessPoolActiveOrderReleaseApplicationDO application,
                                      MesProEdhrWorkTaskDO workTask,
                                      Long actorUserId) {
        if (workTask == null
                || !TASK_TYPE_PQC_RELEASE.equals(workTask.getTaskType())
                || !BUSINESS_SCOPE_RELEASE_APPLICATION.equals(workTask.getBusinessScopeType())
                || !Objects.equals(application.getId(), workTask.getBusinessScopeId())
                || !containsCandidate(workTask.getCandidateUserSnapshot(), actorUserId)) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, application,
                    "WORK_TASK", workTask == null ? null : String.valueOf(workTask.getId()),
                    "current user is not in the frozen PQC candidate snapshot",
                    "use an authorized frozen PQC candidate");
        }
    }

    private boolean containsCandidate(String snapshot, Long userId) {
        if (StrUtil.isBlank(snapshot) || userId == null) {
            return false;
        }
        String expected = String.valueOf(userId);
        return List.of(snapshot.split(",")).stream()
                .map(String::trim)
                .anyMatch(expected::equals);
    }

    private Long requireExistingBatchExecutionId(MesProcessPoolActiveOrderReleaseApplicationDO application) {
        Long batchExecutionId = application == null ? null : application.getBatchExecutionId();
        if (batchExecutionId == null || batchExecutionId <= 0) {
            throw blocker(MesReleaseFlowBlockerType.LEGACY_BATCH_EXECUTION_MIGRATION_REQUIRED, application,
                    "BATCH_EXECUTION", null, "release application is missing the P3 batch execution association",
                    "run P3 to push the P2 batch-record facts before PQC release");
        }
        return batchExecutionId;
    }

    private MesPqcReleaseDossierWriteResult requireDossierWrite(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesPqcReleaseDossierWriteResult result) {
        boolean validLossReceipt = result != null
                && (("SUCCESS".equals(result.getLossReportStatus())
                && Boolean.TRUE.equals(result.getHasActualLoss())
                && result.getLossQuantity() != null && result.getLossQuantity().signum() > 0
                && (!empty(result.getLossReportEvidenceIds()) || !empty(result.getLossReportFormCenterInstanceIds()))
                && (empty(result.getLossReportFormCenterInstanceIds())
                    || (!empty(result.getLossReportFieldAuditIds()) && !empty(result.getLossReportFieldAuditHeadHashes()))))
                || ("NOT_REQUIRED".equals(result.getLossReportStatus())
                && Boolean.FALSE.equals(result.getHasActualLoss())
                && result.getLossQuantity() != null && result.getLossQuantity().signum() == 0
                && empty(result.getLossReportEvidenceIds()) && empty(result.getLossReportFormCenterInstanceIds())));
        if (result == null || empty(result.getBatchRecordEvidenceIds())) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application,
                    "RELEASE_DOSSIER", String.valueOf(application.getId()),
                    "formal batch-record mapping must return persistent evidence identifiers",
                    "repair the batch-record mapping before retrying");
        }
        if (empty(result.getProcessInspectionEvidenceIds())
                && empty(result.getProcessInspectionFormCenterInstanceIds())) {
            throw blocker(MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED, application,
                    "RELEASE_DOSSIER", String.valueOf(application.getId()),
                    "formal process-inspection mapping must return persistent evidence identifiers",
                    "repair the process-inspection mapping before retrying");
        }
        if (!validLossReceipt) {
            throw blocker(MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED, application,
                    "RELEASE_DOSSIER", String.valueOf(application.getId()),
                    "formal loss-report mapping must return a consistent status and evidence receipt",
                    "repair the loss-report mapping before retrying");
        }
        return result;
    }

    private MesPqcProductionReleaseDecisionResult baseResult(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProEdhrWorkTaskDO workTask) {
        return new MesPqcProductionReleaseDecisionResult()
                .setApplicationId(application.getId())
                .setPqcReleaseWorkTaskId(workTask == null ? application.getPqcReleaseWorkTaskId() : workTask.getId())
                .setBatchRecordEvidenceIds(List.of())
                .setProcessInspectionEvidenceIds(List.of())
                .setProcessInspectionFormCenterInstanceIds(List.of())
                .setLossReportEvidenceIds(List.of())
                .setLossReportFormCenterInstanceIds(List.of())
                .setLossReportFieldAuditIds(List.of())
                .setLossReportFieldAuditHeadHashes(List.of())
                .setSourceSnapshotHash(application.getSourceSnapshotHash());
    }

    private MesPqcProductionReleaseDecisionResult replayOrRejectProcessedApplication(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            Long actorUserId,
            String decision,
            String idempotencyKey,
            String payloadHash) {
        if (MesReleaseFlowStatus.PQC_RELEASE_PENDING.equals(application.getApplicationStatus())) {
            return null;
        }
        MesProEdhrWorkTaskDO workTask = workTaskMapper.selectById(application.getPqcReleaseWorkTaskId());
        requireFrozenPqcTask(application, workTask, actorUserId);
        MesPqcProductionReleaseDecisionResult stored = parseStoredDecision(application);
        if (MesReleaseFlowStatus.PQC_APPROVAL_REVOKED.equals(application.getApplicationStatus())) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "本轮生产放行已撤销，请刷新后办理新申请");
        }
        if (stored != null && Objects.equals(idempotencyKey, stored.getDecisionIdempotencyKey())) {
            if (Objects.equals(decision, stored.getDecision())
                    && Objects.equals(payloadHash, stored.getDecisionPayloadHash())) {
                return stored;
            }
            throw blocker(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT, application,
                    "IDEMPOTENCY_KEY", idempotencyKey,
                    "idempotency key is already bound to a different PQC decision payload",
                    "query the existing receipt or submit a new key for a new decision");
        }
        throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, application,
                "RELEASE_APPLICATION", String.valueOf(application.getId()),
                "PQC decision is already terminal for this application",
                "query the authoritative decision receipt");
    }

    private MesPqcProductionReleaseDecisionResult parseStoredDecision(
            MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (StrUtil.isBlank(application.getDossierSummaryJson())) {
            return null;
        }
        try {
            return JSON.parseObject(application.getDossierSummaryJson(), MesPqcProductionReleaseDecisionResult.class);
        } catch (RuntimeException exception) {
            throw blocker(MesReleaseFlowBlockerType.LEGACY_RELEASE_APPLICATION_MIGRATION_REQUIRED, application,
                    "RELEASE_APPLICATION", String.valueOf(application.getId()),
                    "stored PQC decision receipt is invalid",
                    "repair the historical receipt with approved evidence before retrying");
        }
    }

    private void requireCasSuccess(int updated, MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (updated != 1) {
            throw blocker(MesReleaseFlowBlockerType.STATE_VERSION_CONFLICT, application,
                    "RELEASE_APPLICATION", String.valueOf(application.getId()),
                    "PQC decision lost the application version race",
                    "reload the authoritative receipt before deciding");
        }
    }

    private void requireTaskCompletion(int updated, MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (updated != 1) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, application,
                    "WORK_TASK", String.valueOf(application.getPqcReleaseWorkTaskId()),
                    "PQC work task completion lost its status race",
                    "reload the authoritative work task before deciding");
        }
    }

    private void requireManagerHandoff(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            Integer expectedVersion,
            String reportSnapshotHash,
            MesProductionReleaseManagerStageInitializationResult managerStage) {
        if (managerStage == null || managerStage.getReleaseTransactionId() == null
                || managerStage.getManagerReleaseWorkTaskId() == null
                || StrUtil.isBlank(managerStage.getManagerCandidateSnapshotHash())) {
            throw blocker(MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE, application,
                    "MANAGER_RELEASE_STAGE", String.valueOf(application.getId()),
                    "manager release stage receipt is incomplete",
                    "configure the management representative role and retry PQC release");
        }
        int updated = applicationMapper.handoffReportsToManager(application.getId(), expectedVersion,
                reportSnapshotHash, managerStage.getReleaseTransactionId(),
                managerStage.getManagerReleaseWorkTaskId(), managerStage.getManagerCandidateSnapshotHash());
        if (updated != 1) {
            throw blocker(MesReleaseFlowBlockerType.STATE_VERSION_CONFLICT, application,
                    "RELEASE_APPLICATION", String.valueOf(application.getId()),
                    "manager release handoff lost the application version race",
                    "reload the authoritative receipt before deciding");
        }
    }

    private void recordDecisionAudit(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesProEdhrWorkTaskDO workTask,
            MesPqcProductionReleaseDecisionResult result,
            String idempotencyKey,
            String eventType) {
        auditRecorder.record(new MesReleaseFlowAuditCommand()
                .setEventType(eventType)
                .setStage(MesReleaseFlowStage.SP_2)
                .setRequestId(idempotencyKey)
                .setIdempotencyKey(idempotencyKey)
                .setTenantId(TenantContextHolder.getTenantId())
                .setApplicationId(application.getId())
                .setActiveOrderId(application.getActiveOrderId())
                .setWorkTaskId(workTask.getId())
                .setBatchExecutionId(result.getBatchExecutionId())
                .setSignatureId(result.getSignatureId())
                .setFromStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                .setToStatus(result.getStatus())
                .setVersion(result.getVersion())
                .setActorUserId(result.getDecidedBy())
                .setOccurredAt(result.getDecidedAt())
                .setSourceSnapshotHash(result.getSourceSnapshotHash())
                .setResultStatus("SUCCESS"));
    }

    private String decisionPayloadHash(
            String decision, Long applicationId, Long workTaskId, Integer expectedVersion, Long actorUserId,
            String detail) {
        String[] parts = {decision, String.valueOf(applicationId), String.valueOf(workTaskId),
                String.valueOf(expectedVersion), String.valueOf(actorUserId), detail};
        return "APPROVE".equals(decision) ? MesReleaseFlowIdempotency.signedPayloadHash(parts)
                : MesReleaseFlowIdempotency.payloadHash(parts);
    }

    private boolean empty(List<?> values) {
        return values == null || values.isEmpty();
    }

    private <T> List<T> copy(List<T> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    private MesReleaseFlowBlockerException blocker(
            MesReleaseFlowBlockerType type,
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            String objectType,
            String objectId,
            String reason,
            String suggestion) {
        return new MesReleaseFlowBlockerException(reason, new MesReleaseFlowFailureRespVO()
                .setStage(MesReleaseFlowStage.SP_2)
                .setCurrentStatus(application == null ? null : application.getApplicationStatus())
                .setBlockers(List.of(new MesReleaseFlowBlocker()
                        .setBlockerType(type)
                        .setObjectType(objectType)
                        .setObjectId(objectId)
                        .setReason(reason)
                        .setSuggestion(suggestion))));
    }
}
