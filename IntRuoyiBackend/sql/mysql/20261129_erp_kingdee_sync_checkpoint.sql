-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260612_erp_kingdee_sync_runtime,20261128_erp_kingdee_sync_target_code,20261129_erp_kingdee_sync_failure; type=schema; riskLevel=medium
CREATE TABLE IF NOT EXISTS erp_kingdee_sync_checkpoint (
 id bigint NOT NULL AUTO_INCREMENT,
 run_id bigint NOT NULL,
 sync_type varchar(64) NOT NULL,
 source_fingerprint varchar(128) NOT NULL,
 mode varchar(64) NOT NULL,
 cursor_json longtext DEFAULT NULL,
 exhausted bit(1) NOT NULL DEFAULT b'0',
 resume_count int NOT NULL DEFAULT 0,
 creator varchar(64) DEFAULT '',
 create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updater varchar(64) DEFAULT '',
 update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 deleted bit(1) NOT NULL DEFAULT b'0',
 tenant_id bigint NOT NULL DEFAULT 0,
 PRIMARY KEY (id),
 UNIQUE KEY uk_sync_checkpoint_run (tenant_id,run_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='ERP生产用料同步持久断点';
