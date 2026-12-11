package cn.iocoder.yudao.framework.common.release;

/** Background writers whose lifetime is controlled by the release opening gate. */
public interface ReleaseWriter {
    void start();
    void stop();
    boolean isRunning();
    default void verifyActive() {
        if (!isRunning()) throw new IllegalStateException("Release writer did not activate: " + getClass().getName());
    }
}
