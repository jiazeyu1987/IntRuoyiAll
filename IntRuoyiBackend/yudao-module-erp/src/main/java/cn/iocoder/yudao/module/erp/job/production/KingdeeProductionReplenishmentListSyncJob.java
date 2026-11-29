package cn.iocoder.yudao.module.erp.job.production;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionReplenishmentListService;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionReplenishmentListSyncResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

@Component("kingdeeProductionReplenishmentListSyncJob")
@RequiredArgsConstructor
public class KingdeeProductionReplenishmentListSyncJob implements JobHandler, ErpKingdeeFullSyncHandler, cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeResumableSyncHandler {

    private final ErpKingdeeProductionReplenishmentListService productionReplenishmentListService;
    private final ErpKingdeeSyncRuntimeService syncRuntimeService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpointService;

    @Override
    public String executeResume(Long runId) {
        var checkpoint = java.util.Objects.requireNonNull(checkpointService.get(runId), "Missing checkpoint");
        boolean update = "FULL_UPDATE".equals(checkpoint.getMode());
        if (!update && !"WINDOW_SKIP".equals(checkpoint.getMode())) throw new IllegalArgumentException("Invalid checkpoint mode");
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_REPLENISHMENT_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).resumeRunId(runId).pageTransactions(true).build(), context -> {
            var result = productionReplenishmentListService.syncCheckpoint(runId, context.getWindowStart(), context.getWindowEnd(), !update);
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
        AtomicReference<ErpKingdeeProductionReplenishmentListSyncResult> resultReference =
                new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_REPLENISHMENT_LIST)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .initialWindowStart(windowEnd.toLocalDate().minusMonths(6).atStartOfDay())
                .windowEnd(windowEnd.withNano(0))
                .build(), context -> {
            ErpKingdeeProductionReplenishmentListSyncResult result =
                    productionReplenishmentListService.syncModifiedBetween(
                            context.getWindowStart(), context.getWindowEnd());
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(),
                    result.getCreatedCount(), result.getUpdatedCount(), 0, 0);
        });
        ErpKingdeeProductionReplenishmentListSyncResult result = resultReference.get();
        return String.format("ERP Kingdee production replenishment list sync: created=%d, updated=%d",
                result.getCreatedCount(), result.getUpdatedCount());
    }

    @Override
    public String executeFullSync() {
        LocalDateTime windowEnd = LocalDateTime.now();
        return executeFullSync(LocalDateTime.of(1970, 1, 1, 0, 0), windowEnd, false);
    }

    @Override
    public String executeFullSync(LocalDateTime windowStart, LocalDateTime windowEnd) {
        return executeFullSync(windowStart, windowEnd, true);
    }

    private String executeFullSync(LocalDateTime windowStart, LocalDateTime windowEnd, boolean recent) {
        AtomicReference<ErpKingdeeProductionReplenishmentListSyncResult> resultReference =
                new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_REPLENISHMENT_LIST)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                .forceInitialWindowStart(true)
                .initialWindowStart(windowStart.withNano(0))
                .windowEnd(windowEnd.withNano(0))
                .build(), context -> {
            ErpKingdeeProductionReplenishmentListSyncResult result = productionReplenishmentListService.syncCheckpoint(context.getRunId(), context.getWindowStart(), context.getWindowEnd(), recent);
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(recent ? null : context.getWindowEnd(),
                    result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount(), 0);
        });
        ErpKingdeeProductionReplenishmentListSyncResult result = resultReference.get();
        return String.format("ERP Kingdee production replenishment list full sync: created=%d, skipped=%d",
                result.getCreatedCount(), result.getSkippedCount());
    }

}
