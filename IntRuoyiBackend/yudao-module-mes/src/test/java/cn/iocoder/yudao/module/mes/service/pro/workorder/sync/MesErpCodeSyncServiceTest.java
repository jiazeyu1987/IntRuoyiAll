package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncResult;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.sale.sync.ErpKingdeeSaleOrderSyncService;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionPickListService;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionReplenishmentListService;
import cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListService;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockSyncService;
import cn.iocoder.yudao.module.mes.service.md.item.kingdee.MesKingdeeBomListService;
import cn.iocoder.yudao.module.mes.service.md.item.sync.MesKingdeeItemSyncService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import cn.iocoder.yudao.module.erp.service.sync.runtime.*;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesErpCodeSyncServiceTest {
    @Mock private ErpKingdeeProductSyncService products;
    @Mock private ErpKingdeeStockSyncService stocks;
    @Mock private ErpKingdeeInventoryListService inventory;
    @Mock private MesKingdeeBomListService bom;
    @Mock private MesKingdeeProductionMaterialListSyncService materials;
    @Mock private ErpKingdeeProductionPickListService picks;
    @Mock private ErpKingdeeProductionReplenishmentListService replenishments;
    @Mock private MesKingdeeProductionOrderSyncService orders;
    @Mock private MesKingdeeItemSyncService items;
    @Mock private ErpKingdeeSaleOrderSyncService sales;
    @Mock private ErpKingdeeSyncRuntimeService runtime;
    private MesErpCodeSyncService service;

    @BeforeEach
    void setUp() {
        service = new MesErpCodeSyncService(products, stocks, inventory, bom, materials,
                picks, replenishments, orders, items, sales);
        ReflectionTestUtils.setField(service, "kingdeeSyncRuntimeService", runtime);
        lenient().when(runtime.executeSync(any(), any())).thenAnswer(invocation -> {
            ErpKingdeeSyncCommand command = invocation.getArgument(0);
            assertTrue(command.isPageTransactions());
            assertNotNull(command.getTargetCode());
            ErpKingdeeSyncRunResult result = ((ErpKingdeeSyncTask) invocation.getArgument(1))
                    .run(ErpKingdeeSyncContext.builder().build());
            assertNull(result.getWatermarkTime());
            return result;
        });
    }

    @Test
    void productionOrderBusyMessageIsVisibleWithoutExposingUnexpectedExceptions() {
        var busy = new ErpOperationRejectedException("生产订单正在同步，请稍后重试");
        when(orders.syncByCode("MO1")).thenThrow(busy).thenThrow(new IllegalStateException("internal"));
        var error = assertThrows(ServiceException.class, () -> service.sync("PRODUCTION_ORDER", "MO1"));
        assertEquals(busy.getMessage(), error.getMessage());
        assertSame(busy, error.getCause());
        assertThrows(IllegalStateException.class, () -> service.sync("PRODUCTION_ORDER", "MO1"));
    }

    @Test
    void targetedSaleRefreshUsesOnlySaleService() {
        when(sales.syncByCode("XSDD-001")).thenReturn(1);
        assertEquals(1, service.sync("SALE_ORDER", " XSDD-001 ").syncedCount());
        verify(sales).syncByCode("XSDD-001");
        verifyNoInteractions(products, stocks, inventory, bom, materials, picks, replenishments, orders, items);
    }

    @Test
    void successfulSyncReturnsTrimmedCodeAndOnlyInvokesChosenBusiness() {
        when(materials.syncByCode("PPBOM-001")).thenReturn(3);
        var result = service.sync("PRODUCTION_MATERIAL_LIST", " PPBOM-001 ");
        assertEquals("PPBOM-001", result.code());
        assertEquals(3, result.syncedCount());
        verify(materials).syncByCode("PPBOM-001");
        verifyNoInteractions(products, stocks, inventory, bom, picks, replenishments, orders, items);
    }

    @Test
    void unchangedProductVerifiedInErpIsSuccessful() {
        var result = new ErpKingdeeProductSyncResult();
        result.addSkipped("MAT-001");
        when(products.syncProductsByNumbers(List.of("MAT-001"))).thenReturn(result);
        assertEquals(1, service.sync("PRODUCT", "MAT-001").syncedCount());
        verify(items).syncItemsByProductCodes(List.of("MAT-001"));
    }

    @Test
    void deletedProductDoesNotStartMesImportOrReportSuccess() {
        var result = new ErpKingdeeProductSyncResult();
        result.addDeleted("REMOVED");
        when(products.syncProductsByNumbers(List.of("REMOVED"))).thenReturn(result);
        var error = assertThrows(ServiceException.class, () -> service.sync("PRODUCT", "REMOVED"));
        assertTrue(error.getMessage().contains("已在本地删除"));
        verifyNoInteractions(items);
    }

    @Test
    void missingErpProductDoesNotCreateMesItem() {
        when(products.syncProductsByNumbers(List.of("MISSING"))).thenReturn(new ErpKingdeeProductSyncResult());
        assertThrows(ServiceException.class, () -> service.sync("PRODUCT", "MISSING"));
        verifyNoInteractions(items);
    }

    @Test
    void mesSyncFailureIsNotReportedAsSuccessfulErpSync() {
        var result = new ErpKingdeeProductSyncResult();
        result.addSkipped("MAT-001");
        when(products.syncProductsByNumbers(List.of("MAT-001"))).thenReturn(result);
        var failure = new IllegalStateException("MES物料同步失败");
        when(items.syncItemsByProductCodes(List.of("MAT-001"))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.sync("PRODUCT", "MAT-001")));
    }

    @Test
    void missingCodeFailsInsteadOfReportingSuccess() {
        when(picks.syncByCode("MISSING")).thenReturn(0);
        var error = assertThrows(ServiceException.class,
                () -> service.sync("PRODUCTION_PICK_LIST", "MISSING"));
        assertTrue(error.getMessage().contains("未找到"));
    }

    @Test
    void erpFailurePropagatesWithOriginalReason() {
        var failure = new IllegalStateException("ERP连接失败");
        when(stocks.syncByCode("MAT-001")).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.sync("STOCK", "MAT-001")));
    }

    @Test
    void unsupportedTypeAndInvalidCodeDoNotInvokeErp() {
        assertThrows(ServiceException.class, () -> service.sync("UNKNOWN", "A"));
        assertThrows(ServiceException.class, () -> service.sync("BOM", "   "));
        assertThrows(ServiceException.class, () -> service.sync("BOM", "A\nB"));
        verifyNoInteractions(products, stocks, inventory, bom, materials, picks, replenishments, orders, items);
    }
}
