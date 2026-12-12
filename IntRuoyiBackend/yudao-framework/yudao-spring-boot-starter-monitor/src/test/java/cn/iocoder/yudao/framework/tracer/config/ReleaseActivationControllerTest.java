package cn.iocoder.yudao.framework.tracer.config;

import cn.iocoder.yudao.framework.common.release.ReleaseActivationFiles;
import cn.iocoder.yudao.framework.common.release.ReleaseWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import static org.assertj.core.api.Assertions.*;

class ReleaseActivationControllerTest {
    private static final String TAG = "2026-12-11-01-02-03";
    @TempDir Path directory;

    private ApplicationContextRunner runner() throws Exception {
        Path info = directory.resolve("release-info.json");
        Files.writeString(info, "{\"releaseTag\":\"" + TAG + "\"}");
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(ReleaseRuntimeAutoConfiguration.class))
                .withPropertyValues("intruoyi.release.maintenance=true", "intruoyi.release.control-directory=" + directory,
                        "intruoyi.release.info-path=" + info);
    }

    @Test void onlyReadyMatchingProcessCanActivateAndRepeatedRequestDoesNotStartTwice() throws Exception {
        Probe writer = new Probe();
        runner().withBean("writer", ReleaseWriter.class, () -> writer).run(context -> {
            ReleaseActivationController controller = context.getBean(ReleaseActivationController.class);
            String instance = (String) controller.evidence().get("instanceId");
            assertThatThrownBy(() -> controller.activate(TAG, instance)).hasMessageContaining("incomplete");
            controller.onApplicationEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
                    context.getSourceApplicationContext(), Duration.ofSeconds(1)));
            assertThat(writer.starts).isZero();
            assertThat(controller.evidence().get("startupReady")).isEqualTo(true);
            assertThatThrownBy(() -> controller.activate("2026-12-11-00-00-00", instance)).hasMessageContaining("identity");
            assertThatThrownBy(() -> controller.activate(TAG, "other-process")).hasMessageContaining("identity");
            controller.activate(TAG, instance);
            controller.activate(TAG, instance);
            assertThat(writer.starts).isEqualTo(1);
            assertThat(controller.maintenance()).isFalse();
            assertThat(ReleaseActivationFiles.enabled(directory, directory.resolve("release-info.json"))).isTrue();
        });
    }

    @Test void partialActivationStopsWritersLeavesNoDurableOpeningAndCannotRetryInPlace() throws Exception {
        Probe first = new Probe();
        Probe broken = new Probe() { @Override public void start() { super.start(); throw new IllegalStateException("test failure"); } };
        runner().withBean("aFirst", ReleaseWriter.class, () -> first)
                .withBean("zBroken", ReleaseWriter.class, () -> broken).run(context -> {
            ReleaseActivationController controller = context.getBean(ReleaseActivationController.class);
            controller.onApplicationEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
                    context.getSourceApplicationContext(), Duration.ofSeconds(1)));
            String instance = (String) controller.evidence().get("instanceId");
            assertThatThrownBy(() -> controller.activate(TAG, instance)).hasMessage("test failure");
            assertThat(first.running).isFalse();
            assertThat(broken.running).isFalse();
            assertThat(controller.evidence().get("activationState")).isEqualTo("failed");
            assertThat(directory.resolve(ReleaseActivationFiles.ENABLED)).doesNotExist();
            assertThatThrownBy(() -> controller.activate(TAG, instance)).hasMessageContaining("new process");
        });
    }

    @Test void markerFromAnotherPackageNeverReopensAfterRestart() throws Exception {
        Files.writeString(directory.resolve(ReleaseActivationFiles.ENABLED),
                "{\"protocol\":\"" + ReleaseActivationFiles.PROTOCOL + "\",\"state\":\"enabled\",\"releaseTag\":\"2026-12-10-00-00-00\"}");
        Files.writeString(directory.resolve("release-info.json"), "{\"releaseTag\":\"" + TAG + "\"}");
        assertThatThrownBy(() -> ReleaseActivationFiles.enabled(directory, directory.resolve("release-info.json")))
                .hasMessageContaining("identity differs");
    }

    @Test void localRequestFileActivatesOnlyItsReadyProcess() throws Exception {
        Probe writer = new Probe();
        runner().withBean("writer", ReleaseWriter.class, () -> writer).run(context -> {
            ReleaseActivationController controller = context.getBean(ReleaseActivationController.class);
            controller.onApplicationEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
                    context.getSourceApplicationContext(), Duration.ofSeconds(1)));
            String instance = (String) controller.evidence().get("instanceId");
            Files.writeString(directory.resolve("activate-stale-process.json"), "{}");
            assertThat(writer.starts).isZero();
            Files.writeString(directory.resolve("activate-" + instance + ".json"),
                    "{\"releaseTag\":\"" + TAG + "\",\"instanceId\":\"" + instance + "\"}");
            long deadline = System.nanoTime() + Duration.ofSeconds(4).toNanos();
            while (controller.maintenance() && System.nanoTime() < deadline) Thread.sleep(20);
            assertThat(controller.maintenance()).isFalse();
            assertThat(writer.starts).isEqualTo(1);
            assertThat(ReleaseActivationFiles.enabled(directory, directory.resolve("release-info.json"))).isTrue();
        });
    }

    @Test void startupEvidenceReportsBeanTimingWithoutArbitraryTagValues() throws Exception {
        var startup = new org.springframework.boot.context.metrics.buffering.BufferingApplicationStartup(64);
        var step = startup.start("spring.beans.instantiate").tag("beanName", "measuredBean").tag("privateValue", "do-not-export");
        step.end();
        runner().withInitializer(context -> context.setApplicationStartup(startup)).run(context -> {
            var controller = context.getBean(ReleaseActivationController.class);
            controller.onApplicationEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
                    context.getSourceApplicationContext(), Duration.ofSeconds(1)));
            assertThat(controller.evidence().get("startupSteps").toString()).contains("measuredBean", "inclusiveMillis")
                    .doesNotContain("privateValue", "do-not-export");
        });
    }

    public static class Probe implements ReleaseWriter {
        int starts;
        boolean running;
        @Override public void start() { starts++; running = true; }
        @Override public void stop() { running = false; }
        @Override public boolean isRunning() { return running; }
    }

    @Test void realConsumerLifecycleTypeCannotAutostartThroughSpringOrExplicitStartupCall() throws Exception {
        runner().withBean("consumer", ConsumerProbe.class, ConsumerProbe::new).run(context -> {
            ConsumerProbe consumer = context.getBean(ConsumerProbe.class);
            consumer.start();
            assertThat(consumer.isRunning()).isFalse();
            assertThat(consumer.isAutoStartup()).isFalse();
            ReleaseActivationController controller = context.getBean(ReleaseActivationController.class);
            controller.onApplicationEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
                    context.getSourceApplicationContext(), Duration.ofSeconds(1)));
            controller.activate(TAG, (String) controller.evidence().get("instanceId"));
            assertThat(consumer.isRunning()).isTrue();
            assertThat(consumer.starts()).isEqualTo(1);
        });
    }

    public static class ConsumerProbe extends org.springframework.data.redis.listener.RedisMessageListenerContainer {
        private boolean active;
        private int starts;
        @Override public void afterPropertiesSet() { }
        @Override public void start() { starts++; active = true; }
        @Override public void stop() { active = false; }
        @Override public boolean isRunning() { return active; }
        public int starts() { return starts; }
    }

    @Test void realStreamContainerRetainsItsSubscriptionsAndCanBeStartedAfterReadiness() throws Exception {
        var factoryType = org.springframework.data.redis.connection.RedisConnectionFactory.class;
        var connectionFactory = (org.springframework.data.redis.connection.RedisConnectionFactory)
                java.lang.reflect.Proxy.newProxyInstance(factoryType.getClassLoader(), new Class<?>[]{factoryType},
                        (proxy, method, args) -> { throw new UnsupportedOperationException("This lifecycle-only test must not perform Redis I/O"); });
        runner().withBean("stream", org.springframework.data.redis.stream.StreamMessageListenerContainer.class,
                () -> org.springframework.data.redis.stream.StreamMessageListenerContainer.create(connectionFactory)).run(context -> {
            var container = context.getBean(org.springframework.data.redis.stream.StreamMessageListenerContainer.class);
            container.start();
            assertThat(container.isRunning()).isFalse();
            ReleaseActivationController controller = context.getBean(ReleaseActivationController.class);
            controller.onApplicationEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
                    context.getSourceApplicationContext(), Duration.ofSeconds(1)));
            controller.activate(TAG, (String) controller.evidence().get("instanceId"));
            assertThat(container.isRunning()).isTrue();
        });
    }
}
