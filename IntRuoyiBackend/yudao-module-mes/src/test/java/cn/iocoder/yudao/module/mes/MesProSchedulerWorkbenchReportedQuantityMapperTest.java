package cn.iocoder.yudao.module.mes;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedulerworkbench.MesProSchedulerWorkbenchMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MesProSchedulerWorkbenchReportedQuantityMapperTest extends BaseDbUnitTest {
    @Resource
    private MesProSchedulerWorkbenchMapper mapper;
    @Resource
    private DataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void initializeJdbcTemplate() {
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void sumsEnabledProcessReportedQuantitiesWithoutCappingOrFeedbackRecovery() {
        order(91001, 1, false);
        process(91011, 91001, true, false, "12");
        process(91012, 91001, true, false, "8");
        process(91013, 91001, false, false, "100");
        process(91014, 91001, true, true, "200");
        jdbc.update("INSERT INTO mes_pro_feedback (schedule_order_id, feedback_quantity, status) VALUES (?, ?, ?)",
                91001L, new BigDecimal("999"), MesProFeedbackStatusEnum.PREPARE.getStatus());
        assertQuantity("20", Set.of(91001L));
    }

    @Test
    void excludesOrdersOutsideScopeOrActiveStatusesAndDeletedOrders() {
        order(92001, 2, false);
        order(92002, 3, false);
        order(92003, 1, true);
        order(92004, 1, false);
        process(92011, 92001, true, false, "7");
        process(92012, 92002, true, false, "50");
        process(92013, 92003, true, false, "60");
        process(92014, 92004, true, false, "70");
        assertQuantity("7", Set.of(92001L, 92002L, 92003L));
    }

    @Test
    void noEnabledProcessesReturnsZeroEvenWhenRawFeedbackExists() {
        order(93001, 1, false);
        process(93011, 93001, false, false, "40");
        jdbc.update("INSERT INTO mes_pro_feedback (schedule_order_id, feedback_quantity, status) VALUES (?, ?, ?)",
                93001L, new BigDecimal("400"), MesProFeedbackStatusEnum.FINISHED.getStatus());
        assertQuantity("0", Set.of(93001L));
    }

    private void order(long id, int status, boolean deleted) {
        jdbc.update("INSERT INTO mes_pro_schedule_order (id, status, deleted) VALUES (?, ?, ?)", id, status, deleted);
    }

    private void process(long id, long orderId, boolean enabled, boolean deleted, String quantity) {
        jdbc.update("INSERT INTO mes_pro_schedule_order_process (id, schedule_order_id, enabled, deleted, planned_quantity, reported_quantity) VALUES (?, ?, ?, ?, ?, ?)",
                id, orderId, enabled, deleted, BigDecimal.ONE, new BigDecimal(quantity));
    }

    private void assertQuantity(String expected, Set<Long> ids) {
        assertEquals(0, new BigDecimal(expected).compareTo(mapper.selectCurrentScheduleReportedQuantity(ids)));
    }
}
