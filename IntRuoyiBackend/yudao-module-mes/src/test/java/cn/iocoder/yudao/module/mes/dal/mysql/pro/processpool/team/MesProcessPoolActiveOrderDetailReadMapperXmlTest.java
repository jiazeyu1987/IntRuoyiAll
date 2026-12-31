package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import org.junit.jupiter.api.Test;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.mapping.BoundSql;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MesProcessPoolActiveOrderDetailReadMapperXmlTest {

    private static final Path MAPPER_XML = Path.of("src", "main", "resources", "mapper", "pro",
            "processpool", "MesProcessPoolActiveOrderDetailReadMapper.xml");

    @Test
    void shouldReadSubmitterNameFromTeamEmployeeProfileWhenSubmissionUsesTemporaryEmployee() throws Exception {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);

        assertTrue(mapperXml.contains("mes_pro_process_pool_team_employee_profile submitter_profile"),
                "active order detail read model must join team employee profile for temporary production employees");
        assertTrue(mapperXml.contains("<include refid=\"ActualEmployeeName\"/> AS submitterName"),
                "active order detail must select actual personnel within the persisted identity domain");
        assertTrue(mapperXml.contains("submitter_profile.id = pool_event.actual_employee_id"),
                "temporary employee profile id must be matched against the production submit actual employee id");
    }

    @Test
    void shouldParseAndBindBothProductionDetailQueriesWithoutDatabase() throws Exception {
        Configuration configuration = new Configuration();
        try (var input = Files.newInputStream(MAPPER_XML)) {
            new XMLMapperBuilder(input, configuration, MAPPER_XML.toString(),
                    configuration.getSqlFragments()).parse();
        }
        String namespace = MesProcessPoolActiveOrderDetailReadMapper.class.getName() + ".";
        for (String query : new String[] { "selectByActiveOrderId", "selectArchivedReworkByActiveOrderId" }) {
            var statement = configuration.getMappedStatement(namespace + query);
            assertEquals(MesTeamLeaderActiveOrderDetailReadDO.class, statement.getResultMaps().get(0).getType());
            BoundSql bound = statement.getBoundSql(Map.of("activeOrderId", 42L, "archivedTenantId", 7L));
            String sql = bound.getSql().replaceAll("\\s+", " ");
            assertTrue(sql.contains("AS reviewStatus"));
            assertTrue(sql.contains("review_signature.business_occurred_at AS reviewerBusinessOccurredAt"));
            assertFalse(sql.contains("<include"));
            assertFalse(sql.contains("ranked_review."));
            assertFalse(sql.contains("review_event."));
            assertTrue(sql.contains("review_log.leader_type"));
            assertTrue(sql.contains("leader_user_id, leader_type, review_signature_id"));
            assertTrue(bound.getParameterMappings().stream().anyMatch(p -> "activeOrderId".equals(p.getProperty())));
            assertEquals("selectArchivedReworkByActiveOrderId".equals(query),
                    bound.getParameterMappings().stream().anyMatch(p -> "archivedTenantId".equals(p.getProperty())));
        }
    }

    @Test
    void rejectedTraceIsBoundToTheOriginalCycleEvenWithoutAnyCurrentAllocation() throws Exception {
        var db = new org.apache.ibatis.datasource.unpooled.UnpooledDataSource(
                "org.h2.Driver", "jdbc:h2:mem:rejected_trace_" + java.util.UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        Configuration config = new Configuration(new org.apache.ibatis.mapping.Environment("rejectedTrace",
                new org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory(), db));
        config.setMapUnderscoreToCamelCase(true);
        config.addMapper(MesProcessPoolActiveOrderDetailReadMapper.class);
        try (var session = new org.apache.ibatis.session.SqlSessionFactoryBuilder().build(config).openSession();
             var s = session.getConnection().createStatement()) {
            String aliases = cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelinePqcGroupSqlTest.class.getName();
            s.execute("CREATE ALIAS JSON_EXTRACT FOR '" + aliases + ".jsonExtract'");
            s.execute("CREATE ALIAS JSON_UNQUOTE FOR '" + aliases + ".jsonUnquote'");
            s.execute("""
                    CREATE TABLE mes_pro_process_pool_event (
                        id BIGINT, tenant_id BIGINT, work_order_id BIGINT, route_id BIGINT, route_process_id BIGINT,
                        process_id BIGINT, event_type VARCHAR DEFAULT 'PRODUCTION_SUBMIT', template_type VARCHAR,
                        simulated INT DEFAULT 0, deleted INT DEFAULT 0, actual_employee_id BIGINT, server_submit_time TIMESTAMP,
                        signature_id BIGINT, signature_snapshot VARCHAR, raw_payload VARCHAR,
                        pool_id BIGINT, feedback_source_id BIGINT, signature_user_id BIGINT,
                        simulation_stage VARCHAR, simulation_run_id VARCHAR)
                    """);
            s.execute("""
                    CREATE TABLE mes_pro_process_pool_submission_review (
                        event_id BIGINT, tenant_id BIGINT, leader_type VARCHAR, review_status VARCHAR, deleted INT, simulated INT)
                    """);
            s.execute("""
                    INSERT INTO mes_pro_process_pool_event(id,tenant_id,work_order_id,route_id,raw_payload) VALUES
                        (1,7,31,51,'{"activeOrderId":"9007199254740993"}'),(2,7,31,51,'{"activeOrderId":9007199254740992}'),
                        (3,7,31,51,'{"activeOrderId":"9007199254740993"}'),(4,8,31,51,'{"activeOrderId":"9007199254740993"}')
                    """);
            s.execute("""
                    INSERT INTO mes_pro_process_pool_submission_review VALUES
                        (1,7,'PRODUCTION','REJECTED',0,0),(1,7,'PRODUCTION','REJECTED',0,0),(1,7,'PRODUCTION','APPROVED',0,0),
                        (2,7,'PRODUCTION','REJECTED',0,0),(4,8,'PRODUCTION','REJECTED',0,0),
                        (3,7,'PQC','REJECTED',0,0),(3,7,'PRODUCTION','APPROVED',0,0),(3,7,'PRODUCTION','REJECTED',1,0),
                        (3,7,'PRODUCTION','REJECTED',0,1),(3,8,'PRODUCTION','REJECTED',0,0)
                    """);
            var mapper = session.getMapper(MesProcessPoolActiveOrderDetailReadMapper.class);
            var trace = mapper.selectRejectedProductionTrace(7L, 9007199254740993L, 31L, 51L);
            assertEquals(1, trace.size());
            assertEquals(1L, trace.get(0).getId());
            assertEquals(7L, trace.get(0).getTenantId());
            assertEquals(2L, mapper.selectRejectedProductionTrace(7L, 9007199254740992L, 31L, 51L).get(0).getId());
            assertTrue(mapper.selectRejectedProductionTrace(7L, 9007199254740993L, 32L, 51L).isEmpty());
            assertTrue(mapper.selectRejectedProductionTrace(7L, 9007199254740993L, 31L, 52L).isEmpty());
        }
    }
}
