package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffOwnerResolver;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderScopeService;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesProductionCorrectionSignatureSettingsTest {
    @Mock private MesProProcessPoolEventMapper events;
    @Mock private MesProcessPoolSubmissionReviewMapper reviews;
    @Mock private MesActiveOrderHandoffOwnerResolver owners;
    @Mock private MesActiveOrderHandoffService handoffs;
    @Mock private MesTeamLeaderScopeService scope;
    @Mock private SystemSignatureAuthenticationService provider;
    private MesProcessPoolProductionReportCorrectionService service;
    private MesProProcessPoolEventDO event;
    private MesProcessPoolSubmissionReviewDO rejected;

    @BeforeEach
    void setUp() {
        service = new MesProcessPoolProductionReportCorrectionService(
                events, null, null, null, null, null, null, scope, null);
        ReflectionTestUtils.setField(service, "submissionReviews", reviews);
        ReflectionTestUtils.setField(service, "handoffOwners", owners);
        ReflectionTestUtils.setField(service, "handoffService", handoffs);
        ReflectionTestUtils.setField(service, "systemSigners", provider);
        event = new MesProProcessPoolEventDO().setId(176L)
                .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .setActualEmployeeId(964L).setRawPayload("{\"activeOrderId\":413}");
        rejected = MesProcessPoolSubmissionReviewDO.builder().id(91L).eventId(176L)
                .leaderUserId(3001L).leaderType("PRODUCTION").reviewStatus("REJECTED").build();
    }

    private void systemEvent(MesProcessPoolSubmissionReviewDO review) {
        when(events.selectById(176L)).thenReturn(event);
        when(reviews.selectLatestByEventId(176L)).thenReturn(review);
        when(owners.submissionIdentity(event)).thenReturn(
                new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("SYSTEM_USER", 964L, 21L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PASSWORD", "PIN"})
    void returnedEmployeeMethodUsesEventSignerAndExistingLeaderAuthorization(String method) {
        systemEvent(rejected);
        when(provider.credentialType(964L)).thenReturn(method);

        assertEquals(method, service.getCorrectionSignatureSettings(176L, 3001L).credentialType());

        verify(scope).assertCanAccessEmployee(3001L, "PRODUCTION", 964L);
        verify(handoffs).requireProductionLeaderReturn(event, rejected, 3001L);
        verify(provider, never()).credentialType(3001L);
        verify(events).selectById(176L);
        verify(reviews).selectLatestByEventId(176L);
        verify(owners).submissionIdentity(event);
        verifyNoMoreInteractions(events, reviews, owners, scope, handoffs);
    }

    @Test
    void temporaryEmployeeReturnStillUsesActualLeaderSigner() {
        when(events.selectById(176L)).thenReturn(event);
        when(reviews.selectLatestByEventId(176L)).thenReturn(rejected);
        when(owners.submissionIdentity(event)).thenReturn(
                new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("MES_EMPLOYEE_PROFILE", 964L, 21L));
        when(owners.profileProductionLeader(event)).thenReturn(3001L);
        when(provider.credentialType(3001L)).thenReturn("PIN");

        assertEquals("PIN", service.getCorrectionSignatureSettings(176L, 3001L).credentialType());

        verify(provider, never()).credentialType(964L);
        verifyNoInteractions(scope, handoffs);
    }

    @Test
    void ordinarySystemEmployeeCorrectionStillUsesCurrentActor() {
        systemEvent(null);
        when(provider.credentialType(3001L)).thenReturn("PIN");
        assertEquals("PIN", service.getCorrectionSignatureSettings(176L, 3001L).credentialType());
        verify(provider, never()).credentialType(964L);
        verifyNoInteractions(handoffs);
    }

    @Test
    void inaccessibleEmployeeCannotExposeSignatureMethod() {
        systemEvent(rejected);
        doThrow(new IllegalStateException("outside existing leader scope"))
                .when(scope).assertCanAccessEmployee(3001L, "PRODUCTION", 964L);
        assertThrows(IllegalStateException.class, () -> service.getCorrectionSignatureSettings(176L, 3001L));
        verifyNoInteractions(handoffs, provider);
    }

    @Test
    void invalidOriginalReturnCannotExposeSignatureMethod() {
        systemEvent(rejected);
        when(handoffs.requireProductionLeaderReturn(event, rejected, 3001L))
                .thenThrow(new IllegalStateException("return belongs to another leader"));
        assertThrows(IllegalStateException.class, () -> service.getCorrectionSignatureSettings(176L, 3001L));
        verifyNoInteractions(provider);
    }

    @Test
    void approvedCorrectionRequiresOriginalReviewLeader() {
        when(events.selectById(176L)).thenReturn(event);
        rejected.setReviewStatus("APPROVED").setLeaderUserId(3002L);
        when(reviews.selectLatestByEventId(176L)).thenReturn(rejected);
        assertThrows(ServiceException.class, () -> service.getCorrectionSignatureSettings(176L, 3001L));
        verifyNoInteractions(owners, scope, handoffs, provider);
    }

    @Test
    void missingOrNonProductionEventCannotExposeSignatureMethod() {
        assertThrows(ServiceException.class, () -> service.getCorrectionSignatureSettings(176L, 3001L));
        when(events.selectById(176L)).thenReturn(event.setEventType("PQC_SUBMIT"));
        assertThrows(ServiceException.class, () -> service.getCorrectionSignatureSettings(176L, 3001L));
        verifyNoInteractions(reviews, owners, scope, handoffs, provider);
    }

    @Test
    void originalSignerSettingsFailureDoesNotReadLeaderSettings() {
        systemEvent(rejected);
        when(provider.credentialType(964L)).thenThrow(new IllegalStateException("employee settings unavailable"));
        assertThrows(IllegalStateException.class, () -> service.getCorrectionSignatureSettings(176L, 3001L));
        verify(provider, never()).credentialType(3001L);
    }
}
