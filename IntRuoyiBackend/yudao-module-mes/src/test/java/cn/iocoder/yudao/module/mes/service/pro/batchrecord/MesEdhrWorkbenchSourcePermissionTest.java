package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.MesWorkbenchTodoMapper;
import cn.iocoder.yudao.module.mes.workbench.MesEdhrWorkbenchRow;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.workbench.QueryContext;
import cn.iocoder.yudao.module.system.api.workbench.WorkbenchFailure;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Executes the real mapped handoff FROM/WHERE on isolated H2 fixtures, without application startup. */
public class MesEdhrWorkbenchSourcePermissionTest {
    private static final String NS = "cn.iocoder.yudao.module.mes.dal.mysql.pro.MesWorkbenchTodoMapper.";
    private static final String EXPORT = "cn.iocoder.yudao.module.mes.workbench.MesProjectionExportMapper.exportHandoff";
    private Configuration configuration;

    @Test
    void completedPqcTasksAreExcludedBeforeCountPaginationAndIdentity() {
        for (String statement : List.of("countEdhr", "chunkEdhr", "identityEdhr")) {
            var args = new HashMap<String, Object>();
            args.put("q", query());
            args.put("after", null);
            args.put("fetchLimit", 101);
            args.put("businessId", "8");
            args.put("lockedBatchStatus", null);
            args.put("completedPqcTaskIds", java.util.Set.of(8L));
            String sql = configuration.getMappedStatement(NS + statement).getBoundSql(args).getSql();
            assertTrue(sql.contains("mes_pro_edhr_work_task.task_type != 'PQC_PRODUCTION_RELEASE'"));
            assertTrue(sql.contains("mes_pro_edhr_work_task.id NOT IN"));
            args.put("completedPqcTaskIds", java.util.Set.of());
            assertFalse(configuration.getMappedStatement(NS + statement).getBoundSql(args).getSql()
                    .contains("mes_pro_edhr_work_task.id NOT IN"));
        }
    }

    @BeforeEach
    void parseCurrentMapperSources() throws Exception {
        configuration = new Configuration();
        for (Path path : List.of(
                Path.of("../yudao-module-system/src/main/resources/mapper/profileworkbench/WorkbenchQuerySql.xml"),
                Path.of("src/main/resources/mapper/profileworkbench/MesWorkbenchTodoMapper.xml"),
                Path.of("src/main/resources/mapper/profileworkbench/MesProjectionExportMapper.xml"))) {
            try (var input = Files.newInputStream(path)) {
                new XMLMapperBuilder(input, configuration, path.toString(), configuration.getSqlFragments()).parse();
            }
        }
    }

    @Test
    void countPageIdentityAndProjectionUseTheSameInitialScopeForFormalAndSimulatedOrders() throws Exception {
        try (var db = fixtures()) {
            order(db, 10, 7, 100, "ACTIVE", 0);
            order(db, 20, 7, 200, "ACTIVE", 1);
            for (int simulated = 0; simulated <= 1; simulated++) {
                long base = simulated * 100;
                long active = simulated == 0 ? 10 : 20;
                long workOrder = simulated == 0 ? 100 : 200;
                inspection(db, base + 1, 7, active, workOrder, 1, 1, "2026-12-17", "FIRST", "PENDING");
                inspection(db, base + 2, 7, active, workOrder, 1, 1, "2026-12-17", "PATROL", "PENDING");
                inspection(db, base + 3, 7, active, workOrder, 1, 1, "2026-12-17", "FINAL", "PENDING");
                inspection(db, base + 4, 7, active, workOrder, 2, 1, "2026-12-17", "FIRST", "PENDING");
                inspection(db, base + 5, 7, active, workOrder, 1, 2, "2026-12-17", "FIRST", "PENDING");
                // Neither earliest ID nor earliest date defines the initial admission scope.
                inspection(db, base + 6, 7, active, workOrder, 1, 1, "2026-12-16", "FIRST", "PENDING");
                inspection(db, base + 7, 7, active, workOrder, 1, 1, "2026-12-18", "FIRST", "PENDING");
                for (int i = 1; i <= 7; i++) handoff(db, base + i, 7, active, workOrder, "PQC_HANDOFF", base + i);
            }
            assertEveryRead(db, List.of(1L, 2L, 3L, 101L, 102L, 103L));
        }
    }

