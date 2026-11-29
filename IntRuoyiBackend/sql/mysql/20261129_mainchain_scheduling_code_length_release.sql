-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260610_mes_schedule_order_p1,20260624_mes_schedule_order_freeze_audit; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Executable successor of the unchanged 20261129_mainchain_scheduling_code_length.sql source.
-- Its dependency metadata used filenames instead of migration IDs. Preserve those original bytes.
-- Only the reviewed 64/128-character columns with their table's existing collation are supported.
-- Recovery must retain both expanded columns while any stored code exceeds 64 characters.
DROP PROCEDURE IF EXISTS check_mainchain_scheduling_code_length_release;
DELIMITER $$
CREATE PROCEDURE check_mainchain_scheduling_code_length_release()
BEGIN
  IF (SELECT COUNT(*) FROM information_schema.TABLES
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('mes_pro_schedule_order','mes_pro_schedule_order_operation_log')
        AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>2
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS c JOIN information_schema.TABLES t
      ON t.TABLE_SCHEMA=c.TABLE_SCHEMA AND t.TABLE_NAME=c.TABLE_NAME
      WHERE c.TABLE_SCHEMA=DATABASE() AND c.COLUMN_TYPE IN ('varchar(64)','varchar(128)')
        AND c.CHARACTER_SET_NAME='utf8mb4' AND BINARY c.COLLATION_NAME=BINARY t.TABLE_COLLATION
        AND c.COLUMN_DEFAULT IS NULL AND c.EXTRA='' AND c.GENERATION_EXPRESSION=''
        AND ((c.TABLE_NAME='mes_pro_schedule_order' AND c.COLUMN_NAME='code' AND c.IS_NULLABLE='NO')
          OR (c.TABLE_NAME='mes_pro_schedule_order_operation_log' AND c.COLUMN_NAME='schedule_order_code' AND c.IS_NULLABLE='YES')))<>2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='MAINCHAIN_SCHEDULING_CODE_SCHEMA_UNSUPPORTED';
  END IF;
END$$
DELIMITER ;
CALL check_mainchain_scheduling_code_length_release();
DROP PROCEDURE check_mainchain_scheduling_code_length_release;
ALTER TABLE `mes_pro_schedule_order`
    MODIFY COLUMN `code` varchar(128) NOT NULL COMMENT '排产工单编码';
ALTER TABLE `mes_pro_schedule_order_operation_log`
    MODIFY COLUMN `schedule_order_code` varchar(128) NULL COMMENT '排产工单编码快照';
