param(
    [ValidateSet('frontend', 'backend', 'full', 'website')]
    [string]$Component,
    [string]$WorktreeName,
    [string]$OperationRecordPath,
    [string]$PrebuiltBackendJar,
    [string]$PrebuiltBackendSha256,
    [string]$DccConfigurationFile,
    [switch]$BackendSchemaReadOnly,
    [switch]$LocalDevelopmentAuditPolicy,
    [switch]$RegistrationCertificateDailyAutoRun
)

$ErrorActionPreference = 'Stop'

. (Join-Path $PSScriptRoot 'worktree-port-map.ps1')

$InitialRepoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$EffectiveWorktreeName = if ([string]::IsNullOrWhiteSpace($WorktreeName)) { 'int_main' } else { $WorktreeName }
if ($RegistrationCertificateDailyAutoRun -and ($EffectiveWorktreeName -ne 'int_main' -or $Component -notin @('backend', 'full'))) {
    throw 'RegistrationCertificateDailyAutoRun is restricted to explicit int_main backend/full startup.'
}
$PortContext = Get-IntRuoyiWorktreePortContext -WorktreeName $EffectiveWorktreeName -CurrentBackendRepoRoot $InitialRepoRoot
$RepoRoot = $PortContext.BackendPath
$FrontendDir = $PortContext.FrontendPath
$BackendDir = Join-Path $RepoRoot 'yudao-server'
$RuntimeDir = Join-Path $PortContext.WorkspaceRoot "output\runtime\$($PortContext.Name)"
$RuntimeControlStateDir = '.runtime\runtime-control'
$FrontendPort = [int]$PortContext.FrontendPort
$BackendPort = [int]$PortContext.BackendPort
$OnlyOfficeBaseUrl = 'http://127.0.0.1:8080'
$OnlyOfficePublicFileBaseUrl = "http://host.docker.internal:$BackendPort"
$DccSignatureEvidenceHmacSecret = 'CODEX-DCC-E2E-HMAC-SECRET-20260526'
$DccSignatureEvidenceKeyVersion = 'dcc-hmac-v1'
$DccApprovalMatrixBaselineSigningSecret = $env:DCC_APPROVAL_MATRIX_BASELINE_TOKEN_SIGNING_SECRET
$DccApprovalMatrixBaselineSigningSecretFile = Join-Path $env:LOCALAPPDATA 'IntRuoyi\dcc-approval-matrix-signing-secret.dpapi'
$ShowroomWebsiteReadbackOrigin = 'http://127.0.0.1:4173'
$ShowroomReadbackProbeSiteKey = 'yingtai-showroom'
$ShowroomReadbackProbeStage = 'TEST'
$WebsiteScript = 'D:\ProjectPackage\Website\run-website.bat'
$LocalMysqlContainer = 'int-ruoyi-mysql'
$LocalMysqlDatabase = 'ruoyi-vue-pro'
$LocalMysqlUser = 'root'
$LocalMysqlPassword = '123456'
$LocalMinioContainer = 'docker-minio-1'
$LocalDockerRuntimeHost = '127.0.0.2'
$ProtectedShowroomFileConfigId = 28
$ProtectedShowroomBucket = 'yudao'
$ProtectedShowroomEndpoint = 'http://127.0.0.1:9000'
$ProtectedShowroomDomain = 'http://127.0.0.1:9000/yudao'
$ShowroomMediaSampleObjects = @(
    'showroom/product/cover/20260530/product-product_001-cover.png',
    'showroom/narration/20260522/company-1-zh-ruoxi.wav'
)
$RequiredLocalMySqlMigrations = @(
    [PSCustomObject]@{
        Name = 'DCC project access optional change reason'
        ProbeSql = @'
SELECT CASE WHEN EXISTS (
  SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_project_access_rule' AND COLUMN_NAME='change_reason' AND IS_NULLABLE='YES'
) AND NOT EXISTS (
  SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_project_access_rule' AND CONSTRAINT_NAME='chk_dcc_project_access_reason'
) THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20261112_dcc_project_access_reason_optional.sql'
    },
    [PSCustomObject]@{
        Name = 'MES project production code rules'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_md_auto_code_rule' AND COLUMN_NAME IN ('project_id', 'active_project_rule')
) = 2 AND EXISTS (
  SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_md_auto_code_rule' AND INDEX_NAME='uk_mes_project_rule'
) THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20261103_mes_project_production_codes.sql'
    },
    [PSCustomObject]@{
        Name = 'MES common QA binding project identity'
        ProbeSql = @'
SELECT CASE WHEN EXISTS (
  SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_qa_common_regulation_product_binding' AND COLUMN_NAME='product_dcc_project_code_id'
) AND EXISTS (
  SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_qa_common_regulation_product_binding' AND INDEX_NAME='uk_mes_qa_common_binding_active_project'
) THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20261104_mes_qa_common_binding_project_identity.sql'
    },
    [PSCustomObject]@{
        Name = 'eDHR approval and signature V2 runtime schema'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN (
    'system_approval_authority_revision', 'system_signature_authentication_event',
    'mes_employee_signature_password_history', 'bpm_approval_review_prepare',
    'bpm_approval_review_receipt', 'bpm_approval_process_ownership',
    'bpm_approval_selected_candidate', 'mes_edhr_source_creation_binding',
    'mes_edhr_release_submission_material_association', 'mes_edhr_managed_handoff_material_association'
  )
) = 10 AND (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND (
    (TABLE_NAME = 'system_users' AND COLUMN_NAME IN ('signature_credential_generation', 'signature_credential_version') AND IS_NULLABLE = 'NO')
    OR (TABLE_NAME = 'system_electronic_signature' AND COLUMN_NAME IN ('evidence_format_version', 'command_hash_version'))
    OR (TABLE_NAME = 'mes_pro_process_pool_team_employee_profile' AND COLUMN_NAME IN (
      'signature_credential_generation', 'signature_credential_version', 'signature_credential_status',
      'signature_failure_count', 'signature_failure_window_start_at', 'signature_locked_until'
    ))
  )
) = 10 AND (
  SELECT COUNT(*) FROM information_schema.TRIGGERS
  WHERE TRIGGER_SCHEMA = DATABASE() AND TRIGGER_NAME IN (
    'system_users_signature_identity_insert', 'system_users_signature_identity_update',
    'system_signature_authentication_event_no_update', 'system_signature_authentication_event_no_delete',
    'mes_employee_signature_generation_insert', 'mes_employee_signature_generation_update',
    'trg_approval_owner_no_update', 'trg_approval_owner_no_delete',
    'trg_approval_candidate_no_update', 'trg_approval_candidate_no_delete'
  )
) = 10 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20261011_edhr_approval_runtime_v2.sql'
    },
    [PSCustomObject]@{
        Name = 'System NAS management menu titles'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*)
  FROM `system_menu`
  WHERE `id` IN (5900, 5901, 5902, 5903)
    AND `deleted` = b'0'
    AND (
      (`id` = 5900 AND `name` = _utf8mb4 0x4e415320e7aea1e79086 AND `component` = 'system/nas/index')
      OR (`id` = 5901 AND `name` = _utf8mb4 0x4e415320e9858de7bdaee69fa5e8afa2 AND `permission` = 'infra:nas:query')
      OR (`id` = 5902 AND `name` = _utf8mb4 0x4e415320e9858de7bdaee4bf9de5ad98 AND `permission` = 'infra:nas:update')
      OR (`id` = 5903 AND `name` = _utf8mb4 0x4e415320e8bf9ee68ea5e6b58be8af95 AND `permission` = 'infra:nas:test')
    )
) = 4 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260520_system_nas_management_menu.sql'
    },
    [PSCustomObject]@{
        Name = 'Infra idle logout config seed'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*)
  FROM infra_config
  WHERE config_key = 'system.login.idle-timeout-minutes'
    AND deleted = b'0'
    AND visible = b'1'
    AND value REGEXP '^[1-9][0-9]{0,3}$'
    AND CAST(value AS UNSIGNED) BETWEEN 1 AND 1440
) = 1 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260921_infra_idle_logout_config.sql'
    },
    [PSCustomObject]@{
        Name = 'MES route use config enabled column'
        ProbeSql = @'
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'mes_pro_route_use_config'
      AND column_name = 'enabled'
  )
  OR (
    EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_schema = DATABASE()
        AND table_name = 'mes_pro_route_flow_config'
        AND column_name = 'enabled'
    )
    AND EXISTS (
      SELECT 1
      FROM information_schema.tables
      WHERE table_schema = DATABASE()
        AND table_name = 'mes_pro_route_use_config_legacy_20260709'
    )
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260707_mes_route_use_config_enabled.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC NAS transfer async task tables'
        ProbeTable = 'dcc_controlled_file_nas_transfer_task'
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260523_dcc_nas_transfer_task.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC master directory identity'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_controlled_file_master'
      AND COLUMN_NAME = 'directory_id'
  )
  AND EXISTS (
    SELECT 1
    FROM (
      SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) AS INDEX_COLUMNS
      FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
        AND TABLE_NAME = 'dcc_controlled_file_master'
        AND INDEX_NAME = 'uk_dcc_controlled_file_master_chain'
    ) master_chain_index
    WHERE INDEX_COLUMNS = 'category_id,directory_id,file_name'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260614_dcc_master_directory_identity.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC exact NAS identifier collation'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_controlled_file_nas_transfer_task_item'
      AND COLUMN_NAME = 'nas_path'
      AND COLLATION_NAME = 'utf8mb4_bin'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_controlled_file_master'
      AND COLUMN_NAME = 'file_name'
      AND COLLATION_NAME = 'utf8mb4_bin'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_controlled_file'
      AND COLUMN_NAME = 'file_name'
      AND COLLATION_NAME = 'utf8mb4_bin'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260530_dcc_exact_nas_identifier_collation.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC NAS local folder import source fields'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_controlled_file_nas_transfer_task'
      AND COLUMN_NAME = 'source_type'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_controlled_file_nas_transfer_task_item'
      AND COLUMN_NAME = 'source_file_id'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260613_dcc_nas_local_folder_import.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC NAS local folder resumable chunk upload table'
        ProbeTable = 'dcc_controlled_file_local_folder_upload_chunk'
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260615_dcc_local_folder_chunk_upload.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC tenant-scoped code indexes'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_file_category'
      AND INDEX_NAME = 'uk_dcc_file_category_tenant_code'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_approval_position'
      AND INDEX_NAME = 'uk_dcc_approval_position_tenant_code'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260530_dcc_tenant_scoped_code_indexes.sql'
    },
    [PSCustomObject]@{
        Name = 'MES route DCC project binding schema'
        ProbeSql = @'
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_route_dcc_project_binding'
  )
  AND (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_route_dcc_project_binding'
      AND COLUMN_NAME IN ('route_id', 'dcc_project_code_id', 'version', 'active_route_id')
  ) = 4
  AND (
    SELECT COUNT(DISTINCT INDEX_NAME)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_route_dcc_project_binding'
      AND INDEX_NAME IN (
        'uk_mes_pro_route_dcc_current',
        'uk_mes_pro_route_dcc_history_version',
        'idx_mes_pro_route_dcc_project'
      )
  ) = 3
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260813_mes_route_dcc_project_binding_schema.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC file-category batch recognition schema'
        ProbeSql = @'
