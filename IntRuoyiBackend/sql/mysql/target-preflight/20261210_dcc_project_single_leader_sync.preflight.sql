-- release-target-preflight: migrationId=20261210_dcc_project_single_leader_sync; allowedEnvironments=test,backup,prod
-- Same conflict predicate as the migration; no data changes.
SELECT CASE WHEN EXISTS (
    SELECT 1 FROM dcc_project_code p
    LEFT JOIN (
      SELECT tenant_id, dcc_project_code_id, COUNT(*) AS owner_count
      FROM dcc_project_access_rule WHERE deleted=b'0' AND access_level='OWNER'
      GROUP BY tenant_id, dcc_project_code_id
    ) c ON c.tenant_id=p.tenant_id AND c.dcc_project_code_id=p.id
    LEFT JOIN dcc_project_access_rule r ON r.tenant_id=p.tenant_id AND r.dcc_project_code_id=p.id
      AND r.deleted=b'0' AND r.access_level='OWNER'
    LEFT JOIN system_users u ON u.id=r.subject_id AND u.tenant_id=p.tenant_id AND u.deleted=b'0'
    WHERE p.deleted=b'0' AND p.status='ENABLE' AND p.library_scope='PROJECT'
      AND (c.owner_count IS NOT NULL OR p.project_leader_user_id IS NOT NULL)
      AND (COALESCE(c.owner_count,0)<>1 OR r.subject_type<>'USER' OR r.active<>b'1'
        OR r.valid_from IS NOT NULL OR r.expire_time IS NOT NULL OR u.id IS NULL OR u.status<>0
        OR (p.project_leader_user_id IS NOT NULL AND p.project_leader_user_id<>r.subject_id))
) THEN 'TARGET_PREFLIGHT_BLOCKED:20261210_dcc_project_single_leader_sync:OWNER_CONFLICT' ELSE 'TARGET_PREFLIGHT_PASS:20261210_dcc_project_single_leader_sync' END;
