package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDate;
@Data
public class MesFrontlinePqcCancelPatrolReqVO {
    @NotNull @Positive private Long activeOrderId;
    @NotNull private LocalDate businessDate;
    @NotNull @Positive private Integer roundNo;
}
