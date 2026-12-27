package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Uses actual MyBatis mappers, H2 rows and a Spring transaction proxy. */
public class MesActiveOrderReworkCycleTransactionTest {
    private JdbcTemplate jdbc;
    private MesProcessPoolActiveOrderMapper orders;
    private MesProcessPoolActiveOrderProcessSnapshotMapper snapshots;
    private MesPqcInspectionTaskMapper tasks;
    private MesActiveOrderReworkCycleService service;
    private MesProcessPoolReportAllocationMapper allocations;
    private MesProcessPoolSubmissionReviewMapper reviews;
    private MesProProcessPoolEventMapper events;
    private MesProcessPoolActiveOrderCompletionReceiptMapper receipts;
    private MesTeamLeaderActiveOrderCompletionProgressPortImpl progress;
    private MesTeamLeaderActiveOrderCompletionServiceImpl completion;
    private Long workOrderId = 9L;
    private Long routeId = 4L;
    private Long routeVersionId = 5L;

    public void setUpForDownstream(Long workOrderId, Long routeId, Long routeVersionId) throws Exception {
        this.workOrderId = workOrderId;
        this.routeId = routeId;
        this.routeVersionId = routeVersionId;
        setUp();
    }

    public MesProcessPoolActiveOrderMapper activeOrderMapper() {
        return orders;
    }

    public MesProcessPoolActiveOrderCompletionReceiptMapper receiptMapper() {
        return receipts;
    }

