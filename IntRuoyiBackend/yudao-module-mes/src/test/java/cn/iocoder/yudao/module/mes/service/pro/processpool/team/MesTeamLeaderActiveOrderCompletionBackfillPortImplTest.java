package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderActiveOrderCompletionBackfillPortImplTest {

    @Mock private MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper;
    @Mock private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock private MesProcessPoolOrderProcessCompletionMapper completionMapper;
    @Mock private MesPqcInspectionTaskMapper taskMapper;
    @Mock private MesProEdhrNonconformanceReviewMapper nonconformanceMapper;
    @Mock private MesPqcProcessInspectionAggregateDetailMapper detailMapper;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesTeamLeaderActiveOrderReleaseLossSourceReader lossSourceReader;
    @Mock private MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper;
    @Mock private MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    @Mock private MesProcessPoolActiveOrderPickListBindingItemMapper pickListBindingItemMapper;
    @Mock private MesActiveOrderReplenishmentQueryService replenishmentQuery;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper eventMapper;
    @Mock private MesProcessPoolSubmissionReviewMapper reviewMapper;

    private MesTeamLeaderActiveOrderCompletionBackfillPortImpl port;

    @BeforeEach
    void setUp() {
        org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(true);
        port = new MesTeamLeaderActiveOrderCompletionBackfillPortImpl(snapshotMapper, allocationMapper,
                completionMapper, taskMapper, detailMapper, workOrderMapper, lossSourceReader, backfillMapper,
                pickListBindingMapper, pickListBindingItemMapper,
                eventMapper, reviewMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "replenishmentQuery", replenishmentQuery);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "concessionProgressResolver",
                new MesPqcConcessionProgressResolver(nonconformanceMapper));
        { org.springframework.test.util.ReflectionTestUtils.setField(port, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        var event = new MesProProcessPoolEventDO().setId(401L).setWorkOrderId(30L).setRouteId(40L)
                .setRouteProcessId(101L).setProcessId(1L).setEventType("PRODUCTION_SUBMIT").setRawPayload("{}")
                .setDeviceAccountId(341L).setActualEmployeeId(342L).setSignatureUserId(342L);
        event.setTenantId(1L);
        var review = new MesProcessPoolSubmissionReviewDO().setReviewRound(0).setId(601L).setEventId(401L).setLeaderUserId(20L)
                .setLeaderType("PRODUCTION").setReviewStatus("APPROVED").setReviewedAt(java.time.LocalDateTime.of(2026, 9, 24, 9, 0))
                .setReviewSignatureId(602L).setReviewSignatureUserId(20L)
                .setReviewSignatureSnapshotJson("{\"signatureId\":602,\"actorId\":20,\"processPoolEventId\":401,"
                        + "\"actionType\":\"TEAM_LEADER_REVIEW\",\"eventType\":\"PRODUCTION_SUBMIT\","
                        + "\"leaderType\":\"PRODUCTION\",\"reviewStatus\":\"APPROVED\"}");
        review.setTenantId(1L);
        org.mockito.Mockito.lenient().when(eventMapper.selectByIdForUpdateNowait(401L)).thenReturn(event);
        org.mockito.Mockito.lenient().when(reviewMapper.selectByIdForUpdateNowait(601L)).thenReturn(review);
        org.mockito.Mockito.lenient().when(pickListBindingMapper.selectListByActiveOrderId(10L))
                .thenReturn(List.of(MesProcessPoolActiveOrderPickListBindingDO.builder().id(8801L)
                        .activeOrderId(10L).workOrderId(30L).pickListId(9901L).sourceSnapshotHash("pick-hash").build()));
        org.mockito.Mockito.lenient().when(pickListBindingItemMapper.selectListByBindingId(8801L))
                .thenReturn(List.of(MesProcessPoolActiveOrderPickListBindingItemDO.builder().id(8811L)
                        .bindingId(8801L).pickListItemId(9911L).build()));
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(snapshot()));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(allocation()));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(completion()));
        org.mockito.Mockito.lenient().when(completionMapper.updateById(
                org.mockito.ArgumentMatchers.any(MesProcessPoolOrderProcessCompletionDO.class)))
                .thenReturn(1);
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task()));
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of(detail()));
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(30L)).thenReturn(workOrder());
        org.mockito.Mockito.lenient().when(backfillMapper.insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class)))
                .thenAnswer(invocation -> {
                    MesProcessPoolActiveOrderCompletionBackfillDO row = invocation.getArgument(0);
                    row.setId(switch (row.getBackfillType()) {
                        case MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD -> 1101L;
                        case MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION -> 1102L;
                        case MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_LOSS_REPORT -> 1103L;
                        case MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_NO_LOSS -> 1104L;
                        default -> throw new IllegalStateException("unexpected type");
                    });
                    return 1;
                });
    }

    @org.junit.jupiter.api.AfterEach
    void clearTransaction() {
        org.springframework.transaction.support.TransactionSynchronizationManager.clear();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,false,false", "true,false,false", "false,true,false",
            "true,true,false", "false,true,true"})
    void releaseCompletionReplaysExistingReceiptAfterItsOwnBackfillWrites(
            boolean confirmedPartial, boolean hasLoss, boolean historicalReceipt) {
        when(lossSourceReader.read(any())).thenReturn(lossSources(hasLoss ? new BigDecimal("2.5") : BigDecimal.ZERO));
        if (confirmedPartial) {
            when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(
                    completion().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.valueOf(9))));
        }
        var activeOrders = org.mockito.Mockito.mock(MesProcessPoolActiveOrderMapper.class);
        var receipts = org.mockito.Mockito.mock(MesProcessPoolActiveOrderCompletionReceiptMapper.class);
        var progress = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderCompletionProgressPort.class);
        var pickLists = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderPickListCompletionSourceService.class);
        var trace = org.mockito.Mockito.mock(MesActiveOrderTransferTraceService.class);
        var aggregation = org.mockito.Mockito.mock(MesPqcProcessInspectionAggregationService.class);
        var service = new MesTeamLeaderActiveOrderCompletionServiceImpl(activeOrders, receipts, progress,
                port, pickLists, trace, aggregation);
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        var audits = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class);
        List<cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand> auditCommands = new ArrayList<>();
        List<cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult> auditBindings = new ArrayList<>();
        when(audits.append(any())).thenAnswer(call -> {
            var command = call.<cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand>getArgument(0);
            assertEquals("mes.active-order.complete", command.getOperationId());
            long sequence = auditCommands.size() + 1L;
            var binding = new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult(
                    8000L + sequence, sequence, cn.hutool.crypto.digest.DigestUtil.sha256Hex(JsonUtils.toJsonString(command)), false);
            auditCommands.add(command); auditBindings.add(binding); return binding;
        });
        org.springframework.test.util.ReflectionTestUtils.setField(service, "gxpAuditService", audits);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "fixedTestCompletionSourceInitializer", org.mockito.Mockito.mock(MesFixedTestOrderCompletionSourceInitializer.class));
        var affected = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "affectedStateCollector", affected);
        var activeOrder = order().setVersion(2).setActiveStatus("ACTIVE");
        var stored = new java.util.concurrent.atomic.AtomicReference<MesProcessPoolActiveOrderCompletionReceiptDO>();
        // Unit boundary for receipt creation; actual audit/readback closure is exercised
        // by the isolated real-source producer. Tie this proof to the captured main binding.
        var creationVerifier = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationVerificationService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "creationVerifier", creationVerifier);
        when(creationVerifier.requireCompletionCreation(1L, 177L)).thenAnswer(call -> {
            var receipt = stored.get();
            assertNotNull(receipt);
            var main = auditBindings.get(auditBindings.size() - 1);
            return new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationEvidence(
                    "COMPLETION_V1", receipt.getId(), receipt.getId().toString(),
                    receipt.getCompletedVersion().toString(), receipt.getReceiptHash(),
                    main.eventId(), main.eventHash());
        });
        when(creationVerifier.requireCompletionTransactionId(1L, 177L))
                .thenReturn("unit-completion-main-transaction");
        when(receipts.selectByIdAndTenantId(177L, 1L)).thenAnswer(call -> stored.get());
        when(affected.captureCompletion(10L, 30L)).thenAnswer(call -> java.util.Map.of(
                "completionReceipts", stored.get() == null ? List.of() : List.of(stored.get())));
        when(activeOrders.selectByIdForUpdate(10L)).thenReturn(activeOrder);
        when(receipts.selectByActiveOrderIdForUpdate(10L)).thenAnswer(call -> stored.get());
        when(receipts.selectByActiveOrderId(10L)).thenAnswer(call -> stored.get());
        when(receipts.selectByIdempotencyKey(any())).thenAnswer(call -> stored.get());
        when(progress.read(20L, activeOrder)).thenReturn(new MesTeamLeaderActiveOrderCompletionProgress()
                .setProductionProgressPercent(BigDecimal.valueOf(confirmedPartial ? 90 : 100))
                .setInspectionProgressPercent(BigDecimal.valueOf(100)));
        when(activeOrders.markCompleted(10L, 2, 20L)).thenAnswer(call -> {
            activeOrder.setVersion(3).setBusinessStatus("COMPLETED"); return 1;
        });
        when(receipts.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(call -> {
            var receipt = call.<MesProcessPoolActiveOrderCompletionReceiptDO>getArgument(0);
            receipt.setId(177L); stored.set(receipt); return 1;
        });
        if (hasLoss) {
            snapshotMapper.selectListByActiveOrderIdForUpdate(10L).get(0)
                    .setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001]}");
            allocationMapper.selectListByActiveOrderIdForUpdate(10L).get(0).setLifecycleStatus("CURRENT");
            eventMapper.selectByIdForUpdateNowait(401L).setReportOutputQuantity(BigDecimal.TEN)
                    .setRawPayload("{\"outputQuantity\":10,\"materialDetails\":[{\"materialId\":1001,\"outputQuantity\":8.25}]}");
        }
        var first = service.completeForRelease(20L, new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(10L).setIdempotencyKey("release-round-1")
                .setConfirmNoReplenishmentInfo(true).setConfirmIncompleteProgress(confirmedPartial));
        // Even when the route produces the order product, completion stores only the original production evidence.
        var snapshot = JsonUtils.parseTree(stored.get().getFormalSourceSnapshotJson());
        assertFalse(snapshot.has("finishedOutput"));
        assertTrue(snapshot.has("productionFacts"));
        if (historicalReceipt) {
            useArchivedReceiptFixture(stored.get());
        }
        String receiptHash = stored.get().getReceiptHash();
        assertEquals(2, auditCommands.size());
        var part = JsonUtils.parseTree(auditCommands.get(1).getAfterState().getCanonicalJson())
                .path("affectedRowAuditManifest").path("parts").path(0);
        assertEquals(auditBindings.get(0).eventId().longValue(), part.path("eventId").asLong());
        assertEquals(auditBindings.get(0).ledgerSequence().longValue(), part.path("ledgerSequence").asLong());
        assertEquals(auditBindings.get(0).eventHash(), part.path("eventHash").asText());
        // Models MyBatis audit-field writeback when Tx-A updates the completion rows.
        var completion = completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L)).get(0);
        completion.setUpdateTime(java.time.LocalDateTime.of(2026, 9, 22, 13, 41));
        completion.setUpdater("20");
        var second = service.completeForRelease(20L, new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(10L).setIdempotencyKey("release-round-2"));
        assertEquals(first.getCompletionReceiptId(), second.getCompletionReceiptId());
        assertEquals(receiptHash, second.getReceiptHash());
        verify(audits, org.mockito.Mockito.times(2)).append(any());
        verify(receipts, org.mockito.Mockito.times(1)).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
        verify(activeOrders, org.mockito.Mockito.times(1)).markCompleted(10L, 2, 20L);
        verify(backfillMapper, org.mockito.Mockito.times(hasLoss ? 3 : 2)).insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class));

        if (historicalReceipt) {
            var event = eventMapper.selectByIdForUpdateNowait(401L);
            event.setReportOutputQuantity(BigDecimal.ONE);
            assertThrows(ServiceException.class, () -> service.completeForRelease(20L,
                    new MesTeamLeaderActiveOrderReleaseApplyCommand().setActiveOrderId(10L).setIdempotencyKey("changed-event")));
            event.setReportOutputQuantity(BigDecimal.TEN);
        }
        var changed = pickListItem();
        changed.setLotNumber("REAL-SOURCE-CHANGE");
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(changed));
        assertThrows(ServiceException.class, () -> service.completeForRelease(20L, new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(10L).setIdempotencyKey("release-round-3")));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(pickListItem()));
        completion.setBackfillExecutionId(999999L);
        assertThrows(ServiceException.class, () -> service.completeForRelease(20L, new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(10L).setIdempotencyKey("wrong-backfill-binding")));
        completion.setBackfillExecutionId(stored.get().getBatchRecordId());
        stored.get().setReceiptHash("tampered");
        assertThrows(ServiceException.class, () -> service.completeForRelease(20L, new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(10L).setIdempotencyKey("tampered-receipt")));
        verify(receipts, org.mockito.Mockito.times(1)).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    private static void useArchivedReceiptFixture(MesProcessPoolActiveOrderCompletionReceiptDO receipt) {
        var source = (ObjectNode) MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer
                .parseExact(receipt.getFormalSourceSnapshotJson());
        source.putObject("finishedOutput").put("snapshotId", 101L).put("productId", 1001L)
                .put("wholeOrderRework", false).put("quantity", new BigDecimal("8.25"));
        ((ObjectNode) source.at("/productionFacts/events/0")).put("reportOutputQuantity", BigDecimal.TEN);
        receipt.setFormalSourceSnapshotJson(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer
                .canonicalize(source.toString()));
        receipt.setSourceSnapshotHash(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer
                .sourceSnapshotHash(receipt.getFormalSourceSnapshotJson(), receipt.getLossConditionFactsJson()));
        receipt.setRequestPayloadHash(cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                "10|2|" + receipt.getRequestIdempotencyKey() + "|true|outputSnapshotId=101"));
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
    }

    @Test
    void confirmedPartialProductionPreservesQuantityAndWritesFormalEvidence() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var partial = completion().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.valueOf(9));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(partial));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                task(), task(702L, 1).setTaskStatus("PENDING").setSubmittedEventId(null)));
        var draft = port.prepare(20L, order(), command().setConfirmIncompleteProgress(true));
        assertTrue(JsonUtils.parseTree(draft.getFormalSourceSnapshotJson()).path("confirmIncompleteProgress").asBoolean());
        draft.setMaterializedBy(20L);
        port.write(draft, 10L);
        assertEquals(BigDecimal.valueOf(9), partial.getConfirmedQuantity());
        assertEquals(BigDecimal.TEN, partial.getTargetQuantity());
        assertEquals(1101L, draft.getBatchRecordId());
        assertEquals(1102L, draft.getProcessInspectionId());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,false", "true,false", "false,true", "true,true"})
    void signedTaskConcessionFreezesOriginalFailedSubmissionWithoutFakeAggregate(boolean partial, boolean onlyConcession) {
        var submitted = task(702L, 1).setSubmittedEventId(402L).setTaskStatus("SUBMITTED");
        submitted.setTenantId(1L);
        var inspectionTasks = new ArrayList<MesPqcInspectionTaskDO>();
        inspectionTasks.add(submitted);
        if (!onlyConcession) inspectionTasks.add(task());
        if (partial) inspectionTasks.add(task(703L, 1).setTaskStatus("PENDING").setSubmittedEventId(null));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(inspectionTasks);
        if (onlyConcession) when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of());
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var now = java.time.LocalDateTime.of(2026, 12, 17, 12, 30);
        var qa = new MesProEdhrNonconformanceReviewDO().setTenantId(1L).setId(900L)
                .setActiveOrderId(10L).setWorkOrderId(30L).setSourceType("PQC_SUBMISSION").setSourceId(402L)
                .setDisposition("concession_release").setReviewStatus("closed").setClosedAt(now).setUnfrozenAt(now)
                .setQaUserId(50L).setQaSignature("电子签名#60").setReviewOpinion("批准本项让步").setReviewMaterialUrl("/qa/900")
                .setTraceSnapshotJson("""
                    {"reviewId":900,"sourceType":"PQC_SUBMISSION","sourceId":402,"disposition":"concession_release",
                     "reviewOpinion":"批准本项让步","nonconformanceReason":"尺寸偏差",
                     "qaSignatureSnapshotJson":{"actionType":"QA_DISPOSITION","reviewId":900,"qaUserId":50,
                     "disposition":"concession_release","signatureId":60,"aggregateHash":"signed-qa-hash"}}
                    """);
        when(nonconformanceMapper.selectLatestBySourceIds("PQC_SUBMISSION", java.util.Set.of(402L), 1L))
                .thenReturn(List.of(qa));

        var draft = port.prepare(20L, order(), command().setConfirmIncompleteProgress(partial));
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        var evidence = source.path("pqcConcessions");
        assertEquals(1, evidence.size());
        assertEquals(702L, evidence.get(0).path("taskId").asLong());
        assertEquals(402L, evidence.get(0).path("submittedEventId").asLong());
        assertEquals(900L, evidence.get(0).path("reviewId").asLong());
        assertEquals(qa.getTraceSnapshotJson(), evidence.get(0).path("traceSnapshotJson").asText());
        assertEquals(evidence, JsonUtils.parseTree(draft.getSignatureSnapshotJson()).path("pqcConcessions"));
        assertEquals("SUBMITTED", source.path("pqcTasks").get(0).path("taskStatus").asText());
        assertEquals(onlyConcession ? 1 : 2, source.path("pqcTasks").size());
        assertEquals(onlyConcession ? 0 : 1, source.path("pqcDetails").size());
        assertEquals(onlyConcession ? List.of(702L) : List.of(701L, 702L, 801L),
                JsonUtils.parseArray(draft.getProcessInspectionSourceIdsJson(), Long.class));
        draft.setMaterializedBy(20L);
        port.write(draft, 10L);
        assertEquals(1102L, draft.getProcessInspectionId());
    }

    @Test
    void legacySimulationRequiresExactPreviewAndPreservesOriginalEvidence() {
        var sources = lossSources(BigDecimal.ZERO);
        var source = sources.getProcessSources().get(0).setDeterminationMode(MesCompletionLossCheck.LEGACY_SIMULATION)
                .setZeroLossConfirmed(false);
        source.getEvent().setRawPayload("{}").setSignatureSnapshot("original");
        when(lossSourceReader.read(any())).thenReturn(sources);
        var check = MesCompletionLossCheck.inspect(sources, List.of(snapshot()));
        assertThrows(ServiceException.class, () -> port.prepare(20L, order(), command()));
        var request = command().setSimulationLossReviewKey(check.reviewKey());
        source.getEvent().setSignatureSnapshot("changed");
        assertThrows(ServiceException.class, () -> port.prepare(20L, order(), request));
        org.mockito.Mockito.verifyNoInteractions(backfillMapper);
        source.getEvent().setSignatureSnapshot("original");
        var draft = port.prepare(20L, order(), request);
        assertTrue(draft.getFormalSourceSnapshotJson().contains(check.reviewKey()));
        assertTrue(draft.getFormalSourceSnapshotJson().contains(MesCompletionLossCheck.LEGACY_SIMULATION));
        assertEquals("original", source.getEvent().getSignatureSnapshot());
        assertEquals("NOT_REQUIRED", draft.getLossReportStatus());
        var receipt = new MesProcessPoolActiveOrderCompletionReceiptDO().setLossQuantity(draft.getLossQuantity())
                .setHasActualLoss(false).setLossConditionFactsJson(draft.getLossConditionFactsJson());
        assertEquals(MesCompletionLossCheck.LEGACY_SIMULATION, MesFormalProductionLossSummary.fromReceipt(receipt).getDeterminationMode());
    }

    @Test
    void noLossMaterializesOnlyBatchAndInspectionRows() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));

        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = port.prepare(20L, order(), command());
        draft.setMaterializedBy(20L);
        port.write(draft, 10L);

        assertFalse(draft.getHasActualLoss());
        assertTrue(draft.getFormalSourceSnapshotJson().contains("pickListBindingItems"));
        assertTrue(draft.getSignatureSnapshotJson().contains("productionCompletionSignatures"));
        assertEquals(1L, draft.getTenantId());
        assertEquals("NOT_REQUIRED", draft.getLossReportStatus());
        ArgumentCaptor<MesProcessPoolActiveOrderCompletionBackfillDO> captor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderCompletionBackfillDO.class);
        verify(backfillMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(row -> row.getTenantId().equals(1L)));
        assertFalse(captor.getAllValues().stream().anyMatch(row ->
                MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_NO_LOSS.equals(row.getBackfillType())));
        assertFalse(captor.getAllValues().stream().anyMatch(row ->
                MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_LOSS_REPORT.equals(row.getBackfillType())));
        assertEquals(1101L, draft.getBatchRecordId());
        assertEquals(1102L, draft.getProcessInspectionId());
        verify(completionMapper).updateById(org.mockito.ArgumentMatchers.argThat(
                (MesProcessPoolOrderProcessCompletionDO row) ->
                MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_SUCCESS.equals(row.getBackfillStatus())
                        && Long.valueOf(1101L).equals(row.getBackfillExecutionId())));
    }

    @Test
    void writerProducesCanonicalSourceJsonThatSurvivesJsonDatabaseFormatting() throws Exception {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));

        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = port.prepare(20L, order(), command());
        String formalJson = draft.getFormalSourceSnapshotJson();
        String lossJson = draft.getLossConditionFactsJson();

        assertEquals(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.canonicalize(formalJson),
                formalJson);
        assertEquals(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.canonicalize(lossJson),
                lossJson);
        assertEquals(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(
                        formalJson, lossJson), draft.getSourceSnapshotHash());
        assertTrue(JsonUtils.getObjectMapper().readTree(formalJson).path("activeOrderBinding").path("id")
                .isIntegralNumber());

        String equivalentFormalJson = "  " + reverseObjectOrder(formalJson) + "  ";
        assertEquals(draft.getSourceSnapshotHash(),
                MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(
                        equivalentFormalJson, "  " + lossJson + "  "));
    }

    private String reverseObjectOrder(String json) throws Exception {
        return reverseObjectOrder(JsonUtils.getObjectMapper().readTree(json)).toString();
    }

    private JsonNode reverseObjectOrder(JsonNode node) {
        if (node.isObject()) {
            ObjectNode result = JsonNodeFactory.instance.objectNode();
            List<String> names = new ArrayList<>();
            node.fieldNames().forEachRemaining(names::add);
            names.sort(Comparator.reverseOrder());
            for (String name : names) {
                result.set(name, reverseObjectOrder(node.get(name)));
            }
            return result;
        }
        if (node.isArray()) {
            ArrayNode result = JsonNodeFactory.instance.arrayNode();
            node.elements().forEachRemaining(child -> result.add(reverseObjectOrder(child)));
            return result;
        }
        return node;
    }

    @Test
    void noReplenishmentIsEvaluatedWithoutClaimingLeaderConfirmation() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var draft = port.prepare(20L, order(), command());
        verify(lossSourceReader).read(any());
        assertTrue(draft.getZeroLossConfirmationSnapshot().contains("\"evaluatedBy\":20"));
        assertTrue(draft.getZeroLossConfirmationSnapshot().contains("\"determinationMode\":\"APPROVED_PRODUCTION_LOSS_V1\""));
        assertFalse(draft.getZeroLossConfirmationSnapshot().contains("confirmNoReplenishmentInfo"));
        assertFalse(draft.getZeroLossConfirmationSnapshot().contains("\"confirmedBy\""));
    }

    @Test
    void invalidReplenishmentPreservesTheSourceErrorAndWritesNothing() {
        when(lossSourceReader.read(any())).thenReturn(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult()
                .setProcessSources(List.of()).setBlockers(List.of(new MesTeamLeaderActiveOrderReleaseBlocker()
                        .setBlockerType("LOSS_REPLENISHMENT_SOURCE_INVALID"))));
        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command()));
        assertTrue(error.getMessage().contains("LOSS_REPLENISHMENT_SOURCE_INVALID"));
        org.mockito.Mockito.verifyNoInteractions(backfillMapper);
    }

    @Test
    void completionPreservesEveryLossBlockerAndItsProcessingEvidence() {
        var unbound = new MesTeamLeaderActiveOrderReleaseBlocker()
                .setBlockerType("LOSS_REPLENISHMENT_MATERIAL_UNBOUND")
                .setFieldCode("materialCode")
                .setObjectType("REPLENISHMENT_ITEM").setObjectId("379").setObjectCode("SIM-COPY-BL")
                .setReason("补料物料尚未关联所属工序").setSuggestion("请在订单详情签名关联");
        var unsigned = new MesTeamLeaderActiveOrderReleaseBlocker()
                .setBlockerType("LOSS_SIGNATURE_REQUIRED").setObjectType("PROCESS").setObjectId("101")
                .setRouteProcessId(101L).setProcessId(1L).setReason("正式损耗签名不完整")
                .setSuggestion("请核对正式损耗签名");
        when(lossSourceReader.read(any())).thenReturn(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult()
                .setProcessSources(List.of()).setBlockers(List.of(unbound, unsigned)));
        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command()));
        var response = cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowExceptionAdvice.toResult(error);
        assertTrue(response.getCode() != 0);
        var blockers = response.getData().getBlockers();
        assertEquals(2, blockers.size());
        assertEquals(unbound.getReason(), blockers.get(0).getReason());
        assertEquals(unbound.getSuggestion(), blockers.get(0).getSuggestion());
        assertEquals("379", blockers.get(0).getObjectId());
        assertEquals("SIM-COPY-BL", blockers.get(0).getObjectCode());
        assertEquals(unbound.getFieldCode(), blockers.get(0).getFieldCode());
        assertEquals(101L, blockers.get(1).getRouteProcessId());
        org.mockito.Mockito.verifyNoInteractions(backfillMapper);
    }

    @Test
    void missingFeedbackIsPendingWhileKnownPositiveLossRemainsVisibleAndImmutable() {
        var next = snapshot(102L, 2L).setProcessNameSnapshot("包装");
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(snapshot(), next));
        var missing = new MesTeamLeaderActiveOrderReleaseBlocker().setBlockerType("LOSS_SOURCE_NOT_FORMED")
                .setObjectType("ROUTE_PROCESS").setObjectId("102").setRouteProcessId(102L).setProcessId(2L);
        var facts = lossSources(BigDecimal.ONE).setBlockers(List.of(missing));
        facts.getProcessSources().get(0).setDeterminationMode(MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE);
        when(lossSourceReader.read(any())).thenReturn(facts);
        var preview = MesCompletionLossCheck.inspect(facts, List.of(snapshot(), next));
        assertTrue(preview.blockers().isEmpty());
        assertTrue(preview.pending().get(0).message().contains("包装"));
        var request = command().setConfirmIncompleteProgress(true).setOrderExceptions(List.of(
                new MesOrderException(MesOrderException.PRODUCTION_INCOMPLETE, "未全部报工")));
        var draft = port.prepare(20L, order(), request).setMaterializedBy(20L);
        assertTrue(MesPendingLossFacts.isPending(draft));
        assertEquals(null, draft.getLossQuantity());
        assertEquals(null, draft.getHasActualLoss());
        assertEquals(null, draft.getZeroLossConfirmationSnapshot());
        port.write(draft, 10L);
        verify(backfillMapper, org.mockito.Mockito.times(2)).insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class));
        var receipt = new MesProcessPoolActiveOrderCompletionReceiptDO().setLossReportStatus(draft.getLossReportStatus())
                .setFormalSourceSnapshotJson(draft.getFormalSourceSnapshotJson()).setLossConditionFactsJson(draft.getLossConditionFactsJson());
        var summary = MesFormalProductionLossSummary.fromReceipt(receipt);
        assertEquals("PENDING", summary.getStatus());
        assertEquals(BigDecimal.ONE, summary.getSources().get(0).getLossQuantity());
        assertEquals(102L, summary.getBlockers().get(0).getRouteProcessId());
        assertFalse(MesPendingLossFacts.isPending(receipt.setLossQuantity(BigDecimal.ZERO)));
        assertFalse(MesPendingLossFacts.isPending(receipt.setLossQuantity(null).setLossConditionFactsJson("[]")));
        missing.setProcessId(99L);
        assertThrows(ServiceException.class, () -> port.prepare(20L, order(), request));
    }

    @Test
    void completionPreviewAndLockedBackfillUseOnlyProductionForAllocationMatching() {
        var loss = allocation(202L, 101L).setEventId(402L).setReviewId(602L)
                .setAllocatedQuantity(BigDecimal.ZERO).setAllocationMode("FRONTLINE_LOSS");
        var rows = List.of(loss, allocation());
        var progress = new MesTeamLeaderActiveOrderCompletionProgress()
                .setProductionProgressPercent(BigDecimal.valueOf(100)).setInspectionProgressPercent(BigDecimal.valueOf(100));
        var process = snapshot().setProcessNameSnapshot("粗洗");
        assertTrue(port.previewProductionBlockers(order(), List.of(process), rows,
                List.of(completion()), progress, lossSources(BigDecimal.ONE)).isEmpty());
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(rows);
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ONE));
        assertEquals(BigDecimal.ONE, port.prepare(20L, order(), command()).getLossQuantity());
        loss.setReviewId(null);
        var blockers = port.previewProductionBlockers(order(), List.of(process), rows,
                List.of(completion()), progress, lossSources(BigDecimal.ONE));
        assertEquals(1, blockers.size());
        assertEquals("LOSS_ONLY_REVIEW_REQUIRED", blockers.get(0).code());
        assertTrue(blockers.get(0).message().contains("粗洗"));
        assertTrue(blockers.get(0).message().contains("单独报损尚未复核"));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () ->
                port.prepare(20L, order(), command()));

        // 待审报损不能遮掉另一项来源不一致的阻断。
        blockers = port.previewProductionBlockers(order(), List.of(snapshot().setProcessNameSnapshot("精洗")),
                List.of(allocation(), loss), List.of(completion().setSourceAllocationIdsJson("[201,202]")),
                progress, lossSources(BigDecimal.ZERO));
        assertEquals(2, blockers.size());
        assertTrue(blockers.stream().anyMatch(b -> "LOSS_ONLY_REVIEW_REQUIRED".equals(b.code())
                && b.message().contains("精洗")));
        assertTrue(blockers.stream().anyMatch(b -> "PRODUCTION_COMPLETION_SOURCE_ALLOCATIONS".equals(b.code())));
    }

    @Test
    void approvedProductionLossWithoutReplenishmentMaterializesLossRecord() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ONE));

        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = port.prepare(20L, order(), command());
        draft.setMaterializedBy(20L);
        port.write(draft, 10L);

        assertTrue(draft.getHasActualLoss());
        assertEquals(BigDecimal.ONE, draft.getLossQuantity());
        assertEquals(1103L, draft.getLossRecordId());
        assertEquals("[401]", draft.getLossSourceIdsJson());
        var condition = JsonUtils.parseTree(draft.getLossConditionFactsJson()).get(0);
        assertEquals("APPROVED_PRODUCTION_LOSS_V1", condition.path("determinationMode").asText());
        assertEquals(401L, condition.path("eventId").asLong());
        assertEquals(501L, condition.path("feedbackId").asLong());
        assertEquals(601L, condition.path("reviewId").asLong());
        assertEquals(1, condition.path("lossDetails").size());
        ArgumentCaptor<MesProcessPoolActiveOrderCompletionBackfillDO> captor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderCompletionBackfillDO.class);
        verify(backfillMapper, org.mockito.Mockito.times(3)).insert(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(row ->
                MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_LOSS_REPORT.equals(row.getBackfillType())));
        assertFalse(captor.getAllValues().stream().anyMatch(row ->
                MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_NO_LOSS.equals(row.getBackfillType())));
    }

    @Test
    void invalidLossDraftMustFailBeforeAnyMaterializationRow() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = port.prepare(20L, order(), command())
                .setMaterializedBy(20L).setHasActualLoss(true).setLossQuantity(BigDecimal.ONE)
                .setLossRecordId(null).setLossReportStatus("SUCCESS");

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> port.write(draft, 10L));

        org.mockito.Mockito.verifyNoInteractions(backfillMapper);
    }

    @Test
    void blockedLossDraftMustFailBeforeAnyMaterializationRow() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = port.prepare(20L, order(), command())
                .setMaterializedBy(20L)
                .setLossConditionFactsJson("[{\"processId\":1,\"status\":\"BLOCKED\","
                        + "\"hasActualLoss\":false,\"lossQuantity\":0,\"sourceHash\":\"blocked-hash\"}]");

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> port.write(draft, 10L));

        org.mockito.Mockito.verifyNoInteractions(backfillMapper);
    }

    @Test
    void completionFreezesTheExplicitProcessMappingWithTheActualErpLine() {
        String config = """
                {"routeProcessId":101,"inputMaterialIds":[11],"replacementInputCodes":{"11":"A"},
                 "inputReplacements":[{"productCode":"P","inputIds":["11"],"materialCode":"B"}]}
                """;
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                snapshot().setProductionConfigSnapshotJson(config).setProcessNameSnapshot("组装")));
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(
                MesProcessPoolActiveOrderPickListBindingDO.builder().id(8801L).activeOrderId(10L)
                        .workOrderId(30L).pickListId(9901L).sourceSnapshotHash("pick-hash").sourceBillNo("L1").build()));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(
                pickListItem().setMaterialNumber("B").setSourceLineKey("L1-1").setLotNumber("LOT1")
                        .setActualQuantity(BigDecimal.TEN).setUnitName("件")));
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var registry = org.mockito.Mockito.mock(ReplacementLotRegistry.class);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "lotRegistry", registry);
        when(registry.issue(any(), any())).thenReturn("ZER4");
        var draft = port.prepare(20L, order(), command());
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        var numbers = source.path(MappedLotNumbers.KEY);
        assertEquals(1, numbers.size());
        assertEquals("ZER4", numbers.get(0).path("number").asText());
        assertEquals("LOT1", numbers.get(0).path("lot").asText());
        var row = source.path("mappedInputLots").get(0);
        assertEquals("A", row.path("code").asText());
        assertEquals("LOT1", row.path("lots").path("B").asText());
        assertEquals("L1-1", row.path("lines").get(0).asText());
        assertEquals(9911L, row.path("pickItemIds").get(0).asLong());
        assertEquals("B", source.path("pickListBindingItems").path("8801").get(0).path("materialNumber").asText());
        assertEquals(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(
                draft.getFormalSourceSnapshotJson(), draft.getLossConditionFactsJson()), draft.getSourceSnapshotHash());
        port.write(draft.setMaterializedBy(20L), 10L);
        var receipt = MesProcessPoolActiveOrderCompletionReceiptDO.builder().batchRecordId(draft.getBatchRecordId())
                .formalSourceSnapshotJson(draft.getFormalSourceSnapshotJson()).sourceSnapshotHash(draft.getSourceSnapshotHash())
                .signatureSnapshotJson(draft.getSignatureSnapshotJson()).lossConditionFactsJson(draft.getLossConditionFactsJson())
                .build();
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        assertTrue(port.matchesReceiptSources(20L, order(), command(), receipt));
        when(replenishmentQuery.readSources(30L)).thenReturn(List.of(new MesActiveOrderReplenishmentQueryService.Line(
                "22", "23", "S1", "MO30", "B", "补料", "LOT2", BigDecimal.ONE, "C", "hash")));
        assertFalse(port.matchesReceiptSources(20L, order(), command(), receipt));
        verify(registry, org.mockito.Mockito.times(1)).issue(any(), any());
    }

    @Test
    void approvedErpPickListAllowsPreparationWithoutLocalWarehouseIssue() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var draft = port.prepare(20L, order(), command());
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        assertEquals(9901L, source.path("pickListBindings").get(0).path("pickListId").asLong());
        assertEquals(9911L, source.path("pickListBindingItems").path("8801").get(0).path("pickListItemId").asLong());
        assertFalse(source.has("formalProductIssues"));
        assertFalse(source.has("orderExceptions"));
    }

    @Test
    void explicitMissingPickListFreezesEmptyCollectionsAndReplaysOriginalExceptions() {
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of());
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var issues = List.of(new MesOrderException("PICK_LIST_MISSING", "无可用领料单"),
                new MesOrderException("PICK_LIST_MATERIAL_MISSING", "缺少实领记录"));
        var draft = port.prepare(20L, order(), command().setOrderExceptions(issues));
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        assertEquals(issues, MesOrderException.fromSnapshot(draft.getFormalSourceSnapshotJson()));
        assertEquals("[]", source.path("pickListBindings").toString());
        assertEquals("{}", source.path("pickListBindingItems").toString());
        assertEquals(List.of(201L, 301L), JsonUtils.parseArray(draft.getBatchRecordSourceIdsJson(), Long.class));
        assertEquals(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(
                draft.getFormalSourceSnapshotJson(), draft.getLossConditionFactsJson()), draft.getSourceSnapshotHash());
        var changedIssues = List.of(new MesOrderException("PICK_LIST_MISSING", "不同说明"), issues.get(1));
        var changed = port.prepare(20L, order(), command().setOrderExceptions(changedIssues));
        org.junit.jupiter.api.Assertions.assertNotEquals(draft.getSourceSnapshotHash(), changed.getSourceSnapshotHash());

        port.write(draft.setMaterializedBy(20L), 10L);
        var receipt = MesProcessPoolActiveOrderCompletionReceiptDO.builder().batchRecordId(draft.getBatchRecordId())
                .formalSourceSnapshotJson(draft.getFormalSourceSnapshotJson()).sourceSnapshotHash(draft.getSourceSnapshotHash())
                .signatureSnapshotJson(draft.getSignatureSnapshotJson()).lossConditionFactsJson(draft.getLossConditionFactsJson())
                .build();
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        assertTrue(port.matchesReceiptSources(20L, order(), command(), receipt));
        assertTrue(port.matchesReceiptSources(20L, order(), command().setOrderExceptions(changedIssues), receipt));
        org.mockito.Mockito.verifyNoInteractions(pickListBindingItemMapper);
    }

    @Test
    void unrelatedExceptionCannotWaiveMissingPicksAndMissingPicksCannotWaiveBrokenBindings() {
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of());
        var missing = command().setOrderExceptions(List.of(new MesOrderException("PICK_LIST_MISSING", "缺少领料单")));
        assertTrue(assertThrows(ServiceException.class, () -> port.prepare(20L, order(), missing))
                .getMessage().contains("FORMAL_PICK_LIST_BINDING_ITEMS_REQUIRED"));
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of());
        var unrelated = command().setOrderExceptions(List.of(new MesOrderException("PICK_LIST_CHANGED", "来源变更")));
        assertThrows(ServiceException.class, () -> port.prepare(20L, order(), unrelated));
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> port.prepare(20L, order(), missing));
        org.mockito.Mockito.verifyNoInteractions(lossSourceReader, backfillMapper);
    }

    @Test
    void extraPendingReportIsRecordedOnceAndExcludedFromAllFormalProductionEvidence() {
        var pending = allocation(202L, 101L).setEventId(402L).setReviewId(null).setLifecycleStatus("CURRENT");
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(allocation(), pending));
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var issues = List.of(new MesOrderException("REPORT_UNAPPROVED", "额外报工未复核"));
        var draft = port.prepare(20L, order(), command().setOrderExceptions(issues));
        var source = JsonUtils.parseTree(draft.getFormalSourceSnapshotJson());
        assertEquals(issues, MesOrderException.fromSnapshot(draft.getFormalSourceSnapshotJson()));
        assertEquals(1, source.path("allocations").size());
        assertEquals(201L, source.at("/allocations/0/id").asLong());
        assertEquals(1, source.at("/productionFacts/events").size());
        assertEquals(401L, source.at("/productionFacts/events/0/id").asLong());
        assertEquals(601L, source.at("/productionFacts/reviews/0/id").asLong());
        assertFalse(JsonUtils.parseArray(draft.getBatchRecordSourceIdsJson(), Long.class).contains(202L));
        verify(eventMapper, org.mockito.Mockito.never()).selectByIdForUpdateNowait(402L);
    }

    @Test
    void pendingReportCannotBeClaimedByCompletionOrLossAndDoesNotMaskReaderFailure() {
        var pending = allocation(202L, 101L).setEventId(402L).setReviewId(null).setLifecycleStatus("CURRENT");
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(allocation(), pending));
        var command = command().setOrderExceptions(List.of(new MesOrderException("REPORT_UNAPPROVED", "未复核")));
        var completion = completion().setSourceAllocationIdsJson("[201,202]");
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(completion));
        assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command));
        completion.setSourceAllocationIdsJson("[201]").setSourceEventIdsJson("[401,402]");
        assertThrows(ServiceException.class, () -> port.prepare(20L, order(), command));
        completion.setSourceEventIdsJson("[401]");
        var invalid = lossSources(BigDecimal.ZERO);
        invalid.getProcessSources().get(0).getEvent().setId(402L);
        var failure = new IllegalStateException("loss reader failed");
        when(lossSourceReader.read(any())).thenReturn(invalid).thenThrow(failure);
        assertThrows(ServiceException.class, () -> port.prepare(20L, order(), command));
        org.junit.jupiter.api.Assertions.assertSame(failure,
                assertThrows(IllegalStateException.class, () -> port.prepare(20L, order(), command)));
        org.mockito.Mockito.verifyNoInteractions(backfillMapper);
    }

    @Test
    void missingErpPickListMustFailBeforeBackfill() {
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of());
        var error = assertThrows(ServiceException.class, () -> port.prepare(20L, order(), command()));
        assertTrue(error.getMessage().contains("FORMAL_PICK_LIST_BINDINGS_REQUIRED"));
        org.mockito.Mockito.verifyNoInteractions(lossSourceReader, backfillMapper);
    }

    @Test
    void replenishmentDocumentsAreFrozenOnceAtOrderLevelWithoutProcessLoss() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var line = new MesActiveOrderReplenishmentQueryService.Line("1", "91", "BL-91", "MO-30",
                "LABEL", "不干胶", "LOT-1", new BigDecimal("510"), "C", "source-1");
        when(replenishmentQuery.readSources(30L)).thenReturn(List.of(line));
        var before = port.prepare(20L, order(), command());
        var frozen = JsonUtils.parseTree(before.getFormalSourceSnapshotJson()).path("replenishmentDocuments");
        assertEquals(1, frozen.size());
        assertEquals("BL-91", frozen.get(0).path("billNo").asText());
        assertEquals(510, frozen.get(0).path("actualQuantity").asInt());
        assertFalse(before.getHasActualLoss());
        assertEquals(BigDecimal.ZERO, before.getLossQuantity());
        when(replenishmentQuery.readSources(30L)).thenReturn(List.of(new MesActiveOrderReplenishmentQueryService.Line(
                "1", "91", "BL-91", "MO-30", "LABEL", "不干胶", "LOT-1", new BigDecimal("511"), "C", "source-2")));
        var after = port.prepare(20L, order(), command());
        org.junit.jupiter.api.Assertions.assertNotEquals(before.getSourceSnapshotHash(), after.getSourceSnapshotHash());
    }

    @Test
    void missingErpPickListItemsMustFailBeforeBackfill() {
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of());
        var error = assertThrows(ServiceException.class, () -> port.prepare(20L, order(), command()));
        assertTrue(error.getMessage().contains("FORMAL_PICK_LIST_BINDING_ITEMS_REQUIRED"));
        org.mockito.Mockito.verifyNoInteractions(lossSourceReader, backfillMapper);
    }

    @Test
    void formalSnapshotFreezesAuthenticatedOperatorSeparatelyFromEmployeeAndSignature() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var first = port.prepare(20L, order(), command());
        var event = JsonUtils.parseTree(first.getFormalSourceSnapshotJson())
                .path("productionFacts").path("events").get(0);
        assertEquals(341L, event.path("deviceAccountId").asLong());
        assertEquals(342L, event.path("actualEmployeeId").asLong());
        assertEquals(342L, event.path("signatureUserId").asLong());
        var changed = new MesProProcessPoolEventDO().setId(401L)
                .setWorkOrderId(30L).setRouteId(40L).setRouteProcessId(101L).setProcessId(1L)
                .setEventType("PRODUCTION_SUBMIT").setRawPayload("{}").setDeviceAccountId(345L)
                .setActualEmployeeId(342L).setSignatureUserId(342L);
        changed.setTenantId(1L);
        when(eventMapper.selectByIdForUpdateNowait(401L)).thenReturn(changed);
        var second = port.prepare(20L, order(), command());
        org.junit.jupiter.api.Assertions.assertNotEquals(first.getSourceSnapshotHash(), second.getSourceSnapshotHash());
    }

    @Test
    void formalSourceValueChangeMustChangeSnapshotHash() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        MesTeamLeaderActiveOrderCompletionBackfillDraft before = port.prepare(20L, order(), command());
        var changed = pickListItem();
        changed.setLotNumber("CHANGED-BATCH");
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(changed));

        MesTeamLeaderActiveOrderCompletionBackfillDraft after = port.prepare(20L, order(), command());

        org.junit.jupiter.api.Assertions.assertNotEquals(before.getSourceSnapshotHash(), after.getSourceSnapshotHash());
    }

    @Test
    void activeOrderCompletionReplayMustKeepSourceHashAfterCompletionStateChanges() {
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        MesProcessPoolActiveOrderDO beforeOrder = order();
        MesTeamLeaderActiveOrderCompletionBackfillDraft before = port.prepare(20L, beforeOrder, command());

        MesProcessPoolActiveOrderDO completedOrder = order().setVersion(3).setActiveStatus("COMPLETED")
                .setBusinessStatus("COMPLETED");
        MesTeamLeaderActiveOrderCompletionBackfillDraft after = port.prepare(20L, completedOrder, command());

        assertEquals(before.getSourceSnapshotHash(), after.getSourceSnapshotHash());
    }

    @Test
    void wholeOrderInspectionBackfillDoesNotRequireProductionProcessAssociation() {
        MesProcessPoolActiveOrderProcessSnapshotDO secondSnapshot = snapshot(102L, 1L);
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshot(101L, 1L), secondSnapshot));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(allocation(201L, 101L), allocation(202L, 102L)));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L)))
                .thenReturn(List.of(completion(301L, 101L, 201L), completion(302L, 102L, 202L)));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task()));
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of(detail()));
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO,
                List.of(snapshot(101L, 1L), secondSnapshot)));

        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = port.prepare(20L, order(), command());
        draft.setMaterializedBy(20L);
        port.write(draft, 10L);

        assertEquals(1102L, draft.getProcessInspectionId());
    }

    @Test
    void duplicateCompletedProcessesMustBeRejectedBeforeBackfill() {
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L)))
                .thenReturn(List.of(completion(301L, 101L, 201L), completion(302L, 101L, 202L)));

        var ex = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command()));

        assertTrue(ex.getMessage().contains("存在重复的正式生产复核记录"));
    }

    @Test
    void multipleInspectionDetailsForOneConfirmedTaskMustBeAccepted() {
        when(detailMapper.selectInitialDetails(10L, true))
                .thenReturn(List.of(detail(801L, 701L, 1, 2), detail(802L, 701L, 2, 2)));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(701L, 2)));
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));

        MesTeamLeaderActiveOrderCompletionBackfillDraft draft = port.prepare(20L, order(), command());

        assertTrue(draft.getProcessInspectionSourceIdsJson().contains("701"));
        assertTrue(draft.getProcessInspectionSourceIdsJson().contains("801"));
        assertTrue(draft.getProcessInspectionSourceIdsJson().contains("802"));
    }

    @Test
    void inspectionDetailWithoutFormalPieceSourceMustBeRejectedBeforeBackfill() {
        MesPqcProcessInspectionAggregateDetailDO invalid = detail()
                .setSourcePieceDetailId(null);
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of(invalid));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> port.prepare(20L, order(), command()));

        assertEquals(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode(), ex.getCode());
    }

    @Test
    void mixedItemSamplingUsesFrozenItemQuantitiesInsteadOfTotalDetailCount() {
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(701L, 2)
                .setInspectionItemPlanJson("{\"I1\":2,\"I2\":1}")));
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of(
                detail(801L, 701L, 1, 2), detail(802L, 701L, 2, 2),
                detail(803L, 701L, 1, 2).setItemCode("I2")));
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));

        var draft = port.prepare(20L, order(), command());

        assertEquals(List.of(701L, 801L, 802L, 803L),
                JsonUtils.parseArray(draft.getProcessInspectionSourceIdsJson(), Long.class));
    }

    @Test
    void stricterActualSamplingIsPreservedWithoutChangingFrozenPlan() {
        var task = task(701L, 3).setInspectionItemPlanJson("{\"I1\":2,\"I2\":1}").setPlannedInspectionQuantity(2);
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task));
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of(
                detail(801L, 701L, 1, 3), detail(802L, 701L, 2, 3), detail(803L, 701L, 3, 3),
                detail(804L, 701L, 1, 3).setItemCode("I2"), detail(805L, 701L, 2, 3).setItemCode("I2")));
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var draft = port.prepare(20L, order(), command());
        assertEquals(List.of(701L, 801L, 802L, 803L, 804L, 805L),
                JsonUtils.parseArray(draft.getProcessInspectionSourceIdsJson(), Long.class));
        assertEquals("{\"I1\":2,\"I2\":1}", task.getInspectionItemPlanJson());
        assertEquals(3, task.getActualInspectionQuantity());
    }

    @Test
    void sevenQaProcessesAcrossThreeStagesProduceTwentyOneBackfillTasks() {
        List<MesPqcInspectionTaskDO> tasks = new ArrayList<>();
        List<MesPqcProcessInspectionAggregateDetailDO> details = new ArrayList<>();
        for (long qaProcess = 1; qaProcess <= 7; qaProcess++) {
            for (String stage : List.of("FIRST", "PATROL_AM", "PATROL_PM")) {
                long index = tasks.size();
                tasks.add(task(701L + index, 1).setQaProcessId(1700L + qaProcess).setInspectionRuleKey(stage));
                details.add(detail(801L + index, 701L + index, 1, 1));
            }
        }
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(tasks);
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(details);
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));

        var draft = port.prepare(20L, order(), command());

        assertEquals(42, JsonUtils.parseArray(draft.getProcessInspectionSourceIdsJson(), Long.class).size());
    }

    @Test
    void productionBoundQaTaskCannotBeUsedAsWholeOrderInspectionEvidence() {
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(task().setRouteProcessId(101L).setProcessId(1L)));

        assertMissingInspectionSource();
    }

    @Test
    void missingInspectionItemCannotBeHiddenByAnotherItemsSampleCount() {
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(701L, 2)
                .setInspectionItemPlanJson("{\"I1\":2,\"I2\":1}")));
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of(
                detail(801L, 701L, 1, 2), detail(802L, 701L, 2, 2)));

        assertMissingInspectionSource();
    }

    @Test
    void duplicateSampleNumberCannotSatisfyFrozenItemSamplingPlan() {
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(701L, 2)));
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of(
                detail(801L, 701L, 1, 2), detail(802L, 701L, 1, 2)));

        assertMissingInspectionSource();
    }

    @Test
    void wrongQaVersionAndOrphanTaskDetailsAreRejected() {
        when(detailMapper.selectInitialDetails(10L, true))
                .thenReturn(List.of(detail().setRegulationVersionId(1502L)));
        assertMissingInspectionSource();

        when(detailMapper.selectInitialDetails(10L, true))
                .thenReturn(List.of(detail(), detail(802L, 999L, 1, 1)));
        assertMissingInspectionSource();
    }

    @Test
    void missingFormalSourcesAreReportedIndividuallyWithoutWritingBackfill() {
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of());
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of());
        when(detailMapper.selectInitialDetails(10L, true)).thenReturn(List.of());

        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command()));

        assertEquals(List.of("PRODUCTION_COMPLETION", "PQC_TASK", "PQC_AGGREGATE_DETAIL"),
                error.getFailure().getBlockers().stream().map(
                        cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker::getFieldCode).toList());
        assertTrue(error.getFailure().getBlockers().stream().allMatch(
                blocker -> blocker.getReason() != null && blocker.getSuggestion() != null));
        verify(backfillMapper, org.mockito.Mockito.never()).insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class));
    }

    @Test
    void missingProductionCompletionMustNotFalselyReportMissingInspection() {
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of());

        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command()));

        assertEquals(1, error.getFailure().getBlockers().size());
        assertEquals("PRODUCTION_COMPLETION", error.getFailure().getBlockers().get(0).getFieldCode());
    }

    private void assertMissingInspectionSource() {
        var error = assertThrows(ServiceException.class, () -> port.prepare(20L, order(), command()));
        assertEquals(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode(), error.getCode());
        verify(backfillMapper, org.mockito.Mockito.never()).insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "missing,缺少正式生产复核记录", "duplicate,存在重复的正式生产复核记录",
            "status,生产复核尚未达到完工状态", "quantity,复核确认数量为9，未达到应完成数量10",
            "zero,复核确认数量必须大于零", "review,缺少组长复核确认记录",
            "event,缺少对应的生产报工记录", "trace,缺少来源报工明细",
            "allocation,缺少报工数量分配明细", "hash,缺少生产复核汇总校验信息",
            "invalidAllocation,报工数量分配明细格式损坏", "staleAllocation,报工数量分配明细与当前订单不一致"
    })
    void productionFailuresExplainTheProcessAndActualCause(String failure, String expectedReason) {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshot().setProcessNameSnapshot("清洗")));
        var source = completion();
        switch (failure) {
            case "missing" -> source.setRouteProcessId(999L);
            case "status" -> source.setCompletionStatus("IN_PROGRESS");
            case "quantity" -> source.setConfirmedQuantity(BigDecimal.valueOf(9));
            case "zero" -> source.setConfirmedQuantity(BigDecimal.ZERO);
            case "review" -> source.setLastReviewId(null);
            case "event" -> source.setLastEventId(null);
            case "trace" -> source.setSourceEventIdsJson(null);
            case "allocation" -> source.setSourceAllocationIdsJson(null);
            case "hash" -> source.setAggregateHash(null);
            case "invalidAllocation" -> source.setSourceAllocationIdsJson("broken");
            case "staleAllocation" -> source.setSourceAllocationIdsJson("[999]");
        }
        var records = "duplicate".equals(failure) ? List.of(source, completion()) : List.of(source);
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(records);
        var preview = port.previewProductionBlockers(order(), List.of(snapshot().setProcessNameSnapshot("清洗")),
                List.of(allocation()), records, new MesTeamLeaderActiveOrderCompletionProgress()
                        .setProductionProgressPercent(BigDecimal.valueOf(100)).setInspectionProgressPercent(BigDecimal.valueOf(100)),
                lossSources(BigDecimal.ZERO));
        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command()));
        var blocker = error.getFailure().getBlockers().get(0);
        assertEquals(List.of(new MesOrderException(blocker.getFieldCode(), blocker.getReason())), preview);
        assertTrue(blocker.getReason().startsWith("工序“清洗”："));
        assertTrue(blocker.getReason().contains(expectedReason), blocker.getReason());
        assertTrue(blocker.getSuggestion().contains("报工管理"));
        assertFalse(error.getMessage().matches(".*(ID|编号|编码|PRODUCTION_COMPLETION|activeOrderId).*"));
        assertEquals(101L, blocker.getRouteProcessId());
        verify(backfillMapper, org.mockito.Mockito.never()).insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class));
    }

    @Test
    void incompletePreviewKeepsConfirmedZeroSeparateFromRealReviewBlockersAndRechecksOnSubmit() {
        var process = snapshot().setProcessNameSnapshot("粗洗");
        var source = completion().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.ZERO);
        var zero = MesOrderException.zeroQuantity(process, source);
        var progress = new MesTeamLeaderActiveOrderCompletionProgress().setProductionProgressPercent(new BigDecimal("93.3"))
                .setInspectionProgressPercent(BigDecimal.valueOf(100)).setOrderExceptions(List.of(zero));
        var facts = lossSources(BigDecimal.ZERO);
        assertTrue(port.previewProductionBlockers(order(), List.of(process), List.of(allocation()),
                List.of(source), progress, facts).isEmpty());
        var full = new MesTeamLeaderActiveOrderCompletionProgress().setProductionProgressPercent(BigDecimal.valueOf(100))
                .setInspectionProgressPercent(BigDecimal.valueOf(100)).setOrderExceptions(List.of(zero));
        assertTrue(port.previewProductionBlockers(order(), List.of(process), List.of(allocation()),
                List.of(source), full, facts).isEmpty());
        var partial = new MesTeamLeaderActiveOrderCompletionProgress().setProductionProgressPercent(BigDecimal.TEN)
                .setInspectionProgressPercent(BigDecimal.valueOf(100));
        assertTrue(port.previewProductionBlockers(order(), List.of(process), List.of(allocation()),
                List.of(completion().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.ONE)),
                partial, facts).isEmpty());
        org.mockito.Mockito.verifyNoInteractions(snapshotMapper, allocationMapper, completionMapper, lossSourceReader, backfillMapper);

        // 预览后复核证据丢失；即便零值已列为异常，锁定申请仍必须拒绝。
        source.setLastReviewId(null);
        var blocked = port.previewProductionBlockers(order(), List.of(process), List.of(allocation()),
                List.of(source), progress, facts);
        assertEquals(List.of(new MesOrderException("PRODUCTION_COMPLETION", "工序“粗洗”：缺少组长复核确认记录")), blocked);
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(process));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(source));
        var request = command().setConfirmIncompleteProgress(true).setOrderExceptions(List.of(zero,
                new MesOrderException(MesOrderException.PRODUCTION_INCOMPLETE, "生产复核进度 93.3%")));
        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), request));
        assertEquals(blocked.get(0).message(), error.getFailure().getBlockers().get(0).getReason());
        org.mockito.Mockito.verifyNoInteractions(backfillMapper);
    }

    @Test
    void pendingReportAndUnreportedZeroAreNotHardBlockersUnlessFeedbackConflicts() {
        var process = snapshot().setProcessNameSnapshot("粗洗");
        var row = completion().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.ZERO)
                .setBackfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED)
                .setLastReviewId(null).setSourceEventIdsJson("[]").setSourceAllocationIdsJson("[]");
        var zero = MesOrderException.zeroQuantity(process, row);
        var progress = new MesTeamLeaderActiveOrderCompletionProgress().setProductionProgressPercent(BigDecimal.ZERO)
                .setInspectionProgressPercent(BigDecimal.valueOf(100)).setOrderExceptions(List.of(zero,
                        new MesOrderException("REPORT_UNAPPROVED", "未复核")));
        var pending = allocation().setReviewId(null).setLifecycleStatus(MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT);
        var loss = new MesTeamLeaderActiveOrderReleaseLossSourceReadResult().setProcessSources(List.of()).setBlockers(List.of(
                new MesTeamLeaderActiveOrderReleaseBlocker().setBlockerType(MesPendingLossFacts.NOT_FORMED)
                        .setObjectType("ROUTE_PROCESS").setObjectId("101").setRouteProcessId(101L).setProcessId(1L)));
        assertTrue(port.previewProductionBlockers(order(), List.of(process), List.of(pending), List.of(row), progress, loss).isEmpty());
        assertTrue(port.previewProductionBlockers(order(), List.of(process), List.of(), List.of(), progress, loss).isEmpty());
        var conflict = port.previewProductionBlockers(order(), List.of(process), List.of(), List.of(row), progress,
                lossSources(BigDecimal.ZERO));
        assertEquals("ZERO_COMPLETION_FEEDBACK_CONFLICT", conflict.get(0).code());
        assertTrue(conflict.get(0).message().contains("粗洗"));
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(process));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of());
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(row));
        when(lossSourceReader.read(any())).thenReturn(lossSources(BigDecimal.ZERO));
        var request = command().setConfirmIncompleteProgress(true).setOrderExceptions(List.of(zero,
                new MesOrderException(MesOrderException.PRODUCTION_INCOMPLETE, "生产复核进度 0%")));
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> port.prepare(20L, order(), request));
        assertTrue(error.getMessage().contains("ZERO_COMPLETION_FEEDBACK_CONFLICT"), error.getMessage());
    }

    @Test
    void distinguishesMissingReportsFromZeroOutputAndSubmittedReportsWithoutReview() {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                snapshot().setProcessNameSnapshot("清洗工序"), snapshot(102L, 2L).setProcessNameSnapshot("单包装工序"),
                snapshot(103L, 2L).setProcessNameSnapshot("中包装工序")));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L)))
                .thenReturn(List.of(completion().setCompletionStatus("IN_PROGRESS").setConfirmedQuantity(BigDecimal.ZERO)));
        when(eventMapper.selectProductionSubmitsByWorkOrderAndRoute(30L, 40L))
                .thenReturn(List.of(new MesProProcessPoolEventDO().setRouteProcessId(103L).setProcessId(2L)));

        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command().setConfirmIncompleteProgress(true)));
        var blockers = error.getFailure().getBlockers();
        assertEquals(3, blockers.size());
        assertEquals("“清洗工序”的完成数量为 0，请在“报工管理”中核对各物料的产出数量。", blockers.get(0).getSuggestion());
        assertEquals("PRODUCTION_REPORT_REQUIRED", blockers.get(1).getFieldCode());
        assertEquals("请先填写“单包装工序”的报工记录。", blockers.get(1).getSuggestion());
        assertEquals("PRODUCTION_COMPLETION", blockers.get(2).getFieldCode());
        assertEquals("请在“报工管理”中核对“中包装工序”的组长复核记录。", blockers.get(2).getSuggestion());
        verify(backfillMapper, org.mockito.Mockito.never()).insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class));
    }

    @Test
    void orderWithoutAnyProductionReportsStillNamesTheFirstProcess() {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshot().setProcessNameSnapshot("小包装")));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of());
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of());
        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command().setConfirmIncompleteProgress(true)));
        assertEquals("请先填写“小包装”的报工记录。", error.getFailure().getBlockers().get(0).getSuggestion());
        verify(backfillMapper, org.mockito.Mockito.never()).insert(any(MesProcessPoolActiveOrderCompletionBackfillDO.class));
    }

    @Test
    void reportsEveryAffectedProcessAndEveryMissingFact() {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                snapshot().setProcessNameSnapshot("清洗"), snapshot(102L, 2L).setProcessNameSnapshot("包装")));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L)))
                .thenReturn(List.of(completion().setLastEventId(null).setLastReviewId(null)));
        var error = assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.prepare(20L, order(), command()));
        assertEquals(2, error.getFailure().getBlockers().size());
        assertEquals("工序“清洗”：缺少对应的生产报工记录；缺少组长复核确认记录",
                error.getFailure().getBlockers().get(0).getReason());
        assertFalse(error.getFailure().getBlockers().get(0).getSuggestion().contains("；"));
        assertEquals("工序“包装”：缺少正式生产复核记录", error.getFailure().getBlockers().get(1).getReason());
    }

    private MesTeamLeaderActiveOrderReleaseLossSourceReadResult lossSources(BigDecimal loss) {
        return lossSources(loss, List.of(snapshot()));
    }

    private MesTeamLeaderActiveOrderReleaseLossSourceReadResult lossSources(
            BigDecimal loss, List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        MesProFeedbackDO feedback = MesProFeedbackDO.builder().id(501L).workOrderId(30L).routeId(40L)
                .processId(1L).unqualifiedQuantity(loss).build();
        MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder().id(401L).workOrderId(30L)
                .routeId(40L).routeProcessId(101L).processId(1L).build();
        return new MesTeamLeaderActiveOrderReleaseLossSourceReadResult()
                .setBlockers(List.of())
                .setProcessSources(snapshots.stream().map(snapshot ->
                        new MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource()
                                .setSnapshot(snapshot).setFeedback(feedback).setEvent(event)
                                .setFormalLossQuantity(loss).setHasActualLoss(loss.signum() > 0)
                                .setZeroLossConfirmed(loss.signum() == 0).setLossDecision(loss.signum() > 0 ? "REQUIRED" : "NO_LOSS")
                                .setReplenishmentSources(List.of())
                                .setAllocation(allocation()).setReview(MesProcessPoolSubmissionReviewDO.builder().reviewRound(0)
                                        .id(601L).build()).setLossDetails(loss.signum() == 0 ? List.of() : List.of(
                                        new MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail()
                                                .setReasonId(8301L).setReasonCode("LOSS-001").setReasonName("正常损耗").setQuantity(loss)))).toList());
    }

    private MesTeamLeaderActiveOrderCompletionCommand command() {
        return new MesTeamLeaderActiveOrderCompletionCommand().setActiveOrderId(10L)
                .setExpectedVersion(2).setIdempotencyKey("key");
    }

    private MesProcessPoolActiveOrderDO order() {
        MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder().id(10L).leaderUserId(20L)
                .workOrderId(30L).routeId(40L).routeVersionId(41L).activeStatus("ACTIVE").version(2).build();
        order.setTenantId(1L);
        return order;
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO snapshot() {
        return snapshot(101L, 1L);
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO snapshot(Long routeProcessId, Long processId) {
        var row = MesProcessPoolActiveOrderProcessSnapshotDO.builder().id(routeProcessId).activeOrderId(10L)
                .workOrderId(30L).routeId(40L).routeVersionId(41L).routeProcessId(routeProcessId).processId(processId)
                .plannedQuantitySnapshot(BigDecimal.TEN).build();
        row.setTenantId(1L);
        return row;
    }

    private MesProcessPoolReportAllocationDO allocation() {
        return allocation(201L, 101L);
    }

    private MesProcessPoolReportAllocationDO allocation(Long id, Long routeProcessId) {
        var row = MesProcessPoolReportAllocationDO.builder().id(id).activeOrderId(10L).workOrderId(30L)
                .eventId(401L).reviewId(601L).leaderUserId(20L)
                .routeProcessId(routeProcessId).processId(1L).allocatedQuantity(BigDecimal.TEN).build();
        row.setTenantId(1L);
        return row;
    }

    private MesProcessPoolOrderProcessCompletionDO completion() {
        return completion(301L, 101L, 201L);
    }

    private MesProcessPoolOrderProcessCompletionDO completion(Long id, Long routeProcessId, Long allocationId) {
        return MesProcessPoolOrderProcessCompletionDO.builder().id(id).workOrderId(30L)
                .routeProcessId(routeProcessId).processId(1L).targetQuantity(BigDecimal.TEN)
                .confirmedQuantity(BigDecimal.TEN).completionStatus("COMPLETED").lastEventId(401L)
                .lastReviewId(601L).sourceEventIdsJson("[401]").sourceAllocationIdsJson("[" + allocationId + "]")
                .aggregateHash("completion-hash").build();
    }

    private MesPqcInspectionTaskDO task() {
        return task(701L, 1);
    }

    private MesPqcInspectionTaskDO task(Long id, Integer actualInspectionQuantity) {
        return MesPqcInspectionTaskDO.builder().id(id).activeOrderId(10L).workOrderId(30L).routeId(40L)
                .routeVersionId(41L).qaProcessId(1701L).regulationVersionId(1501L)
                .inspectionRuleKey("FIRST").inspectionItemPlanJson("{\"I1\":" + actualInspectionQuantity + "}")
                .plannedInspectionQuantity(actualInspectionQuantity)
                .actualInspectionQuantity(actualInspectionQuantity).submittedEventId(401L)
                .taskStatus("CONFIRMED").build();
    }

    private MesPqcProcessInspectionAggregateDetailDO detail() {
        return detail(801L, 701L, 1, 1);
    }

    private MesPqcProcessInspectionAggregateDetailDO detail(Long id, Long taskId, Integer sampleNo,
                                                            Integer actualInspectionQuantity) {
        return MesPqcProcessInspectionAggregateDetailDO.builder().id(id).activeOrderId(10L)
                .workOrderId(30L).routeId(40L).routeVersionId(41L).regulationVersionId(1501L)
                .sourcePqcRecordId(901L).sourcePieceDetailId(id + 1000L).eventId(401L).reviewId(601L)
                .itemCode("I1").sampleNo(sampleNo)
                .actualInspectionQuantity(actualInspectionQuantity).pqcTaskId(taskId).build();
    }

    private MesProWorkOrderDO workOrder() {
        return MesProWorkOrderDO.builder().id(30L).productId(1001L).batchCode("BATCH-30").build();
    }

    private MesProcessPoolActiveOrderPickListBindingItemDO pickListItem() {
        return MesProcessPoolActiveOrderPickListBindingItemDO.builder().id(8811L)
                .bindingId(8801L).pickListItemId(9911L).build();
    }
}
