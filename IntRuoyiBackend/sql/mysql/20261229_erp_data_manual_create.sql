-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260613_erp_kingdee_inventory_list,20260613_mes_kingdee_bom_list,20260613_mes_kingdee_production_material_list,20260813_erp_kingdee_production_pick_list_sync,20260905_erp_kingdee_production_replenishment_list_sync; type=schema; riskLevel=medium
-- 本地录入没有 ERP 同步时间。保留历史时间，后续同步仍由各同步服务显式写入。
SET NAMES utf8mb4;

ALTER TABLE erp_kingdee_inventory_list
    MODIFY COLUMN last_sync_time datetime NULL DEFAULT NULL COMMENT '最后同步时间（手工录入为空）';
ALTER TABLE mes_kingdee_bom_list
    MODIFY COLUMN last_sync_time datetime NULL DEFAULT NULL COMMENT '最后同步时间（手工录入为空）';
ALTER TABLE mes_kingdee_production_material_list
    MODIFY COLUMN last_sync_time datetime NULL DEFAULT NULL COMMENT '最后同步时间（手工录入为空）';
ALTER TABLE erp_kingdee_production_pick_list
    MODIFY COLUMN last_sync_time datetime NULL DEFAULT NULL COMMENT '最后同步时间（手工录入为空）';
ALTER TABLE erp_kingdee_production_pick_list_item
    MODIFY COLUMN last_sync_time datetime NULL DEFAULT NULL COMMENT '最后同步时间（手工录入为空）';
ALTER TABLE erp_kingdee_production_replenishment_list
    MODIFY COLUMN last_sync_time datetime NULL DEFAULT NULL COMMENT '最后同步时间（手工录入为空）';
ALTER TABLE erp_kingdee_production_replenishment_list_item
    MODIFY COLUMN last_sync_time datetime NULL DEFAULT NULL COMMENT '最后同步时间（手工录入为空）';

-- 与 ErpStockRecordBizTypeEnum.INITIAL_STOCK 对应。仅登记初始化流水的业务类型。
INSERT INTO system_dict_data (sort, label, value, dict_type, status, creator, updater)
SELECT 90, '库存初始化', '90', 'erp_stock_record_biz_type', 0, 'erp-manual-create', 'erp-manual-create'
WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_data
    WHERE dict_type = 'erp_stock_record_biz_type' AND value = '90' AND deleted = 0
);
