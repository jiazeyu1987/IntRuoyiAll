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
