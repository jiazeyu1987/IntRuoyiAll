package cn.iocoder.yudao.module.erp.service.sync.runtime;

public final class ErpKingdeeOrderSyncContext {
    private static final ThreadLocal<Long> RUN_ID = new ThreadLocal<>();
    private static final ThreadLocal<FailureState> FAILURES = new ThreadLocal<>();
    private static final class FailureState { int count; String first; }
    private ErpKingdeeOrderSyncContext() {}
    public static void setRunId(Long runId) { RUN_ID.set(runId); FAILURES.set(new FailureState()); }
    public static Long getRunId() { return RUN_ID.get(); }
    public static void addFailure(String reason) {
        FailureState state = FAILURES.get();
        if (state == null) throw new IllegalStateException("ERP同步上下文不存在");
        if (state.count++ == 0) state.first = reason;
    }
    public static int getFailureCount() { return FAILURES.get() == null ? 0 : FAILURES.get().count; }
    public static String getFirstFailure() { return FAILURES.get() == null ? null : FAILURES.get().first; }
    public static void clear() { RUN_ID.remove(); FAILURES.remove(); }
}
