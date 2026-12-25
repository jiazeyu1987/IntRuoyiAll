-- release-target-preflight: migrationId=20261223_mes_pqc_in_process_order_read; allowedEnvironments=test,backup,prod
WITH pqc_order_roles AS (
    SELECT r.id AS role_id,r.tenant_id,r.code,t.package_id
    FROM system_role r JOIN system_tenant t ON t.id=r.tenant_id AND t.status=0 AND t.deleted=0
    WHERE r.status=0 AND r.deleted=0 AND BINARY r.code IN ('pqc_permission','pqc_leader_permission')
)
SELECT CASE
  WHEN (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND visible=1 AND (
      (id=900220 AND type=1 AND parent_id=0 AND path='/mes/edhr-batch-processing' AND permission='mes:pro-edhr-batch-processing:query')
      OR (id=991516 AND type=1 AND parent_id=900220 AND path='/mes/edhr-production-execution' AND permission='')
      OR (id=991540 AND type=2 AND parent_id=991516 AND path='/mes/pro/in-process-order'
          AND component='mes/pro/in-process-order/index' AND permission='mes:pro-in-process-order:query')))<>3
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_mes_pqc_in_process_order_read:Invalid in-process order menu or navigation directories'
  WHEN NOT EXISTS (SELECT 1 FROM pqc_order_roles)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_mes_pqc_in_process_order_read:No active PQC roles'
  WHEN EXISTS (SELECT 1 FROM pqc_order_roles GROUP BY tenant_id,code HAVING COUNT(*)>1)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_mes_pqc_in_process_order_read:Duplicate active PQC role in tenant'
  WHEN EXISTS (SELECT 1 FROM pqc_order_roles r LEFT JOIN system_approval_authority_revision a
      ON a.tenant_id=r.tenant_id WHERE a.tenant_id IS NULL)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_mes_pqc_in_process_order_read:Missing PQC tenant authority revision'
  WHEN EXISTS (SELECT 1 FROM pqc_order_roles r LEFT JOIN system_tenant_package p
      ON p.id=r.package_id AND p.deleted=0 AND p.status=0
      WHERE r.package_id NOT IN (-1,0) AND
        CASE WHEN p.id IS NULL OR COALESCE(JSON_VALID(p.menu_ids),0)=0 THEN 1
             ELSE JSON_TYPE(p.menu_ids)<>'ARRAY' END)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_mes_pqc_in_process_order_read:Missing or invalid PQC tenant package'
  ELSE 'TARGET_PREFLIGHT_PASS:20261223_mes_pqc_in_process_order_read' END;
