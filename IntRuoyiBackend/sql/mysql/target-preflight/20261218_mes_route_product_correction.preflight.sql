-- release-target-preflight: migrationId=20261218_mes_route_product_correction; allowedEnvironments=test,backup,prod
-- The dependency creates the base table. The migration creates the column and index together.
WITH route_columns AS (
    SELECT column_name, column_type, is_nullable, column_default, extra
    FROM information_schema.columns
    WHERE table_schema=DATABASE() AND table_name='mes_pro_route_product_migration'
), route_indexes AS (
    SELECT index_name, column_name, seq_in_index, non_unique, sub_part
    FROM information_schema.statistics
    WHERE table_schema=DATABASE() AND table_name='mes_pro_route_product_migration'
)
SELECT CASE
 WHEN EXISTS (SELECT 1 FROM information_schema.routines
              WHERE routine_schema=DATABASE() AND routine_name='mes_route_correction_20261218'
                AND routine_type='PROCEDURE')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261218_mes_route_product_correction:ROUTINE_CONFLICT'
 WHEN NOT EXISTS (SELECT 1 FROM information_schema.tables
                  WHERE table_schema=DATABASE() AND table_name='mes_pro_route_product_migration'
                    AND table_type='BASE TABLE' AND engine='InnoDB')
      OR (SELECT COUNT(*) FROM route_columns
          WHERE column_name IN ('tenant_id','id') AND column_type='bigint' AND is_nullable='NO') <> 2
      OR NOT EXISTS (SELECT 1 FROM route_indexes WHERE index_name='PRIMARY'
                     GROUP BY index_name HAVING COUNT(*)=1 AND MAX(column_name)='id')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261218_mes_route_product_correction:INVALID_BASE'
 WHEN NOT EXISTS (SELECT 1 FROM route_columns WHERE column_name='correction_id')
      AND EXISTS (SELECT 1 FROM route_indexes WHERE index_name='idx_route_product_correction')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261218_mes_route_product_correction:INDEX_CONFLICT'
 WHEN EXISTS (SELECT 1 FROM route_columns WHERE column_name='correction_id')
      AND (NOT EXISTS (SELECT 1 FROM route_columns WHERE column_name='correction_id'
                       AND column_type='bigint' AND is_nullable='YES' AND column_default IS NULL AND extra='')
           OR NOT EXISTS (SELECT 1 FROM route_indexes WHERE index_name='idx_route_product_correction'
                          GROUP BY index_name HAVING COUNT(*)=3 AND MIN(non_unique)=1 AND COUNT(sub_part)=0
                          AND GROUP_CONCAT(column_name ORDER BY seq_in_index)='tenant_id,correction_id,id'))
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261218_mes_route_product_correction:INVALID_CORRECTION'
 ELSE 'TARGET_PREFLIGHT_PASS:20261218_mes_route_product_correction' END;
