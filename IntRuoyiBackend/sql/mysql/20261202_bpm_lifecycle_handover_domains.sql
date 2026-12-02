-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261202_bpm_lifecycle_handover; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Existing rows are ordinary BPM handovers; retain them and mark that provenance explicitly.
ALTER TABLE bpm_lifecycle_handover ADD COLUMN source_type VARCHAR(24) NOT NULL DEFAULT 'BPM';
ALTER TABLE bpm_lifecycle_handover MODIFY COLUMN process_instance_id VARCHAR(64) NULL;
