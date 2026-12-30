package cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql;

import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Mapper
public interface DccRegistrationCertificateStatisticsMapper {
    @Select("""
        SELECT c.id AS id, c.status AS certificateStatus, v.status AS versionStatus,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.classification')) AS classification,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) AS kind,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.submissionType')) AS submissionType,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.kpNumber')) AS kpNumber,
               COALESCE(NULLIF(TRIM(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.productNameEn')), 'null')), ''),
                        s.product_name) AS productName,
               NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.tradeName')), 'null') AS tradeName,
               NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates')), 'null') AS ceCertificates,
               CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateStatus')) IN ('REVOKED','SUSPENDED')
                      OR CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.expiryDate')) <> 'null'
                              THEN CAST(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.expiryDate')) AS DATE)
                         END < #{today}
                    THEN 1 ELSE 0 END AS expired
          FROM dcc_registration_certificate c
          JOIN dcc_registration_certificate_version v ON v.id=c.current_version_id
           AND v.tenant_id=c.tenant_id AND v.certificate_id=c.id AND v.deleted=0
          JOIN dcc_registration_certificate_snapshot s ON s.id=c.current_snapshot_id
           AND s.version_id=v.id AND s.tenant_id=c.tenant_id AND s.deleted=0
         WHERE c.tenant_id=#{tenantId} AND c.deleted=0 AND c.status IN ('ACTIVE','VOIDED')
           AND v.status IN ('CURRENT','OLD','VOIDED')
           AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) IN ('DOMESTIC','CE','FDA')
        """)
    List<Map<String,Object>> selectFormalObjects(@Param("tenantId") Long tenantId, @Param("today") LocalDate today);
}
