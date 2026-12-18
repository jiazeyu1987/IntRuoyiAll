package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureAuthenticationFacade;
import cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationOutcome;
import cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.ESIGN_IDENTITY_BAD_CREDENTIALS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProductionLeaderEntryControllerTest {
    @Test
    void authenticatesOnlyTheCurrentUserAndRejectsBadCredentials() {
        var provider = mock(SignatureAuthenticationApi.class);
        when(provider.identityDomain()).thenReturn("SYSTEM_USER");
        when(provider.authenticate(any())).thenAnswer(invocation -> {
            SignatureAuthenticationRequest request = invocation.getArgument(0);
            assertEquals(7L, request.tenantId());
            assertEquals(12L, request.actorId());
            assertEquals(12L, request.operatorId());
            if (!"test-credential".equals(request.credential())) {
                return new SignatureAuthenticationOutcome(null, "BAD_CREDENTIALS");
            }
            return new SignatureAuthenticationOutcome(new AuthenticatedSigner(7L, "SYSTEM_USER", 12L, 12L,
                    UUID.randomUUID().toString(), 1L, request.requestIdentity()), null);
        });
        var controller = new MesProductionLeaderEntryController(
                new ElectronicSignatureAuthenticationFacade(List.of(provider)));
        try (var login = mockStatic(SecurityFrameworkUtils.class); var tenant = mockStatic(TenantContextHolder.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(12L);
            tenant.when(TenantContextHolder::getRequiredTenantId).thenReturn(7L);
            var error = assertThrows(ServiceException.class, () -> controller.verify(
                    new MesProductionLeaderEntryController.EntryRequest("invalid")));
            assertEquals(ESIGN_IDENTITY_BAD_CREDENTIALS.getCode(), error.getCode());
            var valid = new MesProductionLeaderEntryController.EntryRequest("test-credential");
            assertFalse(valid.toString().contains(valid.signaturePassword()));
            assertTrue(controller.verify(valid).getCheckedData());
            verify(provider, times(2)).authenticate(any());
        }
    }
}
