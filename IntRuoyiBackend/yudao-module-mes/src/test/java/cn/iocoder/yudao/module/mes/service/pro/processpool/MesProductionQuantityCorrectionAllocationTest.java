package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProductionQuantityCorrectionAllocationTest {
    final MesProcessPoolReportAllocationMapper allocations = mock(MesProcessPoolReportAllocationMapper.class);
    final MesProcessPoolReportAllocationStateMapper states = mock(MesProcessPoolReportAllocationStateMapper.class);
    final MesProcessPoolReportAllocationAdjustmentAuditMapper audits = mock(MesProcessPoolReportAllocationAdjustmentAuditMapper.class);
    final MesReportAllocationQuantityFragmentService fragments = mock(MesReportAllocationQuantityFragmentService.class);
    final MesTeamLeaderOrderProcessCompletionService completion = mock(MesTeamLeaderOrderProcessCompletionService.class);
    final MesProductionQuantityCorrectionAllocationService service = new MesProductionQuantityCorrectionAllocationService(
            allocations, states, audits, fragments, completion);
    final MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder().id(1L).build();

    @Test
    void clearsAllOrdersAndPreservesVersionedHistoryForReallocation() {
        var first = MesProcessPoolReportAllocationDO.builder().id(11L).eventId(1L).activeOrderId(21L)
                .allocatedQuantity(new BigDecimal("1000")).build();
        var second = MesProcessPoolReportAllocationDO.builder().id(12L).eventId(1L).activeOrderId(22L)
                .allocatedQuantity(new BigDecimal("1019")).build();
        var current = List.of(first, second);
        when(allocations.selectListByEventIdForUpdate(1L)).thenReturn(current);
        var state = MesProcessPoolReportAllocationStateDO.builder().eventId(1L).currentVersion(2)
                .lastIdempotencyKey("previous").lastRequestHash("old").build();
        when(states.selectByEventIdForUpdate(1L)).thenReturn(state);
        when(allocations.supersedeCurrentRows(List.of(11L, 12L), 3)).thenReturn(2);
        when(audits.insertBatch(anyCollection())).thenReturn(true);
        when(states.updateById(state)).thenReturn(1);
        assertTrue(service.clearBeforeReapprovalIfRequired(event, 21L, true, 31L, "实际产出2018"));
        verify(fragments).rebuildForVersion(event, 3, List.of());
        verify(completion).reconcileAffectedAllocations(event, current);
        var captured = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(audits).insertBatch(captured.capture());
        var rows = (java.util.Collection<MesProcessPoolReportAllocationAdjustmentAuditDO>) captured.getValue();
        assertEquals(2, rows.size());
        assertEquals(new BigDecimal("-2019"), rows.stream().map(MesProcessPoolReportAllocationAdjustmentAuditDO::getDeltaQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertTrue(rows.stream().allMatch(row -> row.getAfterQuantity().signum() == 0
                && row.getActorUserId().equals(31L) && row.getAllocationVersion() == 3
                && "QUANTITY_CORRECTION".equals(row.getChangeSource())));
        assertEquals(3, state.getCurrentVersion());
        assertNull(state.getLastIdempotencyKey());
        assertNull(state.getLastRequestHash());
        verify(allocations, never()).insertBatch(anyCollection());
    }

    @Test
    void missingAllocationVersionStopsBeforeClearing() {
        when(allocations.selectListByEventIdForUpdate(1L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(11L).allocatedQuantity(BigDecimal.ONE).build()));
        assertThrows(IllegalStateException.class,
                () -> service.clearBeforeReapprovalIfRequired(event, 21L, true, 31L, "更正"));
        verify(allocations, never()).supersedeCurrentRows(any(), any());
        verifyNoInteractions(fragments, completion, audits);
    }

    @Test
    void noAllocationsRequiresNoVersionChange() {
        when(allocations.selectListByEventIdForUpdate(1L)).thenReturn(List.of());
        assertFalse(service.clearBeforeReapprovalIfRequired(event, 21L, false, 31L, "更正"));
        verifyNoInteractions(states, fragments, completion, audits);
    }

    @Test
    void clearsLegacyCrossOrderAllocationsBeforeReapprovalWithoutQuantityReduction() {
        var first = MesProcessPoolReportAllocationDO.builder().id(11L).eventId(1L).activeOrderId(21L)
                .allocatedQuantity(new BigDecimal("1000")).build();
        var second = MesProcessPoolReportAllocationDO.builder().id(12L).eventId(1L).activeOrderId(22L)
                .allocatedQuantity(new BigDecimal("1019")).build();
        var current = List.of(first, second);
        when(allocations.selectListByEventIdForUpdate(1L)).thenReturn(current);
        var state = MesProcessPoolReportAllocationStateDO.builder().eventId(1L).currentVersion(2).build();
        when(states.selectByEventIdForUpdate(1L)).thenReturn(state);
        when(allocations.supersedeCurrentRows(List.of(11L, 12L), 3)).thenReturn(2);
        when(audits.insertBatch(anyCollection())).thenReturn(true);
        when(states.updateById(state)).thenReturn(1);

        assertTrue(service.clearBeforeReapprovalIfRequired(event, 21L, false, 31L, "修正报工记录"));

        verify(fragments).rebuildForVersion(event, 3, List.of());
        verify(completion).reconcileAffectedAllocations(event, current);
        var captured = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(audits).insertBatch(captured.capture());
        var rows = (java.util.Collection<MesProcessPoolReportAllocationAdjustmentAuditDO>) captured.getValue();
        assertEquals(2, rows.size());
        assertTrue(rows.stream().allMatch(row -> row.getAfterQuantity().signum() == 0
                && row.getActorUserId().equals(31L) && row.getAllocationVersion() == 3
                && "REPORT_CORRECTION".equals(row.getChangeSource())
                && row.getAdjustmentReason().contains("按原提交订单重新分配")));
    }

    @Test
    void keepsAllocationsThatAlreadyMatchSourceWhenOutputDidNotDecrease() {
        var sourceAllocation = MesProcessPoolReportAllocationDO.builder().id(11L).eventId(1L).activeOrderId(21L)
                .allocatedQuantity(new BigDecimal("1000")).build();
        when(allocations.selectListByEventIdForUpdate(1L)).thenReturn(List.of(sourceAllocation));

        assertFalse(service.clearBeforeReapprovalIfRequired(event, 21L, false, 31L, "更正设备参数"));

        verifyNoInteractions(states, fragments, completion, audits);
    }
}
