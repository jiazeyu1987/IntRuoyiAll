package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.reference.DccRegistrationCertificateFileReferenceServiceImpl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateCeMaterialReferenceTest {
    @ParameterizedTest
    @ValueSource(strings = {"CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION"})
    void exactBoundCeMaterialResolvesAndRejectsCrossTenantAndStagedFiles(String kind) {
        var files = mock(DccRegistrationCertificateFileMapper.class);
        var versions = mock(DccRegistrationCertificateVersionMapper.class);
        var certificates = mock(DccRegistrationCertificateMapper.class);
        var service = new DccRegistrationCertificateFileReferenceServiceImpl(files, versions, certificates, mock(JdbcTemplate.class));
        var file = DccRegistrationCertificateFileDO.builder().id(1L).ownerType("VERSION").ownerId(2L)
                .infraFileId(3L).fileKind(kind).status("BOUND").originalName("material.pdf").build();
        file.setTenantId(10L);
        var version = DccRegistrationCertificateVersionDO.builder().id(2L).certificateId(4L).versionNo(1).status("CURRENT").build();
        version.setTenantId(10L);
        var certificate = DccRegistrationCertificateDO.builder().id(4L).ownerCompanyId(5L).build();
        certificate.setTenantId(10L);
        when(files.selectById(1L)).thenReturn(file);
        when(versions.selectById(2L)).thenReturn(version);
        when(certificates.selectById(4L)).thenReturn(certificate);
        assertEquals(3L, service.requireBoundByBusinessFileId(10L, 1L).infraFileId());
        assertThrows(ServiceException.class, () -> service.requireBoundByBusinessFileId(11L, 1L));
        file.setStatus("STAGED");
        assertThrows(ServiceException.class, () -> service.requireBoundByBusinessFileId(10L, 1L));
    }
}
