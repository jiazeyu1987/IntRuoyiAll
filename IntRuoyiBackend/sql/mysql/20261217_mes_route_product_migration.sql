-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261118_mes_route_tree,20260813_mes_route_dcc_project_binding_schema,20260608_edhr_batch_execution_schema,20260610_mes_schedule_order_p1,20260731_mes_process_pool_team_leader_p1_runtime_config; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 只新增迁移单；策略按环境单独部署；不重写正式绑定、历史路线快照、订单或角色授权。
SET NAMES utf8mb4;
CREATE TABLE mes_pro_route_product_migration (
  id BIGINT NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  item_code VARCHAR(255) NOT NULL,
  specification VARCHAR(512) NOT NULL,
  source_route_id BIGINT NOT NULL,
  source_project_id BIGINT NOT NULL,
  source_label VARCHAR(768) NOT NULL,
  source_version_id BIGINT NOT NULL,
  target_route_id BIGINT NOT NULL,
  target_project_id BIGINT NOT NULL,
  target_label VARCHAR(768) NOT NULL,
  target_version_id BIGINT NOT NULL,
  bom_count INT NOT NULL,
  fingerprint CHAR(64) NOT NULL,
  reason VARCHAR(300) NOT NULL,
  status VARCHAR(16) NOT NULL COMMENT 'DRAFT/PENDING/APPLIED/REJECTED/CANCELLED',
  applicant_id BIGINT NULL,
  approval_request_id BIGINT NULL,
  process_instance_id VARCHAR(64) NULL,
  submitted_time DATETIME NULL,
  decision_by BIGINT NULL,
  decision_reason TEXT NULL,
  published_source_version_id BIGINT NULL,
  published_target_version_id BIGINT NULL,
  creator VARCHAR(64) NOT NULL DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) NOT NULL DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  open_item_id BIGINT GENERATED ALWAYS AS
    (CASE WHEN deleted=b'0' AND status IN ('DRAFT','PENDING') THEN item_id ELSE NULL END) STORED,
  PRIMARY KEY (id),
  UNIQUE KEY uk_route_product_migration_open (tenant_id,open_item_id),
  UNIQUE KEY uk_route_product_migration_request (tenant_id,approval_request_id),
  KEY idx_route_product_migration_source (tenant_id,source_route_id,status),
  KEY idx_route_product_migration_target (tenant_id,target_route_id,status),
  KEY idx_route_product_migration_item (tenant_id,item_id,status),
  CONSTRAINT ck_route_product_migration_pair CHECK (source_route_id <> target_route_id AND source_version_id <> target_version_id),
  CONSTRAINT ck_route_product_migration_publication CHECK (
    (status='APPLIED' AND published_source_version_id IS NOT NULL AND published_target_version_id IS NOT NULL)
    OR (status IN ('DRAFT','PENDING','REJECTED','CANCELLED') AND published_source_version_id IS NULL AND published_target_version_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工艺路线产品跨路线迁移单';
