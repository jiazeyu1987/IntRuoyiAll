package cn.iocoder.yudao.module.mes.job.workorder;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import cn.iocoder.yudao.module.mes.service.pro.workorder.sync.MesKingdeeProductionOrderSyncResult;
import cn.iocoder.yudao.module.mes.service.pro.workorder.sync.MesKingdeeProductionOrderSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

@Component("kingdeeProductionOrderSyncJob")
@RequiredArgsConstructor
public class KingdeeProductionOrderSyncJob implements JobHandler, ErpKingdeeFullSyncHandler, cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeResumableSyncHandler {
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpointService;

    @Override public boolean supportsAutomaticRetry() { return false; }



    private final MesKingdeeProductionOrderSyncService syncService;
    private final ErpKingdeeSyncRuntimeService syncRuntimeService;

    @Override
    @TenantJob(failOnError = true)
    public String execute(String param) {
        if (param != null && param.startsWith(RESUME_SYNC_JOB_PREFIX)) {
            String id = param.substring(RESUME_SYNC_JOB_PREFIX.length());
            if (!id.matches("[1-9][0-9]*")) throw new IllegalArgumentException("续传任务编号无效");
            return executeResume(Long.valueOf(id));
        }
        if (param != null && param.startsWith(WINDOW_SYNC_JOB_PREFIX)) {
            return executeWindowSync(param);
        }
        if (ErpKingdeeFullSyncHandler.FULL_SYNC_JOB_PARAM.equals(param)) {
            return executeFullSync();
        }
        LocalDateTime windowEnd = LocalDateTime.now();
        AtomicReference<MesKingdeeProductionOrderSyncResult> resultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .initialWindowStart(windowEnd.toLocalDate().minusYears(1).atStartOfDay())
                .windowEnd(windowEnd)
                .build(), context -> {
            MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders(context);
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(), result.getCreatedCount(),
                    result.getUpdatedCount() + result.getFinishedCount() + result.getCanceledCount(),
                    result.getSkippedCount(), 0);
        });
        MesKingdeeProductionOrderSyncResult result = resultReference.get();
        return String.format("ERP production order sync: created=%d, updated=%d, finished=%d, canceled=%d, skipped=%d",
                result.getCreatedCount(), result.getUpdatedCount(), result.getFinishedCount(),
                result.getCanceledCount(), result.getSkippedCount());
    }

    @Override
    public String executeResume(Long runId) {
        if (runId == null || runId <= 0) throw new IllegalArgumentException("续传任务编号无效");
        var checkpoint = java.util.Objects.requireNonNull(checkpointService.get(runId), "同步断点不存在");
        boolean update = "FULL_UPDATE".equals(checkpoint.getMode());
        if (!update && !"WINDOW_SKIP".equals(checkpoint.getMode())) throw new IllegalArgumentException("不支持的续传模式");
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).pageTransactions(true).resumeRunId(runId).build(), context -> {
            var result = syncService.syncCheckpointed(context.getRunId(), update ? null : context.getWindowStart(), context.getWindowEnd(), !update);
            return ErpKingdeeSyncRunResult.success(update ? context.getWindowEnd() : null,
                    result.getCreatedCount(), result.getUpdatedCount() + result.getFinishedCount() + result.getCanceledCount(), result.getSkippedCount(), 0);
        });
        return "ERP PRODUCTION_ORDER resumed: runId=" + runId;
    }

    @Override
    public String executeFullSync() {
        LocalDateTime windowEnd = LocalDateTime.now();
        return executeFullSync(null, windowEnd);
    }

    @Override
    public String executeFullSync(LocalDateTime windowStart, LocalDateTime windowEnd) {
        AtomicReference<MesKingdeeProductionOrderSyncResult> resultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                .forceInitialWindowStart(windowStart != null)
                .initialWindowStart(windowStart == null ? null : windowStart.withNano(0))
                .windowEnd(windowEnd.withNano(0))
                .build(), context -> {
            MesKingdeeProductionOrderSyncResult result = syncService.syncCheckpointed(context.getRunId(), windowStart == null ? null : context.getWindowStart(), context.getWindowEnd(), windowStart != null);
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(windowStart == null ? context.getWindowEnd() : null, result.getCreatedCount(),
                    result.getUpdatedCount() + result.getFinishedCount() + result.getCanceledCount(), result.getSkippedCount(), 0);
        });
        MesKingdeeProductionOrderSyncResult result = resultReference.get();
        return String.format("ERP production order full sync: created=%d, updated=%d, finished=%d, canceled=%d, skipped=%d",
                result.getCreatedCount(), result.getUpdatedCount(), result.getFinishedCount(),
                result.getCanceledCount(), result.getSkippedCount());
    }

}
