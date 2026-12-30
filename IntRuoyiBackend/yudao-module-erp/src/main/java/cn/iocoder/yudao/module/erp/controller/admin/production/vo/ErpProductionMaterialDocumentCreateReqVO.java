package cn.iocoder.yudao.module.erp.controller.admin.production.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

/** 本地领料、补料创建请求。ERP 来源及状态只由服务端赋值。 */
@Data
public class ErpProductionMaterialDocumentCreateReqVO {
    @NotBlank
    @Size(max = 128)
    private String sourceBillNo;
    @Size(max = 255)
    private String stockOrgName;
    @Size(max = 255)
    private String productionOrgName;
    @Size(max = 255)
    private String departmentName;
    @Size(max = 512)
    private String description;
    @NotNull
    private LocalDateTime billDate;
    @NotEmpty
    @Size(max = 200)
    @Valid
    private List<@NotNull Item> items;

    @Data
    public static class Item {
        @NotBlank
        @Size(max = 64)
        private String materialNumber;
        @NotBlank
        @Size(max = 255)
        private String materialName;
        @Size(max = 512)
        private String materialSpecification;
        @NotBlank
        @Size(max = 64)
        private String unitName;
        @Size(max = 255)
        private String warehouseName;
        @Size(max = 255)
        private String stockLocationName;
        @Size(max = 128)
        private String lotNumber;
        @Size(max = 128)
        private String productionOrderNo;
        @Size(max = 255)
        private String workshopName;
        @Size(max = 255)
        private String stockStatusName;
        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 18, fraction = 6)
        private BigDecimal requestedQuantity;
        @NotNull
        @DecimalMin("0")
        @Digits(integer = 18, fraction = 6)
        private BigDecimal actualQuantity;
    }
}
