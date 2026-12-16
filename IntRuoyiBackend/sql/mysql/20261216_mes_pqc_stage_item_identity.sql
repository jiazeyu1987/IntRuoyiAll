-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261204_mes_pqc_inspection_groups; type=schema; riskLevel=medium
-- One PQC task may be created for each QA item within the same order, process, inspection group and round.
DROP PROCEDURE IF EXISTS migrate_mes_pqc_stage_item_identity;
DELIMITER $$
CREATE PROCEDURE migrate_mes_pqc_stage_item_identity()
BEGIN
  DECLARE v_column_count INT DEFAULT 0;
  DECLARE v_core_column_count INT DEFAULT 0;
  DECLARE v_group_column_count INT DEFAULT 0;
  DECLARE v_item_column_count INT DEFAULT 0;
  DECLARE v_non_unique INT DEFAULT -1;

  SELECT COUNT(*),
         COALESCE(SUM(column_name IN (
           'tenant_id', 'qa_stage_active_order_id', 'regulation_version_id', 'qa_process_id',
           'inspection_rule_key', 'business_date', 'shift_code', 'round_no', 'deleted'
         )), 0),
         COALESCE(SUM(column_name = 'inspection_group_no'), 0),
         COALESCE(SUM(column_name = 'qa_item_code'), 0),
         COALESCE(MAX(non_unique), -1)
    INTO v_column_count, v_core_column_count, v_group_column_count, v_item_column_count, v_non_unique
    FROM information_schema.statistics
   WHERE table_schema = DATABASE()
     AND table_name = 'mes_pqc_inspection_task'
     AND index_name = 'uk_mes_pqc_order_qa_stage';

  IF v_non_unique <> 0 OR v_core_column_count <> 9 OR v_group_column_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'unexpected PQC order/QA stage identity index; schema migration stopped';
  END IF;

  IF v_item_column_count = 0 AND v_column_count = 10 THEN
    ALTER TABLE mes_pqc_inspection_task
      DROP INDEX uk_mes_pqc_order_qa_stage,
      ADD UNIQUE KEY uk_mes_pqc_order_qa_stage
        (tenant_id, qa_stage_active_order_id, regulation_version_id, qa_process_id, qa_item_code,
         inspection_rule_key, business_date, shift_code, round_no, deleted, inspection_group_no);
  ELSEIF v_item_column_count = 1 AND v_column_count = 11 THEN
    -- Already migrated.
    DO 0;
  ELSE
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'unexpected PQC order/QA stage identity index columns; schema migration stopped';
  END IF;
END$$
DELIMITER ;
CALL migrate_mes_pqc_stage_item_identity();
DROP PROCEDURE IF EXISTS migrate_mes_pqc_stage_item_identity;