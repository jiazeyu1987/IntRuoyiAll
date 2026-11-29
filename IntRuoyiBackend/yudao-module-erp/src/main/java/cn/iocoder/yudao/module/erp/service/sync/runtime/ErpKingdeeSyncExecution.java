package cn.iocoder.yudao.module.erp.service.sync.runtime;

import lombok.Value;

@Value
public class ErpKingdeeSyncExecution {

    Long runId;
    ErpKingdeeSyncContext context;

    public ErpKingdeeSyncRunResult run(ErpKingdeeSyncTask task) {
        ErpKingdeeOrderSyncContext.setRunId(runId);
        try {
            ErpKingdeeSyncRunResult result = task.run(context);
            if (ErpKingdeeOrderSyncContext.getFailureCount() > 0) {
                throw new ErpKingdeeSyncPartialFailure(ErpKingdeeOrderSyncContext.getFailureCount(),
                        ErpKingdeeOrderSyncContext.getFirstFailure());
            }
            // ERP queries and DATETIME watermarks share whole-second boundaries.
            if (result.getWatermarkTime() != null && result.getWatermarkTime().getNano() != 0) {
                result = ErpKingdeeSyncRunResult.success(result.getWatermarkTime().withNano(0),
                        result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount(), result.getFailedCount());
            }
            return result;
        } finally {
            ErpKingdeeOrderSyncContext.clear();
        }
    }
}
