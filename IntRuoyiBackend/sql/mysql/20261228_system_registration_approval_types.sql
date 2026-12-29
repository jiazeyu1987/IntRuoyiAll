-- release-migration: allowedEnvironments=test,backup,prod; type=schema; riskLevel=high; requiresTargetPreflight=true; applyOrder=1
-- Existing managers must be assigned explicitly. NULL never grants approval.
ALTER TABLE system_user_role ADD COLUMN registration_types VARCHAR(32) NULL COMMENT '注册证审批类型，逗号分隔 DOMESTIC/CE/FDA';
