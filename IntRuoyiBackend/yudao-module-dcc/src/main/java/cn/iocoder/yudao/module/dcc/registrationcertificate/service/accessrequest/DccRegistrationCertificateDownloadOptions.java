package cn.iocoder.yudao.module.dcc.registrationcertificate.service.accessrequest;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DccRegistrationCertificateDownloadOptions {
    private final DccRegistrationCertificateAccessRequestService requests;
    private final JdbcTemplate jdbc;

    public record Option(Long businessFileId, String revision, String status, String rejectReason) {}

    @Transactional(readOnly = true)
    public List<Option> list(Long tenantId, Long userId, Long certificateId, List<Long> businessFileIds) {
        if (businessFileIds.isEmpty()) return List.of();
        var options = requests.downloadEligibility(tenantId, userId, certificateId, businessFileIds);
        if (options.isEmpty()) return List.of();
        // Only the applicant's latest decision on each still-accessible file may be disclosed.
        Map<Long, Option> latest = new HashMap<>();
        jdbc.query("""
                SELECT rf.business_file_id, r.status, r.reject_reason
                FROM dcc_registration_certificate_access_request r
                JOIN dcc_registration_certificate_access_request_file rf
                  ON rf.tenant_id=r.tenant_id AND rf.request_id=r.id AND rf.deleted=0
                WHERE r.tenant_id=? AND r.requester_user_id=? AND r.certificate_id=?
                  AND r.deleted=0 AND r.request_type='DOWNLOAD_FILE' AND rf.download_requested=1
                ORDER BY r.requested_at DESC, r.id DESC
                """, rs -> {
            Long id = rs.getLong(1);
            if (!options.containsKey(id) || options.get(id).revision() == null || latest.containsKey(id)) return;
            String status = rs.getString(2);
            latest.put(id, new Option(id, options.get(id).revision(),
                    "REJECTED".equals(status) || "WITHDRAWN".equals(status) ? status : "AVAILABLE",
                    "REJECTED".equals(status) ? rs.getString(3) : null));
        }, tenantId, userId, certificateId);
        return options.values().stream().map(option -> latest.getOrDefault(option.businessFileId(), option)).toList();
    }
}
