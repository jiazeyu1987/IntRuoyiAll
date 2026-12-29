package cn.iocoder.yudao.module.erp.service.stock.sync;

import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpKingdeeWarehouseSyncRecordDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductCategoryMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductUnitMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpKingdeeWarehouseSyncRecordMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpWarehouseMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpKingdeeStockSyncServiceImplTest {

    @Mock
    private ErpKingdeeInventoryClient inventoryClient;
    @Mock
    private ErpKingdeeConfigService kingdeeConfigService;
    @Mock
    private ErpStockMapper stockMapper;
    @Mock
    private ErpWarehouseMapper warehouseMapper;
    @Mock
    private ErpKingdeeWarehouseSyncRecordMapper warehouseSyncRecordMapper;
    @Mock
    private ErpProductMapper productMapper;
    @Mock
    private ErpProductCategoryMapper productCategoryMapper;
    @Mock
    private ErpProductUnitMapper productUnitMapper;

    private ErpKingdeeProperties kingdeeProperties;
    private ErpKingdeeStockSyncServiceImpl syncService;

    @BeforeEach
    void setUp() {
        kingdeeProperties = new ErpKingdeeProperties();
        kingdeeProperties.setBaseUrl("https://k3.example.com");
        kingdeeProperties.setAcctId("acct");
        kingdeeProperties.setUsername("user");
        kingdeeProperties.setPassword("password");
        kingdeeProperties.setLcid(2052);
        when(kingdeeConfigService.getEffectiveProperties()).thenReturn(kingdeeProperties);
        syncService = new ErpKingdeeStockSyncServiceImpl(
                inventoryClient, kingdeeConfigService, stockMapper, warehouseMapper,
                warehouseSyncRecordMapper, productMapper, productCategoryMapper, productUnitMapper);
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.mockito.Mockito.lenient().when(executor.execute(any(), any(), any(), any(), any())).thenAnswer(call ->
                new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.ItemResult<>(true,
                        ((java.util.function.Supplier<?>) call.getArgument(3)).get()));
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "itemExecutor", executor);
        org.mockito.Mockito.lenient().when(stockMapper.updateById(any(ErpStockDO.class))).thenReturn(1);

    }

    @Test
    void resumeAfterLastCommittedGroupDoesNotReadErpOrReplayStock() {
        var checkpoints = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService.class);
        var snapshot = org.mockito.Mockito.mock(StockWindowSnapshot.class);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "checkpoints", checkpoints);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "snapshot", snapshot);
        var point = cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO.builder()
                .cursorJson("2").exhausted(false).build();
        when(checkpoints.open(eq(9L), any(), eq("WINDOW_SKIP"))).thenReturn(point);
        when(snapshot.size(9L)).thenReturn(2);
        var start = LocalDateTime.of(2026, 11, 1, 0, 0);
        var result = syncService.syncWindowCheckpoint(9L, start, start.plusDays(1));
        assertEquals(0, result.getCreatedCount());
        assertEquals(0, result.getSkippedCount());
        verify(checkpoints).finish(9L);
        org.mockito.Mockito.verifyNoInteractions(inventoryClient, stockMapper);
        verify(snapshot, never()).read(eq(9L), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void syncStocks_aggregatesRowsAndUpsertsWarehousesAndProducts() {
        ErpKingdeeInventoryRow row1 = buildInventoryRow("LOT001", new BigDecimal("5"));
        ErpKingdeeInventoryRow row2 = buildInventoryRow("LOT002", new BigDecimal("3"));
        when(inventoryClient.fetchInventoryRows(kingdeeProperties)).thenReturn(List.of(row1, row2));
        when(warehouseSyncRecordMapper.selectBySourceKey("892", "CK001")).thenReturn(null);
        when(warehouseMapper.selectByName("Org A / Warehouse A")).thenReturn(null);
        when(productMapper.selectListByBarCodes(any(Collection.class)))
                .thenReturn(List.of(), List.of(new ErpProductDO().setId(20L).setBarCode("MAT-001")));
        when(productCategoryMapper.selectByCode("KINGDEE_STOCK_PRODUCT")).thenReturn(null);
        when(productUnitMapper.selectByName("PCS")).thenReturn(null);
        doAnswer(invocation -> {
            ErpWarehouseDO warehouse = invocation.getArgument(0);
            warehouse.setId(30L);
            return 1;
        }).when(warehouseMapper).insert(any(ErpWarehouseDO.class));
        doAnswer(invocation -> {
            ErpProductCategoryDO category = invocation.getArgument(0);
            category.setId(40L);
            return 1;
        }).when(productCategoryMapper).insert(any(ErpProductCategoryDO.class));
        doAnswer(invocation -> {
            ErpProductUnitDO unit = invocation.getArgument(0);
            unit.setId(50L);
            return 1;
        }).when(productUnitMapper).insert(any(ErpProductUnitDO.class));
        when(productMapper.insert(any(ErpProductDO.class))).thenReturn(1);

        ErpKingdeeStockSyncResult result = syncService.syncStocks();

        assertEquals(1, result.getSyncedCount());
        ArgumentCaptor<List<ErpStockDO>> stockCaptor = ArgumentCaptor.forClass(List.class);
        verify(stockMapper).insertBatch(stockCaptor.capture());
        assertEquals(new BigDecimal("8"), stockCaptor.getValue().get(0).getCount());
        verify(stockMapper, never()).delete(any());
        verify(warehouseSyncRecordMapper).insert(any(ErpKingdeeWarehouseSyncRecordDO.class));
    }

    @Test
    void syncStockSnapshot_upsertsChangedKeysAndPreservesZeroQuantityWithoutDeletingAllStocks() {
        LocalDateTime windowStart = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeeInventoryRow zeroRow = buildInventoryRow("LOT001", BigDecimal.ZERO);
        when(inventoryClient.fetchChangedInventorySnapshot(kingdeeProperties, windowStart, windowEnd))
                .thenReturn(List.of(zeroRow));
        when(warehouseSyncRecordMapper.selectBySourceKey("892", "CK001"))
                .thenReturn(new ErpKingdeeWarehouseSyncRecordDO().setWarehouseId(30L));
        when(productMapper.selectListByBarCodes(any(Collection.class)))
                .thenReturn(List.of(new ErpProductDO().setId(20L).setBarCode("MAT-001")));
        when(stockMapper.selectByProductIdAndWarehouseId(20L, 30L))
                .thenReturn(new ErpStockDO().setId(99L).setProductId(20L).setWarehouseId(30L)
                        .setCount(new BigDecimal("5")));

        var result = syncService.syncStockSnapshot(syncService.readChangedSnapshot(windowStart, windowEnd));

        assertEquals(1, result.getSyncedCount());
        ArgumentCaptor<ErpStockDO> stockCaptor = ArgumentCaptor.forClass(ErpStockDO.class);
        verify(stockMapper).updateById(stockCaptor.capture());
        assertEquals(99L, stockCaptor.getValue().getId());
        assertEquals(BigDecimal.ZERO, stockCaptor.getValue().getCount());
        verify(stockMapper, never()).delete(any());
        verify(stockMapper, never()).insertBatch(any(Collection.class));
    }

    @Test
    void fullSnapshotClearsRemovedErpStockGroups() {
        when(inventoryClient.fetchInventoryRows(kingdeeProperties)).thenReturn(List.of());
        when(warehouseSyncRecordMapper.selectList()).thenReturn(List.of(new ErpKingdeeWarehouseSyncRecordDO()
                .setWarehouseId(30L).setSourceStockOrgNumber("O").setSourceWarehouseNumber("W")));
        when(stockMapper.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(new ErpStockDO().setId(99L).setProductId(20L).setWarehouseId(30L).setCount(BigDecimal.TEN)));
        when(productMapper.selectBatchIds(any())).thenReturn(List.of(new ErpProductDO().setId(20L).setBarCode("P")));
        when(stockMapper.updateById(any(ErpStockDO.class))).thenReturn(1);
        assertEquals(1, syncService.syncStocks().getUpdatedCount());
        var saved = ArgumentCaptor.forClass(ErpStockDO.class);
        verify(stockMapper).updateById(saved.capture());
        assertEquals(BigDecimal.ZERO, saved.getValue().getCount());
        assertEquals(99L, saved.getValue().getId());
    }

    private static ErpKingdeeInventoryRow buildInventoryRow(String lotNumber, BigDecimal quantity) {
        ErpKingdeeInventoryRow row = new ErpKingdeeInventoryRow();
        row.setMaterialNumber("MAT-001");
        row.setMaterialName("Material A");
        row.setMaterialSpecification("12ml");
        row.setQuantity(quantity);
        row.setWarehouseNumber("CK001");
        row.setWarehouseName("Warehouse A");
        row.setStockOrgNumber("892");
        row.setStockOrgName("Org A");
        row.setUnitName("PCS");
        row.setLotNumber(lotNumber);
        return row;
    }

    @Test
    void incrementalStock_preservesQuantityOfUnchangedLotsAndDeduplicatesAffectedGroups() {
        LocalDateTime start = LocalDateTime.of(2026, 10, 1, 0, 0), end = start.plusHours(1);
        ErpKingdeeInventoryRow changed = buildInventoryRow("CHANGED", new BigDecimal("2"));
        when(inventoryClient.fetchChangedInventorySnapshot(kingdeeProperties, start, end))
                .thenReturn(List.of(changed, buildInventoryRow("ZERO", BigDecimal.ZERO),
                        buildInventoryRow("UNCHANGED", new BigDecimal("8"))));
        when(warehouseSyncRecordMapper.selectBySourceKey("892", "CK001"))
                .thenReturn(new ErpKingdeeWarehouseSyncRecordDO().setWarehouseId(30L));
        when(productMapper.selectListByBarCodes(any(Collection.class)))
                .thenReturn(List.of(new ErpProductDO().setId(20L).setBarCode("MAT-001")));
        when(stockMapper.selectByProductIdAndWarehouseId(20L, 30L))
                .thenReturn(new ErpStockDO().setId(99L));
        syncService.syncStockSnapshot(syncService.readChangedSnapshot(start, end));
        ArgumentCaptor<ErpStockDO> row = ArgumentCaptor.forClass(ErpStockDO.class);
        verify(stockMapper).updateById(row.capture());
        assertEquals(new BigDecimal("10"), row.getValue().getCount());
        verify(inventoryClient).fetchChangedInventorySnapshot(kingdeeProperties, start, end);
    }

    @Test
    void deletedWarehouseProductIsNotReinserted() {
        when(inventoryClient.fetchInventoryRows(kingdeeProperties))
                .thenReturn(List.of(buildInventoryRow("LOT1", BigDecimal.TEN)));
        when(productMapper.selectListByBarCodes(any(Collection.class)))
                .thenReturn(List.of(new ErpProductDO().setId(20L).setBarCode("MAT-001")));
        when(warehouseSyncRecordMapper.selectBySourceKey("892", "CK001"))
                .thenReturn(new ErpKingdeeWarehouseSyncRecordDO().setWarehouseId(30L));
        when(stockMapper.hasDeletedStock(20L, 30L)).thenReturn(true);
        assertEquals(1, syncService.syncStocks().getSkippedCount());
        verify(stockMapper, never()).insertBatch(any(Collection.class));
    }

    @Test
    void completeSnapshotNeverClearsManualOpeningStock() {
        when(inventoryClient.fetchInventoryRows(kingdeeProperties)).thenReturn(List.of());
        when(warehouseSyncRecordMapper.selectList()).thenReturn(List.of(new ErpKingdeeWarehouseSyncRecordDO()
                .setWarehouseId(30L).setSourceStockOrgNumber("O").setSourceWarehouseNumber("W")));
        when(stockMapper.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(new ErpStockDO().setId(99L).setProductId(20L).setWarehouseId(30L).setCount(BigDecimal.TEN)));
        when(stockMapper.manualStockIds(null)).thenReturn(java.util.Set.of(99L));
        assertEquals(0, syncService.syncStocks().getUpdatedCount());
        verify(stockMapper, never()).updateById(any(ErpStockDO.class));
    }
}
