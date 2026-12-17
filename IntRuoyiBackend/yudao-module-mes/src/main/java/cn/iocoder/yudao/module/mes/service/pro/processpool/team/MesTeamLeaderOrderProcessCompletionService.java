package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_REMAINING_NOT_ENOUGH;

@Service
public class MesTeamLeaderOrderProcessCompletionService {

    private final MesProcessPoolReportAllocationMapper allocationMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesProcessPoolOrderProcessCompletionMapper completionMapper;
    private final MesTeamLeaderOrderProcessTargetService orderProcessTargetService;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProProcessPoolEventMapper eventMapper;
    private final MesProcessPoolActiveOrderMapper activeOrderMapper;

    public MesTeamLeaderOrderProcessCompletionService(MesProcessPoolReportAllocationMapper allocationMapper,
                                                      MesProWorkOrderMapper workOrderMapper,
                                                      MesProcessPoolOrderProcessCompletionMapper completionMapper,
                                                      MesTeamLeaderOrderProcessTargetService orderProcessTargetService,
                                                      MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
                                                      MesProProcessPoolEventMapper eventMapper,
                                                      MesProcessPoolActiveOrderMapper activeOrderMapper) {
        this.allocationMapper = allocationMapper;
        this.workOrderMapper = workOrderMapper;
        this.completionMapper = completionMapper;
        this.orderProcessTargetService = orderProcessTargetService;
        this.processSnapshotMapper = processSnapshotMapper;
        this.eventMapper = eventMapper;
        this.activeOrderMapper = activeOrderMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void applyConfirmedAllocations(MesProProcessPoolEventDO event,
                                          Collection<MesProcessPoolReportAllocationDO> confirmedAllocations) {
        // Process confirmation records source facts only. Final three-way backfill starts at
        // the active-order completion command after the authoritative dual-100% gate.
        reconcileAffectedAllocations(event, confirmedAllocations);
    }

    @Transactional(rollbackFor = Exception.class)
    public void reconcileAffectedAllocations(MesProProcessPoolEventDO event,
                                             Collection<MesProcessPoolReportAllocationDO> affectedAllocations) {
        if (event == null || event.getId() == null || event.getRouteId() == null
                || event.getRouteProcessId() == null || event.getProcessId() == null
                || affectedAllocations == null || affectedAllocations.isEmpty()
                || affectedAllocations.stream().anyMatch(allocation -> allocation == null
                || allocation.getWorkOrderId() == null || allocation.getActiveOrderId() == null
                || allocation.getRouteProcessId() == null || allocation.getProcessId() == null)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "orderProcessCompletion");
        }
        List<Long> workOrderIds = affectedAllocations.stream()
                .map(MesProcessPoolReportAllocationDO::getWorkOrderId)
                .distinct()
                .toList();
        Map<Long, MesProWorkOrderDO> workOrderMap = workOrderMapper.selectListByIdsForUpdate(workOrderIds)
                .stream()
                .collect(Collectors.toMap(MesProWorkOrderDO::getId, Function.identity(), (a, b) -> a,
                        LinkedHashMap::new));
        Map<TargetKey, MesProcessPoolReportAllocationDO> representatives = affectedAllocations.stream()
                .collect(Collectors.toMap(this::targetKey, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        for (Map.Entry<TargetKey, MesProcessPoolReportAllocationDO> entry : representatives.entrySet()) {
            TargetKey key = entry.getKey();
            Long workOrderId = key.workOrderId();
            requireWorkOrder(workOrderId, workOrderMap);
            // A retained historical CURRENT allocation does not identify the current cycle.
            // Pending version upgrades still own the process until their invalidation finishes.
            List<MesProcessPoolActiveOrderDO> currentOrders = activeOrderMapper
                    .selectAllByWorkOrderIdForUpdate(workOrderId).stream()
                    .filter(order -> "ACTIVE".equals(order.getActiveStatus())
                            || "VERSION_UPGRADE_PENDING".equals(order.getActiveStatus()))
                    .filter(order -> processSnapshotMapper.selectByActiveOrderAndProcess(order.getId(),
                            key.routeProcessId(), key.processId()) != null)
                    .toList();
            if (currentOrders.size() != 1) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, workOrderId);
            }
            MesProcessPoolActiveOrderDO activeOrder = currentOrders.get(0);
            List<MesProcessPoolReportAllocationDO> activeOrderSourceAllocations = ordered(allocationMapper
                    .selectListByWorkOrderIdsAndProcessForUpdate(List.of(workOrderId), key.routeProcessId(),
                            key.processId()).stream()
                    .filter(allocation -> Objects.equals(activeOrder.getId(),
                            allocation.getActiveOrderId()))
                    .toList());
            orderProcessTargetService.requireTarget(
                    activeOrder.getId(), workOrderId, key.routeProcessId(), key.processId());
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot = processSnapshotMapper
                    .selectByActiveOrderAndProcess(activeOrder.getId(), key.routeProcessId(),
                            key.processId());
            if (snapshot == null || !Objects.equals(workOrderId, snapshot.getWorkOrderId())) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
            }
            List<MesProProcessPoolEventDO> productionEvents = new ArrayList<>(
                    eventMapper.selectProductionSubmitsByWorkOrderAndRouteForUpdate(workOrderId, activeOrder.getRouteId()));
            List<Long> sourceEventIds = activeOrderSourceAllocations.stream()
                    .map(MesProcessPoolReportAllocationDO::getEventId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            if (!sourceEventIds.isEmpty()) {
                Map<Long, MesProProcessPoolEventDO> productionEventsById = productionEvents.stream()
                        .filter(Objects::nonNull)
                        .filter(productionEvent -> productionEvent.getId() != null)
                        .collect(Collectors.toMap(MesProProcessPoolEventDO::getId, Function.identity(),
                                (first, ignored) -> first, LinkedHashMap::new));
                for (MesProProcessPoolEventDO sourceEvent :
                        eventMapper.selectProductionSubmitsByIdsForUpdate(sourceEventIds)) {
                    if (sourceEvent != null && sourceEvent.getId() != null) {
                        productionEventsById.putIfAbsent(sourceEvent.getId(), sourceEvent);
                    }
                }
                productionEvents = new ArrayList<>(productionEventsById.values());
            }
            persistProcessCompletion(activeOrder, snapshot, productionEvents, activeOrderSourceAllocations, event.getId());
        }
    }

