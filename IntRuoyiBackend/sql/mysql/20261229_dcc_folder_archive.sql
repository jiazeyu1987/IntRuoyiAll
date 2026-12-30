-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261104_dcc_independent_libraries; type=schema; riskLevel=medium
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS migrate_dcc_folder_archive;
DELIMITER $$
CREATE PROCEDURE migrate_dcc_folder_archive()
BEGIN
 IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='dcc_project_folder' AND column_name='in_archive') THEN
  ALTER TABLE dcc_project_folder ADD COLUMN in_archive BIT NOT NULL DEFAULT b'0' COMMENT '位于作废文件夹，独立于文件状态';
 END IF;
END$$
DELIMITER ;
CALL migrate_dcc_folder_archive();
DROP PROCEDURE migrate_dcc_folder_archive;
