package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/** 补录草稿只保存对象及原因，正式提交时再选择审批人并签署。 */
@Data
public class EdhrSupplementDraftReqVO {

    @NotNull @Positive
    private Long batchExecutionId;

    @NotNull @Positive
    private Long executionId;

    @NotBlank(message = "原因分类不能为空")
    private String reasonCategory;

    @NotBlank(message = "原因说明不能为空")
    private String reasonText;

    private String comment;

    public EdhrRecordChangeRequestReqVO toRequest() {
        return new EdhrRecordChangeRequestReqVO().setBatchExecutionId(batchExecutionId).setExecutionId(executionId)
                .setReasonCategory(reasonCategory).setReasonText(reasonText).setComment(comment);
    }
}
