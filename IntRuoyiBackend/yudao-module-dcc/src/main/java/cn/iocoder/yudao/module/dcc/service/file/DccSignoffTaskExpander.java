package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.FlowableUtils;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class DccSignoffTaskExpander {
    @Resource private RuntimeService runtimeService;
    @Resource private TaskService taskService;

    /** Expand the existing parallel activity, so its completion condition counts every actual signer. */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public List<DccSignoffMembers.Member> expand(Task original, String obligationId, List<AdminUserRespDTO> additional) {
        var execution = runtimeService.createExecutionQuery().executionId(original.getExecutionId()).singleResult();
        if (execution == null || execution.getParentId() == null) throw new IllegalStateException("会签并行执行上下文缺失");
        String root = execution.getParentId();
        String collectionKey = FlowableUtils.formatExecutionCollectionVariable("MATRIX_REVIEW");
        Object raw = runtimeService.getVariable(root, collectionKey);
        if (!(raw instanceof List<?> collection)) throw new IllegalStateException("会签并行人员集合缺失");
        var collectionUsers = new ArrayList<Object>(collection);
        var members = new ArrayList<DccSignoffMembers.Member>();
        for (var user : additional) {
            Object count = runtimeService.getVariable(root, "nrOfInstances");
            if (!(count instanceof Integer size) || size != collectionUsers.size())
                throw new IllegalStateException("会签并行人员集合与任务数量不一致");
            collectionUsers.add(user.getId());
            runtimeService.setVariableLocal(root, collectionKey, new ArrayList<>(collectionUsers));
            var added = runtimeService.addMultiInstanceExecution("MATRIX_REVIEW", original.getProcessInstanceId(),
                    Map.of(BpmnVariableConstants.EXECUTION_VARIABLE_DCC_SIGNOFF_OBLIGATION_ID, obligationId,
                            FlowableUtils.formatExecutionCollectionElementVariable("MATRIX_REVIEW"), user.getId()));
            var task = taskService.createTaskQuery().executionId(added.getId()).includeTaskLocalVariables().singleResult();
            if (task == null || !original.getTenantId().equals(task.getTenantId())
                    || !String.valueOf(user.getId()).equals(task.getAssignee())
                    || !obligationId.equals(task.getTaskLocalVariables().get(BpmnVariableConstants.TASK_VARIABLE_DCC_OBLIGATION_ID)))
                throw new IllegalStateException("实际会签任务生成结果与指派人员不一致");
            members.add(new DccSignoffMembers.Member(user.getId(), name(user), task.getId(), task.getExecutionId()));
        }
        return List.copyOf(members);
    }

    private static String name(AdminUserRespDTO user) {
        return user.getNickname() == null || user.getNickname().isBlank() ? user.getUsername() : user.getNickname();
    }
}
