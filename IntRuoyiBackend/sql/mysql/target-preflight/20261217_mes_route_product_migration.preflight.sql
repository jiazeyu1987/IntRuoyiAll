-- release-target-preflight: migrationId=20261217_mes_route_product_migration; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND engine='InnoDB'
       AND table_name IN ('mes_pro_route','mes_pro_route_version','mes_pro_route_product','mes_pro_route_product_bom',
          'mes_md_item','mes_md_product_bom','mes_pro_route_dcc_project_binding','dcc_project_code','mes_pro_work_order',
          'mes_pro_process_pool_active_order','mes_pro_schedule_order','mes_pro_edhr_batch_execution',
          'bpm_business_approval_policy','bpm_business_approval_request','system_tenant')) <> 15
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_route_product_migration:MISSING_SOURCE_TABLE'
 WHEN EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
              AND table_name='mes_pro_route_product_migration')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_route_product_migration:TARGET_EXISTS'
 ELSE 'TARGET_PREFLIGHT_PASS:20261217_mes_route_product_migration' END;
