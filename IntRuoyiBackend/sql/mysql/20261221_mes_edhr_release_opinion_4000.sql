-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260822_mes_edhr_release_final_state_trace,20261126_system_signature_reason_capacity,20260924_gxp_audit_event_v2,20260611_mes_edhr_rejection_revision_flow; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Keep the existing 4,000-character approval opinion intact in each authoritative release record.
DROP PROCEDURE IF EXISTS widen_mes_edhr_release_opinion_columns;
DELIMITER $$
CREATE PROCEDURE widen_mes_edhr_release_opinion_columns()
BEGIN
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND (
      (TABLE_NAME='mes_pro_edhr_release_transaction' AND COLUMN_NAME='approval_opinion' AND COLUMN_TYPE IN ('varchar(500)','varchar(4000)') AND IS_NULLABLE='YES')
      OR (TABLE_NAME='mes_pro_edhr_release_transaction_event' AND COLUMN_NAME='opinion' AND COLUMN_TYPE IN ('varchar(500)','varchar(4000)') AND IS_NULLABLE='YES')
      OR (TABLE_NAME='mes_pro_edhr_release_decision' AND COLUMN_NAME='approval_opinion' AND COLUMN_TYPE IN ('varchar(500)','varchar(4000)') AND IS_NULLABLE='YES')
      OR (TABLE_NAME='mes_pro_edhr_work_task' AND COLUMN_NAME='remark' AND COLUMN_TYPE IN ('varchar(500)','varchar(4000)') AND IS_NULLABLE='YES')
      OR (TABLE_NAME='mes_pro_edhr_work_task' AND COLUMN_NAME='reason' AND COLUMN_TYPE IN ('varchar(500)','text') AND IS_NULLABLE='YES')
  )) <> 5 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Unexpected MES release opinion or work task schema';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='system_electronic_signature' AND COLUMN_NAME='reason'
      AND COLUMN_TYPE IN ('varchar(1000)','varchar(4000)') AND IS_NULLABLE='NO'
      AND CHARACTER_SET_NAME='utf8mb4' AND COLLATION_NAME='utf8mb4_unicode_ci') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Unexpected system_electronic_signature.reason schema';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='gxp_audit_event' AND COLUMN_NAME='reason'
      AND COLUMN_TYPE IN ('varchar(2000)','varchar(4000)') AND IS_NULLABLE='NO'
      AND CHARACTER_SET_NAME='utf8mb4' AND COLLATION_NAME='utf8mb4_unicode_ci') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Unexpected gxp_audit_event.reason schema';
  END IF;

  ALTER TABLE mes_pro_edhr_release_transaction
      MODIFY COLUMN approval_opinion varchar(4000) DEFAULT NULL COMMENT '审批意见';
  ALTER TABLE mes_pro_edhr_release_transaction_event
      MODIFY COLUMN opinion varchar(4000) DEFAULT NULL COMMENT '审批意见';
  ALTER TABLE mes_pro_edhr_release_decision
      MODIFY COLUMN approval_opinion varchar(4000) DEFAULT NULL COMMENT '审批意见';
  -- Completion reasons retain the action prefix as well as the full opinion.
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_edhr_work_task' AND COLUMN_NAME IN ('remark','reason') AND COLUMN_TYPE='varchar(500)') THEN
    ALTER TABLE mes_pro_edhr_work_task
        MODIFY COLUMN remark varchar(4000) DEFAULT NULL COMMENT '任务说明',
        MODIFY COLUMN reason TEXT COMMENT '任务原因';
  END IF;
  IF (SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='system_electronic_signature' AND COLUMN_NAME='reason') < 4000 THEN
    ALTER TABLE system_electronic_signature
        MODIFY COLUMN reason varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
        NOT NULL COMMENT '签名理由';
  END IF;
  IF (SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='gxp_audit_event' AND COLUMN_NAME='reason') < 4000 THEN
    ALTER TABLE gxp_audit_event
        MODIFY COLUMN reason varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
        NOT NULL COMMENT '变更原因';
  END IF;
END$$
DELIMITER ;
CALL widen_mes_edhr_release_opinion_columns();
DROP PROCEDURE widen_mes_edhr_release_opinion_columns;
