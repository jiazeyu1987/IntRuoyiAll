package cn.iocoder.yudao.module.bpm.service.task;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.flowable.task.api.TaskInfo;
import org.springframework.stereotype.Component;
import java.util.Objects;
import java.util.Set;

/** Narrow read grant for the user's own native DCC workflow task. */
@Component("bpmDccTaskReadAccess")
public class BpmDccTaskReadAccess {
    @Resource private BpmProcessInstanceService processes;
    @Resource private BpmTaskService tasks;

    public boolean canRead(Long actor, String processId, String taskId) {
        if (actor == null || processId == null || TenantContextHolder.isIgnore()) return false;
        var process = processes.getHistoricProcessInstance(processId);
        String tenant = String.valueOf(TenantContextHolder.getRequiredTenantId());
        if (process == null || !Objects.equals(processId, process.getId())
                || !Objects.equals(tenant, process.getTenantId())
                || !Set.of("dcc-controlled-file-upload", "dcc-controlled-file-revision", "dcc-controlled-file-obsolete")
                    .contains(process.getProcessDefinitionKey())) return false;
        if (taskId != null && !taskId.isBlank()) {
            var running = tasks.getTask(taskId);
            if (running != null) return Objects.equals(taskId, running.getId()) && !running.isSuspended() && matches(running, actor, processId, tenant, process.getProcessDefinitionId());
            var historic = tasks.getHistoricTask(taskId);
            return historic != null && Objects.equals(taskId, historic.getId()) && historic.getEndTime() != null
                    && matches(historic, actor, processId, tenant, process.getProcessDefinitionId());
        }
        var running = tasks.getRunningTaskListByProcessInstanceId(processId, null, null);
        if (running != null && running.stream().anyMatch(t -> t != null && !t.isSuspended()
                && matches(t, actor, processId, tenant, process.getProcessDefinitionId()))) return true;
        var historic = tasks.getTaskListByProcessInstanceId(processId, true);
        return historic != null && historic.stream().anyMatch(t -> t != null && t.getEndTime() != null
                && matches(t, actor, processId, tenant, process.getProcessDefinitionId()));
    }
    private boolean matches(TaskInfo task, Long actor, String process, String tenant, String definition) {
        return task.getId() != null && Objects.equals(task.getAssignee(), actor.toString())
                && Objects.equals(task.getTenantId(), tenant) && Objects.equals(task.getProcessInstanceId(), process)
                && Objects.equals(task.getProcessDefinitionId(), definition);
    }
}
