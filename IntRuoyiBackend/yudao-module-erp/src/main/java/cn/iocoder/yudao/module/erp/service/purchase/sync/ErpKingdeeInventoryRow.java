package cn.iocoder.yudao.module.erp.service.purchase.sync;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ErpKingdeeInventoryRow {

    public static final String FORM_ID = "STK_Inventory";

    /** Explicit invalid source member; retain its group identity to prevent partial snapshot writes. */
    private String sourceReadFailure;
    private String materialNumber;
    private String materialName;
    private String materialSpecification;
    private BigDecimal quantity;
    private String warehouseNumber;
    private String warehouseName;
    private String stockOrgNumber;
    private String stockOrgName;
    private String unitName;
    private String lotNumber;
    private LocalDateTime sourceModifyTime;

}
