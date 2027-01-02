package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackMaterialReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProductionReceiptQuery;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventResult;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext;
import cn.iocoder.yudao.module.mes.service.pro.feedback.MesProFeedbackService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitAuthorizationService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.ActiveOrderSnapshotResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProFrontlineFeedbackSubmitServiceTest {

    @Mock
    private MesProFeedbackService feedbackService;
    @Mock
    private MesProFeedbackMaterialService feedbackMaterialService;
    @Mock
    private MesProcessPoolSubmitEventService processPoolSubmitEventService;
    @Mock
    private MesFrontlineSubmitAuthorizationService submitAuthorizationService;
    @Mock
    private MesFrontlineLossReasonValidator lossReasonValidator;
    @Mock
    private MesFrontlineParameterAuditService parameterAuditService;
    @Mock
    private MesMdAutoCodeRecordService autoCodeRecordService;
    @Mock
    private MesProductionAuthenticatedSignatureService signatureService;
    @Mock
    private ActiveOrderSnapshotResolver activeOrderSnapshotResolver;
    @Mock
    private GxpAuditService gxpAuditService;

    private MesProFrontlineFeedbackSubmitServiceImpl submitService;

    @BeforeEach
    void setUp() {
        submitService = new MesProFrontlineFeedbackSubmitServiceImpl(
                feedbackService,
                feedbackMaterialService,
                processPoolSubmitEventService,
                submitAuthorizationService,
                parameterAuditService,
                new MesProFrontlineFeedbackMaterialSubmissionValidator(lossReasonValidator),
                new MesProFrontlineFeedbackPayloadSplitter(),
                autoCodeRecordService,
                null,
                activeOrderSnapshotResolver,
                gxpAuditService);
        { org.springframework.test.util.ReflectionTestUtils.setField(submitService, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuditIdentity(submitService);
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuthenticatedResources(submitService, signatureService);
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuthorization(submitAuthorizationService);
        MesProFrontlineFeedbackSubmitTestData.stubLossReasonValidator(lossReasonValidator);
        org.mockito.Mockito.lenient().when(parameterAuditService.resolveAndApply(any()))
                .thenReturn(MesFrontlineParameterAuditResult.empty());
        org.mockito.Mockito.lenient().when(parameterAuditService.resolveAndApplyMaterial(
                        any(), any(), any(), any(), any()))
                .thenReturn(MesFrontlineParameterAuditResult.empty());
        org.mockito.Mockito.lenient().when(activeOrderSnapshotResolver.requireEffective(81L))
                .thenReturn(new ActiveOrderSnapshotResolver.ActiveOrderSnapshot(
                        81L, 41L, 21L, 627L, 71L, 72L, 73L));
    }

    @Test
    void receiptOnlyReadsMatchingSignedSubmissionAndNeverResubmits() {
        var request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        var query = new MesProductionReceiptQuery(request.getProcessPoolContext(), "submission-1", 9001L, "SYSTEM_USER");
        var mapper = org.mockito.Mockito.mock(MesProProcessPoolEventMapper.class);
        var evidence = org.mockito.Mockito.mock(MesProductionSignatureEvidenceService.class);
        ReflectionTestUtils.setField(submitService, "productionReplayEvents", mapper);
        ReflectionTestUtils.setField(submitService, "productionReplayEvidence", evidence);
        var event = new MesProProcessPoolEventDO().setId(801L).setRawPayload("{\"activeOrderId\":81}");
        var result = new MesProcessPoolSubmitEventResult().setProcessPoolEventId(801L).setFeedbackId(11L)
                .setSignatureIdentityDomain("SYSTEM_USER").setParameterAuditResult(MesFrontlineParameterAuditResult.empty());
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9002L);
            assertThrows(IllegalArgumentException.class, () -> submitService.findReceipt(query));
            verify(processPoolSubmitEventService, never()).findExistingSubmitEvent(any());
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            when(processPoolSubmitEventService.findExistingSubmitEvent(argThat(q ->
                    "submission-1".equals(q.getProcessPoolSubmissionIdempotencyKey())
                            && q.getDeviceAccountUserId().equals(9001L) && q.getActualEmployeeId().equals(9001L)
                            && q.getWorkOrderId().equals(41L) && q.getRouteProcessId().equals(71L))))
                    .thenReturn(Optional.empty()).thenReturn(Optional.of(result));
            assertNull(submitService.findReceipt(query));
            when(mapper.selectById(801L)).thenReturn(event);
            assertThrows(IllegalStateException.class, () -> submitService.findReceipt(query));
            when(evidence.isValidForEvent(event)).thenReturn(true);
            assertEquals(801L, submitService.findReceipt(query).getProcessPoolEventId());
            event.setRawPayload("{\"activeOrderId\":82}");
            assertThrows(IllegalArgumentException.class, () -> submitService.findReceipt(query));
            verify(processPoolSubmitEventService, never()).createSubmitEvent(any());
        }
    }

    @Test
    void overLimitSavesSignedFormalReportWithWarningAndOriginalFilling() {
        var capacity = (cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityCapacityService)
                org.springframework.test.util.ReflectionTestUtils.getField(submitService, "quantityCapacityService");
        var drafts = (cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityDraftService)
                org.springframework.test.util.ReflectionTestUtils.getField(submitService, "quantityDrafts");
        when(capacity.evaluate(any())).thenReturn(new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityCapacityService.Capacity(
                null, new BigDecimal("600"), new BigDecimal("600"), new BigDecimal("1200"), new BigDecimal("1100")));
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(any(), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();
        var request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().setActualEmployeeId(9102L)
                .setSignatureEmployeeId(9102L).setSignatureIdentityDomain("SYSTEM_USER");
        var originalQuantity = request.getFeedbackPayload().getOutputQuantity();
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            var result = MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request);
            assertEquals("SUBMITTED", result.getSubmissionStatus());
            assertEquals(501L, result.getFeedbackId());
            assertEquals(801L, result.getProcessPoolEventId());
            assertTrue(result.getQuantityWarningMessage().contains("1200"));
            assertTrue(result.getQuantityWarningMessage().contains("1100"));
            assertNull(result.getQuantityDraftId());
        }
        verify(processPoolSubmitEventService).createInitialAllocation(801L, 81L, originalQuantity);
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload -> {
            var warning = (Map<?, ?>) payload.getRawPayload().get("productionQuantityWarning");
            assertEquals(new BigDecimal("1200"), warning.get("projectedQuantity"));
            assertEquals(originalQuantity, payload.getOutputQuantity());
            assertEquals(4001L, payload.getSignatureId());
            return true;
        }));
        verify(drafts, never()).capture(any(), any(), any(), any());
        verify(drafts, never()).blocked(any(), any());
    }

    @Test
    void shouldSignAsSelectedEmployeeWhenDeviceAccountIsLoggedIn() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9102L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();

        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()
                .setActualEmployeeId(9102L)
                .setSignatureIdentityDomain("SYSTEM_USER").setSignatureEmployeeId(9102L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertEquals(801L, MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO).getProcessPoolEventId());
        }

        verify(submitAuthorizationService).authorize(argThat(command -> {
            assertEquals(9001L, command.loginUserId());
            assertEquals(9102L, command.actualEmployeeId());
            assertEquals(9102L, command.signatureEmployeeId());
            assertEquals("frontline-session-snapshot-001", command.frontlineSessionSnapshotId());
            assertEquals("frontline-session-snapshot-hash-001", command.frontlineSessionSnapshotHash());
            return true;
        }));
        var signingContext = ArgumentCaptor.forClass(MesProductionSubmitSignatureContext.class);
        verify(signatureService).record(argThat(s -> java.util.Objects.equals(s.actorId(),9102L)
                && "SYSTEM_USER".equals(s.domain())), signingContext.capture());
        assertEquals(new MesProductionSubmitSignatureContext(81L, 71L, 31L,
                "P0-SUBMIT-F2-20260730-001"), signingContext.getValue());
        ArgumentCaptor<GxpAuditCommand> audit = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        assertNotNull(audit.getValue().getPerformedBy(), "actual employee must not default to device LoginUser");
        Map<?, ?> performedBy = JsonUtils.parseObject(audit.getValue().getPerformedBy(), Map.class);
        assertEquals("9102", String.valueOf(performedBy.get("actorId")));
        assertEquals("SYSTEM_USER", performedBy.get("actorType"));
        assertEquals("employee.9102", performedBy.get("username"));
        assertEquals("正式员工9102", performedBy.get("displayName"));
        assertTrue(!JsonUtils.toJsonString(audit.getValue()).contains("sign-123"));
        verify(feedbackService).createFrontlineFeedback(argThat(payload -> {
            assertEquals(9102L, payload.getFeedbackUserId());
            return true;
        }));
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload -> {
            assertEquals(9102L, payload.getActualEmployeeId());
            assertEquals(9102L, payload.getSignatureEmployeeId());
            assertEquals(9001L, payload.getDeviceAccountUserId());
            return true;
        }));
    }

    @Test
    void shouldAppendUnifiedProductionAuditAfterFormalSubmitEventCreated() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertEquals(801L,
                    MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, MesProFrontlineFeedbackSubmitTestData.buildSubmitReq())
                            .getProcessPoolEventId());
        }

        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        GxpAuditCommand command = auditCaptor.getValue();
        assertEquals("mes.production.submit", command.getOperationId());
        assertEquals("MES_PROCESS_POOL_EVENT:801", command.getSubjectId());
        assertEquals("PRODUCTION_SUBMIT_EVENT:801", command.getIdempotencyKey());
        assertEquals("4001", command.getSignatureRecordId());
        assertEquals("ABSENT", command.getBeforeState().getState());
        assertEquals("PRESENT", command.getAfterState().getState());

        Map<?, ?> after = JsonUtils.parseObject(command.getAfterState().getCanonicalJson(), Map.class);
        assertEquals(501L, ((Number) after.get("feedbackId")).longValue());
        assertEquals(801L, ((Number) after.get("eventId")).longValue());
        assertEquals(81L, ((Number) after.get("activeOrderId")).longValue());
        assertEquals(71L, ((Number) after.get("routeProcessId")).longValue());
        assertEquals(31L, ((Number) after.get("processId")).longValue());
        assertEquals(9001L, ((Number) after.get("actualEmployeeId")).longValue());
        assertEquals(9001L, ((Number) after.get("signatureEmployeeId")).longValue());
        assertEquals(0, new BigDecimal("100")
                .compareTo(new BigDecimal(String.valueOf(after.get("outputQuantity")))));
        assertEquals(0, new BigDecimal("2.500")
                .compareTo(new BigDecimal(String.valueOf(after.get("lossQuantity")))));
        assertEquals(2, ((List<?>) after.get("materialDetails")).size());
        assertTrue(((List<?>) after.get("devices")).size() > 0);
        assertTrue(((List<?>) after.get("parameterReadings")).size() > 0);
        assertTrue(after.containsKey("clearanceFacts"));
        Map<?, ?> formalSource = (Map<?, ?>) after.get("formalSourceSnapshot");
        assertEquals("frontline-session-snapshot-001", formalSource.get("snapshotId"));
        assertEquals("frontline-session-snapshot-hash-001", formalSource.get("snapshotHash"));
    }

    @Test
    void shouldCreateFeedbackSourceAndProcessPoolEventWithoutFormalRecordbook() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(autoCodeRecordService.generateAutoCode(any())).thenReturn("FB-F2-GEN");
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();

        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        assertNotNull(reqVO.getRecordbookPayload());
        reqVO.getFeedbackPayload().setCode(null).setType(null);
        MesProFrontlineFeedbackSubmitRespVO respVO;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            respVO = MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO);
        }
        assertNotNull(reqVO.getRecordbookPayload());

        assertEquals(501L, respVO.getFeedbackId());
        assertEquals(null, respVO.getRecordbookEntryId());
        assertEquals(null, respVO.getRecordbookEventId());
        assertEquals(801L, respVO.getProcessPoolEventId());

        InOrder inOrder = inOrder(submitAuthorizationService, lossReasonValidator, feedbackService,
                processPoolSubmitEventService);
        inOrder.verify(submitAuthorizationService).authorize(argThat(command -> {
            assertEquals(9001L, command.loginUserId());
            assertEquals(9001L, command.actualEmployeeId());
            assertEquals(9001L, command.signatureEmployeeId());
            assertEquals(501L, command.deviceId());
            assertEquals(11L, command.workstationId());
            assertEquals(21L, command.routeId());
            assertEquals(71L, command.routeProcessId());
            assertEquals(31L, command.processId());
            assertEquals("PRODUCTION_SIMPLE", command.templateNo());
            assertEquals("frontline-session-snapshot-001", command.frontlineSessionSnapshotId());
            assertEquals("frontline-session-snapshot-hash-001", command.frontlineSessionSnapshotHash());
            return true;
        }));
        verify(submitAuthorizationService).authorizeActiveOrder(eq(9001L), eq(81L), eq(41L), eq(21L), eq(71L), eq(31L), any());
        verify(processPoolSubmitEventService).createInitialAllocation(801L, 81L, new BigDecimal("100"));
        inOrder.verify(lossReasonValidator).requireSnapshotLossReasons(
                any(),
                eq(MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().getFeedbackPayload().getLossDetails()),
                eq(new BigDecimal("2.500")));
        inOrder.verify(feedbackService).createFrontlineFeedback(argThat(payload -> {
            assertEquals(new BigDecimal("102.500"), payload.getFeedbackQuantity());
            assertEquals(new BigDecimal("100"), payload.getQualifiedQuantity());
            assertEquals(new BigDecimal("2.500"), payload.getUnqualifiedQuantity());
            assertEquals(8301L, payload.getLossReasonId());
            assertEquals("LOSS-001", payload.getLossReasonCodeSnapshot());
            assertEquals("正常损耗", payload.getLossReasonNameSnapshot());
            assertEquals(9001L, payload.getFeedbackUserId());
            assertEquals("FB-F2-GEN", payload.getCode());
            assertEquals(1, payload.getType());
            return true;
        }));
        inOrder.verify(feedbackService).submitFeedback(501L);
        inOrder.verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload -> {
            assertEquals("P0-SUBMIT-F2-20260730-001", payload.getProcessPoolSubmissionIdempotencyKey());
            assertEquals(501L, payload.getFeedbackId());
            assertEquals(null, payload.getRecordbookEntryId());
            assertEquals(null, payload.getRecordbookEventId());
            Object recordbookSnapshot = payload.getRawPayload().get("recordbookSourceSnapshot");
            assertNotNull(recordbookSnapshot, payload.getRawPayload().toString());
            assertEquals(901L, ((java.util.Map<?, ?>) recordbookSnapshot).get("recordbookId"));
            assertEquals(4001L, payload.getSignatureId());
            assertEquals(8301L, payload.getRawPayload().get("lossReasonId"));
            assertEquals("正常损耗", payload.getRawPayload().get("lossReasonNameSnapshot"));
            Object activeOrderProcess = payload.getRawPayload().get("activeOrderProcess");
            assertEquals(81L, ((java.util.Map<?, ?>) activeOrderProcess).get("activeOrderId"));
            assertEquals(5101L, ((java.util.Map<?, ?>) activeOrderProcess).get("activeOrderProcessSnapshotId"));
            assertEquals(71L, ((java.util.Map<?, ?>) activeOrderProcess).get("routeProcessId"));
            assertEquals(31L, ((java.util.Map<?, ?>) activeOrderProcess).get("processId"));
            return true;
        }));
    }

    @Test
    void manualSubmitUsesOnlyTheChosenLotAndLocksItsSource() {
        var selection=new OrderPickSelection(1,"MANUAL",601L,"MES-ML-601",null,"分批领用",2L,
                java.time.LocalDateTime.of(2026,12,1,8,0),"MO-1",List.of(
                new OrderPickSelection.Line(610L,5L,"A003","原料",null,"件","A",BigDecimal.valueOf(6)),
                new OrderPickSelection.Line(611L,5L,"A003","原料",null,"件","B",BigDecimal.valueOf(4))));
        var input = new MesFrontlineProcessMaterial(503L,"A003","原料",null,"INPUT",null,List.of(),null,null,null,List.of(),List.of(),List.of(),null);
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuthorization(submitAuthorizationService,List.of(
                selection.withEvidence(input,selection.source().hash()),
                new MesFrontlineProcessMaterial(501L,"A001","弹簧",null,"OUTPUT",BigDecimal.ONE,List.of(),
                        null,null,null,List.of(),List.of(),List.of(),null,BigDecimal.ONE,new BigDecimal("1000")),
                new MesFrontlineProcessMaterial(502L,"A002","杠杆",null,"OUTPUT",BigDecimal.ONE,List.of(),
                        null,null,null,List.of(),List.of(),List.of(),null,BigDecimal.ONE,new BigDecimal("1000"))));
        when(activeOrderSnapshotResolver.lockPickSelection(81L)).thenReturn(selection);
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(any(),any(MesProductionSubmitSignatureContext.class))).thenReturn(4001L);
        stubValidLossReason();
        try(var security=mockStatic(SecurityFrameworkUtils.class)){
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            var bad=MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
            var raw=new java.util.LinkedHashMap<>(bad.getRawPayload());
            raw.put("manualPickLots",Map.of("503",List.of("OTHER")));bad.setRawPayload(raw);
            assertThrows(IllegalArgumentException.class,()->MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService,bad));
            verify(activeOrderSnapshotResolver,never()).markPickReferenced(any());
            var req=MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
            raw=new java.util.LinkedHashMap<>(req.getRawPayload());
            raw.put("manualPickLots",Map.of("503",List.of("B")));req.setRawPayload(raw);
            assertEquals(801L,MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService,req).getProcessPoolEventId());
        }
        verify(activeOrderSnapshotResolver).markPickReferenced(81L);
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload->{
            var row=(Map<?,?>)((List<?>)payload.getRawPayload().get("inputMaterialDetails")).get(0);
            assertEquals(List.of("B"), row.get("batchCodes"));
            assertEquals(List.of(611L), row.get("sourcePickListItemIds"));
            assertEquals("MANUAL_CONFIRMED", row.get("batchEvidenceStatus"));
            return true;
        }));
    }

    @Test
    void shouldSubmitPendingInputMaterialsBeforeCompletionBatchBackfill() {
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuthorizationWithInputEvidence(
                submitAuthorizationService);
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();
        MesProFrontlineFeedbackSubmitReqVO request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        var submission = new java.util.LinkedHashMap<>(request.getRawPayload());
        submission.put("inputLosses", List.of(Map.of("materialId", "503", "quantity", 3)));
        submission.put("inputLossReasonIds", List.of("8301", "8302", "-1"));
        request.setRawPayload(submission);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertEquals(801L, MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request).getProcessPoolEventId());
        }

        assertEquals(List.of(501L, 502L), request.getMaterialDetails().stream()
                .map(item -> item.getMaterialId()).toList());
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload -> {
            Object raw = payload.getRawPayload().get("inputMaterialDetails");
            var losses = (List<?>) payload.getRawPayload().get("inputLosses");
            assertEquals(1, losses.size());
            assertEquals(new BigDecimal("3"), ((InputMaterialLoss) losses.get(0)).quantity());
            assertEquals(List.of(new InputMaterialLoss.Reason(8301L, "正常损耗"),
                    new InputMaterialLoss.Reason(8302L, "划伤"),
                    new InputMaterialLoss.Reason(-1L, "其他损耗")), payload.getRawPayload().get("inputLossReasons"));
            assertNotNull(raw);
            List<?> inputs = (List<?>) raw;
            assertEquals(1, inputs.size());
            java.util.Map<?, ?> input = (java.util.Map<?, ?>) inputs.get(0);
            assertEquals(503L, input.get("materialId"));
            assertEquals(List.of(), input.get("batchCodes"));
            assertEquals(List.of(), input.get("sourcePickListIds"));
            assertEquals("PENDING_COMPLETION", input.get("batchEvidenceStatus"));
            return true;
        }));
    }

    @Test
    void shouldSubmitWithoutMaterialFactsWhenFrozenBatchRecordMaterialsAreEmpty() {
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuthorization(
                submitAuthorizationService, List.of());
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();
        MesProFrontlineFeedbackSubmitReqVO request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()
                .setMaterialDetails(List.of());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertEquals(801L, MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request).getProcessPoolEventId());
        }

        verify(feedbackService).createFrontlineFeedback(argThat(payload ->
                new BigDecimal("102.500").compareTo(payload.getFeedbackQuantity()) == 0
                        && new BigDecimal("100").compareTo(payload.getQualifiedQuantity()) == 0
                        && new BigDecimal("2.500").compareTo(payload.getUnqualifiedQuantity()) == 0));
        verify(processPoolSubmitEventService).createInitialAllocation(
                801L, 81L, new BigDecimal("100"));
        verifyNoInteractions(feedbackMaterialService);
    }

    private static final String ASSEMBLY = """
            {"internalProcessMapping":{"mode":"PIECE","names":["压活塞","套外套","目测二代异物","点胶二代压力泵"]}}
            """;

    @Test
    void onlyConfiguredLastStepAllocatesAcrossSplitAndOutOfOrderSubmissions() {
        var setting = org.mockito.Mockito.mock(MesInternalReportingSettingService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(submitService, "internalReporting", setting);
        org.mockito.Mockito.lenient().when(setting.isEnabled()).thenReturn(true);
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuthorization(submitAuthorizationService, List.of(), ASSEMBLY);
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L, 502L, 503L, 504L, 505L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L, 802L, 803L, 804L, 805L);
        when(signatureService.record(any(), any(MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L, 4002L, 4003L, 4004L, 4005L);
        stubValidLossReason();
        int[] steps = {4, 2, 1, 4, 3};
        int[] quantities = {600, 990, 1000, 370, 980};
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            for (int i = 0; i < steps.length; i++) {
                var request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().setMaterialDetails(List.of())
                        .setInternalProcessSequence(steps[i]).setProcessPoolSubmissionIdempotencyKey("internal-" + i);
                request.getFeedbackPayload().setOutputQuantity(BigDecimal.valueOf(quantities[i]));
                request.getRawPayload().put("internalProcess", Map.of("name", "伪造末道", "sequence", 4));
                MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request);
            }
        }
        var captured = ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventCreateReqBO.class);
        verify(processPoolSubmitEventService, times(5)).createSubmitEvent(captured.capture());
        for (int i = 0; i < steps.length; i++) {
            var event = captured.getAllValues().get(i);
            var step = (MesInternalProcessSelection) event.getRawPayload().get("internalProcess");
            assertEquals(steps[i], step.sequence());
            assertEquals(List.of("压活塞","套外套","目测二代异物","点胶二代压力泵").get(steps[i] - 1), step.name());
            var stored = JsonUtils.parseTree(JsonUtils.toJsonString(event.getRawPayload()));
            assertEquals(steps[i], stored.path("internalProcess").path("sequence").asInt());
            assertEquals(step.name(), stored.path("internalProcess").path("name").asText());
            assertEquals(4, stored.path("internalProcess").path("count").asInt());
            assertEquals(81L, stored.path("activeOrderId").asLong());
            assertEquals(quantities[i], stored.path("outputQuantity").asInt());
            assertEquals(steps[i] != 4, event.isInternalOnly());
            assertEquals(4001L + i, event.getSignatureId());
            assertEquals(501L + i, event.getFeedbackId());
            assertEquals(0, event.getOutputQuantity().compareTo(BigDecimal.valueOf(quantities[i])));
            assertEquals(0, event.getLossQuantity().compareTo(new BigDecimal("2.5")));
        }
        var allocated = ArgumentCaptor.forClass(BigDecimal.class);
        verify(processPoolSubmitEventService, times(2)).createInitialAllocation(any(), eq(81L), allocated.capture());
        assertEquals(List.of(BigDecimal.valueOf(600), BigDecimal.valueOf(370)), allocated.getAllValues());
        assertEquals(BigDecimal.valueOf(970), allocated.getAllValues().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void disabledReportingAcceptsOriginalSubmissionAndRejectsAStaleStepOnMappedOrder() {
        var setting = org.mockito.Mockito.mock(MesInternalReportingSettingService.class);
        ReflectionTestUtils.setField(submitService, "internalReporting", setting);
        MesProFrontlineFeedbackSubmitSnapshotTestSupport.stubAuthorization(submitAuthorizationService, List.of(), ASSEMBLY);
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(any(), any(MesProductionSubmitSignatureContext.class))).thenReturn(4001L);
        stubValidLossReason();
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            var stale = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().setMaterialDetails(List.of())
                    .setInternalProcessSequence(1);
            assertThrows(ServiceException.class, () ->
                    MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, stale));
            verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
            var regular = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().setMaterialDetails(List.of());
            regular.getFeedbackPayload().setOutputQuantity(BigDecimal.valueOf(100));
            MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, regular);
        }
        verify(processPoolSubmitEventService).createInitialAllocation(801L, 81L, BigDecimal.valueOf(100));
        verify(processPoolSubmitEventService).createSubmitEvent(org.mockito.ArgumentMatchers.argThat(
                event -> !event.isInternalOnly() && !event.getRawPayload().containsKey("internalProcess")));
    }

    @Test
    void internalSelectionIsPartOfReplayIdentityAndMustBelongToFrozenMapping() {
        var request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().setInternalProcessSequence(1);
        var hash = MesProductionSubmitRequestIdentity.hash(request);
        request.setInternalProcessSequence(4);
        org.junit.jupiter.api.Assertions.assertNotEquals(hash, MesProductionSubmitRequestIdentity.hash(request));
        var context = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProductionSubmitContext.class);
        when(context.productionConfigSnapshotJson()).thenReturn(ASSEMBLY);
        assertThrows(ServiceException.class, () -> MesInternalProcessSelection.resolve(context, null));
        assertThrows(ServiceException.class, () -> MesInternalProcessSelection.resolve(context, 0));
        assertThrows(ServiceException.class, () -> MesInternalProcessSelection.resolve(context, 5));
        when(context.productionConfigSnapshotJson()).thenReturn("""
                {"internalProcessMapping":{"mode":"TIME"}}
                """);
        assertNull(MesInternalProcessSelection.resolve(context, null));
        assertThrows(ServiceException.class, () -> MesInternalProcessSelection.resolve(context, 1));
        when(context.productionConfigSnapshotJson()).thenReturn("{}");
        assertNull(MesInternalProcessSelection.resolve(context, null));
        assertThrows(ServiceException.class, () -> MesInternalProcessSelection.resolve(context, 1));
    }

    @Test
    void shouldAssignProductionSubmitToSelectedActiveOrderWithoutQuantityCap() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();
        MesProFrontlineFeedbackSubmitReqVO request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        request.getFeedbackPayload().setOutputQuantity(new BigDecimal("200"));
        request.getMaterialDetails().forEach(material -> material.setOutputQuantity(new BigDecimal("200")));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertEquals(801L, MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request).getProcessPoolEventId());
        }

        verify(submitAuthorizationService).authorizeActiveOrder(eq(9001L), eq(81L), eq(41L), eq(21L), eq(71L), eq(31L), any());
        verify(feedbackService).createFrontlineFeedback(argThat(payload ->
                new BigDecimal("202.500").compareTo(payload.getFeedbackQuantity()) == 0
                        && new BigDecimal("200").compareTo(payload.getQualifiedQuantity()) == 0
                        && new BigDecimal("2.500").compareTo(payload.getUnqualifiedQuantity()) == 0
                        && Long.valueOf(41L).equals(payload.getWorkOrderId())));
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload ->
                new BigDecimal("200").compareTo(payload.getOutputQuantity()) == 0
                        && Long.valueOf(41L).equals(payload.getWorkOrderId())));
        verify(processPoolSubmitEventService).createInitialAllocation(801L, 81L, new BigDecimal("200"));
    }

    @Test
    void shouldDeriveProductionQuantityFromOutputMaterialsAndPersistEveryMaterial() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();
        MesProFrontlineFeedbackSubmitReqVO request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        request.getFeedbackPayload().setOutputQuantity(new BigDecimal("999"));
        request.getMaterialDetails().get(0).setOutputQuantity(new BigDecimal("5"));
        request.getMaterialDetails().get(0).setLossQuantity(BigDecimal.ZERO).setLossDetails(List.of());
        request.getMaterialDetails().get(1).setOutputQuantity(new BigDecimal("3"));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request);
        }

        verify(feedbackService).createFrontlineFeedback(argThat(payload ->
                new BigDecimal("5").compareTo(payload.getFeedbackQuantity()) == 0
                        && new BigDecimal("5").compareTo(payload.getQualifiedQuantity()) == 0
                        && BigDecimal.ZERO.compareTo(payload.getUnqualifiedQuantity()) == 0));
        verify(feedbackMaterialService).createMaterials(argThat(command -> {
            assertEquals(501L, command.feedbackId());
            assertEquals(627L, command.routeVersionId());
            assertEquals(List.of(new BigDecimal("5"), new BigDecimal("3")), command.entries().stream()
                    .map(MesProFeedbackMaterialCreateCommand.Entry::outputQuantity).toList());
            return true;
        }));
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload ->
                new BigDecimal("5").compareTo(payload.getOutputQuantity()) == 0
                        && new BigDecimal("5").compareTo((BigDecimal) payload.getRawPayload().get("outputQuantity")) == 0
                        && new BigDecimal("5").compareTo((BigDecimal) payload.getRawPayload().get("progressQuantity")) == 0
                        && ((List<?>) payload.getRawPayload().get("materialDetails")).stream()
                                .map(item -> ((MesProFrontlineFeedbackMaterialReqVO) item).getMaterialName())
                                .toList().equals(List.of("弹簧", "杠杆"))));
        verify(processPoolSubmitEventService).createInitialAllocation(801L, 81L, new BigDecimal("5"));
        verify(parameterAuditService, times(2)).resolveAndApplyMaterial(
                eq(request), any(), any(), any(), any());
        verify(parameterAuditService, never()).resolveAndApply(request);
    }

    @Test
    void shouldRejectMissingConfiguredOutputMaterial() {
        MesProFrontlineFeedbackSubmitReqVO request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        request.setMaterialDetails(List.of(request.getMaterialDetails().get(0)));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(ServiceException.class, () ->
                    MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request));
        }

        verifyNoInteractions(feedbackService, feedbackMaterialService, signatureService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
    }

    @Test
    void shouldBindSignedLossToSelectedOrderWithZeroProductionProgress() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();
        MesProFrontlineFeedbackSubmitReqVO request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        request.getMaterialDetails().forEach(material -> material.setOutputQuantity(BigDecimal.ZERO));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertEquals(801L, MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request)
                    .getProcessPoolEventId());
        }

        verify(feedbackService).createFrontlineFeedback(argThat(payload ->
                BigDecimal.ZERO.compareTo(payload.getQualifiedQuantity()) == 0
                        && new BigDecimal("2.500").compareTo(payload.getUnqualifiedQuantity()) == 0));
        verify(feedbackMaterialService).createMaterials(argThat(command -> command.entries().size() == 2
                && command.entries().stream().allMatch(entry -> BigDecimal.ZERO.compareTo(entry.outputQuantity()) == 0)));
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload ->
                BigDecimal.ZERO.compareTo(payload.getOutputQuantity()) == 0));
        verify(processPoolSubmitEventService).createInitialAllocation(801L, 81L, BigDecimal.ZERO);
    }

    @Test
    void shouldRejectMissingFrozenMaterialBeforeAnyFormalWrite() {
        MesProFrontlineFeedbackSubmitReqVO request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        request.setMaterialDetails(List.of(request.getMaterialDetails().get(0).setMaterialId(9999L)));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, request));
        }

        verifyNoInteractions(feedbackService, feedbackMaterialService,  signatureService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void shouldRejectFrontlineProductionWithoutSelectedActiveOrder() {
        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        reqVO.getFeedbackPayload().setWorkOrderId(null);
        reqVO.getProcessPoolContext().setWorkOrderId(null);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO));
        }

        verifyNoInteractions(feedbackService,  signatureService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void leaderCanSubmitForSelectedEmployeeWithoutEmployeeMenuPermission() throws Exception {
        var type=cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitAuthorizationServiceImpl.class;
        var constructor=type.getConstructors()[0];
        var actual=(cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitAuthorizationServiceImpl)constructor.newInstance(
                java.util.Arrays.stream(constructor.getParameterTypes()).map(org.mockito.Mockito::mock).toArray());
        org.mockito.Mockito.doAnswer(call->{actual.authorizeNewSubmission(call.getArgument(0),call.getArgument(1));return null;})
                .when(submitAuthorizationService).authorizeNewSubmission(any(),any());
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(argThat(s -> java.util.Objects.equals(s.actorId(), 9102L)
                        && java.util.Objects.equals(s.operatorId(), 9001L) && "SYSTEM_USER".equals(s.domain())),
                any(MesProductionSubmitSignatureContext.class))).thenReturn(4001L);
        stubValidLossReason();
        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()
                .setActualEmployeeId(9102L)
                .setSignatureEmployeeId(9102L)
                .setSignatureIdentityDomain("SYSTEM_USER");
        try(MockedStatic<SecurityFrameworkUtils> security=mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertEquals(801L, MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO)
                    .getProcessPoolEventId());
        }
        verify(submitAuthorizationService).authorizeNewSubmission(9102L, "SYSTEM_USER");
        verify(submitAuthorizationService).authorizeActiveOrder(eq(9001L), eq(81L), eq(41L), eq(21L), eq(71L), eq(31L), any());
        verify(signatureService).record(argThat(s -> java.util.Objects.equals(s.actorId(), 9102L)
                        && java.util.Objects.equals(s.operatorId(), 9001L) && "SYSTEM_USER".equals(s.domain())),
                any(MesProductionSubmitSignatureContext.class));
        verify(feedbackService).createFrontlineFeedback(argThat(payload ->
                Long.valueOf(9102L).equals(payload.getFeedbackUserId())));
        verify(processPoolSubmitEventService).createSubmitEvent(argThat(payload ->
                Long.valueOf(9102L).equals(payload.getActualEmployeeId())
                        && Long.valueOf(9102L).equals(payload.getSignatureEmployeeId())
                        && Long.valueOf(9001L).equals(payload.getDeviceAccountUserId())));
    }

    @Test
    void shouldReturnExistingSubmitResultBeforeWritingDuplicateFeedback() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any()))
                .thenReturn(Optional.of(new cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventResult()
                        .setSignatureIdentityDomain("SYSTEM_USER")
                        .setFeedbackId(501L)
                        .setRecordbookEntryId(701L)
                        .setRecordbookEventId(702L)
                        .setProcessPoolEventId(801L)
                        .setParameterAuditResult(MesFrontlineParameterAuditResult.empty())));
        stubValidLossReason();

        MesProFrontlineFeedbackSubmitRespVO respVO;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            respVO = MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, MesProFrontlineFeedbackSubmitTestData.buildSubmitReq());
        }

        assertEquals(501L, respVO.getFeedbackId());
        assertEquals(701L, respVO.getRecordbookEntryId());
        assertEquals(702L, respVO.getRecordbookEventId());
        assertEquals(801L, respVO.getProcessPoolEventId());
        verify(processPoolSubmitEventService).findExistingSubmitEvent(argThat(payload -> {
            assertEquals("P0-SUBMIT-F2-20260730-001", payload.getProcessPoolSubmissionIdempotencyKey());
            assertEquals(41L, payload.getWorkOrderId());
            assertEquals(71L, payload.getRouteProcessId());
            assertEquals(31L, payload.getProcessId());
            return true;
        }));
        verify(feedbackService, never()).createFrontlineFeedback(any());
        verify(submitAuthorizationService, never()).authorizeActiveOrder(any(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(autoCodeRecordService, signatureService);
        verify(submitAuthorizationService, never()).authorizeNewSubmission(any(), any());
        verify(processPoolSubmitEventService, never()).createSubmitEvent(any());
    }

    interface ReceiptProbe {
        @org.apache.ibatis.annotations.Select("SELECT id FROM receipt_probe WHERE submission_key = #{key}")
        Long find(String key);
    }

    @Test
    void lockedLookupSeesOtherConnectionsCommitDespiteFirstLevelSessionCache() {
        var ds = new org.h2.jdbcx.JdbcDataSource();
        ds.setURL("jdbc:h2:mem:receipts" + java.util.UUID.randomUUID());
        var config = new org.apache.ibatis.session.Configuration(new org.apache.ibatis.mapping.Environment(
                "test", new org.mybatis.spring.transaction.SpringManagedTransactionFactory(), ds));
        config.addMapper(ReceiptProbe.class);
        var session = new org.mybatis.spring.SqlSessionTemplate(
                new org.apache.ibatis.session.SqlSessionFactoryBuilder().build(config));
        ReflectionTestUtils.setField(submitService, "sqlSessionTemplate", session);
        var probe = session.getMapper(ReceiptProbe.class);
        var tx = new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds));
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenAnswer(invocation -> {
            var lookup = invocation.getArgument(0,
                    cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventCreateReqBO.class);
            var key = lookup.getProcessPoolSubmissionIdempotencyKey();
            var id = probe.find(key);
            if (calls.incrementAndGet() == 1) {
                assertNull(id);
                try (var second = ds.getConnection();
                     var insert = second.prepareStatement("INSERT INTO receipt_probe VALUES (801, ?)")) {
                    insert.setString(1, key);
                    insert.executeUpdate();
                }
                assertNull(probe.find(key), "第一次的空结果应保留在同一 SqlSession 中");
                return Optional.empty();
            }
            assertEquals(801L, id);
            return Optional.of(new MesProcessPoolSubmitEventResult().setProcessPoolEventId(id)
                    .setSignatureIdentityDomain("SYSTEM_USER").setFeedbackId(501L)
                    .setParameterAuditResult(MesFrontlineParameterAuditResult.empty()));
        });
        stubValidLossReason();
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            tx.executeWithoutResult(status -> {
                new org.springframework.jdbc.core.JdbcTemplate(ds)
                        .execute("CREATE TABLE receipt_probe(id BIGINT, submission_key VARCHAR(200))");
                var receipt = MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService,
                        MesProFrontlineFeedbackSubmitTestData.buildSubmitReq());
                assertEquals(801L, receipt.getProcessPoolEventId());
            });
        }
        assertEquals(2, calls.get());
        verifyNoInteractions(feedbackService, signatureService, autoCodeRecordService);
        verify(processPoolSubmitEventService, never()).createSubmitEvent(any());
    }

    @Test
    void shouldVerifyReceiptThatAppearsWhileWaitingForOrderLockWithoutWritingAgain() {
        stubConcurrentReceipt();
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            var receipt = MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService,
                    MesProFrontlineFeedbackSubmitTestData.buildSubmitReq());
            assertEquals(801L, receipt.getProcessPoolEventId());
            assertEquals(501L, receipt.getFeedbackId());
        }
        verify(processPoolSubmitEventService, times(2)).findExistingSubmitEvent(any());
        verify(activeOrderSnapshotResolver, never()).markPickReferenced(any());
        verifyNoInteractions(feedbackService, signatureService, autoCodeRecordService);
        verify(processPoolSubmitEventService, never()).createSubmitEvent(any());
    }

    @Test
    void shouldRejectUnsignedReceiptThatAppearsWhileWaitingForOrderLock() {
        stubConcurrentReceipt();
        var evidence = (MesProductionSignatureEvidenceService)
                ReflectionTestUtils.getField(submitService, "productionReplayEvidence");
        when(evidence.isValidForEvent(any())).thenReturn(false);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            var error = assertThrows(IllegalStateException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService,
                            MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()));
            assertEquals("PRODUCTION_REPLAY_EVIDENCE_INVALID", error.getMessage());
        }
        verifyNoInteractions(feedbackService, signatureService, autoCodeRecordService);
        verify(processPoolSubmitEventService, never()).createSubmitEvent(any());
    }

    private void stubConcurrentReceipt() {
        var result = new MesProcessPoolSubmitEventResult().setSignatureIdentityDomain("SYSTEM_USER")
                .setFeedbackId(501L).setProcessPoolEventId(801L)
                .setParameterAuditResult(MesFrontlineParameterAuditResult.empty());
        when(processPoolSubmitEventService.findExistingSubmitEvent(any()))
                .thenReturn(Optional.empty()).thenReturn(Optional.of(result));
        stubValidLossReason();
    }

    @Test
    void shouldRejectExistingSubmitFromDifferentIdentityDomainBeforeWriting() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any()))
                .thenReturn(Optional.of(new cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventResult()
                        .setSignatureIdentityDomain("MES_EMPLOYEE_PROFILE").setProcessPoolEventId(801L)));
        stubValidLossReason();
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(IllegalArgumentException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()));
        }
        verifyNoInteractions(feedbackService, signatureService, autoCodeRecordService);
        verify(processPoolSubmitEventService, never()).createSubmitEvent(any());
    }

    @Test
    void shouldRejectDisabledOrCrossRouteProcessLossReasonBeforeWritingAnyRecord() {
        when(lossReasonValidator.requireSnapshotLossReasons(
                any(),
                eq(MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().getFeedbackPayload().getLossDetails()),
                eq(new BigDecimal("2.500"))))
                .thenThrow(new IllegalStateException("损耗原因不属于当前工序或已禁用"));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(IllegalStateException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()));
        }

        verify(submitAuthorizationService).authorize(any());
        verify(lossReasonValidator).requireSnapshotLossReasons(
                any(),
                eq(MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().getFeedbackPayload().getLossDetails()),
                eq(new BigDecimal("2.500")));
        verify(feedbackService, never()).createFrontlineFeedback(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void shouldRejectSignatureEmployeeMismatchBeforeWritingAnyRecord() {
        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()
                .setSignatureIdentityDomain("SYSTEM_USER").setSignatureEmployeeId(3999L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(RuntimeException.class, () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO));
        }

        verify(feedbackService, never()).createFrontlineFeedback(any());
        verifyNoInteractions(submitAuthorizationService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void shouldRejectClientSuppliedSignatureIdBeforeWritingAnyRecord() {
        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()
                .setSignatureId(4001L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(RuntimeException.class, () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO));
        }

        verifyNoInteractions(submitAuthorizationService, feedbackService,  signatureService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void shouldRejectMissingSessionSnapshotBeforeWritingAnyRecord() {
        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()
                .setFrontlineSessionSnapshotId(null)
                .setFrontlineSessionSnapshotHash(null);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(RuntimeException.class, () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO));
        }

        verifyNoInteractions(submitAuthorizationService, feedbackService,  signatureService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void shouldRejectUnauthorizedDeviceEmployeeContextBeforeWritingAnyRecord() {
        org.mockito.Mockito.reset(submitAuthorizationService);
        when(submitAuthorizationService.authorize(any()))
                .thenThrow(new IllegalStateException("route process not authorized"));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(IllegalStateException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()));
        }

        verify(submitAuthorizationService).authorize(any());
        verify(feedbackService, never()).createFrontlineFeedback(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void shouldAuditEverySubmittedMaterialInsteadOfLegacyRootPayload() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        when(signatureService.record(org.mockito.ArgumentMatchers.argThat(s -> java.util.Objects.equals(s.actorId(), 9001L) && "SYSTEM_USER".equals(s.domain())), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
        stubValidLossReason();

        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        reqVO.getFeedbackPayload()
                .setSelectedDevice(null)
                .setDeviceParameterReadings(List.of());

        MesProFrontlineFeedbackSubmitRespVO respVO;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            respVO = MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO);
        }

        assertEquals(801L, respVO.getProcessPoolEventId());
        verify(submitAuthorizationService).authorize(any());
        verify(parameterAuditService, times(2)).resolveAndApplyMaterial(
                eq(reqVO), any(), any(), any(), any());
        verify(parameterAuditService, never()).resolveAndApply(reqVO);
    }

    @Test
    void shouldRejectLossQuantityGreaterThanOutputBeforeWritingAnyRecord() {
        MesProFrontlineFeedbackSubmitReqVO reqVO = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        reqVO.getMaterialDetails().get(0)
                .setOutputQuantity(new BigDecimal("10.000"))
                .setLossQuantity(new BigDecimal("11.000"));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(RuntimeException.class, () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, reqVO));
        }

        verify(submitAuthorizationService).authorize(any());
        verifyNoInteractions(feedbackService,  feedbackMaterialService,
                signatureService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    @Test
    void shouldRejectNegativeProductionQuantityBeforeWritingAnyRecord() {
        MesProFrontlineFeedbackSubmitReqVO negativeOutputReq = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        negativeOutputReq.getMaterialDetails().get(0)
                .setOutputQuantity(new BigDecimal("-1.000"))
                .setLossQuantity(BigDecimal.ZERO);
        MesProFrontlineFeedbackSubmitReqVO negativeLossReq = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        negativeLossReq.getMaterialDetails().get(0)
                .setOutputQuantity(new BigDecimal("10.000"))
                .setLossQuantity(new BigDecimal("-0.001"));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(RuntimeException.class, () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, negativeOutputReq));
            assertThrows(RuntimeException.class, () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, negativeLossReq));
        }

        verify(submitAuthorizationService, org.mockito.Mockito.times(2)).authorize(any());
        verifyNoInteractions(feedbackService,  feedbackMaterialService,
                signatureService);
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createSubmitEvent(any());
        org.mockito.Mockito.verify(processPoolSubmitEventService, org.mockito.Mockito.never()).createInitialAllocation(any(), any(), any());
    }

    private void stubValidLossReason() {
        org.mockito.Mockito.lenient().when(lossReasonValidator.requireSnapshotLossReasons(
                any(),
                eq(MesProFrontlineFeedbackSubmitTestData.buildSubmitReq().getFeedbackPayload().getLossDetails()),
                eq(new BigDecimal("2.500"))))
                .thenReturn(List.of(new MesFrontlineLossReasonSnapshot(8301L, "LOSS-001", "正常损耗")));
    }
}
