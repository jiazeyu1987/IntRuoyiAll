package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record DccRegistrationCertificateReminderScheduleUpdateReqVO(
        @NotNull Boolean enabled,
        @NotNull @Pattern(regexp = "(?:[01][0-9]|2[0-3]):[0-5][0-9]") String dailyRunTime,
        @NotNull @Positive Integer expectedRowVersion) {
}
