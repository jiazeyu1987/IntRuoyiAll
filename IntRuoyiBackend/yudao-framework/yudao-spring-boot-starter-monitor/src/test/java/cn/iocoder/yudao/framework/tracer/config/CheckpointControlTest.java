package cn.iocoder.yudao.framework.tracer.config;

import cn.iocoder.yudao.framework.common.release.CheckpointGate;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CheckpointControlTest {
    @TempDir Path root;
    private final String instance = UUID.randomUUID().toString();
    private final String tag = "2026-12-24-16-42-43";
    private final CheckpointGate gate = new CheckpointGate();

    @Test void ownerDrainsAndStaleIntentCannotReacquire() throws Exception {
        var controller = new CheckpointControl(gate, root, instance, tag);
        var file = root.resolve("checkpoint-" + instance + ".json");
        String request = request(instance, Instant.now());
        Files.writeString(file, request);
        var running = gate.enter();
        controller.poll();
        assertFalse(gate.open());
        assertEquals("draining", controller.evidence().get("state"));
        running.close();
        assertEquals("drained", controller.evidence().get("state"));
        Files.delete(file);
        controller.poll();
        assertTrue(gate.open());
        Files.writeString(file, request);
        controller.poll();
        assertTrue(gate.open());
        assertEquals("rejected", controller.evidence().get("state"));
    }

    @Test void expiredOrForeignRequestCannotBlock() throws Exception {
        var controller = new CheckpointControl(gate, root, instance, tag);
        var file = root.resolve("checkpoint-" + instance + ".json");
        for (var request : new String[]{request("wrong", Instant.now()),
                request(instance, Instant.now().minusSeconds(60)), "{}", "garbage"}) {
            Files.writeString(file, request);
            controller.poll();
            assertTrue(gate.open());
            assertEquals("rejected", controller.evidence().get("state"));
        }
    }

    private String request(String owner, Instant issued) {
        return """
                {"instanceId":"%s","releaseTag":"%s","job":"JOB-0123456789",
                "issuedAt":"%s","expiresAt":"%s"}
                """.formatted(owner, tag, issued, issued.plusSeconds(8));
    }
}
