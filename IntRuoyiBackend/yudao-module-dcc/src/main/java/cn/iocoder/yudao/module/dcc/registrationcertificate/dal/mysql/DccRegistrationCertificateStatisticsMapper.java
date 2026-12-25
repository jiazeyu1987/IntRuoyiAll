package cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql;

import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Mapper
public interface DccRegistrationCertificateStatisticsMapper {
    // The approved selection overrides old bindings, including an explicit empty selection.
    @Select("""
        SELECT c.id AS id, c.status AS certificateStatus, v.status AS versionStatus,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.classification')) AS classification,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) AS kind,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.submissionType')) AS submissionType,
               JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.kpNumber')) AS kpNumber,
               product.id AS productId,
               CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateStatus')) IN ('REVOKED','SUSPENDED','EXPIRED')
                      OR CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.expiryDate')) <> 'null'
                              THEN CAST(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.expiryDate')) AS DATE)
                         END < #{today}
                    THEN 1 ELSE 0 END AS expired
          FROM dcc_registration_certificate c
          JOIN dcc_registration_certificate_version v ON v.id=c.current_version_id
           AND v.tenant_id=c.tenant_id AND v.certificate_id=c.id AND v.deleted=0
          JOIN dcc_registration_certificate_snapshot s ON s.id=c.current_snapshot_id
           AND s.version_id=v.id AND s.tenant_id=c.tenant_id AND s.deleted=0
          LEFT JOIN dcc_registration_certificate_product b
            ON b.tenant_id=c.tenant_id AND b.certificate_id=c.id AND b.state='BOUND'
           AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType'))='CE'
           AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.catalogDetailIds')), 'null') IS NULL
          LEFT JOIN dcc_product_catalog product
            ON product.tenant_id=c.tenant_id AND product.deleted=0
           AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType'))='CE'
           AND (product.id=b.product_catalog_id
                OR JSON_CONTAINS(JSON_EXTRACT(s.facts_json, '$.catalogDetailIds'), CAST(product.id AS CHAR(20)))=1
                OR JSON_CONTAINS(JSON_EXTRACT(s.facts_json, '$.catalogDetailIds'), CONCAT('"',product.id,'"'))=1)
         WHERE c.tenant_id=#{tenantId} AND c.deleted=0 AND c.status IN ('ACTIVE','VOIDED')
           AND v.status IN ('CURRENT','OLD','VOIDED')
           AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) IN ('DOMESTIC','CE','FDA')
        """)
    List<Map<String,Object>> selectFormalObjects(@Param("tenantId") Long tenantId, @Param("today") LocalDate today);
}
