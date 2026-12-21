package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;

/** Preview reads the same production/PQC facts as submission; only submission locks them. */
@Service
public class MesTeamLeaderActiveOrderCompletionProgressPortImpl
        implements MesTeamLeaderActiveOrderCompletionProgressPort {
    @jakarta.annotation.Resource private MesPackagingLeaderAccess packagingAccess;

    @jakarta.annotation.Resource
    private MesProcessPoolSubmissionReviewMapper reviewMapper;

    @jakarta.annotation.Resource
    private MesProcessPoolOrderProcessCompletionMapper completionMapper;

    @jakarta.annotation.Resource
    private MesTeamLeaderActiveOrderReleaseLossSourceReader lossReader;

    @jakarta.annotation.Resource
    private MesTeamLeaderActiveOrderCompletionBackfillPort backfillPort;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver concessionProgressResolver;


    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper;
    private final MesProcessPoolReportAllocationMapper allocationMapper;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesProProcessPoolEventMapper eventMapper;
    private final MesOrderExceptionInspector inspector;

    public MesTeamLeaderActiveOrderCompletionProgressPortImpl(
            MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper,
            MesProcessPoolReportAllocationMapper allocationMapper,
            MesPqcInspectionTaskMapper pqcTaskMapper,
            MesProProcessPoolEventMapper eventMapper, MesOrderExceptionInspector inspector) {
        this.inspector = inspector;
        this.snapshotMapper = snapshotMapper;
        this.allocationMapper = allocationMapper;
        this.pqcTaskMapper = pqcTaskMapper;
        this.eventMapper = eventMapper;
    }

    @Override
    public MesTeamLeaderActiveOrderCompletionProgress read(Long leaderUserId,
                                                            MesProcessPoolActiveOrderDO activeOrder) {
        return evaluate(leaderUserId, activeOrder, true);
    }

    @Override
    public MesTeamLeaderActiveOrderCompletionProgress preview(Long leaderUserId, MesProcessPoolActiveOrderDO activeOrder) {
        return evaluate(leaderUserId, activeOrder, false);
    }

    private MesTeamLeaderActiveOrderCompletionProgress evaluate(Long leaderUserId,
            MesProcessPoolActiveOrderDO activeOrder, boolean lock) {
        if (activeOrder == null || !(Objects.equals(activeOrder.getLeaderUserId(), leaderUserId) || packagingAccess.canAccess(leaderUserId, activeOrder))) {
            throw sourceMissing(activeOrder, "ACTIVE_ORDER_OWNER");
        }
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots =
                lock ? snapshotMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId())
                        : snapshotMapper.selectListByActiveOrderId(activeOrder.getId());
        List<MesProcessPoolReportAllocationDO> allocations =
                lock ? allocationMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId())
                        : allocationMapper.selectListByActiveOrderIds(List.of(activeOrder.getId()));
        // 与回填保持相同的加锁顺序：冻结工序、分配、生产完成记录、PQC 任务。
        if (activeOrder.getWorkOrderId() == null) throw sourceMissing(activeOrder, "WORK_ORDER");
        var workOrderIds = List.of(activeOrder.getWorkOrderId());
        List<MesProcessPoolOrderProcessCompletionDO> completions = lock
                ? completionMapper.selectListByWorkOrderIdsForUpdate(workOrderIds)
                : completionMapper.selectListByWorkOrderIds(workOrderIds);
        if (completions == null) throw sourceMissing(activeOrder, "PRODUCTION_COMPLETION");
        List<MesPqcInspectionTaskDO> tasks = lock ? pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(activeOrder.getId())
                        : pqcTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId());
        // An empty result means 0% inspection progress; a failed read is not evidence of 0%.
        if (snapshots == null || snapshots.isEmpty() || tasks == null || tasks.stream().anyMatch(Objects::isNull)) {
            throw sourceMissing(activeOrder, "PRODUCTION_OR_PQC_SNAPSHOT");
        }

        if (allocations == null) throw sourceMissing(activeOrder, "REPORT_ALLOCATION");
        for (MesProcessPoolReportAllocationDO allocation : allocations) {
            if (allocation == null || !Objects.equals(activeOrder.getId(), allocation.getActiveOrderId())
                    || !Objects.equals(activeOrder.getWorkOrderId(), allocation.getWorkOrderId())
                    || allocation.getRouteProcessId() == null || allocation.getProcessId() == null
                    || allocation.getAllocatedQuantity() == null
                    || allocation.getAllocatedQuantity().signum() < 0) {
                throw sourceMissing(activeOrder, "REPORT_ALLOCATION");
            }
        }
        List<Long> sourceEventIds = allocations
                .stream().filter(allocation -> allocation.getAllocatedQuantity().signum() > 0)
                .map(MesProcessPoolReportAllocationDO::getEventId).filter(Objects::nonNull).distinct().toList();
        List<MesProProcessPoolEventDO> productionEvents = sourceEventIds.isEmpty() ? List.of()
                : lock ? eventMapper.selectProductionSubmitsByIdsForUpdate(sourceEventIds)
                        : eventMapper.selectProductionSubmitsByIds(sourceEventIds);
        List<Long> reviewIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        List<MesProcessPoolReportAllocationDO> approvedAllocations =
                MesOutputMaterialProgressCalculator.approvedAllocations(allocations,
                        reviewIds.isEmpty() ? List.of() : lock ? reviewMapper.selectListByIdsForUpdate(reviewIds)
                        : reviewMapper.selectByIds(reviewIds));
        Long productId = inspector.requireProductId(activeOrder);
        var issues = new java.util.ArrayList<>(inspector.inspect(activeOrder, productId));
        var approvedIds = approvedAllocations.stream().map(MesProcessPoolReportAllocationDO::getId)
                .collect(java.util.stream.Collectors.toSet());
        for (var row : allocations) {
            if (row.getAllocatedQuantity().signum() > 0 && !approvedIds.contains(row.getId())) {
                issues.add(new MesOrderException("REPORT_UNAPPROVED", "报工事件 " + row.getEventId()
                        + " 分配数量 " + row.getAllocatedQuantity().stripTrailingZeros().toPlainString()
                        + " 未取得有效复核，不计入批准产量。"));
            }
        }
        Map<String, MesProcessPoolActiveOrderProcessSnapshotDO> snapshotsByProcess = new HashMap<>();
        List<BigDecimal> processRatios = new java.util.ArrayList<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            if (snapshot == null || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null
                    || snapshot.getPlannedQuantitySnapshot() == null
                    || snapshot.getPlannedQuantitySnapshot().signum() <= 0) {
                throw sourceMissing(activeOrder, "PROCESS_TARGET");
            }
            if (snapshotsByProcess.put(key(snapshot.getRouteProcessId(), snapshot.getProcessId()), snapshot) != null) {
                throw sourceMissing(activeOrder, "PROCESS_SNAPSHOT_DUPLICATE");
            }
            BigDecimal conservativeProgress =
                    MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(activeOrder, snapshot,
                            productionEvents, approvedAllocations);
            var range = MesProductionQuantityRange.of(snapshot);
            if (conservativeProgress.compareTo(range.upper()) > 0) {
                issues.add(new MesOrderException("PRODUCTION_OVER_LIMIT", "工序 " + snapshot.getProcessNameSnapshot()
                        + " 复核产量 " + conservativeProgress.stripTrailingZeros().toPlainString()
                        + " 超过冻结上限 " + range.upper().stripTrailingZeros().toPlainString() + "。"));
            }
            processRatios.add(MesOutputMaterialProgressCalculator.processCompletionRatio(conservativeProgress, range.lower()));
        }

        // 计算进度为零不代表存在零数量记录；按原记录逐条保留异常。
        for (var completion : completions) {
            if (completion == null) throw sourceMissing(activeOrder, "PRODUCTION_COMPLETION");
            if (!activeOrder.getWorkOrderId().equals(completion.getWorkOrderId())
                    || completion.getConfirmedQuantity() == null || completion.getConfirmedQuantity().signum() != 0) {
                continue;
            }
            var snapshot = snapshotsByProcess.get(key(completion.getRouteProcessId(), completion.getProcessId()));
            if (snapshot != null && activeOrder.getWorkOrderId().equals(snapshot.getWorkOrderId())) {
                if (completion.getId() == null) throw sourceMissing(activeOrder, "PRODUCTION_COMPLETION");
                issues.add(MesOrderException.zeroQuantity(snapshot, completion));
            }
        }

        tasks.forEach(task -> {
            if (!Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                    || !Objects.equals(activeOrder.getWorkOrderId(), task.getWorkOrderId())
                    || !Objects.equals(activeOrder.getRouteId(), task.getRouteId())
                    || !Objects.equals(activeOrder.getRouteVersionId(), task.currentRouteVersionId())
                    || task.getId() == null || task.getQaProcessId() == null || task.getRegulationVersionId() == null
                    || task.getRouteProcessId() != null || task.getProcessId() != null) {
                throw sourceMissing(activeOrder, "PQC_TASK");
            }
        });
        var concessionTaskIds = concessionProgressResolver.completedTaskIds(activeOrder, tasks);
        var progress = new MesTeamLeaderActiveOrderCompletionProgress()
                .setConcessionTaskIds(concessionTaskIds)
                .setProductionProgressPercent(MesOutputMaterialProgressCalculator.productionProgressPercent(processRatios))
                .setInspectionProgressPercent(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress
                        .calculateInspectionProgressPercent(tasks, pqcCoverageService.missingExpectedPqcTaskIdentities(activeOrder, tasks).size(),
                                concessionTaskIds));
        if (!lock) {
            var pending = allocations.stream().filter(row -> row.getReviewId() == null)
                    .map(MesProcessPoolReportAllocationDO::getEventId).collect(java.util.stream.Collectors.toSet());
            var loss = lossReader.readOnly(new MesTeamLeaderActiveOrderReleaseLossReportPlanCommand()
                    .setCompletionCheck(true).setTenantId(activeOrder.getTenantId()).setActiveOrderId(activeOrder.getId())
                    .setWorkOrderId(activeOrder.getWorkOrderId()).setRouteId(activeOrder.getRouteId())
                    .setRouteVersionId(activeOrder.getRouteVersionId()).setProcessSnapshots(snapshots).setPendingEventIds(pending));
            var check = MesCompletionLossCheck.inspect(loss, snapshots);
            progress.setLossBlockers(check.blockers()).setSimulationLossReviewKey(check.reviewKey());
            issues.addAll(check.pending());
            if (check.warning() != null) issues.add(check.warning());
            progress.setOrderExceptions(List.copyOf(issues));
            progress.setProductionBlockers(backfillPort.previewProductionBlockers(
                    activeOrder, snapshots, allocations, completions, progress, loss));
            progress.setOutputCandidates(MesFinishedOutputCalculator.candidates(activeOrder, productId, snapshots));
        } else {
            progress.setOrderExceptions(List.copyOf(issues));
        }
        return progress;
    }

    private static String key(Long routeProcessId, Long processId) {
        return routeProcessId + ":" + processId;
    }

    private static RuntimeException sourceMissing(MesProcessPoolActiveOrderDO activeOrder, String field) {
        return exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                activeOrder == null ? null : activeOrder.getId(), field);
    }
}