SELECT CASE WHEN
  (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'dcc_controlled_file_batch_recognition_task'
      AND COLUMN_NAME IN (
        'recognition_type',
        'unclassified_count',
        'ambiguous_count',
        'conflict_count'
      )
  ) = 4
  AND EXISTS (
    SELECT 1
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'dcc_controlled_file_batch_recognition_task'
      AND INDEX_NAME = 'idx_dcc_batch_recognition_task_type_status'
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260710_dcc_file_category_batch_task.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC batch recognition active-task unique guard'
        ProbeSql = @'
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'dcc_controlled_file_batch_recognition_task'
      AND COLUMN_NAME = 'active_recognition_type'
      AND EXTRA LIKE '%STORED GENERATED%'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'dcc_controlled_file_batch_recognition_task'
      AND INDEX_NAME = 'uk_dcc_batch_recognition_task_active_type'
      AND NON_UNIQUE = 0
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260710_dcc_batch_recognition_active_task_unique_guard.sql'
    },
    [PSCustomObject]@{
        Name = 'MES feedback surplus pool tables'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'mes_pro_feedback_surplus_pool'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'mes_pro_feedback_surplus_allocation'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260624_mes_feedback_surplus_pool.sql'
    },
    [PSCustomObject]@{
        Name = 'MES scheduler workbench permission split'
        ProbeSql = @'
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM `system_menu`
    WHERE `id` = 900170
      AND `permission` = 'mes:pro-scheduler-workbench:update'
      AND `deleted` = b'0'
  )
  AND EXISTS (
    SELECT 1
    FROM `system_menu`
    WHERE `id` = 900171
      AND `permission` = 'mes:pro-scheduler-workbench:smoke-test'
      AND `deleted` = b'0'
  )
  AND EXISTS (
    SELECT 1
    FROM `system_role_menu`
    WHERE `role_id` = 1
      AND `tenant_id` = 1
      AND `menu_id` = 900170
      AND `deleted` = b'0'
  )
  AND EXISTS (
    SELECT 1
    FROM `system_role_menu`
    WHERE `role_id` = 1
      AND `tenant_id` = 1
      AND `menu_id` = 900171
      AND `deleted` = b'0'
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260624_mes_scheduler_workbench_permission_split.sql'
    },
    [PSCustomObject]@{
        Name = 'MES feedback import reattribute source link'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'mes_pro_feedback'
      AND COLUMN_NAME = 'source_import_record_id'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'mes_pro_feedback'
      AND INDEX_NAME = 'idx_mes_pro_feedback_source_import_record_id'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260626_mes_feedback_import_reattribute_link.sql'
    },
    [PSCustomObject]@{
        Name = 'MES eDHR flow intervention runtime tables'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'mes_pro_edhr_flow_event'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'mes_pro_edhr_flow_intervention'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260626_mes_edhr_flow_intervention_runtime.sql'
    },
    [PSCustomObject]@{
        Name = 'MES replan operation log reason nullable'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'mes_pro_schedule_order_operation_log'
      AND COLUMN_NAME = 'reason'
      AND IS_NULLABLE = 'YES'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260626_mes_replan_operation_log_reason_nullable.sql'
    },
    [PSCustomObject]@{
        Name = 'DCC access-rule manual binding marker'
        ProbeSql = @"
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = '$LocalMysqlDatabase'
      AND TABLE_NAME = 'dcc_file_directory'
      AND COLUMN_NAME = 'access_rule_manually_bound'
  )
