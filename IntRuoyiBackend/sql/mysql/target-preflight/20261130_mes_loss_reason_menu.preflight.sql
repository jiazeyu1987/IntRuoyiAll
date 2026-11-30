-- release-target-preflight: migrationId=20261130_mes_loss_reason_menu; allowedEnvironments=test,backup,prod
WITH craft AS (
  SELECT parent_id, sort FROM system_menu
  WHERE component='mes/pro/craft/index' AND type=2 AND status=0 AND deleted=0
)
SELECT CASE
  WHEN (SELECT COUNT(*) FROM craft)<>1 OR NOT EXISTS (
    SELECT 1 FROM craft c JOIN system_menu d ON d.id=c.parent_id
      JOIN system_menu r ON r.id=d.parent_id
    WHERE d.type=1 AND d.status=0 AND d.deleted=0
      AND r.parent_id=0 AND r.type=1 AND r.status=0 AND r.deleted=0
  ) THEN 'TARGET_PREFLIGHT_BLOCKED:20261130_mes_loss_reason_menu:CRAFT_DIRECTORY'
  WHEN NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='mes:pro-process-pool-team-leader:query' AND status=0 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='mes:pro-process-pool-team-leader:maintain' AND status=0 AND deleted=0)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261130_mes_loss_reason_menu:SOURCE_PERMISSIONS'
  WHEN EXISTS (SELECT 1 FROM system_menu m JOIN craft c WHERE m.id=2026113001
    AND NOT (m.deleted=0 AND m.type=2 AND m.status=0 AND m.visible=1 AND m.parent_id=c.parent_id
      AND m.sort<c.sort AND (m.path <=> '/mes/pro/loss-reason') AND (m.component <=> 'mes/pro/lossreason/index')))
    OR EXISTS (SELECT 1 FROM system_menu WHERE id<>2026113001 AND deleted=0
      AND (component='mes/pro/lossreason/index' OR path='/mes/pro/loss-reason'))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261130_mes_loss_reason_menu:MENU_IDENTITY_OR_ORDER'
  WHEN EXISTS (SELECT 1 FROM system_tenant_package WHERE deleted=0
    AND CASE WHEN COALESCE(JSON_VALID(menu_ids),0)=0 THEN 1 ELSE JSON_TYPE(CAST(menu_ids AS JSON))<>'ARRAY' END)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261130_mes_loss_reason_menu:INVALID_PACKAGE_SCOPE'
  ELSE 'TARGET_PREFLIGHT_PASS:20261130_mes_loss_reason_menu' END;
