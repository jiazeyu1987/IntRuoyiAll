package cn.iocoder.yudao.module.mes.service.pro.schedulerworkbench;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedulerworkbench.MesProSchedulerWorkbenchMapper;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MesProSchedulerWorkbenchPlannedQuantityMapperTest {
    @Test
    void plannedQuantityUsesEnabledProcessTargetsBeforeAndAfterFeedbackSync() throws Exception {
        withMapper((mapper, connection) -> {
            var sql = connection.createStatement();
            sql.execute("INSERT INTO mes_pro_schedule_order VALUES (1, 117, NULL, 1, 0)");
            sql.execute("INSERT INTO mes_pro_schedule_order_process VALUES (11, 1, 117, 1, 0), (12, 1, 234, 1, 0), (13, 1, 999, 0, 0), (14, 1, 999, 1, 1)");
            assertQuantity("351", mapper.selectCurrentSchedulePlannedQuantity(List.of(1L)));
            sql.execute("UPDATE mes_pro_schedule_order SET total_quantity=351 WHERE id=1");
            assertQuantity("351", mapper.selectCurrentSchedulePlannedQuantity(List.of(1L)));
        });
    }

    @Test
    void noEnabledProcessUsesOrderQuantityAndScopeKeepsExistingStates() throws Exception {
        withMapper((mapper, connection) -> {
            var sql = connection.createStatement();
            sql.execute("INSERT INTO mes_pro_schedule_order VALUES (1, 20, 999, 1, 0), (2, NULL, 999, 2, 0), (3, 40, NULL, 3, 0), (4, 50, NULL, 1, 1), (5, 60, NULL, 1, 0)");
            sql.execute("INSERT INTO mes_pro_schedule_order_process VALUES (11, 1, 100, 0, 0)");
            assertQuantity("20", mapper.selectCurrentSchedulePlannedQuantity(List.of(1L, 2L, 3L, 4L)));
            assertQuantity("0", mapper.selectCurrentSchedulePlannedQuantity(List.of(99L)));
        });
    }

    @Test
    void invalidEnabledTargetIsSignalledRatherThanSilentlyCountedAsZero() throws Exception {
        withMapper((mapper, connection) -> {
            var sql = connection.createStatement();
            sql.execute("INSERT INTO mes_pro_schedule_order VALUES (1, 20, NULL, 1, 0)");
            sql.execute("INSERT INTO mes_pro_schedule_order_process VALUES (11, 1, NULL, 1, 0)");
            assertNull(mapper.selectCurrentSchedulePlannedQuantity(List.of(1L)));
            sql.execute("UPDATE mes_pro_schedule_order_process SET planned_quantity=0");
            assertNull(mapper.selectCurrentSchedulePlannedQuantity(List.of(1L)));
            sql.execute("UPDATE mes_pro_schedule_order_process SET planned_quantity=-1");
            assertNull(mapper.selectCurrentSchedulePlannedQuantity(List.of(1L)));
        });
    }

    private static void assertQuantity(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static void withMapper(MapperCheck check) throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:planned_" + UUID.randomUUID() + ";MODE=MySQL", "sa", "")) {
            var sql = connection.createStatement();
            sql.execute("CREATE TABLE mes_pro_schedule_order (id BIGINT, quantity DECIMAL(18,6), total_quantity DECIMAL(18,6), status INT, deleted INT)");
            sql.execute("CREATE TABLE mes_pro_schedule_order_process (id BIGINT, schedule_order_id BIGINT, planned_quantity DECIMAL(18,6), enabled BOOLEAN, deleted INT)");
            var configuration = new Configuration();
            configuration.setLocalCacheScope(org.apache.ibatis.session.LocalCacheScope.STATEMENT);
            var path = Path.of("src/main/resources/mapper/pro/schedulerworkbench/MesProSchedulerWorkbenchMapper.xml");
            try (var input = Files.newInputStream(path)) {
                new XMLMapperBuilder(input, configuration, path.toString(), configuration.getSqlFragments()).parse();
            }
            try (var session = new SqlSessionFactoryBuilder().build(configuration).openSession(connection)) {
                check.run(session.getMapper(MesProSchedulerWorkbenchMapper.class), connection);
            }
        }
    }

    private interface MapperCheck {
        void run(MesProSchedulerWorkbenchMapper mapper, java.sql.Connection connection) throws Exception;
    }
}
