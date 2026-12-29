-- release-target-preflight: migrationId=20261221_mes_release_rehearsal_config; allowedEnvironments=test,backup,prod
-- 与原迁移一致。没有目标租户时不写入，有既有配置时只验证，不覆盖。
SELECT CASE
 WHEN (SELECT COUNT(*) FROM system_tenant t
        WHERE t.deleted=b'0' AND BINARY t.name=BINARY '测试A') > 1
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261221_mes_release_rehearsal_config:AMBIGUOUS_TENANT'
 WHEN (SELECT COUNT(*) FROM system_tenant t JOIN infra_tenant_config c ON c.tenant_id=t.id
        WHERE t.deleted=b'0' AND BINARY t.name=BINARY '测试A'
          AND c.deleted=b'0' AND c.config_key='mes.release.rehearsal.inspection-required') > 1
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261221_mes_release_rehearsal_config:DUPLICATE_CONFIG'
 WHEN EXISTS (SELECT 1 FROM system_tenant t JOIN infra_tenant_config c ON c.tenant_id=t.id
        WHERE t.deleted=b'0' AND BINARY t.name=BINARY '测试A'
          AND c.deleted=b'0' AND c.config_key='mes.release.rehearsal.inspection-required'
          AND (c.value IS NULL OR BINARY c.value NOT IN ('true','false')))
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261221_mes_release_rehearsal_config:INVALID_VALUE'
 ELSE 'TARGET_PREFLIGHT_PASS:20261221_mes_release_rehearsal_config' END;
