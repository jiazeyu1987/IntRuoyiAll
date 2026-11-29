-- release-target-preflight: migrationId=20261129_mainchain_scheduling_code_length_release; allowedEnvironments=test,backup,prod
-- Run the same shape check again in the executable migration after writers stop.
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('mes_pro_schedule_order','mes_pro_schedule_order_operation_log')
      AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=2
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS c JOIN information_schema.TABLES t
    ON t.TABLE_SCHEMA=c.TABLE_SCHEMA AND t.TABLE_NAME=c.TABLE_NAME
    WHERE c.TABLE_SCHEMA=DATABASE() AND c.COLUMN_TYPE IN ('varchar(64)','varchar(128)')
      AND c.CHARACTER_SET_NAME='utf8mb4' AND BINARY c.COLLATION_NAME=BINARY t.TABLE_COLLATION
      AND c.COLUMN_DEFAULT IS NULL AND c.EXTRA='' AND c.GENERATION_EXPRESSION=''
      AND ((c.TABLE_NAME='mes_pro_schedule_order' AND c.COLUMN_NAME='code' AND c.IS_NULLABLE='NO')
        OR (c.TABLE_NAME='mes_pro_schedule_order_operation_log' AND c.COLUMN_NAME='schedule_order_code' AND c.IS_NULLABLE='YES')))=2
  THEN 'TARGET_PREFLIGHT_PASS:20261129_mainchain_scheduling_code_length_release'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261129_mainchain_scheduling_code_length_release:UNSUPPORTED_COLUMN_SHAPE'
END;
