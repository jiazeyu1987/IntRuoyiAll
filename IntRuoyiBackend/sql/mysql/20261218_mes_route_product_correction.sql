-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261217_mes_route_product_migration; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 只增加整单归属，不更新历史迁移单或产品配置。
DELIMITER $$
CREATE PROCEDURE mes_route_correction_20261218()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='mes_pro_route_product_migration' AND column_name='correction_id') THEN
    ALTER TABLE mes_pro_route_product_migration
      ADD COLUMN correction_id BIGINT NULL COMMENT '无BOM归属纠正首行ID，普通迁移为空',
      ADD INDEX idx_route_product_correction (tenant_id,correction_id,id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='mes_pro_route_product_migration' AND column_name='correction_id'
      AND column_type='bigint' AND is_nullable='YES' AND column_default IS NULL AND extra='')
    OR NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
      AND table_name='mes_pro_route_product_migration' AND index_name='idx_route_product_correction'
      GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index)='tenant_id,correction_id,id'
      AND MIN(non_unique)=1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Unexpected route correction schema';
  END IF;
END$$
DELIMITER ;
CALL mes_route_correction_20261218();
DROP PROCEDURE mes_route_correction_20261218;
