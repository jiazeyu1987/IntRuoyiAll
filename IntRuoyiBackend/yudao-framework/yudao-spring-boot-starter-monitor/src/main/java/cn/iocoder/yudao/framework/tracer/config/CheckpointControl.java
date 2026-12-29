package cn.iocoder.yudao.framework.tracer.config;

import cn.iocoder.yudao.framework.common.release.CheckpointGate;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/** Process-local control file written atomically by the TEST release executor. */
final class CheckpointControl implements AutoCloseable {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final CheckpointGate gate;
    private final Path file;
    private final String instance;
    private final String tag;
    private Instant lastIssued = Instant.MIN;
    private Request request;
    private CheckpointGate.Lease lease;
    private String failure;

    private record Request(String instanceId, String releaseTag, String job, String issuedAt, String expiresAt) {}

    CheckpointControl(CheckpointGate gate, Path root, String instance, String tag) {
        this.gate = gate;
        this.instance = instance;
        this.tag = tag;
        this.file = root.resolve("checkpoint-" + instance + ".json");
    }

    synchronized void poll() {
        try {
            if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) {
                close();
                failure = null;
                return;
            }
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 2048) {
                throw new IllegalStateException("Invalid intent");
            }
            Request next = JSON.readValue(Files.readAllBytes(file), Request.class);
            Instant issued = Instant.parse(next.issuedAt());
            Instant end = Instant.parse(next.expiresAt());
            Instant now = Instant.now();
            if (!tag.equals(next.releaseTag()) || !instance.equals(next.instanceId())
                    || !next.job().matches("JOB-[a-f0-9]{10}") || issued.isAfter(now)
                    || !end.isAfter(now) || end.isAfter(issued.plusSeconds(30))) {
                throw new IllegalArgumentException("Wrong owner or deadline");
            }
            if (next.equals(request)) {
                if (gate.open()) throw new IllegalStateException("Expired");
                return;
            }
            if (lease != null || !issued.isAfter(lastIssued)) throw new IllegalStateException("Conflicting intent");
            lastIssued = issued;
            lease = gate.begin(Duration.between(now, end));
            request = next;
            failure = null;
        } catch (IOException | RuntimeException error) {
            close();
            failure = error.getClass().getSimpleName();
        }
    }

    synchronized Map<String, Object> evidence() {
        if (failure != null) return Map.of("state", "rejected", "reason", failure);
        if (lease == null) return Map.of("state", "idle");
        boolean drained = lease.drained();
        if (gate.open() || !Instant.now().isBefore(Instant.parse(request.expiresAt()))) {
            return Map.of("state", "expired");
        }
        return Map.of("state", drained ? "drained" : "draining", "job", request.job(),
                "issuedAt", request.issuedAt(), "expiresAt", request.expiresAt());
    }

    @Override public synchronized void close() {
        if (lease != null) lease.close();
        lease = null;
        request = null;
    }
}
