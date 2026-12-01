-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261015_dcc_preview_reading_session; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Deploy before the matching reading service. Existing integer seconds remain unchanged.
-- Historical sub-second evidence cannot be reconstructed: initialize only its new balance to zero.
ALTER TABLE `dcc_controlled_file_preview_view_session`
  ADD COLUMN `accumulated_remainder_micros` int NOT NULL DEFAULT 0
    COMMENT 'Confirmed sub-second balance, 0 through 999999 microseconds'
    AFTER `accumulated_seconds`,
  ADD CONSTRAINT `chk_dcc_preview_remainder_micros`
    CHECK (`accumulated_remainder_micros` >= 0 AND `accumulated_remainder_micros` < 1000000);
