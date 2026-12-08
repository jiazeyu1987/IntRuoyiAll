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
}
