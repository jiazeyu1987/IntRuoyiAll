package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper;
import cn.iocoder.yudao.module.mes.service.pro.MesSa36Sa38MapperFixture;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffDeliveryDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.message.NotifyMessageMyPageReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyMessageDO;
import cn.iocoder.yudao.module.system.dal.mysql.notify.NotifyMessageMapper;
import cn.iocoder.yudao.module.system.service.notify.NotifyMessageServiceImpl;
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
import static org.mockito.Mockito.*;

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
        executionTables(fixture);
        fixture.jdbc.execute("CREATE ALIAS FIND_IN_SET FOR '"
                + getClass().getName() + ".findInSet'");
        fixture.register(MesActiveOrderHandoffTaskMapper.class, NotifyMessageMapper.class);
        // Local H2 dialect only: MySQL's unbounded BINARY cast must not become H2 BINARY(1).
        var configuration = (MybatisConfiguration) ReflectionTestUtils.getField(fixture, "configuration");
        assertNotNull(configuration);
        configuration.addInterceptor(new BinaryCastForH2());
        tasks = fixture.mapper(MesActiveOrderHandoffTaskMapper.class);
    }

    static void executionTables(MesSa36Sa38MapperFixture fixture) {
        fixture.table(MesPqcInspectionTaskDO.class, "mes_pqc_inspection_task");
        fixture.table(MesProcessPoolActiveOrderDO.class, "mes_pro_process_pool_active_order");
        fixture.jdbc.execute("CREATE TABLE mes_pro_process_pool_event(id BIGINT, tenant_id BIGINT, work_order_id BIGINT, event_type VARCHAR, feedback_source_type VARCHAR, feedback_source_id BIGINT, deleted INT)");
        fixture.jdbc.execute("CREATE TABLE mes_pro_process_pool_active_order_release_application(active_order_id BIGINT, tenant_id BIGINT, release_transaction_id BIGINT, deleted INT)");
        fixture.jdbc.execute("CREATE TABLE mes_pro_edhr_release_transaction(id BIGINT, tenant_id BIGINT, release_status VARCHAR, deleted INT)");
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
        inspection(63L, 413L, 1L, 1, 1, JOIN_DAY);
        submitted(63, 176);
        submitted(56, 177);
        handoff(19, 177, "PQC_RETURN", "TODO");
        handoff(20, 176, "PQC_RETURN", "TODO");
        handoff(21, 56, "PRODUCTION_RETURN", "TODO");
        handoff(22, 176, "PQC_REVIEW", "TODO");
        handoff(23, 56, "PQC_HANDOFF", "DONE");
        handoff(24, 56, "PQC_HANDOFF", "CANCELED");

        var before = fixture.jdbc.queryForList("SELECT * FROM mes_active_order_handoff_task ORDER BY id");
        var sourcesBefore = fixture.jdbc.queryForList("SELECT * FROM mes_pqc_inspection_task ORDER BY id");
        for (boolean global : List.of(false, true)) {
            var prefix = tasks.selectApprovalCenterPrefix(1L, 343L, global, false, null, 1, null);
            assertEquals(2L, prefix.getTotal());
            assertEquals(List.of(21L), ids(prefix.getList()));
            var middle = tasks.selectApprovalCenterWindow(1L, 343L, global, false, null, 1, 1, null);
            assertEquals(2L, middle.getTotal());
            assertEquals(List.of(20L), ids(middle.getList()));
            var last = tasks.selectApprovalCenterWindow(1L, 343L, global, false, null, 2, 1, null);
            assertTrue(last.getList().isEmpty());
            var countOnly = tasks.selectApprovalCenterPrefix(1L, 343L, global, false, null, 0, null);
            assertEquals(2L, countOnly.getTotal());
            assertTrue(countOnly.getList().isEmpty());
            var beyond = tasks.selectApprovalCenterWindow(1L, 343L, global, false, null, 3, 1, null);
            assertEquals(2L, beyond.getTotal());
            assertTrue(beyond.getList().isEmpty());
            var keyword = tasks.selectApprovalCenterPrefix(1L, 343L, global, false, "PQC检验接手", 10, null);
            assertEquals(0L, keyword.getTotal());
            assertTrue(keyword.getList().isEmpty());
            var done = tasks.selectApprovalCenterPrefix(1L, 343L, global, true, null, 10, null);
            assertEquals(1L, done.getTotal());
            assertEquals(List.of(23L), ids(done.getList()));
        }
        assertEquals(List.of(24L, 23L, 22L, 21L, 20L, 1L), ids(tasks.own(1L, 343L)));
        assertEquals(List.of(24L, 23L, 19L, 8L, 7L, 6L, 5L, 4L, 3L, 2L), ids(tasks.ownHistory(1L, 343L)));
        assertTrue(tasks.isCurrentTodo(1L, 1L));
        assertFalse(tasks.isCurrentTodo(1L, 2L));
        assertEquals(before, fixture.jdbc.queryForList("SELECT * FROM mes_active_order_handoff_task ORDER BY id"));
        assertEquals(sourcesBefore, fixture.jdbc.queryForList("SELECT * FROM mes_pqc_inspection_task ORDER BY id"));
    }

    @Test
    void manualDayEntersPersonalWorkButOnlyItsReturnEntersPendingApprovals() {
        order(413L, 1L, false);
        inspection(55L, 413L, 1L, 1, 1, JOIN_DAY.plusDays(1));
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET daily_production_quantity=5000,inspection_type='PATROL' WHERE id=55");
        handoff(1, 55, "PQC_HANDOFF", "TODO");
        assertTrue(tasks.isCurrentTodo(1L, 1L));
        assertEquals(List.of(1L), ids(tasks.own(1L, 343L)));
        assertEquals(0L, tasks.selectApprovalCenterPrefix(1L, 343L, false, false, null, 10, null).getTotal());
        submitted(55, 176);
        handoff(20, 176, "PQC_RETURN", "TODO");
        handoff(21, 176, "PQC_REVIEW", "TODO");
        assertFalse(tasks.isCurrentTodo(1L, 1L));
        assertTrue(tasks.isCurrentTodo(1L, 21L));
        assertEquals(List.of(20L), ids(tasks.selectApprovalCenterPrefix(1L, 343L, false, false, null, 10, null).getList()));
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
        assertEquals(List.of(20L), ids(tasks.own(1L, 343L)));
        assertEquals(List.of(21L, 20L, 5L, 4L, 3L, 2L, 1L), ids(tasks.ownHistory(1L, 343L)));
        for (long id = 1; id <= 5; id++) assertFalse(tasks.isCurrentTodo(1L, id));
        assertFalse(tasks.isCurrentTodo(2L, 1L));
        assertEquals(List.of(), ids(tasks.selectApprovalCenterPrefix(1L, 343L, false, false, null, 10, null).getList()));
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
        assertFalse(tasks.isCurrentTodo(1L, 1L));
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
        assertEquals(List.of(20L, 1L), ids(tasks.own(1L, 343L)));
        var todo = tasks.selectApprovalCenterPrefix(1L, 343L, false, false, null, 10, null);
        assertEquals(0L, todo.getTotal());
        assertTrue(todo.getList().isEmpty());
        assertEquals(List.of(20L), ids(tasks.selectApprovalCenterPrefix(1L, 343L, false, true, null, 10, null).getList()));
        assertTrue(tasks.isCurrentTodo(1L, 1L));
        for (long id = 2; id <= 8; id++) assertFalse(tasks.isCurrentTodo(1L, id));
        // Matching the inspection alone is insufficient when the active order belongs to another work order.
        fixture.jdbc.update("UPDATE mes_pro_process_pool_active_order SET work_order_id=275 WHERE id=413");
        assertEquals(List.of(20L), ids(tasks.own(1L, 343L)));
        assertFalse(tasks.isCurrentTodo(1L, 1L));
        assertEquals(0L, tasks.selectApprovalCenterPrefix(1L, 343L, true, false, null, 10, null).getTotal());
    }

    @ParameterizedTest
    @ValueSource(strings = {"business_status='COMPLETED'", "business_status='RELEASED'", "release_decision_id=900", "released_at=CURRENT_TIMESTAMP"})
    void executionExitKeepsHistoryAndQaWork(String evidence) {
        order(413L, 1L, false);
        handoff(1, 1, "PRODUCTION_RETURN", "TODO");
        handoff(2, 2, "QA_REVIEW", "TODO");
        handoff(3, 3, "QA_DECISION_HANDOFF", "TODO");
        handoff(4, 4, "PRODUCTION_HANDOFF", "DONE");
        fixture.jdbc.update("UPDATE mes_pro_process_pool_active_order SET " + evidence);
        assertEquals(List.of(4L, 3L, 2L), ids(tasks.own(1L, 343L)));
        assertEquals(List.of(4L, 1L), ids(tasks.ownHistory(1L, 343L)));
        assertEquals(List.of(2L), ids(tasks.selectApprovalCenterPrefix(1L, 343L, false, false, null, 10, null).getList()));
        assertFalse(tasks.isCurrentTodo(1L, 1L));
        assertEquals("TODO", tasks.selectById(1L).getStatus());
        assertEquals(176L, tasks.selectById(4L).getCompletionSourceId());
    }

    @Test
    void onlyMatchingLiveSubmissionCanReturnOrReviewAndRevocationRestoresOnlyPendingWork() {
        order(413L, 1L, false);
        inspection(55L, 413L, 1L, 1, 1, JOIN_DAY);
        submitted(55, 176);
        handoff(1, 176, "PQC_REVIEW", "TODO");
        handoff(2, 176, "PQC_RETURN", "TODO");
        handoff(3, 176, "PQC_REVIEW", "CANCELED");
        fixture.jdbc.update("UPDATE mes_active_order_handoff_task SET source_type='PROCESS_POOL_EVENT_SIGNED_REVISION',round_id=800 WHERE id=1");
        assertTrue(tasks.isCurrentTodo(1L, 1L));
        assertTrue(tasks.isCurrentTodo(1L, 2L));
        fixture.jdbc.update("UPDATE mes_pro_process_pool_event SET feedback_source_id=56");
        assertFalse(tasks.isCurrentTodo(1L, 1L));
        fixture.jdbc.update("UPDATE mes_pro_process_pool_event SET feedback_source_id=55");
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET task_status='CANCELLED'");
        assertFalse(tasks.isCurrentTodo(1L, 2L));
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET task_status='SUBMITTED'");
        fixture.jdbc.update("INSERT INTO mes_pro_process_pool_active_order_release_application VALUES(413,1,999,0)");
        fixture.jdbc.update("INSERT INTO mes_pro_edhr_release_transaction VALUES(999,1,'RELEASED',0)");
        assertFalse(tasks.isCurrentTodo(1L, 1L));
        fixture.jdbc.update("UPDATE mes_pro_edhr_release_transaction SET release_status='REVOKED'");
        assertTrue(tasks.isCurrentTodo(1L, 1L));
        assertFalse(tasks.isCurrentTodo(1L, 3L));
    }

    @Test
    void completionCancelsOnlyPendingExecutionRowsAndAuditsReceiptWithoutInventingApproval() {
        var service = new MesActiveOrderHandoffService();
        var audit = mock(MesActiveOrderHandoffAudit.class);
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        ReflectionTestUtils.setField(service, "audit", audit);
        ReflectionTestUtils.setField(service, "tasks", tasks);
        ReflectionTestUtils.setField(service, "orders", orders);
        var order = new MesProcessPoolActiveOrderDO().setId(413L).setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE");
        order.setTenantId(1L);
        when(orders.selectByIdForUpdate(413L)).thenReturn(order);
        var types = List.of("PQC_REVIEW", "PQC_RETURN", "PQC_HANDOFF", "PRODUCTION_HANDOFF", "PRODUCTION_REVIEW", "PRODUCTION_RETURN");
        for (int i = 0; i < types.size(); i++) handoff(i + 1, 176 + i, types.get(i), "TODO");
        handoff(7, 91, "QA_REVIEW", "TODO");
        handoff(8, 91, "QA_DECISION_HANDOFF", "TODO");
        handoff(9, 176, "PQC_REVIEW", "DONE");
        handoff(10, 177, "PQC_REVIEW", "TODO");
        fixture.jdbc.update("UPDATE mes_active_order_handoff_task SET active_order_id=414 WHERE id=10");
        assertThrows(RuntimeException.class, () -> service.executionCompleted(413L, 341L, 900L));
        order.setBusinessStatus("COMPLETED");
        assertThrows(RuntimeException.class, () -> service.executionCompleted(413L, 341L, null));
        service.executionCompleted(413L, 341L, 900L);
        service.executionCompleted(413L, 341L, 900L);
        for (long i = 1; i <= 6; i++) {
            var closed = tasks.selectById(i);
            assertEquals("CANCELED", closed.getStatus());
            assertEquals(341L, closed.getCompletedBy());
            assertEquals(900L, closed.getCompletionSourceId());
            assertNotNull(closed.getCompletedAt());
            assertEquals(1, closed.getRowVersion());
            assertEquals(175 + i, closed.getSourceId());
            assertEquals("343", closed.getCandidateUserSnapshot());
        }
        verify(audit, times(6)).append(eq("task-closed"), anyString(), eq("MES_HANDOFF_TASK"), anyLong(), eq(1),
                any(), any(), contains("完工回执：900"));
        for (long id : List.of(7L, 8L, 10L)) assertEquals("TODO", tasks.selectById(id).getStatus());
        assertEquals("DONE", tasks.selectById(9L).getStatus());
        assertEquals(176L, tasks.selectById(9L).getCompletionSourceId());
    }

    @Test
    void unreadFilterRequiresExactTemplateTenantRecipientAndDeliveryAndNeverChangesReadFacts() throws Exception {
        fixture.table(NotifyMessageDO.class, "system_tenant_notify_message");
        fixture.table(MesActiveOrderHandoffDeliveryDO.class, "mes_active_order_handoff_delivery");
        var messages = new NotifyMessageServiceImpl();
        ReflectionTestUtils.setField(messages, "notifyMessageMapper", fixture.mapper(NotifyMessageMapper.class));
        var beans = new org.springframework.beans.factory.support.DefaultListableBeanFactory();
        beans.registerSingleton("handoffFilter", new MesHandoffUnreadFilter());
        ReflectionTestUtils.invokeMethod(messages, "configureUnreadFilters", beans.getBeanProvider(NotifyMessageMapper.UnreadFilter.class));
        order(413L, 1L, false);
        handoff(1, 413, "PRODUCTION_HANDOFF", "TODO");
        handoff(2, 91, "QA_REVIEW", "TODO");
        handoff(3, 177, "PQC_RETURN", "TODO"); // missing formal task, not actionable
        handoff(4, 413, "PRODUCTION_HANDOFF", "CANCELED");
        String template = MesActiveOrderHandoffContract.TEMPLATE;
        for (int id = 1; id <= 9; id++) {
            String code = switch (id) { case 1 -> "GENERAL_NOTICE"; case 2 -> "PQC_RELEASE"; default -> template; };
            fixture.jdbc.update("INSERT INTO system_tenant_notify_message(id,tenant_id,user_id,user_type,business_key,template_code,read_status) VALUES(?,1,343,2,?,?,FALSE)", id, "k" + id, code);
            if (id == 3) continue; // template alone is not a task link
            int task = switch (id) { case 4 -> 2; case 7 -> 1; case 8 -> 3; default -> 4; };
            fixture.jdbc.update("INSERT INTO mes_active_order_handoff_delivery(id,tenant_id,user_id,business_key,handoff_task_id) VALUES(?,?,?,?,?)",
                    id, id == 5 ? 2 : 1, id == 6 ? 344 : 343, "k" + id, task);
        }
        assertEquals(7L, messages.getUnreadNotifyMessageCount(343L, 2));
        try (var ignored = fixture.enableBatchPersistence()) { // limitN resolves the dialect from the Spring data source.
            assertEquals(List.of(7L, 6L), messages.getUnreadNotifyMessageList(343L, 2, 2).stream().map(NotifyMessageDO::getId).toList());
        }
        fixture.jdbc.update("UPDATE mes_pro_process_pool_active_order SET business_status='COMPLETED'");
        assertEquals(6L, messages.getUnreadNotifyMessageCount(343L, 2));
        var req = new NotifyMessageMyPageReqVO();
        req.setPageSize(cn.iocoder.yudao.framework.common.pojo.PageParam.PAGE_SIZE_NONE);
        req.setReadStatus(false);
        assertEquals(List.of(6L, 5L, 4L, 3L, 2L, 1L), messages.getMyMyNotifyMessagePage(req, 343L, 2).getList().stream().map(NotifyMessageDO::getId).toList());
        req.setReadStatus(null);
        assertEquals(9L, messages.getMyMyNotifyMessagePage(req, 343L, 2).getTotal());
        assertEquals(9, fixture.jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message WHERE read_status=FALSE", Integer.class));
    }

    private void submitted(long task, long event) {
        fixture.jdbc.update("UPDATE mes_pqc_inspection_task SET task_status='SUBMITTED',submitted_event_id=? WHERE id=?", event, task);
        fixture.jdbc.update("INSERT INTO mes_pro_process_pool_event VALUES(?,1,274,'PQC_INSPECTION','MES_PQC_INSPECTION_TASK',?,0)", event, task);
    }

    private void order(long id, long tenant, boolean simulated) {
        fixture.jdbc.update("INSERT INTO mes_pro_process_pool_active_order(id,tenant_id,work_order_id,active_status,business_status,simulated,joined_at,deleted) VALUES(?,?,274,'ACTIVE','ACTIVE',?,?,FALSE)",
                id, tenant, simulated, JOIN_DAY.atTime(15, 30));
    }

    private void inspection(long id, long order, long tenant, Integer group, Integer round, LocalDate day) {
        fixture.jdbc.update("INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,work_order_id,task_status,inspection_group_no,round_no,business_date,deleted) VALUES(?,?,?,274,'PENDING',?,?,?,FALSE)",
                id, tenant, order, group, round, day);
    }

    private void handoff(long id, long source, String type, String status) {
        var row = new MesActiveOrderHandoffTaskDO().setId(id).setActiveOrderId(413L).setWorkOrderId(274L)
                .setTaskType(type).setSourceType("PQC_HANDOFF".equals(type) ? "PQC_INSPECTION_TASK" : "PROCESS_POOL_EVENT")
                .setSourceId(source).setRoundId(source).setCandidateUserSnapshot("343").setNotificationOnly(false).setRowVersion(0)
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
