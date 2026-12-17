package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper;
import cn.iocoder.yudao.module.mes.service.pro.MesSa36Sa38MapperFixture;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Executes the production mapper, including tenant SQL rewriting, on isolated in-memory data. */
public class MesActiveOrderHandoffInitialScopeMapperTest {
    private MesSa36Sa38MapperFixture fixture;
    private MesActiveOrderHandoffTaskMapper tasks;
    private static final LocalDate JOIN_DAY = LocalDate.of(2026, 12, 16);

    @BeforeEach
    void setup() throws Exception {
        TenantContextHolder.setTenantId(1L);
        fixture = new MesSa36Sa38MapperFixture();
        fixture.table(MesActiveOrderHandoffTaskDO.class, "mes_active_order_handoff_task");
        fixture.table(MesPqcInspectionTaskDO.class, "mes_pqc_inspection_task");
        fixture.table(MesProcessPoolActiveOrderDO.class, "mes_pro_process_pool_active_order");
        fixture.jdbc.execute("CREATE ALIAS FIND_IN_SET FOR '"
                + getClass().getName() + ".findInSet'");
        fixture.register(MesActiveOrderHandoffTaskMapper.class);
        // Local H2 dialect only: MySQL's unbounded BINARY cast must not become H2 BINARY(1).
        var configuration = (MybatisConfiguration) ReflectionTestUtils.getField(fixture, "configuration");
        assertNotNull(configuration);
        configuration.addInterceptor(new BinaryCastForH2());
        tasks = fixture.mapper(MesActiveOrderHandoffTaskMapper.class);
    }

    @AfterEach
    void clear() { TenantContextHolder.clear(); }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void countWindowsAndOwnTasksUseJoinDayGroupOneRoundOneForEveryOrder(boolean simulated) {
        order(413L, 1L, simulated);
        inspection(55L, 413L, 1L, 1, 1, JOIN_DAY);
        inspection(56L, 413L, 1L, 2, 1, JOIN_DAY);
        inspection(57L, 413L, 1L, 1, 2, JOIN_DAY);
        inspection(58L, 413L, 1L, 1, 1, JOIN_DAY.plusDays(1));
        inspection(59L, 413L, 1L, 1, 1, JOIN_DAY.minusDays(1));
        inspection(60L, 413L, 1L, null, 1, JOIN_DAY);
        inspection(61L, 413L, 1L, 1, null, JOIN_DAY);
        inspection(62L, 413L, 1L, 1, 1, null);
        for (long source = 55; source <= 62; source++) {
            handoff(source - 54, source, "PQC_HANDOFF", "TODO");
        }
        handoff(20, 56, "PQC_RETURN", "TODO");
        handoff(21, 56, "PRODUCTION_RETURN", "TODO");
        handoff(22, 56, "PQC_REVIEW", "TODO");
        handoff(23, 56, "PQC_HANDOFF", "DONE");
        handoff(24, 56, "PQC_HANDOFF", "CANCELED");

        var before = fixture.jdbc.queryForList("SELECT * FROM mes_active_order_handoff_task ORDER BY id");
        var sourcesBefore = fixture.jdbc.queryForList("SELECT * FROM mes_pqc_inspection_task ORDER BY id");
        for (boolean global : List.of(false, true)) {
            var prefix = tasks.selectApprovalCenterPrefix(1L, 343L, global, false, null, 1, null);
            assertEquals(3L, prefix.getTotal());
            assertEquals(List.of(21L), ids(prefix.getList()));
            var middle = tasks.selectApprovalCenterWindow(1L, 343L, global, false, null, 1, 1, null);
            assertEquals(3L, middle.getTotal());
            assertEquals(List.of(20L), ids(middle.getList()));
            var last = tasks.selectApprovalCenterWindow(1L, 343L, global, false, null, 2, 1, null);
            assertEquals(List.of(1L), ids(last.getList()));
            var countOnly = tasks.selectApprovalCenterPrefix(1L, 343L, global, false, null, 0, null);
            assertEquals(3L, countOnly.getTotal());
            assertTrue(countOnly.getList().isEmpty());
            var beyond = tasks.selectApprovalCenterWindow(1L, 343L, global, false, null, 3, 1, null);
            assertEquals(3L, beyond.getTotal());
            assertTrue(beyond.getList().isEmpty());
            var keyword = tasks.selectApprovalCenterPrefix(1L, 343L, global, false, "PQC检验接手", 10, null);
            assertEquals(1L, keyword.getTotal());
            assertEquals(List.of(1L), ids(keyword.getList()));
            var done = tasks.selectApprovalCenterPrefix(1L, 343L, global, true, null, 10, null);
            assertEquals(1L, done.getTotal());
            assertEquals(List.of(23L), ids(done.getList()));
        }
        assertEquals(List.of(24L, 23L, 22L, 21L, 20L, 1L), ids(tasks.own(1L, 343L)));
        assertEquals(List.of(24L, 23L), ids(tasks.ownHistory(1L, 343L)));
        assertTrue(tasks.isInitialPqcHandoffSource(1L, 1L));
        assertFalse(tasks.isInitialPqcHandoffSource(1L, 2L));
        assertEquals(before, fixture.jdbc.queryForList("SELECT * FROM mes_active_order_handoff_task ORDER BY id"));
        assertEquals(sourcesBefore, fixture.jdbc.queryForList("SELECT * FROM mes_pqc_inspection_task ORDER BY id"));
    }

