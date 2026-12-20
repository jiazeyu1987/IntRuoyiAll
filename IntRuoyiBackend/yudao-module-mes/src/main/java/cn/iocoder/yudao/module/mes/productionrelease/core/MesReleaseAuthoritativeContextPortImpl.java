package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFinishedOutputFact;

import cn.iocoder.yudao.module.bpm.approval.content.ApprovalReviewDiagnostics;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentVersions;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceSourcePrecheckRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceabilityRespVO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchExecutionPickListSource;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrVerifiedMaterialSelection;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceSourcePrecheckCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceabilityService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceLinkType;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesEdhrVerifiedCompletionReceiptFact;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderBatchRecordBackfillCommand;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Objects;

/**
 * Loads the final-release evidence from the persisted Flow-4/6/8 owners.
 * The HTTP request only identifies the manager task and signoff; it cannot provide release evidence.
 */
@Service
public class MesReleaseAuthoritativeContextPortImpl implements MesReleaseAuthoritativeContextPort {

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrReleaseMaterialSelectionRegistry materialSelections;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper approvalTasks;
    private final MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    private final MesProEdhrBatchExecutionMapper batchExecutionMapper;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    private final MesProEdhrBatchExecutionOriginMapper originMapper;
    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper;
    private final MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    private final MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort;
    private final ObjectProvider<MesReleaseMaterialGateReceiptPort> materialGateReceiptPort;
    private final MesProEdhrBatchTraceabilityService traceabilityService;

    public MesReleaseAuthoritativeContextPortImpl(
            MesProEdhrReleaseTransactionMapper releaseTransactionMapper,
            MesProEdhrBatchExecutionMapper batchExecutionMapper,
            MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper,
            MesProEdhrBatchExecutionOriginMapper originMapper,
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper,
            MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper,
            MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort,
            ObjectProvider<MesReleaseMaterialGateReceiptPort> materialGateReceiptPort,
            MesProEdhrBatchTraceabilityService traceabilityService) {
        this.releaseTransactionMapper = releaseTransactionMapper;
        this.batchExecutionMapper = batchExecutionMapper;
        this.applicationMapper = applicationMapper;
        this.originMapper = originMapper;
        this.activeOrderMapper = activeOrderMapper;
        this.backfillMapper = backfillMapper;
        this.pickListBindingMapper = pickListBindingMapper;
        this.completionReceiptPort = completionReceiptPort;
        this.materialGateReceiptPort = materialGateReceiptPort;
        this.traceabilityService = traceabilityService;
    }

    @Override
    public MesReleaseFinalizationEvidence require(MesReleaseFinalizationCommand command) {
        return requireInternal(command, command == null || command.isMaterialGateRequired());
    }

    @Override
    public MesReleaseFinalizationEvidence requireWithoutMaterialGate(MesReleaseFinalizationCommand command) {
        return requireInternal(command, false);
    }

