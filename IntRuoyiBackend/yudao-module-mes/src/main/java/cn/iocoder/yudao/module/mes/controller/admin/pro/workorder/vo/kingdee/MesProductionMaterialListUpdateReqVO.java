package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 仅允许修改用料清单的业务值，不接收任何来源、物料或关联信息。 */
@Data
public class MesProductionMaterialListUpdateReqVO {
    @NotBlank @Size(max = 64)
    private String sourceBillNo;
    @NotEmpty @Valid
    private List<@NotNull Detail> details;

    @Data
    public static class Detail {
        @NotNull @Positive
        private Long id;
        @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 6)
        private BigDecimal requiredQuantity;
        @DecimalMin("0") @Digits(integer = 18, fraction = 6)
        private BigDecimal numerator;
        @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
        private BigDecimal denominator;
        private LocalDateTime demandTime;
        @Size(max = 128)
        private String drawingNumber;
    }
}
