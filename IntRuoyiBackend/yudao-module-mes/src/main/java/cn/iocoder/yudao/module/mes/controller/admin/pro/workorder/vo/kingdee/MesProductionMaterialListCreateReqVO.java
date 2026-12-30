package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 人工新建本地生产用料清单，不接收 ERP 来源信息。 */
@Data
public class MesProductionMaterialListCreateReqVO {
    @NotBlank @Size(max = 64)
    private String productionOrderNo;
    @NotNull @Positive
    private Integer productionOrderLineNo;
    @NotEmpty @Size(max = 100) @Valid
    private List<@NotNull Detail> details;

    @Data
    public static class Detail {
        @NotBlank @Size(max = 64)
        private String childMaterialCode;
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
        private BigDecimal requiredQuantity;
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
        private BigDecimal numerator;
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
        private BigDecimal denominator;
        @NotNull
        private LocalDateTime demandTime;
        @Size(max = 128)
        private String drawingNumber;
    }
}
