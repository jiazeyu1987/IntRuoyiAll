package cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class MesKingdeeBomListCreateReqVO {
    @NotBlank @Size(max = 64)
    private String bomNumber;
    @Size(max = 64)
    private String bomType;
    @NotBlank @Size(max = 64)
    private String parentMaterialCode;
    @NotBlank @Size(max = 255)
    private String parentMaterialName;
    @Size(max = 512)
    private String parentMaterialSpecification;
    @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
    private BigDecimal parentQuantity;
    @NotEmpty @Size(max = 500) @Valid
    private List<@NotNull Detail> details;

    @Data
    public static class Detail {
        @NotBlank @Size(max = 64)
        private String childMaterialCode;
        @NotBlank @Size(max = 255)
        private String childMaterialName;
        @Size(max = 512)
        private String childMaterialSpecification;
        @NotBlank @Size(max = 64)
        private String childUnitName;
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
        private BigDecimal numerator;
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
        private BigDecimal denominator;
    }
}
