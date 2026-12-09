-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260805_mes_pqc_process_inspection_aggregate_runtime_closure; type=schema; riskLevel=medium
-- EDHR-012: bound completion locking reads to the active order instead of a tenant scan.
-- id is the implicit InnoDB secondary-index suffix and completes the existing ORDER BY.
DROP PROCEDURE IF EXISTS ensure_edhr012_aggregate_order_index;
DELIMITER $$
CREATE PROCEDURE ensure_edhr012_aggregate_order_index()
BEGIN
  DECLARE actual_columns TEXT;
  DECLARE invalid_parts INT;
  SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',') INTO actual_columns
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'mes_pqc_process_inspection_aggregate_detail'
      AND index_name = 'idx_mes_pqc_aggregate_active_order';
  SELECT COUNT(*) INTO invalid_parts FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'mes_pqc_process_inspection_aggregate_detail'
      AND index_name = 'idx_mes_pqc_aggregate_active_order'
      AND (non_unique <> 1 OR sub_part IS NOT NULL OR index_type <> 'BTREE' OR is_visible <> 'YES' OR collation <> 'A');
  IF actual_columns IS NULL THEN
    ALTER TABLE mes_pqc_process_inspection_aggregate_detail
      ADD INDEX idx_mes_pqc_aggregate_active_order
      (tenant_id, active_order_id, deleted, route_process_id, process_id, sample_no, item_code);
  ELSEIF invalid_parts > 0 OR actual_columns <> 'tenant_id,active_order_id,deleted,route_process_id,process_id,sample_no,item_code' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'EDHR-012 aggregate active-order index definition mismatch';
  END IF;
END$$
DELIMITER ;
CALL ensure_edhr012_aggregate_order_index();
DROP PROCEDURE ensure_edhr012_aggregate_order_index;
