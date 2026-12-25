package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

/** 国内续证承接现行快照明确关联且获批日期不早于延续获批日的正式批件。文件归属、原件快照和授权仍逐件核对。 */
public final class DccRegistrationCertificateRetainedApproval {
    private DccRegistrationCertificateRetainedApproval() {}

    private static final String SELECT = """
            SELECT f.id,f.file_kind AS fileKind,f.original_name AS originalName,f.bound_at AS boundAt,
                   f.owner_type AS ownerType,f.owner_id AS ownerId,f.status AS fileStatus,
                   origin.id AS sourceSnapshotId,v.id AS accessVersionId,
                   ch.approval_date AS changeApprovalDate,v.approval_date AS renewalApprovalDate,
                   latest.facts_json AS latestFacts
              FROM dcc_registration_certificate_file f
              JOIN dcc_registration_certificate_change ch ON ch.tenant_id=f.tenant_id AND ch.id=f.owner_id
               AND ch.status='APPLIED' AND ch.deleted=0
              JOIN dcc_registration_certificate_version src ON src.tenant_id=ch.tenant_id
               AND src.id=ch.source_version_id AND src.certificate_id=ch.certificate_id
               AND src.status IN ('OLD','VOIDED') AND src.deleted=0
              JOIN dcc_registration_certificate_snapshot origin ON origin.tenant_id=src.tenant_id
               AND origin.id=ch.resulting_snapshot_id AND origin.deleted=0
               AND EXISTS (SELECT 1 FROM dcc_registration_certificate_version ov
                    WHERE ov.id=origin.version_id AND ov.tenant_id=ch.tenant_id AND ov.certificate_id=ch.certificate_id AND ov.deleted=0)
              JOIN dcc_registration_certificate c ON c.tenant_id=ch.tenant_id AND c.id=ch.certificate_id
               AND c.status='ACTIVE' AND c.deleted=0
              JOIN dcc_registration_certificate_version v ON v.tenant_id=c.tenant_id AND v.id=c.current_version_id
               AND v.certificate_id=c.id AND v.version_type='RENEWAL_CERTIFICATE' AND v.status='CURRENT' AND v.deleted=0
              JOIN dcc_registration_certificate_snapshot latest ON latest.tenant_id=c.tenant_id
               AND latest.id=c.current_snapshot_id AND latest.version_id=v.id AND latest.deleted=0
             WHERE f.tenant_id=? AND f.owner_type='CHANGE' AND f.status='BOUND' AND f.deleted=0
               AND f.file_kind IN ('CHANGE_APPROVAL','CHANGE_MODEL_SPECIFICATION','CHANGE_TECHNICAL_REQUIREMENTS',
                                   'CHANGE_OTHER_FILE','CERTIFICATE_ATTACHMENT','DOMESTIC_INSTRUCTIONS')
            """;

    public static List<Map<String, Object>> files(JdbcTemplate jdbc, Long tenant, Long certificateId, Long versionId) {
        return jdbc.queryForList(SELECT + " AND c.id=? AND v.id=? ORDER BY f.bound_at,f.id", tenant, certificateId, versionId)
                .stream().filter(DccRegistrationCertificateRetainedApproval::retained).toList();
    }

    public static Long accessVersionId(JdbcTemplate jdbc, Long tenant, Long fileId) {
        var rows = jdbc.queryForList(SELECT + " AND f.id=?", tenant, fileId);
        return rows.size() == 1 && retained(rows.get(0)) ? ((Number) rows.get(0).get("accessVersionId")).longValue() : null;
    }

    public static boolean matchesResult(JdbcTemplate jdbc, Long tenant, Long fileId, Long certificateId,
                                        Long snapshotId, Long resultVersionId) {
        var rows = jdbc.queryForList(SELECT + " AND f.id=? AND c.id=? AND origin.id=? AND origin.version_id=?",
                tenant, fileId, certificateId, snapshotId, resultVersionId);
        return rows.size() == 1 && retained(rows.get(0));
    }

    private static boolean retained(Map<String, Object> row) {
        Long changeId = ((Number) row.get("ownerId")).longValue();
        Object approved = row.remove("changeApprovalDate");
        Object renewed = row.remove("renewalApprovalDate");
        String latest = (String) row.remove("latestFacts");
        if (approved == null || renewed == null) return false;
        java.time.LocalDate approvalDate = approved instanceof java.time.LocalDate date ? date
                : ((java.sql.Date) approved).toLocalDate();
        java.time.LocalDate renewalDate = renewed instanceof java.time.LocalDate date ? date
                : ((java.sql.Date) renewed).toLocalDate();
        return !approvalDate.isBefore(renewalDate) && includes(latest, changeId);
    }

    private static boolean includes(String json, Long changeId) {
        var facts = DccRegistrationCertificateFacts.parse(json);
        return "DOMESTIC".equals(facts.getCertificateType()) && !facts.isFiling()
                && facts.getDomesticChangeIds() != null && facts.getDomesticChangeIds().contains(changeId);
    }
}
