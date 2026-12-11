-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260930_dcc_b_project_attributes_folders,20260911_dcc_project_access_rule,20261104_dcc_independent_libraries; type=data; riskLevel=medium
-- Run with project maintenance writes paused. Only explicit, unique USER OWNER facts are copied.
-- Projects with no recorded leader and no OWNER stay unconfigured; configure them explicitly in the UI.
DROP PROCEDURE IF EXISTS migrate_dcc_project_single_leader;
DELIMITER $$
CREATE PROCEDURE migrate_dcc_project_single_leader()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    RESIGNAL;
  END;
  START TRANSACTION;
  IF EXISTS (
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
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='DCC_LEADER_CONFLICT: repair multiple/group/timed/invalid/mismatched OWNER in project UI';
  END IF;
  UPDATE dcc_project_code p
  JOIN dcc_project_access_rule r ON r.tenant_id=p.tenant_id AND r.dcc_project_code_id=p.id
    AND r.deleted=b'0' AND r.access_level='OWNER'
  JOIN system_users u ON u.id=r.subject_id AND u.tenant_id=p.tenant_id AND u.deleted=b'0' AND u.status=0
  SET p.project_leader_user_id=u.id, p.project_leader=u.nickname
  WHERE p.deleted=b'0' AND p.status='ENABLE' AND p.library_scope='PROJECT'
    AND (NOT (p.project_leader_user_id <=> u.id) OR NOT (p.project_leader <=> u.nickname));
  COMMIT;
END$$
DELIMITER ;
CALL migrate_dcc_project_single_leader();
DROP PROCEDURE migrate_dcc_project_single_leader;
