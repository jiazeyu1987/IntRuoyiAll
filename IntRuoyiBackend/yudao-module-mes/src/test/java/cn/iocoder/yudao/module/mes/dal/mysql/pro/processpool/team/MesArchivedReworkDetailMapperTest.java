package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class MesArchivedReworkDetailMapperTest {
    private Configuration configuration() throws Exception {
        Configuration configuration = new Configuration();
        var file = Path.of("src/main/resources/mapper/pro/processpool/MesProcessPoolActiveOrderDetailReadMapper.xml");
        try(var input = Files.newInputStream(file)) {
            new XMLMapperBuilder(input,configuration,file.toString(),configuration.getSqlFragments()).parse();
        }
        return configuration;
    }
    @Test
    void liveDetailStillRequiresANonDeletedActiveOrder() throws Exception {
        var sql = configuration().getMappedStatement(MesProcessPoolActiveOrderDetailReadMapper.class.getName()+".selectByActiveOrderId")
                .getBoundSql(Map.of("activeOrderId",419L,"archivedTenantId",1L,"archivedReworkSource",true)).getSql().replaceAll("\\s+"," ");
        assertTrue(sql.contains("active_order.deleted = 0"));
        assertFalse(sql.contains("active_order.business_status = 'REWORKED'"));
        assertTrue(sql.contains("process_snapshot.active_order_id = ?"));
    }
    @Test
    void archivedSourceOnlyReleasesTheOrderSoftDeletePredicateAndRetainsFormalTenantAndProcessBounds() throws Exception {
        var bound = configuration().getMappedStatement(MesProcessPoolActiveOrderDetailReadMapper.class.getName()+".selectArchivedReworkByActiveOrderId")
                .getBoundSql(Map.of("activeOrderId",419L,"archivedTenantId",1L));
        var sql = bound.getSql().replaceAll("\\s+"," ");
        assertFalse(sql.contains("active_order.deleted = 0"));
        assertTrue(sql.contains("active_order.tenant_id = ?"));
        assertTrue(sql.contains("active_order.business_status = 'REWORKED'"));
        assertTrue(sql.contains("active_order.active_status = 'REMOVED'"));
        assertTrue(sql.contains("active_order.tenant_id = process_snapshot.tenant_id"));
        assertTrue(sql.contains("process_snapshot.active_order_id = ?"));
        assertTrue(sql.contains("process_snapshot.deleted = 0"));
        assertTrue(sql.contains("work_order.deleted = 0"));
        assertEquals(java.util.List.of("archivedTenantId","activeOrderId"),
                bound.getParameterMappings().stream().map(org.apache.ibatis.mapping.ParameterMapping::getProperty).toList());
    }

    @Test
    void productionAndPqcHistoryUseTheOriginalReviewSignatureTimeWithinTheEventTenant() throws Exception {
        var configuration = configuration();
        for (var statement : java.util.List.of("selectByActiveOrderId", "selectArchivedReworkByActiveOrderId",
                "selectEventPartiesByEventIds")) {
            var sql = configuration.getMappedStatement(MesProcessPoolActiveOrderDetailReadMapper.class.getName()
                    + "." + statement).getBoundSql(Map.of("activeOrderId", 419L, "archivedTenantId", 1L,
                    "eventIds", java.util.List.of(701L, 702L))).getSql().replaceAll("\\s+", " ");
            assertTrue(sql.contains("CASE WHEN latest_review.simulated_review = 1 THEN review_activity.signed_at "
                    + "ELSE review_signature.signed_at END AS reviewerSignedAt"), statement);
            assertTrue(sql.contains("latest_review.simulated_review AS reviewerSimulated"), statement);
            assertTrue(sql.contains("review_activity.tenant_id = pool_event.tenant_id"), statement);
            assertTrue(sql.contains("review_activity.review_source_id = pool_event.id"), statement);
            assertTrue(sql.contains("review_activity.actor_id = latest_review.leader_user_id"), statement);
            assertTrue(sql.contains("review_activity.action_type = 'TEAM_LEADER_REVIEW'"), statement);
            assertTrue(sql.contains("review_activity.signature_mode = 'SIMULATION_SESSION'"), statement);
            assertFalse(sql.contains("latest_review.reviewed_at AS reviewerSignedAt"), statement);
            assertTrue(sql.contains("review_signature.tenant_id = pool_event.tenant_id"), statement);
            assertTrue(sql.contains("review_signature.deleted = 0"), statement);
            assertTrue(sql.contains("latest_review.tenant_id = pool_event.tenant_id"), statement);
        }
    }

    @Test
    void reviewTimeAndActorComeOnlyFromTheDeclaredSourceEvenWhenIdsOverlap() throws Exception {
        var fragments = configuration().getSqlFragments();
        String prefix = MesProcessPoolActiveOrderDetailReadMapper.class.getName() + ".";
        String query = "SELECT pool_event.id, " + fragments.get(prefix + "ReviewSignatureColumns").getStringBody()
                + " FROM mes_pro_process_pool_event pool_event "
                + fragments.get(prefix + "LatestReviewJoins").getStringBody() + " ORDER BY pool_event.id";
        try (var db = java.sql.DriverManager.getConnection("jdbc:h2:mem:;MODE=MySQL");
             var s = db.createStatement()) {
            var aliases = cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelinePqcGroupSqlTest.class.getName();
            s.execute("CREATE ALIAS JSON_EXTRACT FOR '" + aliases + ".jsonExtract'");
            s.execute("CREATE ALIAS JSON_UNQUOTE FOR '" + aliases + ".jsonUnquote'");
            s.execute("CREATE TABLE mes_pro_process_pool_event (id BIGINT, tenant_id BIGINT)");
            s.execute("INSERT INTO mes_pro_process_pool_event VALUES (1,7), (2,7), (3,7)");
            s.execute("CREATE TABLE system_users (id BIGINT, tenant_id BIGINT, nickname VARCHAR, username VARCHAR, deleted INT)");
            s.execute("INSERT INTO system_users VALUES (10,7,'正式组长','leader',0)");
            s.execute("""
                    CREATE TABLE mes_pro_process_pool_submission_review (
                        id BIGINT, tenant_id BIGINT, event_id BIGINT, leader_user_id BIGINT, leader_type VARCHAR,
                        review_status VARCHAR, review_signature_id BIGINT, reviewed_at TIMESTAMP,
                        simulated INT, review_signature_snapshot_json VARCHAR, deleted INT)
                    """);
            s.execute("""
                    INSERT INTO mes_pro_process_pool_submission_review VALUES
                        (11,7,1,10,'PQC','APPROVED',81,'2026-12-01 12:00:00',0,'{}',0),
                        (12,7,2,10,'PQC','APPROVED',81,'2026-12-01 13:00:00',0,'{"simulated":true}',0),
                        (13,7,3,10,'PRODUCTION','APPROVED',81,'2026-12-01 14:00:00',1,'{}',0)
                    """);
            s.execute("CREATE TABLE system_electronic_signature (id BIGINT, tenant_id BIGINT, signed_at TIMESTAMP, business_occurred_at TIMESTAMP, deleted INT)");
            s.execute("INSERT INTO system_electronic_signature VALUES (81,7,'2026-12-01 11:00:00','2026-11-30 22:45:00',0)");
            s.execute("""
                    CREATE TABLE mes_batch_record_activity (
                        id BIGINT, tenant_id BIGINT, signed_at TIMESTAMP, actor_id BIGINT, actor_name VARCHAR,
                        signature_mode VARCHAR, password_verified INT, action_type VARCHAR,
                        review_source_type VARCHAR, review_source_id BIGINT, deleted INT)
                    """);
            s.execute("""
                    INSERT INTO mes_batch_record_activity VALUES (81,7,'2026-12-01 12:30:00',10,'模拟时姓名',
                        'SIMULATION_SESSION',0,'TEAM_LEADER_REVIEW','MES_ACTIVE_ORDER_SIMULATION',2,0)
                    """);
            try (var rows = s.executeQuery(query)) {
                assertTrue(rows.next());
                assertFalse(rows.getBoolean("reviewerSimulated"));
                assertEquals("正式组长", rows.getString("reviewerName"));
                assertEquals("11:00", rows.getTime("reviewerSignedAt").toLocalTime().toString());
                assertEquals(java.time.LocalDateTime.parse("2026-11-30T22:45:00"),
                        rows.getTimestamp("reviewerBusinessOccurredAt").toLocalDateTime());
                assertTrue(rows.next());
                assertTrue(rows.getBoolean("reviewerSimulated"));
                assertEquals("模拟时姓名", rows.getString("reviewerName"));
                assertEquals("12:30", rows.getTime("reviewerSignedAt").toLocalTime().toString());
                assertNull(rows.getObject("reviewerBusinessOccurredAt"));
                assertTrue(rows.next());
                assertTrue(rows.getBoolean("reviewerSimulated"));
                assertNull(rows.getObject("reviewerSignedAt"), "Neither an unrelated activity nor a formal signature may supply this time");
                assertNull(rows.getObject("reviewerBusinessOccurredAt"));
                assertNull(rows.getString("reviewerName"));
                assertFalse(rows.next());
            }
        }
    }
}
