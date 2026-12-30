-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261229_erp_data_manual_create; type=schema; riskLevel=medium
SET NAMES utf8mb4;

-- 物料清单按来源单和明细定位，生产用料清单按单号分组，其他页面按记录主键定位。
CREATE TABLE IF NOT EXISTS system_data_sync_edit_history (
    id bigint NOT NULL AUTO_INCREMENT,
    tenant_id bigint NOT NULL,
    resource_type varchar(32) NOT NULL COMMENT '业务页签',
    record_id varchar(384) NOT NULL COMMENT '记录主键、物料清单来源行标识或用料清单单号',
    operator_id bigint NOT NULL COMMENT '操作人用户编号',
    operator_name varchar(128) DEFAULT NULL COMMENT '修改时的用户昵称',
    create_time datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    changes_json longtext NOT NULL COMMENT '字段、明细编号及修改前后的业务值',
    PRIMARY KEY (id),
    KEY idx_sync_edit_record (tenant_id, resource_type, record_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='数据同步手工修改记录';

INSERT INTO system_dict_data (sort, label, value, dict_type, status, creator, updater)
SELECT 91, '库存调整', '91', 'erp_stock_record_biz_type', 0, 'erp-manual-edit', 'erp-manual-edit'
WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_data
    WHERE dict_type = 'erp_stock_record_biz_type' AND value = '91' AND deleted = 0
);
