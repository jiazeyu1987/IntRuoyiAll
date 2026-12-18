-- release-target-preflight: migrationId=20261217_mes_route_product_migration_policy; allowedEnvironments=backup,prod
SELECT CASE
 WHEN (SELECT COUNT(*) FROM system_tenant t WHERE t.deleted=b'0' AND t.status=0 AND EXISTS (
        SELECT 1 FROM act_re_procdef d WHERE d.TENANT_ID_=CAST(t.id AS CHAR)
          AND d.KEY_='mes-route-batch-change-approval-v1'))=0
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_route_product_migration_policy:INVALID_TENANT_SCOPE'
 WHEN EXISTS (SELECT 1 FROM system_tenant t WHERE t.deleted=b'0' AND t.status=0 AND EXISTS (
        SELECT 1 FROM act_re_procdef d WHERE d.TENANT_ID_=CAST(t.id AS CHAR)
          AND d.KEY_='mes-route-batch-change-approval-v1')
      AND (SELECT COUNT(*) FROM act_re_procdef d
           JOIN bpm_process_definition_info i ON i.process_definition_id=d.ID_ AND i.tenant_id=t.id AND i.deleted=b'0'
           WHERE d.TENANT_ID_=CAST(t.id AS CHAR) AND d.KEY_='mes-route-batch-change-approval-v1'
             AND d.SUSPENSION_STATE_=1 AND d.VERSION_=(SELECT MAX(v.VERSION_) FROM act_re_procdef v
                 WHERE v.TENANT_ID_=d.TENANT_ID_ AND v.KEY_=d.KEY_))<>1)
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_route_product_migration_policy:BATCH_APPROVAL_NOT_DEPLOYED_OR_INACTIVE'
 WHEN EXISTS (SELECT 1 FROM system_tenant t JOIN bpm_business_approval_policy p ON p.tenant_id=t.id
      WHERE t.deleted=b'0' AND t.status=0 AND EXISTS (
        SELECT 1 FROM act_re_procdef d WHERE d.TENANT_ID_=CAST(t.id AS CHAR)
          AND d.KEY_='mes-route-batch-change-approval-v1')
        AND p.deleted=b'0' AND p.data_domain='MES' AND p.system_code='MES'
        AND p.object_type='ROUTE_PRODUCT_MIGRATION' AND p.action_code='PUBLISH' AND p.object_state='DRAFT')
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_route_product_migration_policy:POLICY_CONFLICT'
 ELSE 'TARGET_PREFLIGHT_PASS:20261217_mes_route_product_migration_policy' END;
