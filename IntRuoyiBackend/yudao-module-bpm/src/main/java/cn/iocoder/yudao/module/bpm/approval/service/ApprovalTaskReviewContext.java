package cn.iocoder.yudao.module.bpm.approval.service;

import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskReviewResult;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import org.flowable.task.api.DelegationState;
import org.flowable.task.api.Task;

import java.util.Objects;

import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.TASK_DELEGATION_ROUND;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
public class ApprovalTaskReviewContext {

    private Long loginUserId;

    private ApprovalModuleCode moduleCode;

    private String sourceTaskType;

    private String sourceTaskId;

    private String businessKey;

    private String processInstanceId;

    private ApprovalTaskReviewResult result;

    private String reason;

    @lombok.ToString.Exclude
    private String signaturePassword;

    private String signatureImageFileUrl;

    private String signatureSubjectId;

    private String signatureEvidenceHash;

    private boolean globalView;

    private String delegationRound;
    private Handwriting handwriting;

    public record Handwriting(Long fileId, String sha256) {}

    public void bindDelegationRound(Task task) {
        String current = null;
        if (DelegationState.PENDING.equals(task.getDelegationState())) {
            Object value = task.getTaskLocalVariables().get(TASK_DELEGATION_ROUND);
            if (!(value instanceof String round) || round.isBlank()) {
                throw new IllegalStateException("委派任务缺少本轮签名标识");
            }
            current = round;
        }
        if (signatureSubjectId != null && !Objects.equals(current, delegationRound)) {
            throw new IllegalStateException("任务委派轮次已变化，请刷新待办");
        }
        delegationRound = current;
    }

    public static ApprovalTaskReviewContext of(Long loginUserId, ApprovalModuleCode moduleCode,
                                               String sourceTaskType, String sourceTaskId,
                                               String businessKey, String processInstanceId,
                                               ApprovalTaskReviewResult result, String reason,
                                               String signaturePassword, boolean globalView) {
        return new ApprovalTaskReviewContext()
                .setLoginUserId(loginUserId)
                .setModuleCode(moduleCode)
                .setSourceTaskType(sourceTaskType)
                .setSourceTaskId(sourceTaskId)
                .setBusinessKey(businessKey)
                .setProcessInstanceId(processInstanceId)
                .setResult(result)
                .setReason(reason)
                .setSignaturePassword(signaturePassword)
                .setGlobalView(globalView);
    }
}
