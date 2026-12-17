package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import cn.iocoder.yudao.module.infra.framework.runtimecontrol.config.RuntimeControlProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Atomic file-backed store for the Spug-only intent and status projection. */
@Component
public class SpugTestReleaseStore {

    private final RuntimeControlProperties properties;
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    public SpugTestReleaseStore(RuntimeControlProperties properties) {
        this.properties = properties;
    }

    public synchronized SpugTestReleaseRecord create(String requestedBy, String reason,
                                                     String sourceSelectionId, String sourceCommit,
                                                     String executorIdentitySchemaVersion) {
        SpugTestReleaseRecord record = new SpugTestReleaseRecord();
        Instant now = Instant.now();
        record.setWorkflowId(UUID.randomUUID().toString());
        record.setState(SpugTestReleaseRecord.State.BUILD_SUBMITTING);
        record.setVersion(0);
        record.setRequestedBy(requestedBy);
        record.setReason(reason);
        record.setSourceSelectionId(sourceSelectionId);
        record.setSourceCommit(sourceCommit.toLowerCase());
        record.setExecutorContractVersion(executorIdentitySchemaVersion);
        record.setBuildRequestId(UUID.randomUUID().toString());
        record.setBuildRequestCreatedAt(now);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        write(record);
        return record;
    }

    public synchronized List<SpugTestReleaseRecord> list() {
        try {
            if (!Files.isDirectory(directory())) return List.of();
            try (var paths = Files.list(directory())) {
                return paths.filter(path -> path.getFileName().toString().endsWith(".json"))
                        .sorted(Comparator.comparingLong(this::modifiedAt).reversed())
                        .map(path -> read(path))
                        .toList();
            }
        } catch (IOException ex) {
            throw new StoreException("SPUG_TEST_RELEASE_STORE_READ_FAILED", ex);
        }
    }

    public synchronized Optional<SpugTestReleaseRecord> find(String workflowId) {
        if (workflowId == null || !workflowId.matches("[0-9a-fA-F-]{36}")) return Optional.empty();
        Path path = recordPath(workflowId);
        return Files.isRegularFile(path) ? Optional.of(read(path)) : Optional.empty();
    }

    public synchronized SpugTestReleaseRecord require(String workflowId) {
        return find(workflowId).orElseThrow(() -> new IllegalArgumentException("SPUG_TEST_RELEASE_NOT_FOUND"));
    }

    public synchronized boolean hasActive() {
        return list().stream().anyMatch(record -> !record.getState().terminal());
    }

    public synchronized void assertNoActive() {
        if (hasActive()) throw new IllegalStateException("SPUG_TEST_RELEASE_ALREADY_ACTIVE");
    }

    public synchronized SpugTestReleaseRecord update(String workflowId, long expectedVersion,
                                                      java.util.function.Consumer<SpugTestReleaseRecord> mutation) {
        SpugTestReleaseRecord current = require(workflowId);
        if (current.getVersion() != expectedVersion) throw new StoreConflictException();
        SpugTestReleaseRecord next = copy(current);
        mutation.accept(next);
        next.setVersion(current.getVersion() + 1);
        next.setUpdatedAt(Instant.now());
        write(next);
        return next;
    }

    private long modifiedAt(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); }
        catch (IOException ex) { throw new StoreException("SPUG_TEST_RELEASE_STORE_READ_FAILED", ex); }
    }

    private SpugTestReleaseRecord read(Path path) {
        try { return mapper.readValue(path.toFile(), SpugTestReleaseRecord.class); }
        catch (IOException ex) { throw new StoreException("SPUG_TEST_RELEASE_STORE_READ_FAILED", ex); }
    }

    private void write(SpugTestReleaseRecord record) {
        Path path = recordPath(record.getWorkflowId());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(directory());
            mapper.writeValue(temp.toFile(), record);
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                throw new StoreException("SPUG_TEST_RELEASE_ATOMIC_REPLACE_UNAVAILABLE", ex);
            }
        } catch (IOException ex) {
            throw new StoreException("SPUG_TEST_RELEASE_STORE_WRITE_FAILED", ex);
        }
    }

    private static SpugTestReleaseRecord copy(SpugTestReleaseRecord source) {
        try {
            return new ObjectMapper().registerModule(new JavaTimeModule())
                    .readValue(new ObjectMapper().registerModule(new JavaTimeModule()).writeValueAsBytes(source),
                            SpugTestReleaseRecord.class);
        } catch (IOException ex) {
            throw new StoreException("SPUG_TEST_RELEASE_STORE_COPY_FAILED", ex);
        }
    }

    private Path directory() {
        return Path.of(properties.getStateDir()).normalize().resolve("spug-test-releases");
    }

    private Path recordPath(String id) {
        return directory().resolve(id + ".json");
    }

    public static final class StoreException extends RuntimeException {
        public StoreException(String code, Throwable cause) { super(code, cause); }
    }

    public static final class StoreConflictException extends RuntimeException {
        public StoreConflictException() { super("SPUG_TEST_RELEASE_CAS_CONFLICT"); }
    }
}
