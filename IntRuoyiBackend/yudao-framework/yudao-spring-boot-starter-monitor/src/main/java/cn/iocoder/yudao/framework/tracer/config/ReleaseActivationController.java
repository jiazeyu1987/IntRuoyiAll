package cn.iocoder.yudao.framework.tracer.config;

import cn.iocoder.yudao.framework.common.release.ReleaseActivationFiles;
import cn.iocoder.yudao.framework.common.release.ReleaseGate;
import cn.iocoder.yudao.framework.common.release.ReleaseWriter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.metrics.buffering.BufferingApplicationStartup;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.util.ClassUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** A process-bound local activation channel. No HTTP write operation is exposed. */
public class ReleaseActivationController implements ApplicationListener<ApplicationReadyEvent>, DisposableBean {
    static final List<String> CONSUMER_TYPES = List.of(
            "org.springframework.data.redis.listener.RedisMessageListenerContainer",
            "org.springframework.data.redis.stream.StreamMessageListenerContainer",
            "org.apache.rocketmq.spring.support.DefaultRocketMQListenerContainer",
            "org.springframework.kafka.config.KafkaListenerEndpointRegistry",
            "org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry");
    private final ConfigurableApplicationContext context;
    private final ReleaseGate gate;
    private final boolean bootMaintenance;
    private final String instanceId = UUID.randomUUID().toString();
    private final Path directory;
    private final ObjectMapper mapper = new ObjectMapper();
    private volatile boolean ready;
    private volatile String state;
    private volatile String failure;
    private volatile List<Map<String, Object>> startupSteps = List.of();
    private ScheduledExecutorService watcher;
    private volatile CheckpointControl checkpoint;
    private List<Handle> writers = List.of();

    public ReleaseActivationController(ConfigurableApplicationContext context, ReleaseGate gate) {
        this.context = context;
        this.gate = gate;
        bootMaintenance = context.getEnvironment().getProperty("intruoyi.release.maintenance", Boolean.class, false);
        state = bootMaintenance ? "closed" : "enabled";
        directory = Path.of(context.getEnvironment().getProperty("intruoyi.release.control-directory", ReleaseActivationFiles.DIRECTORY));
    }

