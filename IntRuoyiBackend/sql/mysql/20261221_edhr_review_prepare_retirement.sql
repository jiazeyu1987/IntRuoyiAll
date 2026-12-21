-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261022_edhr_approval_release_runtime; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Append-only. The original approval preview, evidence and successful receipts stay immutable.
CREATE TABLE IF NOT EXISTS bpm_edhr_review_prepare_retirement (
  tenant_id BIGINT NOT NULL,
  prepare_id CHAR(36) NOT NULL,
  actor_id BIGINT NOT NULL,
  source_task_id VARCHAR(64) NOT NULL,
  idempotency_key CHAR(36) NOT NULL,
  retired_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (tenant_id, prepare_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
