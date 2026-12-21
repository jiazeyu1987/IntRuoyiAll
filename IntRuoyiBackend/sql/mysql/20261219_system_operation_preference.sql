-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=schema; riskLevel=medium
CREATE TABLE IF NOT EXISTS `system_operation_preference` (
    `tenant_id` bigint NOT NULL COMMENT '当前访问租户',
    `login_tenant_id` bigint NOT NULL COMMENT '登录租户',
    `user_id` bigint NOT NULL COMMENT '登录用户',
    `pref_key` varchar(180) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `pref_value` text NOT NULL,
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`tenant_id`, `login_tenant_id`, `user_id`, `pref_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人操作偏好，不作为业务数据或授权依据';
