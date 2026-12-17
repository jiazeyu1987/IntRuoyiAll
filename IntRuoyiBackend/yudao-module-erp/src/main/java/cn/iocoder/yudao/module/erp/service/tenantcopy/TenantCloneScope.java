package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import java.util.*;
import java.util.stream.Collectors;

/** Stable scope IDs, not route names. A template is an explicit set, never a wildcard. */
public enum TenantCloneScope {
    DEPARTMENTS("部门管理"),
    POSTS("组织角色（岗位）"),
    ROLES("权限角色与菜单授权", DEPARTMENTS),
    USERS("用户、岗位及角色关联", DEPARTMENTS, POSTS, ROLES),
    MATERIALS("物料、分类及计量单位"),
    WAREHOUSES("仓库"),
    STOCK("即时库存汇总", MATERIALS, WAREHOUSES),
    INVENTORY("即时库存明细"),
    BOM("物料清单（BOM）", MATERIALS),
    ORDERS("金蝶生产订单及明细", MATERIALS),
    REQUIREMENTS("生产用料清单", ORDERS),
    PICKS("生产领料单及明细"),
    REPLENISHMENTS("生产补料单及明细"),
    TRANSFERS("调拨单及明细"),
    SUPPLIERS("供应商"), CUSTOMERS("客户"),
    PURCHASES("金蝶采购订单及明细", MATERIALS, SUPPLIERS),
    SALES("金蝶销售订单及明细", MATERIALS, CUSTOMERS);

    public record Option(String code, String label, String group, List<String> requires) {}
    private final String label;
    private final List<TenantCloneScope> requires;

    TenantCloneScope(String label, TenantCloneScope... requires) {
        this.label = label;
        this.requires = List.of(requires);
    }

    static List<Option> options() {
        return Arrays.stream(values()).map(scope -> new Option(scope.name(), scope.label,
                switch (scope) {
                    case DEPARTMENTS, POSTS, ROLES, USERS -> "系统管理";
                    case SUPPLIERS, CUSTOMERS, PURCHASES, SALES, TRANSFERS -> "其他 ERP 数据";
                    default -> "数据同步";
                }, scope.requires.stream().map(Enum::name).toList())).toList();
    }

    static Set<TenantCloneScope> validate(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) throw new ErpOperationRejectedException("请至少选择一项克隆内容");
        var selected = EnumSet.noneOf(TenantCloneScope.class);
        for (String code : codes) {
            if (code == null || Arrays.stream(values()).noneMatch(s -> s.name().equals(code)))
                throw new ErpOperationRejectedException("存在未注册或已停用的克隆模块，请重新选择");
            if (!selected.add(valueOf(code))) throw new ErpOperationRejectedException("克隆范围重复");
        }
        var missing = selected.stream().flatMap(s -> s.requires.stream()).filter(s -> !selected.contains(s))
                .distinct().map(s -> s.label).collect(Collectors.joining("、"));
        if (!missing.isEmpty()) throw new ErpOperationRejectedException("请确认并勾选必要依赖：" + missing);
        return selected;
    }

    // Exhaustive classification: adding an ERP copy table without assigning it must block preflight.
    static TenantCloneScope owner(String table) {
        return switch (table) {
            case "erp_product_unit", "erp_product_category", "erp_product", "mes_md_unit_measure",
                    "mes_md_item_type", "mes_md_item" -> MATERIALS;
            case "erp_supplier", "erp_kingdee_supplier_sync_record" -> SUPPLIERS;
            case "erp_customer", "erp_kingdee_customer_sync_record" -> CUSTOMERS;
            case "erp_warehouse", "erp_kingdee_warehouse_sync_record" -> WAREHOUSES;
            case "erp_purchase_order", "erp_purchase_order_items", "erp_kingdee_purchase_order_sync_record" -> PURCHASES;
            case "erp_sale_order", "erp_sale_order_items", "erp_kingdee_sale_order_sync_record" -> SALES;
            case "erp_stock" -> STOCK;
            case "erp_kingdee_inventory_list" -> INVENTORY;
            case "erp_kingdee_stock_move", "erp_kingdee_stock_move_item" -> TRANSFERS;
            case "erp_kingdee_production_pick_list", "erp_kingdee_production_pick_list_item" -> PICKS;
            case "erp_kingdee_production_replenishment_list", "erp_kingdee_production_replenishment_list_item" -> REPLENISHMENTS;
            case "mes_kingdee_bom_list" -> BOM;
            case "mes_pro_work_order", "mes_kingdee_production_order_sync_record", "mes_pro_work_order_bom" -> ORDERS;
            case "mes_kingdee_production_material_list" -> REQUIREMENTS;
            default -> throw new ErpOperationRejectedException("新增 ERP 表尚未关联克隆模块：" + table);
        };
    }

    static List<ErpTenantCopyTable> tables(Set<TenantCloneScope> scopes) {
        var tables = ErpTenantCopyCatalog.tables().stream().filter(t -> scopes.contains(owner(t.table()))).toList();
        Set<String> seen = new HashSet<>();
        for (var table : tables) {
            if (!seen.add(table.table()) || !seen.containsAll(table.references().values()))
                throw new ErpOperationRejectedException("克隆表重复、关联缺失或顺序错误：" + table.table());
        }
        return tables;
    }
}
