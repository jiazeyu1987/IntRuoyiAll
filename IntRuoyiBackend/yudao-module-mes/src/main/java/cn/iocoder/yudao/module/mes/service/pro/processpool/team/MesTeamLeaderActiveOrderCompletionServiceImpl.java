package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationVerificationService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_NOT_OWNED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PROGRESS_NOT_COMPLETE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_VERSION_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS;

@Service
public class MesTeamLeaderActiveOrderCompletionServiceImpl implements MesTeamLeaderActiveOrderCompletionService {
    @jakarta.annotation.Resource private MesPackagingLeaderAccess packagingAccess;


    private static final String RELEASE_COMPLETION_KEY_PREFIX = "PQC_RELEASE_COMPLETION:";

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderCompletionReceiptMapper receiptMapper;
    private final MesTeamLeaderActiveOrderCompletionProgressPort progressPort;
    private final MesTeamLeaderActiveOrderCompletionBackfillPort backfillPort;
    private final MesTeamLeaderActiveOrderPickListCompletionSourceService pickListCompletionSourceService;
    private final MesActiveOrderTransferTraceService activeOrderTransferTraceService;
    private final MesPqcProcessInspectionAggregationService processInspectionAggregationService;

    @Resource
    private MesEdhrSourceCreationVerificationService creationVerifier;

    @Resource
    private GxpAuditService gxpAuditService;

    @Resource
    private MesReleaseAffectedStateCollector affectedStateCollector;
    @Resource
    private MesFixedTestOrderCompletionSourceInitializer fixedTestCompletionSourceInitializer;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;

    public MesTeamLeaderActiveOrderCompletionServiceImpl(
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProcessPoolActiveOrderCompletionReceiptMapper receiptMapper,
            MesTeamLeaderActiveOrderCompletionProgressPort progressPort,
            MesTeamLeaderActiveOrderCompletionBackfillPort backfillPort,
            MesTeamLeaderActiveOrderPickListCompletionSourceService pickListCompletionSourceService,
            MesActiveOrderTransferTraceService activeOrderTransferTraceService,
            MesPqcProcessInspectionAggregationService processInspectionAggregationService) {
        this.activeOrderMapper = activeOrderMapper;
        this.receiptMapper = receiptMapper;
        this.progressPort = progressPort;
        this.backfillPort = backfillPort;
        this.pickListCompletionSourceService = pickListCompletionSourceService;
        this.activeOrderTransferTraceService = activeOrderTransferTraceService;
        this.processInspectionAggregationService = processInspectionAggregationService;
    }