    /** 使用重算事务已锁定的报工和审批证据，更新放行及完工环节读取的工序实绩。 */
    public void recalculateApprovedOutput(MesProcessPoolActiveOrderDO order,
                                          MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                          List<MesProProcessPoolEventDO> events,
                                          List<MesProcessPoolReportAllocationDO> approved) {
        var sources = ordered(approved.stream()
                .filter(row -> Objects.equals(order.getId(), row.getActiveOrderId())
                        && Objects.equals(order.getWorkOrderId(), row.getWorkOrderId())
                        && Objects.equals(snapshot.getRouteProcessId(), row.getRouteProcessId())
                        && Objects.equals(snapshot.getProcessId(), row.getProcessId())
                        && row.getAllocatedQuantity().signum() > 0)
                .toList());
        if (sources.isEmpty()) return;
        requireSourceAllocations(sources);
        if (persistProcessCompletion(order, snapshot, events, sources, sources.get(0).getEventId()) != 1) {
            throw new IllegalStateException("重算工序完成量失败");
        }
    }

    private int persistProcessCompletion(MesProcessPoolActiveOrderDO activeOrder,
                                         MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                         List<MesProProcessPoolEventDO> productionEvents,
                                         List<MesProcessPoolReportAllocationDO> activeOrderSourceAllocations,
                                         Long triggeringEventId) {
        Long workOrderId = activeOrder.getWorkOrderId();
        var key = new TargetKey(workOrderId, snapshot.getRouteProcessId(), snapshot.getProcessId());
        var currentRepresentative = activeOrderSourceAllocations.isEmpty()
                ? null : activeOrderSourceAllocations.get(activeOrderSourceAllocations.size() - 1);
        BigDecimal confirmedQuantity = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder, snapshot, productionEvents, activeOrderSourceAllocations);
        var quantityRange = MesProductionQuantityRange.of(snapshot);
        // 报工只按活跃订单快照累计生产实绩，不读取、校验或更新排产。

