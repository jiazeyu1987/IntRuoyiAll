package cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/** 延续选择和生效回放共用批件范围。审批不会改写提交事件，早期已生效记录可没有申请编号。 */
public record DccRegistrationCertificateRenewalChange(
        Long id, Long eventId, Long resultingSnapshotId, Integer resultingRevision, String status) {

    public boolean isApplied() {
        return "APPLIED".equals(status);
    }

    public static List<DccRegistrationCertificateRenewalChange> listForRenewal(
            JdbcTemplate jdbc, Long tenantId, Long certificateId) {
        return jdbc.query("""
                SELECT c.id, c.event_id, c.resulting_snapshot_id, s.revision_no, c.status
                  FROM dcc_registration_certificate_change c
                  JOIN dcc_registration_certificate_lifecycle_event e
                    ON e.tenant_id=c.tenant_id AND e.certificate_id=c.certificate_id AND e.id=c.event_id
                   AND e.source_version_id=c.source_version_id
                  LEFT JOIN dcc_registration_certificate_access_request r
                    ON r.tenant_id=c.tenant_id AND r.certificate_id=c.certificate_id AND r.id=c.approval_request_id
                   AND r.request_type='UPLOAD_CERTIFICATE' AND r.status='APPROVED' AND r.deleted=0
                  LEFT JOIN dcc_registration_certificate_snapshot s
                    ON s.tenant_id=c.tenant_id
                   AND s.id=c.resulting_snapshot_id AND s.deleted=0
                   AND EXISTS (SELECT 1 FROM dcc_registration_certificate_version sv
                               WHERE sv.id=s.version_id AND sv.tenant_id=c.tenant_id
                                 AND sv.certificate_id=c.certificate_id AND sv.deleted=0)
                 WHERE c.tenant_id=? AND c.certificate_id=? AND c.status IN ('APPLIED','VOIDED') AND c.deleted=0
                   AND (e.event_type='CHANGE_APPLIED' OR
                       (e.event_type='CHANGE_SUBMITTED' AND (c.approval_request_id IS NULL OR
                       (r.id IS NOT NULL
                        AND JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.operation'))='CHANGE_CERTIFICATE'
                        AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.historicalApprovalDateSupplement')),'false')<>'true'))))
                 ORDER BY c.id
                """, (rs, index) -> new DccRegistrationCertificateRenewalChange(
                rs.getLong("id"), rs.getLong("event_id"), rs.getObject("resulting_snapshot_id", Long.class),
                rs.getObject("revision_no", Integer.class), rs.getString("status")), tenantId, certificateId);
    }
}
