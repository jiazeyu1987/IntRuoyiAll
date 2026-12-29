package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamProcessDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDeviceParameterRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamProcessDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreateEventReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreatePqcInspectionReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolEventService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialBatchQueryService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialCreateCommand;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderActiveOrderSimulationServiceTest {

    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock
    private MesProRouteVersionMapper routeVersionMapper;
    @Mock
    private MesProcessPoolReportAllocationMapper reportAllocationMapper;
    @Mock
    private MesProcessPoolSubmissionReviewMapper submissionReviewMapper;
    @Mock
    private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Mock
    private MesQaInspectionRegulationItemMapper inspectionRegulationItemMapper;
    @Mock
    private MesQaInspectionRegulationVersionMapper inspectionRegulationVersionMapper;
    @Mock
    private MesQaInspectionRegulationMapper inspectionRegulationMapper;
    @Mock
    private MesPqcItemEquipmentConfigService pqcItemEquipmentConfigService;
    @Mock
    private MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    @Mock
    private MesProFeedbackMapper feedbackMapper;
    @Mock
    private MesMdItemMapper itemMapper;
    @Mock
    private MesProFeedbackMaterialBatchQueryService materialBatchQueryService;
    @Mock
    private MesProcessPoolTeamProcessDeviceMapper processDeviceMapper;
    @Mock
    private MesProcessPoolTeamDeviceMapper deviceMapper;
    @Mock
    private MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper;
    @Mock
    private MesProRouteProcessMapper routeProcessMapper;
    @Mock
    private MesProFeedbackMaterialService feedbackMaterialService;
    @Mock
    private MesProcessPoolEventService processPoolEventService;
    @Mock
    private MesProProcessPoolEventMapper processPoolEventMapper;
    @Mock
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Mock
    private MesReportAllocationCommandService reportAllocationCommandService;
    @Mock
    private MesPqcProcessInspectionAggregationService pqcProcessInspectionAggregationService;
    @Mock
    private MesTeamLeaderOrderProcessCompletionService orderProcessCompletionService;
    @Mock
    private MesProBatchRecordExecutionSignatureService signatureService;

    private MesTeamLeaderActiveOrderSimulationService service;
    @Mock
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;

    @BeforeEach
    void setUp() {
        service = new MesTeamLeaderActiveOrderSimulationService(activeOrderMapper, processSnapshotMapper,
                routeVersionMapper, reportAllocationMapper, submissionReviewMapper, pqcInspectionTaskMapper,
                inspectionRegulationItemMapper, inspectionRegulationVersionMapper, inspectionRegulationMapper,
                pqcItemEquipmentConfigService, pqcPieceDetailMapper,
                feedbackMapper, itemMapper, materialBatchQueryService, processDeviceMapper, deviceMapper,
                parameterRuleMapper,
                routeProcessMapper,
                feedbackMaterialService, processPoolEventService,
                processPoolEventMapper, pqcRecordMapper,
                reportAllocationCommandService, pqcProcessInspectionAggregationService,
                orderProcessCompletionService, signatureService, pqcCoverageService);
    }

    @Test
    void inspectionProgressRequiresCompleteInitialTasksAndIgnoresCancelledTasks() {
        var order = activeOrder();
        var confirmed = pqcTask("CONFIRMED").setActualInspectionQuantity(1);
        var cancelled = pqcTask("CANCELLED").setId(8302L);
        when(pqcCoverageService.missingExpectedPqcTaskIdentities(order, List.of(confirmed)))
                .thenReturn(List.of("PATROL"), List.of());
        BigDecimal incomplete = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "calculateInspectionProgressPercent", order, java.util.Set.of(), List.of(confirmed, cancelled));
        assertEquals(0, new BigDecimal("50").compareTo(incomplete));
        BigDecimal complete = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "calculateInspectionProgressPercent", order, java.util.Set.of(), List.of(confirmed, cancelled));
        assertEquals(0, new BigDecimal("100").compareTo(complete));
    }

    @Test
    void simulationRejectsItemCodeOutsideFrozenPlanBeforeWriting() {
        var order = activeOrder();
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L).routeId(922119L).build());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(processSnapshot(5001L, 6001L)));
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(pqcTask("PENDING").setQaItemCode("FIRST-002")));
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.simulateActiveOrderCompletion(3001L, 8101L));
        assertTrue(error.getMessage().contains("PQC 任务身份不完整"), error.getMessage());
        verify(feedbackMapper, never()).insert(any(MesProFeedbackDO.class));
        verify(pqcPieceDetailMapper, never()).insertBatch(any(List.class));
    }

    @Test
    void simulationRejectsIncompleteInitialTasksBeforeAnyBusinessWrites() {
        var order = activeOrder();
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L).routeId(922119L)
                .routeSnapshotJson("{\"routeId\":922119,\"configSnapshots\":{\"flowGraph\":{\"nodes\":[{\"routeProcessId\":5001,\"processId\":6001}]}}}").build());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(processSnapshot(5001L, 6001L)));
        var task = pqcTask("PENDING");
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(task));
        when(pqcCoverageService.missingExpectedPqcTaskIdentities(order, List.of(task)))
                .thenReturn(List.of("PATROL"));
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.simulateActiveOrderCompletion(3001L, 8101L));
        assertTrue(error.getMessage().contains("加入时生成的首次 PQC 任务不完整"));
        assertTrue(!error.getMessage().contains("创建巡检轮次"));
        verify(feedbackMapper, never()).insert(any(MesProFeedbackDO.class));
        verify(pqcPieceDetailMapper, never()).insertBatch(any(List.class));
        verify(signatureService, never()).recordStage1SimulationSignature(any(), any(), any(), any(), any());
    }

    @Test
    void numericSimulationParameterTextShouldUseGeneratedValueInsteadOfStandardRange() {
        MesProcessPoolDeviceParameterRuleDO rule = MesProcessPoolDeviceParameterRuleDO.builder()
                .parameterCode("WASH_TEMPERATURE")
                .parameterName("清洗温度")
                .unit("℃")
                .valueType(MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_INTEGER)
                .lowerLimit(new BigDecimal("20"))
                .upperLimit(new BigDecimal("30"))
                .standardText("20℃ ~ 30℃")
                .decimalScale(0)
                .enabled(Boolean.TRUE)
                .build();

        BigDecimal value = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "resolveSimulationParameterValue", rule);
        String textValue = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "resolveSimulationParameterText", rule, value);

        assertEquals(0, new BigDecimal("25").compareTo(value));
        assertEquals("25", textValue);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void submittedInitialTaskReusesExistingApprovedReview(boolean stage1) {
        var order = activeOrder().setSimulated(stage1);
        var task = pqcTask("SUBMITTED").setActualInspectionQuantity(1).setSubmittedEventId(8001L)
                .setSimulated(false).setSimulationRunId("original-run");
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L).routeId(922119L).build());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(processSnapshot(5001L, 6001L)));
        when(reportAllocationMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(List.of(allocation(7001L, 5001L, 6001L)));
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(task));
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(8101L))
                .thenReturn(List.of(pqcTask("CONFIRMED").setActualInspectionQuantity(1).setSubmittedEventId(8001L)));
        when(submissionReviewMapper.selectLatestByEventIdForUpdate(8001L))
                .thenReturn(MesProcessPoolSubmissionReviewDO.builder().id(9001L)
                        .leaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC)
                        .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                        .reviewSignatureId(10001L).build());
        if (stage1) {
            when(pqcInspectionTaskMapper.updateConfirmedIfSubmitted(8301L, "SUBMITTED", "CONFIRMED"))
                    .thenReturn(1);
        }

        var result = service.simulateActiveOrderCompletion(3001L, 8101L,
                stage1 ? "STAGE1" : null, stage1 ? "new-run" : null);

        assertEquals(0, result.getProductionSubmitCount());
        assertEquals(0, result.getPqcSubmitCount());
        assertEquals(1, result.getPqcReviewCount());
        assertEquals(new BigDecimal("100.000000"), result.getInspectionProgressPercent());
        assertEquals("original-run", task.getSimulationRunId());
        verify(submissionReviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        org.mockito.Mockito.verifyNoInteractions(processPoolEventMapper, pqcRecordMapper, pqcPieceDetailMapper,
                processPoolEventService, signatureService);
        if (!stage1) {
            verify(pqcProcessInspectionAggregationService).aggregateApprovedPqcSubmission(8001L, 9001L);
        } else {
            org.mockito.Mockito.verifyNoInteractions(pqcProcessInspectionAggregationService);
        }
        verify(pqcInspectionTaskMapper, never()).selectListByActiveOrderIdForUpdate(any());
        verify(pqcInspectionTaskMapper, never()).selectListByActiveOrderId(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void initialConfirmedTaskRetainsNormalizationAndRejectsMissingPieceEvidence(boolean missingPieces) {
        var order = activeOrder().setSimulated(true);
        var task = pqcTask("CONFIRMED").setActualInspectionQuantity(1).setSubmittedEventId(8001L);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L).routeId(922119L).build());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(processSnapshot(5001L, 6001L)));
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(task));
        when(reportAllocationMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(List.of(allocation(7001L, 5001L, 6001L)));
        var event = MesProProcessPoolEventDO.builder().id(8001L).feedbackSourceId(8301L)
                .feedbackSourceType("MES_PQC_INSPECTION_TASK").eventType("PQC_INSPECTION")
                .simulated(true).simulationStage("STAGE1").simulationRunId("original-run")
                .rawPayload("{\"scrapQuantity\":0,\"inspectionResult\":\"SUCCESS\"}").build();
        event.setTenantId(1L);
        var record = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO.builder()
                .id(8201L).eventId(8001L).simulated(true).simulationStage("STAGE1").build();
        record.setTenantId(1L);
        when(processPoolEventMapper.selectByIdForUpdate(8001L)).thenReturn(event);
        when(pqcRecordMapper.selectByEventId(8001L)).thenReturn(record);
        var piece = MesPqcInspectionPieceDetailDO.builder().taskId(8301L).sampleNo(1).judgement("SUCCESS").build();
        piece.setTenantId(1L);
        when(pqcPieceDetailMapper.selectListByTaskId(8301L)).thenReturn(missingPieces ? List.of() : List.of(piece));

        if (missingPieces) {
            var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> service.simulateActiveOrderCompletion(3001L, 8101L, "STAGE1", "new-run"));
            assertTrue(error.getMessage().contains("pqcPieceDetails.confirmedSimulation"));
            verify(processPoolEventMapper, never()).updateById(any(MesProProcessPoolEventDO.class));
            verify(pqcRecordMapper, never()).updateById(
                    any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO.class));
        } else {
            when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(8101L)).thenReturn(List.of(task));
            when(processPoolEventMapper.updateById(any(MesProProcessPoolEventDO.class))).thenReturn(1);
            when(pqcRecordMapper.updateById(
                    any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO.class)))
                    .thenReturn(1);
            var result = service.simulateActiveOrderCompletion(3001L, 8101L, "STAGE1", "new-run");
            assertEquals(0, result.getPqcSubmitCount());
            assertEquals(0, result.getPqcReviewCount());
            var captor = ArgumentCaptor.forClass(MesProProcessPoolEventDO.class);
            verify(processPoolEventMapper).updateById(captor.capture());
            assertEquals("new-run", captor.getValue().getSimulationRunId());
            assertEquals(1, com.alibaba.fastjson.JSON.parseObject(captor.getValue().getRawPayload())
                    .getInteger("scrapQuantity"));
        }
        org.mockito.Mockito.verifyNoInteractions(submissionReviewMapper, signatureService, processPoolEventService);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void historicalTasksCannotReplaceMissingInitialTasks(boolean simulated) {
        var order = activeOrder().setSimulated(simulated);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L).routeId(922119L).build());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(processSnapshot(5001L, 6001L)));
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(pqcTask("CONFIRMED").setInspectionGroupNo(2).setActualInspectionQuantity(1)));

        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.simulateActiveOrderCompletion(3001L, 8101L));

        assertTrue(error.getMessage().contains("缺少固定 PQC 任务"));
        verify(pqcInspectionTaskMapper, never()).selectListByActiveOrderIdForUpdate(any());
        org.mockito.Mockito.verifyNoInteractions(feedbackMapper, processPoolEventService, pqcPieceDetailMapper,
                submissionReviewMapper, signatureService);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void simulatedProductionShouldPersistExplicitZeroLossForFormalQuantitySource(boolean hasOutputMaterial) {
        MesProcessPoolActiveOrderDO order = activeOrder();
        MesProcessPoolActiveOrderProcessSnapshotDO snapshot = processSnapshot(5001L, 6001L);
        snapshot.setProductionConfigSnapshotJson("{\"routeProcessId\":5001,\"processId\":6001,"
                + "\"inputMaterialIds\":[],\"outputMaterialIds\":" + (hasOutputMaterial ? "[1002]" : "[]")
                + ",\"outputMaterialQuantityFactors\":" + (hasOutputMaterial ? "{\"1002\":1}" : "{}") + "}");
        MesProRouteVersionDO version = MesProRouteVersionDO.builder()
                .id(448L).routeId(922119L)
                .routeSnapshotJson("{\"routeId\":922119,\"configSnapshots\":{\"batchUseConfigs\":["
                        + "{\"routeProcessId\":5001,\"inputMaterialIds\":[],\"outputMaterialIds\":"
                        + (hasOutputMaterial ? "[1002]" : "[]") + ",\"outputMaterialQuantityFactors\":" + (hasOutputMaterial ? "{\"1002\":1}" : "{}") + "}]}}")
                .build();
        when(processDeviceMapper.selectList(any())).thenReturn(List.of());
        when(routeProcessMapper.selectByIdIgnoreDeleted(5001L)).thenReturn(routeProcess(5001L, 6001L, 801L));
        if (hasOutputMaterial) {
            when(itemMapper.selectById(1002L)).thenReturn(material(1002L, "OUTPUT-001", "中间产物"));
        }
        when(feedbackMapper.insert(any(MesProFeedbackDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProFeedbackDO.class).setId(5001L);
            return 1;
        });
        when(signatureService.recordStage1SimulationSignature(any(), any(), any(), any(), any())).thenReturn(10001L);
        when(processPoolEventService.createEvent(any())).thenReturn(7001L);

        Long eventId = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "createProductionSubmitEvent", order, version, snapshot, new BigDecimal("10"),
                3001L, "STAGE1", "STAGE1-QUANTITY-SOURCE");

        assertEquals(7001L, eventId);
        ArgumentCaptor<MesProcessPoolCreateEventReqDTO> eventCaptor = ArgumentCaptor.forClass(MesProcessPoolCreateEventReqDTO.class);
        verify(processPoolEventService).createEvent(eventCaptor.capture());
        com.fasterxml.jackson.databind.JsonNode payload = cn.iocoder.yudao.framework.common.util.json.JsonUtils
                .parseTree(eventCaptor.getValue().getRawPayload());
        var source = payload.required("activeOrderProcess");
        assertEquals(order.getId().longValue(), source.required("activeOrderId").longValue());
        assertEquals(snapshot.getId().longValue(), source.required("activeOrderProcessSnapshotId").longValue());
        assertEquals(snapshot.getRouteProcessId().longValue(), source.required("routeProcessId").longValue());
        assertEquals(snapshot.getProcessId().longValue(), source.required("processId").longValue());
        assertFalse(payload.required("hasActualLoss").booleanValue());
        assertTrue(payload.required("zeroLossConfirmed").booleanValue());
        assertEquals("NO_LOSS", payload.required("lossDecision").textValue());
        assertTrue(payload.has("lossQuantity"), "Formal completion requires an explicit top-level loss source");
        assertTrue(payload.get("lossQuantity").isNumber());
        assertEquals(0, BigDecimal.ZERO.compareTo(payload.get("lossQuantity").decimalValue()));
        assertEquals(0, new BigDecimal("10").compareTo(payload.get("outputQuantity").decimalValue()));
        assertEquals(hasOutputMaterial ? 1 : 0, payload.path("materialDetails").size());
        ArgumentCaptor<MesProFeedbackDO> feedbackCaptor = ArgumentCaptor.forClass(MesProFeedbackDO.class);
        verify(feedbackMapper).insert(feedbackCaptor.capture());
        assertEquals(0, BigDecimal.ZERO.compareTo(feedbackCaptor.getValue().getUnqualifiedQuantity()));
        assertEquals(0, new BigDecimal("10").compareTo(feedbackCaptor.getValue().getQualifiedQuantity()));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void simulateCompletionShouldSubmitOnlyInitialPqcTasks(boolean stage1) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder().setSimulated(stage1);
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = List.of(
                processSnapshot(5001L, 6001L),
                processSnapshot(5002L, 6002L));
        snapshots.get(0).setProductionConfigSnapshotJson("{\"routeProcessId\":5001,\"processId\":6001,\"inputMaterialIds\":[1001],\"outputMaterialIds\":[1002],\"outputMaterialQuantityFactors\":{\"1002\":1}}");
        snapshots.get(1).setProductionConfigSnapshotJson("{\"routeProcessId\":5002,\"processId\":6002,\"inputMaterialIds\":[1002],\"outputMaterialIds\":[1003],\"outputMaterialQuantityFactors\":{\"1003\":1}}");
        MesPqcInspectionTaskDO pendingPqcTask = pqcTask(MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                .setQaItemCode("FIRST-001");
        MesPqcInspectionTaskDO secondProcessPqcTask = pqcTask(MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                .setId(8302L)
                .setQaProcessId(19903L);
        MesPqcInspectionTaskDO confirmedPqcTask = pqcTask(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                .setActualInspectionQuantity(1)
                .setSubmittedEventId(8001L);
        MesPqcInspectionTaskDO secondConfirmedPqcTask = pqcTask(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                .setId(8302L)
                .setQaProcessId(19903L)
                .setActualInspectionQuantity(1)
                .setSubmittedEventId(8002L);
        List<MesProcessPoolReportAllocationDO> completedAllocations = List.of(
                allocation(7001L, 5001L, 6001L),
                allocation(7002L, 5002L, 6002L));
        AtomicLong reviewId = new AtomicLong(9000L);
        AtomicLong feedbackId = new AtomicLong(5000L);

        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .versionNo("V1")
                .routeSnapshotJson("{\"routeId\":922119,\"configSnapshots\":{"
                        + "\"flowGraph\":{\"nodes\":[{\"routeProcessId\":5001,\"processId\":6001},"
                        + "{\"routeProcessId\":5002,\"processId\":6002}]},\"batchUseConfigs\":["
                        + "{\"routeProcessId\":5001,\"inputMaterialIds\":[1001],\"outputMaterialIds\":[1002],\"outputMaterialQuantityFactors\":{\"1002\":1}},"
                        + "{\"routeProcessId\":5002,\"inputMaterialIds\":[1002],\"outputMaterialIds\":[1003],\"outputMaterialQuantityFactors\":{\"1003\":1}}]}}")
                .build());
        when(itemMapper.selectById(1001L)).thenReturn(material(1001L, "INPUT-001", "输入物料"));
        when(itemMapper.selectById(1002L)).thenReturn(material(1002L, "OUTPUT-001", "中间产物"));
        when(itemMapper.selectById(1003L)).thenReturn(material(1003L, "OUTPUT-002", "输出物料"));
        if (!stage1) {
        when(materialBatchQueryService.listBatchCodes(9001L, "INPUT-001")).thenReturn(List.of("IN-LOT-001"));
        when(materialBatchQueryService.listBatchCodes(9001L, "OUTPUT-001")).thenReturn(List.of("IN-LOT-002"));
        }
        when(processDeviceMapper.selectList(any())).thenReturn(List.of(
                processDevice(12L, 702L), processDevice(11L, 701L)));
        when(deviceMapper.selectById(701L)).thenReturn(device(701L, "DEVICE-001", "第一台设备"));
        when(routeProcessMapper.selectByIdIgnoreDeleted(5001L)).thenReturn(routeProcess(5001L, 6001L, 801L));
        when(routeProcessMapper.selectByIdIgnoreDeleted(5002L)).thenReturn(routeProcess(5002L, 6002L, 802L));
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(snapshots);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(pendingPqcTask, secondProcessPqcTask));
        // 历史日期、追加组、追加轮混合存在；真实入口不能读取或校验这些任务。
        List<MesPqcInspectionTaskDO> allTasks = List.of(pendingPqcTask, secondProcessPqcTask,
                pqcTask("PENDING").setId(8391L).setBusinessDate(LocalDate.of(2026, 8, 21)).setQaProcessId(null),
                pqcTask("SUBMITTED").setId(8392L).setInspectionGroupNo(2).setQaProcessId(null),
                pqcTask("CONFIRMED").setId(8393L).setRoundNo(2).setQaProcessId(null));
        org.mockito.Mockito.lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(allTasks);
        org.mockito.Mockito.lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderId(8101L))
                .thenReturn(allTasks);
        when(reportAllocationMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(List.of(), completedAllocations, completedAllocations);
        when(feedbackMapper.insert(any(MesProFeedbackDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProFeedbackDO.class).setId(feedbackId.incrementAndGet());
            return 1;
        });
        when(signatureService.recordStage1SimulationSignature(any(), any(), any(), any(), any()))
                .thenReturn(10001L, 10002L, 10003L, 10004L, 10005L, 10006L, 10007L, 10008L);
        when(processPoolEventService.createEvent(any())).thenReturn(7001L, 7002L);
        when(reportAllocationMapper.selectListByEventIdForUpdate(7001L))
                .thenReturn(List.of(allocation(7001L, 5001L, 6001L)));
        when(reportAllocationMapper.selectListByEventIdForUpdate(7002L))
                .thenReturn(List.of(allocation(7002L, 5002L, 6002L)));
        when(reportAllocationMapper.updateById(any(MesProcessPoolReportAllocationDO.class))).thenReturn(1);
        when(submissionReviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(reviewId.incrementAndGet());
            return 1;
        });
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(inspectionItem(),
                inspectionItem().setId(990203L).setItemCode("FIRST-002"),
                inspectionItem().setId(990202L).setQaProcessId(19903L)));
        givenQaVersionDcc(9902L, 8802L, 6601L);
        when(pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                6601L, 9902L, List.of("FIRST-001"))).thenReturn(Map.of("FIRST-001", List.of(
                new MesPqcItemEquipmentOption("FIRST-001", 1702L, "PQC-DEVICE-002",
                        "第二台PQC设备", "PQC-NO-002", false, 2),
                new MesPqcItemEquipmentOption("FIRST-001", 1701L, "PQC-DEVICE-001",
                        "第一台PQC设备", "PQC-NO-001", true, 1))));
        when(pqcPieceDetailMapper.selectListByTaskId(8301L)).thenReturn(List.of());
        when(pqcPieceDetailMapper.selectListByTaskId(8302L)).thenReturn(List.of());
        when(pqcPieceDetailMapper.insertBatch(any(List.class))).thenReturn(Boolean.TRUE);
        when(pqcInspectionTaskMapper.updateSubmittedIfPending(8301L, 1, cn.hutool.crypto.digest.DigestUtil.sha256Hex("SIMULATED:8301:1:scrapQuantity:1:inspectionResult:SUCCESS"),
                MesPqcInspectionTaskDO.TASK_STATUS_PENDING, MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED))
                .thenReturn(1);
        when(pqcInspectionTaskMapper.updateSubmittedIfPending(8302L, 1, cn.hutool.crypto.digest.DigestUtil.sha256Hex("SIMULATED:8302:1:scrapQuantity:1:inspectionResult:SUCCESS"),
                MesPqcInspectionTaskDO.TASK_STATUS_PENDING, MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED))
                .thenReturn(1);
        when(processPoolEventService.createPqcInspectionEvent(any())).thenReturn(8001L, 8002L);
        when(pqcInspectionTaskMapper.updateSubmittedEventId(8301L, 8001L)).thenReturn(1);
        when(pqcInspectionTaskMapper.updateSubmittedEventId(8302L, 8002L)).thenReturn(1);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(8101L))
                .thenReturn(List.of(confirmedPqcTask, secondConfirmedPqcTask),
                        List.of(confirmedPqcTask, secondConfirmedPqcTask));

        if (stage1) {
            when(pqcInspectionTaskMapper.updateConfirmedIfSubmitted(any(), any(), any())).thenReturn(1);
        }
        MesTeamLeaderActiveOrderSimulationResult result = service.simulateActiveOrderCompletion(3001L, 8101L,
                stage1 ? "STAGE1" : null, stage1 ? "NO-PICK-P1" : null);

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(2, result.getProductionSubmitCount());
        assertEquals(2, result.getProductionReviewCount());
        assertEquals(2, result.getPqcSubmitCount());
        assertEquals(2, result.getPqcReviewCount());
        assertEquals(new BigDecimal("100.000000"), result.getProductionProgressPercent());
        assertEquals(new BigDecimal("100.000000"), result.getInspectionProgressPercent());
        verify(pqcInspectionTaskMapper, never()).selectListByActiveOrderIdForUpdate(any());
        verify(pqcInspectionTaskMapper, never()).selectListByActiveOrderId(any());
        verify(pqcInspectionTaskMapper, org.mockito.Mockito.times(2)).selectEffectiveListByActiveOrderId(8101L);
        org.mockito.Mockito.verify(reportAllocationCommandService).createInitialAllocation(
                7001L, 8101L, new BigDecimal("200.000000"));
        org.mockito.Mockito.verify(reportAllocationCommandService).createInitialAllocation(
                7002L, 8101L, new BigDecimal("200.000000"));
        org.mockito.Mockito.verify(orderProcessCompletionService, org.mockito.Mockito.times(2))
                .reconcileAffectedAllocations(any(MesProProcessPoolEventDO.class), any(Collection.class));
        ArgumentCaptor<MesProcessPoolCreateEventReqDTO> productionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolCreateEventReqDTO.class);
        org.mockito.Mockito.verify(processPoolEventService, org.mockito.Mockito.times(2))
                .createEvent(productionCaptor.capture());
        assertEquals(List.of("MES_PRO_FEEDBACK", "MES_PRO_FEEDBACK"), productionCaptor.getAllValues().stream()
                .map(MesProcessPoolCreateEventReqDTO::getFeedbackSourceType).toList());
        assertEquals(List.of(5001L, 5002L), productionCaptor.getAllValues().stream()
                .map(MesProcessPoolCreateEventReqDTO::getFeedbackSourceId).toList());
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"lossDetails\":[]")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"inputMaterialDetails\"")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"direction\":\"INPUT\"")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"direction\":\"OUTPUT\"")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"outputQuantity\":200.000000")));
        if (stage1) {
            org.mockito.Mockito.verifyNoInteractions(materialBatchQueryService);
            assertTrue(productionCaptor.getAllValues().stream()
                    .allMatch(req -> req.getRawPayload().contains("\"batchCodes\":[]")));
        } else {
            assertTrue(productionCaptor.getAllValues().stream()
                    .anyMatch(req -> req.getRawPayload().contains("IN-LOT-001")));
        }
        assertEquals(List.of(701L, 701L), productionCaptor.getAllValues().stream()
                .map(MesProcessPoolCreateEventReqDTO::getDeviceId).toList());
        assertEquals(List.of(801L, 802L), productionCaptor.getAllValues().stream()
                .map(MesProcessPoolCreateEventReqDTO::getWorkstationId).toList());
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"deviceCode\":\"DEVICE-001\"")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"selectedDevices\"")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"inMeteringValidityPeriod\":true")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"clearanceConfirmations\"")));
        assertTrue(productionCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"key\":\"workplace\"")
                        && req.getRawPayload().contains("\"key\":\"material\"")
                        && req.getRawPayload().contains("\"key\":\"cleaning\"")));
        assertEquals(List.of(10001L, 10003L), productionCaptor.getAllValues().stream()
                .map(MesProcessPoolCreateEventReqDTO::getSignatureId).toList());
        ArgumentCaptor<MesProFeedbackMaterialCreateCommand> materialCaptor =
                ArgumentCaptor.forClass(MesProFeedbackMaterialCreateCommand.class);
        org.mockito.Mockito.verify(feedbackMaterialService, org.mockito.Mockito.times(2))
                .createMaterials(materialCaptor.capture());
        assertEquals(List.of(1002L, 1003L), materialCaptor.getAllValues().stream()
                .map(command -> command.entries().get(0).materialId()).toList());
        assertTrue(materialCaptor.getAllValues().stream()
                .allMatch(command -> command.entries().get(0).selectedDeviceJson()
                        .contains("\"inMeteringValidityPeriod\":true")));
        ArgumentCaptor<MesProcessPoolCreatePqcInspectionReqDTO> pqcCaptor =
                ArgumentCaptor.forClass(MesProcessPoolCreatePqcInspectionReqDTO.class);
        org.mockito.Mockito.verify(processPoolEventService, org.mockito.Mockito.times(2))
                .createPqcInspectionEvent(pqcCaptor.capture());
        assertEquals(List.of(10005L, 10007L), pqcCaptor.getAllValues().stream()
                .map(MesProcessPoolCreatePqcInspectionReqDTO::getSignatureId).toList());
        for (var request : pqcCaptor.getAllValues()) {
            var payload = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(request.getRawPayload());
            assertEquals(1, payload.path("inspectionItemPlan").path("FIRST-001").asInt());
            assertEquals(1, payload.path("inspectionItemPlan").size());
            assertTrue(payload.path("inspectionSamplingPlan").isObject());
        }
        assertTrue(pqcCaptor.getAllValues().stream().allMatch(request ->
                request.getDeviceAccountId() == null && request.getDeviceId() == null && request.getWorkstationId() == null),
                "Independent QA tasks carry equipment in item evidence, without a production workstation");
        assertTrue(pqcCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"selectedEquipment\"")));
        assertTrue(pqcCaptor.getAllValues().stream()
                .allMatch(req -> req.getRawPayload().contains("\"equipmentCode\":\"PQC-DEVICE-001\"")));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MesPqcInspectionPieceDetailDO>> pieceCaptor =
                ArgumentCaptor.forClass((Class) List.class);
        org.mockito.Mockito.verify(pqcPieceDetailMapper, org.mockito.Mockito.times(2))
                .insertBatch(pieceCaptor.capture());
        assertTrue(pieceCaptor.getAllValues().stream()
                .allMatch(details -> Long.valueOf(1701L).equals(details.get(0).getSelectedEquipmentId())));
        assertTrue(pieceCaptor.getAllValues().stream()
                .allMatch(details -> "PQC-DEVICE-001".equals(details.get(0).getSelectedEquipmentCode())));
        assertTrue(pieceCaptor.getAllValues().stream()
                .allMatch(details -> "第一台PQC设备".equals(details.get(0).getSelectedEquipmentName())));
        assertTrue(pieceCaptor.getAllValues().stream()
                .allMatch(details -> "PQC-NO-001".equals(details.get(0).getSelectedEquipmentNumber())));

        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        org.mockito.Mockito.verify(submissionReviewMapper, org.mockito.Mockito.times(4))
                .insert(reviewCaptor.capture());
        assertEquals(List.of(10002L, 10004L, 10006L, 10008L), reviewCaptor.getAllValues().stream()
                .map(MesProcessPoolSubmissionReviewDO::getReviewSignatureId).toList());
        org.mockito.Mockito.verify(signatureService, org.mockito.Mockito.times(2))
                .recordStage1SimulationSignature(3001L,
                        MesProBatchRecordExecutionSignatureService.ACTION_PRODUCTION_SUBMIT, 8101L,
                        stage1 ? "STAGE1" : null, stage1 ? "NO-PICK-P1" : null);
        org.mockito.Mockito.verify(signatureService, org.mockito.Mockito.times(2))
                .recordStage1SimulationSignature(3001L,
                        MesProBatchRecordExecutionSignatureService.ACTION_PQC_SUBMIT, 8101L,
                        stage1 ? "STAGE1" : null, stage1 ? "NO-PICK-P1" : null);
        org.mockito.Mockito.verify(signatureService, org.mockito.Mockito.times(4))
                .recordStage1SimulationSignature(any(),
                        org.mockito.Mockito.eq(MesProBatchRecordExecutionSignatureService.ACTION_TEAM_LEADER_REVIEW),
                        any(), any(), any());
        Map<Long, MesProcessPoolSubmissionReviewDO> productionReviewByEvent = reviewCaptor.getAllValues().stream()
                .filter(review -> MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION.equals(review.getLeaderType()))
                .collect(java.util.stream.Collectors.toMap(
                        MesProcessPoolSubmissionReviewDO::getEventId,
                        review -> review));
        ArgumentCaptor<MesProcessPoolReportAllocationDO> allocationUpdateCaptor =
                ArgumentCaptor.forClass(MesProcessPoolReportAllocationDO.class);
        org.mockito.Mockito.verify(reportAllocationMapper, org.mockito.Mockito.atLeast(2))
                .updateById(allocationUpdateCaptor.capture());
        List<MesProcessPoolReportAllocationDO> linkedAllocationUpdates =
                allocationUpdateCaptor.getAllValues().stream()
                        .filter(allocation -> allocation.getReviewId() != null)
                        .toList();
        assertEquals(2, linkedAllocationUpdates.stream()
                .map(MesProcessPoolReportAllocationDO::getEventId).distinct().count());
        assertTrue(linkedAllocationUpdates.stream().allMatch(allocation ->
                allocation.getConfirmedAt() != null
                        && allocation.getConfirmedAt().equals(
                        productionReviewByEvent.get(allocation.getEventId()).getReviewedAt())));
    }

    @Test
    void stage1SimulationShouldPersistFormalSignatureRecordsForAllSubmitAndReviewActions() {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder();
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = List.of(processSnapshot(5001L, 6001L));
        snapshots.get(0).setProductionConfigSnapshotJson("{\"routeProcessId\":5001,\"processId\":6001,\"inputMaterialIds\":[],\"outputMaterialIds\":[1002],\"outputMaterialQuantityFactors\":{\"1002\":1}}");
        MesPqcInspectionTaskDO pendingPqcTask = pqcTask(MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                .setQaItemCode("FIRST-001");
        List<MesProcessPoolReportAllocationDO> completedAllocations =
                List.of(allocation(7001L, 5001L, 6001L));

        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .versionNo("V1")
                .routeSnapshotJson("{\"routeId\":922119,\"configSnapshots\":{"
                        + "\"flowGraph\":{\"nodes\":[{\"routeProcessId\":5001,\"processId\":6001}]},"
                        + "\"batchUseConfigs\":[{\"routeProcessId\":5001,\"inputMaterialIds\":[],"
                        + "\"outputMaterialIds\":[1002],\"outputMaterialQuantityFactors\":{\"1002\":1}}]}}")
                .build());
        when(itemMapper.selectById(1002L)).thenReturn(material(1002L, "OUTPUT-001", "输出物料"));
        when(processDeviceMapper.selectList(any())).thenReturn(List.of(processDevice(11L, 701L)));
        when(deviceMapper.selectById(701L)).thenReturn(device(701L, "DEVICE-001", "第一台设备"));
        when(routeProcessMapper.selectByIdIgnoreDeleted(5001L)).thenReturn(routeProcess(5001L, 6001L, 801L));
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(snapshots);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(pendingPqcTask));
        when(reportAllocationMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(List.of(), completedAllocations, completedAllocations);
        when(feedbackMapper.insert(any(MesProFeedbackDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProFeedbackDO.class).setId(5001L);
            return 1;
        });
        when(signatureService.recordStage1SimulationSignature(any(), any(), any(), any(), any()))
                .thenReturn(10001L, 10002L, 10003L, 10004L);
        when(processPoolEventService.createEvent(any())).thenReturn(7001L);
        when(reportAllocationMapper.selectListByEventIdForUpdate(7001L))
                .thenReturn(List.of(allocation(7001L, 5001L, 6001L)));
        when(reportAllocationMapper.updateById(any(MesProcessPoolReportAllocationDO.class))).thenReturn(1);
        AtomicLong reviewId = new AtomicLong(9000L);
        when(submissionReviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(reviewId.incrementAndGet());
            return 1;
        });
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(inspectionItem()));
        givenQaVersionDcc(9902L, 8802L, 6601L);
        when(pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                6601L, 9902L, List.of("FIRST-001"))).thenReturn(Map.of("FIRST-001", List.of(
                new MesPqcItemEquipmentOption("FIRST-001", 1701L, "PQC-DEVICE-001",
                        "第一台PQC设备", "PQC-NO-001", true, 1))));
        when(pqcPieceDetailMapper.selectListByTaskId(8301L)).thenReturn(List.of());
        when(pqcPieceDetailMapper.insertBatch(any(List.class))).thenReturn(Boolean.TRUE);
        when(pqcInspectionTaskMapper.updateSubmittedIfPending(8301L, 1, cn.hutool.crypto.digest.DigestUtil.sha256Hex("SIMULATED:8301:1:scrapQuantity:1:inspectionResult:SUCCESS"),
                MesPqcInspectionTaskDO.TASK_STATUS_PENDING, MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED))
                .thenReturn(1);
        when(pqcInspectionTaskMapper.updateConfirmedIfSubmitted(8301L,
                MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED,
                MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)).thenReturn(1);
        when(processPoolEventService.createPqcInspectionEvent(any())).thenReturn(8001L);
        when(pqcInspectionTaskMapper.updateSubmittedEventId(8301L, 8001L)).thenReturn(1);
        MesPqcInspectionTaskDO confirmedPqcTask = pqcTask(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                .setActualInspectionQuantity(1)
                .setSubmittedEventId(8001L);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(8101L))
                .thenReturn(List.of(confirmedPqcTask), List.of(confirmedPqcTask));

        service.simulateActiveOrderCompletion(3001L, 8101L, "STAGE1", "STAGE1-unit");

        ArgumentCaptor<MesProcessPoolCreateEventReqDTO> productionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolCreateEventReqDTO.class);
        org.mockito.Mockito.verify(processPoolEventService).createEvent(productionCaptor.capture());
        assertEquals(10001L, productionCaptor.getValue().getSignatureId());
        ArgumentCaptor<MesProcessPoolCreatePqcInspectionReqDTO> pqcCaptor =
                ArgumentCaptor.forClass(MesProcessPoolCreatePqcInspectionReqDTO.class);
        org.mockito.Mockito.verify(processPoolEventService).createPqcInspectionEvent(pqcCaptor.capture());
        assertEquals(10003L, pqcCaptor.getValue().getSignatureId());
        // The real simulation writer's emitted event and snapshot must stay readable as non-formal evidence.
        var simulationProjectionMapper = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper.class);
        var signatureQuery = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService.class);
        var eventReaderMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper.class);
        var identityReader = new MesSubmissionSignatureIdentityReader(signatureQuery, eventReaderMapper, simulationProjectionMapper, null);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            var production = productionCaptor.getValue();
            var pqc = pqcCaptor.getValue();
            var productionEvent = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO()
                    .setId(7001L).setEventType(production.getEventType()).setTemplateType(production.getTemplateType())
                    .setActualEmployeeId(production.getActualEmployeeId()).setSignatureUserId(production.getSignatureUserId())
                    .setSignatureId(production.getSignatureId()).setSignatureSnapshot(production.getSignatureSnapshot())
                    .setRawPayload(production.getRawPayload());
            productionEvent.setTenantId(1L);
            var pqcEvent = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO()
                    .setId(8001L).setEventType("PQC_INSPECTION").setTemplateType(pqc.getTemplateType())
                    .setActualEmployeeId(pqc.getActualEmployeeId()).setSignatureUserId(pqc.getSignatureUserId())
                    .setSignatureId(pqc.getSignatureId()).setSignatureSnapshot(pqc.getSignatureSnapshot()).setRawPayload(pqc.getRawPayload());
            pqcEvent.setTenantId(1L);
            org.mockito.Mockito.when(eventReaderMapper.selectById(7001L)).thenReturn(productionEvent);
            org.mockito.Mockito.when(eventReaderMapper.selectById(8001L)).thenReturn(pqcEvent);
            for (var event : java.util.List.of(productionEvent, pqcEvent)) {
                String action = event == productionEvent ? "PRODUCTION_SUBMIT" : "PQC_SUBMIT";
                org.mockito.Mockito.when(simulationProjectionMapper.selectSimulationActivity(event.getSignatureId())).thenReturn(
                        cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO.builder()
                                .id(event.getSignatureId()).actorId(3001L).actionType(action).actorName("模拟组长")
                                .signatureMode("SIMULATION_SESSION").passwordVerified(false)
                                .reviewSourceType("MES_ACTIVE_ORDER_SIMULATION").reviewSourceId(8101L)
                                .signedAt(java.time.LocalDateTime.of(2026,10,4,10,0)).build());
                var display = identityReader.read(event.getSignatureId(), event.getId(), 8101L, action);
                assertEquals("模拟组长（模拟）", display.getSignerName());
                assertEquals("SIMULATION_SESSION", display.getRole());
                org.junit.jupiter.api.Assertions.assertNull(display.getSignatureId());
                org.mockito.Mockito.verify(simulationProjectionMapper).selectSimulationActivity(event.getSignatureId());
            }
            org.mockito.Mockito.verify(simulationProjectionMapper, never()).selectById(any());
            org.mockito.Mockito.verifyNoInteractions(signatureQuery);
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }

        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        org.mockito.Mockito.verify(submissionReviewMapper, org.mockito.Mockito.times(2))
                .insert(reviewCaptor.capture());
        assertEquals(List.of(10002L, 10004L), reviewCaptor.getAllValues().stream()
                .map(MesProcessPoolSubmissionReviewDO::getReviewSignatureId).toList());
        for (var review : reviewCaptor.getAllValues()) {
            var snapshot = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(review.getReviewSignatureSnapshotJson());
            assertEquals(String.valueOf(review.getEventId()), snapshot.path("processPoolEventId").asText());
            assertEquals(review.getLeaderType(), snapshot.path("leaderType").asText());
            assertEquals("APPROVED", snapshot.path("reviewStatus").asText());
            assertEquals("PRODUCTION".equals(review.getLeaderType()) ? "PRODUCTION_SUBMIT" : "PQC_INSPECTION",
                    snapshot.path("eventType").asText());
        }
        org.mockito.Mockito.verify(signatureService)
                .recordStage1SimulationSignature(3001L,
                        MesProBatchRecordExecutionSignatureService.ACTION_PRODUCTION_SUBMIT, 8101L,
                        "STAGE1", "STAGE1-unit");
        org.mockito.Mockito.verify(signatureService)
                .recordStage1SimulationSignature(3001L,
                        MesProBatchRecordExecutionSignatureService.ACTION_PQC_SUBMIT, 8101L,
                        "STAGE1", "STAGE1-unit");
        org.mockito.Mockito.verify(signatureService, org.mockito.Mockito.times(2))
                .recordStage1SimulationSignature(any(),
                        org.mockito.Mockito.eq(MesProBatchRecordExecutionSignatureService.ACTION_TEAM_LEADER_REVIEW),
                        any(), org.mockito.Mockito.eq("STAGE1"), org.mockito.Mockito.eq("STAGE1-unit"));
        org.mockito.Mockito.verify(pqcInspectionTaskMapper).updateConfirmedIfSubmitted(8301L,
                MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED,
                MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED);
        org.mockito.Mockito.verify(pqcProcessInspectionAggregationService, never())
                .aggregateApprovedPqcSubmission(any(), any());
    }

    @Test
    void stage1PqcEquipmentShouldUseTaskSourceDccInsteadOfActiveOrderDcc() {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder().setDccProjectCodeId(129L);
        MesPqcInspectionTaskDO commonTask = pqcTask(MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                .setDccProjectCodeId(147L)
                .setQaRegulationId(8803L)
                .setRegulationVersionId(9903L)
                .setQaItemCode("COMMON-001");
        MesQaInspectionRegulationItemDO commonItem = inspectionItem()
                .setRegulationVersionId(9903L)
                .setItemCode("COMMON-001");

        givenQaVersionDcc(9903L, 8803L, 147L);
        when(pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                147L, 9903L, List.of("COMMON-001"))).thenReturn(Map.of("COMMON-001", List.of(
                new MesPqcItemEquipmentOption("COMMON-001", 2701L, "PQC-COMMON-001",
                        "通用PQC设备", "PQC-COMMON-NO-001", true, 1))));

        Object selectedEquipment = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "resolveDefaultPqcEquipment", activeOrder, commonTask, commonItem);

        assertTrue(String.valueOf(selectedEquipment).contains("PQC-COMMON-001"));
        org.mockito.Mockito.verify(pqcItemEquipmentConfigService)
                .listEnabledEquipmentOptionsByProjectVersionAndItemCodes(147L, 9903L, List.of("COMMON-001"));
        org.mockito.Mockito.verify(pqcItemEquipmentConfigService, never())
                .listEnabledEquipmentOptionsByProjectVersionAndItemCodes(129L, 9903L, List.of("COMMON-001"));
    }

    @Test
    void placeholderInputMaterialCodeSkipsFormalPickListBatchLookup() {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder();
        MesProRouteVersionDO routeVersion = MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .routeSnapshotJson("{\"routeId\":922119,\"configSnapshots\":{"
                        + "\"flowGraph\":{\"nodes\":[{\"routeProcessId\":5001,\"processId\":6001}]},"
                        + "\"batchUseConfigs\":[{\"routeProcessId\":5001,\"inputMaterialIds\":[1001],"
                        + "\"outputMaterialIds\":[],\"outputMaterialQuantityFactors\":{}}]}}")
                .build();
        when(itemMapper.selectById(1001L)).thenReturn(material(1001L, "/", "占位物料"));

        @SuppressWarnings("unchecked")
        Map<String, Object> payload = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "buildSimulationMaterialPayload", activeOrder,
                processSnapshot(5001L, 6001L).setProductionConfigSnapshotJson("{\"routeProcessId\":5001,\"processId\":6001,\"inputMaterialIds\":[1001],\"outputMaterialIds\":[],\"outputMaterialQuantityFactors\":{}}"), BigDecimal.ONE, null, List.of(), false);

        assertTrue(String.valueOf(payload.get("inputMaterialDetails")).contains("placeholderMaterial=true"));
        verify(materialBatchQueryService, never()).listBatchCodes(any(), any());
    }

    private static MesProcessPoolActiveOrderDO activeOrder() {
        MesProcessPoolActiveOrderDO activeOrder = MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .dccProjectCodeId(6601L)
                .erpFixedQuantitySnapshot(new BigDecimal("200.000000"))
                .activeStatus("ACTIVE")
                .businessStatus("ACTIVE")
                .joinedAt(LocalDate.of(2026, 8, 20).atTime(10, 0))
                .version(1)
                .build();
        activeOrder.setTenantId(1L);
        return activeOrder;
    }

    private static MesMdItemDO material(Long id, String code, String name) {
        return MesMdItemDO.builder().id(id).code(code).name(name).specification("规格").build();
    }

    private static MesProcessPoolTeamProcessDeviceDO processDevice(Long id, Long deviceId) {
        return MesProcessPoolTeamProcessDeviceDO.builder().id(id).leaderUserId(3001L)
                .processId(6001L).deviceId(deviceId).enabled(Boolean.TRUE).build();
    }

    private static MesProcessPoolTeamDeviceDO device(Long id, String code, String name) {
        return MesProcessPoolTeamDeviceDO.builder().id(id).leaderUserId(3001L).deviceCode(code)
                .deviceName(name).deviceStatus("ENABLED").enabled(Boolean.TRUE).build();
    }

    private static MesProRouteProcessDO routeProcess(Long id, Long processId, Long workstationId) {
        return MesProRouteProcessDO.builder().id(id).routeId(922119L).processId(processId)
                .workstationId(workstationId).build();
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO processSnapshot(Long routeProcessId, Long processId) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .id(100000L + routeProcessId)
                .activeOrderId(8101L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .erpFixedQuantitySnapshot(new BigDecimal("200.000000"))
                .plannedQuantitySnapshot(new BigDecimal("200.000000"))
                .productionConfigSnapshotJson("{\"routeProcessId\":" + routeProcessId + ",\"processId\":" + processId
                        + ",\"inputMaterialIds\":[],\"outputMaterialIds\":[],\"outputMaterialQuantityFactors\":{}}")
                .build();
    }

    private static MesProcessPoolReportAllocationDO allocation(Long eventId, Long routeProcessId, Long processId) {
        return MesProcessPoolReportAllocationDO.builder()
                .id(eventId + 100L)
                .eventId(eventId)
                .activeOrderId(8101L)
                .workOrderId(9001L)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .allocatedQuantity(new BigDecimal("200.000000"))
                .lifecycleStatus(MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT)
                .build();
    }

    private static MesPqcInspectionTaskDO pqcTask(String status) {
        MesPqcInspectionTaskDO task = MesPqcInspectionTaskDO.builder()
                .id(8301L)
                .activeOrderId(8101L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .qaProcessId(19902L)
                .regulationVersionId(9902L)
                .inspectionType("FIRST")
                .inspectionRuleKey("FIRST")
                .businessDate(LocalDate.of(2026, 8, 20))
                .shiftCode("FIRST")
                .roundNo(1)
                .inspectionItemPlanJson("{\"FIRST-001\":1}")
                .plannedInspectionQuantity(1)
                .actualInspectionQuantity(0)
                .taskStatus(status)
                .build();
        task.setTenantId(1L);
        return task;
    }

    private static MesQaInspectionRegulationItemDO inspectionItem() {
        return MesQaInspectionRegulationItemDO.builder()
                .id(990201L)
                .regulationVersionId(9902L)
                .qaProcessId(19902L)
                .itemSort(1)
                .inspectionType("FIRST")
                .itemCode("FIRST-001")
                .itemName("Appearance")
                .inspectionMethod("Visual")
                .standardText("Pass")
                .resultType("TEXT")
                .standardLowerLimit(BigDecimal.ZERO)
                .standardUpperLimit(BigDecimal.ONE)
                .standardPrecision(1)
                .build();
    }

    @Test
    void commonQaWithoutProjectUsesItsLockedSnapshotEquipment() {
        var task = MesPqcInspectionTaskDO.builder().id(91L).qaRegulationId(81L).regulationVersionId(71L).build();
        when(inspectionRegulationVersionMapper.selectById(71L)).thenReturn(
                MesQaInspectionRegulationVersionDO.builder().id(71L).regulationId(81L)
                        .snapshotJson("{\"processes\":[{\"items\":[{\"itemCode\":\"COMMON-1\",\"equipmentOptions\":[{\"equipmentId\":61,\"equipmentCode\":\"EQ1\",\"equipmentName\":\"Gauge\",\"equipmentNumber\":\"N1\"}]}]}]}").build());
        when(inspectionRegulationMapper.selectById(81L)).thenReturn(
                MesQaInspectionRegulationDO.builder().id(81L).ownerModule("MES_QA_COMMON").build());
        Object options = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "resolvePqcTaskEquipmentOptions", task, "COMMON-1");
        assertTrue(String.valueOf(options).contains("EQ1"));
        verify(pqcItemEquipmentConfigService, never()).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(any(), any(), any());
        assertThrows(RuntimeException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "resolvePqcTaskEquipmentOptions", task, "MISSING"));
    }

    private void givenQaVersionDcc(Long versionId, Long regulationId, Long dccProjectCodeId) {
        when(inspectionRegulationVersionMapper.selectById(versionId)).thenReturn(
                MesQaInspectionRegulationVersionDO.builder()
                        .id(versionId)
                        .regulationId(regulationId)
                        .build());
        when(inspectionRegulationMapper.selectById(regulationId)).thenReturn(
                MesQaInspectionRegulationDO.builder()
                        .id(regulationId)
                        .dccProjectCodeId(dccProjectCodeId)
                        .build());
    }

}
