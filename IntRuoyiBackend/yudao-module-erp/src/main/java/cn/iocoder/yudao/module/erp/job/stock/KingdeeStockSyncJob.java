package cn.iocoder.yudao.module.erp.job.stock;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockSyncResult;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockSyncService;
import cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListService;
import cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListSyncResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

@Component("kingdeeStockSyncJob")
@Slf4j
@RequiredArgsConstructor
public class KingdeeStockSyncJob implements JobHandler, ErpKingdeeFullSyncHandler, cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeResumableSyncHandler {

    private final ErpKingdeeStockSyncService stockSyncService;
    private final ErpKingdeeInventoryListService inventoryListService;
    private final ErpKingdeeSyncRuntimeService syncRuntimeService;

    @Override
    @TenantJob(failOnError = true)
    public String execute(String param) {
        if (param != null && param.startsWith(RESUME_SYNC_JOB_PREFIX)) {
            String id = param.substring(RESUME_SYNC_JOB_PREFIX.length());
            if (!id.matches("[1-9][0-9]*")) throw new IllegalArgumentException("Invalid resume run ID");
            return executeResume(Long.valueOf(id));
        }
        if (param != null && param.startsWith(WINDOW_SYNC_JOB_PREFIX)) {
            return executeWindowSync(param);
        }
        if (ErpKingdeeFullSyncHandler.FULL_SYNC_JOB_PARAM.equals(param)) {
            return executeFullSync();
        }
        LocalDateTime windowEnd = LocalDateTime.now();
        AtomicReference<ErpKingdeeStockSyncResult> stockResultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.STOCK)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .windowEnd(windowEnd)
                .build(), context -> {
            var snapshot = stockSyncService.readChangedSnapshot(context.getWindowStart(), context.getWindowEnd());
            log.info("ERP inventory run={} writing stock from {} rows", context.getRunId(), snapshot.size());
            ErpKingdeeStockSyncResult stockResult = stockSyncService.syncStockSnapshot(snapshot);
            log.info("ERP inventory run={} stockGroups={} writing lots", context.getRunId(), stockResult.getSyncedCount());
            int syncedInventoryRows = inventoryListService.syncLotSnapshot(snapshot);
            log.info("ERP inventory run={} lotsWritten={}", context.getRunId(), syncedInventoryRows);
            stockResultReference.set(stockResult);
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(),
                    stockResult.getSyncedCount() + syncedInventoryRows, 0, 0, 0);
        });
        ErpKingdeeStockSyncResult stockResult = stockResultReference.get();
        return String.format("ERP stock sync: synced=%d", stockResult.getSyncedCount());
    }

    @Override
    public String executeFullSync() {
        LocalDateTime windowEnd = LocalDateTime.now();
        return executeFullSync(null, windowEnd);
    }

    @Override
    public String executeFullSync(LocalDateTime windowStart, LocalDateTime windowEnd) {
        if (windowStart != null) return runWindow(null, windowStart, windowEnd);
        AtomicReference<ErpKingdeeStockSyncResult> stockResultReference = new AtomicReference<>();
        AtomicReference<ErpKingdeeInventoryListSyncResult> inventoryResultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.STOCK)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                .forceInitialWindowStart(windowStart != null)
                .initialWindowStart(windowStart)
                .windowEnd(windowEnd)
                .build(), context -> {
            ErpKingdeeStockSyncResult stockResult = stockSyncService.syncStocks();
            ErpKingdeeInventoryListSyncResult inventoryResult = inventoryListService.syncAllWithUpdates();
            stockResultReference.set(stockResult);
            inventoryResultReference.set(inventoryResult);
            return ErpKingdeeSyncRunResult.success(windowStart == null ? context.getWindowEnd() : null,
                    stockResult.getCreatedCount() + inventoryResult.getCreatedCount(),
                    stockResult.getUpdatedCount() + inventoryResult.getUpdatedCount(), stockResult.getSkippedCount() + inventoryResult.getSkippedCount(), 0);
        });
        ErpKingdeeStockSyncResult stockResult = stockResultReference.get();
        ErpKingdeeInventoryListSyncResult inventoryResult = inventoryResultReference.get();
        return String.format("ERP stock full sync: created=%d, updated=%d, skipped=%d",
                stockResult.getCreatedCount() + inventoryResult.getCreatedCount(),
                stockResult.getUpdatedCount() + inventoryResult.getUpdatedCount(),
                stockResult.getSkippedCount() + inventoryResult.getSkippedCount());
    }

    @Override
    public String executeResume(Long runId) {
        return runWindow(java.util.Objects.requireNonNull(runId), null, null);
    }

    private String runWindow(Long resume, LocalDateTime start, LocalDateTime end) {
        var counts = new AtomicReference<ErpKingdeeStockSyncResult>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().syncType(ErpKingdeeSyncTypeEnum.STOCK)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).pageTransactions(true).resumeRunId(resume)
                .forceInitialWindowStart(start != null).initialWindowStart(start == null ? null : start.withNano(0))
                .windowEnd(end == null ? null : end.withNano(0)).build(), context -> {
            var result = stockSyncService.syncWindowCheckpoint(context.getRunId(), context.getWindowStart(), context.getWindowEnd());
            counts.set(result);
            return ErpKingdeeSyncRunResult.success(null, result.getCreatedCount(), 0, result.getSkippedCount(), 0);
        });
        return String.format("ERP stock window sync: created=%d, skipped=%d", counts.get().getCreatedCount(), counts.get().getSkippedCount());
    }
}
