package cn.iocoder.yudao.module.dcc.controller.admin.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "Department leader assigns electronic distribution receipt signers")
@Data
public class DccControlledFileDistributionRecipientSignReqVO {

    @Schema(description = "签收人用户编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "签收人不能为空")
    private List<Long> userIds;

    @Schema(description = "指定说明", example = "请确认收到本版本")
    @Size(max = 1000, message = "加签意见不能超过 1000 个字符")
    private String comment;

}
