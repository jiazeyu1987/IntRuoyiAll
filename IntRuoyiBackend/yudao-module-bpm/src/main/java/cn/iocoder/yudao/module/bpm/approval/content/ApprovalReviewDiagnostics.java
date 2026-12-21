package cn.iocoder.yudao.module.bpm.approval.content;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Operational diagnostics only: never pass credentials, opinions, payloads or exception messages. */
public final class ApprovalReviewDiagnostics {
    @FunctionalInterface
    public interface Action<T, E extends Throwable> {
        T apply(ApprovalReviewDiagnostics diagnostic) throws E;
    }
    private static final Logger LOG = LoggerFactory.getLogger(ApprovalReviewDiagnostics.class);
    private static final ThreadLocal<ApprovalReviewDiagnostics> CURRENT = new ThreadLocal<>();
    private final String attemptId;
    private String checkpoint = "";
    private final String correlation;
    private final long started = System.nanoTime();
    private long stageStarted = started;
    private String stage = "VALIDATE";
    private String references = "";
    private final Map<String, Number> businessReferences = new LinkedHashMap<>();
    private TransactionSynchronization transactionObserver;

    private ApprovalReviewDiagnostics(String operation, Long actor, String key, String prepare, String task) {
        var parent = CURRENT.get();
        attemptId = parent == null ? UUID.randomUUID().toString() : parent.attemptId;
        correlation = "operation=" + operation + " attemptId=" + attemptId + " spanId=" + UUID.randomUUID()
                + " traceId=" + identifier(TracerUtils.getTraceId()) + " tenantId=" + TenantContextHolder.getTenantId()
                + " actorId=" + actor + " key=" + uuid(key) + " prepareId=" + uuid(prepare)
                + " taskId=" + numeric(task);
        LOG.info("[approval-review] {} event=STAGE_BEGIN stage={}", correlation, stage);
    }

    public static <T, E extends Throwable> T observe(String operation, Long actor, ApprovalTaskReviewCommand command,
                                Action<T, E> action) throws E {
        return observe(operation, actor, command == null ? null : command.getIdempotencyKey(),
                command == null ? null : command.getPrepareId(),
                command == null ? null : command.getSourceTaskId(), action);
    }

    public static <T, E extends Throwable> T observe(String operation, Long actor, String key, String prepare, String task,
                                Action<T, E> action) throws E {
        var parent = CURRENT.get();
        var diagnostic = new ApprovalReviewDiagnostics(operation, actor, key, prepare, task);
        CURRENT.set(diagnostic);
        try {
            T result = action.apply(diagnostic);
            diagnostic.endStage();
            LOG.info("[approval-review] {}{} event=METHOD_RETURN elapsedMs={}", diagnostic.correlation,
                    diagnostic.links(), elapsed(diagnostic.started));
            return result;
        } catch (Throwable failure) {
            LOG.error("[approval-review] {}{} event=FAILED stage={} stageMs={} elapsedMs={}{} exception={}",
                    diagnostic.correlation, diagnostic.links(), diagnostic.stage, elapsed(diagnostic.stageStarted),
                    elapsed(diagnostic.started), diagnostic.checkpoint, safeFailure(failure));
            throw failure;
        } finally {
            if (parent == null) CURRENT.remove(); else CURRENT.set(parent);
        }
    }

    /** Failure-only detail within the current stage. Use only server-defined codes and known schema paths. */
    public static void checkpoint(String code) {
        checkpoint(code, null);
    }

    public static void checkpoint(String code, String schemaPath) {
        var current = CURRENT.get();
        if (current == null) return;
        String safeCode = code != null && code.matches("[A-Z][A-Z0-9_]{0,95}") ? code : "INVALID";
        current.checkpoint = " check=" + safeCode;
        if (schemaPath != null && schemaPath.length() <= 256
                && schemaPath.matches("\\$(?:\\.[A-Za-z][A-Za-z0-9_]*|\\[[0-9]+\\])*")) {
            current.checkpoint += " field=" + schemaPath;
        }
    }

    public void previewCreated(String prepareId) {
        LOG.info("[approval-review] {}{} event=PREVIEW_CREATED stage={} createdPrepareId={}",
                correlation, links(), stage, uuid(prepareId));
    }

