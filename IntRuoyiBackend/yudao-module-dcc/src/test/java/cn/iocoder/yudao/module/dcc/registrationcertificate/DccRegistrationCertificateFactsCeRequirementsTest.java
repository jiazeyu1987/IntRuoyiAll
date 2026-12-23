package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateFactsCeRequirementsTest {
    @ParameterizedTest
    @ValueSource(strings = {"Class I", "Class Is", "Class Im", "Class Ir", "Class IIa", "Class IIb"})
    void requiresOneNumberedCertificateWithOptionalIssueDate(String classification) {
        var facts = valid(classification);
        assertDoesNotThrow(facts::validateCreation);
        facts.setCeCertificates(List.of());
        assertThrows(ServiceException.class, facts::validateCreation);
        facts.setCeCertificates(List.of(certificate(null, "")));
        assertThrows(ServiceException.class, facts::validateCreation);
    }

    @Test void classThreeRequiresBothTypesAndAllowsSameRevisionAndNoIssueDates() {
        var facts = valid("Class III");
        assertDoesNotThrow(facts::validateCreation);
        facts.setCeCertificates(List.of(certificate("EU_QMS", "QMS-1")));
        assertThrows(ServiceException.class, facts::validateCreation);
        facts.setCeCertificates(List.of(certificate("EU_QMS", "QMS-1"), certificate("EU_QMS", "QMS-2")));
        assertThrows(ServiceException.class, facts::validateCreation);
        facts.setCeCertificates(List.of(certificate("EU_QMS", "QMS-1"), certificate("EU_TD", "")));
        assertThrows(ServiceException.class, facts::validateCreation);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0123", "2797", "2764"})
    void acceptsOnlySupportedNotifiedBodies(String code) {
        var facts = valid("Class IIa");
        facts.setNotifiedBodyCode(code);
        assertDoesNotThrow(facts::validateCreation);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "123", "0000", "0124"})
    void rejectsMissingOrUnsupportedNotifiedBody(String code) {
        var facts = valid("Class IIa");
        facts.setNotifiedBodyCode(code);
        assertThrows(ServiceException.class, facts::validateCreation);
    }

    @Test void englishProductNameIsRequired() {
        var facts = valid("Class IIa");
        facts.setProductNameEn(null);
        assertThrows(ServiceException.class, facts::validateCreation);
        facts.setProductNameEn("  ");
        assertThrows(ServiceException.class, facts::validateCreation);
    }

    private static DccRegistrationCertificateFacts valid(String classification) {
        var facts = new DccRegistrationCertificateFacts();
        facts.setCertificateType("CE");
        facts.setOwnProduct(false);
        facts.setClassification(classification);
        facts.setProductNameEn("Test medical device");
        facts.setNotifiedBodyCode("0123");
        facts.setApprovalDate(LocalDate.of(2026, 1, 1));
        facts.setExpiryDate(LocalDate.of(2030, 1, 1));
        facts.setCeCertificates("Class III".equals(classification)
                ? List.of(certificate("EU_QMS", "QMS-1"), certificate("EU_TD", "TD-1"))
                : List.of(certificate(null, "CE-1")));
        return facts;
    }

    private static DccRegistrationCertificateFacts.CeCertificate certificate(String type, String number) {
        var certificate = new DccRegistrationCertificateFacts.CeCertificate();
        certificate.setCertificateType(type);
        certificate.setCertificateNo(number);
        certificate.setRevision("Rev.00");
        return certificate;
    }
}
