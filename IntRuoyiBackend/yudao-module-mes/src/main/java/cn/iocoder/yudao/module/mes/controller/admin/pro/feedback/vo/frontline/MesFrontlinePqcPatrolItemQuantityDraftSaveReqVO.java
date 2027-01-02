package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Schema(description = "保存待填或本人已退回巡检项目的数量草稿")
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

    @Valid
    private ReturnSource returnSource;

    public record ReturnSource(@NotNull @Positive Long eventId,
                               @NotNull @Positive Long rejectedReviewId,
                               @NotNull @PositiveOrZero Long expectedRevisionId) { }
}
