package cn.iocoder.yudao.module.system.service.permission;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.concurrent.TimeUnit;

/** Timing only: never logs menu payloads, reasons or client idempotency keys. */
@Slf4j
final class RoleMenuTiming {
    private RoleMenuTiming() { }

    static long mark(String phase, long started, Long tenant, Long role, String requestId) {
        long now = System.nanoTime();
        log.info("permission.role-menu phase={} tenantId={} roleId={} requestId={} elapsedMs={}",
                phase, tenant, role, requestId, TimeUnit.NANOSECONDS.toMillis(now - started));
        return now;
    }

    static void trackCommit(Long tenant, Long role, String requestId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            private long started;
            @Override public void beforeCommit(boolean readOnly) { started = System.nanoTime(); }
            @Override public void afterCompletion(int status) {
                if (started != 0) mark("transaction-completion-status-" + status, started, tenant, role, requestId);
            }
        });
    }
}
