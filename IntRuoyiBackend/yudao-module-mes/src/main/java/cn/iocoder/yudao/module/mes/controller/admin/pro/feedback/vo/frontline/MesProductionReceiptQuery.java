package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 仅核对原报工的身份，不传签名凭据，也不触发新的签署。 */
public record MesProductionReceiptQuery(
        @NotNull @Valid MesProFrontlineProcessPoolContextReqVO processPoolContext,
        @NotBlank @Size(max = 128) String processPoolSubmissionIdempotencyKey,
        @NotNull @Positive Long actualEmployeeId,
        @NotNull @Pattern(regexp = "SYSTEM_USER|MES_EMPLOYEE_PROFILE") String signatureIdentityDomain) {}
