package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.file.DccRegistrationCertificateFilePreviewController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDeliveryService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDownloadResult;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateCeFileNameTest {
    @ParameterizedTest
    @ValueSource(strings = {"CE 附件; 说明书 (1).PDF", "DOC+原件 100%25.PdF", "原文件.2026.12.22.docx"})
    void responsePreservesUploadNameAndBytes(String original) {
        var delivery = mock(DccRegistrationCertificateFileDeliveryService.class);
        var controller = new DccRegistrationCertificateFilePreviewController(null, delivery, null, null);
        byte[] bytes = {0, 13, 10, -1};
        when(delivery.download(eq(1L), eq(99L), eq(33L), eq("ce"), any()))
                .thenReturn(new DccRegistrationCertificateFileDownloadResult(
                        original, "application/octet-stream", bytes, 1L, 33L));
        TenantContextHolder.setTenantId(1L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            var request = new MockHttpServletRequest();
            request.addHeader("User-Agent", "JUnit");
            var response = controller.downloadFile(33L, "ce", request);
            assertEquals(original, response.getHeaders().getContentDisposition().getFilename());
            assertArrayEquals(bytes, response.getBody());
        } finally {
            TenantContextHolder.clear();
        }
    }
}
