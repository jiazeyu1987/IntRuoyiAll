package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.client.RestClientException;

/** Conservative classification: only known data errors may be isolated. */
public final class ErpKingdeeSyncFailures {
    private ErpKingdeeSyncFailures() {}

    public static boolean isRecordFailure(RuntimeException failure) {
        boolean data = false;
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof java.sql.SQLException sql && sql.getSQLState() != null
                    && (sql.getSQLState().startsWith("08") || sql.getSQLState().startsWith("28")
                    || sql.getSQLState().startsWith("40") || sql.getSQLState().startsWith("42"))) return false;
            if (cause instanceof java.util.concurrent.CancellationException
                    || cause instanceof InterruptedException || cause instanceof java.io.IOException
                    || cause instanceof RestClientException
                    || cause instanceof java.sql.SQLTransientException
                    || cause instanceof java.sql.SQLNonTransientConnectionException
                    || cause instanceof java.sql.SQLRecoverableException
                    || (cause instanceof DataAccessException && !(cause instanceof DataIntegrityViolationException))) {
                return false;
            }
            if (cause instanceof ServiceException service) {
                int code = service.getCode();
                // Only source-content/mapping failures, never configuration, authentication or requests.
                if (code == 1_030_101_014 || code == 1_030_101_015 || code == 1_030_101_016
                        || code == 1_030_101_020 || code == 1_030_101_024 || code == 1_030_101_026) {
                    data = true;
                } else {
                    return false;
                }
            }
            if (cause instanceof IllegalArgumentException || cause instanceof java.time.DateTimeException
                    || cause instanceof DataIntegrityViolationException
                    || cause instanceof jakarta.validation.ConstraintViolationException) data = true;
        }
        return !Thread.currentThread().isInterrupted() && data;
    }
}
