-- release-target-preflight: migrationId=20261221_edhr_review_prepare_retirement; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()
     AND table_name IN ('bpm_approval_review_prepare','bpm_approval_review_receipt'))=2
  AND (NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
          AND table_name='bpm_edhr_review_prepare_retirement')
    OR ((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()
          AND table_name='bpm_edhr_review_prepare_retirement' AND is_nullable='NO'
          AND column_name IN ('tenant_id','prepare_id','actor_id','source_task_id','idempotency_key','retired_at'))=6
        AND (SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
          WHERE table_schema=DATABASE() AND table_name='bpm_edhr_review_prepare_retirement'
            AND index_name='PRIMARY')='tenant_id,prepare_id'))
THEN 'TARGET_PREFLIGHT_PASS:20261221_edhr_review_prepare_retirement' ELSE 'TARGET_PREFLIGHT_BLOCKED:20261221_edhr_review_prepare_retirement' END;
