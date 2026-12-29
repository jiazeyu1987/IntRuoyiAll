package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;
import java.text.Normalizer;

@Service
public class DccRegistrationCertificateEntrustedNameService {
    private final JdbcTemplate jdbc;
    public DccRegistrationCertificateEntrustedNameService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public static String displayName(String value) {
        if(value==null || value.isBlank() || value.strip().length()>255)
            throw new IllegalArgumentException("受托企业名称必填且不超过255字");
        return value.strip();
    }
    public static String normalize(String value) {
        return Normalizer.normalize(displayName(value),Normalizer.Form.NFKC).replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);
    }
    public static void validateJson(boolean entrusted, boolean self, String json) {
        new DccRegistrationCertificateProductionRelation(entrusted,self,
            JsonUtils.parseArray(json,DccRegistrationCertificateEntrustedEnterprise.class));
    }
    public static void validateEnterpriseIds(JdbcTemplate jdbc, Long tenant, String json) {
        // New free-text names have no master data id. If an id was given, its tenant and name must agree.
        for (var item : JsonUtils.parseArray(json, DccRegistrationCertificateEntrustedEnterprise.class)) {
            if (item.enterpriseId() == null) continue;
            var names = jdbc.queryForList("""
                    SELECT name FROM mdm_enterprise WHERE tenant_id=? AND id=?
                      AND type IN ('OWNED_COMPANY','ENTRUSTED_PARTY') AND status='ENABLE' AND deleted=0
                    """, String.class, tenant, item.enterpriseId());
            if (names.size() != 1 || !Objects.equals(names.get(0), item.enterpriseName()))
                throw new IllegalArgumentException("受托企业标识与本租户中的有效名称不一致");
        }
    }

    public static String requireType(String type) {
        if(!Set.of("DOMESTIC","CE","FDA").contains(type==null?"":type))
            throw new IllegalArgumentException("请选择国内、CE或FDA注册证类型");
        return type;
    }
    public List<Map<String,Object>> candidates(Long tenantId,String type,String keyword) {
        requireType(type);
        return jdbc.queryForList("SELECT id,display_name AS name FROM dcc_registration_certificate_entrusted_name WHERE tenant_id=? AND certificate_type=? AND display_name LIKE ? ORDER BY display_name,id LIMIT 100",
            tenantId,type,"%"+(keyword==null?"":keyword.strip())+"%");
    }
    public List<Map<String,Object>> holderCandidates(Long tenantId, String type, String keyword) {
        requireType(type);
        return jdbc.queryForList("""
                SELECT id, display_name AS name FROM dcc_registration_certificate_holder_name
                WHERE tenant_id=? AND certificate_type=? AND display_name LIKE ?
                ORDER BY display_name, id LIMIT 100
                """, tenantId, type, "%" + (keyword == null ? "" : keyword.strip()) + "%");
    }

    public void publishApprovedHolder(Long tenantId, Long snapshotId, DccRegistrationCertificateFacts facts) {
        String holder = facts.getCertificateHolder();
        if (holder == null || holder.isBlank() || facts.isFiling()) return;
        String name = holder.strip();
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFKC)
                .replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_holder_name
                    (tenant_id, certificate_type, name_hash, display_name, source_snapshot_id)
                VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE id=id
                """, tenantId, requireType(facts.getCertificateType()),
                cn.hutool.crypto.digest.DigestUtil.sha256Hex(normalized), name, snapshotId);
    }

    // Caller must be inside the successful approval transaction. Direct corrections must never call this.
    public void publishSnapshot(Long tenantId,Long snapshotId) {
        var row=jdbc.queryForMap("SELECT facts_json,entrusted_production,entrusted_enterprises_json FROM dcc_registration_certificate_snapshot WHERE tenant_id=? AND id=? AND deleted=0",tenantId,snapshotId);
        var facts = DccRegistrationCertificateFacts.parse((String)row.get("facts_json"));
        publishApprovedHolder(tenantId, snapshotId, facts);
        if(!Boolean.TRUE.equals(row.get("entrusted_production")) && !(row.get("entrusted_production") instanceof Number n && n.intValue()==1)) return;
        publishApprovedRelation(tenantId,snapshotId,
            facts.getCertificateType(),true,
            (String)row.get("entrusted_enterprises_json"));
    }
    // Publish only the relation explicitly reviewed in this application, never inherited/corrected snapshot fields.
    public void publishApprovedRelation(Long tenantId,Long snapshotId,String type,Boolean entrusted,String approvedJson) {
        if(!Boolean.TRUE.equals(entrusted) || approvedJson==null) return;
        requireType(type);
        var names=JsonUtils.parseArray(approvedJson,DccRegistrationCertificateEntrustedEnterprise.class);
        for(var item:names) {
            String display=displayName(item.enterpriseName());
            jdbc.update("INSERT INTO dcc_registration_certificate_entrusted_name(tenant_id,certificate_type,normalized_name,display_name,source_snapshot_id) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE id=id",tenantId,type,normalize(display),display,snapshotId);
        }
    }
}
