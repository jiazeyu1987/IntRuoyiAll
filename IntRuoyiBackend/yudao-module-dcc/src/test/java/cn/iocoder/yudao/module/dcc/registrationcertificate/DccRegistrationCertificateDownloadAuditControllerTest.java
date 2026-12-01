package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.audit.DccRegistrationCertificateDownloadAuditController;
import cn.iocoder.yudao.module.system.controller.admin.logger.OperateLogController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessAuditMapper;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateDownloadAuditControllerTest {
    @Test
    void missingTenantFailsBeforeAnyDatabaseRead() {
        TenantContextHolder.clear();
        var controller = new DccRegistrationCertificateDownloadAuditController();
        var mapper = mock(DccRegistrationCertificateAccessAuditMapper.class);
        ReflectionTestUtils.setField(controller, "mapper", mapper);
        var exception = assertThrows(NullPointerException.class, () -> controller
                .page(new DccRegistrationCertificateDownloadAuditController.Query()));
        assertTrue(exception.getMessage().contains("TenantContextHolder"));
        verifyNoInteractions(mapper);
    }
    @Test
    void usesSameAuditRoleAndPermissionBoundaryAsUnifiedLog() throws Exception {
        String expected = OperateLogController.class.getMethod("getOperateLog", Long.class)
                .getAnnotation(PreAuthorize.class).value();
        assertEquals(expected, DccRegistrationCertificateDownloadAuditController.class
                .getMethod("page", DccRegistrationCertificateDownloadAuditController.Query.class)
                .getAnnotation(PreAuthorize.class).value());
    }
}
