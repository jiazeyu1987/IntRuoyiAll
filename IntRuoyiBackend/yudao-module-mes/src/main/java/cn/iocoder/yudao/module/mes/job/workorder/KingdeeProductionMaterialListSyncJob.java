package cn.iocoder.yudao.module.mes.job.workorder;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeResumeCapabilities;
import cn.iocoder.yudao.module.mes.service.pro.workorder.sync.MesKingdeeProductionMaterialListSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

@Component("kingdeeProductionMaterialListSyncJob")
@RequiredArgsConstructor
public class KingdeeProductionMaterialListSyncJob implements JobHandler, ErpKingdeeFullSyncHandler, cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeResumableSyncHandler {

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpointService;
    private final MesKingdeeProductionMaterialListSyncService syncService;
    private final ErpKingdeeSyncRuntimeService syncRuntimeService;

    @Override
    public boolean supportsAutomaticRetry() {
        // The client retries only the failed page; never restart the entire sync on failure.
        return false;
    }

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
        var result = executeAutomatic(null);
        return String.format("ERP production material list sync: created=%d, updated=%d",
                result.getCreatedCount(), result.getUpdatedCount());
    }

    private ErpKingdeeSyncRunResult executeAutomatic(Long resumeRunId) {
        return syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .resumeRunId(resumeRunId)
                .windowEnd(LocalDateTime.now().withNano(0))
                .build(), context -> {
            var result = syncService.syncAutomaticWindow(context.getRunId(),
                    context.getWindowStart(), context.getWindowEnd());
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(), result.getCreatedCount(),
                    result.getUpdatedCount(), result.getSkippedCount(), result.getFailedCount());
        });
    }

    @Override
    public String executeResume(Long runId) {
        if (runId == null || runId <= 0) throw new IllegalArgumentException("续传任务编号无效");
        var checkpoint = java.util.Objects.requireNonNull(checkpointService.get(runId), "同步断点不存在");
        if (ErpKingdeeResumeCapabilities.AUTO_UPDATE.equals(checkpoint.getMode())) {
            executeAutomatic(runId);
            return "ERP production material list resumed: runId=" + runId;
        }
        boolean update = "FULL_UPDATE".equals(checkpoint.getMode());
        if (!update && !"WINDOW_SKIP".equals(checkpoint.getMode())) throw new IllegalArgumentException("不支持的续传模式");
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).pageTransactions(true).resumeRunId(runId).build(), context -> {
            var result = update ? syncService.syncAllWithUpdates(context.getRunId())
                    : syncService.syncAllSkipExisting(context.getRunId(), context.getWindowStart(), context.getWindowEnd());
            return ErpKingdeeSyncRunResult.success(update ? context.getWindowEnd() : null,
                    result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount(), 0);
        });
        return "ERP production material list resumed: runId=" + runId;
    }

    @Override
    public String executeFullSync() {
        LocalDateTime windowEnd = LocalDateTime.now();
        return executeFullSync(null, windowEnd);
    }

    @Override
    public String executeFullSync(LocalDateTime windowStart, LocalDateTime windowEnd) {
        // Runtime windows are stored as MySQL DATETIME (whole seconds). Use the
        // same precision for the first attempt and every later resume.
        LocalDateTime fixedStart = windowStart == null ? null : windowStart.withNano(0);
        LocalDateTime fixedEnd = java.util.Objects.requireNonNull(windowEnd, "同步结束时间不能为空").withNano(0);
        AtomicReference<ErpKingdeeSyncRunResult> resultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                .pageTransactions(true)
                .forceInitialWindowStart(fixedStart != null)
                .initialWindowStart(fixedStart)
                .windowEnd(fixedEnd)
                .build(), context -> {
            ErpKingdeeSyncRunResult result = fixedStart == null ? syncService.syncAllWithUpdates(context.getRunId())
                    : syncService.syncAllSkipExisting(context.getRunId(), context.getWindowStart(), context.getWindowEnd());
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(fixedStart == null ? context.getWindowEnd() : null, result.getCreatedCount(),
                    result.getUpdatedCount(), result.getSkippedCount(), 0);
        });
        ErpKingdeeSyncRunResult result = resultReference.get();
        return String.format("ERP production material list full sync: created=%d, updated=%d, skipped=%d",
                result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount());
    }

}
