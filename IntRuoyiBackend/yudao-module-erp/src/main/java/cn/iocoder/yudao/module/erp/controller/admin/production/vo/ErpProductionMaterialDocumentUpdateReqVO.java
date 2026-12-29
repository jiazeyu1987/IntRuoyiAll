package cn.iocoder.yudao.module.erp.controller.admin.production.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

/** 领料、补料编辑业务字段，来源和状态不接受客户端修改。 */
@Data
public class ErpProductionMaterialDocumentUpdateReqVO {
    @NotNull
    @Positive
    private Long id;
    @Size(max = 255)
    private String stockOrgName;
    @Size(max = 255)
    private String productionOrgName;
    @Size(max = 255)
    private String departmentName;
    @Size(max = 512)
    private String description;
    private LocalDateTime billDate;
    @NotNull
    @Valid
    private List<@NotNull Item> items;

    @Data
    public static class Item {
        @NotNull
        @Positive
        private Long id;
        @NotBlank
        @Size(max = 64)
        private String materialNumber;
        @NotBlank
        @Size(max = 255)
        private String materialName;
        @Size(max = 512)
        private String materialSpecification;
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
        @DecimalMin("0")
        @Digits(integer = 18, fraction = 6)
        private BigDecimal requestedQuantity;
        @NotNull
        @DecimalMin("0")
        @Digits(integer = 18, fraction = 6)
        private BigDecimal actualQuantity;
    }
}
