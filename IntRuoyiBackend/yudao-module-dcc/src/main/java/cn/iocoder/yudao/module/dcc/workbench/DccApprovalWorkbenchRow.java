package cn.iocoder.yudao.module.dcc.workbench;
import lombok.Data;
import lombok.EqualsAndHashCode;
import cn.iocoder.yudao.module.system.api.workbench.TaskSummary;
@Data @EqualsAndHashCode(callSuper=true)
public class DccApprovalWorkbenchRow extends TaskSummary {
    private String controlledFileId,processInstanceId,processDefinitionKey;
}
