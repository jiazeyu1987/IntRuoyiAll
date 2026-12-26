-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261221_dcc_registration_certificate_form_materials; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 统一审批和签名服务支持 1000 字。仅扩大原驳回原因列，不修改已有审批记录和驳回原因约束。
SET @expand_rejection_opinion = IF(
    (SELECT character_maximum_length FROM information_schema.columns WHERE table_schema = DATABASE()
        AND table_name = 'dcc_registration_certificate_access_request' AND column_name = 'reject_reason') < 1000,
    'ALTER TABLE dcc_registration_certificate_access_request MODIFY COLUMN reject_reason VARCHAR(1000) NULL DEFAULT NULL COMMENT ''Reject reason''',
    'SELECT 1'
);
PREPARE expand_rejection_opinion FROM @expand_rejection_opinion;
EXECUTE expand_rejection_opinion;
DEALLOCATE PREPARE expand_rejection_opinion;
