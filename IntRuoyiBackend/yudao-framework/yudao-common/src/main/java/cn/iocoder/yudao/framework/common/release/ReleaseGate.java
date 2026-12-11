package cn.iocoder.yudao.framework.common.release;

/** Allows startup calls to consumer.start() only after the executor opens this process. */
public final class ReleaseGate {
    private volatile boolean allowed;
    public ReleaseGate(boolean maintenance) { allowed = !maintenance; }
    public boolean allowsWriters() { return allowed; }
    public void open() { allowed = true; }
    public void close() { allowed = false; }
}