    @Override
    @Transactional(readOnly = true)
    public MesOrderExceptionView completionExceptions(Long leaderUserId, Long activeOrderId) {
        var order = activeOrderMapper.selectById(activeOrderId);
        if (order == null) throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        if (leaderUserId == null || !(leaderUserId.equals(order.getLeaderUserId())
                || packagingAccess.canAccess(leaderUserId, order))) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_NOT_OWNED, activeOrderId);
        }
        var receipt = receiptMapper.selectByActiveOrderId(activeOrderId);
        if (receipt != null) {
            if (!activeOrderId.equals(receipt.getActiveOrderId())
                    || !java.util.Objects.equals(order.getTenantId(), receipt.getTenantId())
                    || !java.util.Objects.equals(order.getWorkOrderId(), receipt.getWorkOrderId())
                    || !MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt).equals(receipt.getReceiptHash())) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PERSISTENCE_FAILED, activeOrderId);
            }
            return new MesOrderExceptionView(MesOrderException.fromSnapshot(receipt.getFormalSourceSnapshotJson()),
                    receipt.getCompletedAt(), receipt.getCompletedBy(), List.of(), order.getReworkSourceActiveOrderId() != null,
                    List.of(), List.of(), null);
        }
        requireOpenOrder(order);
        var progress = progressPort.preview(leaderUserId, order);
        return new MesOrderExceptionView(collectExceptions(progress,
                pickListCompletionSourceService.previewForCompletion(order)), null, null,
                progress.getOutputCandidates(), order.getReworkSourceActiveOrderId() != null,
                progress.getProductionBlockers(), progress.getLossBlockers(), progress.getSimulationLossReviewKey());
    }

    private static void requireOpenOrder(MesProcessPoolActiveOrderDO order) {
        if (!"ACTIVE".equals(order.getActiveStatus()) || java.util.Set.of("VOIDED", "FROZEN", "CLOSED",
                "CANCELED", "RELEASED", "COMPLETED").contains(java.util.Objects.toString(order.getBusinessStatus(), ""))) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, order.getId(), "ACTIVE_ORDER_NOT_ACTIVE");
        }
    }

    private static List<MesOrderException> collectExceptions(MesTeamLeaderActiveOrderCompletionProgress progress,
                                                              List<MesOrderException> materialIssues) {
        var issues = new java.util.LinkedHashSet<>(progress.getOrderExceptions());
        issues.addAll(materialIssues);
        if (progress.isProductionIncomplete()) {
            issues.add(new MesOrderException(MesOrderException.PRODUCTION_INCOMPLETE, "生产复核进度 "
                    + progress.getProductionProgressPercent().stripTrailingZeros().toPlainString() + "%，按实际数量提交。"));
        }
        if (progress.getInspectionProgressPercent().compareTo(java.math.BigDecimal.valueOf(100)) < 0) {
            issues.add(new MesOrderException(MesOrderException.PQC_INCOMPLETE, "检验进度 "
                    + progress.getInspectionProgressPercent().stripTrailingZeros().toPlainString() + "%，尚有必检内容未完成。"));
        }
        return List.copyOf(issues);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ORDER_COMPLETION_FOR_RELEASE")
    public MesTeamLeaderActiveOrderCompletionResult completeForRelease(
            Long leaderUserId, MesTeamLeaderActiveOrderReleaseApplyCommand request) {
        Long activeOrderId = request.getActiveOrderId();
        String releaseIdempotencyKey = request.getIdempotencyKey();
        Boolean confirmNoReplenishmentInfo = request.getConfirmNoReplenishmentInfo();
        Boolean confirmIncompleteProgress = request.getConfirmIncompleteProgress();
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", leaderUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);

        // Match complete/apply: acquire the audit ledger before order and receipt locks.
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        if (!(java.util.Objects.equals(activeOrder.getLeaderUserId(), leaderUserId) || packagingAccess.canAccess(leaderUserId, activeOrder))) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_NOT_OWNED, activeOrder.getId());
        }
        MesProcessPoolActiveOrderCompletionReceiptDO existing =
                readCompletionReceipt(activeOrder);
        if (existing != null) {
            if (existing.getExpectedVersion() == null || existing.getRequestIdempotencyKey() == null
                    || existing.getRequestIdempotencyKey().isBlank()) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PERSISTENCE_FAILED, activeOrder.getId());
            }
            Boolean recordedConfirmation = confirmNoReplenishmentInfo;
            String recordedSimulationReview = null;
            Long recordedOutputSnapshotId = null;
            boolean recordedWholeOrderRework = false;
            if (existing.getFormalSourceSnapshotJson() != null && !existing.getFormalSourceSnapshotJson().isBlank()) {
                var original = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer
                        .parseExact(existing.getFormalSourceSnapshotJson());
                confirmIncompleteProgress = original.path("confirmIncompleteProgress").asBoolean(false);
                recordedSimulationReview = original.path("simulationLossReviewKey").asText(null);
                var output = original.path("finishedOutput");
                if (output.hasNonNull("snapshotId")) recordedOutputSnapshotId = output.get("snapshotId").asLong();
                recordedWholeOrderRework = output.path("wholeOrderRework").asBoolean(false);
                if (original.path("confirmNoReplenishmentInfo").asBoolean(false)) {
                    recordedConfirmation = true;
                }
            }
            if (existing.getZeroLossConfirmationSnapshot() != null
                    && !existing.getZeroLossConfirmationSnapshot().isBlank()) {
                var confirmation = JsonUtils.parseObject(existing.getZeroLossConfirmationSnapshot(), java.util.Map.class);
                if (Boolean.TRUE.equals(confirmation.get("confirmNoReplenishmentInfo"))) {
                    recordedConfirmation = true;
                }
            }
            return complete(leaderUserId, new MesTeamLeaderActiveOrderCompletionCommand()
                    .setConfirmIncompleteProgress(confirmIncompleteProgress)
                    .setConfirmNoReplenishmentInfo(recordedConfirmation)
                    .setSimulationLossReviewKey(recordedSimulationReview)
                    .setOutputSnapshotId(recordedOutputSnapshotId)
                    .setWholeOrderRework(recordedWholeOrderRework)
                    .setActiveOrderId(activeOrder.getId())
                    .setExpectedVersion(existing.getExpectedVersion())
                    .setIdempotencyKey(existing.getRequestIdempotencyKey()));
        }
        if (releaseIdempotencyKey == null || releaseIdempotencyKey.isBlank()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                    activeOrder.getId(), "RELEASE_IDEMPOTENCY_KEY_REQUIRED");
        }
        return complete(leaderUserId, new MesTeamLeaderActiveOrderCompletionCommand()
                .setConfirmIncompleteProgress(confirmIncompleteProgress)
                .setConfirmNoReplenishmentInfo(confirmNoReplenishmentInfo)
                .setSimulationLossReviewKey(request.getSimulationLossReviewKey())
                .setOutputSnapshotId(request.getOutputSnapshotId())
                .setWholeOrderRework(request.getWholeOrderRework())
                .setActiveOrderId(activeOrder.getId())
                .setExpectedVersion(activeOrder.getVersion())
                .setIdempotencyKey(RELEASE_COMPLETION_KEY_PREFIX
                        + sha256(activeOrder.getId() + "|" + releaseIdempotencyKey)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ORDER_COMPLETION")
    public MesTeamLeaderActiveOrderCompletionResult complete(
            Long leaderUserId, MesTeamLeaderActiveOrderCompletionCommand command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", leaderUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", command == null ? null : command.getActiveOrderId());
        MesWorkflowDiagnostics.reference("expectedVersion", command == null ? null : command.getExpectedVersion());

        validateCommand(command);
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(command.getActiveOrderId());
        if (activeOrder == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, command.getActiveOrderId());
        }
        if (!(java.util.Objects.equals(activeOrder.getLeaderUserId(), leaderUserId) || packagingAccess.canAccess(leaderUserId, activeOrder))) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_NOT_OWNED, activeOrder.getId());
        }
        String requestPayloadHash = sha256(activeOrder.getId() + "|" + command.getExpectedVersion()
                + "|" + command.getIdempotencyKey()
                + (Boolean.TRUE.equals(command.getConfirmNoReplenishmentInfo()) ? "|true" : "")
                + (Boolean.TRUE.equals(command.getConfirmIncompleteProgress()) ? "|confirmIncompleteProgress" : "")
                + (command.getSimulationLossReviewKey() == null ? "" : "|simulationLossReviewKey=" + command.getSimulationLossReviewKey())
                + (command.getOutputSnapshotId() == null ? "" : "|outputSnapshotId=" + command.getOutputSnapshotId())
                + (Boolean.TRUE.equals(command.getWholeOrderRework()) ? "|wholeOrderRework" : ""));
        MesProcessPoolActiveOrderCompletionReceiptDO existingByOrder =
                readCompletionReceipt(activeOrder);
        MesProcessPoolActiveOrderCompletionReceiptDO existingByKey =
                receiptMapper.selectByIdempotencyKey(command.getIdempotencyKey());
        if (existingByOrder != null || existingByKey != null) {
            MesProcessPoolActiveOrderCompletionReceiptDO existing = existingByOrder != null ? existingByOrder : existingByKey;
            if (java.util.Objects.equals(existing.getActiveOrderId(), activeOrder.getId())
                    && java.util.Objects.equals(existing.getRequestIdempotencyKey(), command.getIdempotencyKey())
                    && java.util.Objects.equals(existing.getRequestPayloadHash(), requestPayloadHash)) {
                if (!backfillPort.matchesReceiptSources(leaderUserId, activeOrder, command, existing)) {
                    throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT,
                            activeOrder.getId(), command.getIdempotencyKey());
                }
                creationVerifier.requireCompletionTransactionId(existing.getTenantId(), existing.getId());
                return toResult(existing);
            }
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT, activeOrder.getId(),
                    command.getIdempotencyKey());
        }
        requireOpenOrder(activeOrder);
        if (!java.util.Objects.equals(activeOrder.getVersion(), command.getExpectedVersion())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_VERSION_CONFLICT, activeOrder.getId(),
                    command.getExpectedVersion(), activeOrder.getVersion());
        }

        MesWorkflowDiagnostics.stage("CHECK_DOUBLE_COMPLETION_PROGRESS");
        MesTeamLeaderActiveOrderCompletionProgress progress = progressPort.read(leaderUserId, activeOrder);
        if (progress == null || progress.getProductionProgressPercent() == null
                || progress.getInspectionProgressPercent() == null
                || (!progress.isDoubleComplete() && !Boolean.TRUE.equals(command.getConfirmIncompleteProgress()))) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PROGRESS_NOT_COMPLETE, activeOrder.getId());
        }

        // Never re-sync ERP on an idempotent replay or rebuild historical warnings from current master data.
        MesWorkflowDiagnostics.stage("FREEZE_MATERIAL_SOURCE");
        command.setOrderExceptions(collectExceptions(progress, pickListCompletionSourceService.freezeForCompletion(
                activeOrder, leaderUserId, command.getIdempotencyKey())));
        String affectedRowsBefore = JsonUtils.toJsonString(affectedStateCollector.captureCompletion(
                activeOrder.getId(), activeOrder.getWorkOrderId()));
        MesWorkflowDiagnostics.stage("AGGREGATE_APPROVED_PQC");
        processInspectionAggregationService.aggregateApprovedPqcSubmissionsForActiveOrder(activeOrder.getId(),
                Boolean.TRUE.equals(command.getConfirmIncompleteProgress()), progress.getConcessionTaskIds());
        fixedTestCompletionSourceInitializer.prepare(activeOrder.getWorkOrderId(), leaderUserId);
        MesWorkflowDiagnostics.stage("PREPARE_FORMAL_RECORDS");
        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = backfillPort.prepare(leaderUserId, activeOrder, command);
        if (draft == null || draft.getSourceSnapshotHash() == null || draft.getSourceSnapshotHash().isBlank()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrder.getId(), "SOURCE_SNAPSHOT_HASH");
        }
        validateDraft(activeOrder.getId(), draft);

        draft.setMaterializedBy(leaderUserId);
        MesWorkflowDiagnostics.stage("WRITE_FORMAL_RECORDS");
        backfillPort.write(draft, activeOrder.getId());
        if (draft.getBatchRecordId() == null || draft.getProcessInspectionId() == null
                || (Boolean.TRUE.equals(draft.getHasActualLoss()) && draft.getLossRecordId() == null)
                || (!Boolean.TRUE.equals(draft.getHasActualLoss()) && draft.getLossRecordId() != null)) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PERSISTENCE_FAILED, activeOrder.getId());
        }
        if (command.getOrderExceptions().stream().noneMatch(row -> MesOrderException.PICK_LIST_MISSING.equals(row.code()))) {
            activeOrderTransferTraceService.recordFormalPickListTracesForActiveOrder(activeOrder);
        }
        Integer currentVersion = activeOrder.getVersion() == null ? 0 : activeOrder.getVersion();
        if (activeOrderMapper.markCompleted(activeOrder.getId(), currentVersion, leaderUserId) != 1) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_VERSION_CONFLICT, activeOrder.getId(),
                    currentVersion, currentVersion + 1);
        }
        LocalDateTime completedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        MesProcessPoolActiveOrderCompletionReceiptDO receipt = MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                .activeOrderId(activeOrder.getId())
                .build();
        receipt.setTenantId(activeOrder.getTenantId());
        receipt.setWorkOrderId(activeOrder.getWorkOrderId());
        receipt.setBatchCode(draft.getBatchCode());
        receipt.setRouteId(draft.getRouteId());
        receipt.setRouteVersionId(draft.getRouteVersionId());
        receipt.setLeaderUserId(leaderUserId);
        receipt.setRequestIdempotencyKey(command.getIdempotencyKey());
        receipt.setRequestPayloadHash(requestPayloadHash);
        receipt.setSourceSnapshotHash(draft.getSourceSnapshotHash());
        receipt.setFormalSourceSnapshotJson(draft.getFormalSourceSnapshotJson());
        receipt.setSignatureSnapshotJson(draft.getSignatureSnapshotJson());
        receipt.setExpectedVersion(command.getExpectedVersion());
        receipt.setCompletedVersion(currentVersion + 1);
        receipt.setReceiptStatus(MesProcessPoolActiveOrderCompletionReceiptDO.RECEIPT_STATUS_BACKFILL_SUCCEEDED);
        receipt.setCompletionStatus(MesProcessPoolActiveOrderCompletionReceiptDO.STATUS_SUCCESS);
        receipt.setBatchRecordStatus(draft.getBatchRecordStatus());
        receipt.setProcessInspectionStatus(draft.getProcessInspectionStatus());
        receipt.setBatchRecordId(draft.getBatchRecordId());
        receipt.setProcessInspectionId(draft.getProcessInspectionId());
        receipt.setLossReportStatus(draft.getLossReportStatus());
        receipt.setHasActualLoss(draft.getHasActualLoss());
        receipt.setLossQuantity(draft.getLossQuantity());
        receipt.setLossRecordId(draft.getLossRecordId());
        receipt.setZeroLossConfirmationSnapshot(draft.getZeroLossConfirmationSnapshot());
        receipt.setLossConditionFactsJson(draft.getLossConditionFactsJson());
        receipt.setBatchRecordSourceIdsJson(draft.getBatchRecordSourceIdsJson());
        receipt.setProcessInspectionSourceIdsJson(draft.getProcessInspectionSourceIdsJson());
        receipt.setLossSourceHash(draft.getLossSourceHash());
        receipt.setProvisionHandoff(MesProcessPoolActiveOrderCompletionReceiptDO.PROVISION_HANDOFF_PENDING_FLOW6);
        receipt.setCompletedAt(completedAt);
        receipt.setCompletedBy(leaderUserId);
        receipt.setCreateTime(completedAt);
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        int inserted;
        try {
            MesWorkflowDiagnostics.stage("PERSIST_COMPLETION_RECEIPT");
            inserted = receiptMapper.insert(receipt);
        } catch (org.springframework.dao.DuplicateKeyException conflict) {
            // A different order may concurrently claim the same tenant-scoped key.
            // Reject the entire transaction; do not retry or return another order's receipt.
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT,
                    activeOrder.getId(), command.getIdempotencyKey());
        }
        if (inserted != 1 || receipt.getId() == null || receipt.getId() <= 0) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PERSISTENCE_FAILED, activeOrder.getId());
        }
        MesProcessPoolActiveOrderCompletionReceiptDO persisted =
                receiptMapper.selectByIdAndTenantId(receipt.getId(), receipt.getTenantId());
        if (persisted == null || !java.util.Objects.equals(receipt.getId(), persisted.getId())
                || !java.util.Objects.equals(receipt.getTenantId(), persisted.getTenantId())
                || !java.util.Objects.equals(receipt.getReceiptHash(), persisted.getReceiptHash())
                || !receipt.getReceiptHash().equals(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(persisted))) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_PERSISTENCE_FAILED, activeOrder.getId());
        }
        MesWorkflowDiagnostics.stage("APPEND_COMPLETION_AUDIT");
        GxpAuditAppendResult main = appendCompletionGxpAudit(activeOrder, persisted, affectedRowsBefore, command, progress);
        var proof = creationVerifier.requireCompletionCreation(persisted.getTenantId(), persisted.getId());
        if (!cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled() && (proof == null || !java.util.Objects.equals(main.eventId(), proof.creationEventId())
                || !java.util.Objects.equals(main.eventHash(), proof.creationEventHash()))) {
            throw new IllegalStateException("Completion main audit readback does not match append result");
        }
        creationVerifier.requireCompletionTransactionId(persisted.getTenantId(), persisted.getId());
        handoffService.productionLeaderContinued(activeOrder.getId(), leaderUserId, receipt.getId());
        handoffService.executionCompleted(activeOrder.getId(),leaderUserId,receipt.getId());
        return toResult(receipt);
    }

    private MesProcessPoolActiveOrderCompletionReceiptDO readCompletionReceipt(MesProcessPoolActiveOrderDO order) {
        // The order row is already locked. A completed order has a receipt committed in
        // the same transaction; use a current read for retries even under an outer RR snapshot.
        // Never lock a missing receipt: different orders can share its InnoDB index gap.
        if ("COMPLETED".equals(order.getBusinessStatus()) || "RELEASED".equals(order.getBusinessStatus())) {
            return receiptMapper.selectByActiveOrderIdForUpdate(order.getId());
        }
        return receiptMapper.selectByActiveOrderId(order.getId());
    }

    private GxpAuditAppendResult appendCompletionGxpAudit(MesProcessPoolActiveOrderDO activeOrder,
                                          MesProcessPoolActiveOrderCompletionReceiptDO receipt,
                                          String affectedRowsBefore, MesTeamLeaderActiveOrderCompletionCommand command,
                                          MesTeamLeaderActiveOrderCompletionProgress progress) {
        if (cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled()) return GxpAuditAppendResult.developmentDisabled();
        var affectedManifest = MesCompletionAffectedRowAudit.append(gxpAuditService, receipt, affectedRowsBefore,
                JsonUtils.toJsonString(affectedStateCollector.captureCompletion(activeOrder.getId(), activeOrder.getWorkOrderId())));
        Map<String, Object> before = new java.util.LinkedHashMap<>();
        before.put("activeOrderId", activeOrder.getId());
        before.put("activeStatus", activeOrder.getActiveStatus());
        before.put("businessStatus", activeOrder.getBusinessStatus());
        before.put("version", receipt.getExpectedVersion());
        before.put("affectedRowAuditManifest", affectedManifest);
        Map<String, Object> after = new java.util.LinkedHashMap<>();
        after.put("activeOrderId", receipt.getActiveOrderId());
        after.put("completedVersion", receipt.getCompletedVersion());
        after.put("completionReceiptId", receipt.getId());
        after.put("completionStatus", receipt.getCompletionStatus());
        after.put("confirmIncompleteProgress", Boolean.TRUE.equals(command.getConfirmIncompleteProgress()));
        // 计量选择、整单返工确认和异常均由正式回执的 sourceSnapshotHash 绑定，不能扩展主审计固定字段。
        after.put("productionProgressPercent", progress.getProductionProgressPercent());
        after.put("inspectionProgressPercent", progress.getInspectionProgressPercent());
        after.put("batchRecordStatus", receipt.getBatchRecordStatus());
        after.put("processInspectionStatus", receipt.getProcessInspectionStatus());
        after.put("batchRecordId", receipt.getBatchRecordId());
        after.put("processInspectionId", receipt.getProcessInspectionId());
        after.put("lossReportStatus", receipt.getLossReportStatus());
        // The fixed audit schema distinguishes explicit unknown values from missing fields, even with NON_NULL.
        var explicitNull = com.fasterxml.jackson.databind.node.NullNode.instance;
        after.put("hasActualLoss", receipt.getHasActualLoss() == null ? explicitNull : receipt.getHasActualLoss());
        after.put("lossQuantity", receipt.getLossQuantity() == null ? explicitNull : receipt.getLossQuantity());
        after.put("zeroLossConfirmationSnapshot", receipt.getZeroLossConfirmationSnapshot() == null
                ? explicitNull : receipt.getZeroLossConfirmationSnapshot());
        after.put("sourceSnapshotHash", receipt.getSourceSnapshotHash());
        after.put("completionReceiptHash", receipt.getReceiptHash());
        after.put("affectedRowAuditManifest", affectedManifest);
        List<GxpAuditRelation> links = new java.util.ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                String.valueOf(activeOrder.getId()), String.valueOf(receipt.getCompletedVersion()), null));
        links.add(new GxpAuditRelation("SOURCE", "COMPLETION_RECEIPT",
                String.valueOf(receipt.getId()), String.valueOf(receipt.getCompletedVersion()),
                receipt.getReceiptHash()));
        for (var part : (List<Map<String, Object>>) affectedManifest.get("parts")) {
            links.add(new GxpAuditRelation("SOURCE", "GXP_AUDIT_EVENT", String.valueOf(part.get("eventId")),
                    null, String.valueOf(part.get("eventHash"))));
        }
        if (receipt.getBatchRecordId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "BATCH_RECORD",
                    String.valueOf(receipt.getBatchRecordId()), null, null));
        }
        if (receipt.getProcessInspectionId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "PROCESS_INSPECTION",
                    String.valueOf(receipt.getProcessInspectionId()), null, null));
        }
        if (receipt.getLossRecordId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "LOSS_REPORT",
                    String.valueOf(receipt.getLossRecordId()), null, receipt.getLossSourceHash()));
        }
        GxpAuditAppendResult result = gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId("mes.active-order.complete")
                .subjectId("ACTIVE_ORDER:" + activeOrder.getId())
                .subjectVersion(String.valueOf(receipt.getCompletedVersion()))
                .reason("活跃订单已完成正式回填并生成完工回执")
                .reasonCode("MES_ACTIVE_ORDER_COMPLETE")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state("ACTIVE")
                        .objectVersion(String.valueOf(receipt.getExpectedVersion()))
                        .canonicalJson(JsonUtils.toJsonString(before))
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state("COMPLETED")
                        .objectVersion(String.valueOf(receipt.getCompletedVersion()))
                        .canonicalJson(JsonUtils.toJsonString(after))
                        .build())
                .idempotencyKey("ACTIVE_ORDER_COMPLETE:" + receipt.getId())
                .requestId("MES-ACTIVE-ORDER-COMPLETE:" + receipt.getId())
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.processpool.team."
                        + "MesTeamLeaderActiveOrderCompletionServiceImpl#complete")
                .links(links)
                .evidences(List.of(new GxpAuditEvidence("FORMAL_COMPLETION_RECEIPT",
                        String.valueOf(receipt.getId()), String.valueOf(receipt.getCompletedVersion()),
                        receipt.getReceiptHash(), "COMPLETION")))
                .build());
        if (result == null || result.eventId() == null || result.eventId() <= 0
                || result.ledgerSequence() == null || result.ledgerSequence() <= 0
                || result.eventHash() == null || result.eventHash().isBlank() || result.replayed()) {
            throw new IllegalStateException("Completion main audit did not return a new persisted event binding");
        }
        for (var part : (List<Map<String, Object>>) affectedManifest.get("parts")) {
            if (result.eventId().equals(part.get("eventId"))
                    || result.ledgerSequence() <= ((Number) part.get("ledgerSequence")).longValue()) {
                throw new IllegalStateException("Completion main audit must follow all affected-row events");
            }
        }
        return result;
    }

    private static void validateDraft(Long activeOrderId, MesTeamLeaderActiveOrderCompletionBackfillDraft draft) {
        if (!MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS
                .equals(draft.getBatchRecordStatus())
                || !MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS
                .equals(draft.getProcessInspectionStatus())
                 || draft.getBatchRecordSourceIdsJson() == null || draft.getBatchRecordSourceIdsJson().isBlank()
                 || draft.getProcessInspectionSourceIdsJson() == null
                 || draft.getProcessInspectionSourceIdsJson().isBlank()
                 || draft.getFormalSourceSnapshotJson() == null || draft.getFormalSourceSnapshotJson().isBlank()
                 || draft.getSignatureSnapshotJson() == null || draft.getSignatureSnapshotJson().isBlank()
                || draft.getWorkOrderId() == null || draft.getBatchCode() == null || draft.getBatchCode().isBlank()
                || draft.getRouteId() == null || draft.getRouteVersionId() == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                    "BACKFILL_DRAFT_INCOMPLETE");
        }
        if (MesPendingLossFacts.isPending(draft)) return;
        if (draft.getHasActualLoss() == null || draft.getLossQuantity() == null
                || draft.getLossQuantity().signum() < 0) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                    "LOSS_FACT_INCOMPLETE");
        }
        validateLossConditions(activeOrderId, draft);
        if (draft.getHasActualLoss()) {
            if (!MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_SUCCESS
                    .equals(draft.getLossReportStatus())
                    || draft.getLossQuantity().signum() <= 0
                    || (draft.getLossSourceIdsJson() == null || draft.getLossSourceIdsJson().isBlank())) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                        "LOSS_RECORD_REQUIRED");
            }
        } else if (!MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_NOT_REQUIRED
                .equals(draft.getLossReportStatus())
                || draft.getLossQuantity().signum() != 0
                || draft.getLossRecordId() != null
                || draft.getZeroLossConfirmationSnapshot() == null
                || draft.getZeroLossConfirmationSnapshot().isBlank()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                    "ZERO_LOSS_CONFIRMATION_REQUIRED");
        }
    }

    private static void validateLossConditions(Long activeOrderId,
                                               MesTeamLeaderActiveOrderCompletionBackfillDraft draft) {
        if (draft.getLossConditionFactsJson() == null || draft.getLossConditionFactsJson().isBlank()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                    "LOSS_CONDITION_FACTS_REQUIRED");
        }
        final List<MesTeamLeaderActiveOrderCompletionLossCondition> conditions;
        try {
            conditions = JsonUtils.parseArray(draft.getLossConditionFactsJson(),
                    MesTeamLeaderActiveOrderCompletionLossCondition.class);
        } catch (RuntimeException parseException) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                    "LOSS_CONDITION_FACTS_INVALID");
        }
        if (conditions == null || conditions.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                    "LOSS_CONDITION_FACTS_EMPTY");
        }
        boolean hasActualLoss = false;
        java.math.BigDecimal totalLoss = java.math.BigDecimal.ZERO;
        for (MesTeamLeaderActiveOrderCompletionLossCondition condition : conditions) {
            if (condition == null || condition.getProcessId() == null || condition.getStatus() == null
                    || condition.getSourceHash() == null || condition.getSourceHash().isBlank()
                    || condition.getHasActualLoss() == null || condition.getLossQuantity() == null
                    || condition.getLossQuantity().signum() < 0) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                        "LOSS_CONDITION_FACT_INCOMPLETE");
            }
            if (MesTeamLeaderActiveOrderCompletionLossCondition.BLOCKED.equals(condition.getStatus())) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                        "LOSS_CONDITION_BLOCKED");
            }
            if (MesTeamLeaderActiveOrderCompletionLossCondition.REQUIRED.equals(condition.getStatus())) {
                if (!condition.getHasActualLoss() || condition.getLossQuantity().signum() <= 0) {
                    throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                            "LOSS_CONDITION_REQUIRED_INVALID");
                }
                hasActualLoss = true;
                totalLoss = totalLoss.add(condition.getLossQuantity());
            } else if (MesTeamLeaderActiveOrderCompletionLossCondition.NO_LOSS.equals(condition.getStatus())) {
                if (condition.getHasActualLoss() || condition.getLossQuantity().signum() != 0
                        || condition.getZeroLossConfirmationSnapshot() == null
                        || condition.getZeroLossConfirmationSnapshot().isBlank()) {
                    throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                            "LOSS_CONDITION_NO_LOSS_INVALID");
                }
            } else {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                        "LOSS_CONDITION_STATUS_INVALID");
            }
        }
        if (!java.util.Objects.equals(draft.getHasActualLoss(), hasActualLoss)
                || draft.getLossQuantity().compareTo(totalLoss) != 0) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId,
                    "LOSS_FACT_SUMMARY_MISMATCH");
        }
    }

    private static void validateCommand(MesTeamLeaderActiveOrderCompletionCommand command) {
        if (command == null || command.getActiveOrderId() == null || command.getExpectedVersion() == null
                || command.getIdempotencyKey() == null || command.getIdempotencyKey().isBlank()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                    command == null ? null : command.getActiveOrderId(), "COMMAND_REQUIRED");
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                builder.append(String.format("%02x", item));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 digest is unavailable", exception);
        }
    }

    private static MesTeamLeaderActiveOrderCompletionResult toResult(
            MesProcessPoolActiveOrderCompletionReceiptDO receipt) {
        return new MesTeamLeaderActiveOrderCompletionResult()
                .setActiveOrderId(receipt.getActiveOrderId())
                .setCompletionReceiptId(receipt.getId())
                .setBatchCode(receipt.getBatchCode())
                .setRouteId(receipt.getRouteId())
                .setRouteVersionId(receipt.getRouteVersionId())
                .setReceiptHash(receipt.getReceiptHash())
                .setFlow6ReceiptStatus(MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                .setActiveOrderVersion(receipt.getCompletedVersion())
                .setBatchRecordStatus(receipt.getBatchRecordStatus())
                .setProcessInspectionStatus(receipt.getProcessInspectionStatus())
                .setLossReportStatus(receipt.getLossReportStatus())
                .setHasActualLoss(receipt.getHasActualLoss())
                .setLossQuantity(receipt.getLossQuantity())
                .setProvisionHandoff(receipt.getProvisionHandoff());
    }
}
