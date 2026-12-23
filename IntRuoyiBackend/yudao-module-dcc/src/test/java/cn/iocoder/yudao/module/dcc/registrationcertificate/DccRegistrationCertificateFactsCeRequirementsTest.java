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

    @Test void completeSingleCertificateCannotLoseItsRequiredFactsOnChange() {
        var before = valid("Class IIa");
        var changed = valid("Class IIa");
        changed.setProductNameEn(" ");
        assertThrows(ServiceException.class, () -> changed.validateChangeFrom(before));
        changed.setProductNameEn("Device");
        changed.setNotifiedBodyCode(null);
        assertThrows(ServiceException.class, () -> changed.validateChangeFrom(before));
        changed.setNotifiedBodyCode("2797");
        changed.setCeCertificates(List.of());
        assertThrows(ServiceException.class, () -> changed.validateChangeFrom(before));
        changed.setCeCertificates(List.of(certificate(null, " ")));
        assertThrows(ServiceException.class, () -> changed.validateChangeFrom(before));
        changed.setCeCertificates(List.of(certificate("EU_TD", "TD-1")));
        assertThrows(ServiceException.class, () -> changed.validateChangeFrom(before));
        changed.setCeCertificates(List.of(certificate(null, "NEW")));
        assertDoesNotThrow(() -> changed.validateChangeFrom(before));
    }

    @Test void changingCategoryRequiresMatchingRecordsInBothDirections() {
        var single = valid("Class IIa");
        var dual = valid("Class III");
        var changed = valid("Class IIa");
        changed.setClassification("Class III");
        assertThrows(ServiceException.class, () -> changed.validateChangeFrom(single));
        assertDoesNotThrow(() -> dual.validateChangeFrom(single));
        changed.setCeCertificates(dual.getCeCertificates());
        changed.setClassification("Class IIa");
        assertThrows(ServiceException.class, () -> changed.validateChangeFrom(dual));
        assertDoesNotThrow(() -> single.validateChangeFrom(dual));
    }

    @Test void unrelatedChangesPreserveHistoricalGapsButChangedFieldsAreValidated() {
        var before = valid("Class III");
        before.setProductNameEn(null);
        before.setNotifiedBodyCode("legacy");
        before.setCeCertificates(List.of(certificate(null, "old")));
        var next = DccRegistrationCertificateFacts.parse(before.toJson());
        next.setRemark("备注修正");
        assertDoesNotThrow(() -> next.validateChangeFrom(before));
        next.setNotifiedBodyCode("0000");
        assertThrows(ServiceException.class, () -> next.validateChangeFrom(before));
        next.setNotifiedBodyCode("0123");
        assertDoesNotThrow(() -> next.validateChangeFrom(before));
        next.setCeCertificates(List.of(certificate(null, "new")));
        assertThrows(ServiceException.class, () -> next.validateChangeFrom(before));
    }

    @Test void preserveOldSingleCertificateRevisionHistoryWithoutAllowingNewExtraRows() {
        var before = valid("Class I");
        before.setCeCertificates(List.of(certificate(null, "C1"), certificate(null, "C2")));
        var next = valid("Class I");
        next.setCeCertificates(List.of(certificate(null, "C1"), certificate(null, "C2A")));
        assertDoesNotThrow(() -> next.validateChangeFrom(before));
        assertThrows(ServiceException.class, next::validateCreation);
        next.setCeCertificates(List.of(certificate(null, "C1"), certificate(null, "C2A"), certificate(null, "C3")));
        assertThrows(ServiceException.class, () -> next.validateChangeFrom(before));
        before.setCeCertificates(null);
        next.setCeCertificates(null);
        next.setClassification("Class Is");
        assertDoesNotThrow(() -> next.validateChangeFrom(before));
        next.setClassification("Class III");
        assertThrows(ServiceException.class, () -> next.validateChangeFrom(before));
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