    @Test
    void missingDeletedForeignAndUnrelatedSourcesCannotBecomePersonalTodoOrNavigation() {
        order(413L, 1L, false);
        order(414L, 2L, false);
        order(415L, 1L, false);
        inspection(55L, 413L, 2L, 1, 1, JOIN_DAY); // Source tenant differs from handoff.
        inspection(56L, 414L, 1L, 1, 1, JOIN_DAY); // Order tenant differs from source.
        inspection(57L, 415L, 1L, 1, 1, JOIN_DAY); // A different active order.
        inspection(58L, 413L, 1L, 1, 1, JOIN_DAY);
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET deleted=TRUE WHERE id=58");
        for (long source = 55; source <= 59; source++) handoff(source - 54, source, "PQC_HANDOFF", "TODO");
        // A completed record remains historical evidence even if its source is now absent.
        handoff(20, 999, "PQC_HANDOFF", "DONE");
        handoff(21, 999, "PQC_RETURN", "TODO");
        handoff(22, 999, "PQC_HANDOFF", "TODO");
        fixture.jdbc.update("UPDATE mes_active_order_handoff_task SET tenant_id=2 WHERE id=22");
        handoff(23, 999, "PQC_RETURN", "TODO");
        fixture.jdbc.update("UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='3343' WHERE id=23");
        assertEquals(List.of(21L, 20L), ids(tasks.own(1L, 343L)));
        assertEquals(List.of(20L), ids(tasks.ownHistory(1L, 343L)));
        for (long id = 1; id <= 5; id++) assertFalse(tasks.isInitialPqcHandoffSource(1L, id));
        assertFalse(tasks.isInitialPqcHandoffSource(2L, 1L));
        assertEquals(List.of(21L), ids(tasks.selectApprovalCenterPrefix(1L, 343L, false, false, null, 10, null).getList()));
        assertEquals(List.of(20L), ids(tasks.selectApprovalCenterPrefix(1L, 343L, false, true, null, 10, null).getList()));
        assertEquals("TODO", fixture.jdbc.queryForObject("SELECT status FROM mes_active_order_handoff_task WHERE id=1", String.class));
    }

    @Test
    void absentJoinTimeIsNotReplacedByAnotherDateAndDeletedOrdersStayExcluded() {
        order(413L, 1L, false);
        inspection(55L, 413L, 1L, 1, 1, JOIN_DAY);
        handoff(1, 55, "PQC_HANDOFF", "TODO");
        fixture.jdbc.update("UPDATE mes_pro_process_pool_active_order SET joined_at=NULL WHERE id=413");
        assertTrue(tasks.own(1L, 343L).isEmpty());
        assertFalse(tasks.isInitialPqcHandoffSource(1L, 1L));
        fixture.jdbc.update("UPDATE mes_pro_process_pool_active_order SET joined_at=?,deleted=TRUE WHERE id=413", JOIN_DAY.atStartOfDay());
        assertTrue(tasks.own(1L, 343L).isEmpty());
        assertEquals(0L, tasks.selectApprovalCenterPrefix(1L, 343L, true, false, null, 10, null).getTotal());
    }

