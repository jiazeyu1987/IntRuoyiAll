package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 库存数量调整 Request VO")
@Data
public class ErpStockUpdateReqVO {
    @NotNull(message = "库存编号不能为空")
    @Positive
    private Long id;

    @NotNull(message = "产品编号不能为空")
    @Positive
    private Long productId;

    @NotNull(message = "仓库编号不能为空")
    @Positive
    private Long warehouseId;

    @Schema(description = "打开修改表单时读取到的库存数量，用于防止覆盖并发变更")
    @NotNull(message = "原库存量不能为空")
    @Digits(integer = 18, fraction = 6)
    private BigDecimal expectedCount;

    @NotNull(message = "库存量不能为空")
    @DecimalMin(value = "0", message = "库存量不能小于零")
    @Digits(integer = 18, fraction = 6, message = "库存量最多18位整数和6位小数")
    private BigDecimal count;
}
