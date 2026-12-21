package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesIncompleteProgressBackfillTest {
    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshots = mock();
    private final MesProcessPoolReportAllocationMapper allocations = mock();
    private final MesProcessPoolOrderProcessCompletionMapper completions = mock();
    private final MesPqcInspectionTaskMapper tasks = mock();
    private final MesPqcProcessInspectionAggregateDetailMapper details = mock();
    private final MesProProcessPoolEventMapper events = mock();
    private final MesProcessPoolSubmissionReviewMapper reviews = mock();
    private final MesTeamLeaderActiveOrderReleaseLossSourceReader lossReader = mock();
    private final MesProcessPoolActiveOrderCompletionBackfillMapper documents = mock();
    private final MesPqcConcessionProgressResolver concessions = new MesPqcConcessionProgressResolver(
            mock(MesProEdhrNonconformanceReviewMapper.class));
    private final MesProcessPoolActiveOrderDO order = new MesProcessPoolActiveOrderDO().setId(10L)
            .setLeaderUserId(20L).setWorkOrderId(30L).setRouteId(40L).setRouteVersionId(41L).setActiveStatus("ACTIVE");
    private final List<MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource> known = new ArrayList<>();
    private MesTeamLeaderActiveOrderCompletionBackfillPortImpl port;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        order.setTenantId(1L);
        var workOrders = mock(MesProWorkOrderMapper.class);
        when(workOrders.selectByIdForUpdate(30L)).thenReturn(MesProWorkOrderDO.builder()
                .id(30L).productId(50L).batchCode("B30").build());
        port = new MesTeamLeaderActiveOrderCompletionBackfillPortImpl(snapshots, allocations, completions, tasks,
                details, workOrders, lossReader, documents, mock(MesProcessPoolActiveOrderPickListBindingMapper.class),
                mock(MesProcessPoolActiveOrderPickListBindingItemMapper.class), events, reviews);
        ReflectionTestUtils.setField(port, "concessionProgressResolver", concessions);
        ReflectionTestUtils.setField(port, "replenishmentQuery", mock(MesActiveOrderReplenishmentQueryService.class));
        when(documents.insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class))).thenAnswer(call -> {
            var row = call.<MesProcessPoolActiveOrderCompletionBackfillDO>getArgument(0);
            row.setId("BATCH_RECORD".equals(row.getBackfillType()) ? 901L : 902L);
            return 1;
        });
        when(completions.updateById(any(MesProcessPoolOrderProcessCompletionDO.class))).thenReturn(1);
        route(1, false);
    }

    @AfterEach
    void clearTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void noReportsOrInspections083760WritesTwoDocumentsWithoutInventingSources() {
        var progress = new MesTeamLeaderActiveOrderCompletionProgressPortImpl(snapshots, allocations, tasks,
                events, mock(MesOrderExceptionInspector.class));
        ReflectionTestUtils.setField(progress, "pqcCoverageService", mock(MesOrderReleaseCompletenessService.class));
        ReflectionTestUtils.setField(progress, "completionMapper", completions);
        ReflectionTestUtils.setField(progress, "concessionProgressResolver", concessions);
        var actual = progress.read(20L, order);
        assertEquals(0, actual.getProductionProgressPercent().signum());
        assertEquals(0, actual.getInspectionProgressPercent().signum());
        var draft = prepareAndWrite(command(true, true, true));
        assertEquals("[]", draft.getBatchRecordSourceIdsJson());
        assertEquals("[]", draft.getProcessInspectionSourceIdsJson());
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        var signatures = JsonUtils.parseTree(draft.getSignatureSnapshotJson());
        for (var path : List.of("/allocations", "/completions", "/productionFacts/events", "/productionFacts/reviews",
                "/pqcTasks", "/pqcDetails")) assertEquals("[]", source.at(path).toString(), path);
        for (var key : List.of("productionCompletionSignatures", "pqcTaskSignatures", "pqcDetailSignatures")) {
            assertEquals("[]", signatures.path(key).toString(), key);
        }
        verify(completions, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
        verifyNoInteractions(events, reviews);
    }

    @ParameterizedTest
    @CsvSource({"10,true", "12,false"})
    void missingProcesses105784And083983OnlyFreezeAndUpdateApprovedRows(int missing, boolean inspected) {
        route(missing + 1, true);
        var completed = approvedProcess();
        if (inspected) {
            when(tasks.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task().setTaskStatus("CONFIRMED")));
            var detail = new MesPqcProcessInspectionAggregateDetailDO().setId(801L).setActiveOrderId(10L)
                    .setWorkOrderId(30L).setRouteId(40L).setRouteVersionId(41L).setRegulationVersionId(51L)
                    .setPqcTaskId(701L).setEventId(702L).setReviewId(703L).setSourcePqcRecordId(704L)
                    .setSourcePieceDetailId(705L).setActualInspectionQuantity(1).setItemCode("I1").setSampleNo(1);
            detail.setTenantId(1L);
            when(details.selectInitialDetails(10L, true)).thenReturn(List.of(detail));
        } else {
            when(tasks.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task()));
        }
        var draft = prepareAndWrite(command(true, true, !inspected));
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        assertEquals(missing + 1, source.path("snapshots").size());
        assertEquals(1, source.path("completions").size());
        assertEquals(401L, source.at("/productionFacts/events/0/id").asLong());
        assertEquals(601L, source.at("/productionFacts/reviews/0/id").asLong());
        assertEquals(List.of(201L, 301L), JsonUtils.parseArray(draft.getBatchRecordSourceIdsJson(), Long.class));
        assertEquals(inspected ? List.of(701L, 801L) : List.of(),
                JsonUtils.parseArray(draft.getProcessInspectionSourceIdsJson(), Long.class));
        verify(completions).updateById(completed);
        assertEquals(draft.getBatchRecordId(), completed.getBackfillExecutionId());
    }

    @Test
    void unapproved106164KeepsWarningButNoEventOrSignature() {
        var row = allocation().setReviewId(null);
        when(allocations.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(row));
        var cmd = command(true, true, true);
        var warning = new MesOrderException("REPORT_UNAPPROVED", "报工事件 401 未复核");
        cmd.getOrderExceptions().add(warning);
        var draft = prepareAndWrite(cmd);
        assertTrue(MesOrderException.fromSnapshot(draft.getFormalSourceSnapshotJson()).contains(warning));
        assertEquals("[]", draft.getBatchRecordSourceIdsJson());
        assertEquals("[]", JsonUtils.parseTree(draft.getFormalSourceSnapshotJson()).path("allocations").toString());
        verify(lossReader).read(argThat(request -> request.getPendingEventIds().equals(java.util.Set.of(401L))));
        verifyNoInteractions(events, reviews);
        verify(completions, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
    }

    @ParameterizedTest
    @CsvSource({"false,true,true", "true,false,true", "true,true,false"})
    void confirmationAndBothMatchingServerExceptionsAreRequiredForTwoGaps(boolean confirmed, boolean production, boolean pqc) {
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, command(confirmed, production, pqc)));
        verifyNoInteractions(documents, lossReader);
    }

    @Test
    void missingEvidenceDoesNotExcuseWrongBindingsOrOrphanDetails() {
        var cmd = command(true, true, true);
        var submitted = task().setActiveOrderId(99L);
        when(tasks.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(submitted));
        assertThrows(ServiceException.class, () -> port.prepare(20L, order, cmd));
        submitted.setActiveOrderId(10L);
        when(details.selectInitialDetails(10L, true)).thenReturn(List.of(new MesPqcProcessInspectionAggregateDetailDO()
                .setId(801L).setPqcTaskId(701L)));
        assertThrows(ServiceException.class, () -> port.prepare(20L, order, cmd));
        when(details.selectInitialDetails(10L, true)).thenReturn(List.of());
        submitted.setTaskStatus("CONFIRMED");
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, cmd));
        verifyNoInteractions(documents, lossReader);
    }

    @Test
    void foreignCompletionEventOrPendingAllocationCannotHideBehindAProductionGap() {
        var cmd = command(true, true, true);
        var completed = approvedProcess().setWorkOrderId(999L);
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, cmd));
        completed.setWorkOrderId(30L).setSourceEventIdsJson("[999]");
        assertThrows(ServiceException.class, () -> port.prepare(20L, order, cmd));
        completed.setSourceEventIdsJson("[401]").setLastReviewId(999L);
        assertThrows(ServiceException.class, () -> port.prepare(20L, order, cmd));
        completed.setLastReviewId(601L);
        cmd.getOrderExceptions().add(new MesOrderException("REPORT_UNAPPROVED", "未复核"));
        when(allocations.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(allocation(),
                allocation().setId(202L).setEventId(402L).setReviewId(null).setActiveOrderId(99L)));
        assertThrows(ServiceException.class, () -> port.prepare(20L, order, cmd));
        verifyNoInteractions(documents, lossReader);
    }

    @Test
    void approvedPartialQuantityNeedsOnlyConfirmationButAnAbsentProcessNeedsItsOwnException() {
        route(2, true);
        var row = approvedProcess().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.valueOf(9));
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, command(true, false, true)));
        route(1, true);
        var draft = port.prepare(20L, order, command(true, false, true)).setMaterializedBy(20L);
        port.write(draft, 10L);
        assertEquals("IN_PROGRESS", row.getCompletionStatus());
        assertEquals(BigDecimal.valueOf(9), row.getConfirmedQuantity());
        assertEquals(draft.getBatchRecordId(), row.getBackfillExecutionId());
    }

    @Test
    void zeroInspectionsRequireInspectionExceptionEvenForAnUnreviewedTask() {
        when(tasks.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task()));
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, command(true, true, false)));
        verifyNoInteractions(documents, lossReader);
    }

    @Test
    void writeCannotUseARequestFlagAloneToAcceptEmptyProduction() {
        var draft = port.prepare(20L, order, command(true, true, true)).setMaterializedBy(20L);
        draft.setFormalSourceSnapshotJson(draft.getFormalSourceSnapshotJson().replace(
                MesOrderException.PRODUCTION_INCOMPLETE, "REPORT_UNAPPROVED"));
        assertThrows(ServiceException.class, () -> port.write(draft, 10L));
        verify(completions, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
    }

    @Test
    void writeRejectsAnExtraRowNotFrozenByPrepare() {
        var draft = port.prepare(20L, order, command(true, true, true)).setMaterializedBy(20L);
        approvedProcess();
        assertThrows(ServiceException.class, () -> port.write(draft, 10L));
        verify(completions, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
    }

    @Test
    void zeroWithApprovedEvidenceRequiresSpecificConfirmationAndStillChecksSources() {
        route(2, true);
        var row = approvedProcess().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.ZERO);
        var request = command(true, true, true);
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, request));
        var snapshot = snapshots.selectListByActiveOrderIdForUpdate(10L).get(0);
        request.getOrderExceptions().add(MesOrderException.zeroQuantity(snapshot, row));
        row.setSourceEventIdsJson("[999]");
        assertThrows(ServiceException.class, () -> port.prepare(20L, order, request));
        row.setSourceEventIdsJson("[401]").setConfirmedQuantity(BigDecimal.ONE.negate());
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, request));
        row.setConfirmedQuantity(null);
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.prepare(20L, order, request));
        row.setConfirmedQuantity(BigDecimal.ZERO);
        var draft = prepareAndWrite(request);
        assertEquals(BigDecimal.ZERO, row.getConfirmedQuantity());
        assertEquals("IN_PROGRESS", row.getCompletionStatus());
        assertEquals(draft.getBatchRecordId(), row.getBackfillExecutionId());
        assertEquals(List.of(201L, 301L), JsonUtils.parseArray(draft.getBatchRecordSourceIdsJson(), Long.class));
        assertEquals(601L, JsonUtils.parseTree(draft.getSignatureSnapshotJson()).at("/productionCompletionSignatures/0/lastReviewId").asLong());
    }

    @Test
    void unreportedZeroIsFrozenSeparatelyAndNeverWrittenAsAReview() {
        var row = emptyAggregate();
        var request = command(true, true, true);
        request.getOrderExceptions().add(MesOrderException.zeroQuantity(snapshots.selectListByActiveOrderIdForUpdate(10L).get(0), row));
        var draft = prepareAndWrite(request);
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        assertEquals(301L, source.at("/unreportedZeroCompletions/0/id").asLong());
        assertEquals("[]", source.path("completions").toString());
        assertEquals("[]", draft.getBatchRecordSourceIdsJson());
        assertEquals("[]", JsonUtils.parseTree(draft.getSignatureSnapshotJson()).path("productionCompletionSignatures").toString());
        assertNull(draft.getLossQuantity());
        assertNull(row.getBackfillExecutionId());
        verify(completions, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
        verifyNoInteractions(events, reviews);
    }

    @Test
    void mixedOrderWritesOnlyTheRealReviewAndKeepsUnreportedLossPending() {
        route(2, true);
        var reported = approvedProcess();
        var empty = emptyAggregate().setId(302L).setRouteProcessId(102L).setProcessId(2L).setLastEventId(402L);
        when(completions.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(reported, empty));
        var request = command(true, true, true);
        request.getOrderExceptions().add(MesOrderException.zeroQuantity(snapshots.selectListByActiveOrderIdForUpdate(10L).get(1), empty));
        var draft = prepareAndWrite(request);
        var frozen = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        assertEquals(301L, frozen.at("/completions/0/id").asLong());
        assertEquals(302L, frozen.at("/unreportedZeroCompletions/0/id").asLong());
        assertEquals(List.of(201L, 301L), JsonUtils.parseArray(draft.getBatchRecordSourceIdsJson(), Long.class));
        verify(completions).updateById(reported);
        verify(completions, never()).updateById(empty);
        assertNull(draft.getLossQuantity());
    }

    @Test
    void unreportedZeroCannotHideDamagedSourcesOrChangeDuringWrite() {
        var row = emptyAggregate();
        var request = command(true, true, true);
        request.getOrderExceptions().add(MesOrderException.zeroQuantity(snapshots.selectListByActiveOrderIdForUpdate(10L).get(0), row));
        for (String invalid : List.of("", "null", "[", "[401]", "[]garbage")) {
            row.setSourceEventIdsJson(invalid);
            assertThrows(ServiceException.class, () -> port.prepare(20L, order, request));
        }
        row.setSourceEventIdsJson("[]").setLastReviewId(601L);
        assertThrows(ServiceException.class, () -> port.prepare(20L, order, request));
        row.setLastReviewId(null);
        var draft = port.prepare(20L, order, request).setMaterializedBy(20L);
        row.setLastEventId(999L);
        assertThrows(ServiceException.class, () -> port.write(draft, 10L));
        verify(completions, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
    }

    private MesProcessPoolOrderProcessCompletionDO emptyAggregate() {
        var row = new MesProcessPoolOrderProcessCompletionDO().setId(301L).setWorkOrderId(30L)
                .setRouteProcessId(101L).setProcessId(1L).setTargetQuantity(BigDecimal.TEN)
                .setConfirmedQuantity(BigDecimal.ZERO).setCompletionStatus("IN_PROGRESS").setLastEventId(401L)
                .setSourceEventIdsJson("[]").setSourceAllocationIdsJson("[ ]").setAggregateHash("empty")
                .setBackfillStatus("NOT_REQUIRED");
        row.setTenantId(1L);
        when(completions.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(row));
        return row;
    }

    private MesTeamLeaderActiveOrderCompletionBackfillDraft prepareAndWrite(MesTeamLeaderActiveOrderCompletionCommand cmd) {
        var draft = port.prepare(20L, order, cmd).setMaterializedBy(20L);
        port.write(draft, 10L);
        assertEquals(901L, draft.getBatchRecordId());
        assertEquals(902L, draft.getProcessInspectionId());
        assertTrue(MesPendingLossFacts.isPending(draft));
        return draft;
    }

    private MesTeamLeaderActiveOrderCompletionCommand command(boolean confirmed, boolean production, boolean pqc) {
        var issues = new ArrayList<MesOrderException>();
        issues.add(new MesOrderException(MesOrderException.PICK_LIST_MISSING, "缺领料单"));
        if (production) issues.add(new MesOrderException(MesOrderException.PRODUCTION_INCOMPLETE, "报工不完整"));
        if (pqc) issues.add(new MesOrderException(MesOrderException.PQC_INCOMPLETE, "检验不完整"));
        return new MesTeamLeaderActiveOrderCompletionCommand().setActiveOrderId(10L)
                .setConfirmIncompleteProgress(confirmed).setOrderExceptions(issues);
    }

    private void route(int count, boolean firstApproved) {
        var rows = LongStream.rangeClosed(1, count).mapToObj(i -> {
            var row = new MesProcessPoolActiveOrderProcessSnapshotDO().setId(100L + i).setActiveOrderId(10L)
                    .setWorkOrderId(30L).setRouteId(40L).setRouteVersionId(41L).setRouteProcessId(100L + i)
                    .setProcessId(i).setProcessNameSnapshot("工序" + i).setPlannedQuantitySnapshot(BigDecimal.TEN)
                    .setErpFixedQuantitySnapshot(BigDecimal.TEN).setProductionQuantityFactorSnapshot(BigDecimal.ONE)
                    .setProductionConfigSnapshotJson("{\"outputMaterialIds\":[]}");
            row.setTenantId(1L);
            return row;
        }).toList();
        when(snapshots.selectListByActiveOrderIdForUpdate(10L)).thenReturn(rows);
        var missing = rows.stream().skip(firstApproved ? 1 : 0).map(row -> new MesTeamLeaderActiveOrderReleaseBlocker()
                .setBlockerType("LOSS_SOURCE_NOT_FORMED").setObjectType("ROUTE_PROCESS")
                .setObjectId(row.getRouteProcessId().toString()).setRouteProcessId(row.getRouteProcessId())
                .setProcessId(row.getProcessId())).toList();
        when(lossReader.read(any())).thenReturn(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult()
                .setBlockers(missing).setProcessSources(known));
    }

    private MesProcessPoolOrderProcessCompletionDO approvedProcess() {
        var row = allocation();
        var event = new MesProProcessPoolEventDO().setId(401L).setWorkOrderId(30L).setRouteId(40L)
                .setRouteProcessId(101L).setProcessId(1L).setEventType("PRODUCTION_SUBMIT").setRawPayload("{}")
                .setActualEmployeeId(61L).setSignatureId(62L).setSignatureUserId(61L);
        event.setTenantId(1L);
        var review = new MesProcessPoolSubmissionReviewDO().setId(601L).setEventId(401L).setLeaderUserId(20L)
                .setLeaderType("PRODUCTION").setReviewStatus("APPROVED").setReviewedAt(LocalDateTime.of(2026, 12, 1, 9, 0))
                .setReviewSignatureId(602L).setReviewSignatureUserId(20L).setReviewSignatureSnapshotJson("""
                        {"signatureId":602,"actorId":20,"processPoolEventId":401,"actionType":"TEAM_LEADER_REVIEW",
                         "eventType":"PRODUCTION_SUBMIT","leaderType":"PRODUCTION","reviewStatus":"APPROVED"}
                        """);
        review.setTenantId(1L);
        var completion = new MesProcessPoolOrderProcessCompletionDO().setId(301L).setWorkOrderId(30L)
                .setRouteProcessId(101L).setProcessId(1L).setTargetQuantity(BigDecimal.TEN)
                .setConfirmedQuantity(BigDecimal.TEN).setCompletionStatus("COMPLETED").setLastEventId(401L)
                .setLastReviewId(601L).setSourceEventIdsJson("[401]").setSourceAllocationIdsJson("[201]").setAggregateHash("h");
        completion.setTenantId(1L);
        when(events.selectByIdForUpdateNowait(401L)).thenReturn(event);
        when(reviews.selectByIdForUpdateNowait(601L)).thenReturn(review);
        when(completions.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(completion));
        when(allocations.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(row));
        known.add(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource()
                .setSnapshot(snapshots.selectListByActiveOrderIdForUpdate(10L).get(0))
                .setDeterminationMode(MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE)
                .setEvent(event).setReview(review).setAllocation(row).setFeedback(MesProFeedbackDO.builder().id(501L)
                        .workOrderId(30L).routeId(40L).processId(1L).unqualifiedQuantity(BigDecimal.ZERO).build())
                .setLossDetails(List.of()).setFormalLossQuantity(BigDecimal.ZERO).setHasActualLoss(false)
                .setZeroLossConfirmed(true).setLossDecision("NO_LOSS").setReplenishmentSources(List.of()));
        return completion;
    }

    private MesProcessPoolReportAllocationDO allocation() {
        var row = new MesProcessPoolReportAllocationDO().setId(201L).setActiveOrderId(10L).setWorkOrderId(30L)
                .setRouteProcessId(101L).setProcessId(1L).setLeaderUserId(20L).setEventId(401L).setReviewId(601L)
                .setLifecycleStatus("CURRENT").setAllocatedQuantity(BigDecimal.TEN);
        row.setTenantId(1L);
        return row;
    }

    private MesPqcInspectionTaskDO task() {
        var task = new MesPqcInspectionTaskDO().setId(701L).setActiveOrderId(10L).setWorkOrderId(30L)
                .setRouteId(40L).setRouteVersionId(41L).setQaProcessId(52L).setRegulationVersionId(51L)
                .setTaskStatus("SUBMITTED").setSubmittedEventId(702L).setInspectionItemPlanJson("{\"I1\":1}")
                .setPlannedInspectionQuantity(1).setActualInspectionQuantity(1);
        task.setTenantId(1L);
        return task;
    }
}
