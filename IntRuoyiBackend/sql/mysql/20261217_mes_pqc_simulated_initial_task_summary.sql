-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261217_mes_pqc_initial_task_summary; type=data; riskLevel=medium
-- 模拟订单与正式订单统一为加入日第 1 组、第 1 轮；只通知汇总器重算受影响的模拟活跃订单。
-- 不修改检验任务、证据、比例或其他业务数据；租户与订单联合定位，重复执行合并同一待同步主键。
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
SELECT ao.tenant_id, ao.id, 0
FROM mes_pro_process_pool_active_order ao
WHERE ao.deleted = 0 AND ao.active_status = 'ACTIVE' AND ao.simulated = 1
  AND EXISTS (
    SELECT 1 FROM mes_pqc_inspection_task t
    WHERE t.tenant_id = ao.tenant_id AND t.active_order_id = ao.id AND t.deleted = 0
      AND (t.inspection_group_no <> 1 OR t.round_no <> 1 OR t.business_date <> DATE(ao.joined_at))
  )
ON DUPLICATE KEY UPDATE writer = 0;