THEN 1 ELSE 0 END;
"@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260626_dcc_access_rule_manual_binding.sql'
    },
    [PSCustomObject]@{
        Name = 'Business approval policy form slots schema'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'bpm_business_approval_policy'
    AND COLUMN_NAME IN (
      'form_policy_type',
      'form_slots_json'
    )
) = 2 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260721_form_action_policy_approval_mode.sql'
    },
    [PSCustomObject]@{
        Name = 'MES route version approval BPM user assignment seed'
        ProbeSql = @'
SELECT CASE WHEN EXISTS (
  SELECT 1
  FROM `ACT_GE_BYTEARRAY` AS `b`
  WHERE `b`.`ID_` = 'rv-approval-bpmn-tenant-122'
    AND LOCATE('<flowable:candidateStrategy>30</flowable:candidateStrategy>', CONVERT(`b`.`BYTES_` USING utf8mb4)) > 0
    AND LOCATE(CAST((
      SELECT `u`.`id`
      FROM `system_users` AS `u`
      WHERE `u`.`tenant_id` = 122
        AND `u`.`username` = 'aoteman'
        AND `u`.`deleted` = b'0'
      LIMIT 1
    ) AS CHAR), CONVERT(`b`.`BYTES_` USING utf8mb4)) > 0
) THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260717_mes_route_version_approval_bpm_seed.sql'
    },
    [PSCustomObject]@{
        Name = 'MES route version BPM publish policy seed'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*)
  FROM `bpm_business_approval_policy`
  WHERE `tenant_id` = 122
    AND `data_domain` = 'MES'
    AND `system_code` = 'MES'
    AND `object_type` = 'ROUTE_VERSION'
    AND `action_code` = 'PUBLISH'
    AND `object_state` = 'DRAFT'
    AND `policy_mode` = 'BPM_REQUIRED'
    AND COALESCE(`process_definition_key`, '') = 'mes-route-version-approval-v1'
    AND `effect_executor_code` = 'MES_ROUTE_VERSION_PUBLISH'
    AND `status` = 'PUBLISHED'
    AND `deleted` = b'0'
) = 1 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260721_mes_route_version_publish_business_approval_policy_seed.sql'
    },
    [PSCustomObject]@{
        Name = 'Form template obsolete BPM process seed'
        ProbeSql = @'
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM `ACT_RE_PROCDEF`
    WHERE `KEY_` = 'form-template-obsolete-v1'
      AND `TENANT_ID_` = '122'
      AND `SUSPENSION_STATE_` = 1
  )
  AND EXISTS (
    SELECT 1
    FROM `bpm_process_definition_info`
    WHERE `process_definition_id` = 'form-template-obsolete-v1:1:form-template-test'
      AND `tenant_id` = 122
      AND `deleted` = b'0'
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260722_form_template_obsolete_bpm_process_seed.sql'
    },
    [PSCustomObject]@{
        Name = 'Form template obsolete BPM policy seed'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*)
  FROM `bpm_business_approval_policy`
  WHERE `tenant_id` = 122
    AND `data_domain` = 'FORM_CENTER'
    AND `system_code` = 'FORM_CENTER'
    AND `object_type` = 'FORM_TEMPLATE'
    AND `action_code` = 'OBSOLETE'
    AND `object_state` IN ('DRAFT', 'READY', 'REJECTED', 'PUBLISHED', 'DISABLED')
    AND `policy_mode` = 'BPM_REQUIRED'
    AND `process_definition_key` = 'form-template-obsolete-v1'
    AND `effect_executor_code` = 'FORM_TEMPLATE_OBSOLETE'
    AND `status` = 'PUBLISHED'
    AND `deleted` = b'0'
) = 5 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260721_form_template_obsolete_bpm_policy_seed.sql'
    },
    [PSCustomObject]@{
        Name = 'MES eDHR quality reexecute trace columns'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'mes_pro_edhr_batch_execution'
    AND COLUMN_NAME IN (
      'attempt_no',
      'source_rejected_batch_execution_id',
      'superseded_by_batch_execution_id',
      'reexecuted_by_change_event_id'
    )
) = 4 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260722_mes_edhr_quality_terminal_reopen_reexecute.sql'
    },
    [PSCustomObject]@{
        Name = 'MES route form-center runtime columns'
        ProbeSql = @'
SELECT CASE WHEN (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND (
      (
        TABLE_NAME = 'mes_pro_route_flow_process_batch_record'
        AND COLUMN_NAME IN (
          'form_binding_key',
          'form_template_id',
          'form_template_name_snapshot',
          'last_published_template_version_id',
          'last_published_template_version_no'
        )
      )
      OR (
        TABLE_NAME = 'mes_pro_edhr_batch_execution_task'
        AND COLUMN_NAME IN (
          'form_binding_key',
          'form_template_id',
          'form_template_name_snapshot',
          'form_template_version_id',
          'form_template_version_no',
          'form_center_instance_id'
        )
      )
    )
) = 11 THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260722_mes_route_form_center_runtime_columns.sql'
    },
    [PSCustomObject]@{
        Name = 'MES production release flow schema'
        ProbeSql = @'
SELECT CASE WHEN
  (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_process_pool_active_order_release_application'
      AND COLUMN_NAME IN (
        'pqc_release_work_task_id',
        'pqc_decision',
        'pqc_decided_by',
        'pqc_decided_at',
        'pqc_reject_reason',
        'report_snapshot_hash',
        'version'
      )
  ) = 7
  AND EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_edhr_work_task'
      AND COLUMN_NAME = 'batch_execution_id'
      AND DATA_TYPE = 'bigint'
      AND IS_NULLABLE = 'YES'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_edhr_work_task'
      AND COLUMN_NAME = 'pqc_release_application_scope_id'
      AND DATA_TYPE = 'bigint'
      AND EXTRA LIKE '%STORED GENERATED%'
  )
  AND (
    SELECT COUNT(DISTINCT INDEX_NAME)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND (
        (TABLE_NAME = 'mes_pro_process_pool_active_order_release_application'
          AND INDEX_NAME IN ('uk_mes_pp_release_pqc_task', 'uk_mes_pp_release_batch_execution'))
        OR (TABLE_NAME = 'mes_pro_edhr_work_task'
          AND INDEX_NAME = 'uk_mes_edhr_work_task_release_application')
      )
      AND NON_UNIQUE = 0
  ) = 3
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260814_mes_production_release_flow.sql'
    },
    [PSCustomObject]@{
        Name = 'System notify message business key schema'
        ProbeSql = @'
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'system_notify_message'
      AND COLUMN_NAME = 'business_key'
      AND DATA_TYPE = 'varchar'
      AND CHARACTER_MAXIMUM_LENGTH = 255
      AND IS_NULLABLE = 'YES'
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'system_notify_message'
      AND INDEX_NAME = 'uk_system_notify_message_tenant_business_key'
      AND NON_UNIQUE = 0
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260815_system_notify_message_business_key.sql'
    },
    [PSCustomObject]@{
        Name = 'MES eDHR release final state trace schema'
        ProbeSql = @'
SELECT CASE WHEN
  (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_work_order'
      AND COLUMN_NAME IN ('release_decision_id', 'released_by', 'released_at')
  ) = 3
  AND (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_process_pool_active_order'
      AND COLUMN_NAME IN ('release_decision_id', 'released_by', 'released_at')
  ) = 3
  AND EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_edhr_release_decision'
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260822_mes_edhr_release_final_state_trace.sql'
    },
    [PSCustomObject]@{
        Name = 'MES eDHR batch traceability capacity schema'
        ProbeSql = @'
SELECT CASE WHEN
  EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_edhr_batch_execution_origin'
      AND COLUMN_NAME = 'batch_provision_status'
      AND DATA_TYPE = 'varchar'
      AND CHARACTER_MAXIMUM_LENGTH >= 32
  )
  AND EXISTS (
    SELECT 1
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_edhr_batch_trace_outbox_event'
      AND COLUMN_NAME = 'reason'
      AND DATA_TYPE = 'longtext'
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260917_mes_edhr_batch_traceability_capacity.sql'
    },
    [PSCustomObject]@{
        Name = 'System user lifecycle deactivation schema'
        ProbeSql = @'
SELECT CASE WHEN
  (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'system_users'
      AND COLUMN_NAME IN (
        'lifecycle_document_type',
        'lifecycle_document_no',
        'lifecycle_document_time',
        'lifecycle_effective_time',
        'lifecycle_deactivated_time'
      )
  ) = 5
  AND EXISTS (
    SELECT 1
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'system_users'
      AND INDEX_NAME = 'idx_system_users_lifecycle_due'
  )
  AND EXISTS (
    SELECT 1
    FROM `infra_job`
    WHERE handler_name = 'userLifecycleDeactivateJob'
      AND `deleted` = b'0'
  )
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260830_system_user_lifecycle_deactivation.sql'
    },
    [PSCustomObject]@{
        Name = 'MES batch record cell link structured source widths'
        ProbeSql = @'
SELECT CASE WHEN
  (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'mes_pro_batch_record_cell_link_rule'
      AND (
        (
          COLUMN_NAME = 'source_cell_key'
          AND CHARACTER_MAXIMUM_LENGTH >= 128
          AND IS_NULLABLE = 'NO'
        )
        OR (
          COLUMN_NAME = 'source_field_code'
          AND CHARACTER_MAXIMUM_LENGTH >= 1024
        )
        OR (
          COLUMN_NAME = 'source_field_name'
          AND CHARACTER_MAXIMUM_LENGTH >= 255
        )
      )
  ) = 3
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260830_mes_batch_record_cell_link_structured_source_widths.sql'
    },
    [PSCustomObject]@{
        Name = 'MES process pool IDI device parameter rules'
        ProbeSql = @'
SELECT CASE WHEN
  (
    SELECT COUNT(*)
    FROM `dcc_project_code` project
    JOIN `mes_pro_route_dcc_project_binding` binding
      ON binding.`dcc_project_code_id` = project.`id`
     AND binding.`tenant_id` = project.`tenant_id`
     AND binding.`deleted` = b'0'
     AND binding.`active_route_id` = binding.`route_id`
    JOIN `mes_pro_route` target_route
      ON target_route.`id` = binding.`route_id`
     AND target_route.`tenant_id` = project.`tenant_id`
     AND target_route.`deleted` = b'0'
     AND target_route.`code` = 'RT000028-IDI'
    JOIN `mes_pro_route_process` target_route_process
      ON target_route_process.`route_id` = target_route.`id`
     AND target_route_process.`tenant_id` = target_route.`tenant_id`
     AND target_route_process.`deleted` = b'0'
    JOIN `mes_pro_process_pool_team_process_device` target_binding
      ON target_binding.`tenant_id` = target_route_process.`tenant_id`
     AND target_binding.`process_id` = target_route_process.`process_id`
     AND target_binding.`enabled` = b'1'
     AND target_binding.`deleted` = b'0'
    JOIN `system_users` leader
      ON leader.`id` = target_binding.`leader_user_id`
     AND leader.`tenant_id` = target_binding.`tenant_id`
     AND leader.`username` = 'admin'
     AND leader.`deleted` = b'0'
    JOIN `mes_pro_process_pool_team_device` target_device
      ON target_device.`id` = target_binding.`device_id`
     AND target_device.`leader_user_id` = target_binding.`leader_user_id`
     AND target_device.`tenant_id` = target_binding.`tenant_id`
     AND target_device.`device_status` = 'ENABLED'
     AND target_device.`enabled` = b'1'
     AND target_device.`deleted` = b'0'
    JOIN `mes_pro_process_pool_device_parameter_rule` target_rule
      ON target_rule.`tenant_id` = target_route_process.`tenant_id`
     AND target_rule.`leader_user_id` = target_binding.`leader_user_id`
     AND target_rule.`route_process_id` = target_route_process.`id`
     AND target_rule.`process_id` = target_route_process.`process_id`
     AND target_rule.`device_id` = target_device.`id`
     AND target_rule.`enabled` = b'1'
     AND target_rule.`deleted` = b'0'
    WHERE project.`tenant_id` = 1
      AND project.`project_code` = 'IDI'
      AND project.`project_name` = _utf8mb4 0xe68c89e58e8be5bc8fe79083e59b8ae689a9e58585e58e8be58a9be6b3b5
      AND project.`status` = 'ENABLE'
      AND project.`deleted` = 0
  ) >= 37
  AND (
    SELECT COUNT(DISTINCT target_rule.`parameter_code`)
    FROM `dcc_project_code` project
    JOIN `mes_pro_route_dcc_project_binding` binding
      ON binding.`dcc_project_code_id` = project.`id`
     AND binding.`tenant_id` = project.`tenant_id`
     AND binding.`deleted` = b'0'
     AND binding.`active_route_id` = binding.`route_id`
    JOIN `mes_pro_route` target_route
      ON target_route.`id` = binding.`route_id`
     AND target_route.`tenant_id` = project.`tenant_id`
     AND target_route.`deleted` = b'0'
     AND target_route.`code` = 'RT000028-IDI'
    JOIN `mes_pro_route_process` target_route_process
      ON target_route_process.`route_id` = target_route.`id`
     AND target_route_process.`tenant_id` = target_route.`tenant_id`
     AND target_route_process.`deleted` = b'0'
    JOIN `mes_pro_process_pool_team_process_device` target_binding
      ON target_binding.`tenant_id` = target_route_process.`tenant_id`
     AND target_binding.`process_id` = target_route_process.`process_id`
     AND target_binding.`enabled` = b'1'
     AND target_binding.`deleted` = b'0'
    JOIN `system_users` leader
      ON leader.`id` = target_binding.`leader_user_id`
     AND leader.`tenant_id` = target_binding.`tenant_id`
     AND leader.`username` = 'admin'
     AND leader.`deleted` = b'0'
    JOIN `mes_pro_process_pool_team_device` target_device
      ON target_device.`id` = target_binding.`device_id`
     AND target_device.`leader_user_id` = target_binding.`leader_user_id`
     AND target_device.`tenant_id` = target_binding.`tenant_id`
     AND target_device.`device_status` = 'ENABLED'
     AND target_device.`enabled` = b'1'
     AND target_device.`deleted` = b'0'
     AND target_device.`device_code` = 'B09393'
    JOIN `mes_pro_process_pool_device_parameter_rule` target_rule
      ON target_rule.`tenant_id` = target_route_process.`tenant_id`
     AND target_rule.`leader_user_id` = target_binding.`leader_user_id`
     AND target_rule.`route_process_id` = target_route_process.`id`
     AND target_rule.`process_id` = target_route_process.`process_id`
     AND target_rule.`device_id` = target_device.`id`
     AND target_rule.`enabled` = b'1'
     AND target_rule.`deleted` = b'0'
     AND target_rule.`parameter_code` IN (
       'IDIJSON_01_B09393_01',
       'IDIJSON_01_B09393_02',
       'IDIJSON_01_B09393_03',
       'IDIJSON_01_B09393_04',
       'IDIJSON_01_B09393_05'
     )
    WHERE project.`tenant_id` = 1
      AND project.`project_code` = 'IDI'
      AND project.`project_name` = _utf8mb4 0xe68c89e58e8be5bc8fe79083e59b8ae689a9e58585e58e8be58a9be6b3b5
      AND project.`status` = 'ENABLE'
      AND project.`deleted` = 0
  ) = 5
THEN 1 ELSE 0 END;
'@
        ScriptPath = Join-Path $RepoRoot 'sql\mysql\20260830_mes_process_pool_idi_device_parameter_rules.sql'
    }
)
function Fail([string]$Message) {
    Update-OperationRecord -Status 'failed' -Summary $Message
    Write-Host "[FAIL] $Message" -ForegroundColor Red
    exit 1
}

