package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class DccRegistrationCertificateVoidReqVO {

    @NotNull
    @Positive
    private Integer expectedRowVersion;
    @NotNull
    private LocalDate approvalDate;
    @NotBlank
    @Size(max = 512)
    private String voidReason;
    @NotBlank(message = "请输入本人六位 PIN 码")
    @jakarta.validation.constraints.Pattern(regexp = "[0-9]{6}", message = "请输入本人六位 PIN 码")
    @lombok.ToString.Exclude
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private String signaturePin;
}