    @BeforeEach
    void setUp() throws Exception {
        var source = new DriverManagerDataSource("jdbc:h2:mem:rework_" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false", "sa", "");
        jdbc = new JdbcTemplate(source);
        createTable(MesProcessPoolActiveOrderDO.class, "mes_pro_process_pool_active_order");
        createTable(MesProcessPoolActiveOrderProcessSnapshotDO.class, "mes_pro_process_pool_active_order_process_snapshot");
        createTable(MesPqcInspectionTaskDO.class, "mes_pqc_inspection_task");
        createTable(MesProcessPoolSubmissionReviewDO.class, "mes_pro_process_pool_submission_review");
        createTable(MesProcessPoolReportAllocationDO.class, "mes_pro_process_pool_report_allocation");
        createTable(MesProProcessPoolEventDO.class, "mes_pro_process_pool_event");
        createTable(MesProcessPoolActiveOrderCompletionReceiptDO.class, "mes_pro_process_pool_active_order_completion_receipt");
        createTable(MesProcessPoolOrderProcessCompletionDO.class, "mes_pro_process_pool_order_process_completion");
        createTable(MesProProcessPoolPqcRecordDO.class, "mes_pro_process_pool_pqc_record");
        createTable(MesPqcProcessInspectionAggregateDetailDO.class, "mes_pqc_process_inspection_aggregate_detail");
        jdbc.execute("ALTER TABLE mes_pro_process_pool_active_order ADD current_route_version_id BIGINT GENERATED ALWAYS AS "
                + "(CASE WHEN business_status IN ('REWORKED','VERSION_UPGRADED') THEN NULL ELSE route_version_id END)");
        jdbc.execute("CREATE UNIQUE INDEX uk_cycle ON mes_pro_process_pool_active_order "
                + "(tenant_id,work_order_id,route_id,current_route_version_id,deleted)");
        jdbc.execute("CREATE UNIQUE INDEX uk_review ON mes_pro_process_pool_active_order (tenant_id,rework_review_id,deleted)");
        // Match the current order/QA-stage identity, including per-item tasks and inspection groups.
        jdbc.execute("ALTER TABLE mes_pqc_inspection_task ADD qa_stage_active_order_id BIGINT GENERATED ALWAYS AS "
                + "(CASE WHEN inspection_item_plan_json IS NOT NULL THEN active_order_id ELSE NULL END)");
        jdbc.execute("CREATE UNIQUE INDEX uk_mes_pqc_order_qa_stage ON mes_pqc_inspection_task "
                + "(tenant_id,qa_stage_active_order_id,regulation_version_id,qa_process_id,qa_item_code,"
                + "inspection_rule_key,business_date,shift_code,round_no,deleted,inspection_group_no)");
        jdbc.execute("CREATE UNIQUE INDEX uk_mes_pqc_task_submitted_event ON mes_pqc_inspection_task "
                + "(tenant_id,submitted_event_id,deleted)");
        var config = new MybatisConfiguration();
        config.setMapUnderscoreToCamelCase(true);
        config.addMapper(MesProcessPoolActiveOrderMapper.class);
        config.addMapper(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
        config.addMapper(MesPqcInspectionTaskMapper.class);
        config.addMapper(MesProcessPoolReportAllocationMapper.class);
        config.addMapper(MesProcessPoolSubmissionReviewMapper.class);
        config.addMapper(MesProcessPoolOrderProcessCompletionMapper.class);
        config.addMapper(MesProProcessPoolEventMapper.class);
        config.addMapper(MesProcessPoolActiveOrderCompletionReceiptMapper.class);
        var bean = new MybatisSqlSessionFactoryBean();
        bean.setDataSource(source);
        bean.setConfiguration(config);
        SqlSessionFactory factory = bean.getObject();
        var session = new SqlSessionTemplate(factory);
        orders = session.getMapper(MesProcessPoolActiveOrderMapper.class);
        snapshots = session.getMapper(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
        tasks = session.getMapper(MesPqcInspectionTaskMapper.class);
        allocations = session.getMapper(MesProcessPoolReportAllocationMapper.class);
        events = session.getMapper(MesProProcessPoolEventMapper.class);
        receipts = session.getMapper(MesProcessPoolActiveOrderCompletionReceiptMapper.class);
        progress = new MesTeamLeaderActiveOrderCompletionProgressPortImpl(snapshots, allocations, tasks, events, org.mockito.Mockito.mock(MesOrderExceptionInspector.class));
        { org.springframework.test.util.ReflectionTestUtils.setField(progress, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        org.springframework.test.util.ReflectionTestUtils.setField(progress, "pqcCoverageService",
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(progress, "concessionProgressResolver",
                new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver(
                        mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper.class)));
        org.springframework.test.util.ReflectionTestUtils.setField(progress, "completionMapper",
                session.getMapper(MesProcessPoolOrderProcessCompletionMapper.class));
        reviews = session.getMapper(MesProcessPoolSubmissionReviewMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(progress, "reviewMapper", reviews);
        var backfill = mock(MesTeamLeaderActiveOrderCompletionBackfillPort.class);
        when(backfill.prepare(anyLong(), any(), any())).thenAnswer(invocation ->
                completionDraft(invocation.getArgument(1)));
        when(backfill.matchesReceiptSources(anyLong(), any(), any(), any())).thenReturn(true);
        completion = new MesTeamLeaderActiveOrderCompletionServiceImpl(orders, receipts, progress, backfill,
                mock(MesTeamLeaderActiveOrderPickListCompletionSourceService.class),
                mock(MesActiveOrderTransferTraceService.class), mock(MesPqcProcessInspectionAggregationService.class));
        { org.springframework.test.util.ReflectionTestUtils.setField(completion, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        { org.springframework.test.util.ReflectionTestUtils.setField(completion, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        org.springframework.test.util.ReflectionTestUtils.setField(completion, "fixedTestCompletionSourceInitializer",
                mock(MesFixedTestOrderCompletionSourceInitializer.class));
        // This fixture tests rework/completion transactions. The dedicated audit transaction
        // test uses the real GxP writer; here its boundary must return distinct event bindings.
        var audit = mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class);
        var auditSequence = new java.util.concurrent.atomic.AtomicLong(8800L);
        when(audit.append(any())).thenAnswer(invocation -> {
            long sequence = auditSequence.incrementAndGet();
            return new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult(
                    sequence, sequence, "fixture-audit-hash-" + sequence, false);
        });
        var verifier = mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationVerificationService.class);
        when(verifier.requireCompletionCreation(anyLong(), anyLong())).thenAnswer(invocation -> {
            long eventId = auditSequence.get();
            return new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationEvidence(
                    "ACTIVE_ORDER_COMPLETION", invocation.getArgument(1), "fixture-receipt", "1", "fixture-source",
                    eventId, "fixture-audit-hash-" + eventId);
        });
        when(verifier.requireCompletionTransactionId(anyLong(), anyLong())).thenReturn("fixture-completion-transaction");
        org.springframework.test.util.ReflectionTestUtils.setField(completion, "creationVerifier", verifier);
        org.springframework.test.util.ReflectionTestUtils.setField(completion, "gxpAuditService", audit);
        org.springframework.test.util.ReflectionTestUtils.setField(completion, "affectedStateCollector",
                new MesReleaseAffectedStateCollector(source));
        // The real collector and completion mappers must join this fixture's physical transaction,
        // including when this fixture is called from a different datasource's Spring test transaction.
        var transactionManager = new DataSourceTransactionManager(source);
        var completionProxy = new ProxyFactory(completion);
        completionProxy.setProxyTargetClass(true);
        completionProxy.addAdvice(new TransactionInterceptor(transactionManager,
                new AnnotationTransactionAttributeSource()));
        completion = (MesTeamLeaderActiveOrderCompletionServiceImpl) completionProxy.getProxy();
        var target = new MesActiveOrderReworkCycleService(orders, snapshots, tasks);
        var proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(transactionManager,
                new AnnotationTransactionAttributeSource()));
        service = (MesActiveOrderReworkCycleService) proxy.getProxy();
        seedCycle();
    }

    @Test
    void twoReworksCopyFrozenPlansResetExecutionAndReplaySameReview() {
        exerciseTwoReworks(receipt -> {});
    }

    @Test
    void onlyInitialPlansAreCopiedDespiteRepeatedDatesLaterRoundsAndGroups() {
        var initial = tasks.selectById(20L);
        // A backfilled earlier date must not become the initial plan; later dates must not collapse into it.
        insertHistoricalTask(21L, initial.getBusinessDate().minusDays(1), 1, 1);
        insertHistoricalTask(22L, initial.getBusinessDate().plusDays(1), 1, 1);
        insertHistoricalTask(23L, initial.getBusinessDate(), 2, 1);
        insertHistoricalTask(24L, initial.getBusinessDate(), 1, 2);
        var secondItem = tasks.selectById(20L).setId(25L).setQaItemCode("ITEM-2")
                .setInspectionItemPlanJson("{\"ITEM-2\":2}").setSubmittedEventId(null);
        tasks.insert(secondItem);
        String oldTasks = JsonUtils.toJsonString(tasks.selectListByActiveOrderId(1L));
        String oldSnapshots = JsonUtils.toJsonString(snapshots.selectListByActiveOrderId(1L));
        var at = LocalDateTime.of(2026, 9, 30, 8, 0);

        Long next = service.start(1L, workOrderId, 100L, at);

        var copied = tasks.selectListByActiveOrderId(next);
        assertEquals(2, copied.size());
        assertEquals(java.util.Set.of("ITEM-1", "ITEM-2"), copied.stream()
                .map(MesPqcInspectionTaskDO::getQaItemCode).collect(java.util.stream.Collectors.toSet()));
        for (var task : copied) {
            assertEquals(at.toLocalDate(), task.getBusinessDate());
            assertEquals(1, task.getRoundNo());
            assertEquals(1, task.getInspectionGroupNo());
            assertEquals("PENDING", task.getTaskStatus());
        }
        assertEquals(oldTasks, JsonUtils.toJsonString(tasks.selectListByActiveOrderId(1L)));
        assertEquals(oldSnapshots, JsonUtils.toJsonString(snapshots.selectListByActiveOrderId(1L)));
        assertEquals(next, service.start(1L, workOrderId, 100L, at.plusDays(1)));
        assertEquals(2, tasks.selectListByActiveOrderId(next).size());
        assertEquals("REWORK_REVIEW_IDEMPOTENCY_CONFLICT", assertThrows(IllegalStateException.class,
                () -> service.start(next, workOrderId, 100L, at)).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELLED", "PENDING", "SUBMITTED", "CONFIRMED"})
    void initialPlanSurvivesButCancellationDraftAndSubmissionDoNot(String status) {
        // Even stale execution traces must be cleared independently of the old task's current status.
        String sampling = JsonUtils.toJsonString(java.util.Map.of("ITEM-1", MesQcSamplingPlan.calculate(
                BigDecimal.valueOf(2), "II", BigDecimal.ONE)));
        var old = tasks.selectById(20L).setTaskStatus(status)
                .setInspectionType("PATROL").setInspectionRuleKey("PATROL")
                .setDailyProductionQuantity(10L)
                .setInspectionSamplingPlanJson(sampling)
                .setDraftInspectionItemQuantityJson("{\"ITEM-1\":9}")
                .setCancelReason("previous cancellation").setCancelledBy(77L)
                .setCancelledAt(LocalDateTime.of(2026, 9, 27, 10, 0));
        tasks.updateById(old);
        String oldEvidence = JsonUtils.toJsonString(tasks.selectById(20L));

        Long next = service.start(1L, workOrderId, 100L, LocalDateTime.of(2026, 9, 28, 8, 0));

        var copied = tasks.selectListByActiveOrderId(next);
        assertEquals(1, copied.size());
        var task = copied.get(0);
        assertNotEquals(old.getId(), task.getId());
        assertEquals("PENDING", task.getTaskStatus());
        assertEquals(0, task.getActualInspectionQuantity());
        assertNull(task.getDailyProductionQuantity());
        assertNull(task.getDraftInspectionItemQuantityJson());
        assertNull(task.getCancelReason());
        assertNull(task.getCancelledBy());
        assertNull(task.getCancelledAt());
        assertNull(task.getSubmittedContentHash());
        assertNull(task.getSubmittedEventId());
        assertEquals(old.getInspectionItemPlanJson(), task.getInspectionItemPlanJson());
        assertEquals(old.getInspectionSamplingPlanJson(), task.getInspectionSamplingPlanJson());
        assertEquals(old.getPlannedInspectionQuantity(), task.getPlannedInspectionQuantity());
        assertEquals(old.getRegulationVersionId(), task.getRegulationVersionId());
        assertEquals(old.getQaProcessId(), task.getQaProcessId());
        assertEquals(old.getInspectionRuleKey(), task.getInspectionRuleKey());
        assertEquals(oldEvidence, JsonUtils.toJsonString(tasks.selectById(20L)));
    }

    @Test
    void reworkOnSameDateDoesNotCarryDailyRegistrationOrDuplicateSplitItems() {
        var old = tasks.selectById(20L).setDailyProductionQuantity(6L);
        tasks.updateById(old);
        // 首检原日已签的抽样证据是 {}，新增未签日为空，两者都使用同一个固定项目计划。
        tasks.insert(tasks.selectById(20L).setId(21L).setBusinessDate(old.getBusinessDate().minusDays(1))
                .setDailyProductionQuantity(4L).setTaskStatus("PENDING").setActualInspectionQuantity(0)
                .setSubmittedEventId(null).setSubmittedContentHash(null).setInspectionSamplingPlanJson(null));
        String previous = JsonUtils.toJsonString(tasks.selectListByActiveOrderId(1L));

        Long next = service.start(1L, workOrderId, 100L, old.getBusinessDate().atTime(18, 41));

        var copied = tasks.selectInitialListByActiveOrderId(next);
        assertEquals(1, copied.size());
        assertEquals(old.getBusinessDate(), copied.get(0).getBusinessDate());
        assertNull(copied.get(0).getDailyProductionQuantity());
        assertNull(copied.get(0).getSubmittedEventId());
        assertEquals(old.getInspectionItemPlanJson(), copied.get(0).getInspectionItemPlanJson());
        assertEquals(previous, JsonUtils.toJsonString(tasks.selectListByActiveOrderId(1L)));
    }

    @Test
    void conflictingDailyPlansCannotSilentlyReplaceTheFrozenPlan() {
        var old = tasks.selectById(20L);
        tasks.insert(tasks.selectById(20L).setId(21L).setBusinessDate(old.getBusinessDate().minusDays(1))
                .setDailyProductionQuantity(4L).setSubmittedEventId(31L)
                .setPlannedInspectionQuantity(3).setInspectionItemPlanJson("{\"ITEM-1\":3}"));
        assertTrue(assertThrows(IllegalStateException.class,
                () -> service.start(1L, workOrderId, 100L, old.getBusinessDate().atTime(18, 41)))
                .getMessage().contains("分日抽样计划不一致"));
        assertSourceNotRetired(2);
    }

    @Test
    void historicalTasksCannotSubstituteForMissingInitialPlan() {
        // The only task is now outside the initial scope, while historical evidence still exists.
        tasks.updateById(tasks.selectById(20L).setBusinessDate(LocalDate.of(2026, 9, 26)));
        assertEquals("REWORK_FROZEN_PROCESS_AND_PQC_PLAN_REQUIRED", assertThrows(IllegalStateException.class,
                () -> service.start(1L, workOrderId, 100L, LocalDateTime.now())).getMessage());
        assertSourceNotRetired(1);
    }

    @Test
    void missingJoinedAtFailsExplicitlyBeforeRetiringSource() {
        jdbc.update("UPDATE mes_pro_process_pool_active_order SET joined_at=NULL WHERE id=1");
        assertEquals("REWORK_FROZEN_ORDER_CONTEXT_REQUIRED", assertThrows(IllegalStateException.class,
                () -> service.start(1L, workOrderId, 100L, LocalDateTime.now())).getMessage());
        assertSourceNotRetired(1);
    }

    private void insertHistoricalTask(Long id, LocalDate date, int round, int group) {
        var task = tasks.selectById(20L).setId(id).setBusinessDate(date).setRoundNo(round)
                .setInspectionGroupNo(group).setSubmittedEventId(null);
        tasks.insert(task);
    }

    private void assertSourceNotRetired(int originalTaskCount) {
        var source = orders.selectById(1L);
        assertEquals("COMPLETED", source.getBusinessStatus());
        assertEquals("ACTIVE", source.getActiveStatus());
        assertEquals(7, source.getVersion());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_active_order", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_active_order_process_snapshot", Integer.class));
        assertEquals(originalTaskCount, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pqc_inspection_task", Integer.class));
    }

    public void exerciseTwoReworks(java.util.function.Consumer<MesProcessPoolActiveOrderCompletionReceiptDO> downstream) {
        TenantUtils.execute(1L, () -> exerciseTwoReworksInFixtureTenant(downstream));
    }

    private void exerciseTwoReworksInFixtureTenant(
            java.util.function.Consumer<MesProcessPoolActiveOrderCompletionReceiptDO> downstream) {
        Long source = 1L;
        for (long review = 100; review <= 101; review++) {
            var reworkAt = LocalDateTime.of(2026, 9, 28, 8, 0).plusDays(review - 100);
            Long next = service.start(source, workOrderId, review, reworkAt);
            assertNotEquals(source, next);
            assertEquals(next, service.start(source, workOrderId, review, LocalDateTime.now()));
            var oldOrder = orders.selectById(source);
            var nextOrder = orders.selectById(next);
            assertEquals("REWORKED", oldOrder.getBusinessStatus());
            assertEquals("REMOVED", oldOrder.getActiveStatus());
            assertEquals("ACTIVE", nextOrder.getBusinessStatus());
            assertEquals(source, nextOrder.getReworkSourceActiveOrderId());
            assertEquals(review, nextOrder.getReworkReviewId());
            assertEquals(routeVersionId, nextOrder.getRouteVersionId());
            assertEquals(6L, nextOrder.getQaRegulationVersionId());
            assertEquals(0, nextOrder.getVersion());
            assertEquals(0, progress.read(2L, nextOrder).getProductionProgressPercent().signum());
            assertEquals(0, progress.read(2L, nextOrder).getInspectionProgressPercent().signum());
            assertThrows(RuntimeException.class, () -> completion.complete(2L, completionCommand(nextOrder)));
            var nextSnapshot = snapshots.selectListByActiveOrderId(next).get(0);
            assertEquals("{\"outputMaterialIds\":[]}", nextSnapshot.getProductionConfigSnapshotJson());
            assertEquals(0, BigDecimal.TEN.compareTo(nextSnapshot.getPlannedQuantitySnapshot()));
            assertEquals(0, BigDecimal.TEN.compareTo(nextSnapshot.getErpFixedQuantitySnapshot()));
            var nextTask = tasks.selectListByActiveOrderId(next).get(0);
            assertEquals("PENDING", nextTask.getTaskStatus());
            assertNull(nextTask.getSubmittedEventId());
            assertNull(nextTask.getSubmittedContentHash());
            assertEquals(0, nextTask.getActualInspectionQuantity());
            assertEquals(reworkAt.toLocalDate(), nextTask.getBusinessDate());
            assertEquals(2, nextTask.getPlannedInspectionQuantity());
            assertEquals("CONFIRMED", tasks.selectListByActiveOrderId(source).get(0).getTaskStatus());
            var event = new MesProProcessPoolEventDO().setId(500L + review).setWorkOrderId(workOrderId)
                    .setRouteId(routeId).setRouteProcessId(12L).setProcessId(13L)
                    .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                    .setReportOutputQuantity(BigDecimal.TEN).setRawPayload("{\"materialDetails\":[]}");
            event.setTenantId(1L);
            event.setDeleted(false);
            events.insert(event);
            var allocation = new MesProcessPoolReportAllocationDO().setActiveOrderId(next).setWorkOrderId(workOrderId)
                    .setRouteProcessId(12L).setProcessId(13L).setEventId(event.getId())
                    .setAllocatedQuantity(BigDecimal.TEN).setLifecycleStatus("CURRENT");
            allocation.setTenantId(1L);
            allocation.setDeleted(false);
            var approval = new MesProcessPoolSubmissionReviewDO().setId(1000L + review).setEventId(event.getId())
                    .setLeaderUserId(2L).setLeaderType("PRODUCTION").setReviewStatus("APPROVED").setReviewedAt(reworkAt)
                    .setReviewSignatureUserId(2L).setReviewSignatureId(2000L + review)
                    .setReviewSignatureSnapshotJson("{\"actorId\":2,\"eventId\":" + event.getId() + "}");
            approval.setTenantId(1L);
            approval.setDeleted(false);
            allocation.setReviewId(approval.getId());
            allocations.insert(allocation);
            assertEquals(0, progress.read(2L, nextOrder).getProductionProgressPercent().signum());
            reviews.insert(approval);
            nextTask.setTaskStatus("CONFIRMED").setActualInspectionQuantity(2).setSubmittedEventId(500L + review);
            tasks.updateById(nextTask);
            assertTrue(progress.read(2L, nextOrder).isDoubleComplete());
            var completed = completion.complete(2L, completionCommand(nextOrder));
            assertNotNull(completed.getCompletionReceiptId());
            assertEquals(completed.getCompletionReceiptId(), completion.complete(2L, completionCommand(nextOrder))
                    .getCompletionReceiptId());
            assertEquals("COMPLETED", orders.selectById(next).getBusinessStatus());
            assertEquals(next, receipts.selectById(completed.getCompletionReceiptId()).getActiveOrderId());
            downstream.accept(receipts.selectById(completed.getCompletionReceiptId()));
            source = next;
        }
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_active_order", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pqc_inspection_task", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_active_order_completion_receipt", Integer.class));
    }

    @Test
    void insertFailureRollsBackRetirementNewOrderAndAlreadyCopiedSnapshot() {
        jdbc.execute("ALTER TABLE mes_pqc_inspection_task ADD CONSTRAINT no_new_cycle CHECK (active_order_id=1)");
        var failure = assertThrows(RuntimeException.class, () -> service.start(1L, 9L, 100L, LocalDateTime.now()));
        var cause = assertInstanceOf(SQLException.class, NestedExceptionUtils.getMostSpecificCause(failure));
        assertTrue(cause.getMessage().toLowerCase(Locale.ROOT).contains("no_new_cycle"), cause::getMessage);
        assertEquals("COMPLETED", orders.selectById(1L).getBusinessStatus());
        assertEquals("ACTIVE", orders.selectById(1L).getActiveStatus());
        assertEquals(7, orders.selectById(1L).getVersion());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_active_order", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_active_order_process_snapshot", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mes_pqc_inspection_task", Integer.class));
    }

    private void seedCycle() {
        var order = new MesProcessPoolActiveOrderDO().setId(1L).setLeaderUserId(2L).setWorkOrderId(workOrderId)
                .setRouteId(routeId).setRouteVersionId(routeVersionId).setQaRegulationVersionId(6L)
                .setJoinedAt(LocalDateTime.of(2026, 9, 27, 8, 0))
                .setErpFixedQuantitySnapshot(BigDecimal.TEN).setActiveStatus("ACTIVE").setBusinessStatus("COMPLETED")
                .setVersion(7).setSortOrder(1L);
        order.setTenantId(1L);
        order.setDeleted(false);
        orders.insert(order);
        var snapshot = new MesProcessPoolActiveOrderProcessSnapshotDO().setId(10L).setActiveOrderId(1L)
                .setWorkOrderId(workOrderId).setRouteId(routeId).setRouteVersionId(routeVersionId).setRouteProcessId(12L).setProcessId(13L)
                .setProductionConfigSnapshotJson("{\"outputMaterialIds\":[]}").setPlannedQuantitySnapshot(BigDecimal.TEN)
                .setErpFixedQuantitySnapshot(BigDecimal.TEN);
        snapshot.setTenantId(1L);
        snapshot.setDeleted(false);
        snapshots.insert(snapshot);
        var task = new MesPqcInspectionTaskDO().setId(20L).setActiveOrderId(1L).setWorkOrderId(workOrderId)
                .setRouteId(routeId).setRouteVersionId(routeVersionId).setQaProcessId(60L)
                .setRegulationVersionId(6L).setTaskStatus("CONFIRMED").setPlannedInspectionQuantity(2)
                .setQaItemCode("ITEM-1").setInspectionType("FIRST").setInspectionRuleKey("FIRST")
                .setShiftCode("ALL").setRoundNo(1).setInspectionGroupNo(1).setSuperseded(false)
                .setInspectionItemPlanJson("{\"ITEM-1\":2}").setInspectionSamplingPlanJson("{}")
                .setBusinessDate(LocalDate.of(2026, 9, 27))
                .setActualInspectionQuantity(2).setSubmittedEventId(30L).setSubmittedContentHash("previous-hash");
        task.setTenantId(1L);
        task.setDeleted(false);
        tasks.insert(task);
    }

    private void createTable(Class<?> type, String table) {
        var columns = new ArrayList<String>();
        for (Class<?> current = type; current != Object.class; current = current.getSuperclass()) {
            for (var field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                String name = field.getName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
                Class<?> fieldType = field.getType();
                String sqlType = fieldType == Long.class ? "BIGINT" : fieldType == Integer.class ? "INT"
                        : fieldType == Boolean.class ? "BOOLEAN" : fieldType == BigDecimal.class ? "DECIMAL(24,6)"
                        : fieldType == LocalDateTime.class ? "TIMESTAMP" : fieldType == LocalDate.class ? "DATE"
                        : "VARCHAR(10000)";
                columns.add(name + " " + sqlType + (name.equals("id") ? " PRIMARY KEY"
                        : name.equals("deleted") ? " DEFAULT FALSE" : ""));
            }
        }
        jdbc.execute("CREATE TABLE " + table + "(" + String.join(",", columns) + ")");
    }

    private MesTeamLeaderActiveOrderCompletionCommand completionCommand(MesProcessPoolActiveOrderDO order) {
        return new MesTeamLeaderActiveOrderCompletionCommand().setActiveOrderId(order.getId())
                .setExpectedVersion(order.getVersion()).setIdempotencyKey("complete-" + order.getId());
    }

    private MesTeamLeaderActiveOrderCompletionBackfillDraft completionDraft(MesProcessPoolActiveOrderDO order) {
        return new MesTeamLeaderActiveOrderCompletionBackfillDraft()
                .setWorkOrderId(workOrderId).setBatchCode("BATCH-9").setRouteId(routeId).setRouteVersionId(routeVersionId)
                .setSourceSnapshotHash("source-" + order.getId()).setFormalSourceSnapshotJson("{\"formal\":true}")
                .setSignatureSnapshotJson("{\"signature\":true}").setBatchRecordSourceIdsJson("[1]")
                .setProcessInspectionSourceIdsJson("[2]").setBatchRecordStatus("SUCCESS")
                .setProcessInspectionStatus("SUCCESS").setLossReportStatus("NOT_REQUIRED")
                .setBatchRecordId(order.getId()).setProcessInspectionId(order.getId())
                .setHasActualLoss(false).setLossQuantity(BigDecimal.ZERO)
                .setZeroLossConfirmationSnapshot("{\"confirmed\":true}")
                .setLossConditionFactsJson("[{\"processId\":13,\"status\":\"NO_LOSS\","
                        + "\"hasActualLoss\":false,\"lossQuantity\":0,"
                        + "\"zeroLossConfirmationSnapshot\":\"{\\\"confirmed\\\":true}\","
                        + "\"sourceHash\":\"loss-source-1\"}]");
    }
}
