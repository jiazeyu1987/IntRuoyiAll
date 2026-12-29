-- release-target-preflight: migrationId=20261221_mes_completed_order_picker_summary; allowedEnvironments=test,backup,prod
-- The schema dependency creates the queue. Upserts must coalesce only within one tenant and order.
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_active_order_dirty'
     AND COLUMN_NAME IN ('tenant_id','active_order_id','writer') AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') = 3
  AND (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)
       FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='mes_pro_active_order_dirty' AND INDEX_NAME='PRIMARY') = 'tenant_id,active_order_id'
  AND NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
                  AND TABLE_NAME='mes_pro_active_order_dirty' AND NON_UNIQUE=0 AND INDEX_NAME <> 'PRIMARY')
  AND NOT EXISTS (
SELECT 1
FROM mes_pro_process_pool_active_order ao
JOIN mes_pro_active_order_summary s ON s.tenant_id = ao.tenant_id AND s.active_order_id = ao.id
WHERE ao.deleted = 0 AND ao.active_status = 'ACTIVE' AND ao.business_status = 'COMPLETED'
  AND (s.production_visible = 1 OR s.pqc_visible = 1)
  AND (ao.tenant_id IS NULL OR ao.id IS NULL)
  )
THEN 'TARGET_PREFLIGHT_PASS:20261221_mes_completed_order_picker_summary'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261221_mes_completed_order_picker_summary:UNSAFE_QUEUE_OR_ORDER_KEY' END;
