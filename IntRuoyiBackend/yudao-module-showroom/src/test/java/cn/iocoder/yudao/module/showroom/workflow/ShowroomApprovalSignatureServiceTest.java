package cn.iocoder.yudao.module.showroom.workflow;

import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.showroom.workflow.service.ShowroomApprovalSignatureService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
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
        when(signatures.sign(any())).thenReturn(new ElectronicSignatureResult(
                91L, "VALID", java.time.LocalDateTime.now(), "time", "PUBLICITY", "c", "e", "SHA-256", "v1"));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(300L);
            signatureService.recordSignedDecision(902L, "PUBLICITY", "APPROVE", 300L, "123456", "企宣通过");
        }
        var captor = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(signatures).sign(captor.capture());
        assertEquals("902", captor.getValue().subjectId());
        assertEquals("PUBLICITY", captor.getValue().expectedSubjectVersion());
        assertEquals("APPROVE", captor.getValue().actionCode());
        assertEquals("企宣通过", captor.getValue().reason());
    }
}