    @Override public void onApplicationEvent(ApplicationReadyEvent event) {
        if (event.getApplicationContext() != context) return;
        captureStartupSteps();
        if (bootMaintenance) {
            writers = discoverWriters();
            for (Handle writer : writers) {
                if (writer.running()) throw new IllegalStateException("Maintenance writer unexpectedly running: " + writer.name);
            }
            watcher = Executors.newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(task, "release-activation-control");
                thread.setDaemon(true);
                return thread;
            });
        }
        ready = true;
        if (watcher != null) {
            if ("test58".equals(context.getEnvironment().getProperty("intruoyi.release.checkpoint-target"))) {
                try {
                    Path info = Path.of(context.getEnvironment().getProperty("intruoyi.release.info-path",
                            "/yudao-server/release-info.json"));
                    if (ReleaseActivationFiles.enabled(directory, info)) {
                        activate(packagedTag(), instanceId);
                        return;
                    }
                } catch (Exception error) {
                    throw new IllegalStateException("Unable to resume TEST checkpoint controls", error);
                }
            }
            watcher.scheduleWithFixedDelay(this::readRequest, 0, 500, TimeUnit.MILLISECONDS);
        }
    }

    private void readRequest() {
        Path request = directory.resolve("activate-" + instanceId + ".json");
        if (!Files.exists(request) || !"closed".equals(state)) return;
        try {
            if (Files.isSymbolicLink(request) || !Files.isRegularFile(request) || Files.size(request) > 4096) {
                throw new IllegalStateException("Unsafe release activation request");
            }
            JsonNode value = mapper.readTree(Files.readString(request));
            activate(value.path("releaseTag").asText(), value.path("instanceId").asText());
        } catch (Exception error) {
            // An invalid request is terminal for this process; the executor observes failed, never success.
            if (failure == null) failure = error.getClass().getSimpleName();
            state = "failed";
            if (watcher != null) watcher.shutdown();
        }
    }

    synchronized void activate(String releaseTag, String requestInstance) throws Exception {
        if (!ready || !instanceId.equals(requestInstance) || !releaseTag.equals(packagedTag())) {
            throw new IllegalStateException("Activation process/release identity differs or startup is incomplete");
        }
        if ("enabled".equals(state)) return;
        if (!"closed".equals(state)) throw new IllegalStateException("Failed activation requires a new process");
        state = "opening";
        try {
            gate.open();
            for (Handle writer : writers) writer.start();
            for (Handle writer : writers) writer.verify();
            Files.createDirectories(directory);
            Path temporary = directory.resolve("business-enabled-" + instanceId + ".tmp");
            Files.writeString(temporary, mapper.writeValueAsString(Map.of("protocol", ReleaseActivationFiles.PROTOCOL,
                    "releaseTag", releaseTag, "state", "enabled", "instanceId", instanceId)));
            Files.move(temporary, directory.resolve(ReleaseActivationFiles.ENABLED), StandardCopyOption.ATOMIC_MOVE);
            state = "enabled";
            if ("test58".equals(context.getEnvironment().getProperty("intruoyi.release.checkpoint-target"))) {
                var control = new CheckpointControl(context.getBean(
                        cn.iocoder.yudao.framework.common.release.CheckpointGate.class), directory, instanceId, releaseTag);
                watcher.scheduleWithFixedDelay(control::poll, 0, 100, TimeUnit.MILLISECONDS);
                checkpoint = control;
            } else if (watcher != null) {
                watcher.shutdown();
            }
        } catch (Exception error) {
            gate.close();
            List<Handle> reverse = new ArrayList<>(writers);
            Collections.reverse(reverse);
            for (Handle writer : reverse) {
                try { writer.stop(); } catch (Exception stopFailure) { error.addSuppressed(stopFailure); }
            }
            failure = error.getClass().getSimpleName() + (error.getSuppressed().length == 0 ? "" : ":writer-stop-failed");
            state = "failed";
            if (watcher != null) watcher.shutdown();
            throw error;
        }
    }

    public boolean maintenance() { return !"enabled".equals(state); }
    public Map<String, Object> evidence() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocol", ReleaseActivationFiles.PROTOCOL);
        result.put("startupReady", ready);
        result.put("activationState", state);
        result.put("instanceId", instanceId);
        if (checkpoint != null) result.put("checkpoint", checkpoint.evidence());
        result.put("startupSteps", startupSteps);
        if (failure != null) result.put("activationError", failure);
        return result;
    }

    private String packagedTag() throws Exception {
        Path info = Path.of(context.getEnvironment().getProperty("intruoyi.release.info-path", "/yudao-server/release-info.json"));
        String tag = mapper.readTree(Files.readString(info)).path("releaseTag").asText();
        if (!tag.matches("\\d{4}(-\\d{2}){5}")) throw new IllegalStateException("Invalid packaged release identity");
        return tag;
    }

    private List<Handle> discoverWriters() {
        List<Handle> result = new ArrayList<>();
        context.getBeansOfType(ReleaseWriter.class).forEach((name, writer) -> result.add(new Handle(name, writer, null, null, null)));
        for (String type : CONSUMER_TYPES) {
            beans(context, type).forEach((name, writer) -> result.add(new Handle(name, writer, "start", "stop", "isRunning")));
        }
        beans(context, "org.quartz.Scheduler").forEach((name, writer) ->
                result.add(new Handle(name, writer, "start", "standby", "isInStandbyMode")));
        result.sort(Comparator.comparing(handle -> handle.name));
        return result;
    }

    static Map<String, ?> beans(ConfigurableApplicationContext context, String type) {
        if (!ClassUtils.isPresent(type, context.getClassLoader())) return Map.of();
        try { return context.getBeansOfType(ClassUtils.forName(type, context.getClassLoader())); }
        catch (ClassNotFoundException error) { throw new IllegalStateException("Cannot inspect release writer type", error); }
    }

    private void captureStartupSteps() {
        if (!(context.getApplicationStartup() instanceof BufferingApplicationStartup startup)) return;
        startupSteps = startup.getBufferedTimeline().getEvents().stream()
                .sorted(Comparator.comparing((org.springframework.boot.context.metrics.buffering.StartupTimeline.TimelineEvent e) -> e.getDuration()).reversed())
                .limit(25).map(event -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("step", event.getStartupStep().getName());
                    value.put("inclusiveMillis", event.getDuration().toMillis());
                    for (var tag : event.getStartupStep().getTags()) {
                        if ("beanName".equals(tag.getKey()) || "beanType".equals(tag.getKey())) value.put(tag.getKey(), tag.getValue());
                    }
                    return value;
                }).toList();
    }

    @Override public void destroy() {
        if (watcher != null) watcher.shutdownNow();
        if (checkpoint != null) checkpoint.close();
    }

    private static final class Handle {
        private final String name;
        private final Object target;
        private final String start;
        private final String stop;
        private final String running;
        private Handle(String name, Object target, String start, String stop, String running) {
            this.name = name; this.target = target; this.start = start; this.stop = stop; this.running = running;
        }
        private Object call(String method) {
            try { return target.getClass().getMethod(method).invoke(target); }
            catch (ReflectiveOperationException error) { throw new IllegalStateException("Release writer operation failed: " + name, error); }
        }
        private void start() { if (target instanceof ReleaseWriter writer) writer.start(); else call(start); }
        private void stop() { if (target instanceof ReleaseWriter writer) writer.stop(); else call(stop); }
        private boolean running() {
            if (target instanceof ReleaseWriter writer) return writer.isRunning();
            boolean value = Boolean.TRUE.equals(call(running));
            return "isInStandbyMode".equals(running) ? !value : value;
        }
        private void verify() {
            if (target instanceof ReleaseWriter writer) writer.verifyActive();
            else if (!running()) throw new IllegalStateException("Release writer did not start: " + name);
        }
    }
}
