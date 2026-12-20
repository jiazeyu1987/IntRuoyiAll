package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver.ConcessionEvidence;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseBatchRecordWriter;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseLossReportWriter;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseProcessInspectionWriter;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import cn.iocoder.yudao.module.mes.productionrelease.core.MesPendingReleaseFixture;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesPqcReleaseDossierUsesP2BackfillReceiptTest {

    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock private MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock private MesProcessPoolOrderProcessCompletionMapper completionMapper;
    @Mock private MesPqcInspectionTaskMapper pqcTaskMapper;
    @Mock private MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    @Mock private MesProProcessPoolEventMapper eventMapper;
    @Mock private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock private MesProcessPoolSubmissionReviewMapper reviewMapper;
    @Mock private MesTeamLeaderActiveOrderReleaseBatchRecordWriter batchRecordWriter;
    @Mock private MesTeamLeaderActiveOrderReleaseProcessInspectionWriter processInspectionWriter;
    @Mock private MesTeamLeaderActiveOrderReleaseLossReportWriter lossReportWriter;
    @Mock private MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher sourceSnapshotHasher;
    @Mock private MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort;
    @Mock private MesPqcConcessionProgressResolver concessionProgressResolver;

    private MesPqcReleaseDossierPortImpl port;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        port = new MesPqcReleaseDossierPortImpl(activeOrderMapper, pickListBindingMapper, workOrderMapper,
                processSnapshotMapper, completionMapper, pqcTaskMapper, aggregateDetailMapper,
                eventMapper, allocationMapper, reviewMapper, batchRecordWriter, processInspectionWriter,
                lossReportWriter, sourceSnapshotHasher, completionReceiptPort);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "concessionProgressResolver", concessionProgressResolver);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void p2CompletionBackfillReceiptIsTheFormalPqcReleaseDossier(boolean hasLoss) {
        stubApplicationSources();
        var receipt = p2Receipt();
        if (hasLoss) receipt.setHasActualLoss(true).setLossQuantity(new BigDecimal("2.5"))
                .setLossRecordId(93L).setLossReportStatus("SUCCESS").setZeroLossConfirmationSnapshot(null);
        when(completionReceiptPort.getByActiveOrderId(10L, 1L)).thenReturn(receipt);

        MesPqcReleaseDossierPlan plan = port.plan(application(), 7101L);
        MesPqcReleaseDossierWriteResult write = port.write(plan, 9001L);

        assertTrue(Boolean.TRUE.equals(plan.getCompletionBackfillDossier()));
        assertEquals(List.of(91L), write.getBatchRecordEvidenceIds());
        assertEquals(List.of(92L), write.getProcessInspectionEvidenceIds());
        assertEquals(hasLoss ? List.of(93L) : List.of(), write.getLossReportEvidenceIds());
        assertEquals(hasLoss ? "SUCCESS" : "NOT_REQUIRED", write.getLossReportStatus());
        assertEquals(hasLoss, write.getHasActualLoss());
        assertEquals(receipt.getLossQuantity(), write.getLossQuantity());
        verify(batchRecordWriter, never()).plan(any());
        verify(batchRecordWriter, never()).write(any(), any());
        verify(processInspectionWriter, never()).plan(any());
        verify(processInspectionWriter, never()).write(any(), any());
        verify(lossReportWriter, never()).plan(any());
        verify(lossReportWriter, never()).write(any(), any());
    }

    private void stubApplicationSources() {
        when(activeOrderMapper.selectById(10L)).thenReturn(activeOrder());
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(
                MesProcessPoolActiveOrderPickListBindingDO.builder().id(601L).pickListId(602L)
                        .sourceSnapshotHash("pick-hash").activeOrderId(10L).build()));
        when(workOrderMapper.selectById(20L)).thenReturn(workOrder());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(snapshot()));
        when(completionMapper.selectListByWorkOrderIds(List.of(20L))).thenReturn(List.of());
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(10L)).thenReturn(List.of());
        when(aggregateDetailMapper.selectInitialDetails(10L, false)).thenReturn(List.of());
        when(sourceSnapshotHasher.hash(any())).thenReturn("application-source-hash");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"[]", "[601]"})
    void noReportOrOnlyPickBindingProducesNoInspectionProductionOrLossEvidence(String sourceIds) {
        stubApplicationSources();
        var receipt = MesPendingReleaseFixture.pending(p2Receipt()).setBatchRecordSourceIdsJson(sourceIds);
        when(completionReceiptPort.getByActiveOrderId(10L, 1L)).thenReturn(receipt);
        var plan = port.plan(application(), 7101L);
        var write = port.write(plan, 9001L);
        assertEquals("PENDING", write.getLossReportStatus());
        assertNull(write.getHasActualLoss());
        assertNull(write.getLossQuantity());
        assertTrue(write.getBatchRecordEvidenceIds().isEmpty());
        assertTrue(write.getProcessInspectionEvidenceIds().isEmpty());
        assertTrue(write.getLossReportEvidenceIds().isEmpty());
        org.mockito.Mockito.verifyNoInteractions(batchRecordWriter, processInspectionWriter, lossReportWriter);
        receipt.setZeroLossConfirmationSnapshot("{}");
        assertThrows(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class,
                () -> port.write(plan, 9001L));
    }

    @Test
    void emptyPickListNeedsExplicitP2EvidenceAndReusesRealRecords() {
        when(activeOrderMapper.selectById(10L)).thenReturn(activeOrder());
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of());
        when(workOrderMapper.selectById(20L)).thenReturn(workOrder());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(snapshot()));
        when(sourceSnapshotHasher.hash(any())).thenReturn("application-source-hash");
        var receipt = p2Receipt().setPickListSources(List.of()).setReceiptHash("p2-receipt");
        when(completionReceiptPort.getByActiveOrderId(10L, 1L)).thenReturn(receipt);
        String snapshot = """
                {"pickListBindings":[],"pickListBindingItems":{},"orderExceptions":[{"code":"%s","message":"异常"}]}
                """;
        receipt.setFormalSourceSnapshotJson(snapshot.formatted("PQC_INCOMPLETE"));
        assertThrows(MesReleaseFlowBlockerException.class, () -> port.plan(application(), 7101L));
        receipt.setFormalSourceSnapshotJson(snapshot.formatted("PICK_LIST_MISSING"));
        var plan = port.plan(application(), 7101L);
        assertEquals(receipt, plan.getCompletionBackfillReceipt());
        assertEquals(List.of(91L), port.write(plan, 9001L).getBatchRecordEvidenceIds());
        verify(batchRecordWriter, never()).write(any(), any());
    }

    @Test
    void dossierUsesFrozenPartialScopeAndDetectsChangedConcessionEvidence() {
        var order = activeOrder();
        var bindings = List.of(MesProcessPoolActiveOrderPickListBindingDO.builder()
                .id(601L).pickListId(602L).sourceSnapshotHash("pick-hash").activeOrderId(10L).build());
        var conceded = new MesPqcInspectionTaskDO().setId(101L).setActiveOrderId(10L).setWorkOrderId(20L)
                .setRouteId(30L).setRouteVersionId(31L).setRegulationVersionId(41L).setQaProcessId(42L)
                .setSubmittedEventId(201L).setTaskStatus("SUBMITTED");
        var tasks = List.of(conceded, new MesPqcInspectionTaskDO().setId(102L).setTaskStatus("PENDING")
                .setRegulationVersionId(41L).setQaProcessId(43L));
        var evidence = new ConcessionEvidence(101L, 201L, 301L, "concession_release", 401L, "电子签名#501",
                LocalDateTime.of(2026, 8, 14, 11, 30), "{\"reviewOpinion\":\"original\"}");
        var receipt = p2Receipt().setFormalSourceSnapshotJson(JsonUtils.toJsonString(Map.of(
                "confirmIncompleteProgress", true, "pqcConcessions", List.of(evidence))));
        when(activeOrderMapper.selectById(10L)).thenReturn(order);
        when(pickListBindingMapper.selectListByActiveOrderId(10L)).thenReturn(bindings);
        when(workOrderMapper.selectById(20L)).thenReturn(workOrder());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(snapshot()));
        when(processSnapshotMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(snapshot()));
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(10L)).thenReturn(tasks);
        when(aggregateDetailMapper.selectInitialDetails(10L, false)).thenReturn(List.of());
        when(completionReceiptPort.getByActiveOrderId(10L, 1L)).thenReturn(receipt);
        when(concessionProgressResolver.evidenceByTaskId(order, tasks)).thenReturn(Map.of(101L, evidence));
        when(sourceSnapshotHasher.hash(any())).thenCallRealMethod();
        String expected = new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher().hash(
                new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input(1L, order, workOrder(), bindings,
                        List.of(snapshot()), List.of(), List.of(conceded), List.of(), List.of(evidence)));
        var application = application().setSourceSnapshotHash(expected);

        assertTrue(port.readiness(application, 7101L).isReady());
        assertEquals(expected, port.plan(application, 7101L).getSourceSnapshotHash());
        assertEquals("SUBMITTED", conceded.getTaskStatus());
        var changed = new ConcessionEvidence(101L, 201L, 301L, "concession_release", 401L, "电子签名#501",
                evidence.closedAt(), "{\"reviewOpinion\":\"changed\"}");
        when(concessionProgressResolver.evidenceByTaskId(order, tasks)).thenReturn(Map.of(101L, changed));
        assertFalse(port.readiness(application, 7101L).isReady());
        verify(processInspectionWriter, never()).plan(any());
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO application() {
        return new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(55L).setActiveOrderId(10L).setWorkOrderId(20L)
                .setRouteId(30L).setRouteVersionId(31L).setProductId(40L)
                .setBatchCode("BATCH-10").setSourceSnapshotHash("application-source-hash");
    }

    private MesProcessPoolActiveOrderDO activeOrder() {
        return MesProcessPoolActiveOrderDO.builder()
                .id(10L).workOrderId(20L).routeId(30L).routeVersionId(31L)
                .dccProjectCodeId(80L).build();
    }

    private MesProWorkOrderDO workOrder() {
        return MesProWorkOrderDO.builder()
                .id(20L).code("WO-10").productId(40L).batchCode("BATCH-10").build();
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO snapshot() {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .id(501L).activeOrderId(10L).workOrderId(20L)
                .routeId(30L).routeVersionId(31L).routeProcessId(301L).processId(401L).build();
    }

    private MesFlow6CompletionBackfillReceipt p2Receipt() {
        return new MesFlow6CompletionBackfillReceipt()
                .setReceiptId(90L).setTenantId(1L).setActiveOrderId(10L).setWorkOrderId(20L)
                .setRouteId(30L).setRouteVersionId(31L).setBatchCode("BATCH-10")
                .setStatus(MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                .setBatchRecordStatus("SUCCESS").setProcessInspectionStatus("SUCCESS")
                .setBatchRecordId(91L).setProcessInspectionId(92L)
                .setSourceSnapshotHash("p2-detail-source-hash")
                .setFormalSourceSnapshotJson("{\"p2\":\"formal-detail\"}")
                .setSignatureSnapshotJson("{\"signed\":true}")
                .setBatchRecordSourceIdsJson("[101,102]")
                .setProcessInspectionSourceIdsJson("[201,202]")
                .setHasActualLoss(false).setLossQuantity(BigDecimal.ZERO)
                .setLossReportStatus("NOT_REQUIRED")
                .setZeroLossConfirmationSnapshot("{\"status\":\"NO_FORMAL_LOSS\"}");
    }
}
