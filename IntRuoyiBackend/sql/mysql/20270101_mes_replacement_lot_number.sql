-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260822_mes_active_order_pick_list_binding; type=schema; riskLevel=medium
SET NAMES utf8mb4;

-- 同一工序输入、ERP 物料及原批号跨单复用。原批号区分大小写，映射号在租户内唯一。
CREATE TABLE IF NOT EXISTS mes_pro_replacement_lot_number (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    route_process_id BIGINT NOT NULL COMMENT '发布工序节点',
    input_material_id BIGINT NOT NULL COMMENT '工艺输入物料',
    actual_code VARCHAR(128) NOT NULL COMMENT 'ERP 实际物料编码',
    original_lot VARCHAR(128) NOT NULL COMMENT 'ERP 原批号',
    mapped_lot VARCHAR(128) NOT NULL COMMENT '等长映射批号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_replacement_source (tenant_id, route_process_id, input_material_id, actual_code, original_lot),
    UNIQUE KEY uk_replacement_number (tenant_id, mapped_lot),
    KEY idx_replacement_original (tenant_id, original_lot),
    CONSTRAINT chk_replacement_number CHECK (
        CHAR_LENGTH(original_lot) = CHAR_LENGTH(mapped_lot) AND original_lot <> mapped_lot
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin COMMENT='工序物料批号对照';
