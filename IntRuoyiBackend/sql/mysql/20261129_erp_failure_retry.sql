-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261129_erp_kingdee_sync_failure; type=schema; riskLevel=medium
ALTER TABLE erp_kingdee_sync_failure ADD COLUMN source_fingerprint char(64) NULL;
CREATE TABLE IF NOT EXISTS erp_kingdee_failure_retry (
 id bigint AUTO_INCREMENT PRIMARY KEY, tenant_id bigint NOT NULL, run_id bigint NOT NULL,
 failure_id bigint NOT NULL, status varchar(16) NOT NULL, reason varchar(500) NOT NULL,
 create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 KEY idx_failure_history (tenant_id,run_id,failure_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
