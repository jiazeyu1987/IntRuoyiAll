package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionOpenOrCreateByContextReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionOpenOrCreateByContextRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordCellLinkRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowProcessBatchRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordCellLinkRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowProcessBatchRecordMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSaveChangesCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSaveResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MesTeamLeaderActiveOrderReleaseProcessInspectionWriterTest {

    private static final long TENANT_ID = 1L;
    private static final long ACTIVE_ORDER_ID = 101L;
    private static final long WORK_ORDER_ID = 201L;
    private static final long PRODUCT_ID = 301L;
    private static final long ROUTE_ID = 401L;
    private static final long ROUTE_VERSION_ID = 402L;
    private static final long ROUTE_PROCESS_ID = 501L;
    private static final long PROCESS_ID = 502L;
    private static final long TASK_ID = 601L;
    private static final long EVENT_ID = 602L;
    private static final long PQC_RECORD_ID = 603L;
    private static final long REVIEW_ID = 604L;
    private static final long AGGREGATE_ID = 605L;
    private static final long REGULATION_ID = 701L;
    private static final long REGULATION_VERSION_ID = 702L;
    private static final long COMMON_TASK_ID = 1601L;
    private static final long COMMON_EVENT_ID = 1602L;
    private static final long COMMON_PQC_RECORD_ID = 1603L;
    private static final long COMMON_REVIEW_ID = 1604L;
    private static final long COMMON_AGGREGATE_ID = 1605L;
    private static final long COMMON_REGULATION_ID = 1701L;
    private static final long COMMON_REGULATION_VERSION_ID = 1702L;
    private static final long BINDING_ID = 801L;
    private static final String REPORT_ID = "PI-REPORT-1";
    private static final long BATCH_EXECUTION_ID = 901L;
    private static final long BATCH_TASK_ID = 902L;
    private static final long EXECUTION_ID = 903L;
    private static final long AUDIT_BATCH_ID = 904L;
    private static final LocalDateTime INSPECTED_AT = LocalDateTime.of(2026, 8, 9, 9, 10, 11);
    private static final LocalDateTime REVIEWED_AT = LocalDateTime.of(2026, 8, 9, 10, 11, 12);
    private static final List<String> PROCESS_INSPECTION_SUMMARY_FIELDS = List.of(
            "dccProjectCode", "dccProjectName", "qaVersionNo", "itemSummary",
            "resultSummary", "equipmentSummary", "overallJudgement", "inspectorSignedInfo",
            "reviewerSignedInfo");

    private MesTeamLeaderActiveOrderReleaseProcessInspectionReader reader;
    private MesProRouteFlowProcessBatchRecordMapper bindingMapper;
    private MesProBatchRecordCellLinkRuleMapper ruleMapper;
    private MesProEdhrBatchExecutionTaskMapper batchTaskMapper;
    private MesProBatchRecordExecutionService executionService;
    private MesProBatchRecordExecutionMapper executionMapper;
    private MesProBatchRecordExecutionFieldAuditService fieldAuditService;
    private MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort dynamicFormPort;
    private MesTeamLeaderActiveOrderReleaseProcessInspectionWriter writer;

    @BeforeEach
    void setUp() {
        reader = mock(MesTeamLeaderActiveOrderReleaseProcessInspectionReader.class);
        bindingMapper = mock(MesProRouteFlowProcessBatchRecordMapper.class);
        ruleMapper = mock(MesProBatchRecordCellLinkRuleMapper.class);
        batchTaskMapper = mock(MesProEdhrBatchExecutionTaskMapper.class);
        executionService = mock(MesProBatchRecordExecutionService.class);
        executionMapper = mock(MesProBatchRecordExecutionMapper.class);
        fieldAuditService = mock(MesProBatchRecordExecutionFieldAuditService.class);
        dynamicFormPort = mock(MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.class);
        writer = new MesTeamLeaderActiveOrderReleaseProcessInspectionWriterImpl(reader, bindingMapper, ruleMapper,
                batchTaskMapper, executionService, executionMapper, fieldAuditService, dynamicFormPort);
    }

    @Test
    void confirmedAggregateWritesTraditionalCurrentBatchExecutionWithExactEvidence() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        var completedAt = INSPECTED_AT.minusDays(1);
        stubFormalPlan(command, source().setInspectedAt(completedAt));
        stubWriteTarget();

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);
        MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult result =
                writer.write(plan, BATCH_EXECUTION_ID);

        assertTrue(plan.getBlockers().isEmpty());
        assertEquals(2, plan.getSignatureEvidence().size());
        assertEquals(completedAt, plan.getPreparedInspections().get(0).getMappedValues().stream()
                .filter(value -> value.getRule().getSourceFieldCode().endsWith("|inspectedAt"))
                .findFirst().orElseThrow().getValue());
        assertEquals(List.of(1101L, 1102L), plan.getSignatureEvidence().stream()
                .map(MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult.SignatureEvidence::getSignatureId)
                .toList());
        assertEquals(List.of(INSPECTED_AT, REVIEWED_AT), plan.getSignatureEvidence().stream()
                .map(MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult.SignatureEvidence::getSignedAt)
                .toList());
        assertEquals("PROCESS_INSPECTION", result.getDocumentType());
        assertEquals(List.of(EXECUTION_ID), result.getBatchRecordExecutionIds());
        assertEquals(List.of(AUDIT_BATCH_ID), result.getFieldAuditIds());
        assertFalse(result.getSourceValueHashes().isEmpty());

        ArgumentCaptor<MesProBatchRecordExecutionOpenOrCreateByContextReqVO> openCaptor =
                ArgumentCaptor.forClass(MesProBatchRecordExecutionOpenOrCreateByContextReqVO.class);
        verify(executionService).openOrCreateByContext(openCaptor.capture());
        MesProBatchRecordExecutionOpenOrCreateByContextReqVO open = openCaptor.getValue();
        assertEquals(BATCH_EXECUTION_ID, open.getBatchExecutionId());
        assertEquals(BATCH_TASK_ID, open.getTaskId());
        assertEquals(REPORT_ID, open.getBatchRecordReportId());
        assertEquals("PROCESS_INSPECTION", open.getFormSlotType());
        assertEquals("INTERNAL_RECORD", open.getRecordCategory());
        assertEquals("INTERNAL_TRACE", open.getValidationProfile());
        assertEquals(BINDING_ID, open.getRouteBindingId());

        ArgumentCaptor<MesProBatchRecordExecutionFieldAuditSaveChangesCommand> auditCaptor =
                ArgumentCaptor.forClass(MesProBatchRecordExecutionFieldAuditSaveChangesCommand.class);
        verify(fieldAuditService).saveSystemCellLinkChanges(auditCaptor.capture());
        MesProBatchRecordExecutionFieldAuditSaveChangesCommand audit = auditCaptor.getValue();
        assertTrue(audit.getIdempotencyKey().startsWith("AO_RELEASE_PQC_AGGREGATE_DETAIL:"));
        assertEquals(20, audit.getChanges().size());
        assertTrue(audit.getChanges().stream().anyMatch(change -> "10.5".equals(change.getNewValueDisplay())));
        assertTrue(audit.getChanges().stream().anyMatch(change -> "11001".equals(change.getNewValueDisplay())));
        assertTrue(audit.getChanges().stream().anyMatch(change -> "2026-08-09 10:11:12"
                .equals(change.getNewValueDisplay())));
    }

    @Test
    void missingInspectionTimeCannotUseTaskDateOrEventTime() {
        when(reader.read(any())).thenReturn(bundle(source().setInspectedAt(null)));
        assertEquals(List.of("PQC_SIGNATURE_REQUIRED"), blockerTypes(writer.plan(command())));
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void submittedOnlyTaskReturnsBlockerWithoutAnyTargetWrite() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getTask().setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED);
        when(reader.read(any())).thenReturn(bundle(source));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertEquals(List.of("PQC_CONFIRMED_AGGREGATE_REQUIRED"), blockerTypes(plan));
        verify(executionService, never()).openOrCreateByContext(any());
        verify(fieldAuditService, never()).saveSystemCellLinkChanges(any());
    }

    @Test
    void releaseUsesSubmittedEquipmentSnapshotEvenWhenQaEquipmentDiffers() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getAggregateDetails().get(0).setSelectedEquipmentId(9999L);
        when(reader.read(any())).thenReturn(bundle(source));
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any())).thenReturn(List.of(binding()));
        when(ruleMapper.selectEnabledListByScopeAndTargetReport(any(), any(), any())).thenReturn(rules());

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertTrue(plan.getBlockers().isEmpty());
        assertEquals(9999L, plan.getPreparedInspections().get(0).getMappedValues().stream()
                .filter(value -> value.getRule().getSourceFieldCode().endsWith("|selectedEquipmentId"))
                .findFirst().orElseThrow().getValue());
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void invalidNumericAggregateCannotBeAcceptedAsFailedJudgement() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getAggregateDetails().get(0).setItemResult("not-a-number");
        source.getAggregateDetails().get(0).setMeasuredValue("not-a-number");
        source.getAggregateDetails().get(0).setJudgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
        source.getPqcRecord().setInspectionResult(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
        when(reader.read(any())).thenReturn(bundle(source));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertEquals(List.of("PQC_QA_ITEM_MISMATCH"), blockerTypes(plan));
        assertEquals("PRESSURE", plan.getBlockers().get(0).getObjectCode());
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void missingScrapEvidenceCannotBeAssumedZero() {
        var source = source();
        source.getPqcRecord().setRawPayload(null);
        when(reader.read(any())).thenReturn(bundle(source));
        assertEquals(List.of("PQC_QA_ITEM_MISMATCH"), blockerTypes(writer.plan(command())));
    }

    @Test
    void overflowScrapQuantityCannotBecomeZero() {
        var source = source();
        source.getPqcRecord().setRawPayload("{\"scrapQuantity\":4294967296}");
        when(reader.read(any())).thenReturn(bundle(source));
        assertEquals(List.of("PQC_QA_ITEM_MISMATCH"), blockerTypes(writer.plan(command())));
    }

    @Test
    void scrapQuantityDoesNotRequireFailedInspectionResultWhenAllSamplesPass() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getPqcRecord()
                .setInspectionResult(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                .setRawPayload("{\"scrapQuantity\":1,\"pqcDraft\":{\"scrapQuantity\":1}}");
        when(reader.read(any())).thenReturn(bundle(source));
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any())).thenReturn(List.of(binding()));
        when(ruleMapper.selectEnabledListByScopeAndTargetReport(any(), any(), any())).thenReturn(rules());

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertTrue(plan.getBlockers().isEmpty());
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void booleanAggregateKeepsItsFormalMeasuredValueDuringSideEffectFreePlan() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        MesPqcProcessInspectionAggregateDetailDO detail = source.getAggregateDetails().get(0);
        detail.setStandardLowerLimit(null);
        detail.setStandardUpperLimit(null);
        detail.setStandardUnit(null);
        detail.setStandardPrecision(null);
        detail.setResultType("BOOLEAN");
        detail.setItemResult("合格");
        detail.setMeasuredValue("合格");
        MesQaInspectionRegulationItemDO item = source.getRegulationItems().get(0);
        item.setStandardLowerLimit(null);
        item.setStandardUpperLimit(null);
        item.setStandardUnit(null);
        item.setStandardPrecision(null);
        item.setResultType("BOOLEAN");
        when(reader.read(command)).thenReturn(bundle(source));
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any())).thenReturn(List.of(binding()));
        List<MesProBatchRecordCellLinkRuleDO> choiceRules = new ArrayList<>(rules());
        choiceRules.removeIf(rule -> List.of("standardLowerLimit", "standardUpperLimit", "standardUnit",
                "standardPrecision").contains(rule.getSourceFieldCode().substring(rule.getSourceFieldCode().lastIndexOf('|') + 1)));
        choiceRules.stream().filter(rule -> rule.getSourceFieldCode().endsWith("|measuredValue")).findFirst()
                .orElseThrow().setTargetValueType("STRING");
        when(ruleMapper.selectEnabledListByScopeAndTargetReport(any(), any(), any())).thenReturn(choiceRules);

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);

        assertTrue(plan.getBlockers().isEmpty());
        assertEquals("合格", plan.getPreparedInspections().get(0).getMappedValues().stream()
                .filter(value -> value.getRule().getSourceFieldCode().endsWith("|measuredValue"))
                .findFirst().orElseThrow().getValue());
        verify(executionService, never()).openOrCreateByContext(any());
        verify(fieldAuditService, never()).saveSystemCellLinkChanges(any());
    }

    @Test
    void missingRequiredMappingReturnsLocatedBlocker() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        when(reader.read(command)).thenReturn(bundle(source()));
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any())).thenReturn(List.of(binding()));
        List<MesProBatchRecordCellLinkRuleDO> incomplete = new ArrayList<>(rules());
        incomplete.removeIf(rule -> rule.getSourceFieldCode().endsWith("|reviewedAt"));
        when(ruleMapper.selectEnabledListByScopeAndTargetReport(any(), any(), any())).thenReturn(incomplete);

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);

        assertEquals(List.of("PROCESS_INSPECTION_MAPPING_REQUIRED"), blockerTypes(plan));
        assertEquals("FIRST|reviewedAt", plan.getBlockers().get(0).getObjectCode());
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void routeBoundProcessInspectionFormTemplateCoexistsWithWorkOrderBatchCodeRule() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        when(reader.read(command)).thenReturn(bundle(source().setInspectedAt(INSPECTED_AT.minusDays(1))));
        MesProRouteFlowProcessBatchRecordDO binding = dynamicFormBinding(28L, "PI_" + ROUTE_PROCESS_ID);
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any()))
                .thenReturn(List.of(binding));
        List<MesProBatchRecordCellLinkRuleDO> rules = dynamicRules();
        List<MesProBatchRecordCellLinkRuleDO> storedRules = new ArrayList<>(rules);
        storedRules.add(productionWorkOrderBatchCodeRule(3900L, 2801L, "FORMTPL:2801", 30, 1));
        when(ruleMapper.selectEnabledListByScopeAndTargetReport("FORM_TEMPLATE_VERSION", 2801L, "FORMTPL:2801"))
                .thenReturn(storedRules);
        when(dynamicFormPort.resolveTarget(binding, rules, "ID")).thenReturn(dynamicTarget(rules));
        when(batchTaskMapper.selectListByBatchExecutionId(BATCH_EXECUTION_ID))
                .thenReturn(List.of(dynamicBatchTask()));
        when(dynamicFormPort.write(any())).thenReturn(
                new MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteResult()
                        .setFormCenterInstanceId(9801L)
                        .setFieldAuditSnapshotId(9802L)
                        .setFieldAuditHeadHash("dynamic-audit-head")
                        .setEffectiveStatus("EFFECTIVE"));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);
        MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult result =
                writer.write(plan, BATCH_EXECUTION_ID);

        assertTrue(plan.getBlockers().isEmpty());
        assertEquals(List.of(9801L), result.getFormCenterInstanceIds());
        assertEquals(List.of(9802L), result.getFieldAuditIds());
        assertEquals(List.of("dynamic-audit-head"), result.getFieldAuditHeadHashes());
        ArgumentCaptor<MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand> captor =
                ArgumentCaptor.forClass(
                        MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand.class);
        verify(dynamicFormPort).write(captor.capture());
        assertEquals(BATCH_EXECUTION_ID, captor.getValue().getBatchExecutionId());
        assertEquals(BATCH_TASK_ID, captor.getValue().getBatchTask().getId());
        assertEquals(PROCESS_INSPECTION_SUMMARY_FIELDS.size(), captor.getValue().getFields().size());
        assertTrue(captor.getValue().getFields().stream()
                .allMatch(field -> field.getSourceCellKey().startsWith("SUMMARY|")));
        assertTrue(captor.getValue().getFields().stream()
                .noneMatch(field -> "batchCode".equals(field.getSourceFieldCode())));
        assertTrue(captor.getValue().getFields().stream()
                .anyMatch(field -> "itemSummary".equals(field.getSourceFieldCode())
                        && field.getDisplayValue().contains("PRESSURE")));
        for (var summary : List.of("itemSummary", "resultSummary")) {
            assertTrue(captor.getValue().getFields().stream().anyMatch(field -> summary.equals(field.getSourceFieldCode())
                    && field.getDisplayValue().contains("date=2026-08-08")));
        }
        assertTrue(captor.getValue().getFields().stream()
                .anyMatch(field -> "overallJudgement".equals(field.getSourceFieldCode())
                        && MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS.equals(field.getDisplayValue())));
        assertTrue(captor.getValue().getFields().stream()
                .allMatch(field -> field.getTargetFieldCode() != null && field.getSourceValueHash() != null));
        verify(executionService, never()).openOrCreateByContext(any());
        verify(fieldAuditService, never()).saveSystemCellLinkChanges(any());
    }

    @Test
    void dynamicFormBackfillAggregatesMultipleInspectionTasksBeforeEffectiveSubmit() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource pressure = source();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource flow = secondInspectionSource();
        List<MesQaInspectionRegulationItemDO> qaItems = List.of(pressure.getRegulationItems().get(0),
                qaItem(704L, "FLOW", "流量").setQaProcessId(8002L));
        flow.getTask().setQaProcessId(8002L);
        pressure.setRegulationItems(qaItems);
        flow.setRegulationItems(qaItems);
        when(reader.read(command)).thenReturn(new MesTeamLeaderActiveOrderReleaseProcessInspectionReader.SourceBundle()
                .setSources(List.of(pressure, flow)));
        MesProRouteFlowProcessBatchRecordDO binding = dynamicFormBinding(28L, "PI_" + ROUTE_PROCESS_ID);
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any()))
                .thenReturn(List.of(binding));
        List<MesProBatchRecordCellLinkRuleDO> rules = dynamicRules();
        when(ruleMapper.selectEnabledListByScopeAndTargetReport("FORM_TEMPLATE_VERSION", 2801L, "FORMTPL:2801"))
                .thenReturn(rules);
        when(dynamicFormPort.resolveTarget(any(), any(), any())).thenReturn(dynamicTarget(rules));
        when(batchTaskMapper.selectListByBatchExecutionId(BATCH_EXECUTION_ID))
                .thenReturn(List.of(dynamicBatchTask()));
        when(dynamicFormPort.write(any())).thenReturn(
                new MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteResult()
                        .setFormCenterInstanceId(9801L)
                        .setFieldAuditSnapshotId(9802L)
                        .setFieldAuditHeadHash("dynamic-combined-audit-head")
                        .setEffectiveStatus("EFFECTIVE"));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);
        MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult result =
                writer.write(plan, BATCH_EXECUTION_ID);

        assertTrue(plan.getBlockers().isEmpty(), () -> "blockers=" + blockerTypes(plan));
        assertEquals(2, plan.getPreparedInspections().size());
        assertEquals(List.of(9801L), result.getFormCenterInstanceIds());
        assertEquals(List.of(9802L), result.getFieldAuditIds());
        ArgumentCaptor<MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand> captor =
                ArgumentCaptor.forClass(
                        MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand.class);
        verify(dynamicFormPort, times(1)).write(captor.capture());
        MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand writeCommand =
                captor.getValue();
        assertEquals(BATCH_TASK_ID, writeCommand.getBatchTask().getId());
        assertEquals(9801L, writeCommand.getBatchTask().getFormCenterInstanceId());
        assertEquals(PROCESS_INSPECTION_SUMMARY_FIELDS.size(), writeCommand.getFields().size());
        assertEquals(4, writeCommand.getSignatureEvidence().size());
        assertTrue(writeCommand.getFields().stream()
                .anyMatch(field -> "itemSummary".equals(field.getSourceFieldCode())
                        && field.getDisplayValue().contains("PRESSURE")
                        && field.getDisplayValue().contains("FLOW")));
        assertTrue(writeCommand.getFields().stream()
                .anyMatch(field -> "inspectorSignedInfo".equals(field.getSourceFieldCode())
                        && field.getDisplayValue().contains("sourceId=601")
                        && field.getDisplayValue().contains("sourceId=1601")));
        assertTrue(writeCommand.getFields().stream()
                .allMatch(field -> field.getSourceValueHash() != null
                        && field.getSourceValueHash().length() == 64));
        verify(executionService, never()).openOrCreateByContext(any());
        verify(fieldAuditService, never()).saveSystemCellLinkChanges(any());
    }

    @Test
    void routeBoundProcessInspectionFormTemplateIsResolvedFromBindingWhenItIsNot28() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        when(reader.read(command)).thenReturn(bundle(source()));
        MesProRouteFlowProcessBatchRecordDO binding = dynamicFormBinding(31L, "PI_" + ROUTE_PROCESS_ID)
                .setLastPublishedTemplateVersionId(3101L)
                .setLastPublishedTemplateVersionNo("V2")
                .setFormTemplateNameSnapshot("按压式压力泵过程检验记录");
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any()))
                .thenReturn(List.of(binding));
        List<MesProBatchRecordCellLinkRuleDO> rules = dynamicRules();
        rules.forEach(rule -> {
            rule.setScopeId(3101L);
            rule.setTargetReportId("FORMTPL:3101");
            rule.setTemplateSnapshotHash("target-template-snapshot-31");
        });
        List<MesProBatchRecordCellLinkRuleDO> storedRules = new ArrayList<>(rules);
        storedRules.add(productionWorkOrderBatchCodeRule(3900L, 3101L, "FORMTPL:3101", 30, 1));
        when(ruleMapper.selectEnabledListByScopeAndTargetReport("FORM_TEMPLATE_VERSION", 3101L, "FORMTPL:3101"))
                .thenReturn(storedRules);
        when(dynamicFormPort.resolveTarget(binding, rules, "ID"))
                .thenReturn(dynamicTarget(rules).setTemplateVersionId(3101L)
                        .setTemplateSnapshotHash("published-template-snapshot-31"));
        when(batchTaskMapper.selectListByBatchExecutionId(BATCH_EXECUTION_ID))
                .thenReturn(List.of(dynamicBatchTask().setFormTemplateId(31L)
                        .setFormTemplateVersionId(3101L).setFormTemplateVersionNo("V2")));
        when(dynamicFormPort.write(any())).thenReturn(
                new MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteResult()
                        .setFormCenterInstanceId(9801L)
                        .setFieldAuditSnapshotId(9802L)
                        .setFieldAuditHeadHash("dynamic-audit-head")
                        .setEffectiveStatus("EFFECTIVE"));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);
        MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult result =
                writer.write(plan, BATCH_EXECUTION_ID);

        assertTrue(plan.getBlockers().isEmpty());
        assertEquals(List.of(9801L), result.getFormCenterInstanceIds());
        assertEquals(List.of(9802L), result.getFieldAuditIds());
        assertEquals(List.of("dynamic-audit-head"), result.getFieldAuditHeadHashes());
        ArgumentCaptor<MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand> captor =
                ArgumentCaptor.forClass(
                        MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand.class);
        verify(dynamicFormPort).write(captor.capture());
        assertEquals(31L, captor.getValue().getBinding().getFormTemplateId());
        assertEquals(3101L, captor.getValue().getBinding().getLastPublishedTemplateVersionId());
        assertEquals("V2", captor.getValue().getBinding().getLastPublishedTemplateVersionNo());
        assertEquals(3101L, captor.getValue().getTarget().getTemplateVersionId());
        assertEquals(BATCH_EXECUTION_ID, captor.getValue().getBatchExecutionId());
        assertEquals(BATCH_TASK_ID, captor.getValue().getBatchTask().getId());
    }

    @Test
    void missingFormalDccProductIdentityBlocksBeforeBindingOrAnyTargetWrite() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source().setDccProject(null);
        when(reader.read(any())).thenReturn(bundle(source));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertEquals(List.of("PQC_DCC_PROJECT_IDENTITY_REQUIRED"), blockerTypes(plan));
        verify(bindingMapper, never()).selectListByRouteProcessIdsAndUseType(any(), any());
        verify(dynamicFormPort, never()).write(any());
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void routeProjectCodeDccIdentityDoesNotRequireMesProductAsDccProductMaster() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getDccProject().setProductMasterId(11L);
        stubFormalPlan(command, source);

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);

        assertTrue(plan.getBlockers().isEmpty());
    }

    @Test
    void showroomMasterChangeDoesNotChangeProductionInspectionEvidence() {
        var command = command();
        var source = source();
        source.getDccProject().setProductMasterId(null);
        stubFormalPlan(command, source);
        var first = writer.plan(command);
        assertTrue(first.getBlockers().isEmpty());
        source.getDccProject().setProductMasterId(987654L);
        var second = writer.plan(command);
        assertTrue(second.getBlockers().isEmpty());
        assertEquals(first.getSourceValueHashes(), second.getSourceValueHashes());
        assertEquals(first.getPreparedInspections().get(0).getEvidenceHash(),
                second.getPreparedInspections().get(0).getEvidenceHash());
    }

    @Test
    void commonQaTaskPlansAlongsideDedicatedQaTaskByItsFrozenTaskVersion() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource dedicatedSource = source();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource commonSource = commonQaSource();
        when(reader.read(command)).thenReturn(new MesTeamLeaderActiveOrderReleaseProcessInspectionReader.SourceBundle()
                .setSources(List.of(dedicatedSource, commonSource)));
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any())).thenReturn(List.of(binding()));
        when(ruleMapper.selectEnabledListByScopeAndTargetReport(any(), any(), any())).thenReturn(rules());

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);

        assertTrue(plan.getBlockers().isEmpty());
        assertEquals(List.of(REGULATION_VERSION_ID, COMMON_REGULATION_VERSION_ID),
                plan.getPreparedInspections().stream()
                        .map(inspection -> inspection.getSource().getRegulationVersion().getId())
                        .toList());
        assertTrue(plan.getPreparedInspections().stream()
                .anyMatch(inspection -> MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(
                        inspection.getSource().getRegulation().getOwnerModule())));
        assertEquals(COMMON_TASK_ID, plan.getPreparedInspections().get(1).getSource().getTask().getId());
    }

    @Test
    void stageTaskMustIncludeAllSiblingQaItemsInItsFrozenProcess() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.setRegulationItems(List.of(source.getRegulationItems().get(0),
                qaItem(704L, "FLOW", "流量")));
        when(reader.read(command)).thenReturn(bundle(source));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);

        assertEquals(List.of("PQC_QA_ITEM_MISMATCH"), blockerTypes(plan));
    }

    @Test
    void commonQaTaskPlansWithItsOwnFrozenVersionAndItemScope() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getRegulation()
                .setDccProjectCodeId(null)
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                .setRegulationCode("COMMON-PACK")
                .setRegulationName("通用包装检验规程");
        source.setRegulationItems(List.of(source.getRegulationItems().get(0),
                qaItem(704L, "FLOW", "流量").setQaProcessId(8002L)));
        source.getQaDccProvenance()
                .setProvenanceType("COMMON_QA_REGULATION_VERSION")
                .setProvenanceId("common:" + source.getRegulationVersion().getId())
                .setProvenanceSnapshotHash("common-provenance-hash");
        stubFormalPlan(command, source);

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);

        assertTrue(plan.getBlockers().isEmpty(), () -> "blockers=" + blockerTypes(plan));
        assertEquals(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON,
                plan.getPreparedInspections().get(0).getSource().getRegulation().getOwnerModule());
    }

    @Test
    void routeProjectCodeMismatchBlocksBeforeBindingOrAnyTargetWrite() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source()
                .setRouteProjectCode("IDPR");
        when(reader.read(any())).thenReturn(bundle(source));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertEquals(List.of("PQC_DCC_PROJECT_IDENTITY_REQUIRED"), blockerTypes(plan));
        verify(bindingMapper, never()).selectListByRouteProcessIdsAndUseType(any(), any());
        verify(dynamicFormPort, never()).write(any());
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void qaWithoutExplicitDccProvenanceBlocksBeforeBindingOrAnyTargetWrite() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source()
                .setQaDccProvenance(
                        new MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort.Resolution()
                                .setBlockerType("PQC_DCC_QA_PROVENANCE_REQUIRED")
                                .setBlockerMessage("QA 版本缺少正式 DCC 项目来源关系"));
        when(reader.read(any())).thenReturn(bundle(source));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertEquals(List.of("PQC_DCC_QA_PROVENANCE_REQUIRED"), blockerTypes(plan));
        verify(bindingMapper, never()).selectListByRouteProcessIdsAndUseType(any(), any());
        verify(dynamicFormPort, never()).write(any());
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void missingPqcReviewSignatureReturnsBlocker() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getReview().setReviewSignatureId(null);
        when(reader.read(any())).thenReturn(bundle(source));

        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command());

        assertEquals(List.of("PQC_SIGNATURE_REQUIRED"), blockerTypes(plan));
        verify(executionService, never()).openOrCreateByContext(any());
    }

    @Test
    void wrongCurrentBatchTaskFailsBeforeOpeningExecution() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        stubFormalPlan(command, source());
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan = writer.plan(command);
        when(batchTaskMapper.selectListByBatchExecutionId(BATCH_EXECUTION_ID)).thenReturn(List.of(
                batchTask().setFormSlotType("MAIN")));

        assertThrows(ServiceException.class, () -> writer.write(plan, BATCH_EXECUTION_ID));
        verify(executionService, never()).openOrCreateByContext(any());
        verify(fieldAuditService, never()).saveSystemCellLinkChanges(any());
    }

    @Test
    void replayUsesStableIdempotencyAndSourceHashesIgnoreRawPayload() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command = command();
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource firstSource = source();
        stubFormalPlan(command, firstSource);
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan firstPlan = writer.plan(command);
        reset(reader, bindingMapper, ruleMapper);
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource replaySource = source();
        replaySource.getEvent().setRawPayload("different-raw-payload-that-is-not-a-source");
        stubFormalPlan(command, replaySource);
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan replayPlan = writer.plan(command);
        assertEquals(firstPlan.getSourceValueHashes(), replayPlan.getSourceValueHashes());

        stubWriteTarget();
        writer.write(replayPlan, BATCH_EXECUTION_ID);
        writer.write(replayPlan, BATCH_EXECUTION_ID);

        ArgumentCaptor<MesProBatchRecordExecutionFieldAuditSaveChangesCommand> captor =
                ArgumentCaptor.forClass(MesProBatchRecordExecutionFieldAuditSaveChangesCommand.class);
        verify(fieldAuditService, times(2)).saveSystemCellLinkChanges(captor.capture());
        assertEquals(captor.getAllValues().get(0).getIdempotencyKey(),
                captor.getAllValues().get(1).getIdempotencyKey());
    }

    @Test
    void twentyOneQaStagesWriteOneOrderFormWithAllResultsAndSignatures() {
        var command = command();
        List<MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource> sources = new ArrayList<>();
        for (long process = 1; process <= 7; process++) {
            for (String stage : List.of("FIRST", "PATROL_AM", "PATROL_PM")) {
                var source = source();
                long index = sources.size() + 1;
                String type = stage.equals("FIRST") ? "FIRST" : "PATROL";
                source.getTask().setId(6000L + index).setQaProcessId(8000L + process)
                        .setSubmittedEventId(7000L + index).setInspectionRuleKey(type).setInspectionType(type)
                        .setShiftCode(type).setRoundNo("PATROL_PM".equals(stage) ? 2 : 1);
                if ("PATROL".equals(type)) {
                    source.getTask().setInspectionSamplingPlanJson(JsonUtils.toJsonString(java.util.Map.of("PRESSURE",
                            cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(BigDecimal.ONE, "I", new BigDecimal("0.4")))));
                }
                source.getRegulationItems().get(0).setQaProcessId(8000L + process).setInspectionType(type);
                source.getAggregateDetails().get(0).setId(9000L + index).setPqcTaskId(6000L + index)
                        .setEventId(7000L + index).setReviewId(10000L + index).setInspectionType(type)
                        .setSourcePqcRecordId(11000L + index).setShiftCode(type).setRoundNo("PATROL_PM".equals(stage) ? 2 : 1);
                source.getEvent().setId(7000L + index).setFeedbackSourceId(6000L + index).setSignatureId(12000L + index);
                source.getPqcRecord().setId(11000L + index).setEventId(7000L + index)
                        .setProcessInspectionReviewId(10000L + index).setSignatureId(12000L + index);
                source.getReview().setId(10000L + index).setEventId(7000L + index).setReviewSignatureId(13000L + index);
                sources.add(source);
            }
        }
        when(reader.read(command)).thenReturn(
                new MesTeamLeaderActiveOrderReleaseProcessInspectionReader.SourceBundle().setSources(sources));
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any()))
                .thenReturn(List.of(dynamicFormBinding(28L, "ORDER_PI")));
        var rules = dynamicRules();
        when(ruleMapper.selectEnabledListByScopeAndTargetReport(any(), any(), any())).thenReturn(rules);
        when(dynamicFormPort.resolveTarget(any(), any(), any())).thenReturn(dynamicTarget(rules));
        when(batchTaskMapper.selectListByBatchExecutionId(BATCH_EXECUTION_ID)).thenReturn(
                List.of(dynamicBatchTask().setFormBindingKey("ORDER_PI")));
        when(dynamicFormPort.write(any())).thenReturn(
                new MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteResult()
                        .setFormCenterInstanceId(9801L).setFieldAuditSnapshotId(9802L)
                        .setFieldAuditHeadHash("order-qa-stage-audit").setEffectiveStatus("EFFECTIVE"));
        var plan = writer.plan(command);
        assertTrue(plan.getBlockers().isEmpty(), () -> "blockers=" + blockerTypes(plan));
        assertEquals(21, plan.getPreparedInspections().size());
        assertEquals(42, plan.getSignatureEvidence().size());
        assertEquals(List.of(9801L), writer.write(plan, BATCH_EXECUTION_ID).getFormCenterInstanceIds());
        var captured = ArgumentCaptor.forClass(MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.WriteCommand.class);
        verify(dynamicFormPort).write(captured.capture());
        String results = captured.getValue().getFields().stream()
                .filter(field -> "itemSummary".equals(field.getSourceFieldCode()))
                .map(field -> String.valueOf(field.getValue())).findFirst().orElseThrow();
        for (long process = 1; process <= 7; process++) {
            for (String stage : List.of("FIRST", "PATROL_AM", "PATROL_PM")) {
                assertTrue(results.contains("qaProcessId=" + (8000L + process) + "|stage=" + (stage.equals("FIRST") ? "FIRST" : "PATROL") + "|round=" + (stage.equals("PATROL_PM") ? 2 : 1) + "|date=2026-08-09"), results);
            }
        }
    }

    private void stubFormalPlan(MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command,
                                MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source) {
        when(reader.read(command)).thenReturn(bundle(source));
        when(bindingMapper.selectListByRouteIdAndUseType(any(), any())).thenReturn(List.of(binding()));
        when(ruleMapper.selectEnabledListByScopeAndTargetReport(any(), any(), any())).thenReturn(rules());
    }

    private void stubWriteTarget() {
        when(batchTaskMapper.selectListByBatchExecutionId(BATCH_EXECUTION_ID)).thenReturn(List.of(batchTask()));
        when(executionService.openOrCreateByContext(any())).thenReturn(
                new MesProBatchRecordExecutionOpenOrCreateByContextRespVO().setId(EXECUTION_ID));
        when(executionMapper.selectById(EXECUTION_ID)).thenReturn(execution());
        when(fieldAuditService.saveSystemCellLinkChanges(any())).thenReturn(
                new MesProBatchRecordExecutionFieldAuditSaveResult()
                        .setAuditBatchId(AUDIT_BATCH_ID)
                        .setCellValuesHash("after-cell-hash")
                        .setFieldAuditHeadHash("after-audit-head")
                        .setChangedFieldCount(20));
    }

    private static MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command() {
        return new MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand()
                .setTenantId(TENANT_ID)
                .setActiveOrderId(ACTIVE_ORDER_ID)
                .setWorkOrderId(WORK_ORDER_ID)
                .setProductId(PRODUCT_ID)
                .setRouteId(ROUTE_ID)
                .setRouteVersionId(ROUTE_VERSION_ID)
                .setBatchCode("BATCH-001")
                .setSourceSnapshotHash("source-snapshot-001");
    }

    private static MesTeamLeaderActiveOrderReleaseProcessInspectionReader.SourceBundle bundle(
            MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source) {
        return new MesTeamLeaderActiveOrderReleaseProcessInspectionReader.SourceBundle()
                .setSources(List.of(source));
    }

    private static MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source() {
        MesPqcInspectionTaskDO task = MesPqcInspectionTaskDO.builder()
                .id(TASK_ID).activeOrderId(ACTIVE_ORDER_ID).workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                .routeProcessId(null).processId(null)
                .qaProcessId(8001L).qaItemCode("").inspectionRuleKey("FIRST")
                .regulationVersionId(REGULATION_VERSION_ID).inspectionType("FIRST")
                .businessDate(LocalDate.of(2026, 8, 9)).shiftCode("DAY").roundNo(1)
                .plannedInspectionQuantity(1).actualInspectionQuantity(1)
                .inspectionItemPlanJson("{\"PRESSURE\":1}")
                .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED).build();
        task.setTenantId(TENANT_ID);
        MesPqcProcessInspectionAggregateDetailDO detail = MesPqcProcessInspectionAggregateDetailDO.builder()
                .id(AGGREGATE_ID).sourcePqcRecordId(PQC_RECORD_ID).sourcePieceDetailId(606L)
                .eventId(EVENT_ID).reviewId(REVIEW_ID).productionSubmitEventId(607L).pqcTaskId(TASK_ID)
                .activeOrderId(ACTIVE_ORDER_ID).workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID).routeProcessId(null).processId(null)
                .regulationVersionId(REGULATION_VERSION_ID).inspectionType("FIRST")
                .businessDate(LocalDate.of(2026, 8, 9)).shiftCode("DAY").roundNo(1)
                .actualInspectionQuantity(1).sampleNo(1).itemCode("PRESSURE").itemName("压力")
                .inspectionMethod("压力表测量").standardText("10.0-11.0 MPa")
                .selectedEquipmentId(10001L).selectedEquipmentCode("EQ-P").selectedEquipmentName("压力表")
                .selectedEquipmentNumber("EQ-P-01").standardLowerLimit(new BigDecimal("10.0"))
                .standardUpperLimit(new BigDecimal("11.0")).standardUnit("MPa").standardPrecision(1)
                .resultType("NUMERIC").itemResult("10.5").measuredValue("10.5")
                .judgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                .aggregatedAt(LocalDateTime.of(2026, 8, 9, 10, 12, 13)).build();
        detail.setTenantId(TENANT_ID);
        MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder()
                .id(EVENT_ID).eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeProcessId(null)
                .processId(null).actualEmployeeId(11001L).feedbackSourceType("MES_PQC_INSPECTION_TASK")
                .feedbackSourceId(TASK_ID).serverSubmitTime(INSPECTED_AT).signatureId(1101L)
                .signatureUserId(11001L).signatureSnapshot("pqc-signature-evidence")
                .rawPayload("raw-payload-must-not-enter-hash").build();
        event.setTenantId(TENANT_ID);
        MesProProcessPoolPqcRecordDO record = MesProProcessPoolPqcRecordDO.builder()
                .id(PQC_RECORD_ID).eventId(EVENT_ID).productionSubmitEventId(607L).workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID).routeProcessId(null).processId(null)
                .actualEmployeeId(11001L).signatureId(1101L).signatureUserId(11001L)
                .inspectionResult(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                .serverSubmitTime(INSPECTED_AT)
                .processInspectionAggregationStatus(
                        MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_AGGREGATED)
                .processInspectionReviewId(REVIEW_ID).build();
        record.setTenantId(TENANT_ID);
        record.setRawPayload("{\"scrapQuantity\":0}");
        MesProcessPoolSubmissionReviewDO review = MesProcessPoolSubmissionReviewDO.builder()
                .id(REVIEW_ID).eventId(EVENT_ID).leaderUserId(12001L).leaderType("PQC")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED).reviewedAt(REVIEWED_AT)
                .reviewSignatureId(1102L).reviewSignatureUserId(12001L)
                .reviewSignatureSnapshotJson("pqc-review-signature-evidence").build();
        review.setTenantId(TENANT_ID);
        MesQaInspectionRegulationDO regulation = MesQaInspectionRegulationDO.builder()
                .id(REGULATION_ID).dccProjectCodeId(705L)
                .productId(PRODUCT_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                .routeProcessId(null).processId(null)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)
                .lifecycleStatus("PUBLISHED").currentVersionId(REGULATION_VERSION_ID).build();
        regulation.setTenantId(TENANT_ID);
        MesQaInspectionRegulationVersionDO version = MesQaInspectionRegulationVersionDO.builder()
                .id(REGULATION_VERSION_ID).regulationId(REGULATION_ID).versionNo("V1")
                .lifecycleStatus("PUBLISHED").publishedAt(LocalDateTime.of(2026, 8, 1, 8, 0))
                .snapshotJson("qa-version-snapshot").build();
        version.setTenantId(TENANT_ID);
        MesQaInspectionRegulationItemDO item = MesQaInspectionRegulationItemDO.builder()
                .id(703L).regulationVersionId(REGULATION_VERSION_ID).inspectionType("FIRST")
                .qaProcessId(8001L).itemCode("PRESSURE").itemName("压力").inspectionMethod("压力表测量")
                .standardText("10.0-11.0 MPa").standardLowerLimit(new BigDecimal("10.0"))
                .standardUpperLimit(new BigDecimal("11.0")).standardUnit("MPa").standardPrecision(1)
                .equipmentRequired(true).resultType("NUMERIC").build();
        item.setTenantId(TENANT_ID);
        DccProjectCodeDO dccProject = DccProjectCodeDO.builder().id(705L).productMasterId(11L)
                .projectCode("ID").projectName("球囊扩张压力泵").status("ENABLE").build();
        dccProject.setTenantId(TENANT_ID);
        return new MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource()
                .setTask(task).setAggregateDetails(List.of(detail)).setEvent(event).setPqcRecord(record)
                .setInspectedAt(INSPECTED_AT)
                .setReview(review).setRegulation(regulation).setRegulationVersion(version)
                .setRegulationItems(List.of(item))
                .setDccProject(dccProject).setRouteProjectCode("ID")
                .setQaDccProvenance(
                        new MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort.Resolution()
                                .setDccProjectCodeId(dccProject.getId()).setRegulationId(regulation.getId())
                                .setRegulationVersionId(version.getId())
                                .setProvenanceType("DCC_QA_PROJECT_RELATION")
                                .setProvenanceId("relation-" + version.getId())
                                .setProvenanceSnapshotHash("provenance-hash-" + version.getId()));
    }

    private static MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource commonQaSource() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        MesPqcInspectionTaskDO task = source.getTask()
                .setId(COMMON_TASK_ID)
                .setRegulationVersionId(COMMON_REGULATION_VERSION_ID);
        MesPqcProcessInspectionAggregateDetailDO detail = source.getAggregateDetails().get(0)
                .setId(COMMON_AGGREGATE_ID)
                .setSourcePqcRecordId(COMMON_PQC_RECORD_ID)
                .setEventId(COMMON_EVENT_ID)
                .setReviewId(COMMON_REVIEW_ID)
                .setPqcTaskId(COMMON_TASK_ID)
                .setRegulationVersionId(COMMON_REGULATION_VERSION_ID);
        source.getEvent()
                .setId(COMMON_EVENT_ID)
                .setFeedbackSourceId(COMMON_TASK_ID);
        source.getPqcRecord()
                .setId(COMMON_PQC_RECORD_ID)
                .setEventId(COMMON_EVENT_ID)
                .setProcessInspectionReviewId(COMMON_REVIEW_ID);
        source.getReview()
                .setId(COMMON_REVIEW_ID)
                .setEventId(COMMON_EVENT_ID);
        MesQaInspectionRegulationDO regulation = MesQaInspectionRegulationDO.builder()
                .id(COMMON_REGULATION_ID).productId(PRODUCT_ID)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                .regulationCode("COMMON-QA").regulationName("通用过程检验规程")
                .lifecycleStatus("PUBLISHED").currentVersionId(COMMON_REGULATION_VERSION_ID).build();
        regulation.setTenantId(TENANT_ID);
        MesQaInspectionRegulationVersionDO version = MesQaInspectionRegulationVersionDO.builder()
                .id(COMMON_REGULATION_VERSION_ID).regulationId(COMMON_REGULATION_ID).versionNo("C1")
                .lifecycleStatus("PUBLISHED").publishedAt(LocalDateTime.of(2026, 8, 1, 9, 0))
                .snapshotJson("common-qa-version-snapshot").build();
        version.setTenantId(TENANT_ID);
        MesQaInspectionRegulationItemDO item = source.getRegulationItems().get(0)
                .setId(1703L)
                .setRegulationVersionId(COMMON_REGULATION_VERSION_ID);
        source.setTask(task)
                .setAggregateDetails(List.of(detail))
                .setRegulation(regulation)
                .setRegulationVersion(version)
                .setRegulationItems(List.of(item))
                .setQaDccProvenance(new MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort.Resolution()
                        .setDccProjectCodeId(source.getDccProject().getId())
                        .setRegulationId(regulation.getId())
                        .setRegulationVersionId(version.getId())
                        .setProvenanceType("COMMON_QA_REGULATION_VERSION")
                        .setProvenanceId("common-" + version.getId())
                        .setProvenanceSnapshotHash("common-provenance-hash-" + version.getId()));
        return source;
    }

    private static MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource secondInspectionSource() {
        MesTeamLeaderActiveOrderReleaseProcessInspectionReader.InspectionSource source = source();
        source.getTask()
                .setId(COMMON_TASK_ID)
                .setQaItemCode("").setInspectionItemPlanJson("{\"FLOW\":1}");
        MesPqcProcessInspectionAggregateDetailDO detail = source.getAggregateDetails().get(0)
                .setId(COMMON_AGGREGATE_ID)
                .setSourcePqcRecordId(COMMON_PQC_RECORD_ID)
                .setSourcePieceDetailId(1606L)
                .setEventId(COMMON_EVENT_ID)
                .setReviewId(COMMON_REVIEW_ID)
                .setPqcTaskId(COMMON_TASK_ID)
                .setItemCode("FLOW")
                .setItemName("流量")
                .setItemResult("10.7")
                .setMeasuredValue("10.7");
        source.setAggregateDetails(List.of(detail));
        source.getEvent()
                .setId(COMMON_EVENT_ID)
                .setFeedbackSourceId(COMMON_TASK_ID)
                .setSignatureId(2101L);
        source.getPqcRecord()
                .setId(COMMON_PQC_RECORD_ID)
                .setEventId(COMMON_EVENT_ID)
                .setProcessInspectionReviewId(COMMON_REVIEW_ID)
                .setSignatureId(2101L);
        source.getReview()
                .setId(COMMON_REVIEW_ID)
                .setEventId(COMMON_EVENT_ID)
                .setReviewSignatureId(2102L);
        return source;
    }

    private static MesQaInspectionRegulationItemDO qaItem(long id, String itemCode, String itemName) {
        MesQaInspectionRegulationItemDO item = MesQaInspectionRegulationItemDO.builder()
                .id(id).regulationVersionId(REGULATION_VERSION_ID).inspectionType("FIRST")
                .qaProcessId(8001L).itemCode(itemCode).itemName(itemName).inspectionMethod("压力表测量")
                .standardText("10.0-11.0 MPa").standardLowerLimit(new BigDecimal("10.0"))
                .standardUpperLimit(new BigDecimal("11.0")).standardUnit("MPa").standardPrecision(1)
                .equipmentRequired(true).resultType("NUMERIC").build();
        item.setTenantId(TENANT_ID);
        return item;
    }

    private static MesProRouteFlowProcessBatchRecordDO binding() {
        return MesProRouteFlowProcessBatchRecordDO.builder()
                .id(BINDING_ID).routeId(ROUTE_ID).routeProcessId(ROUTE_PROCESS_ID).useType("BATCH")
                .batchRecordReportId(REPORT_ID).batchRecordDefinitionId(802L).batchRecordVersionId(803L)
                .formSlotType("PROCESS_INSPECTION").recordCategory("INTERNAL_RECORD")
                .validationProfile("INTERNAL_TRACE").ownerRoleKey("QUALITY")
                .recordCategorySnapshotHash("binding-snapshot").slotConfigSnapshotHash("slot-snapshot")
                .build();
    }

    private static MesProRouteFlowProcessBatchRecordDO dynamicFormBinding(Long templateId, String bindingKey) {
        return MesProRouteFlowProcessBatchRecordDO.builder()
                .id(BINDING_ID).routeId(ROUTE_ID).routeProcessId(ROUTE_PROCESS_ID).useType("BATCH")
                .formSlotType("PROCESS_INSPECTION").formBindingKey(bindingKey).formTemplateId(templateId)
                .formTemplateNameSnapshot("过程检验记录表单")
                .lastPublishedTemplateVersionId(2801L).lastPublishedTemplateVersionNo("V1")
                .recordCategory("INTERNAL_RECORD").validationProfile("INTERNAL_TRACE").ownerRoleKey("QUALITY")
                .recordCategorySnapshotHash("binding-snapshot").slotConfigSnapshotHash("slot-snapshot")
                .build();
    }

    private static List<MesProBatchRecordCellLinkRuleDO> rules() {
        LinkedHashMap<String, String> fields = new LinkedHashMap<>();
        fields.put("itemCode", "STRING");
        fields.put("itemName", "STRING");
        fields.put("inspectionMethod", "STRING");
        fields.put("standardText", "STRING");
        fields.put("standardLowerLimit", "NUMBER");
        fields.put("standardUpperLimit", "NUMBER");
        fields.put("standardUnit", "STRING");
        fields.put("standardPrecision", "NUMBER");
        fields.put("resultType", "STRING");
        fields.put("measuredValue", "NUMBER");
        fields.put("judgement", "STRING");
        fields.put("selectedEquipmentId", "NUMBER");
        fields.put("selectedEquipmentNumber", "STRING");
        fields.put("inspectorUserId", "NUMBER");
        fields.put("inspectedAt", "DATETIME");
        fields.put("reviewerUserId", "NUMBER");
        fields.put("reviewedAt", "DATETIME");
        fields.put("dccProjectId", "NUMBER");
        fields.put("dccProjectCode", "STRING");
        fields.put("dccProjectName", "STRING");
        List<MesProBatchRecordCellLinkRuleDO> result = new ArrayList<>();
        int index = 0;
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            String fieldCode = entry.getKey();
            boolean header = fieldCode.startsWith("inspector") || fieldCode.startsWith("reviewer")
                    || fieldCode.startsWith("dccProject")
                    || fieldCode.endsWith("At");
            result.add(rule(2000L + index, fieldCode,
                    header ? headerKey(fieldCode) : itemKey(fieldCode), entry.getValue(), index, 1));
            index += 1;
        }
        return result;
    }

    private static List<MesProBatchRecordCellLinkRuleDO> dynamicRules() {
        List<MesProBatchRecordCellLinkRuleDO> result = new ArrayList<>();
        for (int index = 0; index < PROCESS_INSPECTION_SUMMARY_FIELDS.size(); index++) {
            String fieldCode = PROCESS_INSPECTION_SUMMARY_FIELDS.get(index);
            MesProBatchRecordCellLinkRuleDO rule = rule(3000L + index, fieldCode,
                    summaryKey(fieldCode), "STRING", 3 + index / 2, index % 2 == 0 ? 1 : 3);
            rule.setScopeType("FORM_TEMPLATE_VERSION");
            rule.setScopeId(2801L);
            rule.setBatchRecordDefinitionId(null);
            rule.setBatchRecordVersionId(null);
            rule.setTargetReportId("FORMTPL:2801");
            rule.setTargetCellKey(rule.getTargetRowIndex() + ":" + rule.getTargetColumnIndex());
            result.add(rule);
        }
        return result;
    }

    private static MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.TargetResolution dynamicTarget(
            List<MesProBatchRecordCellLinkRuleDO> rules) {
        LinkedHashMap<Long, String> fields = new LinkedHashMap<>();
        rules.forEach(rule -> fields.put(rule.getId(), "field" + rule.getId()));
        return new MesTeamLeaderActiveOrderReleaseProcessInspectionDynamicFormPort.TargetResolution()
                .setTemplateVersionId(2801L)
                .setTemplateSnapshotHash("published-template-snapshot")
                .setTemplateDccProjectCode("ID")
                .setTargetFieldCodes(fields);
    }

    private static MesProBatchRecordCellLinkRuleDO productionWorkOrderBatchCodeRule(
            long id, long scopeId, String targetReportId, int row, int column) {
        MesProBatchRecordCellLinkRuleDO rule = new MesProBatchRecordCellLinkRuleDO();
        rule.setId(id);
        rule.setScopeType("FORM_TEMPLATE_VERSION");
        rule.setScopeId(scopeId);
        rule.setSourceType("PRODUCTION_WORK_ORDER");
        rule.setSourceReportId("PRODUCTION_WORK_ORDER");
        rule.setSourceCellKey("batchCode");
        rule.setSourceFieldCode("batchCode");
        rule.setSourceValueType("STRING");
        rule.setTargetReportId(targetReportId);
        rule.setTargetRowIndex(row);
        rule.setTargetColumnIndex(column);
        rule.setTargetCellKey(row + ":" + column);
        rule.setTargetValueType("STRING");
        rule.setTemplateSnapshotHash("work-order-template-snapshot");
        rule.setRuleVersion(2L);
        rule.setEnabled(true);
        return rule;
    }

    private static MesProBatchRecordCellLinkRuleDO rule(long id, String fieldCode, String sourceCellKey,
                                                        String valueType, int row, int column) {
        MesProBatchRecordCellLinkRuleDO rule = new MesProBatchRecordCellLinkRuleDO();
        rule.setId(id);
        rule.setScopeType("ROUTE_VERSION");
        rule.setScopeId(803L);
        rule.setRouteId(ROUTE_ID);
        rule.setBatchRecordDefinitionId(802L);
        rule.setBatchRecordVersionId(803L);
        rule.setSourceType("PQC_AGGREGATE_DETAIL");
        rule.setSourceCellKey(sourceCellKey);
        rule.setSourceFieldCode(sourceCellKey.startsWith("QA_PROCESS:")
                ? sourceCellKey.substring(sourceCellKey.indexOf('|') + 1) : fieldCode);
        rule.setSourceValueType(valueType);
        rule.setTargetReportId(REPORT_ID);
        rule.setTargetRowIndex(row);
        rule.setTargetColumnIndex(column);
        rule.setTargetCellKey(row + ":" + column);
        rule.setTargetValueType(valueType);
        rule.setTemplateSnapshotHash("target-template-snapshot");
        rule.setRuleVersion(1L);
        rule.setEnabled(true);
        return rule;
    }

    private static MesProEdhrBatchExecutionTaskDO batchTask() {
        return MesProEdhrBatchExecutionTaskDO.builder()
                .id(BATCH_TASK_ID).batchExecutionId(BATCH_EXECUTION_ID).nodeType("ROUTE_FORM")
                .routeProcessId(ROUTE_PROCESS_ID).processId(PROCESS_ID).batchRecordReportId(REPORT_ID)
                .batchRecordDefinitionId(802L).batchRecordVersionId(803L).formSlotType("PROCESS_INSPECTION")
                .recordCategory("INTERNAL_RECORD").validationProfile("INTERNAL_TRACE")
                .ownerRoleKey("QUALITY").routeBindingId(BINDING_ID).routeBindingSnapshotHash("binding-snapshot")
                .slotConfigSnapshotHash("slot-snapshot").build();
    }

    private static MesProEdhrBatchExecutionTaskDO dynamicBatchTask() {
        return MesProEdhrBatchExecutionTaskDO.builder()
                .id(BATCH_TASK_ID).batchExecutionId(BATCH_EXECUTION_ID).nodeType("ROUTE_FORM")
                .routeProcessId(ROUTE_PROCESS_ID).processId(PROCESS_ID).formSlotType("PROCESS_INSPECTION")
                .formBindingKey("PI_" + ROUTE_PROCESS_ID).formTemplateId(28L)
                .formTemplateVersionId(2801L).formTemplateVersionNo("V1").formCenterInstanceId(9801L)
                .recordCategory("INTERNAL_RECORD").validationProfile("INTERNAL_TRACE")
                .ownerRoleKey("QUALITY").routeBindingId(BINDING_ID).routeBindingSnapshotHash("binding-snapshot")
                .slotConfigSnapshotHash("slot-snapshot").build();
    }

    private static MesProBatchRecordExecutionDO execution() {
        List<Map<String, Object>> fields = new ArrayList<>();
        List<Map<String, Object>> cells = new ArrayList<>();
        int index = 0;
        for (MesProBatchRecordCellLinkRuleDO rule : rules()) {
            fields.add(Map.of("fieldPath", "cells[" + index + "]", "fieldKey", "field-" + index,
                    "rowIndex", rule.getTargetRowIndex(), "columnIndex", rule.getTargetColumnIndex(),
                    "valueType", rule.getTargetValueType(), "required", true, "label", rule.getSourceFieldCode()));
            cells.add(Map.of("rowIndex", rule.getTargetRowIndex(), "columnIndex", rule.getTargetColumnIndex(),
                    "value", "", "valueDisplay", ""));
            index += 1;
        }
        return MesProBatchRecordExecutionDO.builder()
                .id(EXECUTION_ID).workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeProcessId(ROUTE_PROCESS_ID)
                .taskId(BATCH_TASK_ID).batchExecutionId(BATCH_EXECUTION_ID).batchRecordReportId(REPORT_ID)
                .batchRecordDefinitionId(802L).batchRecordVersionId(803L).formSlotType("PROCESS_INSPECTION")
                .recordCategory("INTERNAL_RECORD").validationProfile("INTERNAL_TRACE")
                .routeBindingId(BINDING_ID).routeBindingSnapshotHash("binding-snapshot")
                .slotConfigSnapshotHash("slot-snapshot").batchCode("BATCH-001").status(0)
                .executionSnapshotJson(JsonUtils.toJsonString(Map.of("fields", fields)))
                .cellValuesJson(JsonUtils.toJsonString(cells)).cellValuesHash("base-cell-hash")
                .fieldAuditRevision(0L).fieldAuditHeadHash("base-audit-head").build();
    }

    private static List<String> blockerTypes(MesTeamLeaderActiveOrderReleaseProcessInspectionPlan plan) {
        return plan.getBlockers().stream().map(MesTeamLeaderActiveOrderReleaseBlocker::getBlockerType).toList();
    }

    private static String itemKey(String fieldCode) {
        return "QA_PROCESS:8001|FIRST|PRESSURE|1|" + fieldCode;
    }

    private static String headerKey(String fieldCode) {
        if (fieldCode.startsWith("dccProject")) {
            return "QA_PROCESS:8001|FIRST|DCC|" + fieldCode;
        }
        return "QA_PROCESS:8001|FIRST|" + fieldCode;
    }

    private static String summaryKey(String fieldCode) {
        return "SUMMARY|" + fieldCode;
    }
}
