package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query.DccRegistrationCertificateStatisticsController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateStatisticsMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.prepost.PreAuthorize;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Executes production SQL on a private in-memory database; never connects to runtime MySQL. */
public class DccRegistrationCertificateStatisticsSqlTest {
    JdbcTemplate db;
    @BeforeEach void setup() {
        db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:rcstats_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1","sa",""));
        db.execute("CREATE ALIAS JSON_EXTRACT FOR 'cn.iocoder.yudao.module.dcc.registrationcertificate.DccRegistrationCertificateStatisticsSqlTest.jsonExtract'");
        db.execute("CREATE ALIAS JSON_UNQUOTE FOR 'cn.iocoder.yudao.module.dcc.registrationcertificate.DccRegistrationCertificateStatisticsSqlTest.jsonUnquote'");
        db.execute("CREATE ALIAS JSON_CONTAINS FOR 'cn.iocoder.yudao.module.dcc.registrationcertificate.DccRegistrationCertificateStatisticsSqlTest.jsonContains'");
        db.execute("CREATE TABLE dcc_registration_certificate_product(tenant_id BIGINT,certificate_id BIGINT,product_catalog_id BIGINT,state VARCHAR)");
        db.execute("CREATE TABLE dcc_product_catalog(tenant_id BIGINT,id BIGINT,deleted INT)");
        db.execute("CREATE TABLE dcc_registration_certificate(id BIGINT,tenant_id BIGINT,status VARCHAR,current_version_id BIGINT,current_snapshot_id BIGINT,deleted INT)");
        db.execute("CREATE TABLE dcc_registration_certificate_version(id BIGINT,tenant_id BIGINT,certificate_id BIGINT,status VARCHAR,deleted INT)");
        db.execute("CREATE TABLE dcc_registration_certificate_snapshot(id BIGINT,tenant_id BIGINT,version_id BIGINT,facts_json VARCHAR,deleted INT)");
        db.execute("CREATE TABLE dcc_registration_certificate_entrusted_name(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,certificate_type VARCHAR,normalized_name VARCHAR,display_name VARCHAR,source_snapshot_id BIGINT,UNIQUE(tenant_id,certificate_type,normalized_name))");
    }
    public static String jsonExtract(String json, String path) {
        Object value = JsonUtils.parseObject(json, Map.class).get(path.substring(2));
        return value instanceof List<?> ? JsonUtils.toJsonString(value) : (String) value;
    }
    public static int jsonContains(String values, String key) {
        return values != null && JsonUtils.parseObject(values, List.class).stream()
                .anyMatch(x -> Objects.equals(JsonUtils.toJsonString(x), key.strip())) ? 1 : 0;
    }
    public static String jsonUnquote(String value) { return value; }
    void certificate(long id,long tenant,String category,String state,String version,String expiry) {
        db.update("INSERT INTO dcc_registration_certificate VALUES(?,?,?,?,?,0)",id,tenant,state,id,id);
        db.update("INSERT INTO dcc_registration_certificate_version VALUES(?,?,?,?,0)",id,tenant,id,version);
        db.update("INSERT INTO dcc_registration_certificate_snapshot VALUES(?,?,?,?,0)",id,tenant,id,
            "{\"certificateType\":\"DOMESTIC\",\"classification\":\""+category+"\",\"expiryDate\":\""+expiry+"\"}");
    }
    @Test void actualStatisticsSqlCountsThreePlusThreeWithTenantAndPointerIsolation() throws Exception {
        certificate(1,11,"第二类","ACTIVE","CURRENT","2026-12-28");
        certificate(2,11,"II","ACTIVE","CURRENT","2026-12-29");
        certificate(3,11,"第二类","ACTIVE","CURRENT","2026-12-27");
        certificate(4,11,"第三类","ACTIVE","CURRENT","2027-01-01");
        certificate(5,11,"第三类","VOIDED","VOIDED","2027-01-01");
        certificate(6,11,"III","ACTIVE","CURRENT","2026-12-27");
        certificate(7,11,"第一类","ACTIVE","CURRENT","2027-01-01");
        certificate(8,11,"第二类","PENDING_FIRST_EFFECTIVE","PENDING_EFFECTIVE","2031-12-28");
        certificate(9,22,"第二类","ACTIVE","CURRENT","2027-01-01");
        // Historical snapshot and pending continuation both share business identity, but neither is a current pointer.
        db.update("INSERT INTO dcc_registration_certificate_snapshot SELECT 101,tenant_id,version_id,facts_json,deleted FROM dcc_registration_certificate_snapshot WHERE id=1");
        db.update("INSERT INTO dcc_registration_certificate_version VALUES(102,11,1,'PENDING_EFFECTIVE',0)");
        db.update("INSERT INTO dcc_registration_certificate_snapshot SELECT 102,tenant_id,102,facts_json,deleted FROM dcc_registration_certificate_snapshot WHERE id=1");
        String sql=DccRegistrationCertificateStatisticsMapper.class.getMethod("selectFormalObjects",Long.class,LocalDate.class).getAnnotation(Select.class).value()[0]
            .replace("#{today}","?").replace("#{tenantId}","?");
        var result=DccRegistrationCertificateStatisticsController.count(db.queryForList(sql,LocalDate.of(2026,12,28),11L));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(2,1,3),result.get("second"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1,2,3),result.get("third"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(3,3,6),result.get("total"));
        assertEquals("@ss.hasPermission('dcc:registration-certificate:query-current')",DccRegistrationCertificateStatisticsController.class.getMethod("statistics").getAnnotation(PreAuthorize.class).value());
    }
    @Test void currentSnapshotProductsAndKNumbersUseIndependentDistinctKeys() throws Exception {
        db.update("INSERT INTO dcc_product_catalog VALUES(11,1,0),(11,2,0),(11,3,0),(11,4,1),(22,5,0)");
        db.update("INSERT INTO dcc_registration_certificate_product VALUES(11,3,3,'BOUND'),(11,4,2,'BOUND'),(11,5,2,'RESERVED'),(22,5,3,'BOUND')");
        String[] facts = {
            "\"certificateType\":\"CE\",\"classification\":\"IIa\",\"catalogDetailIds\":[1,\"2\",4,5],\"certificateStatus\":\"REVOKED\"",
            "\"certificateType\":\"CE\",\"classification\":\"Class IIb\",\"catalogDetailIds\":[1]",
            "\"certificateType\":\"CE\",\"classification\":\"III\"",
            "\"certificateType\":\"CE\",\"classification\":\"III\",\"catalogDetailIds\":[]",
            "\"certificateType\":\"CE\",\"classification\":\"IIa\"",
            "\"certificateType\":\"CE\",\"classification\":\"III\",\"catalogDetailIds\":[2]",
            "\"certificateType\":\"CE\",\"classification\":\"I\",\"catalogDetailIds\":[3]",
            "\"certificateType\":\"FDA\",\"submissionType\":\"SPECIAL_510K\",\"kpNumber\":\" k123456 \",\"expiryDate\":\"2026-12-10\"",
            "\"certificateType\":\"FDA\",\"submissionType\":\"TRADITIONAL_510K\",\"kpNumber\":\"K123456\",\"approvalLetterStatus\":\"REVOKED\"",
            "\"certificateType\":\"FDA\",\"submissionType\":\"ABBREVIATED_510K\",\"kpNumber\":\"K222222\"",
            "\"certificateType\":\"FDA\",\"submissionType\":\"PMA\",\"kpNumber\":\"K333333\"",
            "\"certificateType\":\"FDA\",\"submissionType\":\"EXEMPT\",\"kpNumber\":\"K444444\"",
            "\"certificateType\":\"FDA\",\"submissionType\":\"SPECIAL_510K\",\"kpNumber\":\"P555555\""
        };
        for (int i=1; i<=facts.length; i++) {
            boolean voided = i==10;
            certificate(i,11,"",voided?"VOIDED":"ACTIVE",voided?"VOIDED":"CURRENT","2030-01-01");
            db.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?", "{"+facts[i-1]+"}", i);
        }
        String sql=DccRegistrationCertificateStatisticsMapper.class.getMethod("selectFormalObjects",Long.class,LocalDate.class)
            .getAnnotation(Select.class).value()[0].replace("#{today}","?").replace("#{tenantId}","?");
        var result=DccRegistrationCertificateStatisticsController.count(db.queryForList(sql,LocalDate.of(2026,12,28),11L));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1,1,2),result.get("ceSecond"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(2,0,2),result.get("ceThird"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(3,0,3),result.get("ceTotal"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1,1,2),result.get("fda"));
    }

    @Test void actualNameSqlPreservesCorrectionWithoutPublishingItAndSeparatesTypes() {
        var service=new DccRegistrationCertificateEntrustedNameService(db);
        service.publishApprovedRelation(11L,1L,"DOMESTIC",null,null);
        assertTrue(service.candidates(11L,"DOMESTIC",null).isEmpty());
        String name="[{\"enterpriseName\":\"Acme\"}]";
        service.publishApprovedRelation(11L,1L,"DOMESTIC",true,name);
        service.publishApprovedRelation(11L,2L,"DOMESTIC",true,"[{\"enterpriseName\":\"ＡＣＭＥ\"}]");
        service.publishApprovedRelation(11L,3L,"CE",true,name);
        service.publishApprovedRelation(22L,4L,"DOMESTIC",true,name);
        assertEquals(1,service.candidates(11L,"DOMESTIC",null).size());
        assertEquals(1,service.candidates(11L,"CE",null).size());
        assertTrue(service.candidates(11L,"FDA",null).isEmpty());
        assertEquals(3,db.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_entrusted_name",Integer.class));
    }
}
