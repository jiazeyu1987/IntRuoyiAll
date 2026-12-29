-- release-target-preflight: migrationId=20261214_mes_production_order_display_name; allowedEnvironments=test,backup,prod
SELECT CASE
  WHEN NOT EXISTS (
    SELECT 1 FROM system_menu
    WHERE id=5530 AND parent_id=991511 AND type=2 AND status=0 AND deleted=b'0'
      AND path='/mes/pro/work-order' AND component='mes/pro/workorder/index'
      AND BINARY name IN (BINARY '生产工单', BINARY '生产订单')
  ) THEN 'TARGET_PREFLIGHT_BLOCKED:20261214_mes_production_order_display_name:MENU_IDENTITY_CHANGED'
  WHEN NOT EXISTS (
    SELECT 1 FROM system_dict_type
    WHERE id=2027 AND type='mes_pro_work_order_status' AND status=0 AND deleted=b'0'
      AND BINARY name IN (BINARY 'MES 生产工单状态', BINARY 'MES 生产订单状态')
  ) THEN 'TARGET_PREFLIGHT_BLOCKED:20261214_mes_production_order_display_name:DICTIONARY_IDENTITY_CHANGED'
  ELSE 'TARGET_PREFLIGHT_PASS:20261214_mes_production_order_display_name'
END;
