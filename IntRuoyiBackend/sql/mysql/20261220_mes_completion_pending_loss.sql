-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260822_mes_process_pool_active_order_completion_receipt; type=schema; riskLevel=medium
-- PENDING 回执仅保留已知的逐笔事实，不用 0 或 false 猜测整单损耗。原有回执值不变。
ALTER TABLE `mes_pro_process_pool_active_order_completion_receipt`
    MODIFY COLUMN `has_actual_loss` bit(1) DEFAULT NULL COMMENT '整单是否存在实际损耗；PENDING 待核实为空',
    MODIFY COLUMN `loss_quantity` decimal(24,6) DEFAULT NULL COMMENT '整单实际损耗数量；PENDING 待核实为空',
    MODIFY COLUMN `loss_report_status` varchar(32) NOT NULL COMMENT '损耗回填状态：SUCCESS/NOT_REQUIRED/PENDING';
