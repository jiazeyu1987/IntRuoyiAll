package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;

@Schema(description = "管理后台 - eDHR 不合格评审创建 Request VO")
@Data
public class MesProEdhrNonconformanceReviewCreateReqVO {

    @jakarta.validation.constraints.NotNull(message = "请选择QA评审责任人")
    @jakarta.validation.constraints.Positive(message = "QA评审责任人编号必须为正数")
    @Schema(description = "发起人明确选择的QA评审责任人", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long qaReviewerUserId;

    @Schema(description = "活跃订单ID；填写后由服务端统一记录为 ACTIVE_ORDER 来源")
    private Long activeOrderId;

    @Schema(description = "兼容旧入口的来源类型：PQC_SUBMISSION/PQC_RELEASE")
    private String sourceType;

    @Schema(description = "来源记录ID")
    private Long sourceId;

    @Schema(description = "eDHR 批次执行ID；PQC生产放行申请尚未建批时可为空")
    private Long batchExecutionId;

    @Schema(description = "不合格原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "不合格原因不能为空")
    private String nonconformanceReason;

    @NotBlank(message = "电子签名凭据不能为空")
    @Schema(description = "发起人电子签名凭据", requiredMode = Schema.RequiredMode.REQUIRED)
    private String signaturePassword;

    @Schema(description = "备注")
    private String remark;
}
