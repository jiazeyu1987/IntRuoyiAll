package cn.iocoder.yudao.module.erp.service.sync.runtime;

import java.util.Set;

/** Only handlers that resume from a committed complete source key belong here. */
public final class ErpKingdeeResumeCapabilities {
    private static final Set<String> TYPES = Set.of("PRODUCTION_MATERIAL_LIST", "BOM", "SALE_ORDER", "PURCHASE_ORDER",
            "PRODUCTION_ORDER", "STOCK_MOVE", "PRODUCTION_PICK_LIST", "PRODUCTION_REPLENISHMENT_LIST", "PRODUCT", "STOCK");
    private ErpKingdeeResumeCapabilities() {}

    public static boolean supportsType(String type) {
        return type != null && TYPES.contains(type);
    }

    public static final String AUTO_UPDATE = "AUTO_UPDATE";

    public static boolean supportsRun(String type, String trigger) {
        return ("FULL".equals(trigger) && supportsType(type))
                || ("AUTO".equals(trigger) && "PRODUCTION_MATERIAL_LIST".equals(type));
    }

    public static boolean matches(String type, String trigger, String mode) {
        return supportsRun(type, trigger) && supportsMode(type, mode)
                && ("AUTO".equals(trigger) == AUTO_UPDATE.equals(mode));
    }

    public static boolean supportsMode(String type, String mode) {
        if (AUTO_UPDATE.equals(mode)) return "PRODUCTION_MATERIAL_LIST".equals(type);
        return supportsType(type) && ("WINDOW_SKIP".equals(mode)
                || ("FULL_UPDATE".equals(mode) && !"PRODUCT".equals(type) && !"STOCK".equals(type)));
    }
}
