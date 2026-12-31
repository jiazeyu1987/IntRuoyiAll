package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowIdempotency;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStage;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver.ConcessionEvidence;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCandidates;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class MesTeamLeaderActiveOrderReleaseGenerationService {
    @jakarta.annotation.Resource private MesPackagingLeaderAccess packagingAccess;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper productionEventMapper;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;
    @jakarta.annotation.Resource
    private MesPqcConcessionProgressResolver concessionProgressResolver;
    @jakarta.annotation.Resource
    private MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort;

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final int MAX_APPLY_REMARK_LENGTH = 500;
    private static final String BUSINESS_KEY_PREFIX = "PQC_RELEASE";
    private static final String TASK_TYPE_PQC_RELEASE = "PQC_PRODUCTION_RELEASE";
    private static final String BUSINESS_SCOPE_RELEASE_APPLICATION = "RELEASE_APPLICATION";
    private static final String NONCONFORMANCE_REWORK = "NONCONFORMANCE_REWORK";
    private static final String REWORK_CYCLE_PREFIX = "REWORK:";

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProcessPoolOrderProcessCompletionMapper completionMapper;
    private final MesProcessPoolReportAllocationMapper allocationMapper;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    private final MesProEdhrWorkTaskMapper workTaskMapper;
    private final MesTeamLeaderActiveOrderReleaseApplicationPersistenceService persistenceService;
    private final MesProductionReleaseRequiredCandidateResolver candidateResolver;
    private final MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher sourceSnapshotHasher;
    private final MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    private final MesProEdhrNonconformanceReviewService nonconformanceReviewService;

    public MesTeamLeaderActiveOrderReleaseGenerationService(
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProWorkOrderMapper workOrderMapper,
            MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
            MesProcessPoolOrderProcessCompletionMapper completionMapper,
            MesPqcInspectionTaskMapper pqcTaskMapper,
            MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper,
            MesProcessPoolReportAllocationMapper allocationMapper,
            MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper,
            MesProEdhrWorkTaskMapper workTaskMapper,
            MesTeamLeaderActiveOrderReleaseApplicationPersistenceService persistenceService,
            MesProductionReleaseRequiredCandidateResolver candidateResolver,
            MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher sourceSnapshotHasher,
            MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper,
            MesProEdhrNonconformanceReviewService nonconformanceReviewService) {
        this.activeOrderMapper = activeOrderMapper;
        this.workOrderMapper = workOrderMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.completionMapper = completionMapper;
        this.allocationMapper = allocationMapper;
        this.pqcTaskMapper = pqcTaskMapper;
        this.aggregateDetailMapper = aggregateDetailMapper;
        this.applicationMapper = applicationMapper;
        this.workTaskMapper = workTaskMapper;
        this.persistenceService = persistenceService;
        this.candidateResolver = candidateResolver;
        this.sourceSnapshotHasher = sourceSnapshotHasher;
        this.pickListBindingMapper = pickListBindingMapper;
        this.nonconformanceReviewService = nonconformanceReviewService;
    }

    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("RELEASE_GENERATE")
    public MesTeamLeaderActiveOrderReleaseApplicationResult generate(
            Long leaderUserId, MesTeamLeaderActiveOrderReleaseApplyCommand command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", leaderUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", command == null ? null : command.getActiveOrderId());

        return generate(leaderUserId, command, null);
    }

    /** Called only after the original applicant's correction task has been locked and validated. */
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("RELEASE_GENERATE_CORRECTION")
    public MesTeamLeaderActiveOrderReleaseApplicationResult generateCorrection(
            Long leaderUserId, MesTeamLeaderActiveOrderReleaseApplyCommand command, Long rejectedApplicationId) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", leaderUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", command == null ? null : command.getActiveOrderId());

        if (rejectedApplicationId == null || rejectedApplicationId <= 0) {
            throw new IllegalArgumentException("补正必须关联正式驳回申请");
        }
        return generate(leaderUserId, command, rejectedApplicationId);
    }

    private MesTeamLeaderActiveOrderReleaseApplicationResult generate(
            Long leaderUserId, MesTeamLeaderActiveOrderReleaseApplyCommand command, Long rejectedApplicationId) {
        String requestKey = validateCommand(leaderUserId, command);
        Long tenantId = requireTenantId();
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrder(command.getActiveOrderId(), leaderUserId);
        MesProWorkOrderDO workOrder = requireWorkOrder(activeOrder);
        String batchCode = requireBatchCode(workOrder);
        Long latestReworkCycleId = latestReworkCycleId(activeOrder.getId());
        String businessKey = businessKey(tenantId, activeOrder, workOrder, batchCode, latestReworkCycleId);
        if (rejectedApplicationId != null) {
            businessKey = DigestUtil.sha256Hex(businessKey + "|CORRECTION:" + rejectedApplicationId);
        }

        MesProcessPoolActiveOrderReleaseApplicationDO existing =
                rejectedApplicationId == null ? findExistingApplication(activeOrder.getId(), requestKey, businessKey)
                        : applicationMapper.selectByBusinessIdempotencyKey(activeOrder.getId(), businessKey);
        if (existing != null) {
            return persistenceService.toResult(requireCurrentApplication(existing));
        }

        // Successful application replay is read-only; only new applications must pass the
        // authoritative NCR/work-order freeze gate before any pending task can be created.
        nonconformanceReviewService.ensureWorkOrderNotFrozen(workOrder.getId(), "申请PQC生产放行");
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = requireSnapshots(activeOrder);
        requireValidProductionAllocations(activeOrder, snapshots);
        boolean confirmed = Boolean.TRUE.equals(command.getConfirmIncompleteProgress());
        // A client checkbox alone must not excuse missing records. Check Tx-A's immutable order/route/batch evidence.
        var receipt = confirmed ? completionReceiptPort.getByActiveOrderId(activeOrder.getId(), tenantId) : null;
        String frozen = matchesOrder(receipt, tenantId, activeOrder, batchCode) ? receipt.getFormalSourceSnapshotJson() : null;
        List<MesProcessPoolOrderProcessCompletionDO> completions =
                requireFormalProductionCompletions(activeOrder, snapshots, confirmed, frozen, receipt);
        // 补正必须有实际补检或正式让步证据，不能凭原完工时的不足确认和附件再次跳过必检。
        InspectionEvidence inspectionEvidence = requireFormalInspectionCompletions(activeOrder,
                rejectedApplicationId == null && confirmed, frozen);
        List<MesProcessPoolActiveOrderPickListBindingDO> pickListBindings =
                pickListBindingMapper.selectListByActiveOrderId(activeOrder.getId());
        if (pickListBindings == null
                || (pickListBindings.isEmpty() && !hasFrozenMissingPickList(tenantId, activeOrder, batchCode))
                || pickListBindings.stream().anyMatch(binding -> binding == null || binding.getId() == null
                || binding.getPickListId() == null || StrUtil.isBlank(binding.getSourceSnapshotHash()))) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, null,
                    "RELEASE_APPLICATION", String.valueOf(activeOrder.getId()), null,
                    "active order lacks the complete formal pick-list binding set",
                    "retry completion after all formal production pick lists are available");
        }
        String sourceSnapshotHash = sourceSnapshotHasher.hash(
                new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input(
                        tenantId, activeOrder, workOrder, pickListBindings, snapshots, completions,
                        inspectionEvidence.tasks(), inspectionEvidence.details(), inspectionEvidence.concessions()));

        MesProductionReleaseRoleCandidates candidates = candidateResolver.resolveRequiredCandidates(
                tenantId, MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER);
        MesProcessPoolActiveOrderReleaseApplicationDO application =
                buildApplication(activeOrder, workOrder, batchCode, requestKey, businessKey,
                        sourceSnapshotHash, leaderUserId, command.getApplyRemark());
        return persistenceService.persistPending(application, candidates);
    }

    private boolean hasFrozenMissingPickList(Long tenantId, MesProcessPoolActiveOrderDO order, String batchCode) {
        var receipt = completionReceiptPort.getByActiveOrderId(order.getId(), tenantId);
        return MesTeamLeaderBatchRecordBackfillCommand.hasMissingPickList(receipt)
                && matchesOrder(receipt, tenantId, order, batchCode);
    }

    private static boolean matchesOrder(MesFlow6CompletionBackfillReceipt receipt, Long tenantId,
                                        MesProcessPoolActiveOrderDO order, String batchCode) {
        return receipt != null && Objects.equals(tenantId, receipt.getTenantId())
                && Objects.equals(order.getId(), receipt.getActiveOrderId())
                && Objects.equals(order.getWorkOrderId(), receipt.getWorkOrderId())
                && Objects.equals(order.getRouteId(), receipt.getRouteId())
                && Objects.equals(order.getRouteVersionId(), receipt.getRouteVersionId())
                && Objects.equals(batchCode, receipt.getBatchCode())
                && MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED.equals(receipt.getStatus());
    }

    public MesTeamLeaderActiveOrderReleaseApplicationResult replayExisting(
            Long leaderUserId, MesTeamLeaderActiveOrderReleaseApplyCommand command) {
        String requestKey = validateCommand(leaderUserId, command);
        Long tenantId = requireTenantId();
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrder(command.getActiveOrderId(), leaderUserId);
        MesProWorkOrderDO workOrder = requireWorkOrder(activeOrder);
        String batchCode = requireBatchCode(workOrder);
        Long latestReworkCycleId = latestReworkCycleId(activeOrder.getId());
        String businessKey = businessKey(tenantId, activeOrder, workOrder, batchCode, latestReworkCycleId);
        MesProcessPoolActiveOrderReleaseApplicationDO existing =
                findExistingApplication(activeOrder.getId(), requestKey, businessKey);
        return existing == null ? null : persistenceService.toResult(requireCurrentApplication(existing));
    }

    public MesTeamLeaderActiveOrderReleaseApplicationResult get(Long userId, Long activeOrderId) {
        if (userId == null || activeOrderId == null || activeOrderId <= 0) {
            throw forbidden(activeOrderId);
        }
        MesProcessPoolActiveOrderReleaseApplicationDO application =
                applicationMapper.selectLatestByActiveOrderId(activeOrderId);
        if (application == null) {
            throw blocker(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE, null,
                    "RELEASE_APPLICATION", null, String.valueOf(activeOrderId),
                    "production release application does not exist",
                    "complete the SP-1 production release application first");
        }
        requireCurrentApplication(application);
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(activeOrderId);
        if (activeOrder == null) {
            throw forbidden(activeOrderId);
        }
        if (!(Objects.equals(userId, activeOrder.getLeaderUserId()) || packagingAccess.canAccess(userId, activeOrder))) {
            MesProEdhrWorkTaskDO task = application.getPqcReleaseWorkTaskId() == null
                    ? null : workTaskMapper.selectById(application.getPqcReleaseWorkTaskId());
            if (!isFrozenPqcCandidate(task, application, userId)) {
                throw forbidden(activeOrderId);
            }
        }
        return persistenceService.toResult(application);
    }

    private String validateCommand(Long leaderUserId, MesTeamLeaderActiveOrderReleaseApplyCommand command) {
        if (leaderUserId == null || command == null || command.getActiveOrderId() == null
                || command.getActiveOrderId() <= 0) {
            throw forbidden(command == null ? null : command.getActiveOrderId());
        }
        String remark = StrUtil.trim(command.getApplyRemark());
        if (remark != null && remark.length() > MAX_APPLY_REMARK_LENGTH) {
            throw blocker(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION, null,
                    "RELEASE_APPLICATION", null, String.valueOf(command.getActiveOrderId()),
                    "applyRemark exceeds 500 characters", "shorten applyRemark to at most 500 characters");
        }
        command.setApplyRemark(remark);
        return MesReleaseFlowIdempotency.requireKey(command.getIdempotencyKey());
    }

    private Long requireTenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || tenantId <= 0) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, null,
                    "TENANT", null, null, "tenant context is required", "retry in an authenticated tenant context");
        }
        return tenantId;
    }

    private MesProcessPoolActiveOrderDO requireActiveOrder(Long activeOrderId, Long leaderUserId) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null || !(Objects.equals(leaderUserId, activeOrder.getLeaderUserId()) || packagingAccess.canAccess(leaderUserId, activeOrder))) {
            throw forbidden(activeOrderId);
        }
        if (!STATUS_ACTIVE.equals(activeOrder.getActiveStatus()) || activeOrder.getWorkOrderId() == null
                || activeOrder.getRouteId() == null || activeOrder.getRouteVersionId() == null) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, null,
                    "ACTIVE_ORDER", String.valueOf(activeOrderId), null,
                    "active order lacks an active frozen route identity",
                    "repair the active order and published route version before applying");
        }
        return activeOrder;
    }

    private MesProWorkOrderDO requireWorkOrder(MesProcessPoolActiveOrderDO activeOrder) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectByIdForUpdate(activeOrder.getWorkOrderId());
        if (workOrder == null || workOrder.getProductId() == null) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, null,
                    "WORK_ORDER", String.valueOf(activeOrder.getWorkOrderId()), null,
                    "formal work order and product identity are required",
                    "repair the formal work order before applying");
        }
        return workOrder;
    }

    private String requireBatchCode(MesProWorkOrderDO workOrder) {
        String batchCode = StrUtil.trim(workOrder.getBatchCode());
        if (StrUtil.isBlank(batchCode)) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, null,
                    "WORK_ORDER", String.valueOf(workOrder.getId()), workOrder.getCode(),
                    "formal batch code is required", "assign the formal production batch code before applying");
        }
        return batchCode;
    }

    private List<MesProcessPoolActiveOrderProcessSnapshotDO> requireSnapshots(
            MesProcessPoolActiveOrderDO activeOrder) {
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots =
                processSnapshotMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId());
        if (snapshots == null || snapshots.isEmpty()) {
            throw frozenRouteBlocker(activeOrder, null, null, "frozen route process snapshot is missing");
        }
        Set<ProcessIdentity> identities = new LinkedHashSet<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            if (snapshot == null || snapshot.getId() == null
                    || !Objects.equals(activeOrder.getId(), snapshot.getActiveOrderId())
                    || !Objects.equals(activeOrder.getWorkOrderId(), snapshot.getWorkOrderId())
                    || !Objects.equals(activeOrder.getRouteId(), snapshot.getRouteId())
                    || !Objects.equals(activeOrder.getRouteVersionId(), snapshot.getRouteVersionId())
                    || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null
                    || !identities.add(new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId()))) {
                throw frozenRouteBlocker(activeOrder,
                        snapshot == null ? null : snapshot.getRouteProcessId(),
                        snapshot == null ? null : snapshot.getProcessId(),
                        "frozen route process snapshot is incomplete or duplicated");
            }
        }
        return List.copyOf(snapshots);
    }

    private List<MesProcessPoolOrderProcessCompletionDO> requireFormalProductionCompletions(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots, boolean confirmIncompleteProgress, String frozen,
            MesFlow6CompletionBackfillReceipt receipt) {
        List<MesProcessPoolOrderProcessCompletionDO> all = Objects.requireNonNull(
                completionMapper.selectListByWorkOrderIds(List.of(activeOrder.getWorkOrderId())), "PRODUCTION_COMPLETIONS_REQUIRED");
        // SP-1 必须再次核对 Tx-A 冻结的实绩，不能仅凭前端勾选允许零数量。
        var issues = frozen == null || frozen.isBlank() ? List.<MesOrderException>of() : MesOrderException.fromSnapshot(frozen);
        boolean frozenZero = issues.stream().anyMatch(issue -> MesOrderException.PRODUCTION_ZERO_CONFIRMED.equals(issue.code()));
        if (frozenZero || all.stream().anyMatch(MesProductionCompletionRows::zero)) {
            var seed = frozenZero ? MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(frozen) : null;
            if (!confirmIncompleteProgress || seed == null || !seed.path("confirmIncompleteProgress").isBoolean()
                    || !seed.path("confirmIncompleteProgress").booleanValue() || receipt.getBatchRecordId() == null
                    || all.stream().filter(MesProductionCompletionRows::zero)
                            .anyMatch(row -> issues.stream().noneMatch(issue -> issue.identifiesZero(row.getId())))
                    || !MesProductionCompletionRows.split(all).matches(seed)) {
                throw blocker(MesReleaseFlowBlockerType.PRODUCTION_PROGRESS_NOT_COMPLETED, null,
                        "ACTIVE_ORDER", String.valueOf(activeOrder.getId()), null,
                        "零数量工序缺少已确认的完工异常，或生产来源与完工回执不一致", "请核对完工回执和工序复核明细");
            }
        }
        Set<ProcessIdentity> pending = new LinkedHashSet<>();
        if (confirmIncompleteProgress && MesOrderException.confirmedIncomplete(frozen, MesOrderException.PRODUCTION_INCOMPLETE)) {
            var seed = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(frozen);
            if (seed.path("pendingLossSources").isArray()) {
                for (var b : MesPendingLossFacts.missingSources(seed)) {
                    if (MesPendingLossFacts.missingFeedback(b)) pending.add(new ProcessIdentity(b.getRouteProcessId(), b.getProcessId()));
                }
            }
        }
        List<MesProcessPoolOrderProcessCompletionDO> matched = new ArrayList<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            List<MesProcessPoolOrderProcessCompletionDO> candidates = all.stream()
                    .filter(item -> item != null
                            && Objects.equals(activeOrder.getWorkOrderId(), item.getWorkOrderId())
                            && Objects.equals(snapshot.getRouteProcessId(), item.getRouteProcessId())
                            && Objects.equals(snapshot.getProcessId(), item.getProcessId()))
                    .toList();
            boolean missing = pending.contains(new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId()));
            if (candidates.isEmpty() && missing) continue;
            var row = candidates.size() == 1 ? candidates.get(0) : null;
            if (missing && frozenZero && MesProductionCompletionRows.isUnreported(row)) {
                // 仅纳入与 PQC 同口径的防变更摘要；该行没有回填、报工或签名。
                matched.add(row);
                continue;
            }
            boolean allowZero = frozenZero && MesProductionCompletionRows.zero(row)
                    && receipt.getBatchRecordId().equals(row.getBackfillExecutionId());
            if (row == null || !isFormalProductionComplete(row, confirmIncompleteProgress, allowZero)) {
                throw progressBlocker(MesReleaseFlowBlockerType.PRODUCTION_PROGRESS_NOT_COMPLETED,
                        activeOrder, snapshot, "formal production progress is below 100%",
                        "complete and backfill the production confirmation for this frozen process");
            }
            matched.add(row);
        }
        return List.copyOf(matched);
    }

    private boolean isFormalProductionComplete(MesProcessPoolOrderProcessCompletionDO completion,
                                               boolean confirmIncompleteProgress, boolean allowZero) {
        return completion.getId() != null
                && (MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED.equals(completion.getCompletionStatus())
                    || (confirmIncompleteProgress && MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS.equals(completion.getCompletionStatus())))
                && MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_SUCCESS.equals(completion.getBackfillStatus())
                && completion.getBackfillExecutionId() != null
                && positive(completion.getTargetQuantity())
                && completion.getConfirmedQuantity() != null
                && (completion.getConfirmedQuantity().signum() > 0 || allowZero)
                && (confirmIncompleteProgress || completion.getConfirmedQuantity().compareTo(completion.getTargetQuantity()) >= 0)
                && completion.getLastEventId() != null && completion.getLastReviewId() != null
                && StrUtil.isNotBlank(completion.getSourceEventIdsJson())
                && StrUtil.isNotBlank(completion.getSourceAllocationIdsJson())
                && StrUtil.isNotBlank(completion.getAggregateHash())
                && StrUtil.isNotBlank(completion.getBackfillIdempotencyKey());
    }

    private void requireValidProductionAllocations(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        Map<ProcessIdentity, BigDecimal> targetQuantityByProcess = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            targetQuantityByProcess.put(new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId()),
                    MesProductionQuantityRange.of(snapshot).upper());
        }

        var allocations = list(allocationMapper.selectListByActiveOrderIds(List.of(activeOrder.getId())));
        for (MesProcessPoolReportAllocationDO allocation : allocations) {
            if (allocation == null || !Objects.equals(activeOrder.getId(), allocation.getActiveOrderId())
                    || !Objects.equals(activeOrder.getWorkOrderId(), allocation.getWorkOrderId())) {
                throw blocker(MesReleaseFlowBlockerType.PRODUCTION_QUANTITY_CONFLICT, null,
                        "REPORT_ALLOCATION", allocation == null || allocation.getId() == null
                                ? null : String.valueOf(allocation.getId()), null,
                        "formal production allocation is outside the active-order identity",
                        "由组长纠正该工单工序的报工分配后重新申请放行");
            }
            if (allocation.getRouteProcessId() == null || allocation.getProcessId() == null
                    || allocation.getAllocatedQuantity() == null) {
                throw blocker(MesReleaseFlowBlockerType.PRODUCTION_QUANTITY_CONFLICT, null,
                        "REPORT_ALLOCATION", allocation.getId() == null ? null : String.valueOf(allocation.getId()),
                        null, "formal production allocation is incomplete",
                        "由组长补齐或纠正该工单工序的报工分配后重新申请放行");
            }
            ProcessIdentity identity = new ProcessIdentity(allocation.getRouteProcessId(), allocation.getProcessId());
            if (!targetQuantityByProcess.containsKey(identity)) {
                throw blocker(MesReleaseFlowBlockerType.PRODUCTION_QUANTITY_CONFLICT, null,
                        "REPORT_ALLOCATION", allocation.getId() == null ? null : String.valueOf(allocation.getId()),
                        null, "formal production allocation points to an unknown frozen process",
                        "由组长纠正该工单工序的报工分配后重新申请放行");
            }
        }

        var eventIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getEventId)
                .filter(Objects::nonNull).distinct().toList();
        var productionEvents = eventIds.isEmpty()
                ? List.<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO>of()
                : productionEventMapper.selectProductionSubmitsByIdsForUpdate(eventIds);

        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            ProcessIdentity identity = new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId());
            BigDecimal targetQuantity = targetQuantityByProcess.get(identity);
            if (!positive(targetQuantity)) {
                throw progressBlocker(MesReleaseFlowBlockerType.PRODUCTION_PROGRESS_NOT_COMPLETED,
                        activeOrder, snapshot, "formal production target is missing",
                        "补齐该冻结工序的正式生产目标后重新申请放行");
            }
            MesOutputMaterialProgressCalculator.calculateMaximumProcessQuantity(
                    activeOrder, snapshot, productionEvents, allocations);
            // Evaluate source integrity; overproduction is advisory and does not block release.

        }
    }

    private InspectionEvidence requireFormalInspectionCompletions(MesProcessPoolActiveOrderDO activeOrder,
                                                                  boolean confirmIncompleteProgress, String frozen) {
        List<MesPqcInspectionTaskDO> tasks = Objects.requireNonNull(pqcTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId()));
        List<MesPqcProcessInspectionAggregateDetailDO> details = Objects.requireNonNull(aggregateDetailMapper.selectInitialDetails(activeOrder.getId(), false));
        Map<Long, ConcessionEvidence> concessions = concessionProgressResolver.evidenceByTaskId(activeOrder, tasks);
        if (confirmIncompleteProgress) {
            tasks = tasks.stream().filter(task -> task != null
                    && MesPqcInspectionProgress.isCompleted(task, concessions.keySet())).toList();
        }
        if (tasks.isEmpty()) {
            if (confirmIncompleteProgress && details.isEmpty() && concessions.isEmpty()
                    && MesOrderException.confirmedIncomplete(frozen, MesOrderException.PQC_INCOMPLETE)) {
                var seed = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(frozen);
                if (seed.path("pqcTasks").isArray() && seed.path("pqcTasks").isEmpty()
                        && seed.path("pqcDetails").isArray() && seed.path("pqcDetails").isEmpty()) {
                    return new InspectionEvidence(List.of(), List.of(), List.of());
                }
            }
            throw blocker(MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED, null,
                    "ACTIVE_ORDER", String.valueOf(activeOrder.getId()), null,
                    "整单QA检验任务缺失", "完成整单QA检验与PQC组长复核");
        }
        var missingPqcCoverage = pqcCoverageService.missingExpectedPqcTaskIdentities(activeOrder, tasks);
        if (!confirmIncompleteProgress && !missingPqcCoverage.isEmpty()) {
            throw blocker(MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED, null,
                    "PQC_INSPECTION_TASK", String.valueOf(activeOrder.getId()), null,
                    String.join("；", missingPqcCoverage), "创建并完成所有适用的首检、巡检和末检工序");
        }
        for (var task : tasks) {
            if (task == null || task.getId() == null || task.getQaProcessId() == null || task.getRegulationVersionId() == null
                    || task.getRouteProcessId() != null || task.getProcessId() != null
                    || !MesPqcInspectionProgress.isCompleted(task, concessions.keySet())
                    || !Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                    || !Objects.equals(activeOrder.getWorkOrderId(), task.getWorkOrderId())
                    || !Objects.equals(activeOrder.getRouteId(), task.getRouteId())
                    || !Objects.equals(activeOrder.getRouteVersionId(), task.currentRouteVersionId())
                    || task.getSubmittedEventId() == null) {
                throw blocker(MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED, null,
                        "PQC_INSPECTION_TASK", task == null ? null : String.valueOf(task.getId()), null,
                        "整单QA阶段检验尚未完成", "提交并复核全部QA阶段任务");
            }
            // 正式让步保留原提交及 QA 处置凭证，不以普通合格汇总代替。
            if (MesPqcInspectionProgress.isConceded(task, concessions.keySet())) {
                continue;
            }
            var plan = cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task);
            var taskDetails = details.stream().filter(detail -> Objects.equals(task.getId(), detail.getPqcTaskId())).toList();
            boolean valid = taskDetails.stream().allMatch(detail -> detail.getId() != null
                    && Objects.equals(activeOrder.getId(), detail.getActiveOrderId())
                    && Objects.equals(activeOrder.getWorkOrderId(), detail.getWorkOrderId())
                    && Objects.equals(task.getRegulationVersionId(), detail.getRegulationVersionId())
                    && Objects.equals(task.getSubmittedEventId(), detail.getEventId())
                    && detail.getRouteProcessId() == null && detail.getProcessId() == null);
            valid = valid && taskDetails.stream().map(MesPqcProcessInspectionAggregateDetailDO::getItemCode)
                    .collect(java.util.stream.Collectors.toSet()).equals(plan.keySet());
            var actualQuantities = taskDetails.stream().collect(java.util.stream.Collectors.groupingBy(
                    MesPqcProcessInspectionAggregateDetailDO::getItemCode, java.util.stream.Collectors.summingInt(detail -> 1)));
            valid = valid && cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan
                    .matchesActualQuantities(task, actualQuantities, task.getActualInspectionQuantity());
            for (var entry : plan.entrySet()) {
                var samples = taskDetails.stream().filter(detail -> Objects.equals(entry.getKey(), detail.getItemCode()))
                        .map(MesPqcProcessInspectionAggregateDetailDO::getSampleNo).toList();
                valid = valid && cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan
                        .completeSamples(task, entry.getKey(), samples);
            }
            if (!valid) throw blocker(MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED, null,
                    "PQC_INSPECTION_TASK", String.valueOf(task.getId()), null,
                    "整单QA阶段检验汇集证据不完整", "复核全部检验项目与抽样明细");
        }
        return new InspectionEvidence(List.copyOf(tasks), List.copyOf(details), List.copyOf(concessions.values()));
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO buildApplication(
            MesProcessPoolActiveOrderDO activeOrder, MesProWorkOrderDO workOrder, String batchCode,
            String requestKey, String businessKey, String sourceSnapshotHash,
            Long leaderUserId, String remark) {
        return new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setActiveOrderId(activeOrder.getId())
                .setWorkOrderId(workOrder.getId())
                .setWorkOrderCode(workOrder.getCode())
                .setRouteId(activeOrder.getRouteId())
                .setRouteVersionId(activeOrder.getRouteVersionId())
                .setProductId(workOrder.getProductId())
                .setBatchCode(batchCode)
                .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                .setSourceSnapshotHash(sourceSnapshotHash)
                .setVersion(1)
                .setRequestIdempotencyKey(requestKey)
                .setBusinessIdempotencyKey(businessKey)
                .setAppliedBy(leaderUserId)
                .setAppliedAt(LocalDateTime.now())
                .setRemark(remark);
    }

    private String businessKey(Long tenantId, MesProcessPoolActiveOrderDO activeOrder,
                               MesProWorkOrderDO workOrder, String batchCode, Long latestReworkCycleId) {
        List<String> parts = new ArrayList<>(List.of(BUSINESS_KEY_PREFIX,
                String.valueOf(tenantId), String.valueOf(activeOrder.getId()),
                String.valueOf(workOrder.getId()), batchCode,
                String.valueOf(activeOrder.getRouteId()), String.valueOf(activeOrder.getRouteVersionId())));
        if (latestReworkCycleId != null) {
            parts.add(REWORK_CYCLE_PREFIX + latestReworkCycleId);
        }
        // 新完工使用新业务键，原申请的请求键始终只属于原轮次。
        applicationMapper.selectLastWithdrawnId(activeOrder.getId()).ifPresent(id -> parts.add("WITHDRAWN:" + id));
        return DigestUtil.sha256Hex(String.join("|", parts));
    }

    private Long latestReworkCycleId(Long activeOrderId) {
        MesProcessPoolActiveOrderReleaseApplicationDO latestRework =
                applicationMapper.selectLatestReworkClosedByActiveOrderId(activeOrderId);
        if (latestRework != null && !isReworkClosedReleaseApplication(latestRework)) {
            throw new IllegalStateException("REWORK_APPLICATION_STATE_INCONSISTENT");
        }
        return latestRework == null ? null : latestRework.getId();
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO findExistingApplication(
            Long activeOrderId, String requestKey, String businessKey) {
        MesProcessPoolActiveOrderReleaseApplicationDO requestExisting =
                applicationMapper.selectByRequestIdempotencyKey(activeOrderId, requestKey);
        if (requestExisting != null) {
            if (MesReleaseFlowStatus.PQC_RELEASE_WITHDRAWN.equals(requestExisting.getApplicationStatus())) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                        "本次完工已撤销，请刷新订单后重新提交");
            }
            return requestExisting;
        }
        // A correction creates a new immutable application. Ordinary apply must read that latest round,
        // and must never resurrect the first round through its original business key.
        MesProcessPoolActiveOrderReleaseApplicationDO latest = applicationMapper.selectLatestByActiveOrderId(activeOrderId);
        if (latest != null && !isReworkClosedReleaseApplication(latest)) {
            return latest;
        }
        MesProcessPoolActiveOrderReleaseApplicationDO businessExisting =
                applicationMapper.selectByBusinessIdempotencyKey(activeOrderId, businessKey);
        return isReworkClosedReleaseApplication(businessExisting) ? null : businessExisting;
    }

    private boolean isReworkClosedReleaseApplication(MesProcessPoolActiveOrderReleaseApplicationDO existing) {
        if (existing == null) {
            return false;
        }
        return NONCONFORMANCE_REWORK.equals(existing.getApplicationStatus());
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO requireCurrentApplication(
            MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (application == null || !MesReleaseFlowStatus.isPersistentStatus(application.getApplicationStatus())
                || application.getVersion() == null || application.getVersion() <= 0) {
            throw blocker(MesReleaseFlowBlockerType.LEGACY_RELEASE_APPLICATION_MIGRATION_REQUIRED,
                    application == null ? null : application.getApplicationStatus(),
                    "RELEASE_APPLICATION", application == null ? null : String.valueOf(application.getId()), null,
                    "legacy release application cannot enter the production release flow",
                    "migrate the legacy application with approved evidence before retrying");
        }
        return application;
    }

    private boolean isFrozenPqcCandidate(MesProEdhrWorkTaskDO task,
                                         MesProcessPoolActiveOrderReleaseApplicationDO application,
                                         Long userId) {
        if (task == null || !Objects.equals(application.getId(), task.getBusinessScopeId())
                || !BUSINESS_SCOPE_RELEASE_APPLICATION.equals(task.getBusinessScopeType())
                || !TASK_TYPE_PQC_RELEASE.equals(task.getTaskType())
                || StrUtil.isBlank(task.getCandidateUserSnapshot())) {
            return false;
        }
        return List.of(task.getCandidateUserSnapshot().split(",")).stream()
                .map(String::trim)
                .filter(StrUtil::isNotBlank)
                .anyMatch(value -> value.equals(String.valueOf(userId)));
    }

    private MesReleaseFlowBlockerException forbidden(Long activeOrderId) {
        return blocker(MesReleaseFlowBlockerType.ACTIVE_ORDER_LEADER_FORBIDDEN, null,
                "ACTIVE_ORDER", activeOrderId == null ? null : String.valueOf(activeOrderId), null,
                "current user is not authorized for this active order release application",
                "use the assigned production leader or a frozen PQC candidate");
    }

    private MesReleaseFlowBlockerException frozenRouteBlocker(
            MesProcessPoolActiveOrderDO activeOrder, Long routeProcessId, Long processId, String reason) {
        return blocker(null, new MesReleaseFlowBlocker()
                .setBlockerType(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED)
                .setObjectType("ACTIVE_ORDER")
                .setObjectId(String.valueOf(activeOrder.getId()))
                .setRouteProcessId(routeProcessId)
                .setProcessId(processId)
                .setReason(reason)
                .setSuggestion("repair the frozen active-order route snapshot before applying"));
    }

    private MesReleaseFlowBlockerException progressBlocker(
            MesReleaseFlowBlockerType type,
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            String reason,
            String suggestion) {
        return blocker(null, new MesReleaseFlowBlocker()
                .setBlockerType(type)
                .setObjectType("ACTIVE_ORDER_PROCESS")
                .setObjectId(String.valueOf(activeOrder.getId()))
                .setRouteProcessId(snapshot.getRouteProcessId())
                .setProcessId(snapshot.getProcessId())
                .setReason(reason)
                .setSuggestion(suggestion));
    }

    private MesReleaseFlowBlockerException blocker(MesReleaseFlowBlockerType type,
                                                   String currentStatus,
                                                   String objectType,
                                                   String objectId,
                                                   String objectCode,
                                                   String reason,
                                                   String suggestion) {
        return blocker(currentStatus, new MesReleaseFlowBlocker()
                .setBlockerType(type)
                .setObjectType(objectType)
                .setObjectId(objectId)
                .setObjectCode(objectCode)
                .setReason(reason)
                .setSuggestion(suggestion));
    }

    private MesReleaseFlowBlockerException blocker(String currentStatus, MesReleaseFlowBlocker flowBlocker) {
        return new MesReleaseFlowBlockerException(flowBlocker.getReason(), new MesReleaseFlowFailureRespVO()
                .setStage(MesReleaseFlowStage.SP_1)
                .setCurrentStatus(currentStatus)
                .setBlockers(List.of(flowBlocker)));
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private String quantityText(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private <T> List<T> list(List<T> values) {
        return values == null ? List.of() : values;
    }

    private record ProcessIdentity(Long routeProcessId, Long processId) {
    }

    private record InspectionEvidence(List<MesPqcInspectionTaskDO> tasks,
                                      List<MesPqcProcessInspectionAggregateDetailDO> details,
                                      List<ConcessionEvidence> concessions) {
    }
}
