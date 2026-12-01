-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260929_system_permission_command_receipt; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Permission commands no longer depend on GxP policy, mode, ledger or event tables at runtime.
-- Pause permission writes during migration and backend switch; do not mix old/new permission writers.
-- Keep historical audit tables untouched; copy only existing command receipts for retry protection.
CREATE TABLE IF NOT EXISTS `system_permission_command_receipt` (
  `id` bigint NOT NULL,
  `tenant_id` bigint NOT NULL,
  `operation_id` varchar(96) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `subject_id` varchar(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `source_key` varbinary(1024) NOT NULL,
  `source_key_sha256` binary(32) NOT NULL,
  `source_payload_hash` binary(32) NOT NULL,
  `identity_json` json NOT NULL,
  `source_json` json NOT NULL,
  `operate_log_id` bigint NULL COMMENT 'NULL only for historical receipts; no historical operation log is fabricated',
  `result_json` json NOT NULL,
  `created_at_utc` datetime(3) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_permission_command_source` (`tenant_id`,`operation_id`,`source_key_sha256`),
  UNIQUE KEY `uk_permission_command_log` (`tenant_id`,`operate_log_id`),
  KEY `idx_permission_command_subject` (`tenant_id`,`subject_id`,`id`)
) ENGINE=InnoDB;

INSERT INTO `system_permission_command_receipt`
  (`id`,`tenant_id`,`operation_id`,`subject_id`,`source_key`,`source_key_sha256`,`source_payload_hash`,
   `identity_json`,`source_json`,`operate_log_id`,`result_json`,`created_at_utc`)
SELECT old.`id`,old.`tenant_id`,old.`operation_id`,old.`subject_id`,old.`source_key`,old.`source_key_sha256`,
       old.`source_payload_hash`,old.`identity_json`,old.`source_json`,NULL,old.`result_json`,old.`created_at_utc`
FROM `system_gxp_command_receipt` old
WHERE NOT EXISTS (SELECT 1 FROM `system_permission_command_receipt` current_receipt WHERE current_receipt.`id`=old.`id`);

-- Complete menu/data-scope snapshots can exceed the former 2000-character extra column.
ALTER TABLE `system_operate_log` MODIFY COLUMN `extra` mediumtext CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '操作扩展明细';
-- Apply before starting the new backend. Retain both receipt tables on rollback.
