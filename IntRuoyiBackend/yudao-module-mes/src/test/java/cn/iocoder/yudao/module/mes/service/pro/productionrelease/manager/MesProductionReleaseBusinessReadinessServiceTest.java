package cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager;

import cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormActionInstanceMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionAttachmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessCheck;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrApprovalStatusMapping;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseOrderExceptionReader;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseCorrectionService;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProductionReleaseBusinessReadinessServiceTest {

    @Mock private MesProEdhrBatchExecutionTaskMapper batchExecutionTaskMapper;
    @Mock private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Mock private MesProBatchRecordExecutionMapper executionMapper;
    @Mock private MesProBatchRecordExecutionSignatureMapper executionSignatureMapper;
    @Mock private MesProBatchRecordExecutionAttachmentMapper attachmentMapper;
    @Mock private FormActionInstanceMapper formActionInstanceMapper;
    @Mock private MesOrderReleaseCompletenessService releaseCompletenessService;

    @Mock private MesReleaseOrderExceptionReader orderExceptionReader;
    @Mock private MesPqcReleaseCorrectionService correctionService;
    private MesProductionReleaseBusinessReadinessService service;

    @BeforeEach
    void setUp() {
        service = new MesProductionReleaseBusinessReadinessService(
                batchExecutionTaskMapper,
                batchExecutionOriginMapper,
                executionMapper,
                executionSignatureMapper,
                attachmentMapper,
                formActionInstanceMapper,
                releaseCompletenessService);
        ReflectionTestUtils.setField(service, "orderExceptionReader", orderExceptionReader);
        ReflectionTestUtils.setField(service, "correctionService", correctionService);
    }

    @Test
    void skipsNoLossConditionalLossFormWhenFormalCompletionOriginHasNoActualLoss() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProEdhrBatchExecutionTaskDO approvedMain = approvedMainTask(batch.getId(), 8001L);
        MesProEdhrBatchExecutionTaskDO conditionalLoss = conditionalLossTask(batch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_WAITING)
                .setRequiredFlag(Boolean.TRUE);
        when(batchExecutionTaskMapper.selectListByBatchExecutionId(batch.getId()))
                .thenReturn(List.of(approvedMain, conditionalLoss));
        when(batchExecutionOriginMapper.selectListByBatchExecutionId(batch.getId()))
                .thenReturn(List.of(origin(batch.getId(), false)));
        stubCompletedExecution(approvedMain.getExecutionId());
        stubPassingBusinessChecks(batch);

        MesProductionReleaseBusinessReadiness result = service.resolveBusinessReadinessChecks(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.dhrStatus());
    }

    @Test
    void keepsConditionalLossFormRequiredWhenFormalCompletionOriginHasActualLoss() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProEdhrBatchExecutionTaskDO approvedMain = approvedMainTask(batch.getId(), 8001L);
        MesProEdhrBatchExecutionTaskDO conditionalLoss = conditionalLossTask(batch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_WAITING)
                .setRequiredFlag(Boolean.TRUE);
        when(batchExecutionTaskMapper.selectListByBatchExecutionId(batch.getId()))
                .thenReturn(List.of(approvedMain, conditionalLoss));
        when(batchExecutionOriginMapper.selectListByBatchExecutionId(batch.getId()))
                .thenReturn(List.of(origin(batch.getId(), true)));
        stubCompletedExecution(approvedMain.getExecutionId());
        stubPassingBusinessChecks(batch);

        MesProductionReleaseBusinessReadiness result = service.resolveBusinessReadinessChecks(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_FAIL, result.dhrStatus());
    }

    @Test
    void keepsUnconditionalLossFormRequiredEvenWhenFormalCompletionOriginHasNoActualLoss() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProEdhrBatchExecutionTaskDO approvedMain = approvedMainTask(batch.getId(), 8001L);
        MesProEdhrBatchExecutionTaskDO requiredLoss = conditionalLossTask(batch.getId())
                .setRequiredPolicy("REQUIRED")
                .setRequiredConditionJson(null)
                .setStatus(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_WAITING)
                .setRequiredFlag(Boolean.TRUE);
        when(batchExecutionTaskMapper.selectListByBatchExecutionId(batch.getId()))
                .thenReturn(List.of(approvedMain, requiredLoss));
        stubCompletedExecution(approvedMain.getExecutionId());
        stubPassingBusinessChecks(batch);

        MesProductionReleaseBusinessReadiness result = service.resolveBusinessReadinessChecks(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_FAIL, result.dhrStatus());
    }

    @Test
    void resolvesFormalBusinessChecksWithoutDefaultPassAndKeepsCountsAligned() {
        MesProEdhrBatchExecutionDO batch = batch();
        when(batchExecutionTaskMapper.selectListByBatchExecutionId(901L)).thenReturn(List.of());
        when(releaseCompletenessService.evaluateInspectionResult(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, "INFO"));
        when(releaseCompletenessService.evaluateDeviationClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateReworkClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, "BLOCKER"));
        when(releaseCompletenessService.evaluateScrapRecorded(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateInventoryConsistency(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, "INFO"));

        MesProductionReleaseBusinessReadiness result = service.resolveBusinessReadinessChecks(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_FAIL, result.dhrStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.inspectionStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, result.deviationStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.reworkStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, result.scrapStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.inventoryStatus());
        assertEquals(6, result.requiredCheckCount());
        assertEquals(2, result.failedCheckCount());
        assertEquals(2, result.blockingCheckCount());
        assertTrue(result.hasBlockingChecks());
        assertTrue(result.snapshotJson().contains(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED));
        assertTrue(result.snapshotJson().contains(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE));
        verify(releaseCompletenessService).evaluateInspectionResult(batch);
        verify(releaseCompletenessService).evaluateDeviationClosed(batch);
        verify(releaseCompletenessService).evaluateReworkClosed(batch);
        verify(releaseCompletenessService).evaluateScrapRecorded(batch);
        verify(releaseCompletenessService).evaluateInventoryConsistency(batch);
    }

    @Test
    void treatsPrecheckRequiredAsBlockingUnverifiedBusinessCheck() {
        MesProEdhrBatchExecutionDO batch = batch();
        stubDhrApproved(batch);
        when(releaseCompletenessService.evaluateInspectionResult(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                        MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_REQUIRED, "INFO"));
        when(releaseCompletenessService.evaluateDeviationClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateReworkClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateScrapRecorded(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateInventoryConsistency(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));

        MesProductionReleaseBusinessReadiness result = service.resolveBusinessReadinessChecks(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.dhrStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_REQUIRED, result.inspectionStatus());
        assertEquals(6, result.requiredCheckCount());
        assertEquals(1, result.failedCheckCount());
        assertEquals(1, result.blockingCheckCount());
        assertTrue(result.hasBlockingChecks());
    }

    @Test
    void activeOrderFormalFactsUseFrozenPqcFactsInsteadOfLegacyEdhrFormChecks() {
        MesProEdhrBatchExecutionDO batch = batch();
        var application = application(batch);
        when(orderExceptionReader.read(901L, 801L, 301L))
                .thenReturn(List.of());
        when(releaseCompletenessService.evaluateInspectionResult(batch)).thenReturn(passingInspection());
        MesProductionReleaseBusinessReadiness result =
                service.resolveActiveOrderFormalFactsReadiness(batch, application);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.dhrStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.inspectionStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.deviationStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.reworkStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.scrapStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.inventoryStatus());
        assertEquals(6, result.requiredCheckCount());
        assertEquals(0, result.failedCheckCount());
        assertEquals(0, result.blockingCheckCount());
        assertTrue(result.snapshotJson().contains("ACTIVE_ORDER_FORMAL_FACTS"));
        verify(releaseCompletenessService).evaluateInspectionResult(batch);
        verify(correctionService, never()).hasCompletedResubmission(application);
        verify(releaseCompletenessService, never()).evaluateDeviationClosed(batch);
        verify(releaseCompletenessService, never()).evaluateReworkClosed(batch);
        verify(releaseCompletenessService, never()).evaluateScrapRecorded(batch);
        verify(releaseCompletenessService, never()).evaluateInventoryConsistency(batch);
        verify(batchExecutionTaskMapper, never()).selectListByBatchExecutionId(batch.getId());
    }

    @Test
    void unresolvedFactsAreWarningsNotFalsePassesOrApprovalBlockers() {
        var batch = batch();
        when(orderExceptionReader.read(901L, 801L, 301L)).thenReturn(List.of(
                new MesOrderException("PRODUCTION_INCOMPLETE", "产量不足"),
                new MesOrderException("DEVIATION_OPEN", "偏差未关闭"),
                new MesOrderException(MesOrderException.PICK_LIST_MISSING, "无领料单")));
        when(releaseCompletenessService.evaluateInspectionResult(batch)).thenReturn(passingInspection());
        var result = service.resolveActiveOrderFormalFactsReadiness(batch, application(batch));
        assertEquals("WARNING", result.dhrStatus());
        assertEquals("WARNING", result.inventoryStatus());
        assertEquals("WARNING", result.deviationStatus());
        assertEquals("PASS", result.inspectionStatus());
        assertEquals(6, result.requiredCheckCount());
        assertEquals(3, result.checks().stream().filter(item -> "WARNING".equals(item.severity())).count());
        assertFalse(result.hasBlockingChecks());
        assertTrue(result.snapshotJson().contains("WARNING"));
    }

    @Test
    void zeroCompletionAloneWarnsAndDoesNotWaiveMandatoryInspection() {
        var batch = batch();
        var app = application(batch);
        var zero = new MesOrderException(MesOrderException.PRODUCTION_ZERO_CONFIRMED, "原始确认数量为 0，待核实");
        when(orderExceptionReader.read(901L, 801L, 301L)).thenReturn(List.of(zero),
                List.of(zero, new MesOrderException(MesOrderException.PQC_INCOMPLETE, "必检未完成")));
        when(releaseCompletenessService.evaluateInspectionResult(batch)).thenReturn(passingInspection());
        var ready = service.resolveActiveOrderFormalFactsReadiness(batch, app);
        assertEquals("WARNING", ready.dhrStatus());
        assertFalse(ready.hasBlockingChecks());
        var blocked = service.resolveActiveOrderFormalFactsReadiness(batch, app);
        assertEquals("WARNING", blocked.dhrStatus());
        assertEquals("BLOCKER", blocked.inspectionStatus());
        assertTrue(blocked.hasBlockingChecks());
    }

    @Test
    void pendingLossWarnsWithoutPassingOrWaivingMandatoryInspection() {
        var batch = batch();
        var app = application(batch);
        var pending = new MesOrderException("LOSS_SOURCE_NOT_FORMED", "损耗待核实");
        when(orderExceptionReader.read(901L, 801L, 301L)).thenReturn(List.of(pending),
                List.of(pending, new MesOrderException("PQC_INCOMPLETE", "必检未完成")));
        when(releaseCompletenessService.evaluateInspectionResult(batch)).thenReturn(passingInspection());
        var ready = service.resolveActiveOrderFormalFactsReadiness(batch, app);
        assertEquals("WARNING", ready.scrapStatus());
        assertFalse(ready.hasBlockingChecks());
        var blocked = service.resolveActiveOrderFormalFactsReadiness(batch, app);
        assertEquals("WARNING", blocked.scrapStatus());
        assertEquals("BLOCKER", blocked.inspectionStatus());
        assertTrue(blocked.hasBlockingChecks());
    }

    @Test
    void incompleteReceiptRequiresBothThisRoundsCorrectionAndFormalInspection() {
        var batch = batch();
        var app = application(batch);
        when(orderExceptionReader.read(901L, 801L, 301L))
                .thenReturn(List.of(new MesOrderException("PQC_INCOMPLETE", "必检未完成")));
        when(correctionService.hasCompletedResubmission(app)).thenReturn(false, true);
        var first = service.resolveActiveOrderFormalFactsReadiness(batch, app);
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, first.inspectionStatus());
        assertEquals(1, first.blockingCheckCount());
        verify(releaseCompletenessService, never()).evaluateInspectionResult(batch);

        when(releaseCompletenessService.evaluateInspectionResult(batch)).thenReturn(
                check(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, "BLOCKER"), passingInspection());
        var attachmentsOnly = service.resolveActiveOrderFormalFactsReadiness(batch, app);
        assertTrue(attachmentsOnly.hasBlockingChecks());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, attachmentsOnly.inspectionStatus());
        var corrected = service.resolveActiveOrderFormalFactsReadiness(batch, app);
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, corrected.inspectionStatus());
        assertEquals(0, corrected.blockingCheckCount());
    }

    @Test
    void noCompletionFlagDoesNotWaiveInspectionOrAcceptAnotherOrdersPass() {
        var batch = batch();
        var app = application(batch);
        when(orderExceptionReader.read(901L, 801L, 301L)).thenReturn(List.of());
        String code = MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT;
        when(releaseCompletenessService.evaluateInspectionResult(batch)).thenReturn(
                check(code, MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, "BLOCKER"),
                check(code, MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"),
                check(code, MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, "INFO"));
        assertTrue(service.resolveActiveOrderFormalFactsReadiness(batch, app).hasBlockingChecks());
        assertThrows(IllegalStateException.class, () -> service.resolveActiveOrderFormalFactsReadiness(batch, app));
        assertThrows(IllegalStateException.class, () -> service.resolveActiveOrderFormalFactsReadiness(batch, app));
    }

    private static MesOrderReleaseCompletenessCheck passingInspection() {
        return new MesOrderReleaseCompletenessCheck(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                "检验结果检查", "INSPECTION", MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, "INFO",
                "QMS", "PQC_INSPECTION_TASK", "801", "801", "检验完成", "无需处理");
    }

    private static MesProcessPoolActiveOrderReleaseApplicationDO application(MesProEdhrBatchExecutionDO batch) {
        return new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(701L)
                .setActiveOrderId(801L)
                .setWorkOrderId(batch.getWorkOrderId())
                .setBatchExecutionId(batch.getId())
                .setBatchCode(batch.getBatchCode())
                .setWorkOrderCode(batch.getWorkOrderCode())
                .setSourceSnapshotHash("active-order-source-hash")
                .setPqcReleaseWorkTaskId(951L)
                .setPqcDecision("APPROVE")
                .setPqcDecidedBy(7002L)
                .setPqcDecidedAt(LocalDateTime.of(2026, 9, 20, 10, 0));
    }

    @Test
    void rejectsUnknownFormalResultInsteadOfTreatingItAsPass() {
        MesProEdhrBatchExecutionDO batch = batch();
        when(batchExecutionTaskMapper.selectListByBatchExecutionId(901L)).thenReturn(List.of());
        when(releaseCompletenessService.evaluateInspectionResult(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                        "UNKNOWN", "INFO"));
        when(releaseCompletenessService.evaluateDeviationClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateReworkClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateScrapRecorded(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateInventoryConsistency(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.resolveBusinessReadinessChecks(batch));

        assertTrue(failure.getMessage().contains("unknown business readiness check result"));
    }

    private void stubDhrApproved(MesProEdhrBatchExecutionDO batch) {
        when(batchExecutionTaskMapper.selectListByBatchExecutionId(batch.getId()))
                .thenReturn(List.of(approvedMainTask(batch.getId(), 8001L)));
        stubCompletedExecution(8001L);
    }

    private void stubCompletedExecution(Long executionId) {
        when(executionMapper.selectById(executionId)).thenReturn(new MesProBatchRecordExecutionDO()
                .setId(executionId)
                .setStatus(MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_FILL_COMPLETED)
                .setSubmittedAt(LocalDateTime.of(2026, 9, 13, 9, 0))
                .setClosedAt(LocalDateTime.of(2026, 9, 13, 10, 0))
                .setCellValuesHash("cell-values-hash")
                .setFieldAuditRevision(3L)
                .setFieldAuditHeadHash("field-audit-head-hash"));
        when(executionSignatureMapper.selectCount(any())).thenReturn(1L);
    }

    private void stubPassingBusinessChecks(MesProEdhrBatchExecutionDO batch) {
        when(releaseCompletenessService.evaluateInspectionResult(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, "INFO"));
        when(releaseCompletenessService.evaluateDeviationClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateReworkClosed(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateScrapRecorded(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO"));
        when(releaseCompletenessService.evaluateInventoryConsistency(batch))
                .thenReturn(check(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY,
                        MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, "INFO"));
    }

    private static MesProEdhrBatchExecutionTaskDO approvedMainTask(Long batchExecutionId, Long executionId) {
        return new MesProEdhrBatchExecutionTaskDO()
                .setId(7001L)
                .setBatchExecutionId(batchExecutionId)
                .setNodeType(MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_ROUTE_FORM)
                .setFormSlotType("MAIN")
                .setBatchRecordReportName("普通工序记录")
                .setRequiredPolicy("REQUIRED")
                .setStatus(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED)
                .setRequiredFlag(true)
                .setExecutionId(executionId);
    }

    private static MesProEdhrBatchExecutionTaskDO conditionalLossTask(Long batchExecutionId) {
        return new MesProEdhrBatchExecutionTaskDO()
                .setId(7002L)
                .setBatchExecutionId(batchExecutionId)
                .setNodeType(MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_ROUTE_FORM)
                .setFormSlotType("LOSS_REPORT")
                .setFormBindingKey("LOSS-FORM")
                .setBatchRecordReportName("损耗表")
                .setFormTemplateNameSnapshot("损耗表")
                .setRequiredPolicy("CONDITIONAL_REQUIRED")
                .setRequiredConditionJson("{\"type\":\"HAS_ACTUAL_LOSS\"}");
    }

    private static MesProEdhrBatchExecutionOriginDO origin(Long batchExecutionId, boolean hasActualLoss) {
        return MesProEdhrBatchExecutionOriginDO.builder()
                .id(hasActualLoss ? 9102L : 9101L)
                .batchExecutionId(batchExecutionId)
                .entryType("ACTIVE_ORDER_COMPLETION")
                .originKey("ACTIVE_ORDER:1001")
                .activeOrderId(1001L)
                .workOrderId(301L)
                .completionBackfillReceiptId(9901L)
                .completionBackfillReceiptHash("receipt-hash")
                .hasActualLoss(hasActualLoss)
                .sourceSnapshotHash("source-hash")
                .sourceCredentialId("9901")
                .sourceCredentialHash("receipt-hash")
                .sourceBundleHash("bundle-hash")
                .relationStatus(hasActualLoss ? "HAS_LOSS" : "NO_LOSS")
                .build();
    }

    private static MesProEdhrBatchExecutionDO batch() {
        return new MesProEdhrBatchExecutionDO()
                .setId(901L)
                .setBatchExecutionCode("BE-901")
                .setWorkOrderId(301L)
                .setWorkOrderCode("WO-001")
                .setBatchCode("BATCH-001")
                .setProductCode("P-001");
    }

    private static MesOrderReleaseCompletenessCheck check(String code, String result, String severity) {
        return new MesOrderReleaseCompletenessCheck(
                code,
                code + " name",
                "BUSINESS",
                result,
                severity,
                "MES",
                "EDHR_BATCH_EXECUTION",
                "901",
                "BE-901",
                code + " reason",
                code + " suggestion");
    }
}