    public void stage(String next) {
        endStage();
        stage = next;
        checkpoint = "";
        stageStarted = System.nanoTime();
        LOG.info("[approval-review] {}{} event=STAGE_BEGIN stage={}", correlation, links(), stage);
    }

    public void references(Long batchId, Long releaseId, Long signatureId, Long receiptId) {
        references = " batchId=" + batchId + " releaseId=" + releaseId
                + " signatureId=" + signatureId + " receiptId=" + receiptId;
        LOG.info("[approval-review] {}{} event=REFERENCES stage={}", correlation, links(), stage);
    }

    public void outcome(String outcome) {
        LOG.info("[approval-review] {}{} event=OBSERVATION stage={} outcome={}", correlation, links(), stage, outcome);
    }

    /** Numeric business links only. Never accepts a DTO, free text or a request body. */
    public void businessReference(String name, Number value) {
        if (!name.matches("[A-Za-z][A-Za-z0-9]{0,48}")) throw new IllegalArgumentException("Invalid diagnostic reference name");
        businessReferences.put(name, value);
        LOG.info("[approval-review] {}{} event=BUSINESS_REFERENCE stage={}", correlation, links(), stage);
    }

    public void businessState(String name, String value) {
        if (!name.matches("[A-Za-z][A-Za-z0-9]{0,48}")) throw new IllegalArgumentException("Invalid diagnostic state name");
        String safe = value == null ? "null" : value.matches("[A-Za-z0-9_-]{1,64}") ? value : "INVALID";
        LOG.info("[approval-review] {}{} event=BUSINESS_STATE stage={} {}={}", correlation, links(), stage, name, safe);
    }

    /** Registered inside the existing transaction; method return is never labelled COMMITTED. */
    public void observeTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            outcome("NO_ACTIVE_TRANSACTION");
            return;
        }
        if (transactionObserver != null && TransactionSynchronizationManager.getSynchronizations().contains(transactionObserver)) return;
        transactionObserver = new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                String outcome = switch (status) {
                    case STATUS_COMMITTED -> "COMMITTED";
                    case STATUS_ROLLED_BACK -> "ROLLED_BACK";
                    default -> "UNKNOWN";
                };
                LOG.info("[approval-review] {}{} event=TRANSACTION_COMPLETED stage={} outcome={} elapsedMs={}",
                        correlation, links(), stage, outcome, elapsed(started));
            }
        };
        TransactionSynchronizationManager.registerSynchronization(transactionObserver);
        outcome("TRANSACTION_OBSERVER_REGISTERED");
    }

    private void endStage() {
        LOG.info("[approval-review] {}{} event=STAGE_END stage={} stageMs={}",
                correlation, links(), stage, elapsed(stageStarted));
    }

    private String links() {
        StringBuilder value = new StringBuilder(references);
        businessReferences.forEach((name, id) -> value.append(' ').append(name).append('=').append(id));
        return value.toString();
    }

    private static long elapsed(long start) { return (System.nanoTime() - start) / 1_000_000; }
    private static String uuid(String value) {
        return value == null ? "null" : value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") ? value : "INVALID";
    }
    private static String numeric(String value) { return value == null ? "null" : value.matches("[0-9]{1,20}") ? value : "INVALID"; }
    private static String identifier(String value) { return value != null && value.matches("[A-Za-z0-9_.:-]{1,128}") ? value : "UNAVAILABLE"; }

    // Throwable.toString()/getMessage() may contain SQL parameters or secrets. Keep causal
    // types, numeric error codes and stack locations instead, including the deepest cause.
    static String safeFailure(Throwable failure) {
        StringBuilder result = new StringBuilder();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = failure; cause != null && seen.add(cause) && seen.size() <= 8; cause = cause.getCause()) {
            if (!result.isEmpty()) result.append(" causedBy=");
            result.append(cause.getClass().getName());
            if (cause instanceof ServiceException service) result.append(" code=").append(service.getCode());
            if (cause instanceof SQLException sql) result.append(" sqlState=").append(identifier(sql.getSQLState()))
                    .append(" vendorCode=").append(sql.getErrorCode());
            StackTraceElement[] frames = cause.getStackTrace();
            for (int i = 0; i < Math.min(frames.length, 20); i++) result.append(" at ").append(frames[i]);
        }
        return result.toString();
    }
}
