package cn.iocoder.yudao.module.mes.controller.admin.pro.schedule.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - MES 取消夜班任务 Request VO")
@Data
public class MesProAutoScheduleCancelNightShiftReqVO {

    @Schema(description = "排产任务编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "排产任务编号不能为空")
    private Long taskId;

    @Schema(description = "取消原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "取消原因不能为空")
    private String reason;
}
