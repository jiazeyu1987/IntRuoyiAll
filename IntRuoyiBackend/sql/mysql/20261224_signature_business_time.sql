-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260908_system_electronic_signature_t3; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 签名人申报的实际完成时间。NULL 表示未单独申报，历史签署时间和证据不变。
DELIMITER $$
CREATE PROCEDURE migrate_20261224_signature_business_time()
BEGIN
  -- 两张表均须就绪，避免展厅表缺失时只改动其中一张。
  IF (SELECT COUNT(*) FROM information_schema.columns
      WHERE table_schema = DATABASE()
        AND table_name IN ('system_electronic_signature', 'showroom_change_request_signature')
        AND column_name = 'signed_at' AND data_type = 'datetime') <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Both signature tables must have a DATETIME signed_at column';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE()
        AND table_name IN ('system_electronic_signature', 'showroom_change_request_signature')
        AND column_name = 'business_occurred_at'
        AND (column_type <> 'datetime' OR is_nullable <> 'YES' OR column_default IS NOT NULL OR extra <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected business_occurred_at definition; check migration history';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE() AND table_name = 'system_electronic_signature'
        AND column_name = 'business_occurred_at') THEN
    ALTER TABLE `system_electronic_signature`
        ADD COLUMN `business_occurred_at` DATETIME NULL COMMENT '实际完成时间（北京时间）' AFTER `signed_at`;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE() AND table_name = 'showroom_change_request_signature'
        AND column_name = 'business_occurred_at') THEN
    ALTER TABLE `showroom_change_request_signature`
        ADD COLUMN `business_occurred_at` DATETIME NULL COMMENT '实际完成时间（北京时间）' AFTER `signed_at`;
  END IF;
END$$
CALL migrate_20261224_signature_business_time()$$
DROP PROCEDURE migrate_20261224_signature_business_time$$
DELIMITER ;
