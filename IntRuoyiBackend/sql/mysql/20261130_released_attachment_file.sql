-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Append-only released-batch attachment versions. Original dossier files remain untouched.
CREATE TABLE IF NOT EXISTS mes_released_attachment_file (
  id bigint NOT NULL AUTO_INCREMENT,
  tenant_id bigint NOT NULL,
  batch_id bigint NOT NULL,
  active_order_id bigint NOT NULL,
  category_key varchar(64) NOT NULL,
  source_attachment_id bigint NOT NULL DEFAULT 0,
  file_id bigint NOT NULL,
  file_name varchar(512) NOT NULL,
  content_type varchar(255) NOT NULL,
  sha256 varchar(64) NOT NULL,
  actor_id bigint NOT NULL,
  creator varchar(64) DEFAULT '',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_released_attachment_file (file_id),
  KEY idx_released_attachment_batch (tenant_id,batch_id,category_key,source_attachment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
