-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261217_mes_active_order_summary; type=data; riskLevel=medium
-- 仅重算仍在填写列表中可见的已完工订单，不更改订单、检验任务或签名。
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
SELECT ao.tenant_id, ao.id, 0
FROM mes_pro_process_pool_active_order ao
JOIN mes_pro_active_order_summary s ON s.tenant_id = ao.tenant_id AND s.active_order_id = ao.id
WHERE ao.deleted = 0 AND ao.active_status = 'ACTIVE' AND ao.business_status = 'COMPLETED'
  AND (s.production_visible = 1 OR s.pqc_visible = 1)
ON DUPLICATE KEY UPDATE writer = 0;
