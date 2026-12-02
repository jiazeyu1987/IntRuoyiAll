-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260825_mes_stage1_simulation_metadata; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Preserve historical signature IDs. Only P1 simulation events do not claim a unique signature.
ALTER TABLE mes_pro_process_pool_event
    DROP INDEX uk_mes_pro_process_pool_event_signature,
    ADD COLUMN checked_signature_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN simulated AND BINARY simulation_stage = 'STAGE1'
            AND ((BINARY event_type = 'PRODUCTION_SUBMIT' AND BINARY template_type = 'SIMULATED_PRODUCTION_SUBMIT')
              OR (BINARY event_type = 'PQC_INSPECTION' AND BINARY template_type = 'SIMULATED_PQC_INSPECTION'))
          THEN NULL ELSE signature_id END
    ) VIRTUAL,
    ADD UNIQUE KEY uk_mes_pro_process_pool_event_signature (tenant_id, checked_signature_id, deleted);
