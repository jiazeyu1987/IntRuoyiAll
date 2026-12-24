package cn.iocoder.yudao.module.erp.job.stock;

import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockSyncResult;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockSyncService;
import cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncContext;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncTask;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KingdeeStockSyncJobTest {
    @Test
    void failedSnapshotDoesNotWriteEitherTable() {
        var stocks = mock(ErpKingdeeStockSyncService.class);
        var lots = mock(ErpKingdeeInventoryListService.class);
        var runtime = mock(ErpKingdeeSyncRuntimeService.class);
        var start = LocalDateTime.of(2026, 12, 24, 5, 0);
        var end = start.plusHours(1);
        when(runtime.executeSync(any(), any())).thenAnswer(invocation -> {
            ErpKingdeeSyncTask task = invocation.getArgument(1);
            return task.run(ErpKingdeeSyncContext.builder().windowStart(start).windowEnd(end).build());
        });
        var failure = new IllegalStateException("incomplete inventory response");
        when(stocks.readChangedSnapshot(start, end)).thenThrow(failure);
        var job = new KingdeeStockSyncJob(stocks, lots, runtime);
        Assertions.assertSame(failure, Assertions.assertThrows(IllegalStateException.class, () -> job.execute("")));
        verify(stocks, never()).syncStockSnapshot(any());
        org.mockito.Mockito.verifyNoInteractions(lots);
    }

    @Test
    void fullRefreshCountsExistingStockAndInventoryAsUpdates() {
        var stocks = mock(ErpKingdeeStockSyncService.class);
        var inventory = mock(ErpKingdeeInventoryListService.class);
        var runtime = mock(ErpKingdeeSyncRuntimeService.class);
        var stockResult = new ErpKingdeeStockSyncResult();
        stockResult.addCreated();
        stockResult.addUpdated();
        var inventoryResult = new cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListSyncResult();
        inventoryResult.addUpdated();
        when(stocks.syncStocks()).thenReturn(stockResult);
        when(inventory.syncAllWithUpdates()).thenReturn(inventoryResult);
        when(runtime.executeSync(any(), any())).thenAnswer(call -> {
            var result = call.<ErpKingdeeSyncTask>getArgument(1).run(
                    ErpKingdeeSyncContext.builder().windowEnd(LocalDateTime.now()).build());
            assertEquals(1, result.getCreatedCount());
            assertEquals(2, result.getUpdatedCount());
            assertEquals(0, result.getSkippedCount());
            return result;
        });
        String result = new KingdeeStockSyncJob(stocks, inventory, runtime).executeFullSync();
        assertTrue(result.contains("updated=2"));
        verify(stocks, never()).syncStocksFullSkipExisting();
        verify(inventory, never()).syncAllSkipExisting();
    }

    @Test
    void execute_shouldSyncStocksByRuntimeWindow() {
        ErpKingdeeStockSyncService stockSyncService = mock(ErpKingdeeStockSyncService.class);
        ErpKingdeeInventoryListService inventoryListService = mock(ErpKingdeeInventoryListService.class);
        ErpKingdeeSyncRuntimeService runtimeService = mock(ErpKingdeeSyncRuntimeService.class);
        LocalDateTime windowStart = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeeStockSyncResult stockResult = new ErpKingdeeStockSyncResult();
        stockResult.setSyncedCount(3);
        var snapshot = List.of(new ErpKingdeeInventoryRow());
        when(stockSyncService.readChangedSnapshot(windowStart, windowEnd)).thenReturn(snapshot);
        when(stockSyncService.syncStockSnapshot(snapshot)).thenReturn(stockResult);
        when(inventoryListService.syncLotSnapshot(snapshot)).thenReturn(3);
        when(runtimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class)))
                .thenAnswer(invocation -> {
                    ErpKingdeeSyncTask task = invocation.getArgument(1);
                    return task.run(ErpKingdeeSyncContext.builder()
                            .syncType(ErpKingdeeSyncTypeEnum.STOCK)
                            .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                            .windowStart(windowStart)
                            .windowEnd(windowEnd)
                            .build());
                });
        KingdeeStockSyncJob job = new KingdeeStockSyncJob(stockSyncService, inventoryListService, runtimeService);

        String output = job.execute("");

        assertTrue(output.contains("synced=3"));
        ArgumentCaptor<ErpKingdeeSyncCommand> commandCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncCommand.class);
        verify(runtimeService).executeSync(commandCaptor.capture(), any(ErpKingdeeSyncTask.class));
        assertEquals(ErpKingdeeSyncTypeEnum.STOCK, commandCaptor.getValue().getSyncType());
        assertEquals(ErpKingdeeSyncTriggerTypeEnum.AUTO, commandCaptor.getValue().getTriggerType());
        assertNotNull(commandCaptor.getValue().getWindowEnd());
        verify(stockSyncService).readChangedSnapshot(windowStart, windowEnd);
        verify(stockSyncService).syncStockSnapshot(org.mockito.ArgumentMatchers.same(snapshot));
        verify(inventoryListService).syncLotSnapshot(org.mockito.ArgumentMatchers.same(snapshot));
    }

    @Test
    void execute_shouldUseInitializedIncrementalWindowWhenRuntimeWatermarkIsMissing() {
        ErpKingdeeStockSyncService stockSyncService = mock(ErpKingdeeStockSyncService.class);
        ErpKingdeeInventoryListService inventoryListService = mock(ErpKingdeeInventoryListService.class);
        ErpKingdeeSyncRuntimeService runtimeService = mock(ErpKingdeeSyncRuntimeService.class);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeeStockSyncResult stockResult = new ErpKingdeeStockSyncResult();
        stockResult.setSyncedCount(5);
        LocalDateTime initial = LocalDateTime.of(1970, 1, 1, 0, 0);
        var snapshot = List.of(new ErpKingdeeInventoryRow());
        when(stockSyncService.readChangedSnapshot(initial, windowEnd)).thenReturn(snapshot);
        when(stockSyncService.syncStockSnapshot(snapshot)).thenReturn(stockResult);
        when(inventoryListService.syncLotSnapshot(snapshot)).thenReturn(5);
        when(runtimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class)))
                .thenAnswer(invocation -> {
                    ErpKingdeeSyncTask task = invocation.getArgument(1);
                    return task.run(ErpKingdeeSyncContext.builder()
                            .syncType(ErpKingdeeSyncTypeEnum.STOCK)
                            .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                            .windowStart(initial)
                            .windowEnd(windowEnd)
                            .build());
                });
        KingdeeStockSyncJob job = new KingdeeStockSyncJob(stockSyncService, inventoryListService, runtimeService);

        String output = job.execute("");

        assertTrue(output.contains("synced=5"));
        verify(stockSyncService).readChangedSnapshot(initial, windowEnd);
        verify(stockSyncService).syncStockSnapshot(snapshot);
        verify(inventoryListService).syncLotSnapshot(snapshot);
        verify(stockSyncService, never()).syncStocks();
    }

    @Test
    void execute_shouldExposeRuntimeFailure() {
        ErpKingdeeStockSyncService stockSyncService = mock(ErpKingdeeStockSyncService.class);
        ErpKingdeeInventoryListService inventoryListService = mock(ErpKingdeeInventoryListService.class);
        ErpKingdeeSyncRuntimeService runtimeService = mock(ErpKingdeeSyncRuntimeService.class);
        when(runtimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class)))
                .thenThrow(new IllegalStateException("stock runtime failed"));
        KingdeeStockSyncJob job = new KingdeeStockSyncJob(stockSyncService, inventoryListService, runtimeService);

        Assertions.assertThrows(IllegalStateException.class, () -> job.execute(""));
    }

}