    @Test
    void inspectionIdentityUsesFormalSourceTenantActiveCycleAndWorkOrder() throws Exception {
        try (var db = fixtures()) {
            order(db, 10, 7, 100, "ACTIVE", 0);
            inspection(db, 1, 7, 10, 100, 1, 1, "2026-12-17", "FIRST", "PENDING");
            inspection(db, 2, 8, 10, 100, 1, 1, "2026-12-17", "FIRST", "PENDING");
            inspection(db, 3, 7, 11, 100, 1, 1, "2026-12-17", "FIRST", "PENDING");
            inspection(db, 4, 7, 10, 101, 1, 1, "2026-12-17", "FIRST", "PENDING");
            for (int i = 1; i <= 5; i++) handoff(db, i, 7, 10, 100, "PQC_HANDOFF", i);
            handoff(db, 6, 7, 10, 101, "PQC_HANDOFF", 1);
            handoff(db, 7, 7, 10, 100, "PQC_HANDOFF", 1);
            update(db, "UPDATE mes_active_order_handoff_task SET source_id=999 WHERE id=7");
            handoff(db, 8, 7, 10, 100, "PQC_HANDOFF", 1);
            update(db, "UPDATE mes_active_order_handoff_task SET source_type='PROCESS_POOL_EVENT' WHERE id=8");
            // The source ID drives eligibility; the JSON snapshot only supplies display fields.
            handoff(db, 9, 7, 10, 100, "PQC_HANDOFF", 1);
            update(db, "UPDATE mes_active_order_handoff_task SET responsibility_snapshot_json='{}' WHERE id=9");
            assertEveryRead(db, List.of(1L, 9L));
        }
    }

    @Test
    void signedReturnsRequireInitialEventAndMatchingOrderWhileQaDutiesRemainIndependent() throws Exception {
        try (var db = fixtures()) {
            order(db, 10, 7, 100, "ACTIVE", 0);
            inspection(db, 1, 7, 10, 100, 2, 3, "2026-12-18", "PATROL", "SUBMITTED");
            handoff(db, 1, 7, 10, 100, "PQC_RETURN", 1);
            handoff(db, 2, 7, 10, 100, "PQC_RETURN", 999);
            // A return or production duty for another work order cannot be opened from this active order.
            handoff(db, 3, 7, 10, 101, "PQC_RETURN", 1);
            handoff(db, 4, 7, 10, 101, "PRODUCTION_HANDOFF", 999);
            handoff(db, 5, 7, 10, 101, "PRODUCTION_RETURN", 999);
            handoff(db, 6, 7, 10, 101, "QA_REVIEW", 999);
            handoff(db, 7, 7, 10, 101, "QA_DECISION_HANDOFF", 999);
            handoff(db, 8, 7, 10, 100, "PQC_REVIEW", 1);
            handoff(db, 9, 7, 10, 100, "PRODUCTION_REVIEW", 999);
            update(db, "UPDATE mes_active_order_handoff_task SET responsibility_snapshot_json='{}' WHERE id=2");
            inspection(db, 10, 7, 10, 100, 1, 1, "2026-12-17", "FIRST", "SUBMITTED");
            update(db, "UPDATE mes_pqc_inspection_task SET submitted_event_id=id");
            update(db, "INSERT INTO mes_pro_process_pool_event(id,tenant_id,work_order_id,feedback_source_id,"
                    + "feedback_source_type,event_type) SELECT id,tenant_id,work_order_id,id,'MES_PQC_INSPECTION_TASK',"
                    + "'PQC_INSPECTION' FROM mes_pqc_inspection_task");
            handoff(db, 10, 7, 10, 100, "PQC_RETURN", 10);
            handoff(db, 11, 7, 10, 100, "PRODUCTION_RETURN", 999);
            handoff(db, 12, 7, 10, 100, "PRODUCTION_HANDOFF", 999);
            assertEveryRead(db, List.of(6L, 7L, 10L, 11L, 12L));
            String projection = bound(EXPORT, parameters(query(), 1)).getSql();
            assertTrue(projection.contains("LEFT JOIN mes_pqc_inspection_task pt"));
            assertTrue(projection.contains("检验类型缺失，请核对记录"));
            assertTrue(projection.contains("轮次缺失"));
            assertFalse(projection.contains("$.activeOrderJoin"));
        }
    }

