-- release-target-preflight: migrationId=20261201_mes_active_order_pick_source; allowedEnvironments=test,backup,prod
-- The immutable DDL inherits its table engine and text charset from the target defaults.
SELECT CASE
  WHEN @@SESSION.default_storage_engine<>'InnoDB'
    OR (SELECT DEFAULT_CHARACTER_SET_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME=DATABASE())<>'utf8mb4'
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_active_order_pick_source:TARGET_DEFAULTS'
  WHEN (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('mes_pro_process_pool_active_order','mes_pro_process_pool_active_order_pick_list_binding')
    AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB' AND TABLE_COLLATION LIKE 'utf8mb4%')<>2
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order' AND IS_NULLABLE='NO'
      AND ((COLUMN_NAME IN ('id','tenant_id') AND COLUMN_TYPE='bigint')
        OR (COLUMN_NAME='version' AND COLUMN_TYPE='int' AND EXTRA='')
        OR (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND EXTRA='')))<>4
    OR (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order' AND INDEX_NAME='PRIMARY')<>1
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order' AND INDEX_NAME='PRIMARY'
      AND SEQ_IN_INDEX=1 AND COLUMN_NAME='id' AND NON_UNIQUE=0 AND SUB_PART IS NULL)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_active_order_pick_source:SOURCE_SHAPE'
  WHEN EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order_pick_list_binding' AND INDEX_NAME='uk_active_order_pick_binding_active')
    OR (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order_pick_list_binding' AND INDEX_NAME='uk_active_order_pick_binding_pick_list')<>4
    OR (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order_pick_list_binding' AND INDEX_NAME='uk_active_order_pick_binding_pick_list'
      AND NON_UNIQUE=0 AND SUB_PART IS NULL AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id')
        OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='active_order_id') OR (SEQ_IN_INDEX=3 AND COLUMN_NAME='pick_list_id')
        OR (SEQ_IN_INDEX=4 AND COLUMN_NAME='deleted')))<>4
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_active_order_pick_source:BINDING_PREREQUISITE'
  WHEN EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_process_pool_active_order' AND COLUMN_NAME IN ('pick_selection_json','pick_source_referenced'))
    OR EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_active_order_pick_revision')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_active_order_pick_source:TARGET_ALREADY_EXISTS'
  ELSE 'TARGET_PREFLIGHT_PASS:20261201_mes_active_order_pick_source' END;
