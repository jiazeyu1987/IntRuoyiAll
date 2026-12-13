-- Read-only prerequisite check for the approved-attribute correction trigger.
SELECT CASE
  WHEN (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()
    AND table_name IN ('dcc_registration_certificate','dcc_registration_certificate_access_request',
      'dcc_registration_certificate_bpm_binding','dcc_registration_certificate_snapshot','dcc_registration_certificate_product','dcc_project_code'))<>6
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261211_dcc_registration_certificate_attribute_modification:MISSING_TABLE'
  WHEN NOT EXISTS (SELECT 1 FROM information_schema.triggers WHERE trigger_schema=DATABASE()
    AND trigger_name='trg_dcc_reg_cert_master_immutable_bu'
    AND action_statement LIKE '%Formal certificate deletion requires matching audit%')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261211_dcc_registration_certificate_attribute_modification:RETAINED_DELETE_TRIGGER_REQUIRED'
  ELSE 'TARGET_PREFLIGHT_PASS:20261211_dcc_registration_certificate_attribute_modification'
END AS preflight_result;
