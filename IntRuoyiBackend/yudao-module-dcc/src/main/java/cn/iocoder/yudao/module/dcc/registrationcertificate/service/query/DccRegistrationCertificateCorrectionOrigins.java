package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** Only the immutable, server-generated correction audit assigns a VERSION file to a later snapshot. */
public final class DccRegistrationCertificateCorrectionOrigins {
    private DccRegistrationCertificateCorrectionOrigins() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Details(String mode, List<Replacement> fileChanges) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Replacement(String kind, List<Identity> replacement) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Identity(Long id) {}
    private record Origin(String kind, Long snapshotId) {}

    private final Map<Long, Origin> files = new HashMap<>();

    public static DccRegistrationCertificateCorrectionOrigins read(JdbcTemplate jdbc, Long tenantId,
                                                                   Long certificateId, Long versionId) {
        var origins = new DccRegistrationCertificateCorrectionOrigins();
        jdbc.query("""
                SELECT a.snapshot_id, a.detail_json, a.event_key, a.actor_id FROM dcc_registration_certificate_audit a
                JOIN dcc_registration_certificate_snapshot s ON s.tenant_id=a.tenant_id AND s.id=a.snapshot_id
                 AND s.version_id=a.version_id AND s.deleted=0
                WHERE a.tenant_id=? AND a.certificate_id=? AND a.version_id=? AND a.result='SUCCESS'
                  AND a.event_type='MODIFY_CERTIFICATE_ATTRIBUTES' AND a.event_key LIKE 'DIRECT_CORRECTION:%'
                """, (org.springframework.jdbc.core.RowCallbackHandler) row -> {
            String json = row.getString(2);
            // The initial expiry migration only recalculated dates. It never assigned files to its new snapshot.
            if ("0".equals(row.getString(4)) && isInitialExpiryRecalculation(row.getString(3), json)) return;
            var audit = JsonUtils.parseObject(json, Details.class);
            if (!"DIRECT".equals(audit.mode()) || audit.fileChanges() == null)
                throw invalidParamException("修改记录缺少文件来源");
            for (var change : audit.fileChanges()) {
                for (var file : change.replacement()) {
                    if (file.id() == null || origins.files.putIfAbsent(file.id(), new Origin(change.kind(), row.getLong(1))) != null)
                        throw invalidParamException("修改记录中的文件来源不唯一");
                }
            }
        }, tenantId, certificateId, versionId);
        return origins;
    }

    private static boolean isInitialExpiryRecalculation(String key, String json) {
        String prefix = "DIRECT_CORRECTION:INITIAL_EXPIRY_20261229:";
        if (!key.startsWith(prefix)) return false;
        var detail = JsonUtils.parseTree(json);
        var snapshot = detail.path("snapshotId");
        return snapshot.isIntegralNumber() && key.equals(prefix + snapshot.asText())
                && "DIRECT".equals(detail.path("mode").asText())
                && "20261229_dcc_registration_initial_expiry".equals(detail.path("migration").asText())
                && !detail.has("fileChanges");
    }

    public Long snapshot(Long fileId, String kind) {
        var origin = files.get(fileId);
        if (origin == null) return null;
        if (!origin.kind().equals(kind)) throw invalidParamException("修改记录与附件分类不一致");
        return origin.snapshotId();
    }
}
