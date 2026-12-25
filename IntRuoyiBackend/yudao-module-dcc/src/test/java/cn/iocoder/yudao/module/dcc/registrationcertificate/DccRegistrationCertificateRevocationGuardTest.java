package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change.vo.DccRegistrationCertificateVoidReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateRevocationGuard;
import cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateRevocationGuardTest {
    private final SignatureAuthenticationApi auth = mock(SignatureAuthenticationApi.class);
    private final AdminUserApi users = mock(AdminUserApi.class);
    private final DccRegistrationCertificateRevocationGuard guard = new DccRegistrationCertificateRevocationGuard(auth, users);

    @Test void requiresTheCurrentUserAndSixDigits() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            assertThrows(ServiceException.class, () -> guard.verify(23L, "123456"));
            for (String invalid : new String[]{null, "", "12345", "1234567", "abcd12"}) {
                assertThrows(ServiceException.class, () -> guard.verify(22L, invalid));
            }
            verifyNoInteractions(auth, users);
        }
    }

    @Test void neverAcceptsPasswordModeEvenForNumericPasswords() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            when(auth.credentialType(22L)).thenReturn("PASSWORD");
            assertThrows(ServiceException.class, () -> guard.verify(22L, "123456"));
            verifyNoInteractions(users);
        }
    }

    @Test void failurePropagatesAndValidPinUsesTheCurrentAccount() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            when(auth.credentialType(22L)).thenReturn("PIN");
            doThrow(new ServiceException(400, "invalid")).when(users).reauthenticateForSignature(22L, "123457");
            assertThrows(ServiceException.class, () -> guard.verify(22L, "123457"));
            guard.verify(22L, "123456");
            verify(users).reauthenticateForSignature(22L, "123456");
        }
    }

    @Test void requestDoesNotExposePinToLoggingOrResponses() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var request = mapper.readValue("{\"signaturePin\":\"123456\"}", DccRegistrationCertificateVoidReqVO.class);
        assertEquals("123456", request.getSignaturePin());
        assertFalse(request.toString().contains("123456"));
        assertFalse(mapper.writeValueAsString(request).contains("123456"));
    }
}