    private MesReleaseFinalizationEvidence requireInternal(
            MesReleaseFinalizationCommand command, boolean materialGateRequired) {
        if (command == null || command.getReleaseTransactionId() == null) {
            throw blocker(null, "releaseTransactionId is required");
        }
        ApprovalReviewDiagnostics.checkpoint("VERIFY_PENDING_APPLICATION");
        MesProEdhrReleaseTransactionDO transaction = releaseTransactionMapper
                .selectById(command.getReleaseTransactionId());
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications = applicationMapper
                .selectListByReleaseTransactionId(command.getReleaseTransactionId());
        if (transaction == null || applications.size() > 1
                || !MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL.equals(transaction.getReleaseStatus())) {
            throw blocker(null, "release transaction must uniquely identify a pending release");
        }
        MesProcessPoolActiveOrderReleaseApplicationDO application = applications.isEmpty() ? null : applications.get(0);
        if (application != null) {
            if (!MesReleaseFlowStatus.MANAGER_RELEASE_PENDING.equals(application.getApplicationStatus())
                    || !Objects.equals(transaction.getBatchExecutionId(), application.getBatchExecutionId())) {
                throw blocker(application, "release application and transaction are not pending manager approval");
            }
            requireMatches(command.getReleaseApplicationId(), application.getId(), application, "releaseApplicationId mismatch");
            requireMatches(command.getWorkTaskId(), application.getReleaseApprovalWorkTaskId(), application, "workTaskId mismatch");
        } else if (command.getReleaseApplicationId() != null) {
            throw blocker(null, "GENERAL release cannot identify a managed application");
        }
        requireMatches(command.getBatchExecutionId(), transaction.getBatchExecutionId(), application, "batchExecutionId mismatch");
        Long batchExecutionId = transaction.getBatchExecutionId();
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        ApprovalReviewDiagnostics.checkpoint("VERIFY_BATCH_READINESS");
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(batchExecutionId);
        boolean activeOrderFormalFacts = application != null ? application.getActiveOrderId() != null : command.getActiveOrderId() != null;
        boolean batchProvisioningReady = batch != null
                && "BATCH_READY".equals(batch.getProvisioningStatus())
                && (activeOrderFormalFacts
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_READY_TO_CLOSE)
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED));
        if (batch == null || batch.getStatus() == null
                || (batch.getTenantId() != null && !Objects.equals(batch.getTenantId(), tenantId))
                || !batchProvisioningReady) {
            throw blocker(application, "flow 6 batch execution is not BATCH_READY");
        }
        String entryType = command.getEntryType() != null ? command.getEntryType()
                : command.getOrigin() == null ? null : command.getOrigin().name();
        ApprovalReviewDiagnostics.checkpoint("VERIFY_RELEASE_ORIGIN");
        List<MesProEdhrBatchExecutionOriginDO> allOrigins =
                originMapper.selectListByBatchExecutionId(batchExecutionId);
        String persistedEntryType;
        List<MesProEdhrBatchExecutionOriginDO> origins;
        if (isBlank(entryType)) {
            origins = allOrigins.stream()
                    .filter(origin -> (application == null ? command.getActiveOrderId() : application.getActiveOrderId()) == null
                            ? origin.getActiveOrderId() == null
                            : Objects.equals(origin.getEntryType(), "ACTIVE_ORDER_COMPLETION")
                            && Objects.equals(origin.getActiveOrderId(), application == null ? command.getActiveOrderId() : application.getActiveOrderId()))
                    .toList();
            if (origins.size() != 1) {
                throw blocker(application, "formal Flow 7 origin must uniquely identify the release entry");
            }
            persistedEntryType = origins.get(0).getEntryType();
            entryType = persistedEntryType;
        } else {
            persistedEntryType = MesReleaseOrigin.ACTIVE_ORDER.name().equals(entryType)
                    ? "ACTIVE_ORDER_COMPLETION" : entryType;
            origins = allOrigins.stream()
                .filter(origin -> Objects.equals(origin.getEntryType(), persistedEntryType))
                .filter(origin -> "ACTIVE_ORDER_COMPLETION".equals(persistedEntryType)
                        ? Objects.equals(origin.getActiveOrderId(), application == null ? command.getActiveOrderId() : application.getActiveOrderId())
                        : origin.getActiveOrderId() == null)
                .toList();
        }
        if (origins.size() != 1) {
            throw blocker(application, "formal Flow 7 origin must be unique for the release entry");
        }
        MesProEdhrBatchExecutionOriginDO origin = origins.get(0);
        if (!"ACTIVE_ORDER_COMPLETION".equals(persistedEntryType)) {
            throw blocker(application, "独立凭证功能已删除，请使用活跃订单完工来源");
        }
        ApprovalReviewDiagnostics.checkpoint("TRACE_SOURCE_PRECHECK");
        MesProEdhrBatchTraceSourcePrecheckRespVO source = traceabilityService.resolveSourcePrecheck(
                new MesProEdhrBatchTraceSourcePrecheckCommand().setBatchExecutionId(batchExecutionId));
        requireTracePrecheck(source, origin, batchExecutionId, application);

        ApprovalReviewDiagnostics.checkpoint("VERIFY_APPROVAL_ASSIGNMENT");
        if (command.getWorkTaskId() == null) throw blocker(application, "formal approval task is required");
        var task = approvalTasks.selectById(command.getWorkTaskId());
        var selected = materialSelections.requireCurrentVerified(tenantId, transaction, task, application != null);
        if(selected.activeOrderFact()!=null) {
            if(application==null || !Objects.equals(application.getId(),selected.activeOrderFact().applicationId())
                    || !"ACTIVE_ORDER_COMPLETION".equals(persistedEntryType) || materialGateRequired
                    || command.getMaterialGateReceiptId()!=null || command.getMaterialGateManifestHash()!=null)
                throw blocker(application,"active-order facts cannot be substituted for a four-material assignment");
        } else {
            if (command.getMaterialGateReceiptId() != null && !Objects.equals(command.getMaterialGateReceiptId(), selected.materialFact().ownerReceipt().getReceiptId()))
                throw blocker(application, "material receipt does not match the immutable approval assignment");
            command.setMaterialGateReceiptId(selected.materialFact().ownerReceipt().getReceiptId());
        }
        ApprovalReviewDiagnostics.checkpoint("VERIFY_MATERIAL_GATE");
        MesReleaseMaterialGateReceipt gateReceipt = materialGateRequired
                ? loadMaterialGateReceipt(tenantId, batchExecutionId, command.getMaterialGateReceiptId(),
                source.getSourceSnapshotHash(), application)
                : null;
        MesReleaseFinalizationEvidence evidence = new MesReleaseFinalizationEvidence()
                .setMaterialGateReceipt(gateReceipt);
        if ("ACTIVE_ORDER_COMPLETION".equals(persistedEntryType)) {
            ApprovalReviewDiagnostics.checkpoint("VERIFY_ACTIVE_ORDER");
            MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(origin.getActiveOrderId());
            if (activeOrder == null || origin.getCompletionBackfillReceiptId() == null
                    || origin.getCompletionVersion() == null || isBlank(origin.getSourceSnapshotHash())) {
                throw blocker(application, "formal active-order completion source is incomplete");
            }
            ApprovalReviewDiagnostics.checkpoint("LOAD_COMPLETION_RECEIPT");
            var verified = completionReceiptPort.requireVerifiedByReceiptId(origin.getCompletionBackfillReceiptId(), tenantId);
            MesFlow6CompletionBackfillReceipt flow6Receipt = verified.receipt();
            requireFlow6Receipt(origin, flow6Receipt, application);
            ApprovalReviewDiagnostics.checkpoint("VERIFY_BACKFILLS");
            requireBackfills(origin, flow6Receipt, application);
            ApprovalReviewDiagnostics.checkpoint("LOAD_TRACEABILITY");
            var trace = traceabilityService.getTraceability(batchExecutionId);
            ApprovalReviewDiagnostics.checkpoint("LOAD_PICK_BINDINGS");
            var bindings = pickListBindingMapper.selectListByActiveOrderId(origin.getActiveOrderId());
            CompletionBackfillReceipt completion;
            ApprovalReviewDiagnostics.checkpoint("SELECT_FINAL_PICK_POLICY");
            if (EdhrReleaseContentVersions.MISSING_PICK_V3.equals(command.getApprovalContentPolicyVersion())) {
                requireVerifiedMissingPickList(application, selected, origin, verified, bindings, trace, tenantId);
                ApprovalReviewDiagnostics.checkpoint("PROJECT_MISSING_PICK_RECEIPT");
                completion = toCompletionReceipt(origin, flow6Receipt, List.of()).setVerifiedMissingPickList(true);
            } else {
                if (MesOrderException.PICK_LIST_MISSING.equals(origin.getRelationReason())
                        || (flow6Receipt.getPickListSources() != null && flow6Receipt.getPickListSources().isEmpty())) {
                    throw blocker(application, "missing pick list requires the V3 approval content policy");
                }
                ApprovalReviewDiagnostics.checkpoint("RESOLVE_FORMAL_PICK_BINDINGS");
                completion = toCompletionReceipt(origin, flow6Receipt,
                        resolvePickListSources(origin, bindings, trace, application, tenantId));
            }
            evidence.setCompletionBackfillReceipt(completion);
            var output = MesFinishedOutputFact.fromVerifiedReceipt(flow6Receipt);
            if (completion.getVerifiedSources().productionEmpty() && output != null && output.quantity() != null) {
                throw blocker(application, "finished output cannot be recorded without frozen production events");
            }
            evidence.setFinishedOutput(output);
            ApprovalReviewDiagnostics.checkpoint("BIND_COMMAND_TO_RECEIPT");
            hydrate(command, application, transaction, origin, activeOrder, completion, gateReceipt);
        } else {
            throw blocker(application, "独立凭证功能已删除，请使用活跃订单完工来源");
        }
        return evidence;
    }

    private MesReleaseMaterialGateReceipt loadMaterialGateReceipt(Long tenantId, Long batchExecutionId,
                                                                    String receiptId, String sourceSnapshotHash,
                                                                    MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (materialGateReceiptPort == null) {
            throw blocker(application, "Flow 8 persisted MATERIALS_READY receipt adapter is not wired");
        }
        List<MesReleaseMaterialGateReceiptPort> adapters = materialGateReceiptPort.orderedStream().toList();
        if (adapters.size() != 1) {
            throw blocker(application, "Flow 8 persisted MATERIALS_READY receipt adapter must have exactly one bean");
        }
        MesReleaseMaterialGateReceipt receipt = isBlank(receiptId)
                ? adapters.get(0).getLatestVerified(tenantId, batchExecutionId, sourceSnapshotHash)
                : adapters.get(0).getVerifiedByReceiptId(tenantId, batchExecutionId, receiptId, sourceSnapshotHash);
        if (receipt == null || !receipt.isCompleteFor(batchExecutionId)) {
            throw blocker(application, "Flow 8 persisted receipt is not MATERIALS_READY or is stale");
        }
        return receipt;
    }

    private void requireTracePrecheck(MesProEdhrBatchTraceSourcePrecheckRespVO source,
                                      MesProEdhrBatchExecutionOriginDO origin, Long batchExecutionId,
                                      MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (source == null || !Objects.equals(batchExecutionId, source.getBatchExecutionId())
                || source.getOriginLinkId() == null || isBlank(source.getTraceLinkHash())
                || isBlank(source.getSourceSnapshotHash()) || isBlank(source.getRelationStatus())
                || !("CAPTURED".equalsIgnoreCase(source.getRelationStatus())
                || "BOUND".equalsIgnoreCase(source.getRelationStatus()))
                || "NOT_APPLICABLE".equalsIgnoreCase(source.getRelationStatus())
                || !Objects.equals(source.getSourceSnapshotHash(), origin.getSourceSnapshotHash())) {
            throw blocker(application, "Flow 7 Origin/TraceLink/Manifest mapping is not ready");
        }
    }

    private void hydrate(MesReleaseFinalizationCommand command,
                          MesProcessPoolActiveOrderReleaseApplicationDO application,
                          MesProEdhrReleaseTransactionDO transaction,
                          MesProEdhrBatchExecutionOriginDO origin,
                          MesProcessPoolActiveOrderDO activeOrder,
                          CompletionBackfillReceipt completion,
                          MesReleaseMaterialGateReceipt gate) {
        setOrRequire(command.getReleaseApplicationId(), application == null ? null : application.getId(), application,
                value -> command.setReleaseApplicationId(value), "releaseApplicationId");
        setOrRequire(command.getBatchExecutionId(), transaction.getBatchExecutionId(), application,
                value -> command.setBatchExecutionId(value), "batchExecutionId");
        setOrRequire(command.getWorkOrderId(), origin.getWorkOrderId(), application,
                value -> command.setWorkOrderId(value), "workOrderId");
        setOrRequire(command.getOrigin(), MesReleaseOrigin.ACTIVE_ORDER, application,
                value -> command.setOrigin(value), "origin");
        setOrRequire(command.getEntryType(), "ACTIVE_ORDER_COMPLETION", application,
                value -> command.setEntryType(value), "entryType");
        setOrRequire(command.getActiveOrderId(), origin.getActiveOrderId(), application,
                value -> command.setActiveOrderId(value), "activeOrderId");
        setOrRequire(command.getActiveOrderExpectedVersion(), activeOrder.getVersion(), application,
                value -> command.setActiveOrderExpectedVersion(value), "activeOrderExpectedVersion");
        setOrRequire(command.getPickListBindingId(), completion.getPickListBindingId(), application,
                value -> command.setPickListBindingId(value), "pickListBindingId");
        setOrRequire(command.getPickListId(), completion.getPickListId(), application,
                value -> command.setPickListId(value), "pickListId");
        setOrRequire(command.getPickListSources(), completion.getPickListSources(), application,
                value -> command.setPickListSources(value), "pickListSources");
        setOrRequire(command.getCompletionEventId(), completion.getCompletionEventId(), application,
                value -> command.setCompletionEventId(value), "completionEventId");
        setOrRequire(command.getCompletionBackfillReceiptId(), completion.getReceiptId(), application,
                value -> command.setCompletionBackfillReceiptId(value), "completionBackfillReceiptId");
        setOrRequire(command.getSourceRelation(), "FLOW4_COMPLETION_BACKFILL_RECEIPT", application,
                value -> command.setSourceRelation(value), "sourceRelation");
        setOrRequire(command.getSourceSnapshotHash(), completion.getSourceSnapshotHash(), application,
                value -> command.setSourceSnapshotHash(value), "sourceSnapshotHash");
        setOrRequire(command.getDualProgressCompleted(), !completion.incompleteProgress(), application,
                value -> command.setDualProgressCompleted(value), "dualProgressCompleted");
        setOrRequire(command.getThreeBackfillsSucceeded(), !completion.missingBackfillFacts(), application,
                value -> command.setThreeBackfillsSucceeded(value), "threeBackfillsSucceeded");
        if (gate != null) {
            setOrRequire(command.getMaterialGateReceiptId(), gate.getReceiptId(), application,
                    value -> command.setMaterialGateReceiptId(value), "materialGateReceiptId");
            setOrRequire(command.getMaterialGateManifestHash(), gate.getManifestHash(), application,
                    value -> command.setMaterialGateManifestHash(value), "materialGateManifestHash");
            setOrRequire(command.getMaterialGateSourceSnapshotHash(), gate.getSourceSnapshotHash(), application,
                    value -> command.setMaterialGateSourceSnapshotHash(value), "materialGateSourceSnapshotHash");
        }
        setOrRequire(command.getExpectedVersion(), transaction.getVersion(), application,
                value -> command.setExpectedVersion(value), "expectedVersion");
    }

    private CompletionBackfillReceipt toCompletionReceipt(
            MesProEdhrBatchExecutionOriginDO origin,
            MesFlow6CompletionBackfillReceipt receipt,
            List<MesBatchExecutionPickListSource> pickListSources) {
        MesReleaseCompletionSources sources;
        try {
            sources = MesReleaseCompletionSources.read(receipt);
        } catch (IllegalArgumentException ex) {
            var failure = blocker(null, "invalid production, inspection or loss sources in completion receipt");
            failure.initCause(ex);
            throw failure;
        }
        if (isBlank(receipt.getCompletionEventId()) || isBlank(receipt.getAuditEventId())) {
            throw blocker(null, "formal completion event and audit identifiers are required");
        }
        return new CompletionBackfillReceipt()
                .setReceiptId(String.valueOf(receipt.getReceiptId()))
                .setTenantId(receipt.getTenantId())
                .setActiveOrderId(receipt.getActiveOrderId())
                .setWorkOrderId(receipt.getWorkOrderId())
                .setBatchCode(receipt.getBatchCode())
                .setRouteId(receipt.getRouteId())
                .setRouteVersionId(receipt.getRouteVersionId())
                .setPickListBindingId(pickListSources.size() == 1
                        ? String.valueOf(pickListSources.get(0).getPickListBindingId()) : null)
                .setPickListId(pickListSources.size() == 1 ? pickListSources.get(0).getPickListId() : null)
                .setPickListSources(pickListSources)
                .setSourceSnapshotHash(receipt.getSourceSnapshotHash())
                .setBindingVersion(pickListSources.size() == 1
                        ? pickListSources.get(0).getBindingVersion().intValue() : null)
                .setCompletionVersion(receipt.getCompletionVersion())
                .setCompletionTransactionId(String.valueOf(origin.getCompletionTransactionId()))
                .setCompletionEventId(receipt.getCompletionEventId())
                .setBatchRecordId(receipt.getBatchRecordId())
                .setProcessInspectionId(receipt.getProcessInspectionId())
                .setVerifiedSources(sources)
                .setBatchRecordSourceIds(sources.production())
                .setProcessInspectionSourceIds(sources.inspection())
                .setHasActualLoss(receipt.getHasActualLoss())
                .setLossDecision(sources.pendingLoss() ? "PENDING" : receipt.getHasActualLoss() ? "HAS_LOSS" : "NO_LOSS")
                .setLossReportStatus(receipt.getLossReportStatus())
                .setLossRecordId(receipt.getLossRecordId())
                .setLossQuantity(receipt.getLossQuantity() == null ? null : receipt.getLossQuantity().toPlainString())
                .setSourceEventIds(List.of(receipt.getCompletionEventId()))
                .setReceiptHash(receipt.getReceiptHash())
                .setIdempotencyKey(receipt.getRequestIdempotencyKey())
                .setAuditEventId(receipt.getAuditEventId())
                .setStatus(CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                .setIssuedAt(receipt.getCreatedAt());
    }

    private void requireVerifiedMissingPickList(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesEdhrVerifiedMaterialSelection selected,
            MesProEdhrBatchExecutionOriginDO origin,
            MesEdhrVerifiedCompletionReceiptFact verified,
            List<MesProcessPoolActiveOrderPickListBindingDO> bindings,
            MesProEdhrBatchTraceabilityRespVO trace, Long tenantId) {
        ApprovalReviewDiagnostics.checkpoint("MISSING_PICK_OWNER_IDENTITY");
        var fact = selected.activeOrderFact();
        var receipt = verified.receipt();
        if (application == null || fact == null || !"MANAGED_ACTIVE_ORDER".equals(selected.sourceKind())
                || !Objects.equals(fact.batchExecutionId(), origin.getBatchExecutionId())
                || !Objects.equals(fact.sourceSnapshotHash(), origin.getSourceSnapshotHash())
                || !verified.creation().equals(fact.completionCreation())
                || !verified.transactionId().equals(receipt.getCompletionTransactionId())
                || !tenantId.equals(receipt.getTenantId())
                || !origin.getCompletionBackfillReceiptId().equals(receipt.getReceiptId())
                || isBlank(receipt.getReceiptHash()) || !receipt.getReceiptHash().equals(origin.getCompletionBackfillReceiptHash())
                || !receipt.getReceiptHash().equals(verified.creation().sourceHash())
                || !origin.getCompletionVersion().equals(receipt.getCompletionVersion())
                // MesBatchExecutionAuthoritativeContextResolver.resolveActive 将建批回执和命令的
                // completionTransactionId 都改写为完工请求幂等键；它不是上面的审计事务号。
                || isBlank(receipt.getRequestIdempotencyKey())
                || !receipt.getRequestIdempotencyKey().equals(origin.getCompletionTransactionId())) {
            throw blocker(application, "V3 requires the managed active-order completion receipt and its verified creation");
        }
        ApprovalReviewDiagnostics.checkpoint("MISSING_PICK_BINDING_CONFLICT");
        if (bindings == null || !bindings.isEmpty() || origin.getPickListBindingId() != null
                || origin.getPickListId() != null || origin.getPickListBindingVersion() != null
                || receipt.getBatchPickListRelationId() != null || receipt.getBindingVersion() != null
                || receipt.getPickListHeaderSnapshotHash() != null || receipt.getPickListLineSnapshotHash() != null
                || (receipt.getSourceEvidence() != null && receipt.getSourceEvidence().stream()
                        .anyMatch(item -> item == null || isMaterialLink(item.getSourceType())))) {
            throw blocker(application, "V3 missing pick list conflicts with formal pick-list evidence");
        }
        try {
            // The owner contract requires explicit sources [], frozen bindings [] and binding items {}.
            ApprovalReviewDiagnostics.checkpoint("MISSING_PICK_FROZEN_SNAPSHOT");
            if (!MesTeamLeaderBatchRecordBackfillCommand.hasMissingPickList(receipt)
                    || !traceConfirmsMissingPickList(origin, receipt, trace)) {
                throw blocker(application, "V3 missing pick list is not confirmed by both completion and traceability");
            }
        } catch (IllegalArgumentException invalidSnapshot) {
            var failure = blocker(application, "V3 completion or trace exception snapshot is invalid");
            failure.initCause(invalidSnapshot);
            throw failure;
        }
    }

    private boolean traceConfirmsMissingPickList(MesProEdhrBatchExecutionOriginDO origin,
                                                 MesFlow6CompletionBackfillReceipt receipt,
                                                 MesProEdhrBatchTraceabilityRespVO trace) {
        ApprovalReviewDiagnostics.checkpoint("MISSING_PICK_TRACE_ORIGIN");
        if (!MesOrderException.PICK_LIST_MISSING.equals(origin.getRelationReason()) || origin.getId() == null
                || trace == null || !Objects.equals(origin.getBatchExecutionId(), trace.getBatchExecutionId())
                || trace.getOrigins() == null || trace.getOrigins().size() != 1 || trace.getTraceLinks() == null) {
            return false;
        }
        // getTraceability already verifies link integrity, the receipt witness, and the source bundle.
        // Bind that result to this release and compare the full frozen exceptions, not just the code.
        ApprovalReviewDiagnostics.checkpoint("MISSING_PICK_TRACE_RECEIPT");
        var captured = trace.getOrigins().get(0);
        if (captured == null || !origin.getId().equals(captured.getId())
                || !receipt.getReceiptId().equals(captured.getCompletionBackfillReceiptId())
                || !receipt.getReceiptHash().equals(captured.getCompletionBackfillReceiptHash())
                || !receipt.getSourceSnapshotHash().equals(captured.getSourceSnapshotHash())
                || !MesOrderException.PICK_LIST_MISSING.equals(captured.getRelationReason())
                || captured.getPickListBindingId() != null || captured.getPickListId() != null
                || captured.getPickListBindingVersion() != null
                || trace.getTraceLinks().stream().anyMatch(link -> link == null || isMaterialLink(link.getLinkType()))) {
            return false;
        }
        ApprovalReviewDiagnostics.checkpoint("MISSING_PICK_TRACE_EXCEPTIONS");
        var exceptions = MesOrderException.fromSnapshot(receipt.getFormalSourceSnapshotJson());
        return trace.getTraceLinks().stream().anyMatch(link ->
                MesProEdhrBatchTraceLinkType.ACTIVE_ORDER.equals(link.getLinkType())
                        && origin.getId().equals(link.getOriginId())
                        && receipt.getActiveOrderId().equals(link.getSourceObjectId())
                        && exceptions.equals(MesOrderException.fromSnapshot(link.getSnapshotJson())));
    }

    private boolean isMaterialLink(String type) {
        return MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE.equals(type)
                || MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE_LINE.equals(type);
    }

    private List<MesBatchExecutionPickListSource> resolvePickListSources(
            MesProEdhrBatchExecutionOriginDO origin,
            List<MesProcessPoolActiveOrderPickListBindingDO> bindings,
            MesProEdhrBatchTraceabilityRespVO traceability,
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            Long tenantId) {
        if (bindings == null || bindings.isEmpty()) {
            throw blocker(application, "formal active-order completion has no Flow-1 pick-list bindings");
        }
        List<MesBatchExecutionPickListSource> sources = bindings.stream().map(binding -> {
            if (binding == null || binding.getId() == null || binding.getPickListId() == null
                    || binding.getBindingVersion() == null || binding.getBindingVersion() <= 0
                    || isBlank(binding.getSourceSnapshotHash())
                    || !Objects.equals(binding.getTenantId(), tenantId)
                    || !Objects.equals(binding.getActiveOrderId(), origin.getActiveOrderId())
                    || !Objects.equals(binding.getWorkOrderId(), origin.getWorkOrderId())
                    || !"BOUND".equalsIgnoreCase(binding.getBindingStatus())) {
                throw blocker(application, "formal Flow-1 pick-list binding is incomplete or stale");
            }
            return new MesBatchExecutionPickListSource()
                    .setPickListBindingId(binding.getId())
                    .setPickListId(binding.getPickListId())
                    .setBindingVersion(binding.getBindingVersion().longValue())
                    .setSourceSnapshotHash(binding.getSourceSnapshotHash());
        }).toList();
        if (sources.stream().anyMatch(source -> !traceHasPickListSource(traceability, source))) {
            throw blocker(application, "Flow 7 trace links do not cover every formal pick-list binding");
        }
        return List.copyOf(sources);
    }

    private boolean traceHasPickListSource(MesProEdhrBatchTraceabilityRespVO traceability,
                                           MesBatchExecutionPickListSource source) {
        if (traceability == null || traceability.getTraceLinks() == null) {
            return false;
        }
        boolean hasPickList = traceability.getTraceLinks().stream().anyMatch(link ->
                MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE.equals(link.getLinkType())
                        && Objects.equals(link.getSourceObjectId(), source.getPickListId())
                        && Objects.equals(link.getSnapshotHash(), source.getSourceSnapshotHash())
                        && !"NOT_APPLICABLE".equalsIgnoreCase(link.getRelationStatus()));
        boolean hasBinding = traceability.getTraceLinks().stream().anyMatch(link ->
                MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE_LINE.equals(link.getLinkType())
                        && Objects.equals(link.getSourceObjectId(), source.getPickListBindingId())
                        && Objects.equals(link.getSnapshotHash(), source.getSourceSnapshotHash())
                        && !"NOT_APPLICABLE".equalsIgnoreCase(link.getRelationStatus()));
        return hasPickList && hasBinding;
    }

    private void requireFlow6Receipt(MesProEdhrBatchExecutionOriginDO origin,
                                     MesFlow6CompletionBackfillReceipt receipt,
                                     MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (receipt == null || !Objects.equals(receipt.getActiveOrderId(), origin.getActiveOrderId())
                || !Objects.equals(receipt.getWorkOrderId(), origin.getWorkOrderId())
                || !Objects.equals(receipt.getSourceSnapshotHash(), origin.getSourceSnapshotHash())
                || !MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED.equals(receipt.getStatus())) {
            throw blocker(application, "formal Flow-6 completion receipt is missing or bound to different source data");
        }
    }

    private void requireBackfills(MesProEdhrBatchExecutionOriginDO origin,
                                  MesFlow6CompletionBackfillReceipt receipt,
                                  MesProcessPoolActiveOrderReleaseApplicationDO application) {
        List<MesProcessPoolActiveOrderCompletionBackfillDO> rows = backfillMapper
                .selectListByActiveOrderIdForUpdate(origin.getActiveOrderId());
        if (!Objects.equals(origin.getHasActualLoss(), receipt.getHasActualLoss())
                || !hasBackfill(rows, receipt, MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD,
                        receipt.getBatchRecordId())
                || !hasBackfill(rows, receipt, MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION,
                        receipt.getProcessInspectionId())
                || (Boolean.TRUE.equals(receipt.getHasActualLoss()) && !hasBackfill(rows, receipt,
                        MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_LOSS_REPORT, receipt.getLossRecordId()))) {
            throw blocker(application, "formal backfills do not match the bound completion receipt");
        }
    }

    private boolean hasBackfill(List<MesProcessPoolActiveOrderCompletionBackfillDO> rows,
                                MesFlow6CompletionBackfillReceipt receipt, String type, Long id) {
        return id != null && rows.stream().anyMatch(row -> id.equals(row.getId()) && type.equals(row.getBackfillType())
                && Objects.equals(receipt.getActiveOrderId(), row.getActiveOrderId())
                && Objects.equals(receipt.getWorkOrderId(), row.getWorkOrderId()) && "SUCCESS".equals(row.getStatus()));
    }

    private <T> void setOrRequire(T actual, T expected,
                                  MesProcessPoolActiveOrderReleaseApplicationDO application,
                                  java.util.function.Consumer<T> setter,
                                  String field) {
        if (actual != null && !Objects.equals(actual, expected)) {
            throw blocker(application, field + " does not match authoritative source");
        }
        if (actual == null) {
            setter.accept(expected);
        }
    }

    private void requireMatches(Object actual, Object expected,
                                MesProcessPoolActiveOrderReleaseApplicationDO application,
                                String reason) {
        if (actual != null && !Objects.equals(actual, expected)) {
            throw blocker(application, reason);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private MesReleaseFlowBlockerException blocker(
            MesProcessPoolActiveOrderReleaseApplicationDO application, String reason) {
        return new MesReleaseFlowBlockerException(reason,
                new MesReleaseFlowFailureRespVO()
                        .setStage(MesReleaseFlowStage.SP_4)
                        .setCurrentStatus(application == null ? null : application.getApplicationStatus())
                        .setBlockers(List.of(new MesReleaseFlowBlocker()
                                .setBlockerType(MesReleaseFlowBlockerType.AUTHORITATIVE_RECEIPT_CONTEXT_REQUIRED)
                                .setObjectType("RELEASE_APPLICATION")
                                .setObjectId(application == null || application.getId() == null
                                        ? null : String.valueOf(application.getId()))
                                .setReason(reason)
                                .setSuggestion("complete the formal upstream receipt and retry final release"))));
    }

}
