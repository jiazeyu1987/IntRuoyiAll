-- release-target-preflight: migrationId=20261217_mes_qa_regulation_incomplete_draft; allowedEnvironments=test,backup,prod
-- Only the original column contract is admissible. Do not inspect or rewrite historical QA content.
SELECT CASE
  WHEN (SELECT COUNT(*) FROM information_schema.TABLES
         WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_qa_inspection_regulation_item'
           AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB' AND TABLE_COLLATION='utf8mb4_unicode_ci') <> 1
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_qa_regulation_incomplete_draft:ITEM_TABLE'
  WHEN (SELECT COUNT(*) FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_qa_inspection_regulation_item'
           AND IS_NULLABLE='NO' AND EXTRA='' AND (
             (COLUMN_NAME='equipment_required' AND COLUMN_TYPE='bit(1)' AND LOWER(COLUMN_DEFAULT)='b''1''') OR
             (COLUMN_DEFAULT IS NULL AND COLLATION_NAME='utf8mb4_unicode_ci' AND (
               (COLUMN_NAME IN ('inspection_type','result_type') AND COLUMN_TYPE='varchar(32)') OR
               (COLUMN_NAME='inspection_method' AND COLUMN_TYPE='varchar(512)') OR
               (COLUMN_NAME='standard_text' AND COLUMN_TYPE='varchar(1024)'))))) <> 5
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_qa_regulation_incomplete_draft:REQUIRED_COLUMNS'
  WHEN (SELECT COUNT(*) FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_qa_inspection_regulation_item'
           AND IS_NULLABLE='YES' AND COLUMN_DEFAULT IS NULL AND EXTRA='' AND (
             (COLUMN_NAME IN ('inspection_tool','sampling_plan_text') AND COLUMN_TYPE='varchar(512)') OR
             (COLUMN_NAME='critical' AND COLUMN_TYPE='bit(1)') OR
             (COLUMN_NAME='first_inspection_quantity' AND DATA_TYPE='int') OR
             (COLUMN_NAME='inspection_level' AND COLUMN_TYPE='varchar(8)') OR
             (COLUMN_NAME='aql' AND COLUMN_TYPE='decimal(18,6)'))) <> 6
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_qa_regulation_incomplete_draft:OPTIONAL_COLUMNS'
  ELSE 'TARGET_PREFLIGHT_PASS:20261217_mes_qa_regulation_incomplete_draft' END;