function Update-OperationRecord {
    param(
        [string]$Status,
        [string]$Summary
    )
    if ([string]::IsNullOrWhiteSpace($OperationRecordPath) -or -not (Test-Path -LiteralPath $OperationRecordPath)) {
        return
    }
    $json = Get-Content -LiteralPath $OperationRecordPath -Encoding UTF8 -Raw
    $record = $json | ConvertFrom-Json
    $record.status = $Status
    $record.summary = $Summary
    $payload = $record | ConvertTo-Json -Depth 10
    [System.IO.File]::WriteAllText($OperationRecordPath, $payload, [System.Text.UTF8Encoding]::new($false))
}

function Require-Command([string]$Name) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        if ($Name -eq 'npm') {
            Fail 'Missing npm command'
        }
        if ($Name -eq 'java') {
            Fail 'Missing java command'
        }
        if ($Name -eq 'mvn') {
            Fail 'Missing mvn command'
        }
        if ($Name -eq 'pnpm') {
            Fail 'Missing pnpm command'
        }
        Fail "Missing $Name command"
    }
}

function Require-RunningContainer([string]$Name) {
    $running = docker inspect -f '{{.State.Running}}' $Name 2>$null
    if ($LASTEXITCODE -ne 0 -or $running.Trim() -ne 'true') {
        Fail "Required Docker container is not running: $Name"
    }
}

function Wait-WebsiteReadbackReady {
    param(
        [int]$TimeoutSeconds = 180
    )

    $WebsiteCurrentUrl = "$ShowroomWebsiteReadbackOrigin/showroom/sites/$ShowroomReadbackProbeSiteKey/stages/$ShowroomReadbackProbeStage/release/current"
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $lastError = 'unknown error'

    while ((Get-Date) -lt $deadline) {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri $WebsiteCurrentUrl -TimeoutSec 5 -Headers @{
                Accept = 'application/json'
                'Cache-Control' = 'no-cache'
            }
            $contentType = [string]$response.Headers['Content-Type']
            if ($response.StatusCode -eq 200 -and $contentType.ToLowerInvariant().Contains('application/json')) {
                return
            }
            $lastError = "unexpected response status/content-type: $($response.StatusCode) / $contentType"
        } catch {
            $lastError = $_.Exception.Message
        }
        Start-Sleep -Seconds 2
    }

    Fail "$WebsiteCurrentUrl did not become ready within $TimeoutSeconds seconds. Last error: $lastError"
}

function Invoke-ProcessWithCapture {
    param(
        [string]$FilePath,
        [string[]]$Arguments,
        [string]$InputText
    )

    $startInfo = New-Object System.Diagnostics.ProcessStartInfo
    $startInfo.FileName = $FilePath
    $startInfo.UseShellExecute = $false
    $startInfo.RedirectStandardOutput = $true
    $startInfo.RedirectStandardError = $true
    $startInfo.RedirectStandardInput = $true
    $startInfo.CreateNoWindow = $true
    $startInfo.Arguments = [string]::Join(' ', ($Arguments | ForEach-Object {
        if ($_ -match '[\s"]') {
            '"' + ($_ -replace '"', '\"') + '"'
        } else {
            $_
        }
    }))

    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $startInfo
    [void]$process.Start()
    try {
        if ($null -ne $InputText) {
            $inputBytes = [System.Text.UTF8Encoding]::new($false).GetBytes($InputText)
            $process.StandardInput.BaseStream.Write($inputBytes, 0, $inputBytes.Length)
        }
        $process.StandardInput.Close()
        $stdout = $process.StandardOutput.ReadToEnd()
        $stderr = $process.StandardError.ReadToEnd()
        $process.WaitForExit()
        $exitCode = $process.ExitCode
    } finally {
        $process.Dispose()
    }

    return [PSCustomObject]@{
        ExitCode = $exitCode
        StdOut = $stdout
        StdErr = $stderr
    }
}

function Invoke-LocalMySqlCommand {
    param(
        [string[]]$MySqlArguments,
        [string]$InputText
    )

    Require-Command 'docker'
    Require-RunningContainer $LocalMysqlContainer
    $dockerArguments = @('exec')
    if ($null -ne $InputText) {
        $dockerArguments += '-i'
    }
    $dockerArguments += @(
        $LocalMysqlContainer,
        'mysql',
        "-u$LocalMysqlUser",
        "-p$LocalMysqlPassword",
        '--default-character-set=utf8mb4',
        '-D',
        $LocalMysqlDatabase
    ) + $MySqlArguments

    $result = Invoke-ProcessWithCapture -FilePath 'docker' -Arguments $dockerArguments -InputText $InputText
    if ($result.ExitCode -ne 0) {
        $errorText = if ($result.StdErr) { $result.StdErr.Trim() } else { $result.StdOut.Trim() }
        Fail "Local MySQL command failed: $errorText"
    }
    return $result.StdOut
}

function Test-LocalTableExists([string]$TableName) {
    $sql = "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$LocalMysqlDatabase' AND table_name='$TableName';"
    $stdout = Invoke-LocalMySqlCommand -MySqlArguments @('-N', '-e', $sql)
    return $stdout.Trim() -eq '1'
}

function Test-LocalSqlProbe([string]$Sql) {
    $stdout = Invoke-LocalMySqlCommand -MySqlArguments @('-N', '-B') -InputText $Sql
    $probeLines = @($stdout -split "`r?`n" | ForEach-Object { $_.Trim() } | Where-Object { $_ })
    return $probeLines -contains '1'
}

function Invoke-LocalSqlScript([string]$ScriptPath) {
    if (-not (Test-Path -LiteralPath $ScriptPath)) {
        Fail "Missing local SQL migration: $ScriptPath"
    }
    $sqlText = [System.IO.File]::ReadAllText($ScriptPath, [System.Text.UTF8Encoding]::new($false))
    [void](Invoke-LocalMySqlCommand -MySqlArguments @() -InputText $sqlText)
}

function Ensure-RequiredLocalMySqlSchema {
    foreach ($migration in $RequiredLocalMySqlMigrations) {
        $probePassed = $false
        if ($migration.PSObject.Properties.Name -contains 'ProbeTable') {
            $probePassed = Test-LocalTableExists $migration.ProbeTable
        } elseif ($migration.PSObject.Properties.Name -contains 'ProbeSql') {
            $probePassed = Test-LocalSqlProbe $migration.ProbeSql
        } else {
            Fail "Local schema migration has no probe: $($migration.Name)"
        }
        if ($probePassed) {
            continue
        }
        if ($BackendSchemaReadOnly) {
            Fail "Required local schema/seed missing in read-only mode: $($migration.Name)"
        }
        Invoke-LocalSqlScript $migration.ScriptPath
        if ($migration.PSObject.Properties.Name -contains 'ProbeTable') {
            $probePassed = Test-LocalTableExists $migration.ProbeTable
        } else {
            $probePassed = Test-LocalSqlProbe $migration.ProbeSql
        }
        if (-not $probePassed) {
            Fail "Local schema migration probe still failed after applying $($migration.Name): $($migration.ScriptPath)"
        }
    }
}

