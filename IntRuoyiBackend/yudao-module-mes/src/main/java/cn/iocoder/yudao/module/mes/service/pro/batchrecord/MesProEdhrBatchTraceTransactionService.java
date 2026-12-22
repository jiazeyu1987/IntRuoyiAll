package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.SQLException;
import java.util.concurrent.ThreadLocalRandom;

/** Independent Tx-C attempts, including the separate failure-recording transaction. */
@Service
@lombok.extern.slf4j.Slf4j
public class MesProEdhrBatchTraceTransactionService {
    private static final int MAX_ATTEMPTS = 3;
    private final TransactionTemplate transaction;

    public MesProEdhrBatchTraceTransactionService(PlatformTransactionManager manager) {
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // Keep ledger, batch and existing evidence row locks, but do not gap-lock
        // other new batches when the before-snapshot contains no links/outbox yet.
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public <T> T execute(TransactionCallback<T> callback) {
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.execute(status -> {
                    try {
                        return callback.doInTransaction(status);
                    } catch (RuntimeException failure) {
                        // Only retry an interrupted callback, never a commit/afterCommit failure.
                        if (isDeadlock(failure)) throw new DeadlockAttempt(failure);
                        throw failure;
                    }
                });
            } catch (DeadlockAttempt rolledBack) {
                RuntimeException failure = (RuntimeException) rolledBack.getCause();
                if (attempt == MAX_ATTEMPTS) throw failure;
                log.warn("Tx-C MySQL 1213: transaction rolled back; retry {}/{}", attempt, MAX_ATTEMPTS - 1);
                try {
                    Thread.sleep(ThreadLocalRandom.current().nextLong(25, 76) * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    failure.addSuppressed(interrupted);
                    throw failure;
                }
            }
        }
    }

    static boolean isDeadlock(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getErrorCode() == 1213) return true;
        }
        return false;
    }

    private static final class DeadlockAttempt extends RuntimeException {
        DeadlockAttempt(RuntimeException cause) { super(cause); }
    }
}
