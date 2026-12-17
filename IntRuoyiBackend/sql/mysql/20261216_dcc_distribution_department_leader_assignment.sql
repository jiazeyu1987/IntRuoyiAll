-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260513_dcc_base_schema; type=schema; riskLevel=medium
SET @role_column_count = (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'dcc_controlled_file_distribution_recipient'
    AND COLUMN_NAME = 'recipient_role'
);
SET @role_column_sql = IF(@role_column_count = 0,
  'ALTER TABLE `dcc_controlled_file_distribution_recipient` ADD COLUMN `recipient_role` varchar(32) NOT NULL DEFAULT ''SIGNER'' AFTER `user_id`',
  'SELECT 1');
PREPARE role_column_stmt FROM @role_column_sql;
EXECUTE role_column_stmt;
DEALLOCATE PREPARE role_column_stmt;
SET @designated_by_count = (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'dcc_controlled_file_distribution_recipient'
    AND COLUMN_NAME = 'designated_by_user_id'
);
SET @designated_by_sql = IF(@designated_by_count = 0,
  'ALTER TABLE `dcc_controlled_file_distribution_recipient` ADD COLUMN `designated_by_user_id` bigint DEFAULT NULL AFTER `recipient_role`',
  'SELECT 1');
PREPARE designated_by_stmt FROM @designated_by_sql;
EXECUTE designated_by_stmt;
DEALLOCATE PREPARE designated_by_stmt;
SET @designated_at_count = (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'dcc_controlled_file_distribution_recipient'
    AND COLUMN_NAME = 'designated_at'
);
SET @designated_at_sql = IF(@designated_at_count = 0,
  'ALTER TABLE `dcc_controlled_file_distribution_recipient` ADD COLUMN `designated_at` datetime DEFAULT NULL AFTER `designated_by_user_id`',
  'SELECT 1');
PREPARE designated_at_stmt FROM @designated_at_sql;
EXECUTE designated_at_stmt;
DEALLOCATE PREPARE designated_at_stmt;
