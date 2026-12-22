package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.reference.DccRegistrationCertificateFileReferenceServiceImpl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import java.sql.ResultSet;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateCeMaterialReferenceTest {
    @org.junit.jupiter.api.Test
    void appliedChangeRegistrationCertificateResolvesForPreviewWithinItsExistingCertificateScope() {
        var files = mock(DccRegistrationCertificateFileMapper.class);
        var versions = mock(DccRegistrationCertificateVersionMapper.class);
        var certificates = mock(DccRegistrationCertificateMapper.class);
        var jdbc = mock(JdbcTemplate.class);
        var service = new DccRegistrationCertificateFileReferenceServiceImpl(files, versions, certificates, jdbc);
        var file = DccRegistrationCertificateFileDO.builder().id(11L).ownerType("CHANGE").ownerId(21L)
                .infraFileId(31L).fileKind("REGISTRATION_CERTIFICATE").status("BOUND")
                .originalName("ce-change.pdf").build();
        file.setTenantId(10L);
        var version = DccRegistrationCertificateVersionDO.builder().id(41L).certificateId(51L)
                .versionNo(1).status("CURRENT").build();
        version.setTenantId(10L);
        var certificate = DccRegistrationCertificateDO.builder().id(51L).ownerCompanyId(61L).build();
        certificate.setTenantId(10L);
        when(files.selectById(11L)).thenReturn(file);
        when(versions.selectById(41L)).thenReturn(version);
        when(certificates.selectById(51L)).thenReturn(certificate);
        doReturn(41L).when(jdbc).query(anyString(), any(ResultSetExtractor.class), any(Object[].class));

        var reference = service.requireBoundByBusinessFileId(10L, 11L);

        assertEquals(31L, reference.infraFileId());
        assertEquals(51L, reference.certificateId());
        verify(jdbc).query(contains("status = 'APPLIED'"), any(ResultSetExtractor.class), eq(10L), eq(21L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION"})
    void ceContractAndQuotationFilesAreNotValidFileReferences(String kind) {
        var files = mock(DccRegistrationCertificateFileMapper.class);
        var versions = mock(DccRegistrationCertificateVersionMapper.class);
        var certificates = mock(DccRegistrationCertificateMapper.class);
        var service = new DccRegistrationCertificateFileReferenceServiceImpl(files, versions, certificates, mock(JdbcTemplate.class));
        var file = DccRegistrationCertificateFileDO.builder().id(1L).ownerType("VERSION").ownerId(2L)
                .infraFileId(3L).fileKind(kind).status("BOUND").originalName("material.pdf").build();
        file.setTenantId(10L);
        assertThrows(ServiceException.class, () -> service.requireBoundByBusinessFileId(10L, 1L));
        verify(versions, never()).selectById(anyLong());
        verify(certificates, never()).selectById(anyLong());
    }
}
