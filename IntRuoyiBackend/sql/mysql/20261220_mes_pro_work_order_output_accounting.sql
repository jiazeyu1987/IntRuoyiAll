-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260822_mes_edhr_release_final_state_trace; type=schema; riskLevel=low
-- 仅增加可空字段，不回填历史工单，也不变更已生产数量的精度。
DROP PROCEDURE IF EXISTS migrate_mes_pro_work_order_output_accounting;
DELIMITER $$
CREATE PROCEDURE migrate_mes_pro_work_order_output_accounting()
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'mes_pro_work_order'
       AND column_name = 'output_accounting_status'
  ) THEN
    ALTER TABLE mes_pro_work_order
      ADD COLUMN output_accounting_status varchar(16) DEFAULT NULL COMMENT '产量核算状态：RECORDED 已记录，PENDING 待核实';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'mes_pro_work_order'
       AND column_name = 'output_accounting_reason'
  ) THEN
    ALTER TABLE mes_pro_work_order
      ADD COLUMN output_accounting_reason varchar(255) DEFAULT NULL COMMENT '产量核算原因';
  END IF;
END$$
DELIMITER ;
CALL migrate_mes_pro_work_order_output_accounting();
DROP PROCEDURE IF EXISTS migrate_mes_pro_work_order_output_accounting;