    @Test
    void currentStatusTenantAndFrozenCandidateOwnershipStillApplyToInitialHandoffs() throws Exception {
        try (var db = fixtures()) {
            order(db, 10, 7, 100, "ACTIVE", 0);
            order(db, 20, 7, 200, "CLOSED", 0);
            order(db, 30, 8, 300, "ACTIVE", 0);
            inspection(db, 1, 7, 10, 100, 1, 1, "2026-12-17", "FIRST", "PENDING");
            inspection(db, 2, 7, 10, 100, 1, 1, "2026-12-17", "FIRST", "SUBMITTED");
            inspection(db, 3, 7, 10, 100, 1, 1, "2026-12-17", "FIRST", "CANCELLED");
            for (int i = 1; i <= 3; i++) handoff(db, i, 7, 10, 100, "PQC_HANDOFF", i);
            for (int i = 4; i <= 8; i++) handoff(db, i, 7, 10, 100, "PQC_HANDOFF", 1);
            update(db, "UPDATE mes_active_order_handoff_task SET status='DONE' WHERE id=4");
            update(db, "UPDATE mes_active_order_handoff_task SET notification_only=1 WHERE id=5");
            update(db, "UPDATE mes_active_order_handoff_task SET deleted=1 WHERE id=6");
            update(db, "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='142' WHERE id=7");
            update(db, "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot=NULL WHERE id=8");
            handoff(db, 9, 7, 20, 200, "PQC_HANDOFF", 1);
            handoff(db, 10, 7, 30, 300, "PQC_HANDOFF", 1);
            handoff(db, 11, 8, 10, 100, "PQC_HANDOFF", 1);
            // Export has no personal candidate filter; the live reads and identity still do.
            assertPersonalReads(db, query(), List.of(1L));
            assertEquals(List.of(1L, 7L, 8L), ids(db, EXPORT, parameters(query(), 1)));
            var otherUser = query(); otherUser.setUserId(142L);
            assertPersonalReads(db, otherUser, List.of(7L));
        }
    }

