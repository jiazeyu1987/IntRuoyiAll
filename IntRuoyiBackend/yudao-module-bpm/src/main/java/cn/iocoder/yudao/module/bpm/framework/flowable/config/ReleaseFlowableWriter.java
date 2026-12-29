package cn.iocoder.yudao.module.bpm.framework.flowable.config;

import cn.iocoder.yudao.framework.common.release.ReleaseWriter;
import org.flowable.job.service.impl.asyncexecutor.AsyncExecutor;
import org.flowable.spring.SpringProcessEngineConfiguration;
import cn.iocoder.yudao.framework.common.release.CheckpointGate;
import org.flowable.common.engine.impl.interceptor.AbstractCommandInterceptor;
import org.flowable.common.engine.impl.interceptor.Command;
import org.flowable.common.engine.impl.interceptor.CommandConfig;
import org.flowable.common.engine.impl.interceptor.CommandExecutor;

/** Retains the configured normal state while preventing engine startup from acquiring jobs. */
public class ReleaseFlowableWriter implements ReleaseWriter {
    private SpringProcessEngineConfiguration configuration;
    private boolean asyncWanted;
    private boolean historyWanted;
    private CheckpointGate checkpoint;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCheckpointGate(CheckpointGate checkpoint) {
        this.checkpoint = checkpoint;
    }

    public void prepare(SpringProcessEngineConfiguration value) {
        if (checkpoint != null) {
            value.addCustomPreCommandInterceptor(new AbstractCommandInterceptor() {
                @Override
                public <T> T execute(CommandConfig config, Command<T> command, CommandExecutor executor) {
                    try (var scope = checkpoint.enter()) {
                        return next.execute(config, command, executor);
                    }
                }
            });
        }
        configuration = value;
        asyncWanted = value.isAsyncExecutorActivate();
        historyWanted = value.isAsyncHistoryEnabled() && value.isAsyncHistoryExecutorActivate();
        value.setAsyncExecutorActivate(false);
        value.setAsyncHistoryExecutorActivate(false);
    }

    @Override public void start() {
        if (configuration == null) throw new IllegalStateException("Flowable release controls were not prepared");
        if (asyncWanted) requireExecutor(configuration.getAsyncExecutor()).start();
        if (historyWanted) requireExecutor(configuration.getAsyncHistoryExecutor()).start();
        verifyActive();
    }
    @Override public void stop() {
        if (configuration == null) return;
        RuntimeException failure = null;
        try {
            if (configuration.getAsyncHistoryExecutor() != null) configuration.getAsyncHistoryExecutor().shutdown();
        } catch (RuntimeException error) { failure = error; }
        try {
            if (configuration.getAsyncExecutor() != null) configuration.getAsyncExecutor().shutdown();
        } catch (RuntimeException error) {
            if (failure == null) failure = error; else failure.addSuppressed(error);
        }
        if (failure != null) throw failure;
    }
    @Override public boolean isRunning() {
        return configuration != null && (active(configuration.getAsyncExecutor()) || active(configuration.getAsyncHistoryExecutor()));
    }
    @Override public void verifyActive() {
        if (configuration == null || active(configuration.getAsyncExecutor()) != asyncWanted
                || active(configuration.getAsyncHistoryExecutor()) != historyWanted) {
            throw new IllegalStateException("Flowable execution state differs from configured normal state");
        }
    }
    private static boolean active(AsyncExecutor executor) { return executor != null && executor.isActive(); }
    private static AsyncExecutor requireExecutor(AsyncExecutor executor) {
        if (executor == null) throw new IllegalStateException("Configured Flowable executor is missing");
        return executor;
    }
}
