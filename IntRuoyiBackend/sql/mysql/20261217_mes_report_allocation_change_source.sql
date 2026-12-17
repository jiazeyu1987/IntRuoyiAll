-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260809_mes_process_pool_report_shared_allocation; type=schema; riskLevel=low
ALTER TABLE `mes_pro_process_pool_report_allocation_adjustment_audit`
    MODIFY COLUMN `change_source` varchar(32) NOT NULL COMMENT '变更来源：INITIAL_BASELINE/FIFO/MANUAL/ORDER_CHANGE/QUANTITY_CORRECTION/REPORT_CORRECTION';
