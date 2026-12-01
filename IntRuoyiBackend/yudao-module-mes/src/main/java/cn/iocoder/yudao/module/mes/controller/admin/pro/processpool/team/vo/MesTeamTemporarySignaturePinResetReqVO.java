package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@Schema(description = "管理后台 - 临时工签名 PIN 码重置")
public class MesTeamTemporarySignaturePinResetReqVO {
    @NotNull(message = "生产人员档案编号不能为空")
    private Long employeeProfileId;

    @NotBlank(message = "PIN 码不能为空")
    @Pattern(regexp = "[0-9]{6}", message = "PIN 码必须为六位数字")
    private String signaturePin;
}
