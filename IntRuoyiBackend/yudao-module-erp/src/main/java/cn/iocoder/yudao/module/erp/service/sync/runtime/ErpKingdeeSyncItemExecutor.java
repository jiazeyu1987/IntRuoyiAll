package cn.iocoder.yudao.module.erp.service.sync.runtime;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Function;
import java.util.function.Supplier;

/** One complete entity per transaction. Remote reads must happen before entering execute. */
@Component
public class ErpKingdeeSyncItemExecutor {
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private ErpKingdeeSyncRuntimeTransactionService runtimeTransactions;

    public record ItemResult<T>(boolean succeeded, T value) {}

    public <T> ItemResult<T> execute(String sourceId, String sourceCode, String stage,
                                    Supplier<T> work, Function<T, ErpKingdeeSyncRunResult> counts) {
        return executeInternal(sourceId, sourceCode, stage, work, counts, false);
    }

    public <T> ItemResult<T> executeAndAdvance(String sourceId, String sourceCode, String stage,
                                    Supplier<T> work, Function<T, ErpKingdeeSyncRunResult> counts) {
        return executeInternal(sourceId, sourceCode, stage, work, counts, true);
    }

    private <T> ItemResult<T> executeInternal(String sourceId, String sourceCode, String stage,
                                    Supplier<T> work, Function<T, ErpKingdeeSyncRunResult> counts, boolean advance) {
        return executeAtCursor(sourceId,sourceCode,stage,work,counts,advance ? sourceId : null);
    }

    public <T> ItemResult<T> executeAtCursor(String sourceId,String sourceCode,String stage,Supplier<T> work,
            Function<T,ErpKingdeeSyncRunResult> counts,String cursor) {
        checkInterrupted();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            T value = transaction.execute(status -> {
                T saved = work.get();
                checkInterrupted();
                Long runId = ErpKingdeeOrderSyncContext.getRunId();
                if (cursor!=null) runtimeTransactions.recordProgressAndAdvance(runId, counts.apply(saved), cursor);
                else if (runId != null) runtimeTransactions.recordProgress(runId, counts.apply(saved));
                return saved;
            });
            return new ItemResult<>(true, value);
        } catch (RuntimeException failure) {
            if (!ErpKingdeeSyncFailures.isRecordFailure(failure)) throw failure;
            if(cursor!=null && !cursor.equals(sourceId)) {
                runtimeTransactions.recordFailureAtCursor(ErpKingdeeOrderSyncContext.getRunId(),sourceId,sourceCode,stage,failure,cursor);
                ErpKingdeeOrderSyncContext.addFailure(failure.getMessage());
            } else rejectReadInternal(sourceId, sourceCode, stage, failure, cursor!=null);
            return new ItemResult<>(false, null);
        }
    }

    /** May only be called after validating source identity and classifying a local data failure. */
    public void rejectRead(String sourceId, String sourceCode, String stage, RuntimeException failure) {
        rejectReadInternal(sourceId, sourceCode, stage, failure, false);
    }

    public void rejectReadAndAdvance(String sourceId, String sourceCode, String stage, RuntimeException failure) {
        rejectReadInternal(sourceId, sourceCode, stage, failure, true);
    }

    private void rejectReadInternal(String sourceId, String sourceCode, String stage, RuntimeException failure, boolean advance) {
        checkInterrupted();
        if (!ErpKingdeeSyncFailures.isRecordFailure(failure)) throw failure;
        if ((sourceId == null || sourceId.isBlank()) && (sourceCode == null || sourceCode.isBlank())) {
            throw new IllegalStateException("无法定位ERP失败记录，停止同步", failure);
        }
        Long runId = ErpKingdeeOrderSyncContext.getRunId();
        // Outside a tracked runtime there is nowhere to persist a complete result; never report success.
        if (runId == null) throw new IllegalStateException("跳过ERP坏记录必须在有运行记录的同步任务内执行", failure);
        if (advance) runtimeTransactions.recordFailureAndAdvance(runId, sourceId, sourceCode, stage, failure);
        else runtimeTransactions.recordFailure(runId, sourceId, sourceCode, stage, failure);
        ErpKingdeeOrderSyncContext.addFailure(failure.getMessage());
    }

    public boolean hasFailures() { return ErpKingdeeOrderSyncContext.getFailureCount() > 0; }

    private static void checkInterrupted() {
        if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException("ERP同步已停止");
    }
}
