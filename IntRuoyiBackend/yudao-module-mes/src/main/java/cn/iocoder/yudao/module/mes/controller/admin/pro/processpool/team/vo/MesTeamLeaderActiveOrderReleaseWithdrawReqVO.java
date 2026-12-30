package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MesTeamLeaderActiveOrderReleaseWithdrawReqVO(
        @NotNull @Positive Long activeOrderId,
        @NotNull @Positive Long applicationId,
        @NotNull @Positive Integer expectedVersion,
        @NotBlank @Size(max = 200) String reason) {
}
