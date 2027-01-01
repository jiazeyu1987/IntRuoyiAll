-- release-migration: allowedEnvironments=test,backup,prod; type=schema; riskLevel=low
ALTER TABLE system_tenant
    ADD COLUMN internal_process_reporting_enabled BIT(1) NOT NULL DEFAULT b'0' COMMENT '内部工序报工';
