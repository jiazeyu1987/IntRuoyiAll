package cn.iocoder.yudao.framework.quartz.config;

import cn.iocoder.yudao.framework.common.release.ReleaseWriter;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextException;
import org.springframework.context.event.ApplicationContextEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.ScheduledTask;
import java.util.Set;

/** Discovers @Scheduled methods normally, but registers none until candidate activation. */
public class ReleaseScheduledProcessor extends ScheduledAnnotationBeanPostProcessor implements ReleaseWriter {
    private ApplicationContext context;
    private boolean active;
    private boolean stopped;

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
