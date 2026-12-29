package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class ErpKingdeeInventoryListCreateReqVO {
    @NotBlank @Size(max = 64) @Pattern(regexp = "[^|]+", message = "编码不能包含竖线")
    private String materialNumber;
    @NotBlank @Size(max = 255)
    private String materialName;
    @Size(max = 512)
    private String materialSpecification;
    @NotBlank @Size(max = 64) @Pattern(regexp = "[^|]+", message = "编码不能包含竖线")
    private String warehouseNumber;
    @NotBlank @Size(max = 255)
    private String warehouseName;
    @Size(max = 128) @Pattern(regexp = "[^|]*", message = "批号不能包含竖线")
    private String lotNumber;
    @NotBlank @Size(max = 64)
    private String unitName;
    @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 6)
    private BigDecimal quantity;
    @NotBlank @Size(max = 64) @Pattern(regexp = "[^|]+", message = "编码不能包含竖线")
    private String stockOrgNumber;
    @NotBlank @Size(max = 255)
    private String stockOrgName;
}
