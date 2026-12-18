-- release-migration: allowedEnvironments=test,backup,prod; type=schema; riskLevel=low
-- 保留现有入口验证行为，已有租户及新租户均显式开启两项验证。
ALTER TABLE system_tenant
    ADD COLUMN production_leader_entry_signature_required BIT(1) NOT NULL DEFAULT b'1' COMMENT '进入生产班长工作台需验证电子签名',
    ADD COLUMN packaging_leader_entry_signature_required BIT(1) NOT NULL DEFAULT b'1' COMMENT '进入包装组长工作台需验证电子签名';
