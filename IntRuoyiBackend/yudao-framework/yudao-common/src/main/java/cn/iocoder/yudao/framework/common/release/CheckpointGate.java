package cn.iocoder.yudao.framework.common.release;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Reentrant admission for a complete unit of work. Never stop or discard scheduled jobs. */
public final class CheckpointGate {
    private final ThreadLocal<Integer> depth = new ThreadLocal<>();
    private int active;
    private Lease lease;

    public synchronized Scope enter() {
        var nesting = depth.get();
        if (nesting == null) {
            while (!open()) {
                long left = lease.deadline - System.nanoTime();
                if (left > 0) {
                    try {
                        TimeUnit.NANOSECONDS.timedWait(this, left);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Checkpoint wait interrupted", interrupted);
                    }
                }
            }
            active++;
            depth.set(1);
        } else {
            depth.set(nesting + 1);
        }
        return new Scope();
    }

    public synchronized Lease begin(Duration duration) {
        if (duration.isZero() || duration.isNegative() || duration.compareTo(Duration.ofSeconds(30)) > 0) {
            throw new IllegalArgumentException("Invalid checkpoint duration");
        }
        if (!open()) throw new IllegalStateException("Checkpoint already in progress");
        lease = new Lease(System.nanoTime() + duration.toNanos());
        return lease;
    }

    public synchronized boolean open() {
        if (lease != null && System.nanoTime() - lease.deadline >= 0) lease.close();
        return lease == null;
    }

    public final class Scope implements AutoCloseable {
        private final Thread owner = Thread.currentThread();
        private boolean closed;
        private Scope() {}
        @Override public void close() {
            synchronized (CheckpointGate.this) {
                if (owner != Thread.currentThread()) throw new IllegalStateException("Mismatched scope owner");
                if (closed) return;
                closed = true;
                int remaining = depth.get() - 1;
                if (remaining > 0) {
                    depth.set(remaining);
                } else {
                    depth.remove();
                    active--;
                }
            }
        }
    }

    public final class Lease implements AutoCloseable {
        private final long deadline;
        private Lease(long deadline) { this.deadline = deadline; }
        public boolean drained() {
            synchronized (CheckpointGate.this) {
                return !open() && lease == this && active == 0;
            }
        }
        @Override public void close() {
            synchronized (CheckpointGate.this) {
                if (lease == this) {
                    lease = null;
                    CheckpointGate.this.notifyAll();
                }
            }
        }
    }
}
