-- release-target-preflight: migrationId=20261225_mes_pqc_order_specification; allowedEnvironments=test,backup,prod
-- Only one queue entry per tenant and active order may be updated by the upsert.
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES
   WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('mes_pro_active_order_summary','mes_pro_active_order_dirty')
     AND ENGINE='InnoDB') = 2
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS
       WHERE TABLE_SCHEMA=DATABASE() AND IS_NULLABLE='NO'
         AND ((TABLE_NAME='mes_pro_active_order_dirty' AND COLUMN_NAME IN ('tenant_id','active_order_id','writer') AND COLUMN_TYPE='bigint')
           OR (TABLE_NAME='mes_pro_active_order_summary' AND COLUMN_NAME IN ('tenant_id','active_order_id') AND COLUMN_TYPE='bigint')
           OR (TABLE_NAME='mes_pro_active_order_summary' AND COLUMN_NAME='pqc_visible' AND DATA_TYPE='tinyint'))) = 6
  AND (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
       WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_active_order_dirty' AND INDEX_NAME='PRIMARY') = 'tenant_id,active_order_id'
  AND NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_active_order_dirty'
                    AND NON_UNIQUE=0 AND INDEX_NAME <> 'PRIMARY')
THEN 'TARGET_PREFLIGHT_PASS:20261225_mes_pqc_order_specification'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261225_mes_pqc_order_specification:UNSAFE_QUEUE_OR_SUMMARY' END;