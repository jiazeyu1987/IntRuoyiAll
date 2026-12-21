package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderActiveOrderCompletionServiceTest {

    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesProcessPoolActiveOrderCompletionReceiptMapper receiptMapper;
    @Mock
    private MesTeamLeaderActiveOrderCompletionBackfillPort backfillPort;
    @Mock
    private MesTeamLeaderActiveOrderCompletionProgressPort progressPort;
    @Mock
    private MesTeamLeaderActiveOrderPickListCompletionSourceService pickListCompletionSourceService;
    @Mock
    private MesFixedTestOrderCompletionSourceInitializer fixedTestCompletionSourceInitializer;
    @Mock
    private MesActiveOrderTransferTraceService activeOrderTransferTraceService;
    @Mock
    private MesPqcProcessInspectionAggregationService processInspectionAggregationService;
    @Mock
    private GxpAuditService gxpAuditService;
    @Mock
    private MesReleaseAffectedStateCollector affectedStateCollector;

    @Mock
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationVerificationService creationVerifier;
    private MesTeamLeaderActiveOrderCompletionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MesTeamLeaderActiveOrderCompletionServiceImpl(activeOrderMapper, receiptMapper,
                progressPort, backfillPort, pickListCompletionSourceService, activeOrderTransferTraceService,
                processInspectionAggregationService);
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        ReflectionTestUtils.setField(service, "gxpAuditService", gxpAuditService);
        ReflectionTestUtils.setField(service, "fixedTestCompletionSourceInitializer", fixedTestCompletionSourceInitializer);
        ReflectionTestUtils.setField(service, "creationVerifier", creationVerifier);
        org.mockito.Mockito.lenient().when(creationVerifier.requireCompletionCreation(any(), any()))
                .thenAnswer(i -> new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationEvidence(
                        "COMPLETION_V1", i.<Long>getArgument(1), String.valueOf(i.<Long>getArgument(1)), "3", "receipt-hash",
                        882L, "main-audit-hash"));
        org.mockito.Mockito.lenient().when(creationVerifier.requireCompletionTransactionId(any(), any()))
                .thenReturn("actual-main-transaction");
        // Unit boundary only; the real collector/transaction proof is in MesCompletionAggregationAuditTransactionTest.
        ReflectionTestUtils.setField(service, "affectedStateCollector", affectedStateCollector);
        org.mockito.Mockito.lenient().when(affectedStateCollector.captureCompletion(anyLong(), anyLong()))
                .thenReturn(java.util.Map.of());
        java.util.concurrent.atomic.AtomicLong auditSequence = new java.util.concurrent.atomic.AtomicLong();
        org.mockito.Mockito.lenient().when(gxpAuditService.append(any())).thenAnswer(i -> {
            long sequence = auditSequence.incrementAndGet();
            return new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult(
                    880L + sequence, sequence, sequence == 1 ? "fragment-audit-hash" : "main-audit-hash", false);
        });
    }

    @Test
    void previewReadsOnlyLocalFactsAndDoesNotTreatPartialInspectionAsPassed() {
        var order = order().setReworkSourceActiveOrderId(9L);
        var candidates = java.util.List.of(new MesFinishedOutputCalculator.Candidate(101L, "包装"));
        when(activeOrderMapper.selectById(10L)).thenReturn(order);
        var blockers = java.util.List.of(new MesOrderException("PRODUCTION_COMPLETION", "工序“粗洗”：缺少组长复核确认记录"));
        when(progressPort.preview(20L, order)).thenReturn(progress().setOutputCandidates(candidates)
                .setProductionBlockers(blockers)
                .setProductionProgressPercent(BigDecimal.valueOf(98))
                .setInspectionProgressPercent(BigDecimal.valueOf(80))
                .setOrderExceptions(java.util.List.of(new MesOrderException("DEVIATION_OPEN", "偏差待关闭"))));
        when(pickListCompletionSourceService.previewForCompletion(order)).thenReturn(java.util.List.of(
                new MesOrderException(MesOrderException.PICK_LIST_MISSING, "本地无领料")));
        var view = service.completionExceptions(20L, 10L);
        assertEquals(java.util.List.of("DEVIATION_OPEN", "PICK_LIST_MISSING", "PRODUCTION_INCOMPLETE", "PQC_INCOMPLETE"),
                view.orderExceptions().stream().map(MesOrderException::code).toList());
        assertEquals(blockers, view.productionBlockers());
        assertEquals(candidates, view.outputCandidates());
        org.junit.jupiter.api.Assertions.assertTrue(view.rework());
        org.junit.jupiter.api.Assertions.assertNull(view.completedAt());
        verify(pickListCompletionSourceService, never()).freezeForCompletion(any(), any(), any());
        org.mockito.Mockito.verifyNoInteractions(backfillPort, gxpAuditService);
    }

    @Test
    void completedViewMustUseTheVerifiedHistoricalReceiptNotLiveMasterData() {
        var order = order().setBusinessStatus("COMPLETED");
        when(activeOrderMapper.selectById(10L)).thenReturn(order);
        var receipt = MesProcessPoolActiveOrderCompletionReceiptDO.builder().id(50L).activeOrderId(10L)
                .workOrderId(30L).completedBy(20L).completedAt(java.time.LocalDateTime.of(2026, 12, 19, 12, 0))
                .formalSourceSnapshotJson("{\"orderExceptions\":[{\"code\":\"ROUTE_CHANGED\",\"message\":\"路线变化\"}]}")
                .build();
        receipt.setTenantId(1L);
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(receipt);
        var view = service.completionExceptions(20L, 10L);
        assertEquals(20L, view.completedBy());
        assertEquals(receipt.getCompletedAt(), view.completedAt());
        assertEquals("ROUTE_CHANGED", view.orderExceptions().get(0).code());
        assertEquals(java.util.List.of(), view.productionBlockers());
        receipt.setFormalSourceSnapshotJson("{}");
        assertThrows(RuntimeException.class, () -> service.completionExceptions(20L, 10L));
        org.mockito.Mockito.verifyNoInteractions(progressPort, pickListCompletionSourceService);
    }

    @Test
    void previewCannotReadAnotherLeadersOrder() {
        when(activeOrderMapper.selectById(10L)).thenReturn(order());
        assertThrows(RuntimeException.class, () -> service.completionExceptions(21L, 10L));
        org.mockito.Mockito.verifyNoInteractions(receiptMapper, progressPort, pickListCompletionSourceService);
    }

    @Test
    void voidedOrderMustNotStartMaterialSyncOrCompletion() {
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order().setBusinessStatus("VOIDED"));
        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));
        org.mockito.Mockito.verifyNoInteractions(progressPort, pickListCompletionSourceService, backfillPort);
    }

    @Test
    void sourceAdapterFailureMustNotChangeOrderOrCreateReceipt() {
        MesProcessPoolActiveOrderDO order = order();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenThrow(new IllegalStateException("source missing"));

        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));

        var sourceCalls = org.mockito.Mockito.inOrder(fixedTestCompletionSourceInitializer, backfillPort);
        sourceCalls.verify(fixedTestCompletionSourceInitializer).prepare(order.getWorkOrderId(), 20L);
        sourceCalls.verify(backfillPort).prepare(anyLong(), any(), any());
        verify(backfillPort, never()).write(any(), anyLong());
        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
        verify(receiptMapper, never()).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @Test
    void txAWriteFailureMustNotMarkOrderOrCreateReceipt() {
        MesProcessPoolActiveOrderDO order = order();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft());
        org.mockito.Mockito.doThrow(new IllegalStateException("process inspection write failed"))
                .when(backfillPort).write(any(), anyLong());

        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));

        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
        verify(receiptMapper, never()).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,100,100,false", "true,100,100,false",
            "false,90,100,true", "false,100,90,true", "false,90,90,true"})
    void successfulCompletionWritesReceiptAndOnlyReturnsFlow6Handoff(boolean crossTeam, int production, int inspection, boolean confirmed) {
        MesProcessPoolActiveOrderDO order = order();
        if (crossTeam) {
            order.setLeaderUserId(21L);
            var access = (MesPackagingLeaderAccess) ReflectionTestUtils.getField(service, "packagingAccess");
            when(access.canAccess(20L, order)).thenReturn(true);
        }
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress().setProductionProgressPercent(BigDecimal.valueOf(production))
                .setInspectionProgressPercent(BigDecimal.valueOf(inspection)).setConcessionTaskIds(java.util.Set.of(17L)));
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft());
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(invocation -> {
            MesProcessPoolActiveOrderCompletionReceiptDO receipt = invocation.getArgument(0);
            receipt.setId(99L);
            org.mockito.Mockito.lenient().when(receiptMapper.selectByIdAndTenantId(99L, receipt.getTenantId()))
                    .thenReturn(receipt);
            return 1;
        });

        MesTeamLeaderActiveOrderCompletionResult result = service.complete(20L, command().setConfirmIncompleteProgress(confirmed));

        assertEquals(crossTeam ? 21L : 20L, order.getLeaderUserId());
        assertEquals(99L, result.getCompletionReceiptId());
        assertEquals("PENDING_FLOW6", result.getProvisionHandoff());
        verify(backfillPort).write(any(), anyLong());
        verify(activeOrderMapper).markCompleted(10L, 2, 20L);
        org.mockito.ArgumentCaptor<MesProcessPoolActiveOrderCompletionReceiptDO> receiptCaptor =
                org.mockito.ArgumentCaptor.forClass(MesProcessPoolActiveOrderCompletionReceiptDO.class);
        verify(receiptMapper).insert(receiptCaptor.capture());
        assertEquals(20L, receiptCaptor.getValue().getLeaderUserId());
        assertEquals(1L, receiptCaptor.getValue().getTenantId());
        assertEquals(101L, receiptCaptor.getValue().getBatchRecordId());
        assertEquals(102L, receiptCaptor.getValue().getProcessInspectionId());
        verify(processInspectionAggregationService).aggregateApprovedPqcSubmissionsForActiveOrder(10L, confirmed, java.util.Set.of(17L));
        verify(activeOrderTransferTraceService).recordFormalPickListTracesForActiveOrder(order);
        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService, org.mockito.Mockito.times(2)).append(auditCaptor.capture());
        assertEquals("mes.active-order.complete", auditCaptor.getValue().getOperationId());
        assertEquals("ACTIVE_ORDER_COMPLETE:99", auditCaptor.getValue().getIdempotencyKey());
        assertEquals("COMPLETED", auditCaptor.getValue().getAfterState().getState());
    }

    @Test
    void pendingCompletionAuditPreservesUnknownValuesAsExplicitNulls() {
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order());
        when(progressPort.read(anyLong(), any())).thenReturn(progress().setProductionProgressPercent(BigDecimal.ZERO)
                .setInspectionProgressPercent(BigDecimal.ZERO));
        var pending = draft().setHasActualLoss(null).setLossReportStatus("PENDING").setLossQuantity(null)
                .setBatchRecordSourceIdsJson("[]").setProcessInspectionSourceIdsJson("[]")
                .setZeroLossConfirmationSnapshot(null).setLossConditionFactsJson("[]").setFormalSourceSnapshotJson("""
                {"confirmIncompleteProgress":true,"snapshots":[{"routeProcessId":1,"processId":2}],
                 "pendingLossSources":[{"blockerType":"LOSS_SOURCE_NOT_FORMED","objectType":"ROUTE_PROCESS",
                  "objectId":"1","routeProcessId":1,"processId":2}],
                 "orderExceptions":[{"code":"LOSS_SOURCE_NOT_FORMED","message":"Missing feedback"},
                   {"code":"PRODUCTION_INCOMPLETE","message":"No production"},{"code":"PQC_INCOMPLETE","message":"No inspection"}]}
                """);
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(pending);
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(call -> {
            var receipt = call.getArgument(0, MesProcessPoolActiveOrderCompletionReceiptDO.class);
            receipt.setId(99L);
            when(receiptMapper.selectByIdAndTenantId(99L, receipt.getTenantId())).thenReturn(receipt);
            return 1;
        });
        var result = service.complete(20L, command().setConfirmIncompleteProgress(true));
        assertEquals("PENDING", result.getLossReportStatus());
        var captured = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService, org.mockito.Mockito.times(2)).append(captured.capture());
        var after = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(
                captured.getValue().getAfterState().getCanonicalJson());
        for (String key : java.util.List.of("hasActualLoss", "lossQuantity", "zeroLossConfirmationSnapshot")) {
            org.junit.jupiter.api.Assertions.assertTrue(after.path(key).isNull(), key);
        }
    }

    @Test
    void completionAuditFailureMustPropagateAfterFormalReceiptWrite() {
        MesProcessPoolActiveOrderDO order = order();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft());
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(invocation -> {
            var receipt = invocation.getArgument(0, MesProcessPoolActiveOrderCompletionReceiptDO.class);
            receipt.setId(99L);
            org.mockito.Mockito.lenient().when(receiptMapper.selectByIdAndTenantId(99L, receipt.getTenantId()))
                    .thenReturn(receipt);
            return 1;
        });
        doThrow(new IllegalStateException("gxp append failed"))
                .when(gxpAuditService).append(any(GxpAuditCommand.class));

        assertThrows(IllegalStateException.class, () -> service.complete(20L, command()));

        verify(gxpAuditService).acquireLedgerLock();
        verify(gxpAuditService).append(any(GxpAuditCommand.class));
        verify(receiptMapper).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @Test
    void completionKeepsTheEntireFormalReceiptWhenAuditUsesItsHashBoundReference() {
        var order = order();
        var prepared = draft();
        String sourceJson = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                java.util.Map.of("formalSource", "生产来源".repeat(1024), "originalEventId", 282240L));
        String signatureJson = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                java.util.Map.of("signatureId", 12742L, "canonicalContentJson", sourceJson));
        prepared.setFormalSourceSnapshotJson(sourceJson).setSignatureSnapshotJson(signatureJson);
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(prepared);
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(invocation -> {
            var receipt = invocation.getArgument(0, MesProcessPoolActiveOrderCompletionReceiptDO.class);
            receipt.setId(99L);
            org.mockito.Mockito.lenient().when(receiptMapper.selectByIdAndTenantId(99L, receipt.getTenantId()))
                    .thenReturn(receipt);
            return 1;
        });

        service.complete(20L, command());

        var receiptCaptor = ArgumentCaptor.forClass(MesProcessPoolActiveOrderCompletionReceiptDO.class);
        verify(receiptMapper).insert(receiptCaptor.capture());
        var receipt = receiptCaptor.getValue();
        assertEquals(sourceJson, receipt.getFormalSourceSnapshotJson());
        assertEquals(signatureJson, receipt.getSignatureSnapshotJson());
        assertEquals(prepared.getSourceSnapshotHash(), receipt.getSourceSnapshotHash());
        assertEquals(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt), receipt.getReceiptHash());
        var auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService, org.mockito.Mockito.times(2)).append(auditCaptor.capture());
        org.junit.jupiter.api.Assertions.assertTrue(auditCaptor.getValue().getLinks().contains(
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation("SOURCE", "COMPLETION_RECEIPT",
                        "99", "3", receipt.getReceiptHash())));
        org.junit.jupiter.api.Assertions.assertTrue(auditCaptor.getValue().getEvidences().contains(
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence("FORMAL_COMPLETION_RECEIPT",
                        "99", "3", receipt.getReceiptHash(), "COMPLETION")));
    }

    @Test
    void writerWithoutFormalResultIdsMustNotMarkOrderOrCreateReceipt() {
        MesProcessPoolActiveOrderDO order = order();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft()
                .setBatchRecordId(null).setProcessInspectionId(null));

        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));

        verify(backfillPort).write(any(), anyLong());
        verify(activeOrderTransferTraceService, never()).recordFormalPickListTracesForActiveOrder(any());
        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
        verify(receiptMapper, never()).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @Test
    void blockedOrIncompleteLossDraftMustNotWriteAnything() {
        MesProcessPoolActiveOrderDO order = order();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any()))
                .thenReturn(draft().setLossConditionFactsJson("[{\"processId\":1,\"status\":\"BLOCKED\","
                        + "\"hasActualLoss\":false,\"lossQuantity\":0,\"sourceHash\":\"loss-source-1\"}]"));

        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));

        verify(backfillPort, never()).write(any(), anyLong());
        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
        verify(receiptMapper, never()).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @Test
    void approvedProductionLossWithoutReplenishmentPersistsSuccessStatus() {
        MesProcessPoolActiveOrderDO order = order();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft()
                .setLossReportStatus("SUCCESS")
                .setHasActualLoss(true)
                .setLossQuantity(BigDecimal.ONE)
                .setLossRecordId(44L).setLossSourceIdsJson("[401]")
                .setZeroLossConfirmationSnapshot(null)
                .setLossConditionFactsJson("[{\"processId\":1,\"status\":\"REQUIRED\","
                        + "\"hasActualLoss\":true,\"lossQuantity\":1,\"replenishmentSources\":[],\"determinationMode\":\"APPROVED_PRODUCTION_LOSS_V1\",\"eventId\":401,\"feedbackId\":501,\"reviewId\":601,\"sourceRevisionId\":null,\"lossDetails\":[{\"reasonId\":8301,\"reasonCode\":\"LOSS-001\",\"reasonName\":\"正常损耗\",\"quantity\":1}],"
                        + "\"sourceHash\":\"loss-source-1\"}]"));
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(invocation -> {
            MesProcessPoolActiveOrderCompletionReceiptDO receipt = invocation.getArgument(0);
            receipt.setId(100L);
            org.mockito.Mockito.lenient().when(receiptMapper.selectByIdAndTenantId(100L, receipt.getTenantId()))
                    .thenReturn(receipt);
            return 1;
        });

        MesTeamLeaderActiveOrderCompletionResult result = service.complete(20L, command());

        assertEquals("SUCCESS", result.getLossReportStatus());
        assertEquals(BigDecimal.ONE, result.getLossQuantity());
        verify(backfillPort).write(any(), anyLong());
        verify(receiptMapper).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"COMPLETED", "RELEASED"})
    void sameKeyReplayReturnsImmutableReceiptAfterVersionIncrement(String businessStatus) {
        MesProcessPoolActiveOrderDO order = order().setVersion(3).setBusinessStatus(businessStatus);
        MesProcessPoolActiveOrderCompletionReceiptDO existing = MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                .id(99L).activeOrderId(10L).requestIdempotencyKey("key-1")
                .requestPayloadHash("bdb037e6af3b4afeb31311f003a442327dd3b8b6ab02f520aacd0f1129032d7a")
                .sourceSnapshotHash("source-hash").completedVersion(3)
                .provisionHandoff("PENDING_FLOW6").build();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderIdForUpdate(10L)).thenReturn(existing);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(existing);
        when(backfillPort.matchesReceiptSources(anyLong(), any(), any(), any())).thenReturn(true);

        MesTeamLeaderActiveOrderCompletionResult result = service.complete(20L,
                new MesTeamLeaderActiveOrderCompletionCommand().setActiveOrderId(10L)
                        .setExpectedVersion(2).setIdempotencyKey("key-1"));

        assertEquals(99L, result.getCompletionReceiptId());
        verify(backfillPort, never()).prepare(anyLong(), any(), any());
        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
    }

    @Test
    void sameKeyReplayWithChangedFormalSourceMustFailInsteadOfReturningStaleReceipt() {
        MesProcessPoolActiveOrderDO order = order().setVersion(3).setBusinessStatus("COMPLETED");
        MesProcessPoolActiveOrderCompletionReceiptDO existing = MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                .id(99L).activeOrderId(10L).requestIdempotencyKey("key-1")
                .requestPayloadHash("bdb037e6af3b4afeb31311f003a442327dd3b8b6ab02f520aacd0f1129032d7a")
                .sourceSnapshotHash("source-hash-before-change").completedVersion(3)
                .provisionHandoff("PENDING_FLOW6").build();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderIdForUpdate(10L)).thenReturn(existing);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(existing);
        when(backfillPort.matchesReceiptSources(anyLong(), any(), any(), any()))
                .thenReturn(false);

        assertThrows(RuntimeException.class, () -> service.complete(20L,
                new MesTeamLeaderActiveOrderCompletionCommand().setActiveOrderId(10L)
                        .setExpectedVersion(2).setIdempotencyKey("key-1")));

        verify(backfillPort).matchesReceiptSources(anyLong(), any(), any(), any());
        verify(backfillPort, never()).prepare(anyLong(), any(), any());
        verify(backfillPort, never()).write(any(), anyLong());
        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
        verify(receiptMapper, never()).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @Test
    void nonOwnerCannotReplayExistingReceipt() {
        MesProcessPoolActiveOrderDO order = order();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);

        assertThrows(RuntimeException.class, () -> service.complete(999L,
                new MesTeamLeaderActiveOrderCompletionCommand().setActiveOrderId(10L)
                        .setExpectedVersion(2).setIdempotencyKey("key-1")));

        verify(receiptMapper, never()).selectByActiveOrderIdForUpdate(anyLong());
        verify(receiptMapper, never()).selectByIdempotencyKey(any());
        verify(backfillPort, never()).prepare(anyLong(), any(), any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void incompleteProgressMustFailBeforeAnyBackfillWrite(boolean crossTeam) {
        MesProcessPoolActiveOrderDO order = order();
        if (crossTeam) {
            order.setLeaderUserId(21L);
            var access = (MesPackagingLeaderAccess) ReflectionTestUtils.getField(service, "packagingAccess");
            when(access.canAccess(20L, order)).thenReturn(true);
        }
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderId(10L)).thenReturn(null);
        when(receiptMapper.selectByIdempotencyKey("key-1")).thenReturn(null);
        when(progressPort.read(anyLong(), any())).thenReturn(
                progress().setProductionProgressPercent(BigDecimal.valueOf(99)));

        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));

        verify(backfillPort, never()).prepare(anyLong(), any(), any());
        verify(processInspectionAggregationService, never()).aggregateApprovedPqcSubmissionsForActiveOrder(anyLong(), anyBoolean(), any());
        verify(backfillPort, never()).write(any(), anyLong());
        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
        verify(receiptMapper, never()).insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class));
    }

    @Test
    void releaseRetryReusesPersistedNoReplenishmentConfirmation() {
        var existing = MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                .id(99L).activeOrderId(10L).requestIdempotencyKey("original-completion-key")
                .requestPayloadHash(cn.hutool.crypto.digest.DigestUtil.sha256Hex("10|2|original-completion-key|true"))
                .sourceSnapshotHash("source-hash").expectedVersion(2).completedVersion(3)
                .zeroLossConfirmationSnapshot("{\"confirmNoReplenishmentInfo\":true,\"confirmedBy\":20}").build();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order().setVersion(3).setBusinessStatus("COMPLETED"));
        when(receiptMapper.selectByActiveOrderIdForUpdate(10L)).thenReturn(existing);
        when(receiptMapper.selectByIdempotencyKey("original-completion-key")).thenReturn(existing);
        org.mockito.Mockito.lenient().when(backfillPort.matchesReceiptSources(anyLong(), any(), any(), any())).thenReturn(true);

        var result = service.completeForRelease(20L, new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(10L).setIdempotencyKey("release-key"));

        var locks = org.mockito.Mockito.inOrder(gxpAuditService, activeOrderMapper, receiptMapper);
        locks.verify(gxpAuditService).acquireLedgerLock();
        locks.verify(activeOrderMapper).selectByIdForUpdate(10L);
        locks.verify(receiptMapper).selectByActiveOrderIdForUpdate(10L);
        assertEquals(99L, result.getCompletionReceiptId());
        verify(backfillPort).matchesReceiptSources(anyLong(), any(),
                org.mockito.ArgumentMatchers.argThat(cmd -> Boolean.TRUE.equals(cmd.getConfirmNoReplenishmentInfo())), any());
    }

    @Test
    void releaseCompletionReusesExistingReceiptIdentityAndRevalidatesCurrentSource() {
        MesProcessPoolActiveOrderDO order = order().setVersion(3).setBusinessStatus("COMPLETED");
        MesProcessPoolActiveOrderCompletionReceiptDO existing = MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                .id(99L).activeOrderId(10L).requestIdempotencyKey("original-completion-key")
                .requestPayloadHash("8e9ae074ef36b3938dae18c619f84ea504026a2334c9e7520a72d0810ffb117d")
                .sourceSnapshotHash("source-hash").expectedVersion(2).completedVersion(3)
                .provisionHandoff("PENDING_FLOW6").build();
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order);
        when(receiptMapper.selectByActiveOrderIdForUpdate(10L)).thenReturn(existing);
        when(receiptMapper.selectByIdempotencyKey("original-completion-key")).thenReturn(existing);
        when(backfillPort.matchesReceiptSources(anyLong(), any(), any(), any())).thenReturn(true);

        MesTeamLeaderActiveOrderCompletionResult result =
                service.completeForRelease(20L, new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(10L).setIdempotencyKey("release-key"));

        assertEquals(99L, result.getCompletionReceiptId());
        verify(backfillPort).matchesReceiptSources(anyLong(), any(), any(), any());
        verify(backfillPort, never()).prepare(anyLong(), any(), any());
        verify(activeOrderMapper, never()).markCompleted(anyLong(), any(), anyLong());
    }

    @Test
    void activeOrderNeverLocksMissingReceiptOrIdempotencyKey() {
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order());
        when(progressPort.read(anyLong(), any())).thenReturn(progress().setProductionProgressPercent(BigDecimal.ZERO));
        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));
        var locks = org.mockito.Mockito.inOrder(activeOrderMapper, receiptMapper);
        locks.verify(activeOrderMapper).selectByIdForUpdate(10L);
        locks.verify(receiptMapper).selectByActiveOrderId(10L);
        locks.verify(receiptMapper).selectByIdempotencyKey("key-1");
        verify(receiptMapper, never()).selectByActiveOrderIdForUpdate(anyLong());
        verify(receiptMapper, never()).selectByIdempotencyKeyForUpdate(any());
    }

    @Test
    void duplicateReceiptInsertRejectsEntireCompletionWithBusinessConflict() {
        prepareReceiptInsertFailure(new org.springframework.dao.DuplicateKeyException("tenant key already claimed"));
        var failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.complete(20L, command()));
        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                .PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT.getCode(), failure.getCode());
        verify(receiptMapper, never()).selectByIdAndTenantId(any(), any());
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    void nonUniquePersistenceFailurePropagatesUnchanged() {
        var original = new org.springframework.dao.DataAccessResourceFailureException("database unavailable");
        prepareReceiptInsertFailure(original);
        org.junit.jupiter.api.Assertions.assertSame(original,
                assertThrows(org.springframework.dao.DataAccessResourceFailureException.class,
                        () -> service.complete(20L, command())));
        verify(gxpAuditService, never()).append(any());
    }

    private void prepareReceiptInsertFailure(RuntimeException failure) {
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order());
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft());
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenThrow(failure);
    }

    private MesTeamLeaderActiveOrderCompletionCommand command() {
        return new MesTeamLeaderActiveOrderCompletionCommand()
                .setActiveOrderId(10L).setExpectedVersion(2).setIdempotencyKey("key-1");
    }

    @Test
    void successfulInsertWithoutPersistedReadbackMustFailBeforeAnyAudit() {
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order());
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft());
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(i -> {
            i.getArgument(0, MesProcessPoolActiveOrderCompletionReceiptDO.class).setId(99L);
            return 1;
        });
        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    void insertAffectingMoreThanOneRowMustFailBeforeAnyAudit() {
        when(activeOrderMapper.selectByIdForUpdate(10L)).thenReturn(order());
        when(progressPort.read(anyLong(), any())).thenReturn(progress());
        when(backfillPort.prepare(anyLong(), any(), any())).thenReturn(draft());
        when(activeOrderMapper.markCompleted(10L, 2, 20L)).thenReturn(1);
        when(receiptMapper.insert(any(MesProcessPoolActiveOrderCompletionReceiptDO.class))).thenAnswer(i -> {
            i.getArgument(0, MesProcessPoolActiveOrderCompletionReceiptDO.class).setId(99L);
            return 2;
        });
        assertThrows(RuntimeException.class, () -> service.complete(20L, command()));
        verify(gxpAuditService, never()).append(any());
    }

    private MesProcessPoolActiveOrderDO order() {
        MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder().id(10L).leaderUserId(20L)
                .workOrderId(30L).activeStatus("ACTIVE").businessStatus("PRODUCING").version(2).build();
        order.setTenantId(1L);
        return order;
    }

    private MesTeamLeaderActiveOrderCompletionBackfillDraft draft() {
        return new MesTeamLeaderActiveOrderCompletionBackfillDraft()
                .setWorkOrderId(30L).setBatchCode("BATCH-30").setRouteId(40L).setRouteVersionId(41L)
                .setSourceSnapshotHash("source-hash").setFormalSourceSnapshotJson("{\"formal\":true}")
                .setSignatureSnapshotJson("{\"signature\":true}").setBatchRecordSourceIdsJson("[1]")
                .setProcessInspectionSourceIdsJson("[2]").setBatchRecordStatus("SUCCESS")
                .setProcessInspectionStatus("SUCCESS").setLossReportStatus("NOT_REQUIRED")
                .setBatchRecordId(101L).setProcessInspectionId(102L)
                .setHasActualLoss(false).setLossQuantity(BigDecimal.ZERO)
                .setZeroLossConfirmationSnapshot("{\"confirmed\":true}")
                .setLossConditionFactsJson("[{\"processId\":1,\"status\":\"NO_LOSS\","
                        + "\"hasActualLoss\":false,\"lossQuantity\":0,"
                        + "\"zeroLossConfirmationSnapshot\":\"{\\\"confirmed\\\":true}\","
                        + "\"sourceHash\":\"loss-source-1\"}]");
    }

    private MesTeamLeaderActiveOrderCompletionProgress progress() {
        return new MesTeamLeaderActiveOrderCompletionProgress()
                .setProductionProgressPercent(BigDecimal.valueOf(100))
                .setInspectionProgressPercent(BigDecimal.valueOf(100));
    }
}
