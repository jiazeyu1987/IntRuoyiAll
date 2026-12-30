package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class ErpKingdeeInventoryListUpdateReqVO {
    @NotNull @Positive
    private Long id;
    @NotBlank
    private String editVersion;
    @NotBlank @Size(max = 255)
    private String materialName;
    @Size(max = 512)
    private String materialSpecification;
    @NotBlank @Size(max = 255)
    private String warehouseName;
    @Size(max = 64)
    private String unitName;
    @NotNull @DecimalMin("0") @Digits(integer = 18, fraction = 6)
    private BigDecimal quantity;
    @NotBlank @Size(max = 255)
    private String stockOrgName;
}
