package cn.iocoder.yudao.module.erp.service.sync.runtime;

import java.util.Set;

/** Only full handlers that resume from a committed complete source key belong here. */
public final class ErpKingdeeResumeCapabilities {
    private static final Set<String> TYPES = Set.of("PRODUCTION_MATERIAL_LIST", "BOM", "SALE_ORDER", "PURCHASE_ORDER",
            "PRODUCTION_ORDER", "STOCK_MOVE", "PRODUCTION_PICK_LIST", "PRODUCTION_REPLENISHMENT_LIST", "PRODUCT", "STOCK");
    private ErpKingdeeResumeCapabilities() {}

    public static boolean supportsType(String type) {
        return type != null && TYPES.contains(type);
    }

    public static boolean supportsMode(String type, String mode) {
        return supportsType(type) && ("WINDOW_SKIP".equals(mode)
                || ("FULL_UPDATE".equals(mode) && !"PRODUCT".equals(type) && !"STOCK".equals(type)));
    }
}
