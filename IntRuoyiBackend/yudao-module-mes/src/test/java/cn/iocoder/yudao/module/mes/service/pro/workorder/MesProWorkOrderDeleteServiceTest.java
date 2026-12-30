package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderErpCleanupMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderDeleteGuardMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesWorkOrderRoutePin;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesProWorkOrderDeleteServiceTest {
    private static final Long ID = 2137813626259447809L;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProWorkOrderErpCleanupMapper cleanupMapper;
    @Mock private MesProWorkOrderDeleteGuardMapper deleteGuardMapper;
    @Mock private MesProRouteProductMapper routeProductMapper;
    @Mock private MesProWorkOrderBomService workOrderBomService;
    @Mock private GxpAuditService gxpAuditService;
    @Mock private DataSyncEditHistoryService historyService;
    @InjectMocks private MesProWorkOrderServiceImpl service;
    private MesProWorkOrderDO row;

    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(1L);
        row = MesProWorkOrderDO.builder().id(ID).code("DELETE-OWN")
                .status(MesProWorkOrderStatusEnum.PREPARE.getStatus()).build();
        row.setTenantId(1L);
        when(workOrderMapper.selectByIdForUpdate(ID)).thenReturn(row);
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void deletesOnlyOrderAndOwnBomAfterLedgerAndRowLocks_preservesHistoryAndSource() {
        row.setOrderSourceCode("KINGDEE:SOURCE");
        when(workOrderMapper.deleteById(ID)).thenReturn(1);
        service.deleteWorkOrder(ID);
        var order = inOrder(gxpAuditService, workOrderMapper, cleanupMapper, deleteGuardMapper,
                routeProductMapper, workOrderBomService);
        order.verify(gxpAuditService).acquireLedgerLock();
        order.verify(workOrderMapper).selectByIdForUpdate(ID);
        order.verify(cleanupMapper).selectRetainReason(1L, ID);
        order.verify(deleteGuardMapper).selectRetainReason(1L, ID, "DELETE-OWN");
        order.verify(routeProductMapper).selectOrderPin(ID);
        order.verify(workOrderMapper).deleteById(ID);
        order.verify(workOrderBomService).deleteWorkOrderBomByWorkOrderId(ID);
        verifyNoInteractions(historyService);
        verifyNoMoreInteractions(cleanupMapper, deleteGuardMapper);
    }
    @Test void rejectsMissingOrOtherTenantBeforeReadingDependencies() {
        row.setTenantId(2L);
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        row.setTenantId(1L);
        TenantContextHolder.clear();
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        TenantContextHolder.setTenantId(1L);
        when(workOrderMapper.selectByIdForUpdate(ID)).thenReturn(null);
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        verifyNoInteractions(cleanupMapper, deleteGuardMapper, workOrderBomService);
        verify(workOrderMapper, never()).deleteById(anyLong());
    }
    @Test void rejectsEveryNonDraftStatus() {
        for (var status : MesProWorkOrderStatusEnum.values()) {
            if (status == MesProWorkOrderStatusEnum.PREPARE) continue;
            row.setStatus(status.getStatus());
            assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        }
        verifyNoInteractions(cleanupMapper, deleteGuardMapper, workOrderBomService);
    }
    @Test void rejectsProductionSchedulingReleaseAndFrozenSignals() {
        row.setQuantityProduced(BigDecimal.ONE);
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        row.setQuantityProduced(null); row.setQuantityScheduled(BigDecimal.ONE);
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        row.setQuantityScheduled(null); row.setTemporaryFrozen(true);
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        row.setTemporaryFrozen(false); row.setReleaseDecisionId(9L);
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        row.setReleaseDecisionId(null); row.setReleasedAt(LocalDateTime.now());
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        row.setReleasedAt(null); row.setFinishDate(LocalDateTime.now());
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        verifyNoInteractions(cleanupMapper, deleteGuardMapper, workOrderBomService);
    }
    @Test void rejectsDownstreamIncludingHistoricalReferencesAndMaterials() {
        when(cleanupMapper.selectRetainReason(1L, ID)).thenReturn("已有排产或生产任务");
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        verifyNoInteractions(deleteGuardMapper);
        when(cleanupMapper.selectRetainReason(1L, ID)).thenReturn(null);
        when(deleteGuardMapper.selectRetainReason(1L, ID, "DELETE-OWN")).thenReturn("已有用料或历史记录");
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        verify(workOrderMapper, never()).deleteById(anyLong());
        verifyNoInteractions(workOrderBomService);
    }
    @Test void rejectsPinnedFormalRoute() {
        when(routeProductMapper.selectOrderPin(ID)).thenReturn(new MesWorkOrderRoutePin());
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        verify(workOrderMapper, never()).deleteById(anyLong());
        verifyNoInteractions(workOrderBomService);
    }
    @Test void concurrencyAndBomFailuresPropagateAndTransactionRollsBack() throws Exception {
        when(workOrderMapper.deleteById(ID)).thenReturn(0);
        assertThrows(RuntimeException.class, () -> service.deleteWorkOrder(ID));
        verifyNoInteractions(workOrderBomService);
        when(workOrderMapper.deleteById(ID)).thenReturn(1);
        doThrow(new IllegalStateException("BOM删除失败")).when(workOrderBomService).deleteWorkOrderBomByWorkOrderId(ID);
        assertThrows(IllegalStateException.class, () -> service.deleteWorkOrder(ID));
        var annotation = MesProWorkOrderServiceImpl.class.getMethod("deleteWorkOrder", Long.class)
                .getAnnotation(Transactional.class);
        assertNotNull(annotation);
        assertArrayEquals(new Class<?>[] {Exception.class}, annotation.rollbackFor());
    }
}
