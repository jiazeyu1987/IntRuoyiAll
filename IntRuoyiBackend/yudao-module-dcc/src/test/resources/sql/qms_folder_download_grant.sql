CREATE TABLE IF NOT EXISTS dcc_qms_folder_download_grant (tenant_id bigint NOT NULL,folder_id bigint NOT NULL,subject_type varchar(8) NOT NULL,subject_id bigint NOT NULL,granted_by bigint NOT NULL,granted_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,PRIMARY KEY(tenant_id,folder_id,subject_type,subject_id));
CREATE TABLE IF NOT EXISTS system_dept (id bigint PRIMARY KEY, tenant_id bigint NOT NULL, name varchar(64), status int NOT NULL, deleted bit NOT NULL);
DELETE FROM dcc_qms_folder_download_grant;
DELETE FROM system_dept;
INSERT INTO system_dept(id,tenant_id,name,status,deleted) VALUES(7,1,'评审部',0,0),(8,1,'生产部',0,0),(9,2,'其他租户',0,0);
INSERT INTO system_users(id,tenant_id,username,canonical_username,nickname,dept_id,status,deleted) VALUES
  (99,1,'dc','dc','文控测试',8,0,0),(100,1,'reader','reader','接收人',7,0,0),(101,2,'other','other','其他租户',7,0,0);
