package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDeliveryServiceImpl;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDate;
import java.lang.reflect.InvocationTargetException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateCeFileNameTest {
    @ParameterizedTest
    @ValueSource(strings = {"productName", "certificateNo"})
    void missingRequiredCeNameFieldFailsExplicitly(String missing) {
        var failure = assertThrows(InvocationTargetException.class, () -> buildCeName(
                "productName".equals(missing) ? " " : "ProductA",
                "certificateNo".equals(missing) ? " " : "CE-001", "HISTORICAL-CODE"));
        assertInstanceOf(cn.iocoder.yudao.framework.common.exception.ServiceException.class, failure.getCause());
        assertTrue(failure.getCause().getMessage().contains("productName".equals(missing) ? "产品名称" : "CE号"));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.NullSource
    @ValueSource(strings = {" ", "HISTORICAL-CODE"})
    void ceNameUsesStatedNameAndNumberIndependentlyOfLegacyProductCode(String productCode) throws Exception {
        var result = buildCeName("ProductA", "CE-001", productCode);
        var name = result.getClass().getDeclaredMethod("value");
        name.setAccessible(true);
        assertEquals("ProductA_20260304_CE-001.pdf", name.invoke(result));
    }

    private Object buildCeName(String productName, String number, String productCode) throws Exception {
        var clock = mock(DccRegistrationCertificateBusinessClock.class);
        when(clock.businessDate()).thenReturn(LocalDate.of(2026, 12, 10));
        var service = new DccRegistrationCertificateFileDeliveryServiceImpl(
                mock(cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService.class),
                mock(cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper.class),
                mock(cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper.class),
                mock(cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper.class),
                mock(cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper.class),
                mock(cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessAuditMapper.class),
                mock(cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService.class),
                mock(cn.iocoder.yudao.module.infra.service.file.FileService.class), clock,
                mock(org.springframework.transaction.PlatformTransactionManager.class), mock(org.springframework.jdbc.core.JdbcTemplate.class));
        var facts = new DccRegistrationCertificateFacts();
        facts.setCertificateType("CE");
        facts.setApprovalDate(LocalDate.of(2026, 3, 4));
        facts.setExpiryDate(LocalDate.of(2030, 1, 1));
        facts.setProductCode(productCode);
        var revision = new DccRegistrationCertificateFacts.CeCertificate();
        revision.setCertificateNo(number);
        facts.setCeCertificates(java.util.List.of(revision));
        var snapshot = new DccRegistrationCertificateSnapshotDO();
        snapshot.setProductName(productName);
        snapshot.setFactsJson(facts.toJson());
        var file = new DccRegistrationCertificateFileDO();
        file.setOwnerType("VERSION"); file.setFileKind("REGISTRATION_CERTIFICATE"); file.setOriginalName("original.pdf");
        var method = service.getClass().getDeclaredMethod("buildFileName", DccProjectCodeDO.class,
                DccRegistrationCertificateDO.class, DccRegistrationCertificateVersionDO.class,
                DccRegistrationCertificateSnapshotDO.class, DccRegistrationCertificateFileDO.class, boolean.class);
        method.setAccessible(true);
        return method.invoke(service, null, new DccRegistrationCertificateDO(),
                new DccRegistrationCertificateVersionDO(), snapshot, file, false);
    }
}
