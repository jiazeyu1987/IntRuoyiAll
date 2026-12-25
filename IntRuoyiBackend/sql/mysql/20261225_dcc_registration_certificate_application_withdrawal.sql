-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260831_dcc_registration_certificate_change_approval_mvp,20260818_dcc_registration_certificate_access; type=schema; riskLevel=medium
-- Preserve withdrawn proposals and their file review history without applying the changes.
ALTER TABLE `dcc_registration_certificate_change`
  DROP CHECK `chk_dcc_reg_cert_change_status`,
  ADD CONSTRAINT `chk_dcc_reg_cert_change_status_v2`
    CHECK (`status` IN ('PENDING_APPROVAL', 'APPLIED', 'REJECTED', 'VOIDED', 'WITHDRAWN'));

ALTER TABLE `dcc_registration_certificate_access_request_file`
  DROP CHECK `chk_dcc_reg_cert_request_file_download`,
  ADD CONSTRAINT `chk_dcc_reg_cert_request_file_download_v2` CHECK (
    (`download_requested` = b'1' AND `status` IN ('REQUESTED', 'APPROVED', 'REJECTED', 'GRANTED', 'WITHDRAWN'))
    OR (`download_requested` = b'0' AND `status` IN ('REQUESTED', 'APPROVED', 'REJECTED', 'WITHDRAWN'))
  );
