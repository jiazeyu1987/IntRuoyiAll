-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260830_system_user_lifecycle_deactivation; type=schema; riskLevel=medium; requiresTargetPreflight=true
CREATE TABLE bpm_lifecycle_handover (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL, task_id VARCHAR(64) NOT NULL, task_name VARCHAR(255) NOT NULL,
  process_instance_id VARCHAR(64) NOT NULL, previous_user_id BIGINT NOT NULL, previous_name VARCHAR(255) NOT NULL,
  recipient_id BIGINT NOT NULL, recipient_name VARCHAR(255) NOT NULL, document_type VARCHAR(32) NOT NULL,
  document_no VARCHAR(64) NOT NULL, reason VARCHAR(500) NOT NULL, actor_id BIGINT NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_previous (tenant_id,previous_user_id,id), KEY idx_recipient (tenant_id,recipient_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='离职转岗普通 BPM 主管待办交接记录';
