package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.ToString;

@Data
public class MesFrontlinePqcCorrectRoundReqVO {
    @NotNull @Positive private Long sourceTaskId;
    @NotNull @Positive private Long targetTaskId;
    @NotNull @Positive private Long expectedSubmittedEventId;
    @NotBlank private String expectedContentHash;

    @NotBlank(message = "请填写本人签名凭据")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    private String signaturePassword;
}