function Assert-LocalShowroomFileConfigProtected {
    $configSql = @"
SELECT
  COALESCE(JSON_UNQUOTE(JSON_EXTRACT(config, '$.bucket')), ''),
  COALESCE(JSON_UNQUOTE(JSON_EXTRACT(config, '$.endpoint')), ''),
  COALESCE(JSON_UNQUOTE(JSON_EXTRACT(config, '$.domain')), '')
FROM infra_file_config
WHERE id = $ProtectedShowroomFileConfigId
  AND deleted = 0;
"@
    $configOutput = (Invoke-LocalMySqlCommand -MySqlArguments @('-N', '-B', '-e', $configSql)).Trim()
    if ([string]::IsNullOrWhiteSpace($configOutput)) {
        Fail "SHOWROOM_FILE_CONFIG_PROTECTED: infra_file_config.id=$ProtectedShowroomFileConfigId is missing"
    }
    $configColumns = $configOutput -replace "`r", '' -split "`t"
    if ($configColumns.Count -lt 3) {
        Fail "SHOWROOM_FILE_CONFIG_PROTECTED: unexpected config row for infra_file_config.id=$ProtectedShowroomFileConfigId -> $configOutput"
    }
    $actualBucket = $configColumns[0].Trim()
    $actualEndpoint = $configColumns[1].Trim()
    $actualDomain = $configColumns[2].Trim()
    if ($actualBucket -ne $ProtectedShowroomBucket -or
        $actualEndpoint -ne $ProtectedShowroomEndpoint -or
        $actualDomain -ne $ProtectedShowroomDomain) {
        Fail ("SHOWROOM_FILE_CONFIG_PROTECTED: infra_file_config.id={0} expected bucket={1}, endpoint={2}, domain={3}; actual bucket={4}, endpoint={5}, domain={6}" -f
            $ProtectedShowroomFileConfigId, $ProtectedShowroomBucket, $ProtectedShowroomEndpoint, $ProtectedShowroomDomain,
            $actualBucket, $actualEndpoint, $actualDomain)
    }

    $showroomUrlSql = @"
SELECT COUNT(*)
FROM infra_file
WHERE deleted = 0
  AND config_id = $ProtectedShowroomFileConfigId
  AND path LIKE 'showroom/%'
  AND (
    url IS NULL
    OR url = ''
    OR url NOT LIKE '$ProtectedShowroomDomain/%'
  );
"@
    $mismatchCount = (Invoke-LocalMySqlCommand -MySqlArguments @('-N', '-B', '-e', $showroomUrlSql)).Trim()
    if ([string]::IsNullOrWhiteSpace($mismatchCount)) {
        Fail "SHOWROOM_MEDIA_URL_PROTECTED: could not verify showroom media URLs for config $ProtectedShowroomFileConfigId"
    }
    if ([int]$mismatchCount -gt 0) {
        Fail ("SHOWROOM_MEDIA_URL_PROTECTED: found {0} showroom media rows outside protected domain {1}" -f
            [int]$mismatchCount, $ProtectedShowroomDomain)
    }
}

function Assert-LocalMinioObjectExists {
    param(
        [string]$Bucket,
        [string]$ObjectPath
    )
    $containerPath = "/data/$Bucket/$ObjectPath"
    & docker exec $LocalMinioContainer sh -lc "test -f '$containerPath' || test -f '$containerPath/xl.meta'" 2>$null
    if ($LASTEXITCODE -ne 0) {
        Fail "Showroom media bucket consistency check failed: master bucket '$Bucket' is missing object '$ObjectPath' in MinIO container '$LocalMinioContainer'."
    }
}

function Assert-LocalShowroomMediaBucketConsistency {
    Require-RunningContainer $LocalMinioContainer
    $configJson = (Invoke-LocalMySqlCommand -MySqlArguments @(
        '-N',
        '-B',
        '-e',
        'SELECT config FROM infra_file_config WHERE master = 1 AND deleted = 0 LIMIT 1'
    )).Trim()
    if ([string]::IsNullOrWhiteSpace($configJson)) {
        Fail 'Showroom media bucket consistency check failed: missing master infra_file_config row.'
    }
    try {
        $config = $configJson | ConvertFrom-Json
    } catch {
        Fail "Showroom media bucket consistency check failed: master infra_file_config config is not valid JSON. $($_.Exception.Message)"
    }
    $bucket = [string]$config.bucket
    if ([string]::IsNullOrWhiteSpace($bucket)) {
        Fail 'Showroom media bucket consistency check failed: master infra_file_config config has no bucket.'
    }

    foreach ($objectPath in $ShowroomMediaSampleObjects) {
        Assert-LocalMinioObjectExists -Bucket $bucket -ObjectPath $objectPath
    }
}

function Stop-Port([int]$Port) {
    $owners = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique
    foreach ($owner in $owners) {
        if ($owner -and $owner -ne $PID) {
            Stop-Process -Id ([int]$owner) -Force -ErrorAction SilentlyContinue
        }
    }
}

function Stop-MatchingProcesses([string]$Label, [string]$CommandFragment) {
    $matches = Get-CimInstance Win32_Process |
        Where-Object {
            $_.ProcessId -ne $PID -and
            $_.CommandLine -and
            $_.CommandLine.Contains($CommandFragment)
        } |
        Sort-Object ProcessId -Unique

    foreach ($process in $matches) {
        Stop-Process -Id ([int]$process.ProcessId) -Force -ErrorAction SilentlyContinue
    }
}

function Assert-LocalDockerRuntimePortRoute {
    param(
        [string]$Name,
        [int]$Port
    )

    $client = [Net.Sockets.TcpClient]::new()
    try {
        $connect = $client.ConnectAsync($LocalDockerRuntimeHost, $Port)
        if (-not $connect.Wait(5000)) { throw 'Local Docker TCP connection timed out' }
        $null = $connect.GetAwaiter().GetResult()
        if (-not $client.Connected) { throw 'Local Docker TCP connection failed' }
    } finally { $client.Dispose() }
}

