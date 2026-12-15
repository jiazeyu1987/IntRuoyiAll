package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class MesFrontlinePqcDailySelectionReqVO {
    @NotNull
    @Positive
    private Long activeOrderId;

    @NotNull
    private LocalDate businessDate;

    @NotEmpty
    private List<@NotNull @Positive Long> qaProcessIds;
}
