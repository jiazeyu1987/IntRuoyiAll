package cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo;

import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;

public record MesCraftRegroupReqVO(
        @NotBlank @Pattern(regexp = "MERGE|SPLIT") String mode,
        @NotEmpty List<@NotNull @Positive Long> sourceIds,
        @NotEmpty List<@NotNull @Positive Long> targetIds,
        @NotNull Map<String, @NotNull @Positive Long> assignments,
        @NotBlank @Size(max = 512) String reason,
        @NotNull java.util.UUID requestId,
        String impactToken) {}
