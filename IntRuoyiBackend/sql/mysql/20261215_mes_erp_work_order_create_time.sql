-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260513_kingdee_multi_sync; type=schema; riskLevel=low; requiresTargetPreflight=true
-- Store the ERP-created timestamp with the existing Kingdee production-order mapping.
ALTER TABLE `mes_kingdee_production_order_sync_record`
    ADD COLUMN `source_create_time` datetime DEFAULT NULL COMMENT 'Kingdee ERP source create time';
