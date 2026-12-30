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
        db.execute("CREATE TABLE dcc_registration_certificate(id BIGINT,tenant_id BIGINT,status VARCHAR,current_version_id BIGINT,current_snapshot_id BIGINT,deleted INT)");
        db.execute("CREATE TABLE dcc_registration_certificate_version(id BIGINT,tenant_id BIGINT,certificate_id BIGINT,status VARCHAR,deleted INT)");
        db.execute("CREATE TABLE dcc_registration_certificate_snapshot(id BIGINT,tenant_id BIGINT,version_id BIGINT,facts_json VARCHAR,deleted INT,product_name VARCHAR)");
        db.execute("CREATE TABLE dcc_registration_certificate_entrusted_name(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,certificate_type VARCHAR,normalized_name VARCHAR,display_name VARCHAR,source_snapshot_id BIGINT,UNIQUE(tenant_id,certificate_type,normalized_name))");
        db.execute("CREATE TABLE dcc_registration_certificate_holder_name(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,certificate_type VARCHAR,name_hash VARCHAR,display_name VARCHAR,source_snapshot_id BIGINT,UNIQUE(tenant_id,certificate_type,name_hash))");
    }

    @Test void approvedHolderIsIndependentOfEntrustedProduction() {
        db.execute("ALTER TABLE dcc_registration_certificate_snapshot ADD entrusted_production BOOLEAN DEFAULT FALSE");
        db.execute("ALTER TABLE dcc_registration_certificate_snapshot ADD entrusted_enterprises_json VARCHAR");
        var service = new DccRegistrationCertificateEntrustedNameService(db);
        for (int id = 1; id <= 2; id++) {
            db.update("INSERT INTO dcc_registration_certificate_snapshot(id,tenant_id,facts_json,deleted) VALUES(?,11,?,0)",
                    id, JsonUtils.toJsonString(Map.of("certificateType","CE","certificateHolder",id == 1 ? " Acme " : "ＡＣＭＥ")));
        }
        assertTrue(service.holderCandidates(11L,"CE",null).isEmpty());
        service.publishSnapshot(11L,1L);
        service.publishSnapshot(11L,2L);
        assertEquals(1,service.holderCandidates(11L,"CE",null).size());
        assertEquals("Acme",service.holderCandidates(11L,"CE","cm").get(0).get("name"));
        assertTrue(service.holderCandidates(22L,"CE",null).isEmpty());
        assertTrue(service.holderCandidates(11L,"FDA",null).isEmpty());
        assertTrue(service.candidates(11L,"CE",null).isEmpty());
    }
    public static String jsonExtract(String json, String path) {
        Object value = JsonUtils.parseObject(json, Map.class).get(path.substring(2));
        return value instanceof List<?> ? JsonUtils.toJsonString(value) : (String) value;
    }
    public static String jsonUnquote(String value) { return value; }
    void certificate(long id,long tenant,String category,String state,String version,String expiry) {
        db.update("INSERT INTO dcc_registration_certificate VALUES(?,?,?,?,?,0)",id,tenant,state,id,id);
        db.update("INSERT INTO dcc_registration_certificate_version VALUES(?,?,?,?,0)",id,tenant,id,version);
        db.update("INSERT INTO dcc_registration_certificate_snapshot VALUES(?,?,?,?,0,NULL)",id,tenant,id,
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
        db.update("INSERT INTO dcc_registration_certificate_snapshot SELECT 101,tenant_id,version_id,facts_json,deleted,product_name FROM dcc_registration_certificate_snapshot WHERE id=1");
        db.update("INSERT INTO dcc_registration_certificate_version VALUES(102,11,1,'PENDING_EFFECTIVE',0)");
        db.update("INSERT INTO dcc_registration_certificate_snapshot SELECT 102,tenant_id,102,facts_json,deleted,product_name FROM dcc_registration_certificate_snapshot WHERE id=1");
        var result=statistics();
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(2,1,3),result.get("second"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1,2,3),result.get("third"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(3,3,6),result.get("total"));
        assertEquals("@ss.hasPermission('dcc:registration-certificate:query-current')",DccRegistrationCertificateStatisticsController.class.getMethod("statistics").getAnnotation(PreAuthorize.class).value());
    }
    private Map<String,DccRegistrationCertificateStatisticsController.Counts> statistics() throws Exception {
        String sql=DccRegistrationCertificateStatisticsMapper.class.getMethod("selectFormalObjects",Long.class,LocalDate.class)
            .getAnnotation(Select.class).value()[0].replace("#{today}","?").replace("#{tenantId}","?");
        return DccRegistrationCertificateStatisticsController.count(db.queryForList(sql,LocalDate.of(2026,12,28),11L));
    }

    @Test void dateOverridesStaleAutomaticStatusButNotManualStatesOrVoiding() throws Exception {
        String[] statuses = {"EXPIRED","EXPIRED","VALID","SUSPENDED","REVOKED","VALID"};
        String[] dates = {"2034-12-31","2026-12-28","2026-12-27","2030-01-01","2030-01-01","2030-01-01"};
        for (int i=0;i<statuses.length;i++) {
            certificate(i+1,11,"",i==5?"VOIDED":"ACTIVE",i==5?"VOIDED":"CURRENT",dates[i]);
            String facts = JsonUtils.toJsonString(Map.of("certificateType","CE","classification","Class IIa",
                    "productNameEn","Device "+i,"certificateStatus",statuses[i],"expiryDate",dates[i]));
            db.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",facts,i+1);
            var view = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                    .withStatusOn(facts,LocalDate.of(2026,12,28));
            assertEquals(i<2?"VALID":i==2?"EXPIRED":statuses[i],JsonUtils.parseObject(view,Map.class).get("certificateStatus"));
        }
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(2,4,6),statistics().get("ceTotal"));
    }

    @Test void unboundCeNamesCountWithoutProjectsOrCatalogEntries() throws Exception {
        String[] names = {"Endoscopic Visualization System", "Guiding Catheter", "Introducer Set", "  "};
        for (int i = 0; i < names.length; i++) {
            certificate(i+1,11,"","ACTIVE","CURRENT","2030-01-01");
            String facts = JsonUtils.toJsonString(Map.of("certificateType","CE","classification",
                    i == 1 ? "Class III" : "Class IIa", "productNameEn", names[i]));
            db.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?", facts, i+1);
        }
        var counts = statistics();
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(2,0,2),counts.get("ceSecond"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1,0,1),counts.get("ceThird"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(3,0,3),counts.get("ceTotal"));
        db.update("UPDATE dcc_registration_certificate_snapshot SET product_name='中文产品' WHERE id=4");
        assertEquals(4,statistics().get("ceTotal").total());
    }

    @Test void ceCountsDistinctProductTradeNameAndCertificateNumbers() throws Exception {
        String[][] rows = {
            {"Guidewire", "璞慧", "CE-001", "CE-002"},
            {" guidewire ", " 璞慧 ", "CE-002", "ce-001"},
            {"Guidewire", "璞慧", "CE-003", "CE-002"},
            {"Guidewire", "其他", "CE-001", "CE-002"},
            {"Catheter", "璞慧", "CE-001", "CE-002"},
            {"Guidewire", "", "CE-001"},
            {"Guidewire", null, "CE-001"}
        };
        for (int i = 0; i < rows.length; i++) {
            certificate(i+1,11,"","ACTIVE","CURRENT","2030-01-01");
            String[] row = rows[i];
            Map<String,Object> facts = new HashMap<>();
            facts.put("certificateType", "CE");
            facts.put("classification", "Class III");
            facts.put("productNameEn", row[0]);
            if (row[1] != null) facts.put("tradeName", row[1]);
            facts.put("ceCertificates", Arrays.stream(row, 2, row.length)
                    .map(no -> Map.of("certificateNo", no)).toList());
            if (i == 0) facts.put("certificateStatus", "REVOKED");
            db.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",
                    JsonUtils.toJsonString(facts), i+1);
        }
        var result = statistics();
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(5,0,5), result.get("ceThird"));
        assertEquals(result.get("ceThird"), result.get("ceTotal"));
    }

    @Test void currentSnapshotProductsAndKNumbersUseIndependentDistinctKeys() throws Exception {
        String[] facts = {
            "\"certificateType\":\"CE\",\"productNameEn\":\"Device A\",\"classification\":\"IIa\",\"catalogDetailIds\":[1,\"2\",4,5],\"certificateStatus\":\"REVOKED\"",
            "\"certificateType\":\"CE\",\"productNameEn\":\" device  A \",\"classification\":\"Class IIb\",\"catalogDetailIds\":[1]",
            "\"certificateType\":\"CE\",\"productNameEn\":\"Device B\",\"classification\":\"III\"",
            "\"certificateType\":\"CE\",\"productNameEn\":\"Device C\",\"classification\":\"III\",\"catalogDetailIds\":[]",
            "\"certificateType\":\"CE\",\"productNameEn\":\"Device C\",\"classification\":\"IIa\",\"expiryDate\":\"2026-12-27\"",
            "\"certificateType\":\"CE\",\"productNameEn\":\"Device B\",\"classification\":\"III\",\"catalogDetailIds\":[2]",
            "\"certificateType\":\"CE\",\"productNameEn\":\"Device D\",\"classification\":\"I\",\"catalogDetailIds\":[3]",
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
        var result=statistics();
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
