-- release-target-preflight: migrationId=20261218_mes_route_product_correction; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
         AND table_name='mes_pro_route_product_migration' AND engine='InnoDB')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261218_mes_route_product_correction:MISSING_MIGRATION_TABLE'
 WHEN EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
         AND table_name='mes_pro_route_product_migration' AND column_name='correction_id')
   OR EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
         AND table_name='mes_pro_route_product_migration' AND index_name='idx_route_product_correction')
   OR EXISTS (SELECT 1 FROM information_schema.routines WHERE routine_schema=DATABASE()
         AND routine_name='mes_route_correction_20261218')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261218_mes_route_product_correction:TARGET_EXISTS'
 ELSE 'TARGET_PREFLIGHT_PASS:20261218_mes_route_product_correction' END;
