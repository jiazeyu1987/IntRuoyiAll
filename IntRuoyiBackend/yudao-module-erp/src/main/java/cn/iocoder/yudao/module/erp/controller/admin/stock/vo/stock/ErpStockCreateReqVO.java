package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 库存初始化 Request VO")
@Data
public class ErpStockCreateReqVO {
    @NotNull(message = "产品不能为空")
    @Positive(message = "产品编号必须为正数")
    private Long productId;

    @NotNull(message = "仓库不能为空")
    @Positive(message = "仓库编号必须为正数")
    private Long warehouseId;

    @NotNull(message = "初始库存量不能为空")
    @DecimalMin(value = "0", inclusive = false, message = "初始库存量必须大于零")
    @Digits(integer = 18, fraction = 6, message = "库存量最多18位整数和6位小数")
    private BigDecimal count;
}
