-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261217_mes_active_order_summary; type=data; riskLevel=medium
-- 让已有检验填报订单在启动时按工单重新生成含型号规格的汇总。
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
SELECT tenant_id, active_order_id, 0
FROM mes_pro_active_order_summary
WHERE pqc_visible = 1
ON DUPLICATE KEY UPDATE writer = 0;
