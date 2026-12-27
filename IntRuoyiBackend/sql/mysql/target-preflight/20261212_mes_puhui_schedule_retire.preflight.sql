-- release-target-preflight: migrationId=20261212_mes_puhui_schedule_retire; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.tables
   WHERE table_schema = DATABASE()
     AND table_name IN ('system_menu', 'system_role_menu', 'system_tenant_package')) = 3
  AND EXISTS (SELECT 1 FROM system_menu WHERE id = 900120 AND deleted = b'0'
              AND status = 0 AND permission = 'mes:pro-smart-scheduling:query')
  AND EXISTS (SELECT 1 FROM system_menu WHERE id = 900104 AND deleted = b'0'
              AND parent_id = 900120 AND path = '/mes/pro/puhui-schedule'
              AND component = 'mes/pro/puhui-schedule/index'
              AND component_name = 'MesProPuhuiSchedule'
              AND permission = 'mes:pro-puhui-schedule:query')
  AND NOT EXISTS (
    SELECT 1 FROM system_tenant_package WHERE deleted = b'0'
      AND menu_ids IS NOT NULL AND
        CASE WHEN JSON_VALID(menu_ids) THEN JSON_TYPE(menu_ids) <> 'ARRAY' ELSE TRUE END
  )
THEN 'TARGET_PREFLIGHT_PASS:20261212_mes_puhui_schedule_retire'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261212_mes_puhui_schedule_retire' END;
