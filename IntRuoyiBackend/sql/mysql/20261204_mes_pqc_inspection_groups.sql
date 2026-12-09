-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261014_mes_pqc_order_qa_stage_tasks; type=schema; riskLevel=medium
-- Preserve all existing task identities and evidence in group 1. Deploy before the new backend.
DROP PROCEDURE IF EXISTS migrate_mes_pqc_inspection_groups;
DELIMITER $$
CREATE PROCEDURE migrate_mes_pqc_inspection_groups()
BEGIN
  DECLARE v_done INT DEFAULT 0;
  DECLARE v_index VARCHAR(64);
  DECLARE v_columns TEXT;
  DECLARE identity_indexes CURSOR FOR
    SELECT index_name, GROUP_CONCAT(CONCAT('`', column_name, '`') ORDER BY seq_in_index SEPARATOR ',')
    FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'mes_pqc_inspection_task' AND non_unique = 0
    GROUP BY index_name
    HAVING SUM(column_name IN ('active_order_id', 'qa_stage_active_order_id')) > 0
       AND SUM(column_name = 'inspection_group_no') = 0;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_done = 1;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE()
      AND table_name = 'mes_pqc_inspection_task' AND column_name = 'inspection_group_no') THEN
    ALTER TABLE mes_pqc_inspection_task ADD COLUMN inspection_group_no INT NOT NULL DEFAULT 1
      COMMENT '订单检验分组Tab编号，历史记录归第1组' AFTER active_order_id;
    ALTER TABLE mes_pqc_inspection_task ADD CONSTRAINT chk_mes_pqc_inspection_group CHECK (inspection_group_no > 0);
  END IF;
  OPEN identity_indexes;
  index_loop: LOOP
    FETCH identity_indexes INTO v_index, v_columns;
    IF v_done = 1 THEN LEAVE index_loop; END IF;
    SET @pqc_group_ddl = CONCAT('ALTER TABLE mes_pqc_inspection_task DROP INDEX `', v_index,
        '`, ADD UNIQUE KEY `', v_index, '` (', v_columns, ',inspection_group_no)');
    PREPARE pqc_group_stmt FROM @pqc_group_ddl;
    EXECUTE pqc_group_stmt;
    DEALLOCATE PREPARE pqc_group_stmt;
  END LOOP;
  CLOSE identity_indexes;
END$$
DELIMITER ;
CALL migrate_mes_pqc_inspection_groups();
DROP PROCEDURE IF EXISTS migrate_mes_pqc_inspection_groups;
-- Recovery: keep the additive group column and widened identities. Do not roll back the old backend
-- after group > 1 exists: its ungrouped task overlay cannot distinguish those records.
