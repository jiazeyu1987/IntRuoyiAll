package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** A corrected signed report must not keep legacy cross-order allocations into reapproval. */
@Service
@RequiredArgsConstructor
public class MesProductionQuantityCorrectionAllocationService {
    private final MesProcessPoolReportAllocationMapper allocations;
    private final MesProcessPoolReportAllocationStateMapper states;
    private final MesProcessPoolReportAllocationAdjustmentAuditMapper audits;
    private final MesReportAllocationQuantityFragmentService fragments;
    private final MesTeamLeaderOrderProcessCompletionService completion;

    @Transactional(rollbackFor = Exception.class)
    public boolean clearBeforeReapprovalIfRequired(MesProProcessPoolEventDO event, Long sourceActiveOrderId,
                                                   boolean outputReduced, Long actorId, String reason) {
        if (sourceActiveOrderId == null || sourceActiveOrderId <= 0) {
            throw new IllegalStateException("更正报工缺少原提交活跃订单");
        }
        var current = allocations.selectListByEventIdForUpdate(event.getId());
        if (current.isEmpty()) return false;
        boolean hasLegacyCrossOrderAllocation = current.stream()
                .anyMatch(row -> !sourceActiveOrderId.equals(row.getActiveOrderId()));
        if (!outputReduced && !hasLegacyCrossOrderAllocation) return false;
        var state = states.selectByEventIdForUpdate(event.getId());
        if (state == null || state.getCurrentVersion() == null || actorId == null
                || reason == null || reason.isBlank()) {
            throw new IllegalStateException("报工更正清空旧分配缺少分配版本、操作人或修改原因");
        }
        int version = state.getCurrentVersion() + 1;
        var ids = current.stream().map(MesProcessPoolReportAllocationDO::getId).toList();
        if (allocations.supersedeCurrentRows(ids, version) != ids.size()) {
            throw new IllegalStateException("报工分配已变化，请刷新后重新修改报工");
        }
        fragments.rebuildForVersion(event, version, List.of());
        completion.reconcileAffectedAllocations(event, current);
        var now = LocalDateTime.now();
        var rows = current.stream().map(row -> MesProcessPoolReportAllocationAdjustmentAuditDO.builder()
                .eventId(event.getId()).allocationVersion(version).sourceAllocationId(row.getId())
                .activeOrderId(row.getActiveOrderId()).workOrderId(row.getWorkOrderId())
                .routeProcessId(row.getRouteProcessId()).processId(row.getProcessId())
                .beforeQuantity(row.getAllocatedQuantity()).afterQuantity(BigDecimal.ZERO)
                .deltaQuantity(row.getAllocatedQuantity().negate()).actorUserId(actorId)
                .adjustmentReason((outputReduced
                        ? "调小报工数量，清空分配后重新分配："
                        : "更正历史跨订单分配，批准时按原提交订单重新分配：") + reason.trim())
                .allocationMode(MesProcessPoolReportAllocationDO.MODE_SYSTEM)
                .changeSource(outputReduced
                        ? MesProcessPoolReportAllocationAdjustmentAuditDO.SOURCE_QUANTITY_CORRECTION
                        : MesProcessPoolReportAllocationAdjustmentAuditDO.SOURCE_REPORT_CORRECTION)
                .occurredAt(now).build()).toList();
        if (!Boolean.TRUE.equals(audits.insertBatch(rows))) {
            throw new IllegalStateException("报工更正分配日志写入失败");
        }
        state.setCurrentVersion(version).setLastIdempotencyKey(null).setLastRequestHash(null)
                .setLastChangedBy(actorId).setLastChangedAt(now);
        if (states.updateById(state) != 1) {
            throw new IllegalStateException("报工更正分配版本更新失败");
        }
        return true;
    }
}
