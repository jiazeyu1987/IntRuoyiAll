-- release-target-preflight: migrationId=20261220_mes_work_order_route_pin; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND engine='InnoDB'
       AND table_name IN ('mes_pro_work_order','mes_pro_route_product_migration','mes_pro_route_version',
       'mes_pro_schedule_order','mes_pro_process_pool_active_order','mes_pro_edhr_batch_execution')) <> 6
   OR NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
       AND table_name='mes_pro_route_product_migration' AND column_name='correction_id')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261220_mes_work_order_route_pin:MISSING_DEPENDENCY'
 WHEN EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='mes_pro_work_order_route_pin')
   OR EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
       AND table_name='mes_pro_route_product_migration' AND column_name='future_only')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261220_mes_work_order_route_pin:TARGET_EXISTS'
 ELSE 'TARGET_PREFLIGHT_PASS:20261220_mes_work_order_route_pin' END;
