CREATE TABLE IF NOT EXISTS `dcc_file_directory` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `parent_id` BIGINT NULL,
  `code` VARCHAR(64) NOT NULL,
  `name` VARCHAR(128) NOT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `sort` INT NOT NULL DEFAULT 0,
  `remark` VARCHAR(255) NULL,
  `access_rule_manually_bound` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_directory_access_rule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `directory_id` BIGINT NOT NULL,
  `subject_type` VARCHAR(32) NOT NULL,
  `subject_id` BIGINT NOT NULL,
  `can_query` TINYINT NOT NULL DEFAULT 0,
  `can_preview` TINYINT NOT NULL DEFAULT 0,
  `can_download` TINYINT NOT NULL DEFAULT 0,
  `active` TINYINT NOT NULL DEFAULT 1,
  `change_reason` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_file_category` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `code` VARCHAR(64) NOT NULL,
  `name` VARCHAR(128) NOT NULL,
  `parent_id` BIGINT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `sort` INT NOT NULL DEFAULT 0,
  `source` VARCHAR(32) NOT NULL,
  `remark` VARCHAR(255) NULL,
  `description` VARCHAR(255) NULL,
  `lifecycle_stage` VARCHAR(32) NOT NULL,
  `file_type_taxonomy_id` BIGINT NULL,
  `approval_source_mode` VARCHAR(32) NOT NULL,
  `distribution_required` TINYINT NOT NULL DEFAULT 0,
  `training_required` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_file_category_tenant_code` UNIQUE (`tenant_id`, `code`),
  KEY `idx_dcc_file_category_taxonomy` (`tenant_id`, `file_type_taxonomy_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_file_category_match_rule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `match_text` VARCHAR(255) NOT NULL,
  `match_type` VARCHAR(32) NOT NULL DEFAULT 'CONTAINS',
  `weight` INT NOT NULL DEFAULT 0,
  `active` TINYINT NOT NULL DEFAULT 1,
  `remark` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_file_category_match_rule_unique` (`tenant_id`, `category_id`, `match_text`, `match_type`, `deleted`),
  KEY `idx_dcc_file_category_match_rule_category` (`tenant_id`, `category_id`, `active`, `deleted`),
  KEY `idx_dcc_file_category_match_rule_type` (`tenant_id`, `match_type`, `active`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_file_type_taxonomy` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `parent_id` BIGINT NOT NULL DEFAULT 0,
  `level_no` TINYINT NOT NULL,
  `code` VARCHAR(64) NOT NULL,
  `name` VARCHAR(128) NOT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `sort` INT NOT NULL DEFAULT 0,
  `remark` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_file_type_taxonomy_tenant_code_deleted` UNIQUE (`tenant_id`, `code`, `deleted`),
  CONSTRAINT `uk_dcc_file_type_taxonomy_sibling_name_deleted` UNIQUE (`tenant_id`, `parent_id`, `name`, `deleted`),
  KEY `idx_dcc_file_type_taxonomy_parent` (`tenant_id`, `parent_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_file_category_permission_rule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `action_type` VARCHAR(32) NOT NULL,
  `subject_type` VARCHAR(32) NOT NULL,
  `subject_id` BIGINT NOT NULL,
  `scope_type` VARCHAR(32) NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `remark` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_category_view_matrix_rule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `excel_file_name` VARCHAR(255) NULL,
  `excel_row_no` INT NULL,
  `excel_column_letter` VARCHAR(16) NULL,
  `subject_label` VARCHAR(255) NULL,
  `subject_top_header` VARCHAR(128) NULL,
  `subject_sub_header` VARCHAR(128) NULL,
  `marker` VARCHAR(8) NULL,
  `scope_type` VARCHAR(32) NOT NULL,
  `subject_type` VARCHAR(32) NOT NULL,
  `subject_id` BIGINT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `remark` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_file_category_distribution_rule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `department_id` BIGINT NOT NULL,
  `distribution_medium` VARCHAR(32) NOT NULL DEFAULT 'PUBLIC_FOLDER',
  `active` TINYINT NOT NULL DEFAULT 1,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_category_distribution_department` UNIQUE (`category_id`, `department_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_file_category_training_rule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `department_id` BIGINT NOT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_admin_full_config_managed_scope` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_codes_json` LONGTEXT NOT NULL,
  `directory_paths_json` LONGTEXT NOT NULL,
  `approval_position_codes_json` LONGTEXT NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_admin_full_config_scope_tenant` UNIQUE (`tenant_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_category_directory_binding` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `directory_id` BIGINT NOT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_category_directory_binding` UNIQUE (`category_id`, `directory_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_approval_position` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `code` VARCHAR(64) NOT NULL,
  `name` VARCHAR(128) NOT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `source` VARCHAR(32) NOT NULL,
  `remark` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_approval_position_tenant_code` UNIQUE (`tenant_id`, `code`)
);

CREATE TABLE IF NOT EXISTS `dcc_position_assignment` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `position_id` BIGINT NOT NULL,
  `assignment_type` VARCHAR(32) NOT NULL,
  `system_post_id` BIGINT NULL,
  `user_id` BIGINT NULL,
  `role_id` BIGINT NULL,
  `post_id` BIGINT NULL,
  `department_id` BIGINT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `change_reason` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_category_approval_route` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `action_type` VARCHAR(32) NOT NULL DEFAULT 'LEGACY',
  `version_no` INT NOT NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `effective_time` DATETIME NULL,
  `remark` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_category_route_action_version` (`category_id`, `action_type`, `version_no`)
);

CREATE TABLE IF NOT EXISTS `dcc_category_approval_route_node` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `route_id` BIGINT NOT NULL,
  `stage_no` INT NOT NULL,
  `stage_code` VARCHAR(64) NULL,
  `stage_name` VARCHAR(128) NOT NULL,
  `stage_order` INT NULL,
  `candidate_source_type` VARCHAR(32) NOT NULL,
  `candidate_source_id` BIGINT NULL,
  `candidate_source_ids` VARCHAR(1000) NULL,
  `approve_method` VARCHAR(32) NOT NULL,
  `approve_ratio` INT NULL,
  `require_all_approvals` TINYINT NOT NULL DEFAULT 0,
  `required` TINYINT NOT NULL DEFAULT 1,
  `sort` INT NOT NULL DEFAULT 0,
  `stage_type` VARCHAR(32) NULL,
  `subject_label` VARCHAR(255) NULL,
  `marker` VARCHAR(32) NULL,
  `subject_type` VARCHAR(32) NULL,
  `subject_id` BIGINT NULL,
  `subject_name` VARCHAR(255) NULL,
  `subject_department_path` VARCHAR(500) NULL,
  `rule_remark` VARCHAR(255) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_master` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT NOT NULL,
  `directory_id` BIGINT NULL,
  `file_name` VARCHAR(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `file_number` VARCHAR(64) NOT NULL,
  `dcc_project_code_id` BIGINT NULL,
  `file_type_taxonomy_leaf_id` BIGINT NULL,
  `normalized_file_number` VARCHAR(128) NULL,
  `import_variant` CHAR(64) NOT NULL DEFAULT '',
  `current_active_controlled_file_id` BIGINT NULL,
  `latest_controlled_file_id` BIGINT NULL,
  `status` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT uk_dcc_new_logical_file_identity UNIQUE (tenant_id, dcc_project_code_id, file_type_taxonomy_leaf_id, normalized_file_number, import_variant)
);

CREATE TABLE IF NOT EXISTS `intern_user_time_maintenance_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NULL,
  `target_type` VARCHAR(64) NOT NULL,
  `target_id` BIGINT NOT NULL,
  `target_name` VARCHAR(256) NULL,
  `field_name` VARCHAR(64) NOT NULL,
  `old_time` DATETIME NULL,
  `new_time` DATETIME NOT NULL,
  `operator_user_id` BIGINT NULL,
  `creator` VARCHAR(64) NULL,
  `create_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) NULL,
  `update_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `master_id` BIGINT NOT NULL,
  `category_id` BIGINT NOT NULL,
  `directory_id` BIGINT NOT NULL,
  `source_file_id` BIGINT NOT NULL,
  `original_file_id` BIGINT NOT NULL,
  `read_only_file_id` BIGINT,
  `editable_file_id` BIGINT,
  `drawing_pdf_file_id` BIGINT NULL,
  `training_record_file_id` BIGINT NULL,
  `published_file_id` BIGINT NULL,
  `stamped_file_id` BIGINT NULL,
  `file_name` VARCHAR(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `title` VARCHAR(256) NOT NULL,
  `file_number` VARCHAR(64) NOT NULL,
  `file_owner_user_id` BIGINT NULL,
  `file_owner_username_snapshot` VARCHAR(128) NULL,
  `file_owner_nickname_snapshot` VARCHAR(128) NULL,
  `file_owner_signature_id` BIGINT NULL,
  `file_owner_approval_task_id` VARCHAR(128) NULL,
  `file_owner_process_instance_id` VARCHAR(128) NULL,
  `file_owner_selected_time` TIMESTAMP NULL,
  `product_master_id` BIGINT NULL,
  `product_source` VARCHAR(32) NULL,
  `product_catalog_id` BIGINT NULL,
  `product_relation_id` BIGINT NULL,
  `product_create_request_id` BIGINT NULL,
  `product_code` VARCHAR(255) NULL,
  `product_name` VARCHAR(255) NULL,
  `dcc_project_code_id` BIGINT NULL,
  `project_code_recognition_type` VARCHAR(32) NULL,
  `project_code_recognition_text` VARCHAR(255) NULL,
  `project_code_recognized_by` BIGINT NULL,
  `project_code_recognized_time` DATETIME NULL,
  `file_type_taxonomy_id` BIGINT NULL,
  `file_type_level1` VARCHAR(64) NULL,
  `file_type_level2` VARCHAR(128) NULL,
  `file_type_level3` VARCHAR(128) NULL,
  `file_type_level4` VARCHAR(128) NULL,
  `file_type_level5` VARCHAR(128) NULL,
  `need_training` BIT NOT NULL DEFAULT 0,
  `process_type` VARCHAR(32) NOT NULL DEFAULT 'CONTROLLED_FILE',
  `change_type` VARCHAR(32) NOT NULL DEFAULT 'NEW',
  `version_no` VARCHAR(64) NOT NULL,
  `revision_change_type` VARCHAR(32) NULL,
  `change_form_included` BIT NULL,
  `revision_source_controlled_file_id` BIGINT NULL,
  `revision_source_version_no` VARCHAR(64) NULL,
  `selected_iteration_controlled_file_id` BIGINT NULL,
  `selected_iteration_version_no` VARCHAR(64) NULL,
  `import_source` VARCHAR(32) NULL,
  `change_form_included` BIT NULL,
  `imported_by` BIGINT NULL,
  `imported_time` DATETIME NULL,
  `source_original_file_name` VARCHAR(256) NULL,
  `revision_code` VARCHAR(8) NULL,
  `iteration_no` INT NULL,
  `predecessor_controlled_file_id` BIGINT NULL,
  `revision_base_active_controlled_file_id` BIGINT NULL,
  `source_sha256` VARCHAR(64) NULL,
  `previous_source_sha256` VARCHAR(64) NULL,
  `change_description` VARCHAR(1000) NULL,
  `effective_date` DATE NULL,
  `effective_mode` VARCHAR(40) NULL,
  `delayed_effective_time` TIMESTAMP(6) NULL,
  `delayed_effective_confirmed_at` TIMESTAMP(6) NULL,
  `delayed_effective_signature_id` BIGINT NULL,
  `delayed_effective_process_instance_id` VARCHAR(128) NULL,
  `effective_time` DATETIME NULL,
  `effective_signature_id` BIGINT NULL,
  `effective_process_instance_id` VARCHAR(128) NULL,
  `distribution_department_ids_json` TEXT NULL,
  `selected_signoff_department_ids_json` TEXT NULL,
  `draft_approval_matrix_json` CLOB NULL,
  `draft_approval_source_mode` VARCHAR(32) NULL,
  `draft_application_custom_matrix_json` LONGTEXT NULL,
  `draft_application_context_key` VARCHAR(128) NULL,
  `prepared_workflow_contract` VARCHAR(64) NULL,
  `prepared_process_definition_id` VARCHAR(128) NULL,
  `prepared_definition_digest` VARCHAR(64) NULL,
  `remark` VARCHAR(1024) NULL,
  `status` VARCHAR(64) NOT NULL,
  `submitter_id` BIGINT NOT NULL,
  `requester_id` BIGINT NOT NULL,
  `process_instance_id` VARCHAR(64) NULL,
  `process_definition_key` VARCHAR(128) NULL,
  `creation_idempotency_key` VARCHAR(128) NULL,
  `creation_payload_hash` CHAR(64) NULL,
  `submit_idempotency_key` VARCHAR(128) NULL,
  `submit_payload_hash` CHAR(64) NULL,
  `submitted_time` DATETIME NULL,
  `approved_time` DATETIME NULL,
  `published_time` DATETIME NULL,
  `controlled_time` TIMESTAMP(6) NULL,
  `activated_time` DATETIME NULL,
  `distributed_time` DATETIME NULL,
  `distribution_payload_hash` CHAR(64) NULL,
  `rejected_time` DATETIME NULL,
  `stamped_time` DATETIME NULL,
  `obsoleted_by` BIGINT NULL,
  `obsoleted_time` DATETIME NULL,
  `obsolete_reason` VARCHAR(255) NULL,
  `superseded_by_file_id` BIGINT NULL,
  `reject_reason` VARCHAR(255) NULL,
  `finalization_error` VARCHAR(500) NULL,
  `checked_out_by` BIGINT NULL,
  `checked_out_time` DATETIME NULL,
  `checked_out_reason` VARCHAR(500) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  `revision_attempt_no` INT NULL,
  `rework_predecessor_controlled_file_id` BIGINT NULL,
  `c_version_key` VARBINARY(320) AS (CASE WHEN source_original_file_name IS NOT NULL THEN CAST(CONCAT(CASE WHEN revision_change_type='INITIAL' AND selected_iteration_controlled_file_id IS NOT NULL THEN CONCAT(version_no,'#INITIAL') ELSE version_no END,CASE WHEN revision_attempt_no>1 THEN CONCAT('#ATTEMPT:',revision_attempt_no) ELSE '' END) AS VARBINARY) ELSE NULL END),
  UNIQUE KEY `uk_dcc_c_rework_predecessor` (`tenant_id`,`master_id`,`rework_predecessor_controlled_file_id`),
  UNIQUE KEY `uk_dcc_c_version` (`tenant_id`, `master_id`, `c_version_key`),
  KEY `idx_dcc_controlled_file_project_code` (`tenant_id`, `dcc_project_code_id`),
  KEY `idx_dcc_controlled_file_taxonomy` (`tenant_id`, `file_type_taxonomy_id`, `deleted`),
  KEY `idx_dcc_controlled_file_type_level` (`tenant_id`, `file_type_level1`, `file_type_level2`),
  KEY `idx_dcc_controlled_file_checkout` (`tenant_id`, `checked_out_by`, `checked_out_time`)
  ,UNIQUE KEY `uk_dcc_file_submit_idempotency` (`tenant_id`, `submitter_id`, `submit_idempotency_key`, `deleted`)
  ,UNIQUE KEY `uk_dcc_file_creation_idempotency` (`tenant_id`, `requester_id`, `creation_idempotency_key`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_checkout` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `master_id` BIGINT NOT NULL,
  `base_iteration_id` BIGINT NOT NULL,
  `actor_id` BIGINT NOT NULL,
  `reason` VARCHAR(500) NOT NULL,
  `base_source_sha256` VARCHAR(64) NULL,
  `status` VARCHAR(32) NOT NULL,
  `active_master_id` BIGINT AS (CASE WHEN `status` = 'ACTIVE' THEN `master_id` ELSE NULL END),
  `checkin_upload_ticket` VARCHAR(128) NULL,
  `checkin_iteration_id` BIGINT NULL,
  `checkin_source_file_id` BIGINT NULL,
  `checkin_source_sha256` VARCHAR(64) NULL,
  `checkin_payload_hash` CHAR(64) NULL,
  `checked_in_time` DATETIME NULL,
  `cancel_reason` VARCHAR(500) NULL,
  `cancelled_time` DATETIME NULL,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_checkout_active_master` (`tenant_id`, `active_master_id`),
  UNIQUE KEY `uk_dcc_checkout_checkin_ticket` (`tenant_id`, `checkin_upload_ticket`),
  KEY `idx_dcc_checkout_base_iteration` (`tenant_id`, `base_iteration_id`, `id`),
  KEY `idx_dcc_checkout_actor` (`tenant_id`, `actor_id`, `status`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_related_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `related_controlled_file_id` BIGINT NOT NULL,
  `project_code_id` BIGINT NOT NULL,
  `related_master_id` BIGINT NULL,
  `related_file_number_snapshot` VARCHAR(64) NULL,
  `related_file_name_snapshot` VARCHAR(256) NULL,
  `related_version_no_snapshot` VARCHAR(64) NULL,
  `relation_source` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `controlled_file_id`, `related_controlled_file_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_followup_batch` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `published_controlled_file_id` BIGINT NOT NULL,
  `published_master_id` BIGINT NOT NULL,
  `previous_active_controlled_file_id` BIGINT NULL,
  `dcc_project_code_id` BIGINT NULL,
  `category_id` BIGINT NOT NULL,
  `directory_id` BIGINT NULL,
  `file_type_taxonomy_leaf_id` BIGINT NULL,
  `file_number_snapshot` VARCHAR(128) NOT NULL,
  `file_name_snapshot` VARCHAR(512) NOT NULL,
  `version_no_snapshot` VARCHAR(64) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `published_at` DATETIME NOT NULL,
  `creation_token` VARCHAR(36) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `published_controlled_file_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_visibility_rule_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `source_type` VARCHAR(48) NOT NULL,
  `source_rule_id` BIGINT NOT NULL,
  `source_scope` VARCHAR(32) NULL,
  `subject_type` VARCHAR(32) NOT NULL,
  `subject_id` BIGINT NULL,
  `dcc_project_code_id` BIGINT NULL,
  `category_id` BIGINT NOT NULL,
  `directory_id` BIGINT NULL,
  `source_summary` VARCHAR(512) NOT NULL,
  `resolution_status` VARCHAR(32) NOT NULL,
  `resolution_message` VARCHAR(1000) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `batch_id`, `source_type`, `source_rule_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_visibility_user_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `rule_snapshot_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `user_name_snapshot` VARCHAR(128) NULL,
  `dept_id_snapshot` BIGINT NULL,
  `dept_name_snapshot` VARCHAR(128) NULL,
  `user_status_snapshot` INT NULL,
  `resolution_reason` VARCHAR(512) NULL,
  `assignment_scope_result` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `batch_id`, `rule_snapshot_id`, `user_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_notification_candidate` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `user_name_snapshot` VARCHAR(128) NULL,
  `dept_id_snapshot` BIGINT NULL,
  `dept_name_snapshot` VARCHAR(128) NULL,
  `user_status_snapshot` INT NULL,
  `resolution_status` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `batch_id`, `user_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_notification_candidate_reason` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `candidate_id` BIGINT NOT NULL,
  `reason_type` VARCHAR(48) NOT NULL,
  `source_id` BIGINT NOT NULL,
  `related_master_id` BIGINT NULL,
  `reason_summary` VARCHAR(512) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `candidate_id`, `reason_type`, `source_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_notification_delivery` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `candidate_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `business_key` VARCHAR(255) NOT NULL,
  `template_code` VARCHAR(64) NOT NULL,
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  `attempt_count` INT NOT NULL DEFAULT 0,
  `last_attempt_at` DATETIME NULL,
  `sent_at` DATETIME NULL,
  `system_message_id` BIGINT NULL,
  `last_error_summary` VARCHAR(512) NULL,
  `row_version` INT NOT NULL DEFAULT 0,
  `creation_token` VARCHAR(36) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `batch_id`, `candidate_id`, `deleted`),
  UNIQUE (`tenant_id`, `business_key`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_notification_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `delivery_id` BIGINT NOT NULL,
  `batch_id` BIGINT NOT NULL,
  `action_type` VARCHAR(32) NOT NULL,
  `actor_id` BIGINT NULL,
  `reason` VARCHAR(1000) NULL,
  `status_before` VARCHAR(16) NULL,
  `status_after` VARCHAR(16) NOT NULL,
  `attempt_count` INT NOT NULL,
  `system_message_id` BIGINT NULL,
  `error_summary` VARCHAR(512) NULL,
  `row_version_before` INT NOT NULL,
  `row_version_after` INT NOT NULL,
  `occurred_at` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_relation_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `related_master_id` BIGINT NOT NULL,
  `related_active_controlled_file_id` BIGINT NULL,
  `related_file_number_snapshot` VARCHAR(128) NULL,
  `related_file_name_snapshot` VARCHAR(512) NULL,
  `related_version_no_snapshot` VARCHAR(64) NULL,
  `responsible_user_id_snapshot` BIGINT NULL,
  `responsible_user_name_snapshot` VARCHAR(128) NULL,
  `responsible_user_status_snapshot` INT NULL,
  `resolution_status` VARCHAR(32) NOT NULL,
  `frozen_at` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `batch_id`, `related_master_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_relation_direction_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `relation_snapshot_id` BIGINT NOT NULL,
  `direction` VARCHAR(16) NOT NULL,
  `source_relation_id` BIGINT NOT NULL,
  `source_controlled_file_id` BIGINT NOT NULL,
  `target_controlled_file_id` BIGINT NOT NULL,
  `relation_source_snapshot` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE (`tenant_id`, `batch_id`, `relation_snapshot_id`, `direction`, `source_relation_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_impact_task` (
  `id` BIGINT NOT NULL AUTO_INCREMENT, `batch_id` BIGINT NOT NULL,
  `publication_relation_snapshot_id` BIGINT NOT NULL, `published_controlled_file_id` BIGINT NOT NULL,
  `related_master_id` BIGINT NOT NULL, `related_active_controlled_file_id` BIGINT NULL,
  `related_file_number_snapshot` VARCHAR(128) NULL, `related_file_name_snapshot` VARCHAR(512) NULL,
  `related_version_no_snapshot` VARCHAR(64) NULL, `assignee_user_id` BIGINT NULL,
  `assignee_user_name_snapshot` VARCHAR(128) NULL, `task_status` VARCHAR(32) NOT NULL,
  `decision` VARCHAR(32) NULL, `decision_reason` VARCHAR(1000) NULL, `decided_by` BIGINT NULL,
  `decided_at` DATETIME NULL, `revision_tracking_status` VARCHAR(32) NOT NULL,
  `linked_revision_controlled_file_id` BIGINT NULL, `linked_revision_version_snapshot` VARCHAR(64) NULL,
  `resolved_at` DATETIME NULL, `row_version` INT NOT NULL DEFAULT 0, `creation_token` VARCHAR(36) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0, `create_time` DATETIME NULL, `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL, `updater` VARCHAR(64) NULL, `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`), UNIQUE (`tenant_id`, `batch_id`, `related_master_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_publication_impact_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT, `task_id` BIGINT NOT NULL, `batch_id` BIGINT NOT NULL,
  `action_type` VARCHAR(32) NOT NULL, `actor_id` BIGINT NULL, `reason` VARCHAR(1000) NULL,
  `status_before` VARCHAR(32) NULL, `status_after` VARCHAR(32) NOT NULL, `assignee_before` BIGINT NULL,
  `assignee_after` BIGINT NULL, `decision_snapshot` VARCHAR(32) NULL,
  `linked_revision_controlled_file_id` BIGINT NULL, `row_version_before` INT NOT NULL,
  `row_version_after` INT NOT NULL, `occurred_at` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0, `create_time` DATETIME NULL, `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL, `updater` VARCHAR(64) NULL, `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_print_record` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `file_number` VARCHAR(64) NOT NULL,
  `version_no` VARCHAR(64) NOT NULL,
  `print_no` VARCHAR(64) NOT NULL,
  `purpose` VARCHAR(255) NOT NULL,
  `copies` INT NOT NULL,
  `receiving_department` VARCHAR(128) NOT NULL,
  `use_location` VARCHAR(128) NOT NULL,
  `print_user_id` BIGINT NOT NULL,
  `print_user_name` VARCHAR(128) NULL,
  `print_time` DATETIME NOT NULL,
  `approval_status` VARCHAR(32) NOT NULL,
  `approval_user_id` BIGINT NULL,
  `approval_user_name` VARCHAR(128) NULL,
  `approval_time` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_controlled_print_no` UNIQUE (`tenant_id`, `print_no`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_route_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `route_version_no` INT NULL,
  `source_approval_matrix_id` BIGINT NULL,
  `source_approval_matrix_version` INT NULL,
  `source_approval_matrix_digest` VARCHAR(64) NULL,
  `derivation_version` VARCHAR(64) NULL,
  `source_approval_matrix_json` CLOB NULL,
  `runtime_approval_nodes_json` CLOB NULL,
  `stage_no` INT NOT NULL,
  `stage_code` VARCHAR(64) NULL,
  `stage_name` VARCHAR(128) NULL,
  `stage_order` INT NULL,
  `candidate_source_type` VARCHAR(32) NOT NULL,
  `candidate_source_id` BIGINT NULL,
  `candidate_source_ids` VARCHAR(1000) NULL,
  `resolved_user_ids` VARCHAR(1000) NULL,
  `approve_method` VARCHAR(32) NOT NULL,
  `approve_ratio` INT NULL,
  `require_all_approvals` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_task_assignee_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `node_instance_id` VARCHAR(128) NULL,
  `stage_code` VARCHAR(64) NOT NULL,
  `stage_no` INT NULL,
  `department_id` BIGINT NOT NULL,
  `department_name` VARCHAR(128) NULL,
  `assignee_user_id` BIGINT NOT NULL,
  `assignee_name` VARCHAR(128) NULL,
  `leader_config_digest` VARCHAR(255) NULL,
  `leader_user_id` BIGINT NULL,
  `process_instance_id` VARCHAR(128) NULL,
  `assignment_signature_id` BIGINT NULL,
  `assignment_payload_hash` CHAR(64) NULL,
  `signoff_members_json` CLOB NULL,
  `assigned_time` DATETIME NULL,
  `bpm_task_id` VARCHAR(128) NULL,
  `obligation_id` VARCHAR(128) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_task_assignee_obligation` (`tenant_id`, `controlled_file_id`, `process_instance_id`, `stage_code`, `department_id`, `deleted`),
  UNIQUE KEY `uk_dcc_task_assignee_obligation_id` (`tenant_id`, `obligation_id`, `deleted`),
  KEY `idx_dcc_task_assignee_user` (`tenant_id`, `assignee_user_id`, `stage_code`)
);

CREATE TABLE IF NOT EXISTS `dcc_external_file_review` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `external_source` VARCHAR(128) NOT NULL,
  `external_owner` VARCHAR(128) NOT NULL,
  `review_reason` VARCHAR(500) NOT NULL,
  `participant_user_ids` VARCHAR(500) NOT NULL,
  `review_conclusion` VARCHAR(64) NULL,
  `conclusion_comment` VARCHAR(1000) NULL,
  `output_file_id` BIGINT NULL,
  `closed_time` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_signature` (
  `process_instance_id` VARCHAR(128) NULL,
  `file_number_snapshot` VARCHAR(128) NULL,
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `revision_id` BIGINT NULL,
  `version_no` VARCHAR(64) NULL,
  `task_id` VARCHAR(64) NOT NULL,
  `actor_id` BIGINT NOT NULL,
  `actor_username_snapshot` VARCHAR(64) NULL,
  `actor_nickname_snapshot` VARCHAR(64) NULL,
  `actor_dept_id_snapshot` BIGINT NULL,
  `actor_dept_name_snapshot` VARCHAR(128) NULL,
  `actor_post_names_snapshot` VARCHAR(512) NULL,
  `actor_role_names_snapshot` VARCHAR(512) NULL,
  `signature_purpose` VARCHAR(128) NULL,
  `authorization_basis` VARCHAR(500) NULL,
  `authentication_method` VARCHAR(64) NULL,
  `record_version_snapshot` VARCHAR(64) NULL,
  `record_hash_snapshot` VARCHAR(128) NULL,
  `client_ip_snapshot` VARCHAR(64) NULL,
  `user_agent_snapshot` VARCHAR(512) NULL,
  `snapshot_status` VARCHAR(32) NULL,
  `action_type` VARCHAR(32) NOT NULL,
  `meaning_code` VARCHAR(64) NULL,
  `meaning_label` VARCHAR(128) NULL,
  `signature_mode` VARCHAR(32) NOT NULL,
  `password_verified` TINYINT NOT NULL DEFAULT 0,
  `comment` VARCHAR(4000) NULL,
  `signed_at` TIMESTAMP(6) NULL,
  business_occurred_at TIMESTAMP NULL,
  assignment_payload_hash VARCHAR(64) NULL,
  relation_payload_hash VARCHAR(64) NULL,
  `selected_effective_time` TIMESTAMP(6) NULL,
  `attribute_round` INT NULL,
  `source_file_id` BIGINT NULL,
  `source_file_hash` VARCHAR(128) NULL,
  `source_file_hash_algorithm` VARCHAR(32) NULL,
  `source_file_hash_status` VARCHAR(32) NULL,
  `controlled_copy_file_id` BIGINT NULL,
  `controlled_copy_hash` VARCHAR(128) NULL,
  `controlled_copy_hash_algorithm` VARCHAR(32) NULL,
  `controlled_copy_hash_status` VARCHAR(32) NULL,
  `signature_image_id` BIGINT NULL,
  `signature_image_version_no` INT NULL,
  `signature_image_file_id` BIGINT NULL,
  `signature_image_file_url` VARCHAR(512) NULL,
  `signature_image_sha256` VARCHAR(128) NULL,
  `signature_image_content_type` VARCHAR(128) NULL,
  `signature_image_file_size` BIGINT NULL,
  `signature_image_status_snapshot` VARCHAR(32) NULL,
  `signature_image_verified_status` VARCHAR(32) NULL,
  `evidence_payload_version` VARCHAR(32) NULL,
  `evidence_key_version` VARCHAR(64) NULL,
  `evidence_hash` VARCHAR(128) NULL,
  `evidence_hash_algorithm` VARCHAR(32) NULL,
  `evidence_status` VARCHAR(32) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

-- H2 fixtures populate the backing table. Production reads these facts from the unified signature view.
CREATE VIEW IF NOT EXISTS dcc_file_signature_fact AS SELECT * FROM dcc_controlled_file_signature;

CREATE TABLE IF NOT EXISTS `dcc_electronic_signature_failure_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `target_user_id` BIGINT NOT NULL,
  `controlled_file_id` BIGINT NULL,
  `revision_id` BIGINT NULL,
  `task_id` VARCHAR(128) NOT NULL,
  `action_type` VARCHAR(64) NOT NULL,
  `meaning_code` VARCHAR(64) NULL,
  `failure_type` VARCHAR(64) NOT NULL,
  `failure_message` VARCHAR(1000) NULL,
  `failed_at` DATETIME NOT NULL,
  `remote_ip` VARCHAR(64) NULL,
  `user_agent` VARCHAR(512) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_approval_print_template` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `template_file_id` BIGINT NOT NULL,
  `template_file_name` VARCHAR(255) NOT NULL,
  `template_file_content_type` VARCHAR(255) NULL,
  `active` TINYINT NOT NULL DEFAULT 1,
  `remark` VARCHAR(500) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_electronic_signature_image` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `version_no` INT NOT NULL,
  `file_id` BIGINT NOT NULL,
  `file_url` VARCHAR(512) NOT NULL,
  `storage_path` VARCHAR(512) NOT NULL,
  `file_name` VARCHAR(255) NOT NULL,
  `content_type` VARCHAR(128) NOT NULL,
  `file_size` BIGINT NOT NULL,
  `sha256` VARCHAR(128) NOT NULL,
  `image_status` VARCHAR(32) NOT NULL,
  `active` TINYINT NOT NULL DEFAULT 0,
  `uploaded_by` BIGINT NOT NULL,
  `uploaded_at` DATETIME NOT NULL,
  `enabled_at` DATETIME NULL,
  `disabled_at` DATETIME NULL,
  `disable_reason` VARCHAR(500) NULL,
  `referenced_count` INT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_electronic_signature_authorization` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `electronic_signature_enabled` TINYINT NOT NULL DEFAULT 1,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_distribution` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `department_id` BIGINT NOT NULL,
  `distribution_medium` VARCHAR(32) NOT NULL DEFAULT 'PUBLIC_FOLDER',
  `status` VARCHAR(32) NOT NULL,
  `acknowledged_by` BIGINT NULL,
  `acknowledged_at` DATETIME NULL,
  `recovered_by` BIGINT NULL,
  `recovered_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_distribution_recipient` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `distribution_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `message_job_id` BIGINT NULL,
  `read_at` DATETIME NULL,
  `acknowledged_at` DATETIME NULL,
  `ack_comment` VARCHAR(1000) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_training` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `department_id` BIGINT NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_training_assignment` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `training_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `message_job_id` BIGINT NULL,
  `status` VARCHAR(32) NOT NULL,
  `acknowledged_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_training_progress` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `required_view_seconds` INT NOT NULL DEFAULT 600,
  `accumulated_view_seconds` INT NOT NULL DEFAULT 0,
  `first_viewed_at` DATETIME NULL,
  `last_viewed_at` DATETIME NULL,
  `acknowledged_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_training_view_session` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `training_progress_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `client_session_id` VARCHAR(64) NOT NULL,
  `started_at` DATETIME NOT NULL,
  `last_heartbeat_at` DATETIME NULL,
  `ended_at` DATETIME NULL,
  `accumulated_seconds` INT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_message_job` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `business_type` VARCHAR(32) NOT NULL,
  `business_id` BIGINT NOT NULL,
  `distribution_batch_id` BIGINT NULL,
  `template_code` VARCHAR(64) NOT NULL,
  `recipient_user_id` BIGINT NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `error_message` CLOB NULL,
  `sent_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_nas_transfer_task` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `audit_task_id` BIGINT NULL,
  `operator_user_id` BIGINT NOT NULL,
  `template_category_id` BIGINT NULL,
  `dcc_project_code_id` BIGINT NULL,
  `product_master_id` BIGINT NULL,
  `effective_date` DATE NULL,
  `selected_nas_paths_json` LONGTEXT NOT NULL,
  `source_type` VARCHAR(32) NOT NULL DEFAULT 'NAS',
  `idempotency_key` VARCHAR(128) NULL,
  `request_hash` CHAR(64) NULL,
  `expected_file_count` BIGINT NOT NULL DEFAULT 0,
  `expected_total_bytes` BIGINT NOT NULL DEFAULT 0,
  `uploaded_file_count` BIGINT NOT NULL DEFAULT 0,
  `uploaded_total_bytes` BIGINT NOT NULL DEFAULT 0,
  `upload_completed_at` DATETIME NULL,
  `status` VARCHAR(32) NOT NULL,
  `next_check_at` DATETIME NULL,
  `last_run_at` DATETIME NULL,
  `completed_at` DATETIME NULL,
  `last_failure_message` VARCHAR(512) NULL,
  `failure_report_path` VARCHAR(512) NULL,
  `failure_report_generated_at` VARCHAR(64) NULL,
  `failure_report_error` VARCHAR(512) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_nas_transfer_task_item` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `task_id` BIGINT NOT NULL,
  `audit_file_id` BIGINT NULL,
  `parent_item_id` BIGINT NULL,
  `item_type` VARCHAR(16) NOT NULL,
  `nas_path` VARCHAR(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `item_name` VARCHAR(255) NOT NULL,
  `source_file_id` BIGINT NULL,
  `source_signature` CHAR(64) NULL,
  `classification_status_snapshot` VARCHAR(32) NULL,
  `matched_project_code_id_snapshot` BIGINT NULL,
  `matched_file_type_taxonomy_id_snapshot` BIGINT NULL,
  `matched_file_type_level1_snapshot` VARCHAR(128) NULL,
  `matched_file_type_level2_snapshot` VARCHAR(128) NULL,
  `matched_file_type_level3_snapshot` VARCHAR(128) NULL,
  `matched_file_type_level4_snapshot` VARCHAR(128) NULL,
  `matched_file_type_level5_snapshot` VARCHAR(128) NULL,
  `classification_reason_snapshot` VARCHAR(255) NULL,
  `classification_candidates_json_snapshot` TEXT NULL,
  `local_relative_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
  `local_write_status` VARCHAR(32) NULL,
  `local_write_error_code` VARCHAR(64) NULL,
  `local_write_error` VARCHAR(512) NULL,
  `archive_status` VARCHAR(32) NULL,
  `archive_error_code` VARCHAR(64) NULL,
  `archive_error` VARCHAR(512) NULL,
  `archive_category_id_snapshot` BIGINT NULL,
  `archive_directory_id_snapshot` BIGINT NULL,
  `archive_dcc_project_code_id_snapshot` BIGINT NULL,
  `archive_file_type_taxonomy_id_snapshot` BIGINT NULL,
  `archive_change_type_snapshot` VARCHAR(32) NULL,
  `archive_file_name_snapshot` VARCHAR(255) NULL,
  `archive_file_number_snapshot` VARCHAR(128) NULL,
  `archive_version_no_snapshot` VARCHAR(32) NULL,
  `archive_effective_date_snapshot` DATE NULL,
  `archive_remark_snapshot` VARCHAR(512) NULL,
  `status` VARCHAR(32) NOT NULL,
  `attempt_count` INT NOT NULL DEFAULT 0,
  `failure_stage` VARCHAR(32) NULL,
  `last_error` VARCHAR(512) NULL,
  `resolved_directory_id` BIGINT NULL,
  `resolved_category_id` BIGINT NULL,
  `directory_outcome` VARCHAR(16) NULL,
  `category_outcome` VARCHAR(16) NULL,
  `preview_download_only` BIT NOT NULL DEFAULT 0,
  `last_attempt_at` DATETIME NULL,
  `completed_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_local_folder_upload_chunk` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `task_id` BIGINT NOT NULL,
  `relative_path` VARCHAR(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `file_name` VARCHAR(255) NOT NULL,
  `file_size` BIGINT NOT NULL,
  `chunk_index` INT NOT NULL,
  `total_chunks` INT NOT NULL,
  `chunk_size` BIGINT NOT NULL,
  `chunk_sha256` VARCHAR(64) NOT NULL,
  `chunk_temp_path` VARCHAR(1024) NOT NULL,
  `status` VARCHAR(32) NOT NULL DEFAULT 'COMPLETED',
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_nas_source` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `nas_share_name` VARCHAR(128) NOT NULL,
  `normalized_relative_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `path_hash` CHAR(64) NOT NULL,
  `source_type` VARCHAR(32) NOT NULL,
  `source_confidence` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_control_audit_task` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `operator_user_id` BIGINT NOT NULL,
  `nas_share_name` VARCHAR(128) NOT NULL,
  `scan_roots_json` LONGTEXT NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `current_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
  `scanned_file_count` BIGINT NOT NULL DEFAULT 0,
  `controlled_file_count` BIGINT NOT NULL DEFAULT 0,
  `not_controlled_file_count` BIGINT NOT NULL DEFAULT 0,
  `ambiguous_file_count` BIGINT NOT NULL DEFAULT 0,
  `source_missing_count` BIGINT NOT NULL DEFAULT 0,
  `skipped_directory_count` BIGINT NOT NULL DEFAULT 0,
  `report_file_id` BIGINT NULL,
  `report_file_name` VARCHAR(255) NULL,
  `started_at` DATETIME NULL,
  `completed_at` DATETIME NULL,
  `failure_reason` VARCHAR(512) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_control_audit_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `task_id` BIGINT NOT NULL,
  `nas_share_name` VARCHAR(128) NOT NULL,
  `root_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `normalized_relative_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `path_hash` CHAR(64) NOT NULL,
  `file_name` VARCHAR(255) NOT NULL,
  `file_size` BIGINT NOT NULL,
  `modified_at` DATETIME NOT NULL,
  `source_signature` CHAR(64) NOT NULL,
  `control_status` VARCHAR(32) NOT NULL DEFAULT 'NOT_CONTROLLED',
  `classification_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING_RECOGNITION',
  `matched_project_code_id` BIGINT NULL,
  `matched_file_type_taxonomy_id` BIGINT NULL,
  `matched_file_type_level1` VARCHAR(128) NULL,
  `matched_file_type_level2` VARCHAR(128) NULL,
  `matched_file_type_level3` VARCHAR(128) NULL,
  `matched_file_type_level4` VARCHAR(128) NULL,
  `matched_file_type_level5` VARCHAR(128) NULL,
  `classification_reason` VARCHAR(255) NULL,
  `classification_candidates_json` TEXT NULL,
  `expected_local_relative_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
  `download_status` VARCHAR(32) NOT NULL DEFAULT 'NOT_SELECTED',
  `archive_status` VARCHAR(32) NOT NULL DEFAULT 'NOT_STARTED',
  `selected_import_task_id` BIGINT NULL,
  `selected_import_task_item_id` BIGINT NULL,
  `local_relative_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
  `local_write_error_code` VARCHAR(64) NULL,
  `local_write_error` VARCHAR(512) NULL,
  `archive_error_code` VARCHAR(64) NULL,
  `archive_error` VARCHAR(512) NULL,
  `controlled_file_id` BIGINT NULL,
  `original_path_sync_status` VARCHAR(32) NULL,
  `original_path_sync_file_id` BIGINT NULL,
  `original_path_sync_task_id` BIGINT NULL,
  `original_path_sync_task_item_id` BIGINT NULL,
  `original_path_sync_error_code` VARCHAR(64) NULL,
  `original_path_sync_error` VARCHAR(512) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_original_path_sync_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `audit_task_id` BIGINT NOT NULL,
  `audit_file_id` BIGINT NOT NULL,
  `transfer_task_id` BIGINT NOT NULL,
  `transfer_task_item_id` BIGINT NOT NULL,
  `source_file_id` BIGINT NOT NULL,
  `nas_share_name` VARCHAR(128) NOT NULL,
  `root_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `normalized_relative_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `path_hash` CHAR(64) NOT NULL,
  `file_name` VARCHAR(255) NOT NULL,
  `file_size` BIGINT NOT NULL,
  `modified_at` DATETIME NOT NULL,
  `source_signature` CHAR(64) NOT NULL,
  `sync_status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
  `synced_by_user_id` BIGINT NOT NULL,
  `synced_at` DATETIME NOT NULL,
  `deleted_by_user_id` BIGINT NULL,
  `deleted_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_control_audit_skipped_directory` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `task_id` BIGINT NOT NULL,
  `directory_path` VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `skip_reason` VARCHAR(64) NOT NULL,
  `skipped_at` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_obsolete_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `operator_id` BIGINT NULL,
  `obsolete_reason` VARCHAR(255) NOT NULL,
  `status_before` VARCHAR(32) NOT NULL,
  `status_after` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_stamp` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `stamp_type` VARCHAR(32) NOT NULL,
  `template_id` VARCHAR(64) NOT NULL,
  `renderer_type` VARCHAR(32) NOT NULL,
  `stamp_text` VARCHAR(255) NULL,
  `output_format` VARCHAR(32) NOT NULL,
  `page_positions_json` VARCHAR(2000) NULL,
  `source_file_id` BIGINT NOT NULL,
  `output_file_id` BIGINT NULL,
  `status` VARCHAR(32) NOT NULL,
  `error_message` VARCHAR(500) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_access_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NULL,
  `access_event_id` BIGINT NULL,
  `access_event_code` VARCHAR(64) NULL,
  `watermark_trace_code` VARCHAR(64) NULL,
  `file_version_no` VARCHAR(64) NULL,
  `user_id` BIGINT NOT NULL,
  `action_type` VARCHAR(32) NOT NULL,
  `purpose` VARCHAR(64) NULL,
  `result` VARCHAR(32) NOT NULL,
  `failure_code` VARCHAR(64) NULL,
  `reason` VARCHAR(2000) NULL,
  `source_ip` VARCHAR(64) NULL,
  `request_id` VARCHAR(128) NULL,
  `user_agent` VARCHAR(512) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_access_event` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `access_event_code` VARCHAR(64) NOT NULL,
  `controlled_file_id` BIGINT NOT NULL,
  `file_version_no` VARCHAR(64) NOT NULL,
  `process_instance_id` VARCHAR(128) NULL,
  `user_id` BIGINT NOT NULL,
  `access_type` VARCHAR(32) NOT NULL,
  `purpose` VARCHAR(64) NOT NULL,
  `result` VARCHAR(32) NOT NULL,
  `failure_code` VARCHAR(64) NULL,
  `failure_reason` VARCHAR(500) NULL,
  `source_ip` VARCHAR(64) NULL,
  `user_agent` VARCHAR(512) NULL,
  `request_id` VARCHAR(128) NULL,
  `occurred_at` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_watermark_trace` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `trace_code` VARCHAR(64) NOT NULL,
  `access_event_id` BIGINT NOT NULL,
  `access_event_code` VARCHAR(64) NOT NULL,
  `controlled_file_id` BIGINT NOT NULL,
  `file_number` VARCHAR(64) NOT NULL,
  `file_version_no` VARCHAR(64) NOT NULL,
  `user_id` BIGINT NOT NULL,
  `user_identifier` VARCHAR(64) NULL,
  `user_display_name` VARCHAR(128) NULL,
  `dept_id` BIGINT NULL,
  `dept_name` VARCHAR(128) NULL,
  `tenant_name` VARCHAR(128) NULL,
  `privacy_mode` VARCHAR(32) NOT NULL,
  `watermark_payload_json` LONGTEXT NOT NULL,
  `issued_at` DATETIME NOT NULL,
  `expires_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_upload_policy` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `policy_code` VARCHAR(64) NOT NULL,
  `scope_type` VARCHAR(32) NOT NULL,
  `category_id` BIGINT NULL,
  `purpose` VARCHAR(64) NULL,
  `max_bytes` BIGINT NOT NULL,
  `enabled` BIT NOT NULL,
  `priority` INT NOT NULL,
  `policy_version` VARCHAR(64) NOT NULL,
  `effective_from` DATETIME NULL,
  `effective_to` DATETIME NULL,
  `change_reason` VARCHAR(500) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_access_rule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `dcc_project_code_id` BIGINT NOT NULL,
  `subject_type` VARCHAR(32) NOT NULL,
  `subject_id` BIGINT NOT NULL,
  `access_level` VARCHAR(16) NOT NULL,
  `active` BIT NOT NULL,
  `valid_from` DATETIME NULL,
  `expire_time` DATETIME NULL,
  `change_reason` VARCHAR(512) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_project_access_active_subject`
    (`tenant_id`, `dcc_project_code_id`, `subject_type`, `subject_id`, `active`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_temporary_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `upload_ticket` VARCHAR(64) NOT NULL,
  `session_id` VARCHAR(128) NOT NULL,
  `purpose` VARCHAR(64) NOT NULL,
  `category_id` BIGINT NULL,
  `uploader_id` BIGINT NOT NULL,
  `original_file_name` VARCHAR(255) NOT NULL,
  `content_type` VARCHAR(255) NULL,
  `file_size` BIGINT NOT NULL,
  `file_sha256` VARCHAR(128) NOT NULL,
  `storage_file_id` BIGINT NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `expire_time` DATETIME NOT NULL,
  `bound_controlled_file_id` BIGINT NULL,
  `bound_time` DATETIME NULL,
  `cleanup_status` VARCHAR(32) NOT NULL,
  `cleanup_reason` VARCHAR(500) NULL,
  `cleanup_time` DATETIME NULL,
  `request_id` VARCHAR(128) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `active_slot_unique_flag` TINYINT GENERATED ALWAYS AS (
    CASE
      WHEN `deleted` = 0
        AND `status` = 'AVAILABLE'
        AND `cleanup_status` IN ('ACTIVE', 'CLEANING')
        AND `bound_controlled_file_id` IS NULL
      THEN 1
      ELSE NULL
    END
  ),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_temp_active_slot`
    (`tenant_id`, `uploader_id`, `session_id`, `purpose`, `active_slot_unique_flag`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_download_record` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `download_request_id` VARCHAR(64) NOT NULL,
  `access_event_id` BIGINT NOT NULL,
  `access_event_code` VARCHAR(64) NOT NULL,
  `controlled_file_id` BIGINT NOT NULL,
  `file_version_no` VARCHAR(64) NOT NULL,
  `user_id` BIGINT NOT NULL,
  `policy_version` VARCHAR(64) NOT NULL,
  `download_status` VARCHAR(32) NOT NULL,
  `plain_sha256` VARCHAR(128) NULL,
  `failure_code` VARCHAR(64) NULL,
  `failure_reason` VARCHAR(500) NULL,
  `requested_at` DATETIME NOT NULL,
  `returned_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_protection_download_request` (`tenant_id`, `download_request_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_snapshot` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `transfer_task_id` bigint DEFAULT NULL,
  `snapshot_key` char(64) NOT NULL,
  `server` varchar(255) NOT NULL,
  `share` varchar(255) NOT NULL,
  `root_paths_json` longtext NOT NULL,
  `status` varchar(32) NOT NULL,
  `normalization_version` varchar(32) NOT NULL,
  `total_directory_count` bigint NOT NULL DEFAULT 0,
  `snapshotted_directory_count` bigint NOT NULL DEFAULT 0,
  `failed_directory_count` bigint NOT NULL DEFAULT 0,
  `started_at` datetime DEFAULT NULL,
  `completed_at` datetime DEFAULT NULL,
  `failure_code` varchar(64) DEFAULT NULL,
  `failure_message` varchar(1024) DEFAULT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_snapshot_key` UNIQUE (`tenant_id`, `snapshot_key`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_directory_snapshot` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `snapshot_id` bigint NOT NULL,
  `transfer_task_id` bigint DEFAULT NULL,
  `transfer_task_item_id` bigint DEFAULT NULL,
  `dcc_directory_id` bigint DEFAULT NULL,
  `parent_snapshot_id` bigint DEFAULT NULL,
  `depth` int NOT NULL DEFAULT 0,
  `nas_path` varchar(1024) NOT NULL,
  `path_hash` char(64) NOT NULL,
  `item_name` varchar(255) NOT NULL,
  `descriptor_id` bigint DEFAULT NULL,
  `collect_status` varchar(32) NOT NULL,
  `failure_code` varchar(64) DEFAULT NULL,
  `failure_message` varchar(1024) DEFAULT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_dir_snapshot_path` UNIQUE (`snapshot_id`, `path_hash`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_descriptor` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descriptor_hash` char(64) NOT NULL,
  `owner_sid` varchar(184) DEFAULT NULL,
  `group_sid` varchar(184) DEFAULT NULL,
  `control_flags` varchar(128) DEFAULT NULL,
  `dacl_present` TINYINT NOT NULL DEFAULT 0,
  `dacl_protected` TINYINT NOT NULL DEFAULT 0,
  `sacl_present` TINYINT NOT NULL DEFAULT 0,
  `raw_descriptor_sha256` char(64) DEFAULT NULL,
  `raw_descriptor_blob` BLOB DEFAULT NULL,
  `normalized_descriptor_json` longtext NOT NULL,
  `capture_capability` varchar(32) NOT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_descriptor_hash` UNIQUE (`tenant_id`, `descriptor_hash`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_ace` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descriptor_id` bigint NOT NULL,
  `ace_index` int NOT NULL,
  `ace_hash` char(64) NOT NULL,
  `ace_type` varchar(32) NOT NULL,
  `ace_flags` int DEFAULT NULL,
  `access_mask` bigint NOT NULL,
  `trustee_sid` varchar(184) NOT NULL,
  `trustee_sid_hash` char(64) NOT NULL,
  `inherited` TINYINT NOT NULL DEFAULT 0,
  `inheritance_flags` varchar(128) DEFAULT NULL,
  `propagation_flags` varchar(128) DEFAULT NULL,
  `object_type_guid` varchar(64) DEFAULT NULL,
  `inherited_object_type_guid` varchar(64) DEFAULT NULL,
  `raw_ace_json` longtext NOT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_ace_order` UNIQUE (`descriptor_id`, `ace_index`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_identity_mapping` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `sid` varchar(184) NOT NULL,
  `sid_hash` char(64) NOT NULL,
  `domain_name` varchar(128) DEFAULT NULL,
  `account_name` varchar(128) DEFAULT NULL,
  `account_display_name` varchar(255) DEFAULT NULL,
  `account_type` varchar(32) NOT NULL,
  `mapping_status` varchar(32) NOT NULL,
  `dcc_subject_type` varchar(32) DEFAULT NULL,
  `dcc_subject_id` bigint DEFAULT NULL,
  `mapping_method` varchar(32) DEFAULT NULL,
  `verified_at` datetime DEFAULT NULL,
  `mapped_by_user_id` bigint DEFAULT NULL,
  `block_reason` varchar(512) DEFAULT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_identity_sid` UNIQUE (`tenant_id`, `sid_hash`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_restore_plan` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `snapshot_id` bigint NOT NULL,
  `transfer_task_id` bigint DEFAULT NULL,
  `plan_key` char(64) NOT NULL,
  `target_model` varchar(32) NOT NULL,
  `status` varchar(32) NOT NULL,
  `semantic_policy_version` varchar(64) DEFAULT NULL,
  `identity_mapping_version` varchar(64) DEFAULT NULL,
  `validation_summary_json` longtext DEFAULT NULL,
  `created_by_user_id` bigint NOT NULL,
  `started_at` datetime DEFAULT NULL,
  `completed_at` datetime DEFAULT NULL,
  `failure_code` varchar(64) DEFAULT NULL,
  `failure_message` varchar(1024) DEFAULT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_restore_plan_key` UNIQUE (`tenant_id`, `plan_key`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_restore_plan_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `plan_id` bigint NOT NULL,
  `directory_snapshot_id` bigint NOT NULL,
  `transfer_task_item_id` bigint DEFAULT NULL,
  `dcc_directory_id` bigint DEFAULT NULL,
  `dcc_category_id` bigint DEFAULT NULL,
  `source_descriptor_id` bigint NOT NULL,
  `planned_operations_hash` char(64) DEFAULT NULL,
  `planned_operations_json` longtext DEFAULT NULL,
  `status` varchar(32) NOT NULL,
  `block_reason` varchar(1024) DEFAULT NULL,
  `expected_after_hash` varchar(128) DEFAULT NULL,
  `actual_after_hash` varchar(128) DEFAULT NULL,
  `verified_at` datetime DEFAULT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_restore_item_dir` UNIQUE (`plan_id`, `directory_snapshot_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_nas_acl_restore_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `plan_id` bigint NOT NULL,
  `plan_item_id` bigint NOT NULL,
  `attempt_no` int NOT NULL,
  `action_type` varchar(32) NOT NULL,
  `status` varchar(32) NOT NULL,
  `before_hash` varchar(128) DEFAULT NULL,
  `expected_after_hash` varchar(128) DEFAULT NULL,
  `actual_after_hash` varchar(128) DEFAULT NULL,
  `request_payload_hash` char(64) DEFAULT NULL,
  `error_code` varchar(64) DEFAULT NULL,
  `error_message` varchar(1024) DEFAULT NULL,
  `started_at` datetime DEFAULT NULL,
  `completed_at` datetime DEFAULT NULL,
  `operator_user_id` bigint NOT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_nas_acl_restore_log_attempt` UNIQUE (`plan_item_id`, `attempt_no`, `action_type`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_code` (
  `library_scope` varchar(16) NOT NULL DEFAULT 'PROJECT',
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `product_master_id` BIGINT NULL,
  `doc_control_no` VARCHAR(64) NULL,
  `project_name` VARCHAR(255) NOT NULL,
  `project_code` VARCHAR(64) NOT NULL DEFAULT '',
  `category` VARCHAR(128) NULL,
  `commissioned_production` VARCHAR(128) NULL,
  `project_leader` VARCHAR(128) NULL,
  `project_leader_user_id` BIGINT NULL,
  `default_attributes_json` LONGTEXT NULL,
  `project_engineer` VARCHAR(128) NULL,
  `storage_location` VARCHAR(128) NULL,
  `priority` VARCHAR(64) NULL,
  `status` VARCHAR(32) NOT NULL,
  `last_import_batch_id` BIGINT NULL,
  `batch_record_total_recognition_json` LONGTEXT NULL,
  `associated_file_count` BIGINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_project_code_tenant_project` UNIQUE (`tenant_id`, `project_name`, `project_code`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_file_template_item` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `project_code_id` BIGINT NOT NULL,
  `file_type_taxonomy_id` BIGINT NULL,
  `file_name` VARCHAR(255) NOT NULL,
  `sort_order` INT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `active_unique_flag` BIGINT GENERATED ALWAYS AS (
    CASE WHEN `deleted` = 0 THEN 1 ELSE NULL END
  ),
  `taxonomy_unique_key` VARCHAR(21) GENERATED ALWAYS AS (CASE WHEN `file_type_taxonomy_id` IS NULL THEN 'none' ELSE CAST(`file_type_taxonomy_id` AS VARCHAR(21)) END),
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_project_file_template_item_active`
    UNIQUE (`tenant_id`, `project_code_id`, `taxonomy_unique_key`, `file_name`, `active_unique_flag`)
);

CREATE TABLE IF NOT EXISTS `mdm_enterprise` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `enterprise_code` VARCHAR(64) NULL,
  `name` VARCHAR(255) NOT NULL,
  `type` VARCHAR(32) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_product_onboarding_request` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `product_master_id` BIGINT NULL,
  `product_code` VARCHAR(64) NULL,
  `dcc_product_code` VARCHAR(14) NULL,
  `product_name_cn` VARCHAR(255) NULL,
  `product_name_en` VARCHAR(255) NULL,
  `model_specification` VARCHAR(255) NULL,
  `product_category` VARCHAR(128) NULL,
  `doc_control_no` VARCHAR(64) NULL,
  `project_name` VARCHAR(255) NOT NULL,
  `project_code` VARCHAR(64) NOT NULL DEFAULT '',
  `category` VARCHAR(128) NULL,
  `commissioned_production` VARCHAR(128) NULL,
  `project_leader` VARCHAR(128) NULL,
  `project_engineer` VARCHAR(128) NULL,
  `storage_location` VARCHAR(128) NULL,
  `priority` VARCHAR(64) NULL,
  `status` VARCHAR(32) NOT NULL,
  `applicant_user_id` BIGINT NOT NULL,
  `approver_user_id` BIGINT NULL,
  `approved_time` DATETIME NULL,
  `generated_project_code_id` BIGINT NULL,
  `reject_reason` VARCHAR(512) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_product_onboarding_pending_project` UNIQUE (`tenant_id`, `project_name`, `project_code`, `status`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_code_alias_mapping` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `project_code_id` BIGINT NOT NULL,
  `alias_text` VARCHAR(255) NOT NULL,
  `normalized_alias_text` VARCHAR(255) NOT NULL,
  `alias_source` VARCHAR(32) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `active` BIT NOT NULL DEFAULT 1,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dcc_project_alias_tenant_text` UNIQUE (`tenant_id`, `normalized_alias_text`, `alias_source`, `project_code_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_code_import_batch` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `status` VARCHAR(32) NOT NULL,
  `total_count` INT NOT NULL DEFAULT 0,
  `create_count` INT NOT NULL DEFAULT 0,
  `update_count` INT NOT NULL DEFAULT 0,
  `disable_count` INT NOT NULL DEFAULT 0,
  `unchanged_count` INT NOT NULL DEFAULT 0,
  `failure_count` INT NOT NULL DEFAULT 0,
  `confirmed_at` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_code_import_row` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id` BIGINT NOT NULL,
  `row_no` INT NOT NULL,
  `doc_control_no` VARCHAR(64) NULL,
  `project_name` VARCHAR(255) NULL,
  `project_code` VARCHAR(64) NOT NULL DEFAULT '',
  `category` VARCHAR(128) NULL,
  `commissioned_production` VARCHAR(128) NULL,
  `project_leader` VARCHAR(128) NULL,
  `project_engineer` VARCHAR(128) NULL,
  `storage_location` VARCHAR(128) NULL,
  `priority` VARCHAR(64) NULL,
  `current_status` VARCHAR(32) NULL,
  `import_action` VARCHAR(32) NOT NULL,
  `failure_reason` VARCHAR(500) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_code_assignment` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `assignment_no` VARCHAR(64) NOT NULL,
  `project_code_id` BIGINT NOT NULL,
  `scope_mode` VARCHAR(32) NOT NULL,
  `assignee_user_id` BIGINT NOT NULL,
  `assigned_by` BIGINT NOT NULL,
  `assigned_time` DATETIME NOT NULL,
  `expire_time` DATETIME NULL,
  `status` VARCHAR(32) NOT NULL,
  `assignment_reason` VARCHAR(512) NULL,
  `file_count` INT NOT NULL DEFAULT 0,
  `changed_file_count` INT NOT NULL DEFAULT 0,
  `changed_field_count` INT NOT NULL DEFAULT 0,
  `revoked_by` BIGINT NULL,
  `revoked_time` DATETIME NULL,
  `revoke_reason` VARCHAR(512) NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_pc_assignment_no` (`tenant_id`, `assignment_no`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_project_code_assignment_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `assignment_id` BIGINT NOT NULL,
  `project_code_id` BIGINT NOT NULL,
  `controlled_file_id` BIGINT NOT NULL,
  `master_id` BIGINT NULL,
  `file_number_snapshot` VARCHAR(128) NULL,
  `file_name_snapshot` VARCHAR(512) NULL,
  `category_id_snapshot` BIGINT NULL,
  `directory_id_snapshot` BIGINT NULL,
  `initial_file_type_level1` VARCHAR(64) NULL,
  `initial_file_type_level2` VARCHAR(128) NULL,
  `initial_file_type_level3` VARCHAR(128) NULL,
  `initial_file_type_level4` VARCHAR(128) NULL,
  `initial_file_type_level5` VARCHAR(128) NULL,
  `changed` BIT NOT NULL DEFAULT 0,
  `changed_field_count` INT NOT NULL DEFAULT 0,
  `last_changed_time` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_pc_assignment_file` (`tenant_id`, `assignment_id`, `controlled_file_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_metadata_change` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `assignment_id` BIGINT NULL,
  `project_code_id` BIGINT NULL,
  `controlled_file_id` BIGINT NOT NULL,
  `master_id` BIGINT NULL,
  `operator_user_id` BIGINT NOT NULL,
  `source` VARCHAR(32) NOT NULL,
  `request_id` VARCHAR(64) NULL,
  `change_reason` VARCHAR(512) NULL,
  `changed_field_count` INT NOT NULL DEFAULT 0,
  `before_snapshot_json` LONGTEXT NULL,
  `after_snapshot_json` LONGTEXT NULL,
  `changed_time` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_metadata_change_item` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `change_id` BIGINT NOT NULL,
  `assignment_id` BIGINT NULL,
  `project_code_id` BIGINT NULL,
  `controlled_file_id` BIGINT NOT NULL,
  `operator_user_id` BIGINT NOT NULL,
  `field_name` VARCHAR(64) NOT NULL,
  `field_label` VARCHAR(64) NOT NULL,
  `old_value_text` VARCHAR(1024) NULL,
  `new_value_text` VARCHAR(1024) NULL,
  `old_value_json` LONGTEXT NULL,
  `new_value_json` LONGTEXT NULL,
  `changed_time` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_batch_recognition_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `operator_user_id` bigint NOT NULL,
  `recognition_type` varchar(32) NOT NULL DEFAULT 'BASIC_INFO',
  `scope_type` varchar(16) NOT NULL COMMENT 'CURRENT or GLOBAL',
  `recognition_version_snapshot` varchar(64) NOT NULL,
  `directory_id` bigint DEFAULT NULL,
  `directory_path_snapshot` varchar(512) DEFAULT NULL,
  `keyword` varchar(255) DEFAULT NULL,
  `status_filter` varchar(32) DEFAULT NULL,
  `category_id` bigint DEFAULT NULL,
  `overwrite_existing` bit(1) NOT NULL DEFAULT 0,
  `existing_record_policy` varchar(32) NOT NULL DEFAULT 'SKIP_ALL_EXISTING',
  `sync_file_name_title` bit(1) NOT NULL DEFAULT 1,
  `worker_count` int NOT NULL DEFAULT 1,
  `candidate_ids_json` longtext NOT NULL,
  `status` varchar(16) NOT NULL,
  `total_count` bigint NOT NULL DEFAULT 0,
  `processed_count` bigint NOT NULL DEFAULT 0,
  `success_count` bigint NOT NULL DEFAULT 0,
  `failed_count` bigint NOT NULL DEFAULT 0,
  `skipped_existing_count` bigint NOT NULL DEFAULT 0,
  `unclassified_count` bigint NOT NULL DEFAULT 0,
  `ambiguous_count` bigint NOT NULL DEFAULT 0,
  `conflict_count` bigint NOT NULL DEFAULT 0,
  `remaining_count` bigint NOT NULL DEFAULT 0,
  `last_failure_message` varchar(2048) DEFAULT NULL,
  `started_at` datetime DEFAULT NULL,
  `completed_at` datetime DEFAULT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `active_recognition_type` varchar(32) GENERATED ALWAYS AS (
    CASE
      WHEN `deleted` = 0 AND `status` IN ('WAITING', 'RUNNING') THEN `recognition_type`
      ELSE NULL
    END
  ),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_batch_recognition_task_active_type` (`tenant_id`, `active_recognition_type`),
  KEY `idx_dcc_batch_recognition_task_type_status` (`recognition_type`, `status`, `id`),
  KEY `idx_dcc_batch_recognition_task_status` (`status`, `id`),
  KEY `idx_dcc_batch_recognition_task_operator` (`operator_user_id`, `create_time`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_recognition_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `controlled_file_id` bigint NOT NULL,
  `recognition_scope` varchar(32) NOT NULL,
  `recognition_method` varchar(32) NOT NULL,
  `recognition_version` varchar(64) NOT NULL,
  `status` varchar(16) NOT NULL,
  `matched_project_code_id` bigint DEFAULT NULL,
  `matched_project_alias_id` bigint DEFAULT NULL,
  `matched_project_alias_text` varchar(255) DEFAULT NULL,
  `matched_project_alias_source` varchar(32) DEFAULT NULL,
  `recognized_product_code` varchar(255) DEFAULT NULL,
  `recognized_product_name` varchar(255) DEFAULT NULL,
  `match_type` varchar(32) DEFAULT NULL,
  `match_text` varchar(255) DEFAULT NULL,
  `failure_stage` varchar(64) DEFAULT NULL,
  `failure_code` varchar(64) DEFAULT NULL,
  `failure_message` varchar(2048) DEFAULT NULL,
  `file_type_taxonomy_id` bigint DEFAULT NULL,
  `file_type_level1` varchar(64) DEFAULT NULL,
  `file_type_level2` varchar(128) DEFAULT NULL,
  `file_type_level3` varchar(128) DEFAULT NULL,
  `file_type_level4` varchar(128) DEFAULT NULL,
  `file_type_level5` varchar(128) DEFAULT NULL,
  `batch_task_id` bigint DEFAULT NULL,
  `recognized_by` bigint DEFAULT NULL,
  `recognized_time` datetime DEFAULT NULL,
  `source_file_id` bigint DEFAULT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_file_recognition_record_biz`
    (`controlled_file_id`, `recognition_scope`, `recognition_method`, `recognition_version`),
  KEY `idx_dcc_file_recognition_record_batch` (`tenant_id`, `batch_task_id`),
  KEY `idx_dcc_recognition_record_taxonomy` (`tenant_id`, `file_type_taxonomy_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_recognition_claim` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `controlled_file_id` bigint NOT NULL,
  `recognition_scope` varchar(32) NOT NULL,
  `claimed_by` bigint NOT NULL,
  `claim_task_id` bigint DEFAULT NULL,
  `claimed_at` datetime NOT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_file_recognition_claim_scope`
    (`controlled_file_id`, `recognition_scope`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_signature_binding` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `signature_id` bigint NOT NULL,
  `controlled_file_id` bigint NOT NULL,
  `original_evidence_hash` varchar(128) NOT NULL,
  `controlled_copy_file_id` bigint NOT NULL,
  `controlled_copy_object_key` varchar(1024) NOT NULL,
  `controlled_copy_sha256` char(64) NOT NULL,
  `controlled_copy_hash_algorithm` varchar(32) NOT NULL DEFAULT 'SHA256',
  `bound_at` datetime NOT NULL,
  `bound_by` bigint DEFAULT NULL,
  `binding_event_key` varchar(128) NOT NULL,
  `binding_payload_version` varchar(32) NOT NULL DEFAULT 'v2',
  `binding_hash_algorithm` varchar(32) NOT NULL DEFAULT 'SHA256',
  `binding_hash` char(64) NOT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_signature_binding_signature` (`tenant_id`, `signature_id`, `deleted`),
  KEY `idx_dcc_signature_binding_file` (`tenant_id`, `controlled_file_id`),
  KEY `idx_dcc_signature_binding_copy` (`tenant_id`, `controlled_copy_file_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_signature_reissue_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `controlled_file_id` bigint NOT NULL,
  `signature_id` bigint NOT NULL,
  `before_evidence_hash` varchar(128) NOT NULL,
  `before_evidence_key_version` varchar(128) NOT NULL,
  `before_evidence_status` varchar(32) NOT NULL,
  `after_evidence_hash` varchar(128) NOT NULL,
  `after_evidence_key_version` varchar(128) NOT NULL,
  `after_evidence_status` varchar(32) NOT NULL,
  `reissued_by` bigint NOT NULL,
  `reissued_at` datetime NOT NULL,
  `request_id` varchar(128) NOT NULL,
  `reason` varchar(1024) NOT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_dcc_signature_reissue_file` (`tenant_id`, `controlled_file_id`, `deleted`),
  KEY `idx_dcc_signature_reissue_signature` (`tenant_id`, `signature_id`, `deleted`),
  UNIQUE KEY `uk_dcc_signature_reissue_request` (`tenant_id`, `signature_id`, `request_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_source_ownership` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `source_file_id` BIGINT NOT NULL,
  `origin_source_file_id` BIGINT NOT NULL,
  `source_sha256` VARCHAR(64) NOT NULL,
  `ownership_type` VARCHAR(32) NOT NULL,
  `claimed_by` BIGINT NULL,
  `claimed_time` DATETIME NOT NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_source_owner_file` (`tenant_id`, `controlled_file_id`),
  UNIQUE KEY `uk_dcc_source_owner_source` (`tenant_id`, `source_file_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_source_migration` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `controlled_file_id` BIGINT NOT NULL,
  `legacy_source_file_id` BIGINT NOT NULL,
  `isolated_source_file_id` BIGINT NULL,
  `source_sha256` VARCHAR(64) NULL,
  `migration_status` VARCHAR(32) NOT NULL,
  `error_message` VARCHAR(1000) NULL,
  `migrated_by` BIGINT NULL,
  `migrated_time` DATETIME NULL,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `create_time` DATETIME NULL,
  `update_time` DATETIME NULL,
  `creator` VARCHAR(64) NULL,
  `updater` VARCHAR(64) NULL,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_source_migration_file` (`tenant_id`, `controlled_file_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `owner_company_id` BIGINT NOT NULL,
  `product_master_id` BIGINT NULL,
  `project_code_id` BIGINT NULL,
  `first_obtained_date` DATE NULL,
  `current_version_id` BIGINT NULL,
  `pending_version_id` BIGINT NULL,
  `current_snapshot_id` BIGINT NULL,
  `status` VARCHAR(32) NOT NULL,
  `row_version` INT NOT NULL DEFAULT 0,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_master_status` CHECK (`status` IN
    ('DRAFT', 'PENDING_FIRST_EFFECTIVE', 'ACTIVE', 'EXPIRED_UNRENEWED', 'VOIDED')),
  KEY `idx_dcc_reg_cert_owner_product` (`tenant_id`, `owner_company_id`, `product_master_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_version` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `certificate_id` BIGINT NOT NULL,
  `version_no` INT NOT NULL,
  `version_type` VARCHAR(32) NOT NULL,
  `certificate_no` VARCHAR(128) NULL,
  `approval_date` DATE NULL,
  `effective_date` DATE NULL,
  `expiry_date` DATE NULL,
  `classification` VARCHAR(64) NULL,
  `category_changed` TINYINT NOT NULL DEFAULT 0,
  `base_snapshot_id` BIGINT NULL,
  `remark` VARCHAR(1024) NULL,
  `status` VARCHAR(32) NOT NULL,
  `current_unique_flag` TINYINT NULL,
  `pending_unique_flag` TINYINT NULL,
  `formalized_at` DATETIME NULL,
  `formalized_by` BIGINT NULL,
  `voided_at` DATETIME NULL,
  `voided_by` BIGINT NULL,
  `void_reason` VARCHAR(1024) NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_version_type` CHECK
    (`version_type` IN ('INITIAL_CERTIFICATE', 'RENEWAL_CERTIFICATE')),
  CONSTRAINT `chk_dcc_reg_cert_version_status` CHECK
    (`status` IN ('DRAFT', 'PENDING_EFFECTIVE', 'CURRENT', 'OLD', 'VOIDED')),
  UNIQUE KEY `uk_dcc_reg_cert_version_no` (`tenant_id`, `certificate_id`, `version_no`),
  UNIQUE KEY `uk_dcc_reg_cert_current` (`tenant_id`, `certificate_id`, `current_unique_flag`),
  UNIQUE KEY `uk_dcc_reg_cert_pending` (`tenant_id`, `certificate_id`, `pending_unique_flag`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `version_id` BIGINT NOT NULL,
  `revision_no` INT NOT NULL,
  `source_change_id` BIGINT NULL,
  `facts_json` VARCHAR(65535) NOT NULL,
  `product_name` VARCHAR(255) NOT NULL,
  `registrant_name` VARCHAR(255) NULL,
  `model_specification` VARCHAR(2000) NULL,
  `structure_composition` VARCHAR(4000) NULL,
  `intended_use` VARCHAR(4000) NULL,
  `technical_requirements` VARCHAR(4000) NULL,
  `residence_address` VARCHAR(1000) NULL,
  `production_address` VARCHAR(1000) NULL,
  `entrusted_production` TINYINT DEFAULT NULL,
  `self_production` TINYINT DEFAULT NULL,
  `entrusted_enterprises_json` VARCHAR(8000) NOT NULL,
  `entrusted_enterprise_count` INT NULL,
  `effective_at` DATETIME NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_production_mode` CHECK
    ((`entrusted_production` = 0 AND `self_production` = 0 AND `entrusted_enterprises_json` = '[]')
      OR ((`entrusted_production` = 1 OR `self_production` = 1)
        AND ((`entrusted_production` = 1 AND `entrusted_enterprises_json` <> '[]')
          OR (`entrusted_production` = 0 AND `entrusted_enterprises_json` = '[]')))),
  UNIQUE KEY `uk_dcc_reg_cert_snapshot_revision` (`tenant_id`, `version_id`, `revision_no`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_snapshot_entrusted` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `snapshot_id` BIGINT NOT NULL,
  `enterprise_id` BIGINT NOT NULL,
  `enterprise_name_snapshot` VARCHAR(255) NOT NULL,
  `sort_order` INT NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_reg_cert_entrusted` (`tenant_id`, `snapshot_id`, `enterprise_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `owner_type` VARCHAR(32) NOT NULL,
  `owner_id` BIGINT NOT NULL,
  `file_kind` VARCHAR(64) NOT NULL,
  `infra_file_id` BIGINT NOT NULL,
  `original_name` VARCHAR(512) NOT NULL,
  `mime_type` VARCHAR(128) NOT NULL,
  `file_size` BIGINT NOT NULL,
  `sha256` CHAR(64) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `bound_file_unique_flag` BIGINT NULL,
  `bound_at` DATETIME NULL,
  `bound_by` BIGINT NULL,
  `dcc_project_code_id` BIGINT NULL,
  `file_type_taxonomy_id` BIGINT NULL,
  `file_type_level1` VARCHAR(64) NULL,
  `file_type_level2` VARCHAR(128) NULL,
  `file_type_level3` VARCHAR(128) NULL,
  `file_type_level4` VARCHAR(128) NULL,
  `file_type_level5` VARCHAR(128) NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_file_owner_type` CHECK
    (`owner_type` IN ('VERSION', 'CHANGE', 'SUPPORTING_DOCUMENT')),
  CONSTRAINT `chk_dcc_reg_cert_file_kind` CHECK (`file_kind` IN ('REGISTRATION_CERTIFICATE','CERTIFICATE_ATTACHMENT','FDA_PRODUCT_DESCRIPTION',
  'FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING','FDA_PRODUCT_DESCRIPTION_OTHER',
  'CHANGE_APPROVAL','CHANGE_MODEL_SPECIFICATION','CHANGE_TECHNICAL_REQUIREMENTS','CHANGE_OTHER_FILE',
  'RENEWAL_ACCEPTANCE_RECEIPT','RENEWAL_SUPPLEMENT_NOTICE','CE_RENEWAL_CONTRACT','CE_RENEWAL_QUOTATION',
  'CE_PRODUCT_PROOF_LETTER','CE_DOC','CE_IFU','CE_OTHER_FILE',
  'DOMESTIC_MODEL_SPECIFICATION','DOMESTIC_TECHNICAL_REQUIREMENTS','DOMESTIC_INSTRUCTIONS','DOMESTIC_OTHER_FILE',
  'FDA_SE_LETTER','FDA_INDICATIONS_FOR_USE')),
  CONSTRAINT `chk_dcc_reg_cert_file_status` CHECK
    (`status` IN ('STAGED', 'BOUND', 'CLEANUP_REQUIRED', 'VOIDED')),
  UNIQUE KEY `uk_dcc_reg_cert_bound_file` (`tenant_id`, `bound_file_unique_flag`),
  KEY `idx_dcc_reg_cert_file_project_code` (`tenant_id`, `dcc_project_code_id`),
  KEY `idx_dcc_reg_cert_file_taxonomy` (`tenant_id`, `file_type_taxonomy_id`, `deleted`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `owner_company_id` BIGINT NULL,
  `certificate_id` BIGINT NULL,
  `requested_owner_company_id` BIGINT NULL,
  `requested_certificate_id` BIGINT NULL,
  `version_id` BIGINT NULL,
  `snapshot_id` BIGINT NULL,
  `business_file_id` BIGINT NULL,
  `event_key` VARCHAR(256) NOT NULL,
  `event_type` VARCHAR(64) NOT NULL,
  `actor_id` BIGINT NULL,
  `result` VARCHAR(32) NOT NULL,
  `result_code` VARCHAR(64) NULL,
  `request_trace_id` VARCHAR(128) NOT NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `occurred_at` DATETIME NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_audit_event_key` CHECK (TRIM(`event_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_audit_result` CHECK (`result` IN ('SUCCESS', 'FAILURE')),
  CONSTRAINT `chk_dcc_reg_cert_audit_trusted_identity` CHECK (
    (`result` = 'SUCCESS'
      AND `owner_company_id` IS NOT NULL AND `owner_company_id` > 0
      AND `certificate_id` IS NOT NULL AND `certificate_id` > 0)
    OR (`result` = 'FAILURE'
      AND ((`owner_company_id` IS NULL AND `certificate_id` IS NULL)
        OR (`owner_company_id` IS NOT NULL AND `owner_company_id` > 0
          AND `certificate_id` IS NOT NULL AND `certificate_id` > 0)))
  ),
  CONSTRAINT `chk_dcc_reg_cert_audit_trace` CHECK (TRIM(`request_trace_id`) <> ''),
  UNIQUE KEY `uk_dcc_reg_cert_audit_event` (`tenant_id`, `event_key`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_lifecycle_event` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `owner_company_id` BIGINT NOT NULL,
  `certificate_id` BIGINT NOT NULL,
  `source_version_id` BIGINT NULL,
  `target_version_id` BIGINT NULL,
  `source_snapshot_id` BIGINT NULL,
  `target_snapshot_id` BIGINT NULL,
  `event_key` VARCHAR(256) NOT NULL,
  `event_type` VARCHAR(64) NOT NULL,
  `event_sequence` INT NOT NULL,
  `baseline_row_version` INT NULL,
  `baseline_snapshot_revision` INT NULL,
  `actor_id` BIGINT NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `occurred_at` DATETIME NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_lifecycle_event_key` CHECK (TRIM(`event_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_lifecycle_event_type` CHECK (`event_type` IN
    ('RENEWAL_UPLOADED', 'ACTIVATION_APPLIED', 'SUPPORTING_DOCUMENT_UPLOADED',
     'SUPPORTING_DOCUMENT_CONFIRMED', 'SUPPORTING_DOCUMENT_REJECTED',
     'SUPPORTING_DOCUMENT_EFFECTIVE',
     'CHANGE_SUBMITTED', 'CHANGE_APPLIED', 'CANDIDATE_VOIDED', 'CERTIFICATE_VOIDED')),
  CONSTRAINT `chk_dcc_reg_cert_lifecycle_sequence` CHECK (`event_sequence` > 0),
  UNIQUE KEY `uk_dcc_reg_cert_lifecycle_event_key` (`tenant_id`, `event_key`),
  UNIQUE KEY `uk_dcc_reg_cert_lifecycle_sequence` (`tenant_id`, `certificate_id`, `event_sequence`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_activation_replay` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `activation_event_id` BIGINT NOT NULL,
  `source_event_id` BIGINT NOT NULL,
  `certificate_id` BIGINT NOT NULL,
  `source_sequence` INT NOT NULL,
  `applied_sequence` INT NOT NULL,
  `replay_result` VARCHAR(32) NOT NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_activation_replay_order` CHECK
    (`source_sequence` > 0 AND `applied_sequence` > 0),
  CONSTRAINT `chk_dcc_reg_cert_activation_replay_result` CHECK
    (`replay_result` IN ('APPLIED', 'SKIPPED')),
  UNIQUE KEY `uk_dcc_reg_cert_activation_source` (`tenant_id`, `activation_event_id`, `source_event_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_supporting_document` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `owner_company_id` BIGINT NOT NULL,
  `certificate_id` BIGINT NOT NULL,
  `version_id` BIGINT NOT NULL,
  `business_file_id` BIGINT NULL,
  `document_type` VARCHAR(64) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `open_unique_flag` BIGINT NULL,
  `row_version` INT NOT NULL DEFAULT 1,
  `uploaded_at` DATETIME NOT NULL,
  `uploaded_by` BIGINT NOT NULL,
  `confirmed_at` DATETIME NULL,
  `confirmed_by` BIGINT NULL,
  `rejected_at` DATETIME NULL,
  `rejected_by` BIGINT NULL,
  `reject_reason` VARCHAR(1024) NULL,
  `voided_at` DATETIME NULL,
  `voided_by` BIGINT NULL,
  `void_reason` VARCHAR(1024) NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_support_type` CHECK (`document_type` IN
    ('RENEWAL_ACCEPTANCE_RECEIPT', 'RENEWAL_SUPPLEMENT_NOTICE')),
  CONSTRAINT `chk_dcc_reg_cert_support_status` CHECK (`status` IN
    ('EFFECTIVE', 'REJECTED', 'VOIDED')),
  CONSTRAINT `chk_dcc_reg_cert_support_reject_reason` CHECK (
    `status` <> 'REJECTED' OR (`reject_reason` IS NOT NULL AND TRIM(`reject_reason`) <> '')
  ),
  UNIQUE KEY `uk_dcc_reg_cert_support_open` (`tenant_id`, `certificate_id`, `document_type`, `open_unique_flag`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_change` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `owner_company_id` BIGINT NOT NULL,
  `certificate_id` BIGINT NOT NULL,
  `source_version_id` BIGINT NOT NULL,
  `source_snapshot_id` BIGINT NOT NULL,
  `resulting_snapshot_id` BIGINT NULL,
  `event_id` BIGINT NOT NULL,
  `approval_request_id` BIGINT NULL,
  `approval_date` DATE NULL,
  `selected_change_types_json` VARCHAR(8000) NOT NULL,
  `selected_item_count` INT NULL,
  `status` VARCHAR(32) NOT NULL,
  `row_version` INT NOT NULL DEFAULT 1,
  `actor_id` BIGINT NOT NULL,
  `reviewer_user_id` BIGINT NULL,
  `reviewed_at` DATETIME NULL,
  `applied_at` DATETIME NULL,
  `voided_at` DATETIME NULL,
  `voided_by` BIGINT NULL,
  `void_reason` VARCHAR(1024) NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_change_status_v2` CHECK (`status` IN ('PENDING_APPROVAL', 'APPLIED', 'REJECTED', 'VOIDED', 'WITHDRAWN')),
  CONSTRAINT `chk_dcc_reg_cert_change_selected_count` CHECK (`selected_item_count` > 0),
  UNIQUE KEY `uk_dcc_reg_cert_change_event` (`tenant_id`, `event_id`),
  UNIQUE KEY `uk_dcc_reg_cert_change_approval_request` (`tenant_id`, `approval_request_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_change_item` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `change_id` BIGINT NOT NULL,
  `item_type` VARCHAR(64) NOT NULL,
  `before_value_json` VARCHAR(8000) NOT NULL,
  `after_value_json` VARCHAR(8000) NOT NULL,
  `sort_order` INT NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_change_item_type` CHECK (`item_type` IN
    ('PRODUCT_NAME', 'REGISTRANT_NAME', 'MODEL_SPECIFICATION', 'STRUCTURE_COMPOSITION',
     'INTENDED_USE', 'TECHNICAL_REQUIREMENTS', 'RESIDENCE_ADDRESS', 'PRODUCTION_ADDRESS',
     'OTHER_CONTENT', 'CERTIFICATE_INFORMATION', 'PRODUCTION_RELATION')),
  CONSTRAINT `chk_dcc_reg_cert_change_item_value` CHECK (`sort_order` > 0),
  UNIQUE KEY `uk_dcc_reg_cert_change_item_type` (`tenant_id`, `change_id`, `item_type`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_reminder_config` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `active_unique_flag` BIGINT NULL,
  `enabled` BOOLEAN NOT NULL DEFAULT TRUE,
  `daily_run_time` VARCHAR(5) NOT NULL DEFAULT '09:00',
  `timezone` VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai',
  `threshold_days_json` VARCHAR(8000) NOT NULL,
  `threshold_recipient_user_ids_json` VARCHAR(8000) NOT NULL DEFAULT '{}',
  `row_version` INT NOT NULL DEFAULT 1,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_reminder_config_time` CHECK
    (REGEXP_LIKE(`daily_run_time`, '^[0-2][0-9]:[0-5][0-9]$') AND `daily_run_time` <= '23:59'),
  CONSTRAINT `chk_dcc_reg_cert_reminder_config_timezone` CHECK (`timezone` = 'Asia/Shanghai'),
  CONSTRAINT `chk_dcc_reg_cert_reminder_config_revision` CHECK (`row_version` > 0),
  UNIQUE KEY `uk_dcc_reg_cert_reminder_config_active` (`tenant_id`, `active_unique_flag`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_daily_run` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `business_date` DATE NOT NULL,
  `run_key` VARCHAR(128) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `retry_count` INT NOT NULL DEFAULT 0,
  `failure_reason` VARCHAR(1024) NULL,
  `started_at` DATETIME NOT NULL,
  `finished_at` DATETIME NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_daily_run_key` CHECK (TRIM(`run_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_daily_run_status` CHECK (`status` IN ('RUNNING', 'SUCCESS', 'FAILED')),
  CONSTRAINT `chk_dcc_reg_cert_daily_run_failure` CHECK (
    `status` <> 'FAILED' OR (`failure_reason` IS NOT NULL AND TRIM(`failure_reason`) <> '')
  ),
  CONSTRAINT `chk_dcc_reg_cert_daily_run_success` CHECK (`status` <> 'SUCCESS' OR `finished_at` IS NOT NULL),
  CONSTRAINT `chk_dcc_reg_cert_daily_run_retry` CHECK (`retry_count` >= 0),
  UNIQUE KEY `uk_dcc_reg_cert_daily_run_date` (`tenant_id`, `business_date`),
  UNIQUE KEY `uk_dcc_reg_cert_daily_run_key` (`tenant_id`, `run_key`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_reminder_occurrence` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `run_id` BIGINT NOT NULL,
  `owner_company_id` BIGINT NOT NULL,
  `certificate_id` BIGINT NOT NULL,
  `version_id` BIGINT NOT NULL,
  `supporting_document_id` BIGINT NULL,
  `reminder_type` VARCHAR(64) NOT NULL,
  `threshold_level` VARCHAR(16) NOT NULL,
  `business_date` DATE NOT NULL,
  `due_date` DATE NOT NULL,
  `event_key` VARCHAR(256) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `suppressed_by_occurrence_id` BIGINT NULL,
  `suppress_reason` VARCHAR(512) NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_reminder_occurrence_key` CHECK (TRIM(`event_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_reminder_occurrence_type` CHECK (`reminder_type` IN
    ('CERTIFICATE_EXPIRY', 'RENEWAL_UPLOAD', 'SUPPORTING_DOCUMENT')),
  CONSTRAINT `chk_dcc_reg_cert_reminder_occurrence_threshold` CHECK (`threshold_level` IN
    ('T_30', 'T_8', 'T_2', 'T_1', 'CE_T_18', 'CE_T_12', 'CE_T_3')),
  CONSTRAINT `chk_dcc_reg_cert_reminder_occurrence_status` CHECK (`status` IN
    ('PENDING_DELIVERY', 'SUPPRESSED', 'DELIVERED', 'CLEARED', 'FAILED')),
  CONSTRAINT `chk_dcc_reg_cert_reminder_occurrence_suppression` CHECK (
    `status` <> 'SUPPRESSED'
    OR (`suppressed_by_occurrence_id` IS NOT NULL
      AND `suppress_reason` IS NOT NULL
      AND TRIM(`suppress_reason`) <> '')
  ),
  UNIQUE KEY `uk_dcc_reg_cert_reminder_occurrence_key` (`tenant_id`, `event_key`),
  UNIQUE KEY `uk_dcc_reg_cert_reminder_occurrence_run` (`tenant_id`, `run_id`, `certificate_id`, `reminder_type`, `threshold_level`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_reminder_delivery` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `occurrence_id` BIGINT NOT NULL,
  `recipient_user_id` BIGINT NOT NULL,
  `recipient_company_id` BIGINT NULL,
  `delivery_key` VARCHAR(256) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `notify_message_id` BIGINT NULL,
  `attempt_count` INT NOT NULL DEFAULT 0,
  `last_failure_code` VARCHAR(64) NULL,
  `last_failure_reason` VARCHAR(1024) NULL,
  `sent_at` DATETIME NULL,
  `next_retry_at` DATETIME NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_dcc_reg_cert_reminder_delivery_key` CHECK (TRIM(`delivery_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_reminder_delivery_recipient` CHECK (`recipient_user_id` > 0),
  CONSTRAINT `chk_dcc_reg_cert_reminder_delivery_status` CHECK (`status` IN
    ('PENDING', 'SENDING', 'SENT', 'FAILED')),
  CONSTRAINT `chk_dcc_reg_cert_reminder_delivery_message` CHECK (
    `status` <> 'SENT' OR (`notify_message_id` IS NOT NULL AND `notify_message_id` > 0 AND `sent_at` IS NOT NULL)
  ),
  CONSTRAINT `chk_dcc_reg_cert_reminder_delivery_failure` CHECK (
    `status` <> 'FAILED'
    OR (`last_failure_reason` IS NOT NULL AND TRIM(`last_failure_reason`) <> '')
  ),
  CONSTRAINT `chk_dcc_reg_cert_reminder_delivery_attempt` CHECK (`attempt_count` >= 0),
  UNIQUE KEY `uk_dcc_reg_cert_reminder_delivery_key` (`tenant_id`, `delivery_key`),
  UNIQUE KEY `uk_dcc_reg_cert_reminder_delivery_recipient` (`tenant_id`, `occurrence_id`, `recipient_user_id`)
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_access_request` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `owner_company_id` BIGINT NOT NULL,
  `certificate_id` BIGINT NOT NULL,
  `requester_user_id` BIGINT NOT NULL,
  `request_type` VARCHAR(32) NOT NULL,
  `request_key` VARCHAR(256) NOT NULL,
  `bpm_process_instance_id` VARCHAR(128) NULL,
  `purpose` VARCHAR(512) NOT NULL,
  `project_code_id` BIGINT NULL,
  `status` VARCHAR(32) NOT NULL,
  `requested_at` DATETIME NOT NULL,
  `completed_at` DATETIME NULL,
  `withdrawn_at` DATETIME NULL,
  `withdraw_reason` VARCHAR(512) NULL,
  `reject_reason` VARCHAR(1000) NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` BIT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_reg_cert_access_request_key` (`tenant_id`, `request_key`),
  UNIQUE KEY `uk_dcc_reg_cert_access_request_bpm` (`tenant_id`, `bpm_process_instance_id`),
  CONSTRAINT `chk_dcc_reg_cert_access_request_type` CHECK (`request_type` IN
    ('VIEW_OLD_CERTIFICATE', 'DOWNLOAD_FILE', 'UPLOAD_CERTIFICATE')),
  CONSTRAINT `chk_dcc_reg_cert_access_request_status` CHECK (`status` IN
    ('SUBMITTED', 'BPM_BOUND', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'REVOKED')),
  CONSTRAINT `chk_dcc_reg_cert_access_request_key` CHECK (TRIM(`request_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_access_request_purpose` CHECK (TRIM(`purpose`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_access_request_reject` CHECK (
    `status` <> 'REJECTED' OR (`reject_reason` IS NOT NULL AND TRIM(`reject_reason`) <> '')
  ),
  CONSTRAINT `chk_dcc_reg_cert_access_request_withdraw` CHECK (
    `status` <> 'WITHDRAWN' OR `withdrawn_at` IS NOT NULL
  )
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_access_request_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `request_id` BIGINT NOT NULL,
  `business_file_id` BIGINT NOT NULL,
  `file_kind` VARCHAR(64) NOT NULL,
  `download_requested` BOOLEAN NOT NULL DEFAULT FALSE,
  `status` VARCHAR(32) NOT NULL,
  `detail_json` VARCHAR(8000) NOT NULL DEFAULT '{}',
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` BIT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_reg_cert_request_file_scope` (`tenant_id`, `request_id`, `business_file_id`),
  CONSTRAINT `chk_dcc_reg_cert_request_file_kind` CHECK (TRIM(`file_kind`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_request_file_download_v2` CHECK (
    (`download_requested` = TRUE AND `status` IN ('REQUESTED', 'APPROVED', 'REJECTED', 'GRANTED', 'WITHDRAWN'))
    OR (`download_requested` = FALSE AND `status` IN ('REQUESTED', 'APPROVED', 'REJECTED', 'WITHDRAWN'))
  )
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_bpm_binding` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `request_id` BIGINT NOT NULL,
  `business_key` VARCHAR(256) NOT NULL,
  `bpm_process_instance_id` VARCHAR(128) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `created_at` DATETIME NOT NULL,
  `completed_at` DATETIME NULL,
  `detail_json` VARCHAR(8000) NOT NULL DEFAULT '{}',
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_reg_cert_bpm_binding_business` (`tenant_id`, `business_key`),
  UNIQUE KEY `uk_dcc_reg_cert_bpm_binding_process` (`tenant_id`, `bpm_process_instance_id`),
  CONSTRAINT `chk_dcc_reg_cert_bpm_binding_key` CHECK (TRIM(`business_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_bpm_binding_instance` CHECK (TRIM(`bpm_process_instance_id`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_bpm_binding_status` CHECK (`status` IN
    ('RUNNING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'CANCELLED'))
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_grant` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `request_id` BIGINT NOT NULL,
  `request_file_id` BIGINT NULL,
  `owner_company_id` BIGINT NOT NULL,
  `certificate_id` BIGINT NOT NULL,
  `business_file_id` BIGINT NULL,
  `grantee_user_id` BIGINT NOT NULL,
  `grant_type` VARCHAR(32) NOT NULL,
  `grant_key` VARCHAR(256) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `granted_at` DATETIME NOT NULL,
  `expires_at` DATETIME NULL,
  `revoked_at` DATETIME NULL,
  `revoked_by` BIGINT NULL,
  `revoke_reason` VARCHAR(512) NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` BIT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_reg_cert_grant_key` (`tenant_id`, `grant_key`),
  UNIQUE KEY `uk_dcc_reg_cert_grant_request_file` (`tenant_id`, `request_file_id`, `grant_type`),
  CONSTRAINT `chk_dcc_reg_cert_grant_key` CHECK (TRIM(`grant_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_grant_type` CHECK (`grant_type` IN
    ('VIEW_OLD_CERTIFICATE', 'DOWNLOAD')),
  CONSTRAINT `chk_dcc_reg_cert_grant_status` CHECK (`status` IN
    ('ACTIVE', 'EXPIRED', 'REVOKED', 'CONSUMED')),
  CONSTRAINT `chk_dcc_reg_cert_grant_file_scope` CHECK (
    (`grant_type` = 'DOWNLOAD' AND `request_file_id` IS NOT NULL AND `business_file_id` IS NOT NULL)
    OR (`grant_type` = 'VIEW_OLD_CERTIFICATE' AND `request_file_id` IS NULL)
  ),
  CONSTRAINT `chk_dcc_reg_cert_grant_window` CHECK (`expires_at` > `granted_at`),
  CONSTRAINT `chk_dcc_reg_cert_grant_revoke` CHECK (
    `status` <> 'REVOKED'
    OR (`revoked_at` IS NOT NULL AND `revoked_by` IS NOT NULL
      AND `revoke_reason` IS NOT NULL AND TRIM(`revoke_reason`) <> '')
  )
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_download_consumption` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `grant_id` BIGINT NOT NULL,
  `business_file_id` BIGINT NOT NULL,
  `attempt_key` VARCHAR(256) NOT NULL,
  `result` VARCHAR(32) NOT NULL,
  `success_unique_flag` BIGINT GENERATED ALWAYS AS (
    CASE WHEN `result` = 'SUCCESS' THEN 1 ELSE NULL END
  ),
  `started_at` DATETIME NOT NULL,
  `completed_at` DATETIME NULL,
  `failure_reason` VARCHAR(1024) NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` BIT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_reg_cert_download_once` (`tenant_id`, `grant_id`, `business_file_id`, `success_unique_flag`),
  UNIQUE KEY `uk_dcc_reg_cert_download_attempt` (`tenant_id`, `attempt_key`),
  CONSTRAINT `chk_dcc_reg_cert_download_key` CHECK (TRIM(`attempt_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_download_result` CHECK (`result` IN
    ('SUCCESS', 'FAILED_BEFORE_START', 'FAILED_AFTER_START')),
  CONSTRAINT `chk_dcc_reg_cert_download_success` CHECK (
    (`result` = 'SUCCESS' AND `success_unique_flag` = 1)
    OR (`result` <> 'SUCCESS' AND `success_unique_flag` IS NULL)
  )
);

CREATE TABLE IF NOT EXISTS `dcc_registration_certificate_access_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  `request_id` BIGINT NULL,
  `grant_id` BIGINT NULL,
  `business_file_id` BIGINT NULL,
  `actor_user_id` BIGINT NOT NULL,
  `event_type` VARCHAR(64) NOT NULL,
  `event_key` VARCHAR(256) NOT NULL,
  `result` VARCHAR(32) NOT NULL,
  `occurred_at` DATETIME NOT NULL,
  `detail_json` VARCHAR(8000) NOT NULL,
  `creator` VARCHAR(64) DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` BIT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_reg_cert_access_audit_key` (`tenant_id`, `event_key`),
  CONSTRAINT `chk_dcc_reg_cert_access_audit_key` CHECK (TRIM(`event_key`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_access_audit_type` CHECK (TRIM(`event_type`) <> ''),
  CONSTRAINT `chk_dcc_reg_cert_access_audit_result` CHECK (`result` IN ('SUCCESS', 'FAILURE'))
);

CREATE TABLE IF NOT EXISTS dcc_workflow_lifecycle_event (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL,
 event_key VARCHAR(255) NOT NULL, event_type VARCHAR(32) NOT NULL,
 master_id BIGINT NOT NULL, controlled_file_id BIGINT NOT NULL,
 previous_active_file_id BIGINT NULL, version_no VARCHAR(64) NOT NULL,
 approval_process_instance_id VARCHAR(128) NOT NULL, occurred_at DATETIME NOT NULL,
 delivery_status VARCHAR(32) NOT NULL,
 UNIQUE (tenant_id,event_key)
);

CREATE TABLE IF NOT EXISTS dcc_workflow_obsolete_archive (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 tenant_id BIGINT NOT NULL, controlled_file_id BIGINT NOT NULL,
 obsolete_time DATETIME NOT NULL, status VARCHAR(32) NOT NULL,
 UNIQUE(tenant_id,controlled_file_id)
);

CREATE TABLE IF NOT EXISTS dcc_project_application_attributes (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, project_code_id BIGINT NOT NULL,
 application_type VARCHAR(16) NOT NULL, application_id BIGINT NOT NULL, application_round INT NOT NULL,
 source_application_id BIGINT NULL, source_application_round INT NULL,
 default_source_json LONGTEXT NOT NULL, actual_attributes_json LONGTEXT NOT NULL, submitted BIT NOT NULL,
 tenant_id BIGINT NOT NULL DEFAULT 0, creator VARCHAR(64), updater VARCHAR(64),
 create_time DATETIME, update_time DATETIME, deleted BIT NOT NULL DEFAULT 0,
 UNIQUE(tenant_id, application_type, application_id, application_round)
);
CREATE TABLE IF NOT EXISTS dcc_folder_template (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(128) NOT NULL, description VARCHAR(2048),
 active BIT NOT NULL, structure_json LONGTEXT NOT NULL, edited_by_user_id BIGINT NOT NULL, ever_used BIT NOT NULL,
 tenant_id BIGINT NOT NULL DEFAULT 0, creator VARCHAR(64), updater VARCHAR(64),
 create_time DATETIME, update_time DATETIME, deleted BIT NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS dcc_folder_template_history (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, template_id BIGINT NOT NULL, operator_user_id BIGINT NOT NULL,
 operation VARCHAR(16) NOT NULL, before_json LONGTEXT, after_json LONGTEXT,
 tenant_id BIGINT NOT NULL DEFAULT 0, creator VARCHAR(64), updater VARCHAR(64),
 create_time DATETIME, update_time DATETIME, deleted BIT NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS dcc_project_folder (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, project_code_id BIGINT NOT NULL, parent_id BIGINT NOT NULL,
 in_archive BIT NOT NULL DEFAULT 0,
 name VARCHAR(128) NOT NULL, sort_order INT NOT NULL, active BIT NOT NULL,
 source_template_id BIGINT NULL, source_node_key VARCHAR(64) NULL,
 tenant_id BIGINT NOT NULL DEFAULT 0, creator VARCHAR(64), updater VARCHAR(64),
 create_time DATETIME, update_time DATETIME, deleted BIT NOT NULL DEFAULT 0,
 UNIQUE(tenant_id, project_code_id, source_node_key)
);

CREATE TABLE IF NOT EXISTS dcc_project_product_create_request (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    project_name VARCHAR(255) NOT NULL,
    project_code VARCHAR(128) NOT NULL,
    project_leader VARCHAR(128) NOT NULL,
    project_leader_user_id BIGINT NULL,
    default_attributes_json LONGTEXT NULL,
    folder_template_id BIGINT NULL,
    folder_template_snapshot_json LONGTEXT NULL,
    product_code VARCHAR(128) NOT NULL,
    product_name VARCHAR(512) NOT NULL,
    classification VARCHAR(32) NOT NULL,
    remark VARCHAR(2048) NULL,
    creation_reason VARCHAR(500) NULL,
    write_attempt_no INT NULL,
    write_reason VARCHAR(500) NULL,
    write_operator_user_id BIGINT NULL,
    status VARCHAR(32) NOT NULL,
    applicant_user_id BIGINT NOT NULL,
    reviewer_user_id BIGINT NULL,
    configured_reviewer_user_id BIGINT NULL,
    configured_reviewer_username VARCHAR(128) NULL,
    configured_reviewer_nickname VARCHAR(128) NULL,
    review_contract VARCHAR(32) NULL,
    reviewer_role_id BIGINT NULL,
    reviewer_role_code VARCHAR(128) NULL,
    approver_user_id BIGINT NULL,
    review_reason VARCHAR(2048) NULL,
    approval_reason VARCHAR(2048) NULL,
    reject_reason VARCHAR(2048) NULL,
    write_error_code VARCHAR(64) NULL,
    write_error_message VARCHAR(4096) NULL,
    generated_project_code_id BIGINT NULL,
    generated_product_catalog_id BIGINT NULL,
    relation_id BIGINT NULL,
    previous_request_id BIGINT NULL,
    submitted_time DATETIME NULL,
    reviewed_time DATETIME NULL,
    approved_time DATETIME NULL,
    completed_time DATETIME NULL,
    failed_time DATETIME NULL,
    creator VARCHAR(64) NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) NULL,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS dcc_project_product_relation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    request_id BIGINT NOT NULL,
    project_code_id BIGINT NOT NULL,
    product_catalog_id BIGINT NOT NULL,
    relation_status VARCHAR(32) NOT NULL,
    creator VARCHAR(64) NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) NULL,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS dcc_project_product_identity_claim (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    request_id BIGINT NOT NULL,
    identity_type VARCHAR(32) NOT NULL,
    identity_value VARCHAR(512) NOT NULL,
    creator VARCHAR(64) NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) NULL,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS dcc_registration_folder (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, parent_id BIGINT NOT NULL,
 depth INT NOT NULL, name VARCHAR(512) NOT NULL, product_sequence VARCHAR(64), sort_order BIGINT NOT NULL,
 creator VARCHAR(64), updater VARCHAR(64)
);
CREATE TABLE IF NOT EXISTS dcc_registration_folder_code (
 id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, directory_node_id BIGINT NOT NULL, product_code VARCHAR(128)
);

CREATE TABLE IF NOT EXISTS dcc_product_catalog_node (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, parent_id BIGINT NOT NULL,
  depth INT NOT NULL, name VARCHAR(512) NOT NULL, product_sequence VARCHAR(64), source_key VARCHAR(64),
  sort_order BIGINT NOT NULL, creator VARCHAR(64), updater VARCHAR(64), UNIQUE(tenant_id,source_key)
);
INSERT INTO dcc_product_catalog_node(tenant_id,parent_id,depth,name,source_key,sort_order)
SELECT 1,0,1,'瑛泰产品（含璞慧、七木）','瑛泰产品',1 WHERE NOT EXISTS (
  SELECT 1 FROM dcc_product_catalog_node WHERE tenant_id=1 AND source_key='瑛泰产品'
);

CREATE TABLE IF NOT EXISTS `dcc_product_catalog` (
  directory_node_id BIGINT,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `data_source` varchar(64) NOT NULL,
  `original_row_no` int NOT NULL,
  `category_level1` varchar(255) DEFAULT NULL,
  `category_level2` varchar(255) DEFAULT NULL,
  `product_sequence` varchar(64) DEFAULT NULL,
  `product` varchar(512) NOT NULL,
  `product_code` varchar(128) DEFAULT NULL,
  `project_name` varchar(255) DEFAULT NULL,
  `project_code` varchar(128) DEFAULT NULL,
  `registration_certificate_name` varchar(512) DEFAULT NULL,
  `registration_certificate_number` varchar(255) DEFAULT NULL,
  `certificate_holder` varchar(255) DEFAULT NULL,
  `registration_place` varchar(255) DEFAULT NULL,
  `effective_date` varchar(64) DEFAULT NULL,
  `expiry_date` varchar(64) DEFAULT NULL,
  `classification` varchar(128) DEFAULT NULL,
  `registration_info_link` varchar(1024) DEFAULT NULL,
  `product_status` varchar(32) DEFAULT NULL,
  `remark` varchar(1024) DEFAULT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dcc_product_catalog_tenant_source_row` (`tenant_id`, `data_source`, `original_row_no`)
);

CREATE TABLE IF NOT EXISTS dcc_product_catalog_source_sequence (
  data_source VARCHAR(64) NOT NULL PRIMARY KEY,
  last_row_no BIGINT NOT NULL,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
INSERT INTO dcc_product_catalog_source_sequence(data_source,last_row_no)
SELECT '瑛泰产品',1 WHERE NOT EXISTS (
  SELECT 1 FROM dcc_product_catalog_source_sequence WHERE data_source='瑛泰产品'
);

CREATE TABLE IF NOT EXISTS dcc_distribution_batch (
  id BIGINT NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  source_event_id BIGINT NOT NULL,
  event_key VARCHAR(255) NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  master_id BIGINT NOT NULL,
  controlled_file_id BIGINT NOT NULL,
  approval_process_instance_id VARCHAR(128) NOT NULL,
  version_no VARCHAR(64) NOT NULL,
  source_occurred_at DATETIME(6) NOT NULL,
  department_ids_json CLOB NULL,
  snapshot_at DATETIME(6) NULL,
  snapshot_policy_version VARCHAR(128) NULL,
  snapshot_payload_hash CHAR(64) NULL,
  event_payload_hash CHAR(64) NOT NULL,
  status VARCHAR(32) NOT NULL,
  error_code VARCHAR(64) NULL,
  error_message CLOB NULL,
  failure_at DATETIME(6) NULL,
  dispatch_prepared_at DATETIME(6) NULL,
  sent_at DATETIME(6) NULL,
  row_version BIGINT NOT NULL DEFAULT 0,
  creator VARCHAR(64) NULL,
  updater VARCHAR(64) NULL,
  create_time DATETIME(6) NOT NULL,
  update_time DATETIME(6) NOT NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY(id),
  UNIQUE(tenant_id,source_event_id), UNIQUE(tenant_id,event_key), UNIQUE(tenant_id,controlled_file_id,approval_process_instance_id)
);
CREATE TABLE IF NOT EXISTS dcc_distribution_dispatch_attempt (
  id BIGINT NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  batch_id BIGINT NOT NULL,
  message_job_id BIGINT NOT NULL,
  attempt_no INT NOT NULL,
  business_key VARCHAR(255) NOT NULL,
  recipient_user_id BIGINT NOT NULL,
  template_code VARCHAR(64) NOT NULL,
  status VARCHAR(32) NOT NULL,
  platform_message_id BIGINT NULL,
  started_at DATETIME(6) NOT NULL,
  finished_at DATETIME(6) NULL,
  error_code VARCHAR(64) NULL,
  error_message CLOB NULL,
  creator VARCHAR(64) NULL,
  updater VARCHAR(64) NULL,
  create_time DATETIME(6) NOT NULL,
  update_time DATETIME(6) NOT NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY(id),
  UNIQUE(tenant_id,message_job_id,attempt_no)
);

CREATE TABLE IF NOT EXISTS dcc_controlled_file_name_claim (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 tenant_id BIGINT NOT NULL, master_id BIGINT NOT NULL,
 import_master_id BIGINT NOT NULL DEFAULT 0,
 archived_version_id BIGINT NOT NULL DEFAULT 0,
 normalized_name VARCHAR(256) NOT NULL, source_original_file_name VARCHAR(256),
 source_name_key VARBINARY(1024) AS (CAST(source_original_file_name AS VARBINARY)),
 dcc_project_code_id BIGINT, file_type_taxonomy_leaf_id BIGINT, normalized_file_number VARCHAR(128),
 number_key VARBINARY(512) AS (CAST(normalized_file_number AS VARBINARY)),
 obsolete_time DATETIME, retain_until DATETIME,
 create_time DATETIME, update_time DATETIME, creator VARCHAR(64), updater VARCHAR(64), deleted TINYINT DEFAULT 0 NOT NULL,
 active_unique_flag BIGINT AS (CASE WHEN deleted=0 THEN 1 ELSE NULL END),
 UNIQUE KEY uk_dcc_c_source_name (tenant_id, source_name_key, active_unique_flag, import_master_id, archived_version_id),
 UNIQUE KEY uk_dcc_c_number (tenant_id, dcc_project_code_id, file_type_taxonomy_leaf_id, number_key, active_unique_flag, import_master_id, archived_version_id)
);

CREATE TABLE IF NOT EXISTS dcc_project_file_placement (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 tenant_id BIGINT NOT NULL, project_code_id BIGINT NOT NULL, project_folder_id BIGINT NOT NULL,
 controlled_file_id BIGINT NOT NULL, storage_directory_id BIGINT NOT NULL,
 creator VARCHAR(64), updater VARCHAR(64), create_time DATETIME, update_time DATETIME,
 deleted BIT NOT NULL DEFAULT 0,
 CONSTRAINT uk_dcc_b_placement_version UNIQUE (tenant_id, controlled_file_id)
);

CREATE TABLE IF NOT EXISTS dcc_project_reviewer_config (
 tenant_id BIGINT NOT NULL PRIMARY KEY,
 reviewer_user_id BIGINT NOT NULL,
 reviewer_username VARCHAR(128) NOT NULL,
 reviewer_nickname VARCHAR(128) NOT NULL,
 version_no INT NOT NULL,
 updated_by BIGINT NOT NULL,
 change_reason VARCHAR(500) NOT NULL,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- G25: actual isolated registry schema, generated exact keys; no business database.
CREATE TABLE IF NOT EXISTS dcc_legacy_source_name_scope (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, scope_id VARCHAR(64) NOT NULL,
 manifest_sha256 CHAR(64) NOT NULL, facts_sha256 CHAR(64) NOT NULL, bytes_receipt_sha256 CHAR(64) NOT NULL,
 user_decision_sha256 CHAR(64) NOT NULL, scope_identity_sha256 CHAR(64) NOT NULL,
 status VARCHAR(16) NOT NULL, claim_count INT NOT NULL, version_count INT NOT NULL,
 source_count INT NOT NULL, edge_count INT NOT NULL, name_count INT NOT NULL,
 verified_at DATETIME(6) NOT NULL, activated_at DATETIME(6), actor_id BIGINT NOT NULL,
 reason VARCHAR(2000) NOT NULL, request_id VARCHAR(128) NOT NULL,
 UNIQUE (tenant_id, scope_id), UNIQUE (tenant_id, manifest_sha256)
);
CREATE TABLE IF NOT EXISTS dcc_legacy_source_name_evidence (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, verification_scope_id BIGINT NOT NULL,
 legacy_claim_id BIGINT NOT NULL, legacy_master_id BIGINT NOT NULL, controlled_file_id BIGINT NOT NULL,
 source_file_id BIGINT NOT NULL, config_id BIGINT NOT NULL, source_path VARCHAR(1024) NOT NULL, storage_type INT NOT NULL, storage_endpoint VARCHAR(1024) NOT NULL, storage_bucket VARCHAR(256) NOT NULL, storage_region VARCHAR(256), storage_path_style TINYINT NOT NULL, version_no VARCHAR(64) NOT NULL,
 source_original_file_name VARCHAR(256) NOT NULL, source_name_key VARBINARY(1024) AS (CAST(source_original_file_name AS VARBINARY)),
 expected_sha256 CHAR(64) NOT NULL, actual_sha256 CHAR(64) NOT NULL,
 expected_size BIGINT NOT NULL, actual_size BIGINT NOT NULL, bytes_status VARCHAR(16) NOT NULL,
 expected_version_count INT NOT NULL, claim_normalized_name VARCHAR(256) NOT NULL,
 claim_project_id BIGINT, claim_leaf_id BIGINT, claim_number VARCHAR(128),
 master_project_id BIGINT, master_leaf_id BIGINT, master_number VARCHAR(128),
 metadata_identity_sha256 CHAR(64) NOT NULL, preimage_sha256 CHAR(64) NOT NULL, proof_row_sha256 CHAR(64) NOT NULL,
 obsolete_time DATETIME(6), retain_until DATETIME(6), released_time DATETIME(6),
 UNIQUE (tenant_id, verification_scope_id, legacy_claim_id, controlled_file_id),
 UNIQUE (tenant_id, verification_scope_id, controlled_file_id)
);
CREATE INDEX IF NOT EXISTS idx_dcc_legacy_name_owner ON dcc_legacy_source_name_evidence(tenant_id,source_name_key,legacy_master_id);
CREATE TABLE IF NOT EXISTS dcc_source_name_reservation (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL,
 source_original_file_name VARCHAR(256) NOT NULL, source_name_key VARBINARY(1024) AS (CAST(source_original_file_name AS VARBINARY)),
 reservation_kind VARCHAR(16) NOT NULL, verification_scope_id BIGINT, modern_claim_id BIGINT, modern_master_id BIGINT,
 generation BIGINT NOT NULL, active TINYINT NOT NULL, actor_id BIGINT, reason VARCHAR(2000),
 create_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), update_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 released_time DATETIME(6),
 UNIQUE (tenant_id, source_name_key)
);

CREATE TABLE IF NOT EXISTS infra_file(id BIGINT PRIMARY KEY,tenant_id BIGINT,config_id BIGINT,name VARCHAR(256),path VARCHAR(1024),url VARCHAR(1024),type VARCHAR(128),size BIGINT,creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP,update_time TIMESTAMP,deleted TINYINT DEFAULT 0);

CREATE ALIAS IF NOT EXISTS HEX FOR "cn.iocoder.yudao.module.dcc.service.file.DccLegacySourceNameOccupancyTest.utf8Hex";

CREATE TABLE IF NOT EXISTS infra_file_config(id BIGINT PRIMARY KEY,storage INT,config VARCHAR(8192),deleted TINYINT DEFAULT 0);
CREATE ALIAS IF NOT EXISTS JSON_EXTRACT FOR "cn.iocoder.yudao.module.dcc.service.file.DccLegacySourceNameOccupancyTest.jsonExtract";
CREATE ALIAS IF NOT EXISTS JSON_UNQUOTE FOR "cn.iocoder.yudao.module.dcc.service.file.DccLegacySourceNameOccupancyTest.jsonUnquote";

CREATE TABLE IF NOT EXISTS dcc_application_round_link (
 id BIGINT NOT NULL AUTO_INCREMENT,
 tenant_id BIGINT NOT NULL,
 project_id BIGINT NOT NULL,
 application_type VARCHAR(16) NOT NULL,
 application_id BIGINT NOT NULL,
 bpm_round VARCHAR(64) NULL,
 attribute_round INT NOT NULL,
 form_instance_id BIGINT NULL,
 PRIMARY KEY(id),
 CONSTRAINT uk_dcc_round_bpm UNIQUE(tenant_id,application_type,application_id,bpm_round),
 CONSTRAINT uk_dcc_round_number UNIQUE(tenant_id,application_type,application_id,attribute_round),
 CONSTRAINT uk_dcc_round_form UNIQUE(tenant_id,form_instance_id)
);

CREATE TABLE IF NOT EXISTS dcc_relation_stage_snapshot (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 tenant_id BIGINT NOT NULL,
 source_file_id BIGINT NOT NULL,
 source_master_id BIGINT NOT NULL,
 project_id BIGINT NOT NULL,
 process_instance_id VARCHAR(128) NOT NULL,
 task_id VARCHAR(128) NOT NULL,
 obligation_id VARCHAR(128) NOT NULL,
 stage_code VARCHAR(64) NOT NULL,
 node_instance_id VARCHAR(128) NOT NULL,
 department_id BIGINT NULL,
 actor_id BIGINT NOT NULL,
 signature_id BIGINT NOT NULL,
 signed_at DATETIME NOT NULL,
 command_key VARCHAR(128) NOT NULL,
 payload_hash CHAR(64) NOT NULL,
 expected_digest CHAR(64) NOT NULL,
 complete_digest CHAR(64) NOT NULL,
 action_type VARCHAR(32) NOT NULL,
 reason VARCHAR(2048) NOT NULL,
 CONSTRAINT uk_dcc_relation_stage_node UNIQUE (tenant_id,process_instance_id,task_id,obligation_id),
 CONSTRAINT uk_dcc_relation_stage_command UNIQUE (tenant_id,source_file_id,command_key),
 CONSTRAINT uk_dcc_relation_stage_signature UNIQUE (tenant_id,signature_id)
);

CREATE TABLE IF NOT EXISTS dcc_relation_stage_member (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 tenant_id BIGINT NOT NULL,
 snapshot_id BIGINT NOT NULL,
 related_master_id BIGINT NOT NULL,
 selected_file_id BIGINT NOT NULL,
 project_id BIGINT NOT NULL,
 file_number_snapshot VARCHAR(128) NOT NULL,
 file_name_snapshot VARCHAR(256) NOT NULL,
 version_no_snapshot VARCHAR(64) NOT NULL,
 origin VARCHAR(32) NOT NULL,
 supplemental TINYINT NOT NULL,
 assignee_user_id BIGINT NULL,
 due_at DATETIME NULL,
 CONSTRAINT uk_dcc_relation_stage_member UNIQUE (tenant_id,snapshot_id,related_master_id)
);
ALTER TABLE dcc_relation_stage_snapshot ADD COLUMN IF NOT EXISTS application_type VARCHAR(16) NULL;
ALTER TABLE dcc_relation_stage_snapshot ADD COLUMN IF NOT EXISTS attribute_round INT NULL;
ALTER TABLE dcc_relation_stage_snapshot ADD COLUMN IF NOT EXISTS form_action_instance_id BIGINT NULL;
ALTER TABLE dcc_application_round_link ADD COLUMN IF NOT EXISTS source_application_type VARCHAR(16) NULL;
ALTER TABLE dcc_application_round_link ADD COLUMN IF NOT EXISTS source_application_id BIGINT NULL;
ALTER TABLE dcc_application_round_link ADD COLUMN IF NOT EXISTS source_bpm_round VARCHAR(64) NULL;
ALTER TABLE dcc_application_round_link ADD COLUMN IF NOT EXISTS source_relation_digest CHAR(64) NULL;

CREATE TABLE IF NOT EXISTS dcc_project_folder_storage_mapping (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, project_code_id BIGINT NOT NULL,
 project_folder_id BIGINT NOT NULL, category_id BIGINT NOT NULL, base_directory_id BIGINT NOT NULL,
 storage_directory_id BIGINT NOT NULL, creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP,
 update_time TIMESTAMP,deleted BIT NOT NULL DEFAULT 0,
 UNIQUE(tenant_id,project_folder_id,category_id),UNIQUE(tenant_id,storage_directory_id)
);

-- IC29 independent submitted obsolete form heads and per-department obligations.
CREATE TABLE IF NOT EXISTS dcc_obsolete_form_runtime_snapshot (
  id BIGINT NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  form_instance_id BIGINT NOT NULL,
  controlled_file_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  applicant_user_id BIGINT NOT NULL,
  form_instance_code VARCHAR(128) NOT NULL,
  controlled_file_version_no VARCHAR(128) NOT NULL,
  bpm_process_instance_id VARCHAR(128) NOT NULL,
  attribute_round INT NOT NULL,
  prepared_process_definition_id VARCHAR(128) NOT NULL,
  prepared_definition_digest CHAR(64) NOT NULL,
  execution_contract VARCHAR(64) NOT NULL,
  canonical_preparation_json LONGTEXT NOT NULL,
  preparation_digest CHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY(id),
  CONSTRAINT uk_dcc_obsolete_form UNIQUE(tenant_id,form_instance_id),
  CONSTRAINT uk_dcc_obsolete_bpm UNIQUE(tenant_id,bpm_process_instance_id)
);

CREATE TABLE IF NOT EXISTS dcc_obsolete_form_runtime_obligation (
  id BIGINT NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  head_id BIGINT NOT NULL,
  form_instance_id BIGINT NOT NULL,
  controlled_file_id BIGINT NOT NULL,
  bpm_process_instance_id VARCHAR(128) NOT NULL,
  obligation_id VARCHAR(256) NOT NULL,
  stage_code VARCHAR(64) NOT NULL,
  node_instance_id VARCHAR(128) NOT NULL,
  stage_no INT NOT NULL,
  stage_order INT NOT NULL,
  department_id BIGINT NULL,
  candidate_source_type VARCHAR(32) NOT NULL,
  candidate_source_ids_json LONGTEXT NOT NULL,
  frozen_user_ids_json LONGTEXT NOT NULL,
  approve_method VARCHAR(16) NOT NULL,
  approve_ratio INT NULL,
  require_all_approvals BOOLEAN NOT NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY(id),
  CONSTRAINT uk_dcc_obsolete_obligation UNIQUE(tenant_id,bpm_process_instance_id,obligation_id),
  INDEX idx_dcc_obsolete_form(tenant_id,form_instance_id)
);

CREATE TABLE IF NOT EXISTS `dcc_controlled_file_preview_view_session` (
  `id` bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  `tenant_id` bigint NOT NULL,
  `resource_type` varchar(32) NOT NULL,
  `controlled_file_id` bigint NOT NULL,
  `file_version_no` varchar(128) NOT NULL,
  `access_event_id` bigint NOT NULL,
  `access_event_code` varchar(64) NOT NULL,
  `watermark_trace_code` varchar(64) NOT NULL,
  `user_id` bigint NOT NULL,
  `viewer_token_id` varchar(64) NOT NULL,
  `viewer_token_nonce` varchar(64) NOT NULL,
  `client_session_id` varchar(64) NOT NULL,
  `body_read_context` varchar(2048) DEFAULT NULL,
  `opened_at` datetime(6) NOT NULL COMMENT 'Original server access event registration time (UTC)',
  `started_at` datetime(6) NOT NULL COMMENT 'Viewer ready reported and accepted by server (UTC)',
  `last_heartbeat_at` datetime(6) NOT NULL,
  `ended_at` datetime(6) DEFAULT NULL,
  `accumulated_seconds` int NOT NULL DEFAULT 0,
  `accumulated_remainder_micros` int NOT NULL DEFAULT 0,
  `ended_reason` varchar(32) DEFAULT NULL,
  `request_id` varchar(128) NOT NULL,
  `source_ip` varchar(128) NOT NULL,
  `user_agent` varchar(2048) NOT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `creator` varchar(64) DEFAULT NULL,
  `updater` varchar(64) DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  `active_marker` tinyint GENERATED ALWAYS AS (CASE WHEN `ended_at` IS NULL THEN 1 ELSE NULL END),
  CONSTRAINT `uk_dcc_preview_client` UNIQUE (`tenant_id`, `access_event_id`, `user_id`, `client_session_id`),
  CONSTRAINT `uk_dcc_preview_active` UNIQUE (`tenant_id`, `resource_type`, `controlled_file_id`, `user_id`, `active_marker`)
);
CREATE TABLE IF NOT EXISTS dcc_project_file_reference (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, project_id BIGINT NOT NULL,
 folder_id BIGINT NOT NULL, master_id BIGINT NOT NULL, selected_controlled_file_id BIGINT NOT NULL,
 created_by BIGINT NOT NULL, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(tenant_id,project_id,folder_id,master_id)
);

CREATE TABLE IF NOT EXISTS dcc_registration_certificate_product (
 tenant_id BIGINT NOT NULL, product_catalog_id BIGINT NOT NULL, certificate_id BIGINT NOT NULL,
 project_code_id BIGINT NOT NULL, product_code VARCHAR(128) NOT NULL, product_name VARCHAR(255) NOT NULL,
 state VARCHAR(16) NOT NULL, created_by BIGINT NOT NULL, created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(tenant_id,certificate_id,product_catalog_id), UNIQUE(tenant_id,certificate_id,project_code_id)
);

CREATE TABLE IF NOT EXISTS dcc_approval_preparation_proof (
  tenant_id BIGINT NOT NULL, proof_type VARCHAR(16) NOT NULL, token_hash CHAR(64) NOT NULL,
  payload_json CLOB NOT NULL, create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
  PRIMARY KEY(tenant_id,proof_type,token_hash)
);
