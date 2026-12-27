package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamLeaderScopeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemEquipmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolEventService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotCodec;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceSelectionSnapshotCodec;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreatePqcInspectionReqDTO;
import cn.iocoder.yudao.module.mes.service.qa.regulation.MesQaInspectionRegulationService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MesFrontlinePqcSubmissionConcurrencyTest {

    @org.junit.jupiter.api.AfterEach
    void clearSignatureRequest() {
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void replayRequiresTheOriginalCompletionTimeForSingleTaskAndWholeProcess(boolean process) {
        var fixture = new Fixture();
        if (process) fixture.jdbc.update("INSERT INTO pqc_task(id, status) VALUES (?, 'PENDING')", TASK_ID + 1);
        signatureTime(null);
        var first = process ? fixture.submitProcess("合格")
                : List.of(fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).result());
        var replay = process ? fixture.submitProcess("合格")
                : List.of(fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).result());
        assertEquals(first, replay);
        signatureTime("2026-08-14T10:20:00");
        if (process) org.junit.jupiter.api.Assertions.assertThrows(ServiceException.class, () -> fixture.submitProcess("合格"));
        else assertEquals(PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT.getCode(),
                fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).error().getCode());
        assertEquals(1, fixture.count("pqc_signature"));
        assertEquals(process ? 2 : 1, fixture.count("pqc_event"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,SIGNER", "true,SIGNER", "false,SOURCE", "true,SOURCE", "false,INTEGRITY", "true,INTEGRITY"})
    void replayRejectsUnrelatedOrUnverifiedStoredSignatureForSingleTaskAndWholeProcess(boolean process, String defect) {
        var fixture = new Fixture();
        if (process) fixture.jdbc.update("INSERT INTO pqc_task(id, status) VALUES (?, 'PENDING')", TASK_ID + 1);
        if (process) fixture.submitProcess("合格");
        else assertNull(fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).error());
        org.mockito.Mockito.clearInvocations(fixture.gxpAuditService);
        if ("SIGNER".equals(defect)) {
            fixture.jdbc.update("UPDATE pqc_signature SET actual_employee_id=?", EMPLOYEE_B);
        } else if ("SOURCE".equals(defect)) {
            String subject = fixture.jdbc.queryForObject("SELECT subject FROM pqc_signature", String.class);
            String[] parts = new String(java.util.Base64.getUrlDecoder().decode(subject), java.nio.charset.StandardCharsets.UTF_8).split("\n", -1);
            parts[10] = "999999";
            String unrelated = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                    String.join("\n", parts).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            fixture.jdbc.update("UPDATE pqc_signature SET subject=?", unrelated);
        } else {
            org.mockito.Mockito.doThrow(new IllegalStateException("签名核验失败"))
                    .when(fixture.verifiedSignatureFacts).requireVerifiedFact(anyLong());
        }
        if ("INTEGRITY".equals(defect)) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> {
                if (process) fixture.submitProcess("合格");
                else fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格"));
            });
        } else if (process) org.junit.jupiter.api.Assertions.assertThrows(ServiceException.class, () -> fixture.submitProcess("合格"));
        else assertEquals(PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT.getCode(),
                fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).error().getCode());
        assertEquals(1, fixture.count("pqc_signature"));
        assertEquals(process ? 2 : 1, fixture.count("pqc_event"));
        org.mockito.Mockito.verify(fixture.gxpAuditService, org.mockito.Mockito.never()).append(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void replayRejectsChangedOrClearedCompletionTimeForSingleTaskAndWholeProcess(boolean process) {
        var fixture = new Fixture();
        if (process) fixture.jdbc.update("INSERT INTO pqc_task(id, status) VALUES (?, 'PENDING')", TASK_ID + 1);
        signatureTime("2026-08-14T10:20:00");
        var first = process ? fixture.submitProcess("合格")
                : List.of(fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).result());
        assertEquals(first, process ? fixture.submitProcess("合格")
                : List.of(fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).result()));
        for (String changed : new String[] {null, "2026-08-14T10:21:00"}) {
            signatureTime(changed);
            if (process) org.junit.jupiter.api.Assertions.assertThrows(ServiceException.class, () -> fixture.submitProcess("合格"));
            else assertEquals(PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT.getCode(),
                    fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")).error().getCode());
        }
        assertEquals(1, fixture.count("pqc_signature"));
        assertEquals(process ? 2 : 1, fixture.count("pqc_event"));
    }

    private static void signatureTime(String value) {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        if (value != null) request.addHeader("X-Signature-Business-Time", value);
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));
    }

    private static final long LOGIN_USER_ID = 100L;
    private static final long EMPLOYEE_A = 101L;
    private static final long EMPLOYEE_B = 102L;
    private static final long ACTIVE_ORDER_ID = 5001L;
    private static final long TASK_ID = 9101L;
    private static final long WORK_ORDER_ID = 1001L;
    private static final long ROUTE_ID = 2001L;
    private static final long ROUTE_VERSION_ID = 3001L;
    private static final long ROUTE_PROCESS_ID = 3101L;
    private static final long PROCESS_ID = 3201L;
    private static final long DCC_PROJECT_ID = 6001L;
    private static final long REGULATION_ID = 7001L;
    private static final long REGULATION_VERSION_ID = 8001L;
    private static final long QA_PROCESS_ID = 9001L;
    private static final String IDEMPOTENCY_KEY = "pqc-task-" + TASK_ID;

    @Test
    void productionAllocationAndPqcSubmissionCompleteWithoutOppositeRowLocks() throws Exception {
        Fixture fixture = new Fixture();
        CountDownLatch allocationLockedActiveOrder = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> allocation = executor.submit(() -> fixture.transactionTemplate.executeWithoutResult(status -> {
                fixture.lockRow("active_order", ACTIVE_ORDER_ID);
                allocationLockedActiveOrder.countDown();
                try {
                    assertTrue(fixture.firstPqcLockAttempt.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                fixture.lockRow("work_order", WORK_ORDER_ID);
                fixture.jdbc.update("UPDATE work_order SET allocation_revision = allocation_revision + 1 WHERE id = ?",
                        WORK_ORDER_ID);
            }));
            assertTrue(allocationLockedActiveOrder.await(5, TimeUnit.SECONDS));
            Future<Outcome> pqc = executor.submit(() ->
                    fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格")));

            allocation.get(20, TimeUnit.SECONDS);
            assertNull(pqc.get(20, TimeUnit.SECONDS).error());
            assertEquals(1, fixture.jdbc.queryForObject(
                    "SELECT allocation_revision FROM work_order WHERE id = ?", Integer.class, WORK_ORDER_ID));
            fixture.assertExactlyOneFormalWriteSet();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void processReplayReturnsBothOriginalReceiptsAndOnlyOneSignature() {
        var fixture = new Fixture();
        fixture.jdbc.update("INSERT INTO pqc_task(id, status) VALUES (?, 'PENDING')", TASK_ID + 1);
        var initial = fixture.submitProcess("合格");
        assertEquals(initial, fixture.submitProcess("合格"));
        assertEquals(2, initial.size());
        assertEquals(initial.get(0).signatureId(), initial.get(1).signatureId());
        org.junit.jupiter.api.Assertions.assertThrows(ServiceException.class, () -> fixture.submitProcess("不合格"));
        assertEquals(1, fixture.count("pqc_signature"));
        assertEquals(2, fixture.count("pqc_record"));
        assertEquals(2, fixture.count("pqc_event"));
        assertEquals(2, fixture.count("pqc_detail"));
    }

    @Test
    void secondEventWriteFailureRollsBackEntireProcessAndSignature() {
        var fixture = new Fixture();
        fixture.jdbc.update("INSERT INTO pqc_task(id, status) VALUES (?, 'PENDING')", TASK_ID + 1);
        fixture.jdbc.execute("ALTER TABLE pqc_event ADD CHECK (task_id <> " + (TASK_ID + 1) + ")");
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> fixture.submitProcess("合格"));
        for (String table : List.of("pqc_signature", "pqc_record", "pqc_event", "pqc_detail")) {
            assertEquals(0, fixture.count(table));
        }
        assertEquals(2, fixture.jdbc.queryForObject("SELECT COUNT(*) FROM pqc_task WHERE status = 'PENDING'", Integer.class));
    }

    @Test
    void sameContentReplayReturnsPersistedSourceRevisionAndPayloadHash() {
        Fixture fixture = new Fixture();

        Outcome first = fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格"));
        fixture.employeeA.setNickname("changed after first submit").setUsername("changed.username");
        Outcome replay = fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格"));

        assertNull(first.error());
        assertNull(replay.error());
        assertEquals(first.result().pqcEventId(), first.result().sourceRevision());
        assertEquals(first.result().sourceRevision(), replay.result().sourceRevision());
        assertEquals(first.result().payloadHash(), replay.result().payloadHash());
        assertNotNull(first.result().payloadHash());
        fixture.assertExactlyOneFormalWriteSet();
        org.mockito.ArgumentCaptor<cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand> audits =
                org.mockito.ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        org.mockito.Mockito.verify(fixture.gxpAuditService, org.mockito.Mockito.times(2)).append(audits.capture());
        assertNotNull(audits.getAllValues().get(0).getPerformedBy());
        assertEquals(audits.getAllValues().get(0).getPerformedBy(), audits.getAllValues().get(1).getPerformedBy());
        org.mockito.Mockito.verify(fixture.signatureService, org.mockito.Mockito.times(2))
                .validatePqcSubmitSignature(org.mockito.ArgumentMatchers.eq(EMPLOYEE_A), anyString());
        org.mockito.Mockito.verify(fixture.adminUserApi, org.mockito.Mockito.atLeast(2)).getUserList(any());
    }

    @Test
    void sameIdempotencyKeyWithDifferentContentRejectsReplay() {
        Fixture fixture = new Fixture();

        Outcome first = fixture.submitSequential(fixture.command(EMPLOYEE_A, "合格"));
        Outcome conflict = fixture.submitSequential(fixture.command(EMPLOYEE_A, "不合格"));

        assertNull(first.error());
        assertNotNull(conflict.error());
        assertEquals(PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT.getCode(), conflict.error().getCode());
        fixture.assertExactlyOneFormalWriteSet();
    }

    @Test
    void sameContentConcurrentTransactionsReturnOneReceiptAndOneFormalWriteSet() throws Exception {
        Fixture fixture = new Fixture();

        Pair outcomes = fixture.submitConcurrently(
                fixture.command(EMPLOYEE_A, "合格"), fixture.command(EMPLOYEE_A, "合格"));

        assertNull(outcomes.first.error());
        assertNull(outcomes.second.error());
        assertEquals(outcomes.first.result().pqcEventId(), outcomes.second.result().pqcEventId());
        fixture.assertExactlyOneFormalWriteSet();
    }

    @Test
    void conflictingContentConcurrentTransactionsAllowOneCasWinnerAndRejectTheOther() throws Exception {
        Fixture fixture = new Fixture();

        Pair outcomes = fixture.submitConcurrently(
                fixture.command(EMPLOYEE_A, "合格"), fixture.command(EMPLOYEE_A, "不合格"));

        assertOneSuccessAndOneConflict(outcomes);
        fixture.assertExactlyOneFormalWriteSet();
    }

    @Test
    void differentActualEmployeesShareOneTaskIdempotencyDomainUnderConcurrency() throws Exception {
        Fixture fixture = new Fixture();

        Pair outcomes = fixture.submitConcurrently(
                fixture.command(EMPLOYEE_A, "合格"), fixture.command(EMPLOYEE_B, "合格"));

        assertOneSuccessAndOneConflict(outcomes);
        fixture.assertExactlyOneFormalWriteSet();
        long persistedActor = fixture.jdbc.queryForObject(
                "SELECT actual_employee_id FROM pqc_event", Long.class);
        assertTrue(persistedActor == EMPLOYEE_A || persistedActor == EMPLOYEE_B);
    }

    private static void assertOneSuccessAndOneConflict(Pair pair) {
        List<Outcome> successes = List.of(pair.first(), pair.second()).stream()
                .filter(outcome -> outcome.result() != null).toList();
        List<Outcome> failures = List.of(pair.first(), pair.second()).stream()
                .filter(outcome -> outcome.error() != null).toList();
        assertEquals(1, successes.size());
        assertEquals(1, failures.size());
        assertEquals(PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT.getCode(), failures.get(0).error().getCode());
    }

    private record Outcome(MesFrontlinePqcSubmitResult result, ServiceException error) {
    }

    private record Pair(Outcome first, Outcome second) {
    }

    private static final class Fixture {

        private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 8, 14);
        private static final LocalDateTime SUBMIT_TIME = LocalDateTime.of(2026, 8, 14, 10, 30);

        private final JdbcTemplate jdbc;
        private final TransactionTemplate transactionTemplate;
        private final AtomicInteger casSuccessCount = new AtomicInteger();
        private final CountDownLatch firstPqcLockAttempt = new CountDownLatch(1);
        private final MesFrontlinePqcContextService service;
        private final GxpAuditService gxpAuditService = mock(GxpAuditService.class);
        private final AdminUserRespDTO employeeA = user(EMPLOYEE_A);
        private final AdminUserApi adminUserApi = mock(AdminUserApi.class);
        private final MesProBatchRecordExecutionSignatureService signatureService =
                mock(MesProBatchRecordExecutionSignatureService.class);
        private final cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService verifiedSignatureFacts =
                mock(cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService.class);

        private Fixture() {
            JdbcDataSource dataSource = new JdbcDataSource();
            dataSource.setURL("jdbc:h2:mem:pqc_concurrency_" + UUID.randomUUID()
                    + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000");
            dataSource.setUser("sa");
            jdbc = new JdbcTemplate(dataSource);
            createSchema();
            insertPendingTask();

            DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(dataSource);
            transactionTemplate = new TransactionTemplate(transactionManager);
            transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

            MesProcessPoolActiveOrderMapper activeOrderMapper = mock(MesProcessPoolActiveOrderMapper.class);
            MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper =
                    mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
            MesProProcessPoolEventMapper eventMapper = mock(MesProProcessPoolEventMapper.class);
            MesPqcInspectionTaskMapper taskMapper = mock(MesPqcInspectionTaskMapper.class);
            MesPqcInspectionPieceDetailMapper pieceDetailMapper = mock(MesPqcInspectionPieceDetailMapper.class);
            MesProProcessPoolPqcRecordMapper recordMapper = mock(MesProProcessPoolPqcRecordMapper.class);
            MesProcessPoolTeamLeaderScopeMapper scopeMapper = mock(MesProcessPoolTeamLeaderScopeMapper.class);
            MesQaInspectionRegulationProcessMapper processMapper =
                    mock(MesQaInspectionRegulationProcessMapper.class);
            MesQaInspectionRegulationVersionMapper versionMapper =
                    mock(MesQaInspectionRegulationVersionMapper.class);
            MesQaInspectionRegulationMapper regulationMapper = mock(MesQaInspectionRegulationMapper.class);
            MesQaInspectionRegulationItemMapper itemMapper = mock(MesQaInspectionRegulationItemMapper.class);
            MesQaInspectionRegulationItemEquipmentMapper regulationItemEquipmentMapper =
                    mock(MesQaInspectionRegulationItemEquipmentMapper.class);
            DccProjectCodeMapper dccMapper = mock(DccProjectCodeMapper.class);
            MesProcessPoolEventService eventService = mock(MesProcessPoolEventService.class);

            when(taskMapper.selectInitialByIdForUpdate(anyLong())).thenAnswer(call -> selectTaskForUpdate(call.getArgument(0)));
            when(taskMapper.updateById(any(MesPqcInspectionTaskDO.class))).thenAnswer(invocation -> {
                MesPqcInspectionTaskDO update = invocation.getArgument(0);
                return jdbc.update("UPDATE pqc_task SET sampling_plan = ?, item_plan = ?, planned_quantity = ? WHERE id = ?",
                        update.getInspectionSamplingPlanJson(), update.getInspectionItemPlanJson(),
                        update.getPlannedInspectionQuantity(), update.getId());
            });
            when(taskMapper.updateSubmittedIfPending(anyLong(), any(), anyString(), anyString(), anyString()))
                    .thenAnswer(invocation -> updateSubmittedIfPending(invocation.getArgument(0),
                            invocation.getArgument(1), invocation.getArgument(2),
                            invocation.getArgument(3), invocation.getArgument(4)));
            when(taskMapper.updateSubmittedEventId(anyLong(), anyLong())).thenAnswer(invocation -> {
                Long taskId = invocation.getArgument(0, Long.class);
                Long eventId = invocation.getArgument(1, Long.class);
                return jdbc.update("UPDATE pqc_task SET submitted_event_id = ? WHERE id = ?",
                        eventId, taskId);
            });
            when(pieceDetailMapper.insertBatch(any(Collection.class))).thenAnswer(invocation -> {
                @SuppressWarnings("unchecked")
                Collection<MesPqcInspectionPieceDetailDO> details = invocation.getArgument(0, Collection.class);
                details.forEach(detail -> jdbc.update(
                        "INSERT INTO pqc_detail(task_id, item_code, measured_value, judgement) VALUES (?, ?, ?, ?)",
                        detail.getTaskId(), detail.getItemCode(), detail.getMeasuredValue(), detail.getJudgement()));
                return Boolean.TRUE;
            });
            when(pieceDetailMapper.selectListByTaskId(anyLong())).thenAnswer(invocation -> jdbc.query(
                    "SELECT task_id, item_code, measured_value, judgement FROM pqc_detail WHERE task_id = ? ORDER BY id",
                    (rs, rowNum) -> MesPqcInspectionPieceDetailDO.builder()
                            .taskId(rs.getLong("task_id"))
                            .itemCode(rs.getString("item_code"))
                            .measuredValue(rs.getString("measured_value"))
                            .judgement(rs.getString("judgement"))
                            .build(),
                    invocation.getArgument(0, Long.class)));
            when(signatureService.recordPqcSubmitSignature(anyLong(), anyLong(), anyString(), anyString()))
                    .thenAnswer(invocation -> insertSignature(invocation.getArgument(0), invocation.getArgument(1), null));
            when(signatureService.recordPqcProcessSignature(anyLong(), anyString(), any()))
                    .thenAnswer(call -> new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult(
                            insertSignature(call.getArgument(0), null, call.getArgument(2)), "VALID", SUBMIT_TIME, null, null, null, null, null, null, null));
            when(eventService.createPqcInspectionEvent(any(MesProcessPoolCreatePqcInspectionReqDTO.class)))
                    .thenAnswer(invocation -> insertEventAndRecord(invocation.getArgument(0)));
            when(eventMapper.selectById(anyLong())).thenAnswer(invocation -> selectEvent(invocation.getArgument(0)));
            when(eventMapper.selectListPqcByTaskId(anyString(), anyLong())).thenAnswer(invocation ->
                    selectEventsByTask(invocation.getArgument(1)));
            when(recordMapper.selectByEventId(anyLong())).thenAnswer(invocation ->
                    selectRecord(invocation.getArgument(0)));

            when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder());
            when(activeOrderMapper.selectByIdForUpdate(ACTIVE_ORDER_ID)).thenAnswer(ignored -> {
                firstPqcLockAttempt.countDown();
                lockRow("active_order", ACTIVE_ORDER_ID);
                return activeOrder();
            });
            when(processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, ROUTE_PROCESS_ID,
                    PROCESS_ID)).thenReturn(processSnapshot());
            when(scopeMapper.selectActiveScopesByLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC))
                    .thenReturn(List.of(employeeScope(EMPLOYEE_A), employeeScope(EMPLOYEE_B)));
            when(adminUserApi.getUserList(any())).thenReturn(List.of(
                    user(LOGIN_USER_ID), employeeA, user(EMPLOYEE_B)));
            when(processMapper.selectById(QA_PROCESS_ID)).thenReturn(
                    MesQaInspectionRegulationProcessDO.builder().id(QA_PROCESS_ID)
                            .regulationVersionId(REGULATION_VERSION_ID).build());
            when(versionMapper.selectById(REGULATION_VERSION_ID)).thenReturn(
                    MesQaInspectionRegulationVersionDO.builder().id(REGULATION_VERSION_ID)
                            .regulationId(REGULATION_ID).lifecycleStatus("PUBLISHED")
                            .snapshotJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(Map.of("processes", List.of(Map.of("items", List.of(
                                    Map.of("itemCode", "QA-001", "itemName", "外观"))))))).build());
            when(regulationMapper.selectById(REGULATION_ID)).thenReturn(
                    MesQaInspectionRegulationDO.builder().id(REGULATION_ID)
                            .dccProjectCodeId(DCC_PROJECT_ID).build());
            when(dccMapper.selectById(DCC_PROJECT_ID)).thenReturn(
                    DccProjectCodeDO.builder().id(DCC_PROJECT_ID).build());
            when(itemMapper.selectListByVersionId(REGULATION_VERSION_ID)).thenReturn(List.of(publishedItem()));
            when(regulationItemEquipmentMapper.selectListByVersionId(anyLong())).thenReturn(List.of());
            MesPqcItemEquipmentConfigService equipmentConfigService =
                    mock(MesPqcItemEquipmentConfigService.class);
            when(equipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                    anyLong(), anyLong(), any())).thenReturn(Map.of());

            var workOrders = mock(MesProWorkOrderMapper.class);
            when(workOrders.selectByIdForUpdate(WORK_ORDER_ID)).thenAnswer(ignored -> {
                firstPqcLockAttempt.countDown();
                lockRow("work_order", WORK_ORDER_ID);
                var order = cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder()
                        .id(WORK_ORDER_ID).status(1).build();
                order.setTenantId(1L);
                return order;
            });
            service = new MesFrontlinePqcContextServiceImpl(activeOrderMapper, eventMapper,
                    processSnapshotMapper,
                    mock(MesProcessPoolTeamDeviceMapper.class),
                    workOrders, mock(MesProRouteMapper.class),
                    mock(MesProRouteVersionMapper.class), dccMapper, regulationMapper, versionMapper,
                    processMapper, itemMapper, mock(MesQaInspectionRegulationService.class),
                    equipmentConfigService,
                    taskMapper, pieceDetailMapper, mock(MesMdItemService.class), scopeMapper, adminUserApi,
                     eventService, recordMapper, signatureService,
                     mock(MesProEdhrNonconformanceReviewService.class),
                     gxpAuditService);
            when(verifiedSignatureFacts.requireVerifiedFact(anyLong())).thenAnswer(call -> signatureFact(call.getArgument(0)));
            org.springframework.test.util.ReflectionTestUtils.setField(service, "verifiedSignatureFacts", verifiedSignatureFacts);
            org.springframework.test.util.ReflectionTestUtils.setField(service, "roundReleaseStateService",
                    mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService.class));
            var handoff = mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class);
            org.mockito.Mockito.doAnswer(ignored -> {
                lockRow("active_order", ACTIVE_ORDER_ID);
                return null;
            }).when(handoff).pqcSubmitted(anyLong(), anyLong(), anyLong());
            org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", handoff);
        }

        private List<MesFrontlinePqcSubmitResult> submitProcess(String secondValue) {
            var second = command(EMPLOYEE_A, secondValue);
            second.setPqcTaskId(TASK_ID + 1);
            return transactionTemplate.execute(status -> service.submitPqcProcess(LOGIN_USER_ID,
                    List.of(command(EMPLOYEE_A, "合格"), second)));
        }

        private Pair submitConcurrently(MesFrontlinePqcSubmitCommand firstCommand,
                                        MesFrontlinePqcSubmitCommand secondCommand) throws Exception {
            CyclicBarrier transactionStart = new CyclicBarrier(2);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                Future<Outcome> first = executor.submit(() -> submitInTransaction(firstCommand, transactionStart));
                Future<Outcome> second = executor.submit(() -> submitInTransaction(secondCommand, transactionStart));
                return new Pair(first.get(), second.get());
            } finally {
                executor.shutdownNow();
            }
        }

        private Outcome submitInTransaction(MesFrontlinePqcSubmitCommand command, CyclicBarrier start) {
            try {
                MesFrontlinePqcSubmitResult result = transactionTemplate.execute(status -> {
                    try {
                        start.await();
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                    return service.submitPqcInspection(LOGIN_USER_ID, command);
                });
                return new Outcome(result, null);
            } catch (ServiceException ex) {
                return new Outcome(null, ex);
            }
        }

        private Outcome submitSequential(MesFrontlinePqcSubmitCommand command) {
            try {
                return new Outcome(transactionTemplate.execute(status ->
                        service.submitPqcInspection(LOGIN_USER_ID, command)), null);
            } catch (ServiceException ex) {
                return new Outcome(null, ex);
            }
        }

        private void assertExactlyOneFormalWriteSet() {
            assertEquals(1, casSuccessCount.get(), "PENDING->SUBMITTED CAS must have one winner");
            assertEquals(1, count("pqc_signature"));
            assertEquals(1, count("pqc_detail"));
            assertEquals(1, count("pqc_record"));
            assertEquals(1, count("pqc_event"));
            assertEquals("SUBMITTED", jdbc.queryForObject("SELECT status FROM pqc_task WHERE id = ?",
                    String.class, TASK_ID));
            assertNotNull(jdbc.queryForObject("SELECT submitted_content_hash FROM pqc_task WHERE id = ?",
                    String.class, TASK_ID));
            assertNotNull(jdbc.queryForObject("SELECT submitted_event_id FROM pqc_task WHERE id = ?",
                    Long.class, TASK_ID));
            assertEquals("{\"QA-001\":1}", jdbc.queryForObject("SELECT item_plan FROM pqc_task WHERE id = ?",
                    String.class, TASK_ID));
        }

        private int count(String table) {
            return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        }

        private MesFrontlinePqcSubmitCommand command(long actualEmployeeId, String sampleValue) {
            return MesFrontlinePqcSubmitCommand.builder()
                    .activeOrderId(ACTIVE_ORDER_ID).pqcTaskId(TASK_ID)
                    .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                    .actualEmployeeId(actualEmployeeId).inspectionTotal(1L).actualInspectionQuantity(1)
                    .pqcSubmissionIdempotencyKey(IDEMPOTENCY_KEY)
                    .signaturePassword("valid-password").scrapQuantity(0)
                    .itemResults(List.of(MesFrontlinePqcSubmitCommand.ItemResult.builder()
                            .itemCode("QA-001").sampleValues(List.of(sampleValue)).build()))
                    .rawPayload(Map.of()).build();
        }

        private void createSchema() {
            jdbc.execute("CREATE TABLE active_order (id BIGINT PRIMARY KEY)");
            jdbc.execute("CREATE TABLE work_order (id BIGINT PRIMARY KEY, allocation_revision INT NOT NULL)");
            jdbc.update("INSERT INTO active_order(id) VALUES (?)", ACTIVE_ORDER_ID);
            jdbc.update("INSERT INTO work_order(id, allocation_revision) VALUES (?, 0)", WORK_ORDER_ID);
            jdbc.execute("CREATE TABLE pqc_task (id BIGINT PRIMARY KEY, status VARCHAR(32) NOT NULL, " +
                    "actual_quantity INT, submitted_content_hash CHAR(64), submitted_event_id BIGINT, " +
                    "sampling_plan CLOB, item_plan CLOB DEFAULT '{\"QA-001\":1}', planned_quantity INT DEFAULT 1)");
            jdbc.execute("CREATE TABLE pqc_signature (id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, " +
                    "actual_employee_id BIGINT NOT NULL, subject CLOB NOT NULL, business_time TIMESTAMP)");
            jdbc.execute("CREATE TABLE pqc_detail (id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, " +
                    "task_id BIGINT NOT NULL, item_code VARCHAR(64) NOT NULL, measured_value VARCHAR(128) NOT NULL, " +
                    "judgement VARCHAR(32) NOT NULL)");
            jdbc.execute("CREATE TABLE pqc_event (id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, " +
                    "task_id BIGINT NOT NULL UNIQUE, actual_employee_id BIGINT NOT NULL, signature_id BIGINT NOT NULL, " +
                    "server_submit_time TIMESTAMP NOT NULL, raw_payload CLOB, signature_snapshot CLOB)");
            jdbc.execute("CREATE TABLE pqc_record (id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, " +
                    "event_id BIGINT NOT NULL UNIQUE, signature_id BIGINT NOT NULL, inspection_result VARCHAR(32) NOT NULL, " +
                    "server_submit_time TIMESTAMP NOT NULL)");
        }

        private void insertPendingTask() {
            jdbc.update("INSERT INTO pqc_task(id, status) VALUES (?, 'PENDING')", TASK_ID);
        }

        private void lockRow(String table, long id) {
            jdbc.queryForObject("SELECT id FROM " + table + " WHERE id = ? FOR UPDATE", Long.class, id);
        }

        private MesPqcInspectionTaskDO selectTaskForUpdate(Long taskId) {
            return jdbc.queryForObject("SELECT status, actual_quantity, submitted_content_hash, submitted_event_id, " +
                            "sampling_plan, item_plan, planned_quantity " +
                            "FROM pqc_task WHERE id = ? FOR UPDATE",
                    (rs, rowNum) -> withTenant(MesPqcInspectionTaskDO.builder().id(taskId)
                            .activeOrderId(ACTIVE_ORDER_ID).workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID)
                            .routeVersionId(ROUTE_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                            .qaItemCode("").inspectionItemPlanJson(rs.getString(6)).inspectionSamplingPlanJson(rs.getString(5))
                            .regulationVersionId(REGULATION_VERSION_ID).inspectionType("FIRST")
                            .inspectionRuleKey("FIRST").businessDate(BUSINESS_DATE).shiftCode("FIRST").roundNo(1)
                            .plannedInspectionQuantity(rs.getInt(7)).actualInspectionQuantity((Integer) rs.getObject(2))
                            .taskStatus(rs.getString(1)).submittedContentHash(rs.getString(3))
                            .submittedEventId((Long) rs.getObject(4)).build()), taskId);
        }

        private int updateSubmittedIfPending(Long taskId, Integer actualQuantity, String contentHash,
                                             String pendingStatus, String submittedStatus) {
            int updated = jdbc.update("UPDATE pqc_task SET status = ?, actual_quantity = ?, " +
                            "submitted_content_hash = ? WHERE id = ? AND status = ?",
                    submittedStatus, actualQuantity, contentHash, taskId, pendingStatus);
            casSuccessCount.addAndGet(updated);
            return updated;
        }

        private static MesPqcInspectionTaskDO withTenant(MesPqcInspectionTaskDO task) {
            task.setTenantId(1L);
            return task;
        }

        private Long insertSignature(Long actualEmployeeId, Long taskId,
                cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesPqcProcessSignatureContext scope) {
            String subject = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter
                    .encodeSubjectId(0L, "PQC_SUBMIT", null, null, null, null, null, null, null,
                            scope == null ? "MES_PQC_INSPECTION_TASK" : cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesPqcProcessSignatureContext.SOURCE_TYPE,
                            scope == null ? taskId : scope.qaProcessId(), "PQC检验", "PQC_SUBMIT", null, null,
                            scope == null ? null : scope.digest(), null);
            LocalDateTime occurred = cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.fromRequest(SUBMIT_TIME);
            return insertAndReturnKey("INSERT INTO pqc_signature(actual_employee_id,subject,business_time) VALUES (?,?,?)",
                    statement -> {
                        statement.setLong(1, actualEmployeeId);
                        statement.setString(2, subject);
                        statement.setTimestamp(3, occurred == null ? null : Timestamp.valueOf(occurred));
                    });
        }

        // The verified-fact port is a test boundary. Stored business time and subject are still read back from H2.
        private cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService.VerifiedSignatureFact signatureFact(Long id) {
            return jdbc.queryForObject("SELECT actual_employee_id,subject,business_time FROM pqc_signature WHERE id=?", (rs, row) -> {
                Long actor = rs.getLong(1);
                String subject = rs.getString(2);
                var occurred = rs.getTimestamp(3);
                var fact = mock(cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService.VerifiedSignatureFact.class);
                when(fact.id()).thenReturn(id);
                when(fact.tenantId()).thenReturn(1L);
                when(fact.actorId()).thenReturn(actor);
                when(fact.moduleCode()).thenReturn("MES");
                when(fact.actionCode()).thenReturn("PQC_SUBMIT");
                when(fact.subjectType()).thenReturn("MES_BATCH_RECORD");
                when(fact.subjectId()).thenReturn(subject);
                when(fact.subjectVersion()).thenReturn(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject));
                when(fact.reason()).thenReturn("PQC检验");
                when(fact.authenticationMethod()).thenReturn("SESSION_PLUS_PASSWORD");
                when(fact.businessOccurredAt()).thenReturn(occurred == null ? null : occurred.toLocalDateTime());
                when(fact.canonicalContentJson()).thenReturn(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(subject, "PQC_SUBMIT", "PQC检验"));
                when(fact.verification()).thenReturn(new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO(
                        id,"VALID","content","content","evidence","evidence","SHA-256","v1",
                        "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT","CONSISTENT","CONSISTENT","SERVER_CLOCK","NOT_BOUND",
                        "CONSISTENT",List.of(),SUBMIT_TIME,"V1"));
                return fact;
            }, id);
        }

        private Long insertEventAndRecord(MesProcessPoolCreatePqcInspectionReqDTO request) {
            Long eventId = insertAndReturnKey("INSERT INTO pqc_event(task_id, actual_employee_id, signature_id, " +
                            "server_submit_time, raw_payload, signature_snapshot) VALUES (?, ?, ?, ?, ?, ?)", statement -> {
                        statement.setLong(1, request.getFeedbackSourceId());
                        statement.setLong(2, request.getActualEmployeeId());
                        statement.setLong(3, request.getSignatureId());
                        statement.setTimestamp(4, Timestamp.valueOf(SUBMIT_TIME));
                        statement.setString(5, request.getRawPayload());
                        statement.setString(6, request.getSignatureSnapshot());
                    });
            jdbc.update("INSERT INTO pqc_record(event_id, signature_id, inspection_result, server_submit_time) " +
                            "VALUES (?, ?, ?, ?)", eventId, request.getSignatureId(), request.getInspectionResult(),
                    Timestamp.valueOf(SUBMIT_TIME));
            return eventId;
        }

        private Long insertAndReturnKey(String sql, StatementBinder binder) {
            KeyHolder keyHolder = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                binder.bind(statement);
                return statement;
            }, keyHolder);
            assertNotNull(keyHolder.getKey());
            return keyHolder.getKey().longValue();
        }

        private MesProProcessPoolEventDO selectEvent(Long eventId) {
            return jdbc.queryForObject("SELECT id, task_id, actual_employee_id, signature_id, " +
                            "server_submit_time, raw_payload, signature_snapshot FROM pqc_event WHERE id = ?",
                    (rs, rowNum) -> MesProProcessPoolEventDO.builder().id(rs.getLong("id"))
                            .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                            .feedbackSourceType("MES_PQC_INSPECTION_TASK")
                            .feedbackSourceId(rs.getLong("task_id"))
                            .actualEmployeeId(rs.getLong("actual_employee_id"))
                            .signatureUserId(rs.getLong("actual_employee_id"))
                            .signatureSnapshot(rs.getString("signature_snapshot"))
                            .signatureId(rs.getLong("signature_id"))
                            .serverSubmitTime(rs.getTimestamp("server_submit_time").toLocalDateTime())
                            .rawPayload(rs.getString("raw_payload")).build(), eventId);
        }

        private List<MesProProcessPoolEventDO> selectEventsByTask(Long taskId) {
            return jdbc.query("SELECT id FROM pqc_event WHERE task_id = ? ORDER BY id",
                    (rs, rowNum) -> selectEvent(rs.getLong("id")), taskId);
        }

        private MesProProcessPoolPqcRecordDO selectRecord(Long eventId) {
            return jdbc.queryForObject("SELECT id, event_id, signature_id, inspection_result, server_submit_time " +
                            "FROM pqc_record WHERE event_id = ?",
                    (rs, rowNum) -> MesProProcessPoolPqcRecordDO.builder().id(rs.getLong("id"))
                            .eventId(rs.getLong("event_id")).signatureId(rs.getLong("signature_id"))
                            .actualEmployeeId(selectEvent(eventId).getActualEmployeeId())
                            .signatureUserId(selectEvent(eventId).getSignatureUserId())
                            .inspectionResult(rs.getString("inspection_result"))
                            .serverSubmitTime(rs.getTimestamp("server_submit_time").toLocalDateTime()).build(), eventId);
        }

        private static MesProcessPoolActiveOrderDO activeOrder() {
            return MesProcessPoolActiveOrderDO.builder().id(ACTIVE_ORDER_ID).workOrderId(WORK_ORDER_ID)
                    .routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID).dccProjectCodeId(DCC_PROJECT_ID)
                    .qaRegulationId(REGULATION_ID).qaRegulationVersionId(REGULATION_VERSION_ID)
                    .pqcQaSourceVersionIdsJson("[" + REGULATION_VERSION_ID + "]")
                    .activeStatus("ACTIVE").businessStatus("ACTIVE").build();
        }

        private static MesProcessPoolActiveOrderProcessSnapshotDO processSnapshot() {
            String parameterSnapshotJson = "[]";
            String deviceSelectionSnapshotJson = "[]";
            return MesProcessPoolActiveOrderProcessSnapshotDO.builder().id(3301L)
                    .activeOrderId(ACTIVE_ORDER_ID).workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID)
                    .routeVersionId(ROUTE_VERSION_ID).routeProcessId(ROUTE_PROCESS_ID).processId(PROCESS_ID)
                    .processCodeSnapshot("PROC-01").processNameSnapshot("清洗")
                    .parameterSnapshotState(MesDeviceParameterSnapshotCodec.STATE_FROZEN)
                    .parameterSnapshotJson(parameterSnapshotJson)
                    .parameterSnapshotSha256(MesDeviceParameterSnapshotCodec.sha256(parameterSnapshotJson))
                    .deviceSelectionSnapshotJson(deviceSelectionSnapshotJson)
                    .deviceSelectionSnapshotSha256(MesDeviceSelectionSnapshotCodec.sha256(deviceSelectionSnapshotJson))
                    .build();
        }

        private static MesQaInspectionRegulationItemDO publishedItem() {
            return MesQaInspectionRegulationItemDO.builder().id(8101L)
                    .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                    .inspectionType("FIRST").itemSort(1).itemCode("QA-001").itemName("外观")
                    .inspectionMethod("目测").inspectionTool("目测").standardText("应合格")
                    .samplingPlanText("全检").equipmentRequired(false).resultType("BOOLEAN")
                    .firstInspectionQuantity(1).build();
        }

        private static MesProcessPoolTeamLeaderScopeDO employeeScope(long employeeId) {
            return MesProcessPoolTeamLeaderScopeDO.builder().id(employeeId).leaderUserId(LOGIN_USER_ID)
                    .leaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC)
                    .scopeType(MesProcessPoolTeamLeaderScopeDO.SCOPE_TYPE_EMPLOYEE)
                    .employeeUserId(employeeId).enabled(true).build();
        }

        private static AdminUserRespDTO user(long userId) {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(userId);
            user.setUsername("user-" + userId);
            user.setNickname("PQC-" + userId);
            user.setStatus(CommonStatusEnum.ENABLE.getStatus());
            return user;
        }

        @FunctionalInterface
        private interface StatementBinder {
            void bind(PreparedStatement statement) throws java.sql.SQLException;
        }
    }
}
