package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockUpdateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.Map;
import static cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum.STOCK_ADJUSTMENT;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpStockUpdateServiceTest {
    private final ErpStockMapper stockMapper = mock(ErpStockMapper.class);
    private final ErpStockRecordMapper recordMapper = mock(ErpStockRecordMapper.class);
    private final DataSyncEditHistoryService historyService = mock(DataSyncEditHistoryService.class);
    private final ErpStockServiceImpl service = new ErpStockServiceImpl();
    private ErpStockDO locked;
    private ErpStockDO stored;

    @BeforeEach void configure() {
        ReflectionTestUtils.setField(service, "stockMapper", stockMapper);
        ReflectionTestUtils.setField(service, "stockRecordMapper", recordMapper);
        ReflectionTestUtils.setField(service, "historyService", historyService);
        locked = new ErpStockDO().setId(34L).setProductId(12L).setWarehouseId(23L)
                .setCount(new BigDecimal("3.000000"));
        stored = new ErpStockDO().setId(34L).setProductId(12L).setWarehouseId(23L)
                .setCount(new BigDecimal("3.000000"));
        when(stockMapper.selectByIdForUpdate(34L)).thenReturn(locked).thenAnswer(call -> stored);
        when(stockMapper.updateById(any(ErpStockDO.class))).thenAnswer(call -> {
            stored = new ErpStockDO().setId(34L).setProductId(12L).setWarehouseId(23L)
                    .setCount(((ErpStockDO) call.getArgument(0)).getCount());
            return 1;
        });
        when(recordMapper.insert(any(ErpStockRecordDO.class))).thenReturn(1);
    }
    private ErpStockUpdateReqVO request(String target) {
        var request = new ErpStockUpdateReqVO();
        request.setId(34L);
        request.setProductId(12L);
        request.setWarehouseId(23L);
        request.setExpectedCount(new BigDecimal("3"));
        request.setCount(new BigDecimal(target));
        return request;
    }
    @Test void adjustsToZeroWithMatchingDeltaAndImmutableSnapshots() {
        doAnswer(call -> {
            Map<String, Object> before = call.getArgument(2);
            Map<String, Object> after = call.getArgument(3);
            assertEquals(Map.of("count", new BigDecimal("3")), before);
            assertEquals(Map.of("count", BigDecimal.ZERO), after);
            assertThrows(UnsupportedOperationException.class, () -> before.put("count", BigDecimal.ZERO));
            assertThrows(UnsupportedOperationException.class, () -> after.put("count", BigDecimal.ONE));
            return null;
        }).when(historyService).record(eq("stock"), eq("34"), anyMap(), anyMap());
        service.updateStock(request("0"));
        var changed = ArgumentCaptor.forClass(ErpStockDO.class);
        verify(stockMapper).updateById(changed.capture());
        assertEquals(34L, changed.getValue().getId());
        assertEquals(BigDecimal.ZERO, changed.getValue().getCount());
        assertNull(changed.getValue().getProductId());
        assertNull(changed.getValue().getWarehouseId());
        assertEquals(new BigDecimal("3.000000"), locked.getCount());
        var record = ArgumentCaptor.forClass(ErpStockRecordDO.class);
        verify(recordMapper).insert(record.capture());
        assertEquals(new BigDecimal("-3.000000"), record.getValue().getCount());
        assertEquals(BigDecimal.ZERO, record.getValue().getTotalCount());
        assertEquals(STOCK_ADJUSTMENT.getType(), record.getValue().getBizType());
        assertEquals(12L, record.getValue().getProductId());
        assertEquals(23L, record.getValue().getWarehouseId());
        assertEquals(34L, record.getValue().getBizId());
        var order = inOrder(stockMapper, historyService, recordMapper);
        order.verify(stockMapper).selectByIdForUpdate(34L);
        order.verify(stockMapper).updateById(any(ErpStockDO.class));
        order.verify(stockMapper).selectByIdForUpdate(34L);
        order.verify(recordMapper).insert(any(ErpStockRecordDO.class));
        order.verify(historyService).record(eq("stock"), eq("34"), anyMap(), anyMap());
    }
    @Test void increasesWithExactDecimalDelta() {
        service.updateStock(request("4.123456"));
        var record = ArgumentCaptor.forClass(ErpStockRecordDO.class);
        verify(recordMapper).insert(record.capture());
        assertEquals(new BigDecimal("1.123456"), record.getValue().getCount());
        assertEquals(new BigDecimal("4.123456"), record.getValue().getTotalCount());
    }
    @Test void rejectsMissingOrTenantInvisibleRowBeforeWriting() {
        when(stockMapper.selectByIdForUpdate(34L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.updateStock(request("4")));
        verify(stockMapper, never()).updateById(any(ErpStockDO.class));
        verifyNoInteractions(historyService, recordMapper);
    }
    @Test void rejectsStaleCountBeforeWriting() {
        locked.setCount(new BigDecimal("3.100000"));
        assertThrows(ServiceException.class, () -> service.updateStock(request("4")));
        verify(stockMapper, never()).updateById(any(ErpStockDO.class));
        verifyNoInteractions(historyService, recordMapper);
    }
    @Test void rejectsMismatchingProductOrWarehouse() {
        var request = request("4");
        request.setProductId(99L);
        assertThrows(ServiceException.class, () -> service.updateStock(request));
        request.setProductId(12L);
        request.setWarehouseId(99L);
        assertThrows(ServiceException.class, () -> service.updateStock(request));
        verify(stockMapper, never()).updateById(any(ErpStockDO.class));
        verifyNoInteractions(historyService, recordMapper);
    }
    @Test void auditFailurePropagatesAfterInventoryAndFlowWritesForRollback() {
        doThrow(new IllegalStateException("留痕写入失败")).when(historyService)
                .record(eq("stock"), eq("34"), anyMap(), anyMap());
        assertThrows(IllegalStateException.class, () -> service.updateStock(request("4")));
        verify(stockMapper).updateById(any(ErpStockDO.class));
        verify(recordMapper).insert(any(ErpStockRecordDO.class));
        verify(stockMapper, times(2)).selectByIdForUpdate(34L);
    }
    @Test void noChangeIsRejectedBeforeInventoryFlowOrHistoryWrites() {
        assertThrows(ServiceException.class, () -> service.updateStock(request("3.000000")));
        verify(stockMapper, never()).updateById(any(ErpStockDO.class));
        verifyNoInteractions(recordMapper, historyService);
    }
    @Test void propagatesFlowFailureForTransactionRollback() {
        when(recordMapper.insert(any(ErpStockRecordDO.class))).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.updateStock(request("4")));
        verifyNoInteractions(historyService);
    }
    @Test void propagatesStockWriteFailureWithoutWritingFlow() {
        doReturn(0).when(stockMapper).updateById(any(ErpStockDO.class));
        assertThrows(IllegalStateException.class, () -> service.updateStock(request("4")));
        verifyNoInteractions(recordMapper, historyService);
    }
    @Test void snapshotsAndFlowUseActualStoredQuantityInsteadOfRequestedQuantity() {
        stored.setCount(new BigDecimal("4.100000"));
        doReturn(1).when(stockMapper).updateById(any(ErpStockDO.class));
        service.updateStock(request("4"));
        var record = ArgumentCaptor.forClass(ErpStockRecordDO.class);
        verify(recordMapper).insert(record.capture());
        assertEquals(new BigDecimal("1.100000"), record.getValue().getCount());
        assertEquals(new BigDecimal("4.100000"), record.getValue().getTotalCount());
        verify(historyService).record("stock", "34", Map.of("count", new BigDecimal("3")),
                Map.of("count", new BigDecimal("4.1")));
        assertEquals(new BigDecimal("3.000000"), locked.getCount());
    }
    @Test void rejectsFailedRereadBeforeFlowAndHistory() {
        when(stockMapper.selectByIdForUpdate(34L)).thenReturn(locked, null);
        assertThrows(IllegalStateException.class, () -> service.updateStock(request("4")));
        verifyNoInteractions(recordMapper, historyService);
    }
    @Test void rejectsUnchangedStoredResultBeforeFlowAndHistory() {
        doReturn(1).when(stockMapper).updateById(any(ErpStockDO.class));
        assertThrows(IllegalStateException.class, () -> service.updateStock(request("4")));
        verifyNoInteractions(recordMapper, historyService);
    }
    @Test void validatesZeroAndRejectsNegativeOrOverPrecisionCounts() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(request("0")).isEmpty());
            assertFalse(validator.validate(request("-1")).isEmpty());
            assertFalse(validator.validate(request("1.1234567")).isEmpty());
        }
    }
}
