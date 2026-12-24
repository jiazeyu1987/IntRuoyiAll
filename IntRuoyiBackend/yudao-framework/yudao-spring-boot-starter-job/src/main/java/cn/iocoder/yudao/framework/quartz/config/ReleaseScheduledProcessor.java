package cn.iocoder.yudao.framework.quartz.config;

import cn.iocoder.yudao.framework.common.release.ReleaseWriter;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextException;
import org.springframework.context.event.ApplicationContextEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.ScheduledTask;
import java.util.Set;
import cn.iocoder.yudao.framework.common.release.CheckpointGate;
import java.lang.reflect.Method;

/** Discovers @Scheduled methods normally, but registers none until candidate activation. */
public class ReleaseScheduledProcessor extends ScheduledAnnotationBeanPostProcessor implements ReleaseWriter {
    private ApplicationContext context;
    private boolean active;
    private boolean stopped;
    private CheckpointGate checkpoint;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCheckpointGate(CheckpointGate checkpoint) {
        this.checkpoint = checkpoint;
    }

    @Override
    protected Runnable createRunnable(Object target, Method method, String qualifier) {
        Runnable task = super.createRunnable(target, method, qualifier);
        if (checkpoint == null) return task;
        return new org.springframework.scheduling.SchedulingAwareRunnable() {
            @Override public String getQualifier() { return qualifier; }
            @Override public void run() {
                try (var scope = checkpoint.enter()) {
                    task.run();
                }
            }
        };
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        super.setApplicationContext(applicationContext);
        context = applicationContext;
    }

    @Override
    public void onApplicationEvent(ApplicationContextEvent event) {
        if (event instanceof ContextRefreshedEvent && !active) return;
        super.onApplicationEvent(event);
    }

    @Override
    public synchronized void start() {
        if (stopped) throw new ApplicationContextException("Failed release scheduling requires a new process");
        if (active) return;
        active = true;
        super.onApplicationEvent(new ContextRefreshedEvent(context));
    }

    @Override
    public synchronized void stop() {
        super.destroy();
        active = false;
        stopped = true;
    }

    @Override
    public synchronized boolean isRunning() { return active; }

    @Override public Set<ScheduledTask> getScheduledTasks() {
        return active ? super.getScheduledTasks() : Set.of();
    }
}
