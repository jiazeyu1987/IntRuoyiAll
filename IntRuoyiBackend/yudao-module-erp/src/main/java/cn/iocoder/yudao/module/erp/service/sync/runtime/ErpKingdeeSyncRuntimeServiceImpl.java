package cn.iocoder.yudao.module.erp.service.sync.runtime;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class ErpKingdeeSyncRuntimeServiceImpl implements ErpKingdeeSyncRuntimeService {

    private final ErpKingdeeSyncRuntimeTransactionService transactionService;
    private final ErpKingdeeSyncCancellation cancellation;
    private final cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock sourceLock;

    @Override
    public ErpKingdeeSyncRunResult executeSync(ErpKingdeeSyncCommand command, ErpKingdeeSyncTask task) {
        // NOT_SUPPORTED can keep an empty Spring synchronization scope after suspending
        // the caller transaction. Only an actual transaction prevents independent page commits.
        if (command.isPageTransactions() && TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("分页同步不能在已有数据库事务中启动");
        }
        String syncType = command.getSyncType().getType();
        org.redisson.api.RLock source = sourceLock.acquireForSync(command);
        try {
        cancellation.lockForSync(command);
        ErpKingdeeSyncExecution execution = null;
        try {
            transactionService.recoverInterruptedAfterLock(syncType);
            execution = transactionService.start(command);
            cancellation.register(execution.getRunId());
            try {
                if (!command.isPageTransactions()) {
                    return transactionService.execute(execution, task, cancellation);
                }
                // Pages own their transactions. Do not borrow a connection while waiting for ERP.
                ErpKingdeeSyncRunResult result = execution.run(task);
                cancellation.check(execution.getRunId());
                // Call the transactional bean after the last page; watermark and SUCCESS commit together.
                transactionService.complete(execution, result);
                return result;
            } catch (RuntimeException failure) {
                if (cancellation.isRequested(execution.getRunId())) {
                    Thread.interrupted();
                    java.util.concurrent.CancellationException stopped = new java.util.concurrent.CancellationException("同步任务已按删除请求停止");
                    stopped.initCause(failure);
                    transactionService.fail(execution, stopped);
                    throw stopped;
                }
                try {
                    transactionService.fail(execution, failure);
                } catch (RuntimeException stateChanged) {
                    if (!transactionService.acknowledgePause(execution.getRunId())) throw stateChanged;
                    throw new java.util.concurrent.CancellationException("同步已暂停，已保留断点");
                }
                throw failure;
            }
        } finally {
            if (execution != null) cancellation.unregister(execution.getRunId());
            cancellation.unlock(syncType);
        }
        } finally {
            sourceLock.releaseAfterTransaction(source);
        }
    }
}
