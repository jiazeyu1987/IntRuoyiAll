package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.historicalimport.DccRegistrationCertificateHistoricalImportController;
import org.junit.jupiter.api.Test;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateWorkbookPermissionTest {
    @Test
    void managerMustAlsoHaveDedicatedImportPermission() throws Exception {
        assertTrue(authorized(Set.of("dcc_registration_certificate_approver"), true));
        assertFalse(authorized(Set.of("dcc_registration_certificate_approver"), false));
        assertTrue(authorized(Set.of("dcc_registration_certificate_upload", "dcc_registration_certificate_approver"), true));
    }

    @Test
    void employeeVisitorAndLegacyUploadRoleCannotImportEvenWithMenuPermission() throws Exception {
        assertFalse(authorized(Set.of(), false));
        assertFalse(authorized(Set.of(), true));
        assertFalse(authorized(Set.of("dcc_registration_certificate_employee"), true));
        assertFalse(authorized(Set.of("dcc_registration_certificate_visitor"), true));
        assertFalse(authorized(Set.of("dcc_registration_certificate_upload"), true));
        assertFalse(authorized(Set.of("tenant_admin"), false));
        assertFalse(authorized(Set.of("dcc_registration_certificate_historical_import"), true));
    }

    @Test
    void administratorWithoutRegistrationManagerRoleCannotImport() throws Exception {
        assertFalse(authorized(Set.of("super_admin"), true));
        assertFalse(authorized(Set.of("tenant_admin"), true));
    }

    @Test
    void exportsRequireManagerWhileFileDownloadAdmitsPermissionedApplicants() {
        var exportController = cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query.DccRegistrationCertificateExportController.class;
        int checked = 0;
        for (var method : exportController.getDeclaredMethods()) {
            var authorization = method.getAnnotation(PreAuthorize.class);
            if (authorization == null) continue;
            assertManagerOnly(authorization.value());
            checked++;
        }
        assertEquals(4, checked, "preview, generate, status and file retrieval all need the guard");
        var fileController = cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.file.DccRegistrationCertificateFilePreviewController.class;
        var download = java.util.Arrays.stream(fileController.getDeclaredMethods())
                .filter(method -> method.getName().equals("downloadFile")).findFirst().orElseThrow();
        String expression = download.getAnnotation(PreAuthorize.class).value();
        assertTrue(expression.contains("dcc:registration-certificate:access-request:create"));
        assertTrue(expression.contains("dcc:registration-certificate:access-request:approve"));
        // The HTTP entry admits applicants; delivery still checks the exact file grant.
        for (String role : Set.of("dcc_registration_certificate_approver", "dcc_registration_certificate_upload", "dcc_registration_certificate_visitor", "super_admin", "tenant_admin")) {
            assertTrue(evaluate(expression, Set.of(role), true));
            assertFalse(evaluate(expression, Set.of(role), false));
        }
    }

    private void assertManagerOnly(String expression) {
        assertTrue(evaluate(expression, Set.of("dcc_registration_certificate_approver"), true));
        assertFalse(evaluate(expression, Set.of("dcc_registration_certificate_approver"), false));
        for (String role : Set.of("dcc_registration_certificate_upload", "dcc_registration_certificate_visitor", "super_admin", "tenant_admin")) {
            assertFalse(evaluate(expression, Set.of(role), true), role);
        }
    }

    @Test
    void formalProductChangesRequireTheManagerRoleAtTheHttpBoundary() throws Exception {
        var controller=cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.DccRegistrationCertificateProductController.class;
        var method=controller.getMethod("add",Long.class,
                cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.DccRegistrationCertificateProductController.AddProducts.class);
        assertManagerOnly(method.getAnnotation(PreAuthorize.class).value());
    }

    private boolean authorized(Set<String> roles, boolean individualPermissions) throws Exception {
        var expression = DccRegistrationCertificateHistoricalImportController.class
                .getMethod("importWorkbook", MultipartFile.class).getAnnotation(PreAuthorize.class).value();
        return evaluate(expression, roles, individualPermissions);
    }

    private boolean evaluate(String expression, Set<String> roles, boolean individualPermissions) {
        var security = mock(SecurityFrameworkService.class);
        when(security.hasRole(anyString())).thenAnswer(invocation -> roles.contains(invocation.getArgument(0)));
        when(security.hasPermission(anyString())).thenReturn(individualPermissions);
        when(security.hasAnyPermissions(any(String[].class))).thenReturn(individualPermissions);
        var context = new StandardEvaluationContext();
        context.setBeanResolver((evaluationContext, name) -> {
            if (!"ss".equals(name)) throw new IllegalArgumentException(name);
            return security;
        });
        return Boolean.TRUE.equals(new SpelExpressionParser().parseExpression(expression).getValue(context, Boolean.class));
    }
}
