-- release-target-preflight: migrationId=20261203_mes_order_material_registration; allowedEnvironments=test,backup,prod
-- Admit the unchanged CREATE TABLE only before its first application.
SELECT CASE
  WHEN @@SESSION.default_storage_engine<>'InnoDB'
    OR (SELECT DEFAULT_CHARACTER_SET_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME=DATABASE())<>'utf8mb4'
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261203_mes_order_material_registration:TARGET_DEFAULTS'
  WHEN (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order'
      AND ((COLUMN_NAME IN ('id','tenant_id') AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='pick_selection_json' AND DATA_TYPE='mediumtext')
        OR (COLUMN_NAME='pick_source_referenced' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO')))<>4
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261203_mes_order_material_registration:SOURCE_SHAPE'
  WHEN EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_order_material_revision')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261203_mes_order_material_registration:TARGET_ALREADY_EXISTS'
  ELSE 'TARGET_PREFLIGHT_PASS:20261203_mes_order_material_registration' END;
