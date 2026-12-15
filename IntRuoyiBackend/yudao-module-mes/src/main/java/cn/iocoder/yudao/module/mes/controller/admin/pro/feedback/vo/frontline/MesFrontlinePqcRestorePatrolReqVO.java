package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.time.LocalDate;

@Data
public class MesFrontlinePqcRestorePatrolReqVO {
    @NotNull
    @Positive
    private Long activeOrderId;

    @NotNull
    private LocalDate businessDate;

    @NotNull
    @Positive
    private Integer roundNo;
}