    @Test
    void onlyPendingReceptionWithMatchingSourceOrderAndHandoffWorkOrderIsActionable() {
        order(413L, 1L, false);
        for (long source = 55; source <= 61; source++) {
            inspection(source, 413L, 1L, 1, 1, JOIN_DAY);
            handoff(source - 54, source, "PQC_HANDOFF", "TODO");
        }
        inspection(62L, 413L, 1L, 1, 1, JOIN_DAY);
        handoff(8, 62, "PQC_HANDOFF", "TODO");
        fixture.jdbc.update("UPDATE mes_active_order_handoff_task SET source_type='OTHER_SOURCE' WHERE id=8");
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET task_status='SUBMITTED' WHERE id=56");
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET task_status='CONFIRMED' WHERE id=57");
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET task_status='CANCELLED' WHERE id=58");
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET task_status=NULL WHERE id=59");
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET work_order_id=275 WHERE id=60");
        fixture.jdbc.update("UPDATE mes_active_order_handoff_task SET work_order_id=275 WHERE id=7");
        handoff(20, 56, "PQC_HANDOFF", "DONE");
        handoff(21, 60, "PQC_RETURN", "TODO");
        assertEquals(List.of(21L, 20L, 1L), ids(tasks.own(1L, 343L)));
        var todo = tasks.selectApprovalCenterPrefix(1L, 343L, false, false, null, 10, null);
        assertEquals(2L, todo.getTotal());
        assertEquals(List.of(21L, 1L), ids(todo.getList()));
        assertEquals(List.of(20L), ids(tasks.selectApprovalCenterPrefix(1L, 343L, false, true, null, 10, null).getList()));
        assertTrue(tasks.isInitialPqcHandoffSource(1L, 1L));
        for (long id = 2; id <= 8; id++) assertFalse(tasks.isInitialPqcHandoffSource(1L, id));
        // Matching the inspection alone is insufficient when the active order belongs to another work order.
        fixture.jdbc.update("UPDATE mes_pro_process_pool_active_order SET work_order_id=275 WHERE id=413");
        assertEquals(List.of(21L, 20L), ids(tasks.own(1L, 343L)));
        assertFalse(tasks.isInitialPqcHandoffSource(1L, 1L));
        assertEquals(1L, tasks.selectApprovalCenterPrefix(1L, 343L, true, false, null, 10, null).getTotal());
    }

    private void order(long id, long tenant, boolean simulated) {
        fixture.jdbc.update("INSERT INTO mes_pro_process_pool_active_order(id,tenant_id,work_order_id,active_status,simulated,joined_at,deleted) VALUES(?,?,274,'ACTIVE',?,?,FALSE)",
                id, tenant, simulated, JOIN_DAY.atTime(15, 30));
    }

    private void inspection(long id, long order, long tenant, Integer group, Integer round, LocalDate day) {
        fixture.jdbc.update("INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,work_order_id,task_status,inspection_group_no,round_no,business_date,deleted) VALUES(?,?,?,274,'PENDING',?,?,?,FALSE)",
                id, tenant, order, group, round, day);
    }

    private void handoff(long id, long source, String type, String status) {
        var row = new MesActiveOrderHandoffTaskDO().setId(id).setActiveOrderId(413L).setWorkOrderId(274L)
                .setTaskType(type).setSourceType("PQC_HANDOFF".equals(type) ? "PQC_INSPECTION_TASK" : "PROCESS_POOL_EVENT")
                .setSourceId(source).setRoundId(source).setCandidateUserSnapshot("343").setNotificationOnly(false)
                .setResponsibilitySnapshotJson("{\"frozenEvidence\":\"unchanged\"}").setStatus(status);
        row.setTenantId(1L);
        row.setCreateTime(LocalDateTime.of(2026, 12, 16, 16, 0).plusMinutes(id));
        if ("DONE".equals(status)) row.setCompletedBy(343L).setCompletedAt(row.getCreateTime()).setCompletionSourceId(176L);
        assertEquals(1, tasks.insert(row));
    }

    private List<Long> ids(List<MesActiveOrderHandoffTaskDO> rows) {
        return rows.stream().map(MesActiveOrderHandoffTaskDO::getId).toList();
    }

    public static int findInSet(String actor, String snapshot) {
        return snapshot == null ? 0 : Arrays.asList(snapshot.split(",", -1)).indexOf(actor) + 1;
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}))
    public static class BinaryCastForH2 implements Interceptor {
        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            var bound = ((StatementHandler) invocation.getTarget()).getBoundSql();
            ReflectionTestUtils.setField(bound, "sql", bound.getSql().replace(" AS BINARY)", " AS VARBINARY)"));
            return invocation.proceed();
        }
    }
}
