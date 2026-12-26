package cn.iocoder.yudao.module.showroom.workflow;

import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.showroom.workflow.service.ShowroomApprovalSignatureService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomChangeRequestSignatureMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShowroomApprovalSignatureServiceTest {

    @Mock private GxpAuditService audit;
    @Mock private ShowroomChangeRequestSignatureMapper signatureRecords;

    @org.junit.jupiter.api.BeforeEach
    void attachTenant() {
        TenantContextHolder.setTenantId(122L);
        // Mockito constructor injection does not also populate the service's @Resource fields.
        org.springframework.test.util.ReflectionTestUtils.setField(signatureService, "audit", audit);
        org.springframework.test.util.ReflectionTestUtils.setField(signatureService, "signatureRecords", signatureRecords);
    }

    @org.junit.jupiter.api.AfterEach
    void clearTenant() { TenantContextHolder.clear(); }

    @Mock
    private ElectronicSignatureService signatures;
    @Mock
    private DccElectronicSignatureAuthorizationService authorizationService;


    @InjectMocks
    private ShowroomApprovalSignatureService signatureService;

    @Test
    void signShouldFailWhenElectronicSignatureNotAuthorized() {
        when(authorizationService.isElectronicSignatureEnabled(200L)).thenReturn(false);

        assertThrows(IllegalStateException.class, () -> signatureService.recordSignedDecision(
                900L, "SUPERVISOR", "APPROVE", 200L, "111111", "主管通过"));
    }

    @Test
    void cannotSignForAnotherAccount() {
        when(authorizationService.isElectronicSignatureEnabled(200L)).thenReturn(true);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(201L);
            assertThrows(IllegalStateException.class, () -> signatureService.recordSignedDecision(
                    901L, "SUPERVISOR", "REJECT", 200L, "invalid", "驳回"));
            verifyNoInteractions(signatures);
        }
    }

    @Test
    void invalidCredentialStopsWorkflow() {
        when(authorizationService.isElectronicSignatureEnabled(200L)).thenReturn(true);
        when(signatures.sign(any())).thenThrow(new IllegalArgumentException("invalid"));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(200L);
            assertThrows(IllegalArgumentException.class, () -> signatureService.recordSignedDecision(
                    901L, "SUPERVISOR", "REJECT", 200L, "invalid", "驳回"));
        }
    }

    @Test
    void recordDecisionThroughUnifiedSignatureService() {
        when(authorizationService.isElectronicSignatureEnabled(300L)).thenReturn(true);
        when(signatureRecords.selectDecisionForUpdate(122L, "SHOWROOM|902|PUBLICITY|300")).thenReturn(null);
        when(signatures.sign(any())).thenReturn(new ElectronicSignatureResult(
                91L, "VALID", java.time.LocalDateTime.now(), null, "time", "PUBLICITY", "c", "e", "SHA-256", "v1"));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(300L);
            org.junit.jupiter.api.Assertions.assertFalse(signatureService.recordSignedDecision(
                    902L, "PUBLICITY", "APPROVE", 300L, " valid password ", "企宣通过"));
        }
        var captor = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(signatures).sign(captor.capture());
        assertEquals("902", captor.getValue().subjectId());
        assertEquals("PUBLICITY", captor.getValue().expectedSubjectVersion());
        assertEquals("APPROVE", captor.getValue().actionCode());
        assertEquals("企宣通过", captor.getValue().reason());
        assertEquals(" valid password ", captor.getValue().credential());
    }

    @Test
    void committedRetryStillValidatesTheOriginalCommandBeforeReturningTheReceipt() {
        when(authorizationService.isElectronicSignatureEnabled(300L)).thenReturn(true);
        when(signatureRecords.selectDecisionForUpdate(122L, "SHOWROOM|902|PUBLICITY|300")).thenReturn(91L);
        when(signatures.sign(any())).thenReturn(new ElectronicSignatureResult(
                91L, "VALID", java.time.LocalDateTime.now(), null, "time", "PUBLICITY", "c", "e", "SHA-256", "v1"));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(300L);
            org.junit.jupiter.api.Assertions.assertTrue(signatureService.recordSignedDecision(
                    902L, "PUBLICITY", "APPROVE", 300L, " valid password ", "企宣通过"));
        }
        var order = org.mockito.Mockito.inOrder(audit, authorizationService, signatureRecords, signatures);
        order.verify(audit).acquireLedgerLock();
        order.verify(authorizationService).isElectronicSignatureEnabled(300L);
        order.verify(signatureRecords).selectDecisionForUpdate(122L, "SHOWROOM|902|PUBLICITY|300");
        order.verify(signatures).sign(any());
    }

    @Test
    void changedRetryIsNeverAcceptedMerelyBecauseAReceiptExists() {
        when(authorizationService.isElectronicSignatureEnabled(300L)).thenReturn(true);
        when(signatureRecords.selectDecisionForUpdate(122L, "SHOWROOM|902|PUBLICITY|300")).thenReturn(91L);
        var mismatch = new IllegalArgumentException("request content differs");
        when(signatures.sign(any())).thenThrow(mismatch);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(300L);
            org.junit.jupiter.api.Assertions.assertSame(mismatch, assertThrows(IllegalArgumentException.class,
                    () -> signatureService.recordSignedDecision(902L, "PUBLICITY", "APPROVE", 300L,
                            " valid password ", "修改后的意见")));
        }
        verify(signatures).sign(any());
    }
}
