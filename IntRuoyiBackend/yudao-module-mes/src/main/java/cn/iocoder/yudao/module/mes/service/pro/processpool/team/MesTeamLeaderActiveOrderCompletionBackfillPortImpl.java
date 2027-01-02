package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStage;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver.ConcessionEvidence;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;

/** Materializes the three formal completion documents in Tx-A without a batch execution id. */
@Service
@Slf4j
public class MesTeamLeaderActiveOrderCompletionBackfillPortImpl
        implements MesTeamLeaderActiveOrderCompletionBackfillPort {
    @jakarta.annotation.Resource private MesPqcConcessionProgressResolver concessionProgressResolver;
    @jakarta.annotation.Resource private MesPackagingLeaderAccess packagingAccess;
    @jakarta.annotation.Resource private MesActiveOrderReplenishmentQueryService replenishmentQuery;
    @jakarta.annotation.Resource private ReplacementLotRegistry lotRegistry;


    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper;
    private final MesProcessPoolReportAllocationMapper allocationMapper;
    private final MesProcessPoolOrderProcessCompletionMapper completionMapper;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesTeamLeaderActiveOrderReleaseLossSourceReader lossSourceReader;
    private final MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper;
    private final MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    private final MesProcessPoolActiveOrderPickListBindingItemMapper pickListBindingItemMapper;
    private final MesProProcessPoolEventMapper eventMapper;
    private final MesProcessPoolSubmissionReviewMapper reviewMapper;

    public MesTeamLeaderActiveOrderCompletionBackfillPortImpl(
            MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper,
            MesProcessPoolReportAllocationMapper allocationMapper,
            MesProcessPoolOrderProcessCompletionMapper completionMapper,
            MesPqcInspectionTaskMapper pqcTaskMapper,
            MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper,
            MesProWorkOrderMapper workOrderMapper,
            MesTeamLeaderActiveOrderReleaseLossSourceReader lossSourceReader,
            MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper,
            MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper,
            MesProcessPoolActiveOrderPickListBindingItemMapper pickListBindingItemMapper,
            MesProProcessPoolEventMapper eventMapper,
            MesProcessPoolSubmissionReviewMapper reviewMapper) {
        this.snapshotMapper = snapshotMapper;
        this.allocationMapper = allocationMapper;
        this.completionMapper = completionMapper;
        this.pqcTaskMapper = pqcTaskMapper;
        this.aggregateDetailMapper = aggregateDetailMapper;
        this.workOrderMapper = workOrderMapper;
        this.lossSourceReader = lossSourceReader;
        this.backfillMapper = backfillMapper;
        this.pickListBindingMapper = pickListBindingMapper;
        this.pickListBindingItemMapper = pickListBindingItemMapper;
        this.eventMapper = eventMapper;
        this.reviewMapper = reviewMapper;
    }

    @Override
    public boolean matchesReceiptSources(Long leaderUserId, MesProcessPoolActiveOrderDO activeOrder,
                                         MesTeamLeaderActiveOrderCompletionCommand command,
                                         MesProcessPoolActiveOrderCompletionReceiptDO receipt) {
        if (receipt == null) return false;
        // Replay the original server decisions, but still re-read and compare the actual sources.
        var frozenExceptions = MesOrderException.fromSnapshot(receipt.getFormalSourceSnapshotJson());
        // 仅核验旧回执时保留已签署的扩展字段，并重新读取对应报工原始数量。
        var archivedSource = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer
                .parseExact(receipt.getFormalSourceSnapshotJson());
        try {
            return MesTeamLeaderActiveOrderCompletionSourceEvidence.matches(receipt,
                    prepare(leaderUserId, activeOrder, command, frozenExceptions, archivedSource));
        } catch (MappedLotNumbers.MissingSource changed) {
            // 重验时新增的领补料批次不属于原回执，交由调用方按原有来源冲突处理。
            return false;
        }
    }

    @Override
    public MesTeamLeaderActiveOrderCompletionBackfillDraft prepare(
            Long leaderUserId, MesProcessPoolActiveOrderDO activeOrder,
            MesTeamLeaderActiveOrderCompletionCommand command) {
        return prepare(leaderUserId, activeOrder, command, List.copyOf(command.getOrderExceptions()), null);
    }

    private MesTeamLeaderActiveOrderCompletionBackfillDraft prepare(
            Long leaderUserId, MesProcessPoolActiveOrderDO activeOrder,
            MesTeamLeaderActiveOrderCompletionCommand command, List<MesOrderException> orderExceptions,
            com.fasterxml.jackson.databind.JsonNode archivedSource) {
        // Also covers matchesReceiptSources -> prepare self invocation (no proxy interception).
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Formal production freeze requires the existing Tx-A transaction");
        }
        if (activeOrder == null || !(Objects.equals(activeOrder.getLeaderUserId(), leaderUserId) || packagingAccess.canAccess(leaderUserId, activeOrder))) {
            throw sourceMissing(activeOrder, "ACTIVE_ORDER_OWNER");
        }
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = lockedSnapshots(activeOrder);
        List<MesProcessPoolReportAllocationDO> allocations = lockedAllocations(activeOrder);
        boolean confirmed = Boolean.TRUE.equals(command.getConfirmIncompleteProgress());
        boolean allowMissingProduction = confirmed && orderExceptions.stream()
                .anyMatch(issue -> MesOrderException.PRODUCTION_INCOMPLETE.equals(issue.code()));
        boolean allowMissingInspection = confirmed && orderExceptions.stream()
                .anyMatch(issue -> MesOrderException.PQC_INCOMPLETE.equals(issue.code()));
        List<MesProcessPoolOrderProcessCompletionDO> completions = completionMapper
                .selectListByWorkOrderIdsForUpdate(List.of(activeOrder.getWorkOrderId()));
        if (completions == null) throw sourceMissing(activeOrder, "PRODUCTION_COMPLETION");
        if (allocations.isEmpty() && !completions.isEmpty()
                && !(allowMissingProduction && completions.stream().allMatch(MesProductionCompletionRows::isUnreported))) {
            throw sourceMissing(activeOrder, "REPORT_ALLOCATION");
        }
        List<MesPqcInspectionTaskDO> tasks = pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(activeOrder.getId());
        List<MesPqcProcessInspectionAggregateDetailDO> details = aggregateDetailMapper
                .selectInitialDetails(activeOrder.getId(), true);
        validateInspectionTaskBindings(activeOrder, tasks);
        Map<Long, ConcessionEvidence> concessions = concessionProgressResolver.evidenceByTaskId(activeOrder, tasks);
        // 已有批准或正式让步时按实回填；筛选后没有任何证据才要求对应的服务端异常。
        if (confirmed) {
            tasks = tasks.stream().filter(task -> MesPqcInspectionProgress.isCompleted(task, concessions.keySet())).toList();
        }
        List<MesReleaseFlowBlocker> missingSources = new ArrayList<>();
        if (completions.isEmpty() && !allowMissingProduction) {
            addMissingReviewBlockers(activeOrder, snapshots, allocations, missingSources);
        }
        if (tasks.isEmpty() && !allowMissingInspection) {
            missingSources.add(formalSourceBlocker(activeOrder, "PQC_TASK",
                    MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED,
                    "缺少正式PQC检验任务", "由PQC岗位核实检验任务来源"));
        }
        boolean needsDetails = tasks.isEmpty() ? !allowMissingInspection : tasks.stream()
                .anyMatch(task -> !MesPqcInspectionProgress.isConceded(task, concessions.keySet()));
        if (details == null || (details.isEmpty() && needsDetails)) {
            missingSources.add(formalSourceBlocker(activeOrder, "PQC_AGGREGATE_DETAIL",
                    MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED,
                    "缺少PQC过程检验汇总明细", "由PQC岗位核实检验复核和汇总来源"));
        }
        if (!missingSources.isEmpty()) {
            logCompletionBlockers(activeOrder, missingSources);
            throw new MesReleaseFlowBlockerException("活跃订单缺少正式完工来源", new MesReleaseFlowFailureRespVO()
                    .setStage(MesReleaseFlowStage.SP_1)
                    .setCurrentStatus(activeOrder.getActiveStatus())
                    .setBlockers(missingSources));
        }
        var sources = inspectProductionSources(activeOrder, snapshots, allocations, completions, confirmed,
                allowMissingProduction, orderExceptions);
        if (!sources.blockers().isEmpty()) {
            logCompletionBlockers(activeOrder, sources.blockers());
            throw new MesReleaseFlowBlockerException(sources.blockers().get(0).getReason(), new MesReleaseFlowFailureRespVO()
                    .setStage(MesReleaseFlowStage.SP_1).setCurrentStatus(activeOrder.getActiveStatus()).setBlockers(sources.blockers()));
        }
        Set<Long> pendingEvents = sources.pendingEvents();
        allocations = sources.allocations();
        List<Long> batchSourceIds = new ArrayList<>(sources.ids());
        var completionRows = MesProductionCompletionRows.split(completions);
        List<Long> inspectionSourceIds = validateInspectionSources(activeOrder, tasks, details, concessions.keySet());
        var productionFacts = freezeProductionFacts(activeOrder, snapshots, allocations, archivedSource != null && archivedSource.has("finishedOutput"));

        MesProWorkOrderDO workOrder = workOrderMapper.selectByIdForUpdate(activeOrder.getWorkOrderId());
        if (workOrder == null || workOrder.getProductId() == null || StrUtil.isBlank(workOrder.getBatchCode())
                || activeOrder.getRouteId() == null || activeOrder.getRouteVersionId() == null) {
            throw sourceMissing(activeOrder, "WORK_ORDER_BATCH_ROUTE");
        }
        // Completion freezes approved ERP pick lists before preparing this draft.
        // Requiring a local warehouse issue here would demand a second outbound transaction.
        List<MesProcessPoolActiveOrderPickListBindingDO> pickListBindings = pickListBindingMapper
                .selectListByActiveOrderId(activeOrder.getId());
        if (pickListBindings == null || (pickListBindings.isEmpty()
                && orderExceptions.stream().noneMatch(item -> MesOrderException.PICK_LIST_MISSING.equals(item.code())))) {
            throw sourceMissing(activeOrder, "FORMAL_PICK_LIST_BINDINGS_REQUIRED");
        }
        Map<Long, List<MesProcessPoolActiveOrderPickListBindingItemDO>> pickListItems = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderPickListBindingDO binding : pickListBindings) {
            List<MesProcessPoolActiveOrderPickListBindingItemDO> items =
                    pickListBindingItemMapper.selectListByBindingId(binding.getId());
            if (items == null || items.isEmpty()) {
                throw sourceMissing(activeOrder, "FORMAL_PICK_LIST_BINDING_ITEMS_REQUIRED:" + binding.getId());
            }
            pickListItems.put(binding.getId(), items);
            batchSourceIds.add(binding.getId());
            items.stream().map(MesProcessPoolActiveOrderPickListBindingItemDO::getId)
                    .filter(Objects::nonNull).forEach(batchSourceIds::add);
        }
        List<ConcessionEvidence> concessionEvidence = List.copyOf(concessions.values());
        var replenishments = replenishmentQuery.readSources(activeOrder.getWorkOrderId());
        MesTeamLeaderActiveOrderReleaseLossReportPlanCommand lossCommand =
                new MesTeamLeaderActiveOrderReleaseLossReportPlanCommand()
                        .setTenantId(activeOrder.getTenantId())
                        .setActiveOrderId(activeOrder.getId())
                        .setWorkOrderId(activeOrder.getWorkOrderId())
                        .setRouteId(activeOrder.getRouteId())
                        .setRouteVersionId(activeOrder.getRouteVersionId())
                        .setProductId(workOrder.getProductId())
                        .setBatchCode(workOrder.getBatchCode())
                        .setCompletionCheck(true)
                        .setPendingEventIds(pendingEvents)
                        .setProcessSnapshots(snapshots);
        MesTeamLeaderActiveOrderReleaseLossSourceReadResult lossSources = lossSourceReader.read(lossCommand);
        if (lossSources == null || lossSources.getBlockers() == null || lossSources.getProcessSources() == null) {
            throw sourceMissing(activeOrder, "LOSS_CONDITION_FACTS");
        }
        var invalid = lossSources.getBlockers().stream().filter(b -> !MesPendingLossFacts.missingFeedback(b)).toList();
        if (!invalid.isEmpty()) {
            var blockers = invalid.stream().map(source ->
                    new MesReleaseFlowBlocker()
                            .setBlockerType(MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED)
                            .setObjectType(source.getObjectType()).setObjectId(source.getObjectId())
                            .setObjectCode(source.getObjectCode()).setRouteProcessId(source.getRouteProcessId())
                            .setProcessId(source.getProcessId()).setFieldCode(source.getFieldCode())
                            .setCellKey(source.getCellKey()).setReason(source.getReason())
                            .setSuggestion(source.getSuggestion())).toList();
            var first = invalid.get(0);
            logCompletionBlockers(activeOrder, blockers);
            throw new MesReleaseFlowBlockerException(
                    first.getBlockerType() + ": " + first.getReason(),
                    new MesReleaseFlowFailureRespVO()
                            .setStage(MesReleaseFlowStage.SP_1)
                            .setCurrentStatus(activeOrder.getActiveStatus()).setBlockers(blockers));
        }
        if (!coversEveryProcessSnapshot(lossSources.getProcessSources(), snapshots, lossSources.getBlockers())) {
            throw sourceMissing(activeOrder, "LOSS_CONDITION_FACTS");
        }
        if (!pendingEvents.isEmpty() && lossSources.getProcessSources().stream()
                .anyMatch(source -> pendingEvents.contains(source.getEvent().getId()))) {
            throw sourceMissing(activeOrder, "UNAPPROVED_LOSS_SOURCE");
        }
        for (var row : completionRows.unreported()) {
            if (!hasMissingFeedback(lossSources, row)) {
                throw sourceMissing(activeOrder, "ZERO_COMPLETION_FEEDBACK_CONFLICT:" + row.getId());
            }
        }
        var check = MesCompletionLossCheck.inspect(lossSources, snapshots);
        if (!Objects.equals(check.reviewKey(), command.getSimulationLossReviewKey())) {
            log.warn("[completion-loss] simulation review missing or changed tenantId={} orderId={} workOrderId={}",
                    activeOrder.getTenantId(), activeOrder.getId(), activeOrder.getWorkOrderId());
            throw sourceMissing(activeOrder, "模拟损耗来源未确认或已变化，请重新预览并核对");
        }
        var frozenIssues = new java.util.ArrayList<>(orderExceptions);
        // Replay recomputes missing processes under lock rather than carrying a stale pending status forward.
        frozenIssues.removeIf(issue -> MesPendingLossFacts.NOT_FORMED.equals(issue.code()));
        boolean pendingLoss = !check.pending().isEmpty();
        if (pendingLoss) {
            frozenIssues.addAll(check.pending());
            log.warn("[completion-loss] pending tenantId={} orderId={} workOrderId={} leader={} routeProcessIds={} verifiedSources={}",
                    activeOrder.getTenantId(), activeOrder.getId(), activeOrder.getWorkOrderId(), leaderUserId,
                    lossSources.getBlockers().stream().map(MesTeamLeaderActiveOrderReleaseBlocker::getRouteProcessId).toList(),
                    lossSources.getProcessSources().size());
        }
        if (check.warning() != null) {
            if (!frozenIssues.contains(check.warning())) frozenIssues.add(check.warning());
            log.warn("[completion-loss] legacy simulation review tenantId={} orderId={} workOrderId={} reviewer={} events={}",
                    activeOrder.getTenantId(), activeOrder.getId(), activeOrder.getWorkOrderId(), leaderUserId,
                    lossSources.getProcessSources().stream().filter(s -> MesCompletionLossCheck.LEGACY_SIMULATION.equals(s.getDeterminationMode()))
                            .map(s -> s.getEvent().getId()).toList());
        }
        String sourceSeed = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.canonicalize(
                canonicalSourceSeed(activeOrder, workOrder, pickListBindings, pickListItems,
                        snapshots, allocations, completionRows, tasks, details, concessionEvidence, productionFacts, archivedSource,
                        replenishments, List.copyOf(frozenIssues), lossSources.getBlockers(), check.reviewKey(),
                        Boolean.TRUE.equals(command.getConfirmIncompleteProgress()),
                        Boolean.TRUE.equals(command.getConfirmNoReplenishmentInfo())));
        List<MesTeamLeaderActiveOrderCompletionLossCondition> conditions = lossSources.getProcessSources().stream()
                .sorted(Comparator.comparing(source -> source.getSnapshot().getRouteProcessId()))
                .map(this::toLossCondition)
                .toList();
        String lossConditionFactsJson = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.canonicalize(
                JsonUtils.toJsonString(conditions));
        String signatureSnapshotJson = signatureSnapshot(completionRows.reported(), tasks, details, concessionEvidence, lossSources);
        boolean hasActualLoss = conditions.stream().anyMatch(item -> Boolean.TRUE.equals(item.getHasActualLoss()));
        BigDecimal lossQuantity = conditions.stream().map(MesTeamLeaderActiveOrderCompletionLossCondition::getLossQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Long> productionLossSourceIds = lossSources.getProcessSources().stream()
                .filter(item -> Boolean.TRUE.equals(item.getHasActualLoss()))
                .map(item -> item.getEvent().getId())
                .distinct().sorted().toList();
        String sourceSnapshotHash = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(
                sourceSeed, lossConditionFactsJson);
        String batchIdsJson = JsonUtils.toJsonString(batchSourceIds);
        String inspectionIdsJson = JsonUtils.toJsonString(inspectionSourceIds);
        return new MesTeamLeaderActiveOrderCompletionBackfillDraft()
                .setConfirmIncompleteProgress(command.getConfirmIncompleteProgress())
                .setTenantId(activeOrder.getTenantId())
                .setWorkOrderId(activeOrder.getWorkOrderId())
                .setBatchCode(workOrder.getBatchCode())
                .setRouteId(activeOrder.getRouteId())
                .setRouteVersionId(activeOrder.getRouteVersionId())
                .setSourceSnapshotHash(sourceSnapshotHash)
                .setFormalSourceSnapshotJson(sourceSeed)
                .setSignatureSnapshotJson(signatureSnapshotJson)
                .setBatchRecordSourceIdsJson(batchIdsJson)
                .setProcessInspectionSourceIdsJson(inspectionIdsJson)
                .setLossSourceHash(sha256(lossConditionFactsJson))
                .setBatchRecordStatus(MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS)
                .setProcessInspectionStatus(MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS)
                .setLossReportStatus(pendingLoss ? MesPendingLossFacts.PENDING : hasActualLoss
                        ? MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_SUCCESS
                        : MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_NOT_REQUIRED)
                .setHasActualLoss(pendingLoss ? null : hasActualLoss)
                .setLossQuantity(pendingLoss ? null : lossQuantity)
                .setLossSourceIdsJson(JsonUtils.toJsonString(productionLossSourceIds))
                .setZeroLossConfirmationSnapshot(pendingLoss || hasActualLoss ? null
                        : JsonUtils.toJsonString(Map.of("activeOrderId", activeOrder.getId(),
                        "sourceSnapshotHash", sourceSnapshotHash, "status", "NO_FORMAL_LOSS",
                        "evaluatedBy", leaderUserId, "determinationMode", check.warning() == null
                                ? MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE : MesCompletionLossCheck.LEGACY_SIMULATION)))
                .setLossConditionFactsJson(lossConditionFactsJson);
    }

    @Override
    public void write(MesTeamLeaderActiveOrderCompletionBackfillDraft draft, Long activeOrderId) {
        if (draft == null || activeOrderId == null || draft.getMaterializedBy() == null) {
            throw sourceMissing(null, "BACKFILL_WRITE_CONTEXT");
        }
        validateWriteDraft(activeOrderId, draft);
        Long workOrderId = draft.getWorkOrderId();
        draft.setBatchRecordId(insert(activeOrderId, workOrderId, MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD,
                draft.getBatchRecordSourceIdsJson(), draft.getSourceSnapshotHash(),
                materializedPayload(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD, draft),
                draft.getMaterializedBy(), draft.getTenantId()));
        draft.setProcessInspectionId(insert(activeOrderId, workOrderId, MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION,
                draft.getProcessInspectionSourceIdsJson(), draft.getSourceSnapshotHash(),
                materializedPayload(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION, draft),
                draft.getMaterializedBy(), draft.getTenantId()));
        if (Boolean.TRUE.equals(draft.getHasActualLoss())) {
            Long formalLossRecordId = insert(activeOrderId, workOrderId,
                    MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_LOSS_REPORT,
                    draft.getLossSourceIdsJson(), draft.getLossSourceHash(),
                    draft.getLossConditionFactsJson(), draft.getMaterializedBy(), draft.getTenantId());
            draft.setLossRecordId(formalLossRecordId);
        }
        List<MesProcessPoolOrderProcessCompletionDO> completions = completionMapper
                .selectListByWorkOrderIdsForUpdate(List.of(workOrderId));
        boolean confirmed = Boolean.TRUE.equals(draft.getConfirmIncompleteProgress());
        boolean allowMissingProduction = confirmed
                && MesOrderException.confirmedIncomplete(draft.getFormalSourceSnapshotJson(), MesOrderException.PRODUCTION_INCOMPLETE);
        if (completions == null || (completions.isEmpty() && !allowMissingProduction)
                || completions.stream().anyMatch(item -> item == null || item.getId() == null
                || !workOrderId.equals(item.getWorkOrderId())
                || !(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED.equals(item.getCompletionStatus())
                    || (confirmed
                        && MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS.equals(item.getCompletionStatus()))))) {
            throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_COMPLETION_REQUIRED");
        }
        var rows = MesProductionCompletionRows.split(completions);
        if (allowMissingProduction || completions.stream().anyMatch(MesProductionCompletionRows::zero)) {
            var frozen = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(draft.getFormalSourceSnapshotJson());
            if ((!allowMissingProduction && !rows.unreported().isEmpty()) || !rows.matches(frozen)) {
                throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_COMPLETION_MISMATCH");
            }
        }
        for (MesProcessPoolOrderProcessCompletionDO completion : rows.reported()) {
            completion.setBackfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_SUCCESS)
                    .setBackfillExecutionId(draft.getBatchRecordId())
                    .setBackfillError(null);
            if (completionMapper.updateById(completion) != 1) {
                throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_COMPLETION_UPDATE_FAILED");
            }
        }
    }

    private static String materializedPayload(String type,
                                              MesTeamLeaderActiveOrderCompletionBackfillDraft draft) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", type);
        payload.put("status", MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS);
        payload.put("sourceSnapshotHash", draft.getSourceSnapshotHash());
        payload.put("formalSourceSnapshot", draft.getFormalSourceSnapshotJson());
        payload.put("signatureSnapshot", draft.getSignatureSnapshotJson());
        payload.put("sourceIds", MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD.equals(type)
                ? draft.getBatchRecordSourceIdsJson() : draft.getProcessInspectionSourceIdsJson());
        return JsonUtils.toJsonString(payload);
    }

    private static void validateWriteDraft(Long activeOrderId,
                                           MesTeamLeaderActiveOrderCompletionBackfillDraft draft) {
        if (!MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS
                .equals(draft.getBatchRecordStatus())
                || !MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS
                .equals(draft.getProcessInspectionStatus())
                || StrUtil.isBlank(draft.getSourceSnapshotHash())
                || StrUtil.isBlank(draft.getBatchRecordSourceIdsJson())
                || StrUtil.isBlank(draft.getProcessInspectionSourceIdsJson())
                || StrUtil.isBlank(draft.getFormalSourceSnapshotJson())
                || StrUtil.isBlank(draft.getSignatureSnapshotJson())
                || StrUtil.isBlank(draft.getLossConditionFactsJson())
                || draft.getWorkOrderId() == null || StrUtil.isBlank(draft.getBatchCode())
                || draft.getRouteId() == null || draft.getRouteVersionId() == null) {
            throw sourceMissing(null, "BACKFILL_WRITE_DRAFT_INCOMPLETE");
        }
        if (MesPendingLossFacts.isPending(draft)) return;
        if (draft.getHasActualLoss() == null || draft.getLossQuantity() == null
                || draft.getLossQuantity().signum() < 0) {
            throw sourceMissing(null, "BACKFILL_WRITE_DRAFT_INCOMPLETE");
        }
        final List<MesTeamLeaderActiveOrderCompletionLossCondition> conditions;
        try {
            conditions = JsonUtils.parseArray(draft.getLossConditionFactsJson(),
                    MesTeamLeaderActiveOrderCompletionLossCondition.class);
        } catch (RuntimeException parseException) {
            throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_CONDITIONS_INVALID");
        }
        if (conditions == null || conditions.isEmpty()) {
            throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_CONDITIONS_REQUIRED");
        }
        boolean hasActualLoss = false;
        BigDecimal totalLoss = BigDecimal.ZERO;
        for (MesTeamLeaderActiveOrderCompletionLossCondition condition : conditions) {
            if (condition == null || condition.getProcessId() == null || StrUtil.isBlank(condition.getStatus())
                    || condition.getHasActualLoss() == null || condition.getLossQuantity() == null
                    || condition.getLossQuantity().signum() < 0 || StrUtil.isBlank(condition.getSourceHash())) {
                throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_CONDITION_INCOMPLETE");
            }
            if (MesTeamLeaderActiveOrderCompletionLossCondition.BLOCKED.equals(condition.getStatus())) {
                throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_CONDITION_BLOCKED");
            }
            if (MesTeamLeaderActiveOrderCompletionLossCondition.REQUIRED.equals(condition.getStatus())) {
                if (!Boolean.TRUE.equals(condition.getHasActualLoss())
                        || condition.getLossQuantity().signum() <= 0) {
                    throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_CONDITION_REQUIRED_INVALID");
                }
                hasActualLoss = true;
                totalLoss = totalLoss.add(condition.getLossQuantity());
            } else if (MesTeamLeaderActiveOrderCompletionLossCondition.NO_LOSS.equals(condition.getStatus())) {
                if (Boolean.TRUE.equals(condition.getHasActualLoss())
                        || condition.getLossQuantity().signum() != 0
                        || StrUtil.isBlank(condition.getZeroLossConfirmationSnapshot())) {
                    throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_CONDITION_NO_LOSS_INVALID");
                }
            } else {
                throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_CONDITION_STATUS_INVALID");
            }
        }
        if (!Objects.equals(draft.getHasActualLoss(), hasActualLoss)
                || draft.getLossQuantity().compareTo(totalLoss) != 0) {
            throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_LOSS_SUMMARY_MISMATCH");
        }
        if (Boolean.TRUE.equals(draft.getHasActualLoss())) {
            if (!MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_SUCCESS
                    .equals(draft.getLossReportStatus())
                    || draft.getLossQuantity().signum() <= 0
                    || StrUtil.isBlank(draft.getLossSourceIdsJson()) || StrUtil.isBlank(draft.getLossSourceHash())) {
                throw sourceMissing(null, "BACKFILL_WRITE_LOSS_RECORD_REQUIRED");
            }
            return;
        }
        if (!MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_NOT_REQUIRED
                .equals(draft.getLossReportStatus())
                || draft.getLossQuantity().signum() != 0 || draft.getLossRecordId() != null
                || StrUtil.isBlank(draft.getZeroLossConfirmationSnapshot())) {
            throw sourceMissing(null, "BACKFILL_WRITE_ZERO_LOSS_CONFIRMATION_REQUIRED");
        }
    }

    private Long insert(Long activeOrderId, Long workOrderId, String type, String sourceIds,
                        String sourceHash, String payload, Long materializedBy, Long tenantId) {
        MesProcessPoolActiveOrderCompletionBackfillDO row = MesProcessPoolActiveOrderCompletionBackfillDO.builder()
                .activeOrderId(activeOrderId).workOrderId(workOrderId).backfillType(type).status("SUCCESS")
                .sourceIdsJson(sourceIds).sourceSnapshotHash(sourceHash).payloadJson(payload)
                .materializedAt(java.time.LocalDateTime.now()).materializedBy(materializedBy).build();
        row.setTenantId(tenantId);
        if (backfillMapper.insert(row) <= 0) {
            throw sourceMissing(null, "BACKFILL_WRITE_" + type);
        }
        if (row.getId() == null) {
            throw sourceMissingById(activeOrderId, "BACKFILL_WRITE_ID_" + type);
        }
        return row.getId();
    }

    private List<MesProcessPoolActiveOrderProcessSnapshotDO> lockedSnapshots(MesProcessPoolActiveOrderDO order) {
        List<MesProcessPoolActiveOrderProcessSnapshotDO> result = snapshotMapper
                .selectListByActiveOrderIdForUpdate(order.getId());
        if (result == null || result.isEmpty()) {
            throw sourceMissing(order, "PROCESS_SNAPSHOT");
        }
        return result;
    }

    private List<MesProcessPoolReportAllocationDO> lockedAllocations(MesProcessPoolActiveOrderDO order) {
        List<MesProcessPoolReportAllocationDO> result = allocationMapper.selectListByActiveOrderIdForUpdate(order.getId());
        if (result == null) {
            throw sourceMissing(order, "REPORT_ALLOCATION");
        }
        // 正式回填必须在锁内重新检查，不能依赖此前的预览结果。
        for (var row : result) {
            if (pendingLossOnly(row)) {
                throw sourceMissing(order, "单独报损尚未复核，请班长先复核报工记录 " + row.getEventId());
            }
        }
        return productionAllocations(result);
    }

    private static boolean pendingLossOnly(MesProcessPoolReportAllocationDO row) {
        return MesProcessPoolReportAllocationDO.isLossOnly(row) && row.getReviewId() == null;
    }

    private static List<MesProcessPoolReportAllocationDO> productionAllocations(
            List<MesProcessPoolReportAllocationDO> result) {
        // 单独报损不计入产量，签名由损耗来源读取器核验。
        return result.stream().filter(row -> !MesProcessPoolReportAllocationDO.isLossOnly(row)).toList();
    }

    private boolean coversEveryProcessSnapshot(
            List<MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource> sources,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesTeamLeaderActiveOrderReleaseBlocker> pending) {
        if (sources == null || snapshots == null || snapshots.isEmpty()) {
            return false;
        }
        Set<String> covered = new java.util.LinkedHashSet<>();
        for (MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource source : sources) {
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot = source == null ? null : source.getSnapshot();
            if (snapshot == null || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null) return false;
            covered.add(snapshot.getRouteProcessId() + ":" + snapshot.getProcessId());
        }
        for (var missing : pending) {
            if (!covered.add(missing.getRouteProcessId() + ":" + missing.getProcessId())) return false;
        }
        if (covered.size() != snapshots.size()) return false;
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            if (snapshot == null || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null
                    || !covered.contains(snapshot.getRouteProcessId() + ":" + snapshot.getProcessId())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<MesOrderException> previewProductionBlockers(MesProcessPoolActiveOrderDO order,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots, List<MesProcessPoolReportAllocationDO> allocations,
            List<MesProcessPoolOrderProcessCompletionDO> completions, MesTeamLeaderActiveOrderCompletionProgress progress,
            MesTeamLeaderActiveOrderReleaseLossSourceReadResult loss) {
        // 预演按当前进度确认后的结果；零数量须匹配服务端原记录异常，不按百分比推断。
        boolean confirmed = !progress.isDoubleComplete() || progress.getOrderExceptions().stream()
                .anyMatch(issue -> MesOrderException.PRODUCTION_ZERO_CONFIRMED.equals(issue.code()));
        var sources = inspectProductionSources(order, snapshots, productionAllocations(allocations), completions, confirmed,
                confirmed && progress.isProductionIncomplete(), progress.getOrderExceptions());
        List<MesOrderException> blockers = new ArrayList<>();
        for (var row : allocations) {
            if (!pendingLossOnly(row)) continue;
            var process = snapshots.stream().filter(s -> Objects.equals(s.getRouteProcessId(), row.getRouteProcessId())
                    && Objects.equals(s.getProcessId(), row.getProcessId())).findFirst()
                    .orElseThrow(() -> sourceMissing(order, "PRODUCTION_ALLOCATION_BINDING"));
            blockers.add(new MesOrderException("LOSS_ONLY_REVIEW_REQUIRED",
                    processDescription(process) + "：单独报损尚未复核，请班长先复核该报工记录。"));
        }
        for (var blocker : sources.blockers()) {
            blockers.add(new MesOrderException(blocker.getFieldCode(), blocker.getReason()));
        }
        if (progress.getLossBlockers().isEmpty()) {
            for (var row : MesProductionCompletionRows.split(completions).unreported()) {
                if (hasMissingFeedback(loss, row)) continue;
                snapshots.stream().filter(s -> Objects.equals(s.getRouteProcessId(), row.getRouteProcessId())
                        && Objects.equals(s.getProcessId(), row.getProcessId())).findFirst().ifPresent(snapshot ->
                        blockers.add(new MesOrderException("ZERO_COMPLETION_FEEDBACK_CONFLICT",
                                processDescription(snapshot) + "：零数量记录与生产反馈不一致，请核实报工和复核记录。")));
            }
        }
        return List.copyOf(blockers);
    }

    private static boolean hasMissingFeedback(MesTeamLeaderActiveOrderReleaseLossSourceReadResult loss,
                                              MesProcessPoolOrderProcessCompletionDO row) {
        return loss.getBlockers().stream().anyMatch(b -> MesPendingLossFacts.missingFeedback(b)
                && Objects.equals(b.getRouteProcessId(), row.getRouteProcessId())
                && Objects.equals(b.getProcessId(), row.getProcessId()));
    }

    private record ProductionSources(List<Long> ids, List<MesProcessPoolReportAllocationDO> allocations,
                                     Set<Long> pendingEvents, List<MesReleaseFlowBlocker> blockers) {}

    private ProductionSources inspectProductionSources(MesProcessPoolActiveOrderDO order,
                                                   List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
                                                   List<MesProcessPoolReportAllocationDO> allocations,
                                                   List<MesProcessPoolOrderProcessCompletionDO> completions,
                                                   boolean confirmed, boolean allowMissingProduction,
                                                   List<MesOrderException> orderExceptions) {
        Set<Long> pendingEvents = orderExceptions.stream().anyMatch(item -> "REPORT_UNAPPROVED".equals(item.code()))
                ? pendingEventIds(order, snapshots, allocations) : Set.of();
        if (!pendingEvents.isEmpty()) {
            allocations = allocations.stream().filter(row -> row.getReviewId() != null).toList();
        }
        List<Long> ids = new ArrayList<>();
        List<MesReleaseFlowBlocker> blockers = new ArrayList<>();
        List<MesProcessPoolActiveOrderProcessSnapshotDO> missingReviews = new ArrayList<>();
        Set<Long> routeProcesses = new java.util.HashSet<>();
        Set<Long> matched = new java.util.HashSet<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            if (!belongsToOrder(order, snapshot) || !routeProcesses.add(snapshot.getRouteProcessId())) {
                throw sourceMissing(order, "PROCESS_SNAPSHOT_BINDING");
            }
            var processAllocations = allocations.stream().filter(row -> row != null
                    && Objects.equals(snapshot.getRouteProcessId(), row.getRouteProcessId())
                    && Objects.equals(snapshot.getProcessId(), row.getProcessId())
                    && Objects.equals(order.getWorkOrderId(), row.getWorkOrderId())).toList();
            List<MesProcessPoolOrderProcessCompletionDO> completionMatches = completions.stream()
                    .filter(item -> item != null && Objects.equals(snapshot.getRouteProcessId(), item.getRouteProcessId())
                            && Objects.equals(snapshot.getProcessId(), item.getProcessId())
                            && Objects.equals(order.getWorkOrderId(), item.getWorkOrderId()))
                    .toList();
            if (completionMatches.isEmpty()) {
                // A missing process is not an approval. A dangling approved allocation is inconsistent.
                if (!allowMissingProduction || !processAllocations.isEmpty()) missingReviews.add(snapshot);
                continue;
            }
            if (completionMatches.size() > 1) {
                blockers.add(productionSourceBlocker(order, snapshot, "PRODUCTION_COMPLETION", "存在重复的正式生产复核记录"));
                continue;
            }
            MesProcessPoolOrderProcessCompletionDO completion = completionMatches.get(0);
            if ((completion.getTenantId() != null && !Objects.equals(order.getTenantId(), completion.getTenantId()))
                    || !matched.add(completion.getId())) {
                throw sourceMissing(order, "PRODUCTION_COMPLETION_BINDING");
            }
            boolean confirmedZero = confirmed && completion.getId() != null && MesProductionCompletionRows.zero(completion)
                    && orderExceptions.stream().anyMatch(issue -> issue.identifiesZero(completion.getId()));
            if (confirmedZero && allowMissingProduction && processAllocations.isEmpty()
                    && MesProductionCompletionRows.isUnreported(completion)) {
                logZeroCompletion(order, completion, "NO_APPROVED_REPORT");
                continue;
            }
            List<String> reasons = new ArrayList<>();
            if (completion.getId() == null) reasons.add("正式生产复核记录未完整保存");
            if (!(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED.equals(completion.getCompletionStatus())
                    || (confirmed && MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS.equals(completion.getCompletionStatus())))) {
                reasons.add(MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS.equals(completion.getCompletionStatus())
                        ? "生产复核尚未达到完工状态" : "生产复核状态不符合完工要求");
            }
            if (completion.getTargetQuantity() == null) reasons.add("缺少应完成数量");
            if (completion.getConfirmedQuantity() == null) {
                reasons.add("缺少复核确认数量");
            } else if (completion.getConfirmedQuantity().signum() <= 0 && !confirmedZero) {
                reasons.add("复核确认数量必须大于零");
            } else if (confirmedZero && completion.getTargetQuantity() != null
                    && (completion.getTargetQuantity().signum() <= 0 || processAllocations.stream().anyMatch(row ->
                        row.getAllocatedQuantity() == null || row.getAllocatedQuantity().signum() <= 0))) {
                reasons.add("零值汇总的生产目标或报工分配数量无效");
            } else if (!confirmed && completion.getTargetQuantity() != null
                    && completion.getConfirmedQuantity().compareTo(completion.getTargetQuantity()) < 0) {
                reasons.add("复核确认数量为" + completion.getConfirmedQuantity().stripTrailingZeros().toPlainString()
                        + "，未达到应完成数量" + completion.getTargetQuantity().stripTrailingZeros().toPlainString());
            }
            if (completion.getLastEventId() == null) reasons.add("缺少对应的生产报工记录");
            if (completion.getLastReviewId() == null) reasons.add("缺少组长复核确认记录");
            if (StrUtil.isBlank(completion.getSourceEventIdsJson())) reasons.add("缺少来源报工明细");
            if (StrUtil.isBlank(completion.getSourceAllocationIdsJson())) reasons.add("缺少报工数量分配明细");
            if (StrUtil.isBlank(completion.getAggregateHash())) reasons.add("缺少生产复核汇总校验信息");
            if (!reasons.isEmpty()) {
                // 保留完整诊断，操作提示只给出当前要处理的一件事。
                var blocker = productionSourceBlocker(order, snapshot, "PRODUCTION_COMPLETION", reasons.get(0));
                blocker.setReason(processDescription(snapshot) + "：" + String.join("；", reasons));
                if (completion.getConfirmedQuantity() != null && completion.getConfirmedQuantity().signum() == 0
                        && completion.getLastReviewId() != null && completion.getLastEventId() != null) {
                    blocker.setSuggestion(processLabel(snapshot) + "的完成数量为 0，请在“报工管理”中核对各物料的产出数量。");
                }
                blockers.add(blocker);
                continue;
            }
            List<Long> declaredAllocationIds;
            try {
                declaredAllocationIds = JsonUtils.parseArray(completion.getSourceAllocationIdsJson(), Long.class);
            } catch (RuntimeException ex) {
                blockers.add(productionSourceBlocker(order, snapshot, "PRODUCTION_COMPLETION_SOURCE_ALLOCATIONS",
                        "报工数量分配明细格式损坏，无法核对生产复核来源"));
                continue;
            }
            Set<Long> expectedAllocationIds = processAllocations.stream()
                    .map(MesProcessPoolReportAllocationDO::getId)
                    .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
            if (expectedAllocationIds.isEmpty() || declaredAllocationIds == null
                    || expectedAllocationIds.size() != processAllocations.size()
                    || declaredAllocationIds.size() != expectedAllocationIds.size()
                    || !expectedAllocationIds.equals(new java.util.LinkedHashSet<>(declaredAllocationIds))) {
                logAllocationMismatch(order, snapshot, declaredAllocationIds, expectedAllocationIds);
                blockers.add(productionSourceBlocker(order, snapshot, "PRODUCTION_COMPLETION_SOURCE_ALLOCATIONS",
                        "生产复核记录中的报工数量分配明细与当前订单不一致"));
                continue;
            }
            var declaredEvents = JsonUtils.parseArray(completion.getSourceEventIdsJson(), Long.class);
            var expectedEvents = processAllocations.stream().map(MesProcessPoolReportAllocationDO::getEventId)
                    .collect(java.util.stream.Collectors.toSet());
            if (declaredEvents == null || declaredEvents.size() != expectedEvents.size()
                    || !expectedEvents.equals(new java.util.HashSet<>(declaredEvents))
                    || processAllocations.stream().noneMatch(row -> completion.getLastEventId().equals(row.getEventId())
                            && completion.getLastReviewId().equals(row.getReviewId()))) {
                throw sourceMissing(order, "PRODUCTION_EVENT_REVIEW_ALLOCATION_MISMATCH");
            }
            if (confirmedZero) logZeroCompletion(order, completion, "REVIEWED_ZERO_OUTPUT");
            ids.add(completion.getId());
        }
        addMissingReviewBlockers(order, missingReviews, allocations, blockers);
        if (!blockers.isEmpty()) {
            return new ProductionSources(List.of(), allocations, pendingEvents, List.copyOf(blockers));
        }
        // Never freeze or mark an unmatched row returned by the work-order-wide query.
        if (matched.size() != completions.size()) {
            throw sourceMissing(order, "PRODUCTION_COMPLETION_BINDING");
        }
        allocations.stream().filter(Objects::nonNull).map(MesProcessPoolReportAllocationDO::getId)
                .filter(Objects::nonNull).forEach(ids::add);
        return new ProductionSources(ids.stream().distinct().sorted().toList(), allocations, pendingEvents, List.of());
    }

    private static void logZeroCompletion(MesProcessPoolActiveOrderDO order, MesProcessPoolOrderProcessCompletionDO row,
                                          String reason) {
        log.warn("[completion-zero] tenantId={} workOrderId={} activeOrderId={} routeProcessId={} processId={} "
                        + "completionId={} confirmedQuantity={} reason={} pendingVerification=true",
                order.getTenantId(), order.getWorkOrderId(), order.getId(), row.getRouteProcessId(), row.getProcessId(),
                row.getId(), row.getConfirmedQuantity(), reason);
    }

    private void logCompletionBlockers(MesProcessPoolActiveOrderDO order, List<MesReleaseFlowBlocker> blockers) {
        log.warn("eDHR completion blocked: workOrderId={}, activeOrderId={}, blockers={}",
                order.getWorkOrderId(), order.getId(), blockers.stream()
                        .map(blocker -> "fieldCode=" + blocker.getFieldCode()
                                + ", routeProcessId=" + blocker.getRouteProcessId()
                                + ", processId=" + blocker.getProcessId()
                                + ", reason=" + blocker.getReason())
                        .collect(java.util.stream.Collectors.joining(" | ")));
    }

    private void logAllocationMismatch(MesProcessPoolActiveOrderDO order,
                                        MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                        List<Long> declaredAllocationIds, Set<Long> expectedAllocationIds) {
        Set<Long> missing = new java.util.LinkedHashSet<>(expectedAllocationIds);
        Set<Long> obsolete = declaredAllocationIds == null ? new java.util.LinkedHashSet<>()
                : new java.util.LinkedHashSet<>(declaredAllocationIds);
        missing.removeAll(obsolete);
        obsolete.removeAll(expectedAllocationIds);
        log.warn("eDHR completion allocation mismatch: workOrderId={}, activeOrderId={}, "
                        + "routeProcessId={}, processId={}, processName={}, declaredAllocationIds={}, expectedAllocationIds={}, "
                        + "missingFromReview={}, obsoleteInReview={}",
                order.getWorkOrderId(), order.getId(), snapshot.getRouteProcessId(), snapshot.getProcessId(),
                snapshot.getProcessNameSnapshot(), declaredAllocationIds, expectedAllocationIds, missing, obsolete);
    }

    // 缺少复核不代表没有报工。仅在分配和原始提交都不存在时，才提示填写，避免重复报工。
    private void addMissingReviewBlockers(MesProcessPoolActiveOrderDO order,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> missingReviews,
            List<MesProcessPoolReportAllocationDO> allocations, List<MesReleaseFlowBlocker> blockers) {
        if (missingReviews.isEmpty()) return;
        var submissions = eventMapper.selectProductionSubmitsByWorkOrderAndRoute(order.getWorkOrderId(), order.getRouteId());
        for (var snapshot : missingReviews) {
            boolean reported = allocations.stream().anyMatch(a -> a != null
                    && Objects.equals(order.getWorkOrderId(), a.getWorkOrderId())
                    && Objects.equals(snapshot.getRouteProcessId(), a.getRouteProcessId())
                    && Objects.equals(snapshot.getProcessId(), a.getProcessId()))
                    || submissions.stream().anyMatch(e -> Objects.equals(snapshot.getRouteProcessId(), e.getRouteProcessId())
                            && Objects.equals(snapshot.getProcessId(), e.getProcessId()));
            blockers.add(productionSourceBlocker(order, snapshot,
                    reported ? "PRODUCTION_COMPLETION" : "PRODUCTION_REPORT_REQUIRED", "缺少正式生产复核记录")
                    .setSuggestion(reported
                            ? "请在“报工管理”中核对" + processLabel(snapshot) + "的组长复核记录。"
                            : "请先填写" + processLabel(snapshot) + "的报工记录。"));
        }
    }

    private static String processLabel(MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        return StrUtil.isBlank(snapshot.getProcessNameSnapshot())
                ? "名称缺失的工序" : "“" + snapshot.getProcessNameSnapshot() + "”";
    }

    private static String processDescription(MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        return StrUtil.isBlank(snapshot.getProcessNameSnapshot()) ? "名称缺失的工序" : "工序" + processLabel(snapshot);
    }

    private MesReleaseFlowBlocker productionSourceBlocker(MesProcessPoolActiveOrderDO order,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot, String fieldCode, String reason) {
        String message = processDescription(snapshot) + "：" + reason;
        return formalSourceBlocker(order, fieldCode, MesReleaseFlowBlockerType.PRODUCTION_PROGRESS_NOT_COMPLETED,
                message, message + "。请在“报工管理”中核对报工和组长复核记录。")
                .setRouteProcessId(snapshot.getRouteProcessId()).setProcessId(snapshot.getProcessId());
    }

    // Validate ownership before filtering; an unfinished foreign task is not a missing inspection.
    private static void validateInspectionTaskBindings(MesProcessPoolActiveOrderDO order,
                                                        List<MesPqcInspectionTaskDO> tasks) {
        if (tasks == null) throw sourceMissing(order, "PQC_TASK");
        Set<Long> taskIds = new java.util.HashSet<>();
        for (var task : tasks) {
            if (task == null || task.getId() == null || !taskIds.add(task.getId())
                    || (task.getTenantId() != null && !Objects.equals(order.getTenantId(), task.getTenantId()))
                    || task.getQaProcessId() == null || task.getRegulationVersionId() == null
                    || task.getRouteProcessId() != null || task.getProcessId() != null
                    || !Objects.equals(order.getId(), task.getActiveOrderId())
                    || !Objects.equals(order.getWorkOrderId(), task.getWorkOrderId())
                    || !Objects.equals(order.getRouteId(), task.getRouteId())
                    || !Objects.equals(order.getRouteVersionId(), task.currentRouteVersionId())
                    || !(MesPqcInspectionTaskDO.TASK_STATUS_PENDING.equals(task.getTaskStatus())
                        || MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                        || MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus()))) {
                throw sourceMissing(order, "PROCESS_INSPECTION");
            }
        }
    }

    private List<Long> validateInspectionSources(MesProcessPoolActiveOrderDO order,
                                                   List<MesPqcInspectionTaskDO> tasks,
                                                   List<MesPqcProcessInspectionAggregateDetailDO> details,
                                                   Set<Long> concessionTaskIds) {
        List<Long> ids = new ArrayList<>();
        Set<Long> detailIds = new java.util.LinkedHashSet<>();
        Set<Long> sourcePieceIds = new java.util.LinkedHashSet<>();
        if (details.stream().anyMatch(Objects::isNull)) {
            throw sourceMissing(order, "PROCESS_INSPECTION");
        }
        for (MesPqcInspectionTaskDO task : tasks) {
            if (!MesPqcInspectionProgress.isCompleted(task, concessionTaskIds)
                    || task.getActualInspectionQuantity() == null || task.getActualInspectionQuantity() <= 0
                    || task.getSubmittedEventId() == null) {
                throw sourceMissing(order, "PROCESS_INSPECTION");
            }
            // Retain the original submission. Only ordinary approvals have aggregate rows.
            if (MesPqcInspectionProgress.isConceded(task, concessionTaskIds)) {
                ids.add(task.getId());
                continue;
            }
            Map<String, Integer> itemPlan = MesPqcInspectionItemPlan.require(task);
            List<MesPqcProcessInspectionAggregateDetailDO> detailMatches = details.stream()
                    .filter(item -> Objects.equals(task.getId(), item.getPqcTaskId()))
                    .toList();
            if (!detailMatches.stream().map(MesPqcProcessInspectionAggregateDetailDO::getItemCode)
                    .collect(java.util.stream.Collectors.toSet()).equals(itemPlan.keySet())) {
                throw sourceMissing(order, "PROCESS_INSPECTION");
            }
            var actualQuantities = detailMatches.stream().collect(java.util.stream.Collectors.groupingBy(
                    MesPqcProcessInspectionAggregateDetailDO::getItemCode,
                    java.util.stream.Collectors.summingInt(ignored -> 1)));
            if (!MesPqcInspectionItemPlan.matchesActualQuantities(task, actualQuantities,
                    task.getActualInspectionQuantity())) {
                throw sourceMissing(order, "PROCESS_INSPECTION");
            }
            for (MesPqcProcessInspectionAggregateDetailDO detail : detailMatches) {
                if (detail.getId() == null
                        || (detail.getTenantId() != null && !Objects.equals(order.getTenantId(), detail.getTenantId()))
                        || !Objects.equals(order.getId(), detail.getActiveOrderId())
                        || !Objects.equals(order.getWorkOrderId(), detail.getWorkOrderId())
                        || !Objects.equals(order.getRouteId(), detail.getRouteId())
                        || !Objects.equals(task.getRouteVersionId(), detail.getRouteVersionId())
                        || !Objects.equals(task.getRegulationVersionId(), detail.getRegulationVersionId())
                        || detail.getRouteProcessId() != null || detail.getProcessId() != null
                        || detail.getSourcePqcRecordId() == null
                        || detail.getSourcePieceDetailId() == null
                        || detail.getEventId() == null
                        || detail.getReviewId() == null
                        || detail.getSampleNo() == null
                        || !Objects.equals(task.getSubmittedEventId(), detail.getEventId())
                        || !Objects.equals(task.getActualInspectionQuantity(), detail.getActualInspectionQuantity())
                        || !detailIds.add(detail.getId())
                        || !sourcePieceIds.add(detail.getSourcePieceDetailId())) {
                    throw sourceMissing(order, "PROCESS_INSPECTION");
                }
            }
            for (var item : itemPlan.entrySet()) {
                List<Integer> sampleNos = detailMatches.stream()
                        .filter(detail -> Objects.equals(item.getKey(), detail.getItemCode()))
                        .map(MesPqcProcessInspectionAggregateDetailDO::getSampleNo).toList();
                if (!MesPqcInspectionItemPlan.completeSamples(task, item.getKey(), sampleNos)) {
                    throw sourceMissing(order, "PROCESS_INSPECTION");
                }
            }
            ids.add(task.getId());
        }
        if (detailIds.size() != details.size()) {
            throw sourceMissing(order, "PROCESS_INSPECTION");
        }
        ids.addAll(detailIds);
        return ids.stream().distinct().sorted().toList();
    }

    private MesTeamLeaderActiveOrderCompletionLossCondition toLossCondition(
            MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource source) {
        MesProFeedbackDO feedback = source.getFeedback();
        BigDecimal quantity = source.getFormalLossQuantity();
        boolean simulated = MesCompletionLossCheck.LEGACY_SIMULATION.equals(source.getDeterminationMode());
        if (quantity == null || quantity.signum() < 0 || source.getReplenishmentSources() == null
                || (simulated ? quantity.signum() != 0 : quantity.signum() == 0 && !Boolean.TRUE.equals(source.getZeroLossConfirmed()))) {
            throw sourceMissing(null, "LOSS_REPLENISHMENT_FACT_REQUIRED");
        }
        boolean actual = quantity.signum() > 0;
        Map<String, Object> lossSource = new LinkedHashMap<>();
        lossSource.put("determinationMode", source.getDeterminationMode());
        lossSource.put("event", source.getEvent());
        lossSource.put("feedback", source.getFeedback());
        lossSource.put("allocation", source.getAllocation());
        lossSource.put("review", source.getReview());
        lossSource.put("lossDetails", source.getLossDetails());
        lossSource.put("replenishmentSources", source.getReplenishmentSources());
        lossSource.put("formalLossQuantity", quantity);
        String sourceHash = sha256(JsonUtils.toJsonString(lossSource));
        return new MesTeamLeaderActiveOrderCompletionLossCondition()
                .setDeterminationMode(source.getDeterminationMode())
                .setEventId(source.getEvent().getId()).setFeedbackId(feedback.getId())
                .setReviewId(source.getReview().getId()).setSourceRevisionId(source.getReview().getSourceRevisionId())
                .setLossDetails(source.getLossDetails())
                .setProcessId(source.getSnapshot().getProcessId())
                .setRouteProcessId(source.getSnapshot().getRouteProcessId())
                .setStatus(actual ? MesTeamLeaderActiveOrderCompletionLossCondition.REQUIRED
                        : MesTeamLeaderActiveOrderCompletionLossCondition.NO_LOSS)
                .setHasActualLoss(actual).setLossQuantity(quantity)
                .setReplenishmentSources(source.getReplenishmentSources())
                .setZeroLossConfirmationSnapshot(actual ? null
                        : JsonUtils.toJsonString(Map.of("eventId", source.getEvent().getId(),
                        "feedbackId", feedback.getId(), "status", simulated ? MesCompletionLossCheck.LEGACY_SIMULATION : "NO_FORMAL_LOSS",
                        "confirmed", source.getZeroLossConfirmed())))
                .setSourceHash(sourceHash);
    }

    // Only additional, unreviewed CURRENT rows may be omitted. Never rewrite a completion
    // that already claims one of those events or allocations as an approved source.
    private static Set<Long> pendingEventIds(MesProcessPoolActiveOrderDO order,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots, List<MesProcessPoolReportAllocationDO> allocations) {
        Set<Long> pending = new java.util.HashSet<>();
        for (var row : allocations) {
            if (row != null && row.getReviewId() != null) continue;
            validateAllocationBinding(order, snapshots, row);
            if (!MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT.equals(row.getLifecycleStatus())
                    || row.getAllocatedQuantity() == null || row.getAllocatedQuantity().signum() <= 0) {
                throw sourceMissing(order, "PRODUCTION_ALLOCATION_BINDING");
            }
            pending.add(row.getEventId());
        }
        if (allocations.stream().anyMatch(row -> row.getReviewId() != null && pending.contains(row.getEventId()))) {
            throw sourceMissing(order, "PRODUCTION_EVENT_REVIEW_ALLOCATION_MISMATCH");
        }
        return pending;
    }

    private static boolean belongsToOrder(MesProcessPoolActiveOrderDO order,
                                          MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        return snapshot != null && snapshot.getRouteProcessId() != null && snapshot.getProcessId() != null
                && Objects.equals(order.getId(), snapshot.getActiveOrderId())
                && Objects.equals(order.getTenantId(), snapshot.getTenantId())
                && Objects.equals(order.getWorkOrderId(), snapshot.getWorkOrderId())
                && Objects.equals(order.getRouteId(), snapshot.getRouteId())
                && Objects.equals(order.getRouteVersionId(), snapshot.getRouteVersionId());
    }

    private static void validateAllocationBinding(MesProcessPoolActiveOrderDO order,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots, MesProcessPoolReportAllocationDO allocation) {
        if (allocation == null || allocation.getId() == null || allocation.getEventId() == null
                || allocation.getLeaderUserId() == null
                || !Objects.equals(order.getTenantId(), allocation.getTenantId())
                || !Objects.equals(order.getId(), allocation.getActiveOrderId())
                || !Objects.equals(order.getWorkOrderId(), allocation.getWorkOrderId())
                || snapshots.stream().filter(snapshot -> belongsToOrder(order, snapshot)
                    && Objects.equals(snapshot.getRouteProcessId(), allocation.getRouteProcessId())
                    && Objects.equals(snapshot.getProcessId(), allocation.getProcessId())).count() != 1) {
            throw sourceMissing(order, "PRODUCTION_ALLOCATION_BINDING");
        }
    }

    private Map<String, Object> freezeProductionFacts(MesProcessPoolActiveOrderDO order,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesProcessPoolReportAllocationDO> allocations, boolean verifyArchivedQuantity) {
        Set<Long> eventIds = new java.util.TreeSet<>();
        Set<Long> reviewIds = new java.util.TreeSet<>();
        for (MesProcessPoolReportAllocationDO allocation : allocations) {
            validateAllocationBinding(order, snapshots, allocation);
            if (allocation.getReviewId() == null) {
                throw sourceMissing(order, "PRODUCTION_ALLOCATION_BINDING");
            }
            eventIds.add(allocation.getEventId());
            reviewIds.add(allocation.getReviewId());
        }
        Map<Long, MesProProcessPoolEventDO> events = new LinkedHashMap<>();
        List<Map<String, Object>> frozenEvents = new ArrayList<>();
        // Existing allocation locks precede these reads. NOWAIT prevents an event-first writer wait cycle.
        // Do not catch/retry lock failures: the outer Tx-A must roll back unchanged.
        for (Long id : eventIds) {
            MesProProcessPoolEventDO event = eventMapper.selectByIdForUpdateNowait(id);
            if (event == null || !Objects.equals(id, event.getId())
                    || !Objects.equals(order.getTenantId(), event.getTenantId())
                    || !"PRODUCTION_SUBMIT".equals(event.getEventType())
                    || event.getRouteId() == null
                    || event.getRouteProcessId() == null || event.getProcessId() == null
                    || StrUtil.isBlank(event.getRawPayload())
                    || !isJsonObject(event.getRawPayload())) {
                throw sourceMissing(order, "PRODUCTION_EVENT_SNAPSHOT:" + id);
            }
            events.put(id, event);
            Map<String, Object> frozen = new LinkedHashMap<>();
            frozen.put("id", id);
            frozen.put("tenantId", event.getTenantId());
            frozen.put("eventType", event.getEventType());
            frozen.put("workOrderId", event.getWorkOrderId());
            frozen.put("routeId", event.getRouteId());
            frozen.put("routeProcessId", event.getRouteProcessId());
            frozen.put("processId", event.getProcessId());
            frozen.put("rawPayload", event.getRawPayload());
            if (verifyArchivedQuantity) frozen.put("reportOutputQuantity", event.getReportOutputQuantity());
            frozen.put("payloadContentHash", sha256(event.getRawPayload()));
            frozen.put("actualEmployeeId", event.getActualEmployeeId());
            frozen.put("deviceAccountId", event.getDeviceAccountId());
            frozen.put("signatureId", event.getSignatureId());
            frozen.put("signatureUserId", event.getSignatureUserId());
            frozen.put("signatureSnapshot", event.getSignatureSnapshot());
            frozen.put("serverSubmitTime", event.getServerSubmitTime());
            frozenEvents.add(frozen);
        }
        Map<Long, MesProcessPoolSubmissionReviewDO> reviews = new LinkedHashMap<>();
        List<Map<String, Object>> frozenReviews = new ArrayList<>();
        for (Long id : reviewIds) {
            MesProcessPoolSubmissionReviewDO review = reviewMapper.selectByIdForUpdateNowait(id);
            if (review == null || !Objects.equals(id, review.getId())
                    || !Objects.equals(order.getTenantId(), review.getTenantId())
                    || !"PRODUCTION".equals(review.getLeaderType()) || !"APPROVED".equals(review.getReviewStatus())
                    || review.getLeaderUserId() == null || review.getReviewedAt() == null
                    || review.getReviewSignatureId() == null
                    || !Objects.equals(review.getLeaderUserId(), review.getReviewSignatureUserId())
                    || StrUtil.isBlank(review.getReviewSignatureSnapshotJson())) {
                throw sourceMissing(order, "PRODUCTION_REVIEW_SNAPSHOT:" + id);
            }
            var signature = JsonUtils.parseTree(review.getReviewSignatureSnapshotJson());
            if (signature == null || !signature.isObject()
                    || !Objects.equals(String.valueOf(review.getReviewSignatureId()), signature.path("signatureId").asText())
                    || !Objects.equals(String.valueOf(review.getLeaderUserId()), signature.path("actorId").asText())
                    || !Objects.equals(String.valueOf(review.getEventId()), signature.path("processPoolEventId").asText())
                    || !"TEAM_LEADER_REVIEW".equals(signature.path("actionType").asText())
                    || !"PRODUCTION_SUBMIT".equals(signature.path("eventType").asText())
                    || !"PRODUCTION".equals(signature.path("leaderType").asText())
                    || !"APPROVED".equals(signature.path("reviewStatus").asText())) {
                throw sourceMissing(order, "PRODUCTION_REVIEW_SIGNATURE:" + id);
            }
            reviews.put(id, review);
            Map<String, Object> frozen = new LinkedHashMap<>();
            frozen.put("id", id);
            frozen.put("tenantId", review.getTenantId());
            frozen.put("eventId", review.getEventId());
            frozen.put("leaderUserId", review.getLeaderUserId());
            frozen.put("leaderType", review.getLeaderType());
            frozen.put("reviewStatus", review.getReviewStatus());
            frozen.put("reviewedAt", review.getReviewedAt());
            frozen.put("reviewSignatureId", review.getReviewSignatureId());
            frozen.put("reviewSignatureUserId", review.getReviewSignatureUserId());
            frozen.put("reviewSignatureSnapshotJson", review.getReviewSignatureSnapshotJson());
            frozenReviews.add(frozen);
        }
        for (MesProcessPoolReportAllocationDO allocation : allocations) {
            var event = events.get(allocation.getEventId());
            var review = reviews.get(allocation.getReviewId());
            // Shared sources may belong to a different work order, route and route process.
            if (!Objects.equals(event.getProcessId(), allocation.getProcessId())
                    || !Objects.equals(review.getEventId(), event.getId())) {
                throw sourceMissing(order, "PRODUCTION_EVENT_REVIEW_ALLOCATION_MISMATCH");
            }
        }
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("formatVersion", 1);
        facts.put("events", frozenEvents);
        facts.put("reviews", frozenReviews);
        return facts;
    }

    private static boolean isJsonObject(String json) {
        var node = JsonUtils.parseTree(json);
        return node != null && node.isObject();
    }

    private String canonicalSourceSeed(MesProcessPoolActiveOrderDO order,
                                               MesProWorkOrderDO workOrder,
                                               List<MesProcessPoolActiveOrderPickListBindingDO> pickListBindings,
                                               Map<Long, List<MesProcessPoolActiveOrderPickListBindingItemDO>> pickListItems,
                                               List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
                                               List<MesProcessPoolReportAllocationDO> allocations,
                                               MesProductionCompletionRows completionRows,
                                               List<MesPqcInspectionTaskDO> tasks,
                                               List<MesPqcProcessInspectionAggregateDetailDO> details,
                                               List<ConcessionEvidence> concessions,
                                               Map<String, Object> productionFacts, com.fasterxml.jackson.databind.JsonNode archivedSource,
                                               List<MesActiveOrderReplenishmentQueryService.Line> replenishments,
                                               List<MesOrderException> orderExceptions,
                                               List<MesTeamLeaderActiveOrderReleaseBlocker> pendingLossSources,
                                               String simulationLossReviewKey,
                                               boolean confirmIncompleteProgress, boolean confirmNoReplenishmentInfo) {
        Map<String, Object> seed = new LinkedHashMap<>();
        if (!orderExceptions.isEmpty()) seed.put("orderExceptions", orderExceptions);
        if (!pendingLossSources.isEmpty()) seed.put("pendingLossSources", pendingLossSources);
        if (simulationLossReviewKey != null) seed.put("simulationLossReviewKey", simulationLossReviewKey);
        if (confirmIncompleteProgress) seed.put("confirmIncompleteProgress", true);
        // Retain the exact request flag for idempotent replay; it never determines loss quantity.
        if (confirmNoReplenishmentInfo) seed.put("confirmNoReplenishmentInfo", true);
        Map<String, Object> orderBinding = new LinkedHashMap<>();
        orderBinding.put("id", order.getId());
        orderBinding.put("tenantId", order.getTenantId());
        orderBinding.put("workOrderId", order.getWorkOrderId());
        orderBinding.put("routeId", order.getRouteId());
        orderBinding.put("routeVersionId", order.getRouteVersionId());
        orderBinding.put("leaderUserId", order.getLeaderUserId());
        seed.put("activeOrderBinding", orderBinding);
        Map<String, Object> workOrderBinding = new LinkedHashMap<>();
        workOrderBinding.put("id", workOrder.getId());
        workOrderBinding.put("productId", workOrder.getProductId());
        workOrderBinding.put("batchCode", workOrder.getBatchCode());
        seed.put("workOrderBinding", workOrderBinding);
        seed.put("pickListBindings", pickListBindings);
        seed.put("pickListBindingItems", pickListItems);
        seed.put("replenishmentDocuments", replenishments);
        if (!OrderPickSelection.manual(OrderPickSelection.read(order.getPickSelectionJson()))
                && snapshots.stream().anyMatch(s -> s.getProductionConfigSnapshotJson() != null
                && s.getProductionConfigSnapshotJson().contains("\"inputReplacements\""))) {
            // 重新核验旧回执时沿用该回执的编号版本，仅从当前原始分录重建引用，不分配新号码。
            var numbers = archivedSource == null ? new MappedLotNumbers(lotRegistry::issue)
                    : MappedLotNumbers.archived(com.alibaba.fastjson.JSON.parseObject(archivedSource.toString()));
            var evidence = MappedMaterialEvidence.read(com.alibaba.fastjson.JSON.parseObject(JsonUtils.toJsonString(seed)), numbers);
            var inputs = FrozenReplacementLots.capture(snapshots, evidence);
            if (!inputs.isEmpty()) {
                seed.put(FrozenReplacementLots.KEY, inputs);
                if (archivedSource == null || archivedSource.has(MappedLotNumbers.KEY)) {
                    seed.put(MappedLotNumbers.KEY, numbers.snapshot());
                }
            }
        }
        seed.put("snapshots", snapshots);
        seed.put("allocations", allocations);
        seed.put("productionFacts", productionFacts);
        if (archivedSource != null && archivedSource.has("finishedOutput")) {
            seed.put("finishedOutput", archivedSource.get("finishedOutput"));
        }
        // Backfill status/id/error and audit timestamps are outputs of write(), not replay source facts.
        completionRows.freezeInto(seed);
        seed.put("pqcTasks", tasks);
        seed.put("pqcDetails", details);
        if (!concessions.isEmpty()) seed.put("pqcConcessions", concessions);
        return JsonUtils.toJsonString(seed);
    }

    private static String signatureSnapshot(
            List<MesProcessPoolOrderProcessCompletionDO> completions,
            List<MesPqcInspectionTaskDO> tasks,
            List<MesPqcProcessInspectionAggregateDetailDO> details,
            List<ConcessionEvidence> concessions,
            MesTeamLeaderActiveOrderReleaseLossSourceReadResult lossSources) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("productionCompletionSignatures", completions);
        snapshot.put("pqcTaskSignatures", tasks);
        snapshot.put("pqcDetailSignatures", details);
        if (!concessions.isEmpty()) snapshot.put("pqcConcessions", concessions);
        snapshot.put("lossSignatures", lossSources.getProcessSources());
        return JsonUtils.toJsonString(snapshot);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 digest is unavailable", exception);
        }
    }

    private static RuntimeException sourceMissing(MesProcessPoolActiveOrderDO order, String field) {
        return exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                order == null ? null : order.getId(), field);
    }

    private static RuntimeException sourceMissingById(Long activeOrderId, String field) {
        return exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId, field);
    }

    private static MesReleaseFlowBlocker formalSourceBlocker(
            MesProcessPoolActiveOrderDO order, String fieldCode, MesReleaseFlowBlockerType type,
            String reason, String suggestion) {
        return new MesReleaseFlowBlocker().setBlockerType(type)
                .setObjectType("ACTIVE_ORDER")
                .setObjectId(order.getId() == null ? null : String.valueOf(order.getId()))
                .setObjectCode(String.valueOf(order.getWorkOrderId()))
                .setFieldCode(fieldCode)
                .setReason(reason)
                .setSuggestion(suggestion);
    }
}
