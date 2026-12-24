package cn.iocoder.yudao.framework.common.release;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class CheckpointGateTest {
    @Test void drainAndResume() throws Exception {
        var gate = new CheckpointGate();
        var owner = gate.enter();
        var first = gate.begin(Duration.ofSeconds(2));
        assertFalse(first.drained());
        try (var nested = gate.enter()) {
            assertFalse(first.drained());
        }
        var pending = CompletableFuture.runAsync(() -> {
            try (var scope = gate.enter()) {
                assertTrue(gate.open());
            }
        });
        assertThrows(TimeoutException.class, () -> pending.get(60, TimeUnit.MILLISECONDS));
        owner.close();
        assertTrue(first.drained());
        assertThrows(IllegalStateException.class, () -> gate.begin(Duration.ofSeconds(1)));
        first.close();
        pending.get(1, TimeUnit.SECONDS);
        try (var next = gate.begin(Duration.ofSeconds(1))) {
            first.close();
            assertTrue(next.drained());
            assertFalse(gate.open());
        }
        assertTrue(gate.open());
    }

    @Test void controllerLossOpensWithoutSupervisor() throws Exception {
        var gate = new CheckpointGate();
        var lease = gate.begin(Duration.ofMillis(250));
        assertTrue(lease.drained());
        long start = System.nanoTime();
        try (var scope = gate.enter()) {
            assertTrue(gate.open());
            assertFalse(lease.drained());
        }
        assertTrue(System.nanoTime() - start >= TimeUnit.MILLISECONDS.toNanos(150));
        assertThrows(IllegalArgumentException.class, () -> gate.begin(Duration.ofSeconds(31)));
        assertThrows(IllegalArgumentException.class, () -> gate.begin(Duration.ZERO));
    }
}
