package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MesTeamLeaderActiveOrderCompletionBatchExecutionServiceTest {
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProWorkOrderMapper workOrders = mock(MesProWorkOrderMapper.class);
    private final MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort receipts =
            mock(MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort.class);
    private final MesProEdhrBatchExecutionService batches = mock(MesProEdhrBatchExecutionService.class);
    private final MesTeamLeaderActiveOrderCompletionBatchExecutionService service =
            new MesTeamLeaderActiveOrderCompletionBatchExecutionService(orders, workOrders, receipts, batches);
    private final MesFlow6CompletionBackfillReceipt receipt = new MesFlow6CompletionBackfillReceipt()
            .setTenantId(1L).setReceiptId(99L).setActiveOrderId(11L).setWorkOrderId(22L)
            .setBatchCode("B-22").setRouteId(33L).setRouteVersionId(44L)
            .setStatus(MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
            .setSourceSnapshotHash("source-99").setReceiptHash("receipt-99");

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        var order = MesProcessPoolActiveOrderDO.builder().id(11L).leaderUserId(7L).workOrderId(22L)
                .routeId(33L).routeVersionId(44L).build();
        order.setTenantId(1L);
        var workOrder = MesProWorkOrderDO.builder().id(22L).code("WO-22").batchCode("B-22").build();
        workOrder.setTenantId(1L);
        when(orders.selectByIdForUpdate(11L)).thenReturn(order);
        when(workOrders.selectByIdForUpdate(22L)).thenReturn(workOrder);
        when(receipts.getByReceiptId(99L, 1L)).thenReturn(receipt);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void matchingReceiptProducesAnInternalCommandWithBothWitnesses() {
        when(batches.openOrCreate(any())).thenReturn(new EdhrBatchExecutionRespVO().setId(55L));
        assertEquals(55L, service.openOrCreate(7L, 11L, 99L, "release-11"));
        verify(batches).openOrCreate(argThat(request -> request instanceof
                MesTeamLeaderActiveOrderCompletionBatchExecutionService.CompletionBatchCommand
                && receipt.getRouteId().equals(request.getRouteId())
                && receipt.getRouteVersionId().equals(request.getRouteVersionId())
                && receipt.getReceiptHash().equals(request.getCompletionBackfillReceiptHash())
                && receipt.getSourceSnapshotHash().equals(request.getSourceSnapshotHash())));
    }

    @Test
    void aDifferentTenantRouteVersionOrBatchNeverReachesTheBatchService() {
        receipt.setTenantId(2L);
        assertThrows(ServiceException.class, () -> service.openOrCreate(7L, 11L, 99L, "release-11"));
        receipt.setTenantId(1L).setRouteId(34L);
        assertThrows(ServiceException.class, () -> service.openOrCreate(7L, 11L, 99L, "release-11"));
        receipt.setRouteId(33L).setRouteVersionId(45L);
        assertThrows(ServiceException.class, () -> service.openOrCreate(7L, 11L, 99L, "release-11"));
        receipt.setRouteVersionId(44L).setBatchCode("other");
        assertThrows(ServiceException.class, () -> service.openOrCreate(7L, 11L, 99L, "release-11"));
        verifyNoInteractions(batches);
    }

    @Test
    void receiptVerificationFailureIsNotReplacedByASyntheticSource() {
        when(receipts.getByReceiptId(99L, 1L)).thenThrow(new IllegalStateException("receipt verification failed"));
        assertEquals("receipt verification failed", assertThrows(IllegalStateException.class,
                () -> service.openOrCreate(7L, 11L, 99L, "release-11")).getMessage());
        verifyNoInteractions(workOrders, batches);
    }
}
