-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=schema; riskLevel=medium
CREATE TABLE IF NOT EXISTS `erp_kingdee_sync_failure` (
 `id` bigint NOT NULL AUTO_INCREMENT,
 `run_id` bigint NOT NULL,
 `sync_type` varchar(64) NOT NULL,
 `source_id` varchar(255) DEFAULT NULL,
 `source_code` varchar(255) DEFAULT NULL,
 `stage` varchar(128) NOT NULL,
 `reason` longtext NOT NULL,
 `creator` varchar(64) DEFAULT '',
 `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 `updater` varchar(64) DEFAULT '',
 `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 `deleted` bit(1) NOT NULL DEFAULT b'0',
 `tenant_id` bigint NOT NULL DEFAULT 0,
 PRIMARY KEY (`id`),
 KEY `idx_sync_failure_run` (`tenant_id`,`run_id`,`deleted`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='ERP同步失败明细';
