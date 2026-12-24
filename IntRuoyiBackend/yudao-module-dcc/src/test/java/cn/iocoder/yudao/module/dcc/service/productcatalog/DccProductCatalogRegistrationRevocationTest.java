package cn.iocoder.yudao.module.dcc.service.productcatalog;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.controller.admin.productcatalog.vo.DccProductCatalogRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class DccProductCatalogRegistrationRevocationTest extends BaseMockitoUnitTest {
    @InjectMocks private DccProductCatalogRegistrationSyncService service;
    @Mock private DccRegistrationCertificateMapper certificateMapper;
    @Mock private DccRegistrationCertificateProductBindingService productBindings;

    private final DccProductCatalogRespVO row = new DccProductCatalogRespVO();

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(1L);
        row.setId(11L);
        row.setProjectCodeId(22L);
        row.setRegistrationCertificateId(33L);
        row.setRegistrationCertificateName("已撤销证");
        row.setRegistrationCertificateNumber("RC-33");
        row.setExpiryDate("2030-12-24");
        when(productBindings.currentCertificateIds(1L, 11L)).thenReturn(List.of());
        when(productBindings.containsProduct(1L, 33L, 11L)).thenReturn(true);
    }

    @AfterEach void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test void confirmedRelationPreservesProjectButDoesNotPublishRevokedCertificate() {
        var certificate = DccRegistrationCertificateDO.builder().id(33L).status("VOIDED").build();
        certificate.setTenantId(1L);
        when(certificateMapper.selectById(33L)).thenReturn(certificate);

        service.enrichCurrentCertificate(row);
        assertTrue(row.getRegistrationCertificates().isEmpty());
        assertEquals(22L, row.getProjectCodeId());
        assertNull(row.getRegistrationCertificateId());
        assertNull(row.getRegistrationCertificateNumber());
        assertNull(row.getRegistrationCertificateName());
        assertNull(row.getExpiryDate());
    }

    @Test void aForeignRevocationIsStillAnInvalidRelation() {
        var certificate = DccRegistrationCertificateDO.builder().id(33L).status("VOIDED").build();
        certificate.setTenantId(2L);
        when(certificateMapper.selectById(33L)).thenReturn(certificate);
        assertThrows(ServiceException.class, () -> service.enrichCurrentCertificate(row));
    }

    @Test void aMissingCertificateIsStillAnInvalidRelation() {
        assertThrows(ServiceException.class, () -> service.enrichCurrentCertificate(row));
    }
}
