package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.historicalimport.DccRegistrationCertificateHistoricalImportController;
import org.junit.jupiter.api.Test;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateWorkbookPermissionTest {
    @Test
    void eitherRegistrationRoleCanImportWithoutIndividualMenuPermissions() throws Exception {
        assertTrue(authorized(Set.of("dcc_registration_certificate_upload"), false));
        assertTrue(authorized(Set.of("dcc_registration_certificate_approver"), false));
        assertTrue(authorized(Set.of("dcc_registration_certificate_upload", "dcc_registration_certificate_approver"), false));
    }

    @Test
    void unrelatedRolesAndHistoricalImportPermissionAloneCannotImport() throws Exception {
        assertFalse(authorized(Set.of(), false));
        assertFalse(authorized(Set.of("tenant_admin"), false));
        assertFalse(authorized(Set.of("dcc_registration_certificate_historical_import"), true));
    }

    @Test
    void superAdministratorRetainsImportAccess() throws Exception {
        assertTrue(authorized(Set.of("super_admin"), false));
    }

    private boolean authorized(Set<String> roles, boolean individualPermissions) throws Exception {
        var security = mock(SecurityFrameworkService.class);
        when(security.hasAnyRoles(any(String[].class))).thenAnswer(invocation ->
                Arrays.stream(invocation.getArguments()).anyMatch(roles::contains));
        when(security.hasPermission(anyString())).thenReturn(individualPermissions);
        var expression = DccRegistrationCertificateHistoricalImportController.class
                .getMethod("importWorkbook", MultipartFile.class).getAnnotation(PreAuthorize.class).value();
        var context = new StandardEvaluationContext();
        context.setBeanResolver((evaluationContext, name) -> {
            if (!"ss".equals(name)) throw new IllegalArgumentException(name);
            return security;
        });
        return Boolean.TRUE.equals(new SpelExpressionParser().parseExpression(expression).getValue(context, Boolean.class));
    }
}
