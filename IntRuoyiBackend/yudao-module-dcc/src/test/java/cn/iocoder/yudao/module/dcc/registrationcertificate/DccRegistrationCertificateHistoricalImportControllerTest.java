package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.historicalimport.DccRegistrationCertificateHistoricalImportController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query.DccRegistrationCertificateExportController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.export.DccRegistrationCertificateExportService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DccRegistrationCertificateHistoricalImportControllerTest {

    @Test
    void workbookImportRequiresDedicatedManagerPermissionAndHistoryListKeepsExistingPermission() throws Exception {
        var importPermission = DccRegistrationCertificateHistoricalImportController.class
                .getMethod("importWorkbook", org.springframework.web.multipart.MultipartFile.class)
                .getAnnotation(PreAuthorize.class);
        var historyPermission = DccRegistrationCertificateHistoricalImportController.class
                .getMethod("getHistoricalImportPage",
                        cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.historicalimport.vo.DccRegistrationCertificateHistoricalImportPageReqVO.class)
                .getAnnotation(PreAuthorize.class);

        assertEquals("@ss.hasPermission('dcc:registration-certificate:historical-import:workbook') and @ss.hasRole('dcc_registration_certificate_approver')",
                importPermission.value());
        assertEquals("@ss.hasPermission('dcc:registration-certificate:historical-import')",
                historyPermission.value());
    }

    @Test
    void everyWorkbookExportEndpointRequiresManagerRoleAndExportPermission() throws Exception {
        assertExportPermission("preview", DccRegistrationCertificateExportController.class.getMethod(
                "preview", DccRegistrationCertificateExportService.Scope.class));
        assertExportPermission("generate", DccRegistrationCertificateExportController.class.getMethod(
                "generate", DccRegistrationCertificateExportController.Generate.class,
                jakarta.servlet.http.HttpServletResponse.class));
        assertExportPermission("status", DccRegistrationCertificateExportController.class.getMethod(
                "status", String.class));
        assertExportPermission("download", DccRegistrationCertificateExportController.class.getMethod(
                "download", String.class, jakarta.servlet.http.HttpServletResponse.class));
    }

    private static void assertExportPermission(String method, java.lang.reflect.Method endpoint) {
        var permission = endpoint.getAnnotation(PreAuthorize.class);
        assertEquals("@ss.hasPermission('dcc:registration-certificate:export') and "
                + "@ss.hasRole('dcc_registration_certificate_approver')", permission.value(), method);
    }
}
