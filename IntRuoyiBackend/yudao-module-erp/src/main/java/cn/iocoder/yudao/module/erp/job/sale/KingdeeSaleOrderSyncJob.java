package cn.iocoder.yudao.module.erp.job.sale;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.sale.sync.ErpKingdeeSaleOrderSyncResult;
import cn.iocoder.yudao.module.erp.service.sale.sync.ErpKingdeeSaleOrderSyncService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

@Component("kingdeeSaleOrderSyncJob")
@RequiredArgsConstructor
public class KingdeeSaleOrderSyncJob implements JobHandler, ErpKingdeeFullSyncHandler, cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeResumableSyncHandler {

    private final ErpKingdeeSaleOrderSyncService saleOrderSyncService;
    private final ErpKingdeeSyncRuntimeService syncRuntimeService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpointService;

    @Override
    public String executeResume(Long runId) {
        var checkpoint = java.util.Objects.requireNonNull(checkpointService.get(runId), "Missing checkpoint");
        boolean update = "FULL_UPDATE".equals(checkpoint.getMode());
        if (!update && !"WINDOW_SKIP".equals(checkpoint.getMode())) throw new IllegalArgumentException("Invalid checkpoint mode");
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().syncType(ErpKingdeeSyncTypeEnum.SALE_ORDER)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).resumeRunId(runId).pageTransactions(true).build(), context -> {
            var result = saleOrderSyncService.syncCheckpoint(runId, update ? null : context.getWindowStart(), context.getWindowEnd());
            return ErpKingdeeSyncRunResult.success(update ? context.getWindowEnd() : null,
                    result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount(), 0);
        });
        return "Resumed order sync: " + runId;
    }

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
        AtomicReference<ErpKingdeeSaleOrderSyncResult> resultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.SALE_ORDER)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .windowEnd(windowEnd.withNano(0))
                .build(), context -> {
            ErpKingdeeSaleOrderSyncResult result = saleOrderSyncService.syncSaleOrdersModifiedBetween(
                    context.getWindowStart(), context.getWindowEnd());
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(),
                    result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount(), 0);
        });
        ErpKingdeeSaleOrderSyncResult result = resultReference.get();
        return String.format("ERP sale order sync: created=%d, updated=%d, skipped=%d",
                result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount());
    }

    @Override
    public String executeFullSync() {
        LocalDateTime windowEnd = LocalDateTime.now();
        return executeFullSync(null, windowEnd);
    }

    @Override
    public String executeFullSync(LocalDateTime windowStart, LocalDateTime windowEnd) {
        AtomicReference<ErpKingdeeSaleOrderSyncResult> resultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.SALE_ORDER)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                .forceInitialWindowStart(windowStart != null)
                .initialWindowStart(windowStart == null ? null : windowStart.withNano(0))
                .windowEnd(windowEnd.withNano(0))
                .build(), context -> {
            ErpKingdeeSaleOrderSyncResult result = saleOrderSyncService.syncCheckpoint(context.getRunId(), windowStart == null ? null : context.getWindowStart(), context.getWindowEnd());
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(windowStart == null ? context.getWindowEnd() : null,
                    result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount(), 0);
        });
        ErpKingdeeSaleOrderSyncResult result = resultReference.get();
        return String.format("ERP sale order full sync: created=%d, updated=%d, skipped=%d",
                result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount());
    }

}