function Start-Frontend {
    Require-Command 'pnpm'
    if (-not (Test-Path -LiteralPath (Join-Path $FrontendDir 'node_modules'))) {
        Fail "Missing frontend node_modules: $FrontendDir"
    }
    if (-not (Test-Path -LiteralPath $RuntimeDir)) {
        New-Item -ItemType Directory -Force -Path $RuntimeDir | Out-Null
    }
    Stop-MatchingProcesses 'frontend' $FrontendDir
    Stop-Port $FrontendPort
    $timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $frontendScript = @"
`$env:VITE_PORT = '$FrontendPort'
`$env:VITE_OPEN = 'false'
`$env:VITE_BASE_URL = 'http://127.0.0.1:$BackendPort'
`$env:VITE_PROXY_TARGET = 'http://127.0.0.1:$BackendPort'
`$env:VITE_OPTIMIZE_PROFILE = 'windows-safe'
`$env:UV_THREADPOOL_SIZE = '1'
pnpm dev -- --strictPort
"@
    $frontendEncoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($frontendScript))
    Start-Process -FilePath 'powershell.exe' -ArgumentList @(
        '-NoProfile',
        '-ExecutionPolicy', 'Bypass',
        '-EncodedCommand', $frontendEncoded
    ) -WorkingDirectory $FrontendDir `
      -RedirectStandardOutput (Join-Path $RuntimeDir "frontend-runtime-control-$timestamp.out.log") `
      -RedirectStandardError (Join-Path $RuntimeDir "frontend-runtime-control-$timestamp.err.log") `
      -WindowStyle Hidden
}

function Assert-OwnedBackendProcess($Process) {
    if ($Process.Name -ine 'java.exe' -or -not $Process.CommandLine) {
        throw 'Backend port is occupied by an unowned process'
    }
    $command = $Process.CommandLine
    $jarMatch = [regex]::Match($command, '(?i)(?:^|\s)-jar\s+(?:"([^"]+)"|([^\s"]+))')
    $portMatch = [regex]::Match($command, '(?:^|\s)"?--server\.port=(\d+)"?(?=\s|$)')
    $repoMatch = [regex]::Match($command, '(?:^|\s)(?:"--yudao\.runtime-control\.repo-root=([^"]+)"|--yudao\.runtime-control\.repo-root=(?:"([^"]+)"|([^\s"]+)))(?=\s|$)')
    if (-not $jarMatch.Success -or -not $portMatch.Success -or -not $repoMatch.Success) {
        throw 'Backend process lacks exact runtime jar/port/repo ownership arguments'
    }
    $jarValue = if ($jarMatch.Groups[1].Success) { $jarMatch.Groups[1].Value } else { $jarMatch.Groups[2].Value }
    $repoValue = @($repoMatch.Groups | Select-Object -Skip 1 | Where-Object Success | Select-Object -First 1 -ExpandProperty Value)[0]
    $jarPath = [IO.Path]::GetFullPath($jarValue.Replace('/', '\'))
    $expectedRuntime = [IO.Path]::GetFullPath($RuntimeDir).TrimEnd('\')
    $actualRepo = [IO.Path]::GetFullPath($repoValue.Replace('/', '\')).TrimEnd('\')
    $expectedRepo = [IO.Path]::GetFullPath($RepoRoot).TrimEnd('\')
    if ([IO.Path]::GetDirectoryName($jarPath) -ine $expectedRuntime -or
        [IO.Path]::GetFileName($jarPath) -notmatch '^backend-runtime-control-[a-zA-Z0-9-]+\.jar$' -or
        [int]$portMatch.Groups[1].Value -ne $BackendPort -or $actualRepo -ine $expectedRepo) {
        throw 'Backend process belongs to another runtime profile or repository'
    }
}

function Initialize-NativeBackendOwnership {
    if (-not ('IntRuoyiNativeBackendOwnership' -as [type])) {
        Add-Type -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;

public sealed class IntRuoyiNativeBackendProcess {
    public int ProcessId; public string Name; public string CommandLine;
    public long CreationDate;
}
public static class IntRuoyiNativeBackendOwnership {
    [DllImport("iphlpapi.dll", SetLastError=true)] static extern uint GetExtendedTcpTable(IntPtr table, ref int size, bool order, int family, int tableClass, uint reserved);
    [DllImport("kernel32.dll", SetLastError=true)] static extern IntPtr OpenProcess(uint access, bool inherit, int pid);
    [DllImport("kernel32.dll", SetLastError=true)] static extern bool CloseHandle(IntPtr handle);
    [DllImport("kernel32.dll", SetLastError=true)] static extern bool GetProcessTimes(IntPtr process, out long creation, out long exit, out long kernel, out long user);
    [DllImport("kernel32.dll", SetLastError=true)] static extern uint WaitForSingleObject(IntPtr handle, uint milliseconds);
    [DllImport("kernel32.dll", CharSet=CharSet.Unicode, SetLastError=true)] static extern bool QueryFullProcessImageName(IntPtr process, uint flags, StringBuilder image, ref int size);
    [DllImport("ntdll.dll")] static extern int NtQueryInformationProcess(IntPtr process, int infoClass, IntPtr data, int size, out int needed);
    public static int[] ListenerPids(int port) {
        if (port < 1 || port > 65535) throw new ArgumentOutOfRangeException("port");
        var owners = new HashSet<int>();
        foreach (int family in new int[] { 2, 23 }) {
            int size=0; uint status=GetExtendedTcpTable(IntPtr.Zero,ref size,false,family,3,0);
            if (status!=122) throw new Win32Exception((int)status,"TCP inventory unavailable");
            IntPtr buffer=Marshal.AllocHGlobal(size);
            try {
                status=GetExtendedTcpTable(buffer,ref size,false,family,3,0);
                if (status!=0) throw new Win32Exception((int)status,"TCP inventory unavailable");
                int count=Marshal.ReadInt32(buffer); int rowSize=family==2?24:56;
                if (count<0 || 4L+(long)count*rowSize>size) throw new InvalidOperationException("Invalid TCP inventory");
                for (int i=0;i<count;i++) {
                    IntPtr row=IntPtr.Add(buffer,4+i*rowSize);
                    int state=Marshal.ReadInt32(row,family==2?0:48);
                    int portOffset=family==2?8:20;
                    int localPort=(Marshal.ReadByte(row,portOffset)<<8)|Marshal.ReadByte(row,portOffset+1);
                    if (state==2 && localPort==port) {
                        int pid=Marshal.ReadInt32(row,family==2?20:52);
                        if (pid<=0) throw new InvalidOperationException("Invalid TCP owner");
                        owners.Add(pid);
                    }
                }
            } finally { Marshal.FreeHGlobal(buffer); }
        }
        var result=new int[owners.Count]; owners.CopyTo(result); Array.Sort(result); return result;
    }
    public static IntPtr OpenVerifiedWaitHandle(int pid, long expectedCreation) {
        IntPtr process=OpenProcess(0x100000|0x1000,false,pid);
        if (process==IntPtr.Zero) throw new Win32Exception(Marshal.GetLastWin32Error(),"Process wait identity unavailable");
        long creation,exit,kernel,user;
        if (!GetProcessTimes(process,out creation,out exit,out kernel,out user)) {
            int error=Marshal.GetLastWin32Error(); CloseHandle(process); throw new Win32Exception(error);
        }
        if (creation!=expectedCreation) { CloseHandle(process); throw new InvalidOperationException("Backend process identity changed before stop"); }
        return process;
    }
    public static void WaitForExit(IntPtr process) {
        uint result=WaitForSingleObject(process,10000);
        if (result==258) throw new TimeoutException("Owned backend did not exit after stop");
        if (result!=0) throw new Win32Exception(Marshal.GetLastWin32Error(),"Owned backend exit wait failed");
    }
    public static void CloseWaitHandle(IntPtr process) { if (process!=IntPtr.Zero) CloseHandle(process); }
    public static IntRuoyiNativeBackendProcess Process(int pid) {
        IntPtr process=OpenProcess(0x1000,false,pid);
        if (process==IntPtr.Zero) {
            int error=Marshal.GetLastWin32Error();
            if (error==87) return null;
            throw new Win32Exception(error,"Process identity unavailable");
        }
        try {
            long creation,exit,kernel,user;
            if (!GetProcessTimes(process,out creation,out exit,out kernel,out user)) throw new Win32Exception(Marshal.GetLastWin32Error());
            var image=new StringBuilder(32768); int imageSize=image.Capacity;
            if (!QueryFullProcessImageName(process,0,image,ref imageSize)) throw new Win32Exception(Marshal.GetLastWin32Error());
            int size; int status=NtQueryInformationProcess(process,60,IntPtr.Zero,0,out size);
            if (size<IntPtr.Size+4 || (status!=unchecked((int)0xc0000004) && status!=unchecked((int)0xc0000023))) throw new InvalidOperationException("Process command line size unavailable");
            IntPtr buffer=Marshal.AllocHGlobal(size);
            try {
                status=NtQueryInformationProcess(process,60,buffer,size,out size);
                if (status!=0) throw new InvalidOperationException("Process command line unavailable");
                int length=(ushort)Marshal.ReadInt16(buffer); IntPtr text=Marshal.ReadIntPtr(buffer,IntPtr.Size==8?8:4);
                long start=buffer.ToInt64(),address=text.ToInt64();
                if (length==0 || length%2!=0 || address<start || address+length>start+size) throw new InvalidOperationException("Invalid process command line");
                return new IntRuoyiNativeBackendProcess { ProcessId=pid,Name=Path.GetFileName(image.ToString()),CreationDate=creation,CommandLine=Marshal.PtrToStringUni(text,length/2) };
            } finally { Marshal.FreeHGlobal(buffer); }
        } finally { CloseHandle(process); }
    }
}

'@
    }
}

function Stop-OwnedBackendListener {
    Initialize-NativeBackendOwnership
    $owners = @([IntRuoyiNativeBackendOwnership]::ListenerPids($BackendPort))
    $verified = @()
    foreach ($owner in $owners) {
        if ($owner -eq $PID) { throw 'Backend listener process identity is unavailable' }
        $process = [IntRuoyiNativeBackendOwnership]::Process($owner)
        if ($null -eq $process) { throw 'Backend listener process identity is unavailable' }
        Assert-OwnedBackendProcess $process
        $verified += $process
    }
    foreach ($process in $verified) {
        $current = [IntRuoyiNativeBackendOwnership]::Process($process.ProcessId)
        if ($null -eq $current) { continue }
        if ($current.CreationDate -ne $process.CreationDate -or
            $current.CommandLine -cne $process.CommandLine) {
            throw 'Backend process identity changed before stop'
        }
        Assert-OwnedBackendProcess $current
        $waitHandle = [IntRuoyiNativeBackendOwnership]::OpenVerifiedWaitHandle($process.ProcessId, $process.CreationDate)
        try {
            Stop-Process -Id ([int]$process.ProcessId) -Force -ErrorAction Stop
            [IntRuoyiNativeBackendOwnership]::WaitForExit($waitHandle)
        } finally { [IntRuoyiNativeBackendOwnership]::CloseWaitHandle($waitHandle) }
    }
    if (@([IntRuoyiNativeBackendOwnership]::ListenerPids($BackendPort)).Count -ne 0) {
        throw 'Backend port became occupied before launch; no additional process stopped'
    }
}

function Get-BackendJarSha256([string]$Path) {
    $stream = [IO.File]::OpenRead($Path)
    $sha256 = [Security.Cryptography.SHA256]::Create()
    try {
        return [BitConverter]::ToString($sha256.ComputeHash($stream)).Replace('-', '')
    } finally {
        $sha256.Dispose()
        $stream.Dispose()
    }
}

function Assert-BackendExecutableJar {
    param(
        [string]$Path,
        [string]$ExpectedSha256
    )
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        Fail "Missing executable backend jar: $Path"
    }
    $resolvedPath = (Resolve-Path -LiteralPath $Path).ProviderPath
    if ([IO.Path]::GetExtension($resolvedPath) -ine '.jar') {
        Fail 'Executable backend artifact must be a .jar file'
    }
    if ($ExpectedSha256 -cnotmatch '\A[0-9a-fA-F]{64}\z') {
        Fail 'Expected backend SHA256 must contain exactly 64 hexadecimal characters'
    }
    $actualSha256 = Get-BackendJarSha256 -Path $resolvedPath
    if ($actualSha256 -ine $ExpectedSha256) {
        Fail "Backend jar SHA256 mismatch: $resolvedPath"
    }
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    try {
        $archive = [IO.Compression.ZipFile]::OpenRead($resolvedPath)
    } catch {
        Fail 'Invalid executable backend jar archive'
    }
    try {
        $manifestEntry = $archive.GetEntry('META-INF/MANIFEST.MF')
        if ($null -eq $manifestEntry) {
            Fail 'Executable backend jar is missing its manifest'
        }
        $reader = [IO.StreamReader]::new($manifestEntry.Open())
        try { $manifest = $reader.ReadToEnd() } finally { $reader.Dispose() }
        # JAR manifests fold long attributes onto lines beginning with one space.
        $mainSection = (($manifest -replace '\r?\n ', '') -split '\r?\n\r?\n', 2)[0]
        $attributes = @{}
        foreach ($line in ($mainSection -split '\r?\n')) {
            if ($line -match '^([^:]+): (.*)$') {
                if ($attributes.ContainsKey($Matches[1])) {
                    Fail 'Executable backend jar has duplicate manifest attributes'
                }
                $attributes[$Matches[1]] = $Matches[2]
            }
        }
        foreach ($name in @('Main-Class', 'Start-Class')) {
            if ($attributes[$name] -cnotmatch '\A[A-Za-z_$][A-Za-z0-9_.$]*\z') {
                Fail "Executable backend jar is missing a valid $name"
            }
        }
        if ($attributes['Spring-Boot-Classes'] -cne 'BOOT-INF/classes/' -or
            $attributes['Spring-Boot-Lib'] -cne 'BOOT-INF/lib/') {
            Fail 'Executable backend jar must have the full Spring Boot classes/lib layout'
        }
        $classPaths = @(
            ($attributes['Main-Class'].Replace('.', '/') + '.class'),
            ('BOOT-INF/classes/' + $attributes['Start-Class'].Replace('.', '/') + '.class')
        )
        foreach ($classPath in $classPaths) {
            $entry = $archive.GetEntry($classPath)
            if ($null -eq $entry -or $entry.Length -lt 8) {
                Fail 'Executable backend jar is missing its launcher or application class'
            }
            $reader = [IO.BinaryReader]::new($entry.Open())
            try { $magic = [BitConverter]::ToString($reader.ReadBytes(4)) } finally { $reader.Dispose() }
            if ($magic -cne 'CA-FE-BA-BE') {
                Fail 'Executable backend jar contains an invalid launcher or application class'
            }
        }
        $libraries = @($archive.Entries | Where-Object { $_.FullName -clike 'BOOT-INF/lib/*.jar' })
        if ($libraries.Count -eq 0) {
            Fail 'Executable backend jar is missing its dependency libraries'
        }
        foreach ($library in $libraries) {
            if ($library.Length -lt 4 -or $library.CompressedLength -ne $library.Length) {
                Fail 'Executable backend jar dependencies must be nonempty stored JAR entries'
            }
            $reader = [IO.BinaryReader]::new($library.Open())
            try { $magic = [BitConverter]::ToString($reader.ReadBytes(4)) } finally { $reader.Dispose() }
            if ($magic -cne '50-4B-03-04') {
                Fail 'Executable backend jar contains an invalid dependency library'
            }
        }
    } finally {
        $archive.Dispose()
    }
    return [pscustomobject]@{ Path = $resolvedPath; Sha256 = $actualSha256 }
}

function Assert-BackendFileMetadataSchema([string]$JarPath) {
    # This migration needs verified historical ownership; never auto-assign a tenant.
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        $libraries = @($archive.Entries | Where-Object { $_.FullName -clike 'BOOT-INF/lib/yudao-module-infra-*.jar' })
        if ($libraries.Count -ne 1) { Fail 'Expected exactly one infra module for file schema verification' }
        $buffer = [IO.MemoryStream]::new()
        $stream = $libraries[0].Open()
        try { $stream.CopyTo($buffer) } finally { $stream.Dispose() }
        $buffer.Position = 0
        $module = [IO.Compression.ZipArchive]::new($buffer, [IO.Compression.ZipArchiveMode]::Read)
        try {
            $tenantMappings = 0
            foreach ($entity in @('FileDO', 'FileContentDO')) {
                $entry = $module.GetEntry("cn/iocoder/yudao/module/infra/dal/dataobject/file/$entity.class")
                if ($null -eq $entry) { Fail "Missing file entity mapping: $entity" }
                $reader = [IO.BinaryReader]::new($entry.Open())
                try { $bytes = $reader.ReadBytes([int]$entry.Length) } finally { $reader.Dispose() }
                if ([Text.Encoding]::ASCII.GetString($bytes).Contains('cn/iocoder/yudao/framework/tenant/core/db/TenantBaseDO')) {
                    $tenantMappings++
                }
            }
        } finally { $module.Dispose(); $buffer.Dispose() }
    } finally { $archive.Dispose() }
    if ($tenantMappings -eq 0) { return }
    if ($tenantMappings -ne 2) { Fail 'File metadata mappings disagree on tenant schema' }
    $schemaReady = Test-LocalSqlProbe @'
SELECT CASE WHEN COUNT(*)=2 THEN 1 ELSE 0 END FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('infra_file','infra_file_content')
  AND COLUMN_NAME='tenant_id' AND IS_NULLABLE='NO';
'@
    if (-not $schemaReady -or -not (Test-LocalTableExists 'infra_file_tenant_migration')) {
        Fail 'File tenant ownership migration is incomplete; verify historical ownership before starting this backend artifact'
    }
    if (-not (Test-LocalSqlProbe 'SELECT CASE WHEN EXISTS (SELECT 1 FROM infra_file_tenant_migration WHERE id=1) THEN 1 ELSE 0 END;')) {
        Fail 'File tenant ownership migration has no completion receipt; backend not stopped'
    }
}

function Assert-BackendLaunchConfiguration {
    foreach ($name in @('OnlyOfficeBaseUrl', 'OnlyOfficePublicFileBaseUrl',
            'DccSignatureEvidenceHmacSecret', 'DccSignatureEvidenceKeyVersion')) {
        if ([string]::IsNullOrWhiteSpace((Get-Variable -Name $name -ValueOnly))) {
            Fail "Missing required backend launch configuration: $name"
        }
    }
    if ([string]::IsNullOrWhiteSpace($DccApprovalMatrixBaselineSigningSecret)) {
        if (-not (Test-Path -LiteralPath $DccApprovalMatrixBaselineSigningSecretFile -PathType Leaf)) {
            $bytes = [byte[]]::new(32)
            $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
            try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
            $secret = [Convert]::ToBase64String($bytes)
            $secretDir = Split-Path -Parent $DccApprovalMatrixBaselineSigningSecretFile
            New-Item -ItemType Directory -Force -Path $secretDir | Out-Null
            Add-Type -AssemblyName System.Security
            $protected = [Security.Cryptography.ProtectedData]::Protect([Text.Encoding]::UTF8.GetBytes($secret), $null, [Security.Cryptography.DataProtectionScope]::CurrentUser)
            [Convert]::ToBase64String($protected) | Set-Content -LiteralPath $DccApprovalMatrixBaselineSigningSecretFile -Encoding ascii
        }
        $script:DccApprovalMatrixBaselineSigningSecretCiphertext = (Get-Content -LiteralPath $DccApprovalMatrixBaselineSigningSecretFile -Raw -ErrorAction Stop).Trim()
        Add-Type -AssemblyName System.Security
        $protected = [Convert]::FromBase64String($script:DccApprovalMatrixBaselineSigningSecretCiphertext)
        $plain = [Security.Cryptography.ProtectedData]::Unprotect($protected, $null, [Security.Cryptography.DataProtectionScope]::CurrentUser)
        try {
            if ([Text.Encoding]::UTF8.GetByteCount([Text.Encoding]::UTF8.GetString($plain)) -lt 32) {
                Fail 'Stored DCC approval matrix signing key must contain at least 32 UTF-8 bytes'
            }
        } finally { [Array]::Clear($plain, 0, $plain.Length) }
    } else {
        $script:DccApprovalMatrixBaselineSigningSecretCiphertext = $null
    }
    if (-not [string]::IsNullOrWhiteSpace($DccApprovalMatrixBaselineSigningSecret) -and [Text.Encoding]::UTF8.GetByteCount($DccApprovalMatrixBaselineSigningSecret) -lt 32) {
        Fail 'DCC_APPROVAL_MATRIX_BASELINE_TOKEN_SIGNING_SECRET must contain at least 32 UTF-8 bytes'
    }
}

function Start-Backend {
    # Explicit file import retains the established signing keys across restarts.
    $dccConfigArgument = ''
    if (-not [string]::IsNullOrWhiteSpace($DccConfigurationFile)) {
        if (-not (Test-Path -LiteralPath $DccConfigurationFile -PathType Leaf)) {
            throw "Required DCC configuration file missing: $DccConfigurationFile"
        }
        $dccConfigUri = ([uri](Resolve-Path -LiteralPath $DccConfigurationFile).Path).AbsoluteUri
        $dccConfigArgument = '  "--spring.config.additional-location=' + $dccConfigUri + '"'
    }
    $hasPrebuiltJar = -not [string]::IsNullOrEmpty($PrebuiltBackendJar)
    $hasPrebuiltHash = -not [string]::IsNullOrEmpty($PrebuiltBackendSha256)
    if ($hasPrebuiltJar -ne $hasPrebuiltHash) {
        Fail 'PrebuiltBackendJar and PrebuiltBackendSha256 must be supplied together'
    }
    Assert-BackendLaunchConfiguration
    Require-Command 'java'
    if ($hasPrebuiltJar) {
        $artifact = Assert-BackendExecutableJar -Path $PrebuiltBackendJar -ExpectedSha256 $PrebuiltBackendSha256
    } else {
        Require-Command 'mvn'
        if (-not (Test-Path -LiteralPath (Join-Path $BackendDir 'pom.xml') -PathType Leaf)) {
            Fail "Missing backend workspace: $BackendDir"
        }
        Push-Location -LiteralPath $RepoRoot
        try {
            & mvn -pl yudao-server -am '-DskipTests' package
            if ($LASTEXITCODE -ne 0) {
                Fail 'Backend package failed'
            }
        } finally {
            Pop-Location
        }
        $sourceJar = Join-Path $BackendDir 'target\yudao-server-exec.jar'
        if (-not (Test-Path -LiteralPath $sourceJar -PathType Leaf)) {
            Fail "Missing executable backend jar after package: $sourceJar"
        }
        $sourceSha256 = Get-BackendJarSha256 -Path $sourceJar
        $artifact = Assert-BackendExecutableJar -Path $sourceJar -ExpectedSha256 $sourceSha256
    }
    # Prepare and verify the stable runtime copy before any schema or process action.
    if (-not (Test-Path -LiteralPath $RuntimeDir)) {
        New-Item -ItemType Directory -Force -Path $RuntimeDir | Out-Null
    }
    $timestamp = (Get-Date -Format 'yyyyMMdd-HHmmss-fff') + '-' + [guid]::NewGuid().ToString('N')
    $runtimeJar = Join-Path $RuntimeDir "backend-runtime-control-$timestamp.jar"
    Copy-Item -LiteralPath $artifact.Path -Destination $runtimeJar
    $null = Assert-BackendExecutableJar -Path $runtimeJar -ExpectedSha256 $artifact.Sha256
    Write-Host 'Backend stage: verify local schema'
    Ensure-RequiredLocalMySqlSchema
    Assert-BackendFileMetadataSchema -JarPath $runtimeJar
    Write-Host 'Backend stage: verify protected media configuration'
    Assert-LocalShowroomFileConfigProtected
    Assert-LocalShowroomMediaBucketConsistency
    Write-Host 'Backend stage: verify dependency TCP routes'
    Assert-LocalDockerRuntimePortRoute -Name 'MySQL' -Port 23306
    Assert-LocalDockerRuntimePortRoute -Name 'Redis' -Port 26379
    $backendLogDir = Join-Path $RuntimeDir 'logs'
    $backendLogFile = Join-Path $backendLogDir 'yudao-server.log'
    New-Item -ItemType Directory -Force -Path $backendLogDir | Out-Null
    $backendScript = @"
`$env:DCC_ONLYOFFICE_BASE_URL = '$OnlyOfficeBaseUrl'
`$env:DCC_ONLYOFFICE_PUBLIC_FILE_BASE_URL = '$OnlyOfficePublicFileBaseUrl'
`$env:DCC_SIGNATURE_EVIDENCE_HMAC_SECRET = '$DccSignatureEvidenceHmacSecret'
`$env:DCC_SIGNATURE_EVIDENCE_KEY_VERSION = '$DccSignatureEvidenceKeyVersion'
$(if ($script:DccApprovalMatrixBaselineSigningSecretCiphertext) { "Add-Type -AssemblyName System.Security; `$protected = [Convert]::FromBase64String('$script:DccApprovalMatrixBaselineSigningSecretCiphertext'); `$plain = [Security.Cryptography.ProtectedData]::Unprotect(`$protected, `$null, [Security.Cryptography.DataProtectionScope]::CurrentUser); `$env:DCC_APPROVAL_MATRIX_BASELINE_TOKEN_SIGNING_SECRET = [Text.Encoding]::UTF8.GetString(`$plain); [Array]::Clear(`$plain, 0, `$plain.Length)" })
Remove-Item -Path 'Env:\CODEX_TEST_RUNNER_TOKEN' -ErrorAction SilentlyContinue
`$backendArgs = @(
  "-jar"
  "$runtimeJar"
  "--server.port=$BackendPort"
  "--spring.profiles.active=local"
$dccConfigArgument
  "--yudao.local-job-control.enabled=true"
$(if ($RegistrationCertificateDailyAutoRun) { '  "--yudao.local-job-control.quartz-auto-run-handler-whitelist=kingdeeProductionOrderSyncJob,kingdeeBomSyncJob,registrationCertificateReminderDailyJob"' })
  "--yudao.gxp-audit.local-development-policy=$($LocalDevelopmentAuditPolicy.IsPresent.ToString().ToLowerInvariant())"
  "--yudao.dcc.preview.onlyoffice.base-url=`$env:DCC_ONLYOFFICE_BASE_URL"
  "--yudao.dcc.preview.onlyoffice.public-file-base-url=`$env:DCC_ONLYOFFICE_PUBLIC_FILE_BASE_URL"
  "--dcc.signature.evidence.hmac-secret=`$env:DCC_SIGNATURE_EVIDENCE_HMAC_SECRET"
  "--dcc.signature.evidence.key-version=`$env:DCC_SIGNATURE_EVIDENCE_KEY_VERSION"
  "--spring.datasource.dynamic.datasource.master.url=jdbc:mysql://${LocalDockerRuntimeHost}:23306/ruoyi-vue-pro?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&nullCatalogMeansCurrent=true"
  "--spring.datasource.dynamic.datasource.master.username=root"
  "--spring.datasource.dynamic.datasource.master.password=123456"
  "--spring.datasource.dynamic.datasource.slave.url=jdbc:mysql://${LocalDockerRuntimeHost}:23306/ruoyi-vue-pro?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true&nullCatalogMeansCurrent=true"
  "--spring.datasource.dynamic.datasource.slave.username=root"
  "--spring.datasource.dynamic.datasource.slave.password=123456"
  "--spring.data.redis.host=$LocalDockerRuntimeHost"
  "--spring.data.redis.port=26379"
  "--logging.file.name=$backendLogFile"
  "--yudao.runtime-control.repo-root=$RepoRoot"
  "--yudao.runtime-control.state-dir=$RuntimeControlStateDir"
  "--yudao.runtime-control.storage-guard.log-dir=$backendLogDir"
)
& java @backendArgs
"@
    $backendEncoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($backendScript))
    Write-Host 'Backend stage: stop verified owned listener'
    Stop-OwnedBackendListener
    Start-Process -FilePath 'powershell.exe' -ArgumentList @(
        '-NoProfile',
        '-ExecutionPolicy', 'Bypass',
        '-EncodedCommand', $backendEncoded
    ) -WorkingDirectory $RepoRoot -RedirectStandardOutput (Join-Path $RuntimeDir "backend-runtime-control-$timestamp.out.log") `
        -RedirectStandardError (Join-Path $RuntimeDir "backend-runtime-control-$timestamp.err.log") `
        -WindowStyle Hidden
}

