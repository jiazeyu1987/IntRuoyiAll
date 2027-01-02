package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.MesProFeedbackService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitAuthorizationService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.ActiveOrderSnapshotResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProFrontlineFeedbackSubmitRollbackTest {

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
        MesProFrontlineFeedbackSubmitTestData.stubActiveOrderSnapshot(activeOrderSnapshotResolver);
        org.mockito.Mockito.lenient().when(parameterAuditService.resolveAndApply(any()))
                .thenReturn(MesFrontlineParameterAuditResult.empty());
        org.mockito.Mockito.lenient().when(parameterAuditService.resolveAndApplyMaterial(
                        any(), any(), any(), any(), any()))
                .thenReturn(MesFrontlineParameterAuditResult.empty());
        org.mockito.Mockito.lenient().when(signatureService.record(any(), any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext.class)))
                .thenReturn(4001L);
    }

    @Test
    void submitShouldDeclareRollbackForAnyException() throws NoSuchMethodException {
        Method submit = MesProFrontlineFeedbackSubmitServiceImpl.class
                .getMethod("submitAuthenticated", cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitReqVO.class, cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner.class);

        Transactional transactional = submit.getAnnotation(Transactional.class);
        assertNotNull(transactional);
        assertArrayEquals(new Class[]{Exception.class}, transactional.rollbackFor());
        assertEquals(Isolation.READ_COMMITTED, transactional.isolation());
    }

    @Test
    void shouldPropagateProcessPoolFailureToTriggerTransactionRollback() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any()))
                .thenThrow(new IllegalStateException("F1 process pool event service missing"));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(IllegalStateException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()));
        }

        verify(feedbackService).createFrontlineFeedback(any());
        verify(feedbackService).submitFeedback(501L);
        verify(feedbackMaterialService).createMaterials(any());
        verify(processPoolSubmitEventService).createSubmitEvent(any());
    }

    @Test
    void shouldPropagateUnifiedGxpAuditFailureToTriggerTransactionRollback() {
        when(processPoolSubmitEventService.findExistingSubmitEvent(any())).thenReturn(Optional.empty());
        when(feedbackService.createFrontlineFeedback(any())).thenReturn(501L);
        when(processPoolSubmitEventService.createSubmitEvent(any())).thenReturn(801L);
        doThrow(new IllegalStateException("GxP audit append failed"))
                .when(gxpAuditService).append(any());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            assertThrows(IllegalStateException.class,
                    () -> MesProFrontlineFeedbackSubmitSnapshotTestSupport.submit(submitService, MesProFrontlineFeedbackSubmitTestData.buildSubmitReq()));
        }

        verify(feedbackService).createFrontlineFeedback(any());
        verify(feedbackService).submitFeedback(501L);
        verify(feedbackMaterialService).createMaterials(any());
        verify(processPoolSubmitEventService).createSubmitEvent(any());
        verify(gxpAuditService).append(any());
    }
}
