-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261105_dcc_library_role_permissions; type=schema; riskLevel=medium
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS dcc_qms_folder_download_grant (
 tenant_id bigint NOT NULL,
 folder_id bigint NOT NULL,
 subject_type varchar(8) NOT NULL,
 subject_id bigint NOT NULL,
 granted_by bigint NOT NULL COMMENT '本次授权的有效文控用户编号',
 granted_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '本次授权时间',
 PRIMARY KEY (tenant_id,folder_id,subject_type,subject_id),
 KEY idx_qms_grant_subject (tenant_id,subject_type,subject_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='QMS文件夹查看下载授权';