    @Test
    void sourceKeepsFormalRouteIdentityForInitialTaskAndSignedCorrectionAndRejectsStaleIdentity() {
        var mapper = mock(MesWorkbenchTodoMapper.class);
        var permission = mock(PermissionApi.class);
        var source = new MesEdhrWorkbenchSource();
        ReflectionTestUtils.setField(source, "mapper", mapper);
        ReflectionTestUtils.setField(source, "releaseRehearsalService", mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService.class));
        ReflectionTestUtils.setField(source, "permissionApi", permission);
        when(permission.hasAnyPermissions(42L, "mes:pro-feedback:query", "mes:pro-edhr-work-task:query",
                "mes:pro-edhr-batch-execution:query", "mes:pro-process-pool-team-leader:query",
                "mes:pro-edhr-nonconformance-review:query")).thenReturn(true, false);
        assertTrue(source.isAuthorized(42, 7));
        assertFalse(source.isAuthorized(42, 7));
        var q = query();
        for (String type : List.of("PQC_HANDOFF", "PQC_RETURN")) {
            var row = new MesEdhrWorkbenchRow();
            row.setSourceId("EDHR_WORK_TASK"); row.setBusinessId("handoff:13");
            row.setTaskKey("EDHR_WORK_TASK:handoff:13"); row.setRowOrderKey("H00000000000000000013");
            row.setDomainTaskType(type); row.setBusinessScopeType("ACTIVE_ORDER_HANDOFF"); row.setBusinessScopeId("10");
            String sourceKey = type.equals("PQC_HANDOFF") ? "pqcTaskId" : "eventId";
            row.setActionUrl("/mes/pro/feedback/edhr-batch-pqc-fill?activeOrderId=10&" + sourceKey
                    + "=1&handoffTaskId=13&roundId=1&handoffType=" + type
                    + (type.equals("PQC_RETURN") ? "&returnTaskId=13&rejectedReviewId=1" : ""));
            row.setStatusLabel("工单冻结，暂不可处理");
            when(mapper.countEdhr(q, java.util.Set.of())).thenReturn(1L);
            when(mapper.chunkEdhr(q, null, 101, java.util.Set.of())).thenReturn(List.of(row));
            when(mapper.identityHandoff(q, 13)).thenReturn(List.of(row));
            assertEquals(1L, source.count(q));
            var listed = source.readChunk(q, null, 100).rows().get(0);
            var identity = source.resolveVisibilityIdentity(q, "handoff:13");
            assertEquals(listed.getAction(), identity.getAction());
            assertEquals("mes.edhr.open", identity.getAction().actionKind());
            assertEquals("handoff:13", identity.getAction().payload().get("id"));
            assertEquals(type, identity.getAction().payload().get("taskType"));
            assertEquals("10", identity.getAction().payload().get("businessScopeId"));
            assertEquals(row.getActionUrl(), identity.getAction().payload().get("actionUrl"));
            assertTrue(identity.getAction().payload().get("blockedReason").contains("冻结"));
        }
        when(mapper.identityHandoff(q, 13)).thenReturn(List.of());
        var failure = assertThrows(ServiceException.class, () -> source.resolveVisibilityIdentity(q, "handoff:13"));
        assertEquals(WorkbenchFailure.TASK_NOT_ELIGIBLE.exception().getCode(), failure.getCode());
        when(mapper.countEdhr(q, java.util.Set.of())).thenReturn(null);
        assertThrows(ServiceException.class, () -> source.count(q));
        when(mapper.chunkEdhr(q, null, 101, java.util.Set.of())).thenThrow(new IllegalStateException("inspection source unavailable"));
        assertThrows(IllegalStateException.class, () -> source.readChunk(q, null, 100));
        verify(mapper, never()).identityEdhr(any(), anyString(), any(), anySet());
        verify(mapper, never()).lockEdhrIdentity(any(), anyLong());
    }

    @Test void revokedPermissionKeepsTaskAndSqlStatusButBlocksItsAction() {
        var mapper = mock(MesWorkbenchTodoMapper.class);
        var permission = mock(MesDeviationTaskPermissionService.class);
        var source = new MesDeviationWorkbenchSource();
        ReflectionTestUtils.setField(source, "mapper", mapper);
        ReflectionTestUtils.setField(source, "taskPermissionService", permission);
        var query = new QueryContext();
        query.setTenantId(71L); query.setUserId(201L); query.setVisibility("visible"); query.freezeVisibility(1L);
        var row = new MesEdhrWorkbenchRow();
        row.setSourceId("EDHR_DEVIATION_TASK"); row.setBusinessId("13"); row.setTaskKey("EDHR_DEVIATION_TASK:13");
        row.setRowOrderKey("00000000000000000013"); row.setDomainTaskType("DEVIATION_SIGN");
        row.setSignatureCellKey("PREPARER"); row.setStatusLabel("待处理");
        when(mapper.chunkDeviation(query, null, 101)).thenReturn(List.of(row));
        when(permission.isDeviationTask("DEVIATION_SIGN")).thenReturn(true);
        when(permission.blockedReason(71L, 201L, "DEVIATION_SIGN", "PREPARER")).thenReturn("当前账号已无此偏差职责的办理权限");
        var rows = source.readChunk(query, null, 100).rows();
        assertEquals(1, rows.size());
        assertEquals("待处理", rows.get(0).getStatusLabel());
        assertEquals("当前账号已无此偏差职责的办理权限", rows.get(0).getAction().payload().get("blockedReason"));
        assertEquals("13", rows.get(0).getAction().payload().get("id"));
    }

    private QueryContext query() {
        var q = new QueryContext();
        q.setTenantId(7L); q.setUserId(42L); q.setVisibility("visible"); q.freezeVisibility(1);
        return q;
    }

    private Map<String, Object> parameters(QueryContext q, long id) {
        var p = new HashMap<String, Object>();
        p.put("q", q); p.put("after", null); p.put("fetchLimit", 101); p.put("id", id);
        return p;
    }

    private BoundSql bound(String statement, Map<String, Object> parameters) {
        return configuration.getMappedStatement(statement).getBoundSql(parameters);
    }

    private void assertEveryRead(Connection db, List<Long> expected) throws Exception {
        assertPersonalReads(db, query(), expected);
        assertEquals(expected, ids(db, EXPORT, parameters(query(), 1)), "projection");
    }

    private void assertPersonalReads(Connection db, QueryContext q, List<Long> expected) throws Exception {
        for (String visibility : List.of("visible", "hidden", "all")) {
            QueryContext partition = q.partition(visibility.equals("all") ? null : visibility);
            assertEquals(expected, ids(db, NS + "countEdhr", parameters(partition, 1)), "count base / " + visibility);
            assertEquals(expected, ids(db, NS + "chunkEdhr", parameters(partition, 1)), "page base / " + visibility);
        }
        try (var statement = db.createStatement(); var rows = statement.executeQuery("SELECT id FROM mes_active_order_handoff_task")) {
            while (rows.next()) {
                long id = rows.getLong(1);
                assertEquals(expected.contains(id) ? List.of(id) : List.of(),
                        ids(db, NS + "identityHandoff", parameters(q, id)), "identity / " + id);
            }
        }
    }

    /** Keep the original JOIN/WHERE and bound parameters; remove only MySQL-specific display projection and outer paging. */
    private List<Long> ids(Connection db, String statement, Map<String, Object> parameters) throws Exception {
        BoundSql bound = bound(statement, parameters);
        String sql = bound.getSql();
        int from = sql.indexOf("FROM mes_active_order_handoff_task h");
        assertTrue(from >= 0, statement);
        int depth = 0, end = sql.length();
        boolean quoted = false;
        for (int i = from; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (ch == '\'') {
                if (quoted && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') { i++; continue; }
                quoted = !quoted;
            } else if (!quoted && ch == '(') depth++;
            else if (!quoted && ch == ')' && --depth < 0) { end = i; break; }
        }
        String membership = sql.substring(from, end).replaceFirst("\\s+FOR UPDATE\\s*$", "");
        // H2's unsized BINARY truncates both PROCESS_POOL_EVENT and PQC_INSPECTION_TASK to 'P'.
        // VARBINARY preserves the full byte sequence compared by MySQL CAST(... AS BINARY).
        membership = membership.replace(" AS BINARY)", " AS VARBINARY)");
        int parameterOffset = (int) sql.substring(0, from).chars().filter(ch -> ch == '?').count();
        int parameterCount = (int) membership.chars().filter(ch -> ch == '?').count();
        var result = new ArrayList<Long>();
        try (var query = db.prepareStatement("SELECT h.id " + membership + " ORDER BY h.id")) {
            var values = configuration.newMetaObject(parameters);
            for (int i = 0; i < parameterCount; i++) {
                String name = bound.getParameterMappings().get(parameterOffset + i).getProperty();
                query.setObject(i + 1, values.getValue(name));
            }
            try (var rows = query.executeQuery()) { while (rows.next()) result.add(rows.getLong(1)); }
        }
        return result;
    }

    private Connection fixtures() throws Exception {
        var db = DriverManager.getConnection("jdbc:h2:mem:initial_workbench_" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        update(db, "CREATE ALIAS JSON_EXTRACT FOR '" + getClass().getName() + ".jsonExtract'");
        update(db, "CREATE ALIAS JSON_UNQUOTE FOR '" + getClass().getName() + ".jsonUnquote'");
        update(db, "CREATE ALIAS FIND_IN_SET FOR '" + getClass().getName() + ".findInSet'");
        update(db, "CREATE TABLE mes_active_order_handoff_task(id BIGINT, tenant_id BIGINT, active_order_id BIGINT,"
                + " work_order_id BIGINT, task_type VARCHAR(64), source_type VARCHAR(64), source_id BIGINT,"
                + " responsibility_snapshot_json VARCHAR(2000), candidate_user_snapshot VARCHAR(100), status VARCHAR(16),"
                + " notification_only INT DEFAULT 0, deleted INT DEFAULT 0, due_time TIMESTAMP, reason VARCHAR(2000), create_time TIMESTAMP)");
        update(db, "CREATE TABLE mes_pqc_inspection_task(id BIGINT,superseded INT NOT NULL DEFAULT 0, tenant_id BIGINT, active_order_id BIGINT,"
                + " work_order_id BIGINT, inspection_group_no INT, round_no INT, business_date DATE, inspection_type VARCHAR(16),"
                + " task_status VARCHAR(16), submitted_event_id BIGINT, qa_process_id BIGINT, regulation_version_id BIGINT, deleted INT DEFAULT 0)");
        update(db, "CREATE TABLE mes_pro_process_pool_event(id BIGINT, tenant_id BIGINT, work_order_id BIGINT,"
                + " feedback_source_id BIGINT, feedback_source_type VARCHAR(64), event_type VARCHAR(64), deleted INT DEFAULT 0)");
        update(db, "CREATE TABLE mes_qa_inspection_regulation_process(id BIGINT, regulation_version_id BIGINT, tenant_id BIGINT, deleted INT)");
        update(db, "CREATE TABLE mes_pro_process_pool_active_order(id BIGINT, tenant_id BIGINT, work_order_id BIGINT,"
                + " active_status VARCHAR(16), joined_at TIMESTAMP, simulated INT, deleted INT DEFAULT 0,"
                + " business_status VARCHAR(32) DEFAULT 'IN_PROGRESS', release_decision_id BIGINT, released_at TIMESTAMP)");
        update(db, "CREATE TABLE mes_pro_process_pool_active_order_release_application(tenant_id BIGINT,"
                + " active_order_id BIGINT, release_transaction_id BIGINT, deleted INT DEFAULT 0)");
        update(db, "CREATE TABLE mes_pro_edhr_release_transaction(id BIGINT, tenant_id BIGINT,"
                + " release_status VARCHAR(32), deleted INT DEFAULT 0)");
        update(db, "CREATE TABLE mes_pro_work_order(id BIGINT, tenant_id BIGINT, deleted INT DEFAULT 0, temporary_frozen INT DEFAULT 0)");
        update(db, "CREATE TABLE mes_pro_edhr_nonconformance_review(id BIGINT, tenant_id BIGINT, deleted INT DEFAULT 0,"
                + " review_status VARCHAR(32), disposition VARCHAR(32), work_order_id BIGINT, active_order_id BIGINT, source_type VARCHAR(64))");
        return db;
    }

    private void order(Connection db, long id, long tenant, long workOrder, String status, int simulated) throws Exception {
        update(db, "INSERT INTO mes_pro_process_pool_active_order(id,tenant_id,work_order_id,active_status,joined_at,simulated)"
                + " VALUES(?,?,?,?,TIMESTAMP '2026-12-17 16:45:00',?)", id, tenant, workOrder, status, simulated);
        update(db, "INSERT INTO mes_pro_work_order(id,tenant_id) VALUES(?,?)", workOrder, tenant);
    }

    private void inspection(Connection db, long id, long tenant, long active, long workOrder, int group, int round,
                            String date, String type, String status) throws Exception {
        update(db, "INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,work_order_id,inspection_group_no,round_no,"
                + "business_date,inspection_type,task_status) VALUES(?,?,?,?,?,?,?,?,?)",
                id, tenant, active, workOrder, group, round, java.sql.Date.valueOf(date), type, status);
    }

    private void handoff(Connection db, long id, long tenant, long active, long workOrder, String type, long inspection) throws Exception {
        update(db, "INSERT INTO mes_active_order_handoff_task(id,tenant_id,active_order_id,work_order_id,task_type,source_type,"
                + "source_id,responsibility_snapshot_json,candidate_user_snapshot,status,create_time) VALUES(?,?,?,?,?,?,?,?,?,'TODO',TIMESTAMP '2026-12-17 16:45:00')",
                id, tenant, active, workOrder, type, type.equals("PQC_HANDOFF") ? "PQC_INSPECTION_TASK" : "PROCESS_POOL_EVENT",
                inspection, "{\"pqcTaskId\":" + inspection + "}", "42,43");
    }

    private void update(Connection db, String sql, Object... values) throws Exception {
        try (var statement = db.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            statement.executeUpdate();
        }
    }

    public static String jsonExtract(String json, String path) {
        if (json == null) return null;
        var node = JsonUtils.parseTree(json).path(path.substring(2));
        return node.isMissingNode() || node.isNull() ? null : node.asText();
    }

    public static String jsonUnquote(String value) { return value; }

    public static Integer findInSet(String value, String candidates) {
        if (value == null || candidates == null) return null;
        return List.of(candidates.split(",", -1)).indexOf(value) + 1;
    }
}
