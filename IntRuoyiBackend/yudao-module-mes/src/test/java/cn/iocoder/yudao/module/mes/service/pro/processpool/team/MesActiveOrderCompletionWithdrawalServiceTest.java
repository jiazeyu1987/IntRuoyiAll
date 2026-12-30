package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesActiveOrderCompletionWithdrawalServiceTest {
    private static final String APP = "mes_pro_process_pool_active_order_release_application";
    private static final String ORDER = "mes_pro_process_pool_active_order";
    private static final String RECEIPT = ORDER + "_completion_receipt";
    private static final String FILL = ORDER + "_completion_backfill";
    private static final String BATCH = "mes_pro_edhr_batch_execution";
    private static final String PROCESS = "mes_pro_process_pool_order_process_completion";
    private final MesProEdhrWorkTaskService tasks = mock(MesProEdhrWorkTaskService.class);
    private final MesActiveOrderHandoffService handoffs = mock(MesActiveOrderHandoffService.class);
    private final GxpAuditService audit = mock(GxpAuditService.class);
    private final MesReleaseRehearsalService signatures = mock(MesReleaseRehearsalService.class);
    private final MesTeamLeaderActiveOrderCompletionProgress progress = new MesTeamLeaderActiveOrderCompletionProgress()
            .setProductionProgressPercent(BigDecimal.valueOf(100)).setInspectionProgressPercent(new BigDecimal("17.8"));
    private final MesProcessPoolActiveOrderReleaseApplicationDO app = new MesProcessPoolActiveOrderReleaseApplicationDO()
            .setId(51L).setActiveOrderId(11L).setWorkOrderId(21L).setAppliedBy(7L).setBatchExecutionId(41L)
            .setBatchCode("B").setRouteId(22L).setRouteVersionId(23L).setPqcReleaseWorkTaskId(61L)
            .setApplicationStatus("PQC_RELEASE_PENDING").setSourceSnapshotHash("a".repeat(64)).setVersion(2);
    private final MesProcessPoolActiveOrderCompletionReceiptDO receipt = MesProcessPoolActiveOrderCompletionReceiptDO.builder()
            .id(31L).activeOrderId(11L).workOrderId(21L).routeId(22L).routeVersionId(23L).batchCode("B")
            .completedVersion(4).completedBy(7L).completedAt(LocalDateTime.now()).receiptStatus("BACKFILL_SUCCEEDED")
            .batchRecordId(71L).processInspectionId(72L).formalSourceSnapshotJson("""
                    {"confirmIncompleteProgress":true,"orderExceptions":[{"code":"PQC_INCOMPLETE","message":"检验17.8%"}],
                    "completions":[{"id":81}]}
                    """).build();
    private MesActiveOrderCompletionWithdrawalService service;
    private MesCompletionWithdrawalMapper changes;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications = mock(MesProcessPoolActiveOrderReleaseApplicationMapper.class);
    private JdbcTemplate db;

    @BeforeEach
    void setUp() throws Exception {
        TenantContextHolder.setTenantId(1L);
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        db = new JdbcTemplate(ds);
        schema();
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(ds);
        var sessions = factory.getObject();
        sessions.getConfiguration().addMapper(MesCompletionWithdrawalMapper.class);
        changes = new SqlSessionTemplate(sessions).getMapper(MesCompletionWithdrawalMapper.class);
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        var workOrders = mock(MesProWorkOrderMapper.class);
        var receipts = mock(MesProcessPoolActiveOrderCompletionReceiptMapper.class);
        var batches = mock(MesProEdhrBatchExecutionMapper.class);
        var progressPort = mock(MesTeamLeaderActiveOrderCompletionProgressPort.class);
        var states = mock(MesReleaseAffectedStateCollector.class);
        var order = new MesProcessPoolActiveOrderDO().setId(11L).setWorkOrderId(21L).setLeaderUserId(7L)
                .setRouteId(22L).setRouteVersionId(23L).setActiveStatus("ACTIVE").setBusinessStatus("COMPLETED").setVersion(4);
        order.setTenantId(1L);
        var work = MesProWorkOrderDO.builder().id(21L).batchCode("B")
                .status(MesProWorkOrderStatusEnum.CONFIRMED.getStatus()).build();
        work.setTenantId(1L);
        app.setTenantId(1L);
        receipt.setTenantId(1L);
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        when(applications.selectById(51L)).thenReturn(app);
        when(applications.selectListByActiveOrderIdsForUpdate(List.of(11L))).thenReturn(List.of(app));
        when(orders.selectByIdForUpdate(11L)).thenReturn(order);
        when(workOrders.selectByIdForUpdate(21L)).thenReturn(work);
        when(batches.selectByTenantIdAndIdForUpdate(1L, 41L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(41L).setTenantId(1L).setWorkOrderId(21L).setRouteId(22L).setRouteVersionId(23L).setBatchCode("B"));
        when(receipts.selectByActiveOrderIdForUpdate(11L)).thenReturn(receipt);
        when(progressPort.read(7L, order)).thenReturn(progress);
        when(states.completionBatchId(31L)).thenReturn(41L);
        var target = new MesActiveOrderCompletionWithdrawalService(applications, orders, workOrders, batches, receipts,
                changes, progressPort, tasks, handoffs, mock(MesProEdhrNonconformanceReviewService.class), signatures,
                mock(MesPackagingLeaderAccess.class), mock(ApprovalAuthorityApi.class), audit, states,
                mock(MesActiveOrderActionLog.class));
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds), new AnnotationTransactionAttributeSource()));
        service = (MesActiveOrderCompletionWithdrawalService) proxy.getProxy();
    }

    @AfterEach
    void close() throws java.sql.SQLException {
        TenantContextHolder.clear();
        try (var connection = db.getDataSource().getConnection();
             var statement = connection.createStatement()) {
            statement.execute("SHUTDOWN");
        }
    }

    private void withdraw() {
        service.withdraw(7L, 11L, 51L, 2, "  误点完工  ");
    }

    @Test
    void restoresIncompleteOrderAndKeepsEvidenceWithoutBlockingNewRound() {
        withdraw();
        assertEquals("PQC_RELEASE_WITHDRAWN", value("application_status", APP));
        assertEquals("ACTIVE", value("business_status", ORDER));
        assertEquals("5", value("version", ORDER));
        assertEquals("60", value("status", BATCH));
        assertEquals("NOT_REQUIRED", value("backfill_status", PROCESS));
        assertNull(value("backfill_execution_id", PROCESS));
        assertEquals("51", value("withdrawn_application_id", RECEIPT));
        assertEquals("signed-original", value("evidence", RECEIPT));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM " + FILL + " WHERE withdrawn_application_id=51", Integer.class));
        verify(tasks).cancelPqcReleaseTaskForWithdrawal(app, "误点完工");
        verify(handoffs).resumeAfterWithdrawal(11L, 7L, 31L, receipt.getCompletedAt());
        verify(audit).append(argThat(command -> "mes.pqc-release.withdraw".equals(command.getOperationId())
                && "误点完工".equals(command.getReason())));
        // Even if a caller holds a stale snapshot, the conditional UPDATE cannot repeat the action.
        assertThrows(ServiceException.class, this::withdraw);
        verifyNoMoreInteractions(tasks);
        db.update("INSERT INTO " + RECEIPT + "(id,active_order_id,evidence) VALUES(32,11,'new')");
        db.update("INSERT INTO " + FILL + "(id,active_order_id,work_order_id,backfill_type) VALUES"
                + "(73,11,21,'BATCH_RECORD'),(74,11,21,'PROCESS_INSPECTION')");
        assertEquals("new", value("evidence", RECEIPT + " WHERE withdrawn_application_id=0"));
        assertEquals("signed-original", value("evidence", RECEIPT + " WHERE id=31"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"actor", "tenant", "version", "decision", "signed", "approved", "complete", "unknown",
            "missingEvidence", "route", "tampered"})
    void rejectsChangedOrIneligibleApplicationsBeforeWriting(String scenario) {
        switch (scenario) {
            case "actor" -> app.setAppliedBy(8L);
            case "tenant" -> TenantContextHolder.setTenantId(2L);
            case "version" -> app.setVersion(3);
            case "decision" -> app.setPqcDecision("APPROVE");
            case "signed" -> when(signatures.hasPqcSignature(app)).thenReturn(true);
            case "approved" -> app.setApplicationStatus("MANAGER_RELEASE_PENDING");
            case "complete" -> progress.setInspectionProgressPercent(BigDecimal.valueOf(100));
            case "unknown" -> progress.setInspectionProgressPercent(null);
            case "missingEvidence" -> {
                receipt.setFormalSourceSnapshotJson("{}");
                receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
            }
            case "route" -> app.setRouteVersionId(24L);
            case "tampered" -> receipt.setReceiptHash("changed");
        }
        assertThrows(ServiceException.class, () -> service.withdraw(7L, 11L, 51L, 2, "blank".equals(scenario) ? " " : "误点"));
        verifyNoInteractions(tasks, handoffs);
        assertUnchanged();
    }

    @Test
    void currentLeaderCanWithdrawAnotherPersonsCompletionWithoutAReason() {
        app.setAppliedBy(8L);
        receipt.setCompletedBy(8L);
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        db.update("UPDATE " + APP + " SET applied_by=8");
        service.withdraw(7L, 11L, 51L, 2, null);
        assertEquals("ACTIVE", value("business_status", ORDER));
        assertEquals("7", value("updater", APP));
        verify(audit).append(argThat(command -> command.getReason() == null));
    }

    private void reopenedRound() {
        app.setRequestIdempotencyKey("PQC_REOPEN:50");
        var previous = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(50L)
                .setActiveOrderId(11L).setWorkOrderId(21L).setBatchExecutionId(41L).setBatchCode("B")
                .setRouteId(22L).setRouteVersionId(23L).setSourceSnapshotHash("a".repeat(64)).setAppliedBy(7L)
                .setApplicationStatus("PQC_APPROVAL_REVOKED").setPqcDecision("APPROVE").setPqcDecidedBy(9L)
                .setPqcDecidedAt(LocalDateTime.now()).setPqcReleaseWorkTaskId(60L).setReleaseTransactionId(70L)
                .setReleaseApprovalWorkTaskId(62L);
        previous.setTenantId(1L);
        when(applications.selectListByActiveOrderIdsForUpdate(List.of(11L))).thenReturn(List.of(previous, app));
        db.update("UPDATE " + APP + " SET request_idempotency_key='PQC_REOPEN:50'");
        db.update("INSERT INTO " + APP + "(id,tenant_id,active_order_id,work_order_id,batch_execution_id,source_snapshot_hash,"
                + "application_status,pqc_release_work_task_id,release_transaction_id,release_approval_work_task_id,dossier_summary_json)"
                + " VALUES(50,1,11,21,41,?,'PQC_APPROVAL_REVOKED',60,70,62,'original-signed-decision')", "a".repeat(64));
        db.update("UPDATE " + BATCH + " SET status=20");
        db.update("INSERT INTO mes_pro_edhr_release_transaction(tenant_id,batch_execution_id,deleted,id,work_order_id,release_status)"
                + " VALUES(1,41,0,70,21,'WITHDRAWN')");
        db.update("INSERT INTO mes_pro_edhr_work_task(tenant_id,batch_execution_id,deleted,id,work_order_id,task_type,business_scope_type,business_scope_id,status,reason) VALUES"
                + "(1,41,0,60,21,'PQC_PRODUCTION_RELEASE','RELEASE_APPLICATION',50,'DONE','APPROVE'),"
                + "(1,41,0,61,21,'PQC_PRODUCTION_RELEASE','RELEASE_APPLICATION',51,'CANCELED',NULL),"
                + "(1,41,0,62,21,'RELEASE_APPROVE','RELEASE_TRANSACTION',70,'CANCELED',NULL)");
        db.update("INSERT INTO mes_pro_edhr_work_task(tenant_id,batch_execution_id,deleted,id,work_order_id,task_type,"
                + "business_scope_type,business_scope_id,status,review_source_id,responsibility_source_type) VALUES"
                + "(1,41,0,63,21,'DOSSIER_COMPLETE','ACTIVE_ORDER_DOSSIER',11,'CANCELED',50,'RELEASE_ATTACHMENT_ROLE')");
    }

    @Test
    void revokedPqcRoundCanReturnToInspectionWithoutErasingAnySignedHistory() {
        reopenedRound();
        service.withdraw(7L, 11L, 51L, 2, null);
        assertEquals("ACTIVE", value("business_status", ORDER));
        assertEquals("60", value("status", BATCH));
        assertNull(value("active_context_key", BATCH));
        assertEquals("51", value("withdrawn_application_id", RECEIPT));
        assertEquals("signed-original", value("evidence", RECEIPT));
        assertEquals("PQC_RELEASE_WITHDRAWN", value("application_status", APP + " WHERE id=51"));
        assertEquals("PQC_APPROVAL_REVOKED", value("application_status", APP + " WHERE id=50"));
        assertEquals("original-signed-decision", value("dossier_summary_json", APP + " WHERE id=50"));
        assertEquals("WITHDRAWN", value("release_status", "mes_pro_edhr_release_transaction"));
        assertEquals(4, db.queryForObject("SELECT COUNT(*) FROM mes_pro_edhr_work_task", Integer.class));
        db.update("INSERT INTO " + RECEIPT + "(id,active_order_id,evidence) VALUES(32,11,'new-completion')");
        db.update("INSERT INTO " + FILL + "(id,active_order_id,work_order_id,backfill_type) VALUES"
                + "(73,11,21,'BATCH_RECORD'),(74,11,21,'PROCESS_INSPECTION')");
        assertEquals("new-completion", value("evidence", RECEIPT + " WHERE withdrawn_application_id=0"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"activeMarket", "foreignTransaction", "wrongSource", "wrongOrder", "unrelatedTask",
            "activeDuty", "foreignDuty", "wrongTaskScope", "wrongPqcState", "wrongMarketScope", "batchSignature"})
    void reopenedBatchSqlRejectsUnrelatedOrActiveHistoryAndRollsBack(String scenario) {
        reopenedRound();
        switch (scenario) {
            case "activeMarket" -> db.update("UPDATE mes_pro_edhr_release_transaction SET release_status='PENDING_APPROVAL'");
            case "foreignTransaction" -> db.update("UPDATE mes_pro_edhr_release_transaction SET id=71");
            case "wrongSource" -> db.update("UPDATE " + APP + " SET source_snapshot_hash='different' WHERE id=50");
            case "wrongOrder" -> db.update("UPDATE " + APP + " SET active_order_id=12 WHERE id=50");
            case "unrelatedTask" -> db.update("INSERT INTO mes_pro_edhr_work_task(tenant_id,batch_execution_id,deleted,id) VALUES(1,41,0,99)");
            case "activeDuty" -> db.update("UPDATE mes_pro_edhr_work_task SET status='TODO' WHERE id=63");
            case "foreignDuty" -> db.update("UPDATE mes_pro_edhr_work_task SET review_source_id=99 WHERE id=63");
            case "wrongTaskScope" -> db.update("UPDATE mes_pro_edhr_work_task SET business_scope_id=99 WHERE id=60");
            case "wrongPqcState" -> db.update("UPDATE " + APP + " SET application_status='MANAGER_RELEASE_PENDING' WHERE id=50");
            case "wrongMarketScope" -> db.update("UPDATE mes_pro_edhr_work_task SET business_scope_id=99 WHERE id=62");
            case "batchSignature" -> db.update("INSERT INTO mes_pro_edhr_batch_execution_signature VALUES(1,41,0)");
        }
        assertThrows(RuntimeException.class, () -> service.withdraw(7L, 11L, 51L, 2, null));
        assertEquals("PQC_RELEASE_PENDING", value("application_status", APP + " WHERE id=51"));
        assertEquals("COMPLETED", value("business_status", ORDER));
        assertEquals("ACTIVE_ORDER_COMPLETION:11:31", value("active_context_key", BATCH));
        assertEquals("0", value("withdrawn_application_id", RECEIPT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"retired", "activeBatch", "missingWithdrawal", "differentSource", "missingReceipt"})
    void previousRetiredCompletionHistoryDoesNotBlockAnotherWithdrawal(String scenario) {
        var old = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(49L).setBatchExecutionId(40L)
                .setApplicationStatus("PQC_APPROVAL_REVOKED");
        when(applications.selectListByActiveOrderIdsForUpdate(List.of(11L))).thenReturn(List.of(old, app));
        db.update("INSERT INTO " + BATCH + "(id,status,active_context_key) VALUES(40,60,NULL)");
        db.update("INSERT INTO " + APP + "(id,active_order_id,work_order_id,batch_execution_id,source_snapshot_hash,application_status)"
                + " VALUES(49,11,21,40,'old-source','PQC_APPROVAL_REVOKED'),(50,11,21,40,'old-source','PQC_RELEASE_WITHDRAWN')");
        db.update("INSERT INTO " + RECEIPT + "(id,active_order_id,withdrawn_application_id,evidence) VALUES(30,11,50,'old-receipt')");
        switch (scenario) {
            case "activeBatch" -> db.update("UPDATE " + BATCH + " SET status=20 WHERE id=40");
            case "missingWithdrawal" -> db.update("UPDATE " + APP + " SET application_status='PQC_RELEASE_PENDING' WHERE id=50");
            case "differentSource" -> db.update("UPDATE " + APP + " SET source_snapshot_hash='foreign-source' WHERE id=50");
            case "missingReceipt" -> db.update("DELETE FROM " + RECEIPT + " WHERE id=30");
        }
        assertEquals("retired".equals(scenario) ? 1 : 0, changes.countRetiredCompletionHistory(1L, 49L, 11L, 21L));
        if ("retired".equals(scenario)) {
            service.withdraw(7L, 11L, 51L, 2, null);
            assertEquals("ACTIVE", value("business_status", ORDER));
            assertEquals("PQC_APPROVAL_REVOKED", value("application_status", APP + " WHERE id=49"));
        } else {
            assertThrows(ServiceException.class, () -> service.withdraw(7L, 11L, 51L, 2, null));
            assertEquals("COMPLETED", value("business_status", ORDER));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"pendingChange", "started", "release", "archive", "signature", "anotherTask",
            "missingFill", "missingProcess", "task", "audit"})
    void downstreamFailureRollsBackAllUpdates(String scenario) {
        switch (scenario) {
            case "pendingChange" -> db.update("INSERT INTO mes_pro_edhr_record_change_event VALUES(1,41,0)");
            case "started" -> db.update("UPDATE " + BATCH + " SET status=10");
            case "release" -> db.update("INSERT INTO mes_pro_edhr_release_transaction(tenant_id,batch_execution_id,deleted) VALUES(1,41,0)");
            case "archive" -> db.update("INSERT INTO mes_pro_edhr_batch_execution_archive VALUES(1,41,0)");
            case "signature" -> db.update("INSERT INTO mes_pro_edhr_batch_execution_signature VALUES(1,41,0)");
            case "anotherTask" -> db.update("INSERT INTO mes_pro_edhr_work_task(tenant_id,batch_execution_id,deleted,id) VALUES(1,41,0,62)");
            case "missingFill" -> db.update("DELETE FROM " + FILL + " WHERE id=72");
            case "missingProcess" -> db.update("UPDATE " + PROCESS + " SET backfill_execution_id=99");
            case "task" -> doThrow(new IllegalStateException("task")).when(tasks).cancelPqcReleaseTaskForWithdrawal(any(), any());
            case "audit" -> doThrow(new IllegalStateException("audit")).when(audit).append(any());
        }
        assertThrows(RuntimeException.class, this::withdraw);
        assertUnchanged();
        assertEquals("ACTIVE_ORDER_COMPLETION:11:31", value("active_context_key", BATCH));
        assertEquals("SUCCESS", value("backfill_status", PROCESS));
    }

    @Test
    void onlyLinkedUnprocessedPqcTaskCanBeCanceled() {
        var realTasks = new MesProEdhrWorkTaskServiceImpl();
        var mapper = mock(MesProEdhrWorkTaskMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(realTasks, "workTaskMapper", mapper);
        var task = new MesProEdhrWorkTaskDO().setId(61L).setTaskType("PQC_PRODUCTION_RELEASE")
                .setBusinessScopeType("RELEASE_APPLICATION").setBusinessScopeId(51L).setWorkOrderId(21L).setStatus("DONE");
        when(mapper.selectByIdAndTenantForUpdate(61L, 1L)).thenReturn(task);
        assertThrows(ServiceException.class, () -> realTasks.cancelPqcReleaseTaskForWithdrawal(app, "误点"));
        task.setBusinessScopeId(52L).setStatus("TODO");
        assertThrows(ServiceException.class, () -> realTasks.cancelPqcReleaseTaskForWithdrawal(app, "误点"));
        verify(mapper, never()).updateById(any(MesProEdhrWorkTaskDO.class));
        task.setBusinessScopeId(51L);
        when(mapper.updateById(any(MesProEdhrWorkTaskDO.class))).thenReturn(1);
        realTasks.cancelPqcReleaseTaskForWithdrawal(app, "误点");
        var update = org.mockito.ArgumentCaptor.forClass(MesProEdhrWorkTaskDO.class);
        verify(mapper).updateById(update.capture());
        assertEquals(61L, update.getValue().getId());
        assertEquals("CANCELED", update.getValue().getStatus());
        assertTrue(update.getValue().getReason().contains("误点"));
    }

    private void assertUnchanged() {
        assertEquals("PQC_RELEASE_PENDING", value("application_status", APP));
        assertEquals("2", value("version", APP));
        assertEquals("COMPLETED", value("business_status", ORDER));
        assertEquals("0", value("withdrawn_application_id", RECEIPT));
        assertEquals("0", value("MAX(withdrawn_application_id)", FILL));
    }

    private String value(String column, String table) {
        return db.queryForObject("SELECT " + column + " FROM " + table, String.class);
    }

    private void schema() {
        String base = "(id BIGINT PRIMARY KEY, tenant_id BIGINT DEFAULT 1, deleted INT DEFAULT 0, updater VARCHAR, update_time TIMESTAMP,";
        db.execute("CREATE TABLE " + APP + base + """
                active_order_id BIGINT, applied_by BIGINT, version INT, application_status VARCHAR, pqc_decision VARCHAR,
                pqc_decided_at TIMESTAMP, pqc_decided_by BIGINT, release_transaction_id BIGINT,
                release_approval_work_task_id BIGINT, qa_closure_review_id BIGINT, work_order_id BIGINT,
                batch_execution_id BIGINT, source_snapshot_hash VARCHAR, request_idempotency_key VARCHAR,
                pqc_release_work_task_id BIGINT, dossier_summary_json VARCHAR)
                """);
        db.execute("CREATE TABLE " + ORDER + base + "business_status VARCHAR, active_status VARCHAR, version INT, released_at TIMESTAMP, release_decision_id BIGINT)");
        db.execute("CREATE TABLE " + BATCH + base + """
                active_context_key VARCHAR, status INT, task_total INT, close_signature_id BIGINT, reject_signature_id BIGINT,
                superseded_by_batch_execution_id BIGINT, closed_at TIMESTAMP, rejected_at TIMESTAMP)
                """);
        db.execute("CREATE TABLE mes_pro_edhr_work_task(tenant_id BIGINT, batch_execution_id BIGINT, deleted INT, id BIGINT,"
                + "work_order_id BIGINT,task_type VARCHAR,business_scope_type VARCHAR,business_scope_id BIGINT,"
                + "status VARCHAR,reason VARCHAR,review_source_id BIGINT,responsibility_source_type VARCHAR)");
        db.execute("CREATE TABLE mes_pro_edhr_release_transaction(tenant_id BIGINT,batch_execution_id BIGINT,deleted INT,"
                + "id BIGINT,work_order_id BIGINT,release_status VARCHAR,approved_at TIMESTAMP,approval_signature_id BIGINT)");
        for (String table : List.of("record_change_event", "batch_execution_task",
                "batch_execution_archive", "batch_execution_signature", "deviation", "nonconformance_review")) {
            db.execute("CREATE TABLE mes_pro_edhr_" + table + "(tenant_id BIGINT, batch_execution_id BIGINT, deleted INT)");
        }
        db.execute("CREATE TABLE " + RECEIPT + base + "active_order_id BIGINT, withdrawn_application_id BIGINT NOT NULL DEFAULT 0,"
                + "evidence VARCHAR, UNIQUE(tenant_id,active_order_id,withdrawn_application_id,deleted))");
        db.execute("CREATE TABLE " + FILL + base + "active_order_id BIGINT, withdrawn_application_id BIGINT NOT NULL DEFAULT 0,"
                + "work_order_id BIGINT,backfill_type VARCHAR, UNIQUE(tenant_id,active_order_id,withdrawn_application_id,backfill_type,deleted))");
        db.execute("CREATE TABLE " + PROCESS + base + "work_order_id BIGINT,backfill_status VARCHAR,backfill_execution_id BIGINT)");
        db.update("INSERT INTO " + APP + "(id,active_order_id,applied_by,version,application_status) VALUES(51,11,7,2,'PQC_RELEASE_PENDING')");
        db.update("UPDATE " + APP + " SET work_order_id=21,batch_execution_id=41,source_snapshot_hash=?,pqc_release_work_task_id=61", "a".repeat(64));
        db.update("INSERT INTO " + ORDER + "(id,business_status,active_status,version) VALUES(11,'COMPLETED','ACTIVE',4)");
        db.update("INSERT INTO " + BATCH + "(id,active_context_key,status,task_total) VALUES(41,'ACTIVE_ORDER_COMPLETION:11:31',0,0)");
        db.update("INSERT INTO " + RECEIPT + "(id,active_order_id,evidence) VALUES(31,11,'signed-original')");
        db.update("INSERT INTO " + FILL + "(id,active_order_id,work_order_id,backfill_type) VALUES(71,11,21,'BATCH_RECORD'),(72,11,21,'PROCESS_INSPECTION')");
        db.update("INSERT INTO " + PROCESS + "(id,work_order_id,backfill_status,backfill_execution_id) VALUES(81,21,'SUCCESS',71)");
    }
}
