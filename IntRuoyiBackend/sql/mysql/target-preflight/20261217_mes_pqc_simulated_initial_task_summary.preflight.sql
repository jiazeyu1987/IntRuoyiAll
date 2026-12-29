-- release-target-preflight: migrationId=20261217_mes_pqc_simulated_initial_task_summary; allowedEnvironments=test,backup,prod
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
WHERE ao.deleted = 0 AND ao.active_status = 'ACTIVE' AND ao.simulated = 1
  AND EXISTS (
    SELECT 1 FROM mes_pqc_inspection_task t
    WHERE t.tenant_id = ao.tenant_id AND t.active_order_id = ao.id AND t.deleted = 0
      AND (t.inspection_group_no <> 1 OR t.round_no <> 1 OR t.business_date <> DATE(ao.joined_at))
  )
  AND (ao.tenant_id IS NULL OR ao.id IS NULL)
  )
THEN 'TARGET_PREFLIGHT_PASS:20261217_mes_pqc_simulated_initial_task_summary'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_pqc_simulated_initial_task_summary:UNSAFE_QUEUE_OR_ORDER_KEY' END;
