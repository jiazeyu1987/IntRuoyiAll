-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261201_mes_active_order_pick_source; type=schema; riskLevel=medium; requiresTargetPreflight=true
CREATE TABLE mes_pro_order_material_revision (
  tenant_id bigint NOT NULL,
  active_order_id bigint NOT NULL,
  revision int NOT NULL,
  selection_json mediumtext NOT NULL,
  PRIMARY KEY (tenant_id, active_order_id, revision)
) COMMENT='订单生产用料清单手工登记历史（含登记人、时间及物料快照）';
