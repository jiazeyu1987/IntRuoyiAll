package cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RegistrationDashboardMapper {
    record Company(String id, String name) {}

    @Select("""
        SELECT CAST(id AS CHAR) AS id, name FROM mdm_enterprise
         WHERE tenant_id=#{tenantId} AND deleted=0 AND type='OWNED_COMPANY' AND status='ENABLE'
         ORDER BY name, id
        """)
    List<Company> selectCompanies(@Param("tenantId") Long tenantId);

    record Source(Long id, String status, Long ownerId, String ownerName, String productName,
                  String factsJson, String voidDetail) {}

    // Only one formal snapshot per certificate. The date in a VOID event is the user's business date.
    @Select("""
        SELECT c.id, c.status, c.owner_company_id AS ownerId, m.name AS ownerName,
               s.product_name AS productName, s.facts_json AS factsJson,
               (SELECT e.detail_json
                  FROM dcc_registration_certificate_lifecycle_event e
                 WHERE e.tenant_id=c.tenant_id AND e.certificate_id=c.id
                   AND e.event_type='CERTIFICATE_VOIDED'
                 ORDER BY e.event_sequence DESC LIMIT 1) AS voidDetail
          FROM dcc_registration_certificate c
          JOIN dcc_registration_certificate_version v ON v.id=c.current_version_id
           AND v.tenant_id=c.tenant_id AND v.certificate_id=c.id AND v.deleted=0
          JOIN dcc_registration_certificate_snapshot s ON s.id=c.current_snapshot_id
           AND s.tenant_id=c.tenant_id AND s.version_id=v.id AND s.deleted=0
          LEFT JOIN mdm_enterprise m ON m.id=c.owner_company_id AND m.tenant_id=c.tenant_id AND m.deleted=0
         WHERE c.tenant_id=#{tenantId} AND c.deleted=0 AND c.status IN ('ACTIVE','VOIDED')
           AND v.status IN ('CURRENT','OLD','VOIDED')
           AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.certificateType')) IN ('DOMESTIC','CE','FDA')
         ORDER BY c.id DESC
        """)
    List<Source> selectDashboard(@Param("tenantId") Long tenantId);
}
