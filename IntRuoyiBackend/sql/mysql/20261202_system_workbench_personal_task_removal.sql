-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261009_system_workbench_visibility_stable_keys; type=schema; riskLevel=medium
ALTER TABLE system_profile_workbench_task_visibility
    ADD COLUMN removed_at DATETIME NULL COMMENT '从本人工作台永久移除的时间';
