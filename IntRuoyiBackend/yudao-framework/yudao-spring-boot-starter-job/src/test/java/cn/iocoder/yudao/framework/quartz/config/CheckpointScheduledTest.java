package cn.iocoder.yudao.framework.quartz.config;

import cn.iocoder.yudao.framework.common.release.CheckpointGate;
import java.time.Duration;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CheckpointScheduledTest {
    private final CountDownLatch done = new CountDownLatch(1);
    public void tick() { done.countDown(); }

    @Test void waitingTaskRunsExactlyAfterRelease() throws Exception {
        var gate = new CheckpointGate();
        var processor = new ReleaseScheduledProcessor();
        processor.setCheckpointGate(gate);
        var task = processor.createRunnable(this, getClass().getMethod("tick"), null);
        CompletableFuture<Void> run;
        try (var lease = gate.begin(Duration.ofSeconds(3))) {
            run = CompletableFuture.runAsync(task);
            assertFalse(done.await(100, TimeUnit.MILLISECONDS));
            assertTrue(lease.drained());
        }
        run.get(1, TimeUnit.SECONDS);
        assertEquals(0, done.getCount());
    }
}
