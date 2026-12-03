-- release-target-preflight: migrationId=20261202_profile_signature_settings_menu; allowedEnvironments=test,backup,prod
-- Preserve the existing permission identity; accept only the original page or its completed conversion.
SELECT CASE WHEN EXISTS (
  SELECT 1 FROM system_menu
  WHERE id = 900418 AND permission = 'signature-governance:policy:query'
    AND deleted = 0 AND status = 0
    AND (
      (type = 2 AND path = 'my-signature' AND component = 'signature-governance/index'
        AND component_name = 'SignatureGovernanceMySignature')
      OR (type = 3 AND path = '' AND component = '' AND component_name = '' AND visible = 0)
    )
) THEN 'TARGET_PREFLIGHT_PASS:20261202_profile_signature_settings_menu'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261202_profile_signature_settings_menu:MENU_IDENTITY_MISSING_OR_CONFLICTING' END;