        MesProcessPoolOrderProcessCompletionDO completion =
                completionMapper.selectByWorkOrderAndProcessForUpdate(workOrderId, key.routeProcessId(),
                        key.processId());
        if (completion == null) {
            completion = new MesProcessPoolOrderProcessCompletionDO();
        }
        completion.setWorkOrderId(workOrderId)
                .setRouteProcessId(key.routeProcessId())
                .setProcessId(key.processId())
                .setTargetQuantity(quantityRange.lower())
                .setConfirmedQuantity(confirmedQuantity)
                .setLastEventId(currentRepresentative == null ? triggeringEventId : currentRepresentative.getEventId())
                .setLastReviewId(currentRepresentative == null ? null : currentRepresentative.getReviewId());
        if (confirmedQuantity.compareTo(quantityRange.lower()) >= 0) {
            requireSourceAllocations(activeOrderSourceAllocations);
            applyPendingSourceTrace(key, completion, activeOrderSourceAllocations);
            completion.setCompletionStatus(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED)
                    .setCompletedAt(LocalDateTime.now())
                    .setBackfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED)
                    .setBackfillExecutionId(null)
                    .setBackfillError(null);
        } else {
            applyPendingSourceTrace(key, completion, activeOrderSourceAllocations);
            completion.setCompletionStatus(MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS)
                    .setCompletedAt(null)
                    .setBackfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED)
                    .setBackfillExecutionId(null)
                    .setBackfillError(null);
        }
        return completion.getId() == null ? completionMapper.insert(completion) : completionMapper.updateById(completion);
    }

    private TargetKey targetKey(MesProcessPoolReportAllocationDO allocation) {
        return new TargetKey(allocation.getWorkOrderId(), allocation.getRouteProcessId(), allocation.getProcessId());
    }

    private List<MesProcessPoolReportAllocationDO> ordered(List<MesProcessPoolReportAllocationDO> allocations) {
        return allocations.stream()
                .sorted(Comparator
                        .comparing(MesProcessPoolReportAllocationDO::getConfirmedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(MesProcessPoolReportAllocationDO::getEventId,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(MesProcessPoolReportAllocationDO::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private BigDecimal requireAllocatedQuantity(MesProcessPoolReportAllocationDO allocation) {
        if (allocation == null || allocation.getAllocatedQuantity() == null) {
            throw exception(PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED,
                    allocation == null ? null : allocation.getWorkOrderId());
        }
        return allocation.getAllocatedQuantity();
    }

    private void requireSourceAllocations(List<MesProcessPoolReportAllocationDO> sourceAllocations) {
        if (sourceAllocations.isEmpty() || sourceAllocations.stream().anyMatch(allocation -> allocation.getId() == null
                || allocation.getEventId() == null || allocation.getAllocatedQuantity() == null)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "orderProcessCompletionSources");
        }
    }

    private void applyPendingSourceTrace(TargetKey targetKey,
                                         MesProcessPoolOrderProcessCompletionDO completion,
                                         List<MesProcessPoolReportAllocationDO> sourceAllocations) {
        String aggregateHash = aggregateHashFromAllocations(targetKey, sourceAllocations);
        completion.setSourceEventIdsJson(toJsonIdArray(sourceAllocations.stream()
                        .map(MesProcessPoolReportAllocationDO::getEventId)
                        .distinct()
                        .toList()))
                .setSourceAllocationIdsJson(toJsonIdArray(sourceAllocations.stream()
                        .map(MesProcessPoolReportAllocationDO::getId)
                        .toList()))
                .setAggregateHash(aggregateHash)
                .setBackfillIdempotencyKey(idempotencyKey(targetKey, aggregateHash));
    }

    private MesProWorkOrderDO requireWorkOrder(Long workOrderId, Map<Long, MesProWorkOrderDO> workOrderMap) {
        MesProWorkOrderDO workOrder = workOrderMap.get(workOrderId);
        if (workOrder == null || workOrder.getQuantity() == null
                || workOrder.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED, workOrderId);
        }
        return workOrder;
    }

    private String aggregateHash(TargetKey targetKey,
                                 List<MesProProcessPoolEventDO> sourceEvents,
                                 List<MesProcessPoolReportAllocationDO> sourceAllocations) {
        StringBuilder canonical = new StringBuilder();
        canonical.append("workOrder:").append(targetKey.workOrderId()).append('\n')
                .append("routeProcess:").append(targetKey.routeProcessId()).append('\n')
                .append("process:").append(targetKey.processId()).append('\n');
        for (MesProProcessPoolEventDO sourceEvent : sourceEvents) {
            canonical.append("event:")
                    .append(sourceEvent.getId()).append('|')
                    .append(sourceEvent.getRawPayload()).append('|')
                    .append(sourceEvent.getServerSubmitTime()).append('\n');
        }
        for (MesProcessPoolReportAllocationDO sourceAllocation : sourceAllocations) {
            canonical.append("allocation:")
                    .append(sourceAllocation.getId()).append('|')
                    .append(sourceAllocation.getEventId()).append('|')
                    .append(sourceAllocation.getAllocatedQuantity()).append('|')
                    .append(sourceAllocation.getConfirmedAt()).append('\n');
        }
        return sha256(canonical.toString());
    }

    private String aggregateHashFromAllocations(TargetKey targetKey,
                                                List<MesProcessPoolReportAllocationDO> sourceAllocations) {
        StringBuilder canonical = new StringBuilder();
        canonical.append("routeProcess:").append(targetKey.routeProcessId()).append('\n')
                .append("process:").append(targetKey.processId()).append('\n');
        for (MesProcessPoolReportAllocationDO sourceAllocation : sourceAllocations) {
            canonical.append("allocation:")
                    .append(sourceAllocation.getId()).append('|')
                    .append(sourceAllocation.getEventId()).append('|')
                    .append(sourceAllocation.getAllocatedQuantity()).append('|')
                    .append(sourceAllocation.getConfirmedAt()).append('\n');
        }
        return sha256(canonical.toString());
    }

    private String idempotencyKey(TargetKey targetKey, String aggregateHash) {
        return "PROCESS_POOL_REPORT_BACKFILL_AGG:" + targetKey.workOrderId()
                + ":" + targetKey.routeProcessId()
                + ":" + targetKey.processId()
                + ":" + aggregateHash;
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte item : bytes) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 digest is unavailable", ex);
        }
    }

    private String toJsonIdArray(List<Long> ids) {
        return ids.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(",", "[", "]"));
    }

    private record TargetKey(Long workOrderId, Long routeProcessId, Long processId) {
    }
}
