package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderBatchCodeService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.mockito.ArgumentCaptor;

class MesActiveOrderWorkOrderServiceTest {
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProWorkOrderMapper workOrders = mock(MesProWorkOrderMapper.class);
    private final MesMdItemMapper items = mock(MesMdItemMapper.class);
    private final MesProcessPoolTeamMaintenanceAuditMapper audits = mock(MesProcessPoolTeamMaintenanceAuditMapper.class);
    private final MesPackagingLeaderAccess packagingAccess = mock(MesPackagingLeaderAccess.class);
    private final MesProWorkOrderBatchCodeService batchCodes = mock(MesProWorkOrderBatchCodeService.class);
    private final MesActiveOrderWorkOrderService service = new MesActiveOrderWorkOrderService(
            orders, workOrders, items, audits, packagingAccess, batchCodes);

    @BeforeEach
    void setup() {
        when(orders.selectByIdForUpdate(10L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(10L).leaderUserId(1L).workOrderId(20L).activeStatus("ACTIVE").businessStatus("ACTIVE").build());
    }

    private MesProWorkOrderDO prepareCorrection() {
        var cycle = orders.selectByIdForUpdate(10L);
        when(orders.selectById(10L)).thenReturn(cycle);
        var workOrder = MesProWorkOrderDO.builder().id(20L).batchCode("OLD").status(1).build();
        when(batchCodes.lockForBatchChange(20L))
                .thenReturn(new MesProWorkOrderBatchCodeService.LockedBatch(workOrder, List.of(cycle)));
        return workOrder;
    }

    @Test
    void correctsExistingBatchAndRecordsBothValues() {
        var workOrder = prepareCorrection();
        when(workOrders.updateUnreleasedBatchCode(workOrder, "NEW")).thenReturn(1);
        when(audits.insert(any(MesProcessPoolTeamMaintenanceAuditDO.class))).thenReturn(1);
        service.correctBatchCode(1L, 10L, "OLD", " NEW ");
        verify(workOrders).updateUnreleasedBatchCode(workOrder, "NEW");
        var audit = ArgumentCaptor.forClass(MesProcessPoolTeamMaintenanceAuditDO.class);
        verify(audits).insert(audit.capture());
        assertEquals("CORRECT_WORK_ORDER_BATCH_CODE", audit.getValue().getActionType());
        assertEquals(20L, audit.getValue().getTargetId());
        assertEquals(1L, audit.getValue().getOperatorUserId());
        assertTrue(audit.getValue().getBeforeSnapshot().contains("OLD"));
        assertTrue(audit.getValue().getAfterSnapshot().contains("NEW"));
    }

    @Test
    void showsCorrectionOnlyForOpenOrders() {
        var workOrder = prepareCorrection();
        workOrder.setProductId(30L);
        when(workOrders.selectById(20L)).thenReturn(workOrder);
        when(items.selectById(30L)).thenReturn(new MesMdItemDO());
        assertTrue(service.detail(1L, 10L).getBatchCodeCorrectable());
        workOrder.setTemporaryFrozen(true);
        assertFalse(service.detail(1L, 10L).getBatchCodeCorrectable());
        workOrder.setTemporaryFrozen(false);
        orders.selectById(10L).setBusinessStatus("COMPLETED");
        assertFalse(service.detail(1L, 10L).getBatchCodeCorrectable());
    }

    @Test
    void rejectsStaleUnchangedOrInvalidCorrections() {
        var workOrder = prepareCorrection();
        assertThrows(ServiceException.class, () -> service.correctBatchCode(1L, 10L, "STALE", "NEW"));
        for (String code : List.of(" OLD ", " ", "--", "A\nB", "X".repeat(65))) {
            assertThrows(ServiceException.class, () -> service.correctBatchCode(1L, 10L, "OLD", code));
        }
        workOrder.setBatchCode(null);
        assertThrows(ServiceException.class, () -> service.correctBatchCode(1L, 10L, null, "NEW"));
        verifyNoInteractions(workOrders, audits);
    }

    @Test
    void rechecksOwnerAndActiveStateOnLockedCycle() {
        prepareCorrection();
        assertThrows(ServiceException.class, () -> service.correctBatchCode(2L, 10L, "OLD", "NEW"));
        verifyNoInteractions(batchCodes);
        when(orders.selectById(10L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(10L).leaderUserId(2L).workOrderId(20L).activeStatus("ACTIVE").build());
        assertThrows(ServiceException.class, () -> service.correctBatchCode(2L, 10L, "OLD", "NEW"));
        orders.selectByIdForUpdate(10L).setLeaderUserId(2L).setBusinessStatus("COMPLETED");
        assertThrows(ServiceException.class, () -> service.correctBatchCode(2L, 10L, "OLD", "NEW"));
        verifyNoInteractions(workOrders, audits);
    }

    @Test
    void failedCorrectionDoesNotWriteSuccessAudit() {
        var workOrder = prepareCorrection();
        assertThrows(ServiceException.class, () -> service.correctBatchCode(1L, 10L, "OLD", "NEW"));
        verify(workOrders).updateUnreleasedBatchCode(workOrder, "NEW");
        verifyNoInteractions(audits);
    }

    @Test
    void fillsOnlyBatchCodeAndTrimsInput() {
        var workOrder = new MesProWorkOrderDO();
        workOrder.setId(20L);
        when(workOrders.selectByIdForUpdate(20L)).thenReturn(workOrder);
        when(workOrders.updateById(any(MesProWorkOrderDO.class))).thenReturn(1);
        service.fillBatchCode(1L, 10L, " B20261120 ");
        var saved = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrders).updateById(saved.capture());
        assertEquals(20L, saved.getValue().getId());
        assertEquals("B20261120", saved.getValue().getBatchCode());
        assertNull(saved.getValue().getQuantity());
        verify(audits).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @Test
    void rejectsExistingBatchIncludingRepeatSubmission() {
        var workOrder = new MesProWorkOrderDO();
        workOrder.setId(20L);
        workOrder.setBatchCode("EXISTING");
        when(workOrders.selectByIdForUpdate(20L)).thenReturn(workOrder);
        assertThrows(ServiceException.class, () -> service.fillBatchCode(1L, 10L, "NEW"));
        verify(workOrders, never()).updateById(any(MesProWorkOrderDO.class));
        verifyNoInteractions(audits);
    }

    @Test
    void rejectsAnotherLeaderBeforeAccessingWorkOrder() {
        assertThrows(ServiceException.class, () -> service.fillBatchCode(2L, 10L, "NEW"));
        verifyNoInteractions(workOrders, audits);
    }

    @Test
    void rejectsEmptyAndOversizedBatch() {
        assertThrows(ServiceException.class, () -> service.fillBatchCode(1L, 10L, "  "));
        assertThrows(ServiceException.class, () -> service.fillBatchCode(1L, 10L, "X".repeat(65)));
        verifyNoInteractions(workOrders, audits);
    }

    @Test
    void rejectsReadOutsideOwnership() {
        when(orders.selectById(10L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(10L).leaderUserId(2L).activeStatus("ACTIVE").build());
        assertThrows(ServiceException.class, () -> service.detail(1L, 10L));
        verifyNoInteractions(workOrders, items);
    }

    @Test
    void ownerAndAuthorizedPackagingLeaderCanReadSameWorkOrder() {
        var order = MesProcessPoolActiveOrderDO.builder()
                .id(10L).leaderUserId(1L).workOrderId(20L).activeStatus("ACTIVE").build();
        when(orders.selectById(10L)).thenReturn(order);
        when(packagingAccess.canAccess(2L, order)).thenReturn(true);
        var workOrder = new MesProWorkOrderDO();
        workOrder.setId(20L);
        workOrder.setProductId(30L);
        workOrder.setMaterialSpecification("SPEC");
        when(workOrders.selectById(20L)).thenReturn(workOrder);
        var item = new MesMdItemDO();
        item.setCode("PRODUCT");
        item.setName("产品");
        when(items.selectById(30L)).thenReturn(item);

        for (long actor : new long[]{1L, 2L}) {
            var result = service.detail(actor, 10L);
            assertEquals(20L, result.getId());
            assertEquals("PRODUCT", result.getProductCode());
            assertEquals("SPEC", result.getProductSpecification());
        }
        verifyNoInteractions(audits);
    }

    @Test
    void authorizedPackagingLeaderCanFillBatchCode() {
        var order = orders.selectByIdForUpdate(10L);
        when(packagingAccess.canAccess(2L, order)).thenReturn(true);
        var workOrder = new MesProWorkOrderDO();
        workOrder.setId(20L);
        when(workOrders.selectByIdForUpdate(20L)).thenReturn(workOrder);
        when(workOrders.updateById(any(MesProWorkOrderDO.class))).thenReturn(1);

        service.fillBatchCode(2L, 10L, " BATCH ");

        var saved = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrders).updateById(saved.capture());
        assertEquals("BATCH", saved.getValue().getBatchCode());
        var audit = ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO.class);
        verify(audits).insert(audit.capture());
        assertEquals(1L, audit.getValue().getLeaderUserId());
        assertEquals(2L, audit.getValue().getOperatorUserId());
    }

    @Test
    void packagingAccessDoesNotAllowInactiveOrMissingOrders() {
        var order = MesProcessPoolActiveOrderDO.builder()
                .id(10L).leaderUserId(1L).activeStatus("REMOVED").build();
        when(orders.selectById(10L)).thenReturn(order);
        when(orders.selectByIdForUpdate(10L)).thenReturn(order);
        when(packagingAccess.canAccess(2L, order)).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.detail(2L, 10L));
        assertThrows(ServiceException.class, () -> service.fillBatchCode(2L, 10L, "BATCH"));
        assertThrows(ServiceException.class, () -> service.detail(2L, 99L));
        assertThrows(ServiceException.class, () -> service.detail(null, 10L));
        verifyNoInteractions(workOrders, items, audits);
    }

    @Test
    void rejectsMissingWorkOrder() {
        assertThrows(ServiceException.class, () -> service.fillBatchCode(1L, 10L, "NEW"));
        verify(workOrders, never()).updateById(any(MesProWorkOrderDO.class));
    }

    @Test
    void rejectsFailedWriteWithoutSuccessAudit() {
        var workOrder = new MesProWorkOrderDO();
        workOrder.setId(20L);
        when(workOrders.selectByIdForUpdate(20L)).thenReturn(workOrder);
        assertThrows(ServiceException.class, () -> service.fillBatchCode(1L, 10L, "NEW"));
        verifyNoInteractions(audits);
    }
}
