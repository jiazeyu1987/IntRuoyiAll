package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockCreateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum.INITIAL_STOCK;

class ErpStockCreateServiceTest {
    private final ErpStockMapper stockMapper = mock(ErpStockMapper.class);
    private final ErpStockRecordMapper recordMapper = mock(ErpStockRecordMapper.class);
    private final ErpProductService productService = mock(ErpProductService.class);
    private final ErpWarehouseService warehouseService = mock(ErpWarehouseService.class);
    private final ErpStockServiceImpl service = new ErpStockServiceImpl();

    @BeforeEach void configure() {
        ReflectionTestUtils.setField(service, "stockMapper", stockMapper);
        ReflectionTestUtils.setField(service, "stockRecordMapper", recordMapper);
        ReflectionTestUtils.setField(service, "productService", productService);
        ReflectionTestUtils.setField(service, "warehouseService", warehouseService);
        when(stockMapper.lockProductForStockCreate(12L)).thenReturn(12L);
    }
    private ErpStockCreateReqVO request() {
        var request = new ErpStockCreateReqVO();
        request.setProductId(12L);
        request.setWarehouseId(23L);
        request.setCount(new BigDecimal("3.123456"));
        return request;
    }
    @Test void createsMatchingStockAndInitializationRecord() {
        when(stockMapper.insert(any(ErpStockDO.class))).thenAnswer(call -> {
            ((ErpStockDO) call.getArgument(0)).setId(34L);
            return 1;
        });
        when(recordMapper.insert(any(ErpStockRecordDO.class))).thenReturn(1);
        assertEquals(34L, service.createStock(request()));
        var record = ArgumentCaptor.forClass(ErpStockRecordDO.class);
        verify(recordMapper).insert(record.capture());
        assertEquals(new BigDecimal("3.123456"), record.getValue().getCount());
        assertEquals(record.getValue().getCount(), record.getValue().getTotalCount());
        assertEquals(12L, record.getValue().getProductId());
        assertEquals(23L, record.getValue().getWarehouseId());
        assertEquals(INITIAL_STOCK.getType(), record.getValue().getBizType());
        assertEquals(34L, record.getValue().getBizId());
        assertEquals(34L, record.getValue().getBizItemId());
        assertEquals("INIT-34", record.getValue().getBizNo());
        var order = inOrder(stockMapper, productService, warehouseService, recordMapper);
        order.verify(stockMapper).lockProductForStockCreate(12L);
        order.verify(productService).validProductList(List.of(12L));
        order.verify(warehouseService).validWarehouseList(List.of(23L));
        order.verify(stockMapper).selectForCreate(12L, 23L);
        order.verify(stockMapper).insert(any(ErpStockDO.class));
        order.verify(recordMapper).insert(any(ErpStockRecordDO.class));
    }
    @Test void rejectsExistingStockEvenWhenItsQuantityIsZero() {
        when(stockMapper.selectForCreate(12L, 23L)).thenReturn(new ErpStockDO().setCount(BigDecimal.ZERO));
        assertThrows(ServiceException.class, () -> service.createStock(request()));
        verify(stockMapper, never()).insert(any(ErpStockDO.class));
        verifyNoInteractions(recordMapper);
    }
    @Test void rejectsMissingProductBeforeWriting() {
        when(stockMapper.lockProductForStockCreate(12L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.createStock(request()));
        verifyNoInteractions(productService, warehouseService, recordMapper);
        verify(stockMapper, never()).insert(any(ErpStockDO.class));
    }
    @Test void propagatesInvalidWarehouseAndDoesNotWrite() {
        doThrow(new IllegalArgumentException("仓库已停用"))
                .when(warehouseService).validWarehouseList(List.of(23L));
        assertThrows(IllegalArgumentException.class, () -> service.createStock(request()));
        verify(stockMapper, never()).insert(any(ErpStockDO.class));
        verifyNoInteractions(recordMapper);
    }
    @Test void doesNotReportSuccessWhenRecordWriteFails() {
        when(stockMapper.insert(any(ErpStockDO.class))).thenAnswer(call -> {
            ((ErpStockDO) call.getArgument(0)).setId(34L);
            return 1;
        });
        when(recordMapper.insert(any(ErpStockRecordDO.class))).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.createStock(request()));
    }
    @Test void requestRejectsNonPositiveAndOverPrecisionQuantities() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var req = request();
            assertTrue(validator.validate(req).isEmpty());
            req.setCount(BigDecimal.ZERO);
            assertFalse(validator.validate(req).isEmpty());
            req.setCount(new BigDecimal("-1"));
            assertFalse(validator.validate(req).isEmpty());
            req.setCount(new BigDecimal("1.1234567"));
            assertFalse(validator.validate(req).isEmpty());
        }
    }
}
