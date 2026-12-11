-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261102_dcc_controlled_import_edit_permissions; type=data; riskLevel=medium
-- Narrow only tenant 163's existing role dcc_20261203_910233 (文控——受控浏览上传).
-- No new menus or package grants: the tenant package must already include DCC browse/import.
-- Preserve role identity, user membership, project/category ACLs and all controlled-file history.
SET NAMES utf8mb4;
DELIMITER $$
CREATE PROCEDURE migrate_dcc_browse_upload_role_20261210()
BEGIN
 DECLARE target_role BIGINT;
 DECLARE target_package BIGINT;
 DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
 START TRANSACTION;
 IF (SELECT COUNT(*) FROM system_role WHERE tenant_id=163 AND BINARY code=BINARY 'dcc_20261203_910233'
      AND BINARY name=BINARY '文控——受控浏览上传' AND status=0 AND deleted=b'0')<>1 THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Exact tenant-163 browse/upload role missing or ambiguous';
 END IF;
 SELECT id INTO target_role FROM system_role WHERE tenant_id=163 AND BINARY code=BINARY 'dcc_20261203_910233'
      AND BINARY name=BINARY '文控——受控浏览上传' AND status=0 AND deleted=b'0' FOR UPDATE;
 IF (SELECT COUNT(*) FROM system_menu WHERE deleted=b'0' AND status=0 AND
     ((id=6800 AND type=1) OR (id=6807 AND parent_id=6800 AND permission='dcc:controlled-file:query')
      OR (id=605072130 AND parent_id=6800 AND permission='dcc:controlled-file:import')))<>3 THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Exact DCC browse/import menu definitions missing';
 END IF;
 IF (SELECT COUNT(DISTINCT menu_id) FROM system_role_menu WHERE tenant_id=163 AND role_id=target_role
      AND deleted=b'0' AND menu_id IN (6800,6807,605072130))<>3 THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Browse/upload role must already hold DCC root, browse and import';
 END IF;
 SELECT package_id INTO target_package FROM system_tenant WHERE id=163 AND deleted=b'0' FOR UPDATE;
 IF target_package IS NULL OR NOT EXISTS(SELECT 1 FROM system_tenant_package WHERE id=target_package AND deleted=b'0'
      AND JSON_VALID(menu_ids) AND JSON_CONTAINS(menu_ids,'6800','$')
      AND JSON_CONTAINS(menu_ids,'6807','$') AND JSON_CONTAINS(menu_ids,'605072130','$')) THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Tenant package does not authorize existing DCC browse/import menus';
 END IF;
 UPDATE system_role_menu SET deleted=b'1',updater='dcc-browse-upload-20261210',update_time=NOW()
 WHERE tenant_id=163 AND role_id=target_role AND deleted=b'0' AND menu_id NOT IN (6800,6807,605072130);
 COMMIT;
END$$
DELIMITER ;
CALL migrate_dcc_browse_upload_role_20261210();
DROP PROCEDURE migrate_dcc_browse_upload_role_20261210;
