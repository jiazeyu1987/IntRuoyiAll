package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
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

/** Reads the dual completion gate from the locked production/PQC source tables. */
@Service
public class MesTeamLeaderActiveOrderCompletionProgressPortImpl
        implements MesTeamLeaderActiveOrderCompletionProgressPort {
    @jakarta.annotation.Resource private MesPackagingLeaderAccess packagingAccess;

    @jakarta.annotation.Resource
    private MesProcessPoolSubmissionReviewMapper reviewMapper;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver concessionProgressResolver;


    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper;
    private final MesProcessPoolReportAllocationMapper allocationMapper;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesProProcessPoolEventMapper eventMapper;

    public MesTeamLeaderActiveOrderCompletionProgressPortImpl(
            MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper,
            MesProcessPoolReportAllocationMapper allocationMapper,
            MesPqcInspectionTaskMapper pqcTaskMapper,
            MesProProcessPoolEventMapper eventMapper) {
        this.snapshotMapper = snapshotMapper;
        this.allocationMapper = allocationMapper;
        this.pqcTaskMapper = pqcTaskMapper;
        this.eventMapper = eventMapper;
    }

    @Override
    public MesTeamLeaderActiveOrderCompletionProgress read(Long leaderUserId,
                                                            MesProcessPoolActiveOrderDO activeOrder) {
        if (activeOrder == null || !(Objects.equals(activeOrder.getLeaderUserId(), leaderUserId) || packagingAccess.canAccess(leaderUserId, activeOrder))) {
            throw sourceMissing(activeOrder, "ACTIVE_ORDER_OWNER");
        }
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots =
                snapshotMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId());
        List<MesProcessPoolReportAllocationDO> allocations =
                allocationMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId());
        List<MesPqcInspectionTaskDO> tasks = pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(activeOrder.getId());
        if (snapshots == null || snapshots.isEmpty() || tasks == null || tasks.isEmpty()) {
            throw sourceMissing(activeOrder, "PRODUCTION_OR_PQC_SNAPSHOT");
        }

        for (MesProcessPoolReportAllocationDO allocation : allocations == null ? List.<MesProcessPoolReportAllocationDO>of() : allocations) {
            if (allocation == null || !Objects.equals(activeOrder.getId(), allocation.getActiveOrderId())
                    || !Objects.equals(activeOrder.getWorkOrderId(), allocation.getWorkOrderId())
                    || allocation.getRouteProcessId() == null || allocation.getProcessId() == null
                    || allocation.getAllocatedQuantity() == null
                    || allocation.getAllocatedQuantity().signum() < 0) {
                throw sourceMissing(activeOrder, "REPORT_ALLOCATION");
            }
        }
        List<Long> sourceEventIds = (allocations == null ? List.<MesProcessPoolReportAllocationDO>of() : allocations)
                .stream().filter(allocation -> allocation.getAllocatedQuantity().signum() > 0)
                .map(MesProcessPoolReportAllocationDO::getEventId).filter(Objects::nonNull).distinct().toList();
        List<MesProProcessPoolEventDO> productionEvents = sourceEventIds.isEmpty() ? List.of()
                : eventMapper.selectProductionSubmitsByIdsForUpdate(sourceEventIds);
        List<Long> reviewIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        List<MesProcessPoolReportAllocationDO> approvedAllocations =
                MesOutputMaterialProgressCalculator.approvedAllocations(allocations,
                        reviewIds.isEmpty() ? List.of() : reviewMapper.selectListByIdsForUpdate(reviewIds));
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
            processRatios.add(MesOutputMaterialProgressCalculator.processCompletionRatio(conservativeProgress, range.lower()));
        }

        tasks.stream().filter(Objects::nonNull).forEach(task -> {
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
        return new MesTeamLeaderActiveOrderCompletionProgress()
                .setConcessionTaskIds(concessionTaskIds)
                .setProductionProgressPercent(MesOutputMaterialProgressCalculator.productionProgressPercent(processRatios))
                .setInspectionProgressPercent(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress
                        .calculateInspectionProgressPercent(tasks, pqcCoverageService.missingExpectedPqcTaskIdentities(activeOrder, tasks).size(),
                                concessionTaskIds));
    }

    private static String key(Long routeProcessId, Long processId) {
        return routeProcessId + ":" + processId;
    }

    private static RuntimeException sourceMissing(MesProcessPoolActiveOrderDO activeOrder, String field) {
        return exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                activeOrder == null ? null : activeOrder.getId(), field);
    }
}
