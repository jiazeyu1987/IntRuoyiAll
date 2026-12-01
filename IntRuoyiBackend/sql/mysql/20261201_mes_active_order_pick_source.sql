-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260903_mes_active_order_multiple_pick_list_binding; type=schema; riskLevel=medium; requiresTargetPreflight=true
ALTER TABLE mes_pro_process_pool_active_order ADD COLUMN pick_selection_json mediumtext NULL COMMENT '本轮领料来源：空表示原ERP流程',
  ADD COLUMN pick_source_referenced bit NOT NULL DEFAULT b'0' COMMENT '报工已引用登记的领料批号';
CREATE TABLE mes_pro_active_order_pick_revision (
  tenant_id bigint NOT NULL, active_order_id bigint NOT NULL, revision int NOT NULL,
  selection_json mediumtext NOT NULL, PRIMARY KEY (tenant_id,active_order_id,revision)
) COMMENT='组长领料来源选择历史';
