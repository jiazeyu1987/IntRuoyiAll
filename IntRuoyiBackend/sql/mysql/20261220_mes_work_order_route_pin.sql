-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261218_mes_route_product_correction; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 旧迁移单保留原校验规则。只在新单明确选择时，随发布事务记录工单原版本；不更新历史业务表。
CREATE TABLE mes_pro_work_order_route_pin (
  tenant_id BIGINT NOT NULL,
  work_order_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  route_id BIGINT NOT NULL,
  route_version_id BIGINT NOT NULL,
  migration_id BIGINT NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (tenant_id, work_order_id),
  KEY idx_pin_route_item (tenant_id,route_id,item_id),
  KEY idx_pin_migration (tenant_id,migration_id)
) ENGINE=InnoDB COMMENT='产品跨路线迁移时保留的工单工艺版本';
ALTER TABLE mes_pro_route_product_migration ADD COLUMN future_only BIT(1) NOT NULL DEFAULT b'0' COMMENT '保留已入池订单工艺，后续入池用新绑定';
