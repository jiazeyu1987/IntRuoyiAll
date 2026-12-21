-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261112_tenant_kingdee_configuration; type=data; riskLevel=medium
-- 不写平台模板，不改变已配置的值；正式审批始终执行原有检查。
INSERT INTO infra_tenant_config
  (tenant_id, category, type, name, config_key, value, visible, remark, creator, updater)
SELECT t.id, 'mes', 1, '放行演练必检限制', 'mes.release.rehearsal.inspection-required', 'true', b'1',
       '开启：仅可按正式规则放行。关闭：测试模式下允许独立的生产、上市签名演练，不产生正式放行。',
       'release-rehearsal', 'release-rehearsal'
FROM system_tenant t
WHERE t.deleted=b'0' AND BINARY t.name=BINARY '测试A'
  AND NOT EXISTS (SELECT 1 FROM infra_tenant_config c WHERE c.tenant_id=t.id AND c.deleted=b'0'
                  AND c.config_key='mes.release.rehearsal.inspection-required');