function Start-Website {
    Require-Command 'npm'
    if (-not (Test-Path -LiteralPath $WebsiteScript)) {
        Fail "Missing Website startup script: $WebsiteScript"
    }
    if (-not (Test-Path -LiteralPath 'D:\ProjectPackage\Website\node_modules')) {
        Fail 'Missing Website node_modules: D:\ProjectPackage\Website'
    }
    Stop-Port 4173
    $websiteScriptBlock = @"
`$env:WEBSITE_RUNTIME_MODE = 'preview'
& '$WebsiteScript'
"@
    $websiteEncoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($websiteScriptBlock))
    Start-Process -FilePath 'powershell.exe' -ArgumentList @(
        '-NoProfile',
        '-ExecutionPolicy', 'Bypass',
        '-EncodedCommand', $websiteEncoded
    ) -WorkingDirectory 'D:\ProjectPackage\Website' -WindowStyle Hidden
    Wait-WebsiteReadbackReady
}

if ([string]::IsNullOrWhiteSpace($Component)) {
    Fail 'Missing Component'
}

Update-OperationRecord -Status 'running' -Summary "Restarting local $Component for $($PortContext.Name) on $FrontendPort/$BackendPort"

switch ($Component) {
    'frontend' { Start-Frontend }
    'backend' { Start-Backend }
    'full' {
        Start-Backend
        Start-Frontend
    }
    'website' { Start-Website }
}

Update-OperationRecord -Status 'succeeded' -Summary "Restart command dispatched for local $Component ($($PortContext.Name), frontend=$FrontendPort, backend=$BackendPort)"
Write-Host "Restart command dispatched for local $Component ($($PortContext.Name), frontend=$FrontendPort, backend=$BackendPort)"
