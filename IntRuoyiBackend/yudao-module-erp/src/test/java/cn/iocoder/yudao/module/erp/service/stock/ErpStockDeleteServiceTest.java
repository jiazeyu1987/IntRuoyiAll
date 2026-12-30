package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.controller.admin.stock.ErpStockController;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpStockDeleteServiceTest {
    private final ErpStockMapper stockMapper = mock(ErpStockMapper.class);
    private final ErpStockRecordMapper recordMapper = mock(ErpStockRecordMapper.class);
    private final DataSyncEditHistoryService historyService = mock(DataSyncEditHistoryService.class);
    private final ErpStockServiceImpl service = new ErpStockServiceImpl();
    private ErpStockDO stock;

    @BeforeEach void configure() {
        ReflectionTestUtils.setField(service, "stockMapper", stockMapper);
        ReflectionTestUtils.setField(service, "stockRecordMapper", recordMapper);
        ReflectionTestUtils.setField(service, "historyService", historyService);
        stock = new ErpStockDO().setId(34L).setProductId(12L).setWarehouseId(23L)
                .setCount(new BigDecimal("0.000000"));
        when(stockMapper.selectByIdForUpdate(34L)).thenReturn(stock);
        when(stockMapper.deleteZeroStock(34L)).thenReturn(1);
    }

    @Test void locksAndDeletesOnlySelectedZeroRowWithoutTouchingLedgerOrHistory() {
        service.deleteStock(34L);
        var order = inOrder(stockMapper);
        order.verify(stockMapper).selectByIdForUpdate(34L);
        order.verify(stockMapper).deleteZeroStock(34L);
        verifyNoMoreInteractions(stockMapper);
        verifyNoInteractions(recordMapper, historyService);
        assertEquals(new BigDecimal("0.000000"), stock.getCount());
        assertEquals(12L, stock.getProductId());
        assertEquals(23L, stock.getWarehouseId());
    }

    @Test void refusesPositiveQuantityWithoutDeleting() {
        stock.setCount(new BigDecimal("0.000001"));
        var error = assertThrows(ServiceException.class, () -> service.deleteStock(34L));
        assertEquals(1_030_404_007, error.getCode());
        assertTrue(error.getMessage().contains("库存数量不为零，不能删除"));
        verify(stockMapper, never()).deleteZeroStock(anyLong());
        verifyNoInteractions(recordMapper, historyService);
    }

    @Test void refusesNegativeQuantityWithoutDeleting() {
        stock.setCount(new BigDecimal("-1"));
        assertThrows(ServiceException.class, () -> service.deleteStock(34L));
        verify(stockMapper, never()).deleteZeroStock(anyLong());
    }

    @Test void refusesUnknownQuantityWithoutDeleting() {
        stock.setCount(null);
        assertThrows(IllegalStateException.class, () -> service.deleteStock(34L));
        verify(stockMapper, never()).deleteZeroStock(anyLong());
    }

    @Test void refusesMissingDeletedOrTenantInvisibleRow() {
        when(stockMapper.selectByIdForUpdate(34L)).thenReturn(null);
        var error = assertThrows(ServiceException.class, () -> service.deleteStock(34L));
        assertEquals(1_030_404_003, error.getCode());
        verify(stockMapper, never()).deleteZeroStock(anyLong());
        verifyNoInteractions(recordMapper, historyService);
    }

    @Test void refusesRepeatedDeleteAfterOriginalRowIsGone() {
        when(stockMapper.selectByIdForUpdate(34L)).thenReturn(stock, null);
        service.deleteStock(34L);
        assertThrows(ServiceException.class, () -> service.deleteStock(34L));
        verify(stockMapper, times(1)).deleteZeroStock(34L);
    }

    @Test void rejectsFailedConditionalDelete() {
        when(stockMapper.deleteZeroStock(34L)).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.deleteStock(34L));
        verifyNoInteractions(recordMapper, historyService);
    }

    @Test void propagatesDatabaseFailure() {
        when(stockMapper.deleteZeroStock(34L)).thenThrow(new IllegalStateException("write failed"));
        assertEquals("write failed", assertThrows(IllegalStateException.class,
                () -> service.deleteStock(34L)).getMessage());
        verifyNoInteractions(recordMapper, historyService);
    }

    @Test void requiresExistingOperatePermissionAndExceptionRollback() throws Exception {
        var method = ErpStockController.class.getMethod("deleteStock", Long.class);
        assertEquals("@ss.hasPermission('erp:data-stock:operate')",
                method.getAnnotation(PreAuthorize.class).value());
        var transaction = ErpStockServiceImpl.class.getMethod("deleteStock", Long.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[]{Exception.class}, transaction.rollbackFor());
    }
}
