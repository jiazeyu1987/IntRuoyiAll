-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261225_mes_pqc_order_specification; type=schema; riskLevel=low
CREATE TABLE IF NOT EXISTS mes_pqc_production_mapping (
  id BIGINT NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  route_version_id BIGINT NOT NULL,
  regulation_version_id BIGINT NOT NULL,
  revision INT NOT NULL,
  bindings_json JSON NOT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT NOT NULL DEFAULT b'0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_pqc_mapping_revision (tenant_id, route_version_id, regulation_version_id, revision)
) COMMENT='按工艺路线和检验规程版本保存的工序关联历史';
