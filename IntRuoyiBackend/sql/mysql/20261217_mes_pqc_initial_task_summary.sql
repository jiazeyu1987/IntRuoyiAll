-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261217_mes_active_order_summary; type=data; riskLevel=medium
-- 只通知新版汇总器重算有历史追加任务的正式活跃订单，不改检验任务、签名或审批记录。
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
SELECT ao.tenant_id, ao.id, 0
FROM mes_pro_process_pool_active_order ao
WHERE ao.deleted = 0 AND ao.active_status = 'ACTIVE' AND ao.simulated = 0
  AND EXISTS (
    SELECT 1 FROM mes_pqc_inspection_task t
    WHERE t.tenant_id = ao.tenant_id AND t.active_order_id = ao.id AND t.deleted = 0
      AND (t.inspection_group_no <> 1 OR t.round_no <> 1 OR t.business_date <> DATE(ao.joined_at))
  )
ON DUPLICATE KEY UPDATE writer = 0;
