package cn.iocoder.yudao.module.infra.controller.admin.runtimecontrol.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SpugTestReleaseCreateReqVO {
    @NotBlank
    @Size(max = 64)
    private String sourceSelectionId;
    @NotBlank
    @Pattern(regexp = "[0-9a-fA-F]{40}")
    private String expectedSourceCommit;
    @NotBlank
    @Size(max = 500)
    private String reason;
    private boolean impactConfirmed;
}
