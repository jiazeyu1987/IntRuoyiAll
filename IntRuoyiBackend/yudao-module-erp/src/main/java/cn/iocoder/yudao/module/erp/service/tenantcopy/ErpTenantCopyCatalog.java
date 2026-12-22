package cn.iocoder.yudao.module.erp.service.tenantcopy;

import java.util.List;
import static cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyTable.of;

/** ERP imports and their local dependencies; execution evidence and synchronization progress are excluded. */
public final class ErpTenantCopyCatalog {
    private ErpTenantCopyCatalog() { }

    public static List<ErpTenantCopyTable> tables() {
        String productionOrder = imported("mes_kingdee_production_order_sync_record", "work_order_id");
        String productionChild = children("mes_pro_work_order", "work_order_id", productionOrder);
        return List.of(
            of("erp_product_unit", "ERP计量单位"),
            of("erp_product_category", "ERP物料分类", "parent_id", "erp_product_category"),
            of("erp_product", "ERP物料", "category_id", "erp_product_category", "unit_id", "erp_product_unit"),
            of("erp_supplier", "ERP供应商"), of("erp_customer", "ERP客户"), of("erp_warehouse", "ERP仓库"),
            of("erp_kingdee_supplier_sync_record", "供应商来源关联", "supplier_id", "erp_supplier"),
            of("erp_kingdee_customer_sync_record", "客户来源关联", "customer_id", "erp_customer"),
            of("erp_kingdee_warehouse_sync_record", "仓库来源关联", "warehouse_id", "erp_warehouse"),
            of("erp_purchase_order", "ERP采购订单", "supplier_id", "erp_supplier")
                .where(imported("erp_kingdee_purchase_order_sync_record", "purchase_order_id"))
                .reset("account_id", null, "file_url", null, "in_count", 0, "return_count", 0),
            of("erp_purchase_order_items", "采购订单明细", "order_id", "erp_purchase_order",
                "product_id", "erp_product", "product_unit_id", "erp_product_unit")
                .where(children("erp_purchase_order", "order_id", imported("erp_kingdee_purchase_order_sync_record", "purchase_order_id")))
                .reset("in_count", 0, "return_count", 0),
            of("erp_kingdee_purchase_order_sync_record", "采购订单来源关联", "purchase_order_id", "erp_purchase_order"),
            of("erp_sale_order", "ERP销售订单", "customer_id", "erp_customer")
                .where(imported("erp_kingdee_sale_order_sync_record", "sale_order_id"))
                .reset("account_id", null, "sale_user_id", null, "file_url", null, "out_count", 0, "return_count", 0),
            of("erp_sale_order_items", "销售订单明细", "order_id", "erp_sale_order",
                "product_id", "erp_product", "product_unit_id", "erp_product_unit")
                .where(children("erp_sale_order", "order_id", imported("erp_kingdee_sale_order_sync_record", "sale_order_id")))
                .reset("out_count", 0, "return_count", 0),
            of("erp_kingdee_sale_order_sync_record", "销售订单来源关联", "sale_order_id", "erp_sale_order"),
            of("erp_stock", "ERP库存汇总", "product_id", "erp_product", "warehouse_id", "erp_warehouse"),
            of("erp_kingdee_inventory_list", "ERP库存明细"),
            of("erp_kingdee_stock_move", "ERP调拨单"),
            of("erp_kingdee_stock_move_item", "调拨单明细", "stock_move_id", "erp_kingdee_stock_move"),
            of("erp_kingdee_production_pick_list", "ERP生产领料单"),
            of("erp_kingdee_production_pick_list_item", "生产领料明细", "production_pick_list_id", "erp_kingdee_production_pick_list"),
            of("erp_kingdee_production_replenishment_list", "ERP生产补料单"),
            of("erp_kingdee_production_replenishment_list_item", "生产补料明细", "production_replenishment_list_id", "erp_kingdee_production_replenishment_list"),
            of("mes_md_unit_measure", "生产物料单位", "primary_id", "mes_md_unit_measure"),
            of("mes_md_item_type", "生产物料分类", "parent_id", "mes_md_item_type"),
            of("mes_md_item", "生产物料", "unit_measure_id", "mes_md_unit_measure", "item_type_id", "mes_md_item_type")
                .reset("product_master_id", null),
            of("mes_kingdee_bom_list", "ERP物料清单BOM"),
            of("mes_pro_work_order", "ERP生产订单", "product_id", "mes_md_item")
                .where(productionOrder)
                .reset("client_id", null, "vendor_id", null, "parent_id", 0,
                    "release_decision_id", null, "released_by", null, "released_at", null,
                    "quantity_produced", 0, "quantity_changed", 0, "quantity_scheduled", 0,
                    "finish_date", null, "cancel_date", null, "temporary_frozen", false, "status", 1),
            of("mes_kingdee_production_order_sync_record", "生产订单来源关联", "work_order_id", "mes_pro_work_order"),
            of("mes_pro_work_order_bom", "生产订单用料", "work_order_id", "mes_pro_work_order", "item_id", "mes_md_item")
                .where(productionChild),
            of("mes_kingdee_production_material_list", "ERP生产用料清单", "work_order_id", "mes_pro_work_order",
                "work_order_bom_id", "mes_pro_work_order_bom", "product_id", "mes_md_item", "child_material_id", "mes_md_item")
                // Sync can precede the order. Keep unbound ERP lines, but a bound line
                // belongs to the same import scope as its order and BOM, not local test orders.
                .where("(s.work_order_id IS NULL OR s.work_order_id=0 OR " + productionChild + ")")
        );
    }

    private static String imported(String records, String key) {
        return "EXISTS (SELECT 1 FROM " + records + " r WHERE r.tenant_id=s.tenant_id AND r.deleted=0 AND r." + key + "=s.id)";
    }

    private static String children(String parent, String key, String predicate) {
        return "EXISTS (SELECT 1 FROM " + parent + " p WHERE p.tenant_id=s.tenant_id AND p.deleted=0 AND p.id=s." + key + " AND " + predicate.replace("s.", "p.") + ")";
    }
}
