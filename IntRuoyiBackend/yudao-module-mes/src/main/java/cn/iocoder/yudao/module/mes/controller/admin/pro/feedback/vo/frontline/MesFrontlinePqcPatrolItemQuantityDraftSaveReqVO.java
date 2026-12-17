package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Schema(description = "Save a pending patrol item quantity draft")
@Data
public class MesFrontlinePqcPatrolItemQuantityDraftSaveReqVO {

    @NotNull
    @Positive
    private Long activeOrderId;

    @NotNull
    @Positive
    private Long pqcTaskId;

    @NotBlank
    private String itemCode;

    @NotNull
    @Positive
    private Integer quantity;
}
