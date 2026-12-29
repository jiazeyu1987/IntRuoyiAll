-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=schema; riskLevel=medium
-- No historical backfill: remarks and update times are not approval evidence.
CREATE TABLE IF NOT EXISTS mes_pro_feedback_approval_event (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 feedback_id BIGINT NOT NULL,
 action VARCHAR(20) NOT NULL,
 actor_id BIGINT NOT NULL,
 acted_at DATETIME NOT NULL,
 reason VARCHAR(2000) NULL,
 signature_evidence_hash VARCHAR(128) NULL,
 tenant_id BIGINT NOT NULL,
 creator VARCHAR(64) DEFAULT '',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updater VARCHAR(64) DEFAULT '',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 deleted BIT(1) NOT NULL DEFAULT b'0',
 KEY idx_feedback_event (tenant_id, feedback_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
