package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MesWorkOrderAbnormalCloseReqVO {
    @NotNull @Positive private Long activeOrderId;
    @NotNull @Positive private Long abnormalId;
    @NotBlank @Size(min = 64, max = 64) private String expectedVersion;
    @NotBlank @Size(max = 1000) private String closeRemark;
    @NotBlank private String signaturePassword;
}
