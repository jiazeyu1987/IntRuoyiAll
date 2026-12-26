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
    @ValueSource(strings = {"Class I", "Class Is", "Class Im", "Class Ir", "Class IIa", "Class IIb"})
    void acceptsFurtherRevisionsOfTheSingleCertificate(String classification) {
        var before = valid(classification);
        var after = valid(classification);
        var second = certificate(null, "CE-2");
        second.setRevision("Rev.01");
        second.setIssueDate(LocalDate.of(2026, 2, 1));
        after.setCeCertificates(List.of(after.getCeCertificates().get(0), second));
        assertDoesNotThrow(after::validateCreation);
        assertDoesNotThrow(() -> after.validateChangeFrom(before));
        var stored = DccRegistrationCertificateFacts.parse(after.toJson()).getCeCertificates();
        assertEquals(after.getCeCertificates(), stored);
        assertNull(stored.get(0).getIssueDate());
        second.setRevision(" Rev.00 ");
        assertThrows(ServiceException.class, after::validateCreation);
        assertThrows(ServiceException.class, () -> after.validateChangeFrom(before));
    }

    @Test void classThreeKeepsBothHistoriesAndChecksEachNewRow() {
        var before = valid("Class III");
        var after = valid("Class III");
        var qms = certificate("EU_QMS", "QMS-2");
        var td = certificate("EU_TD", "TD-2");
        qms.setRevision("Rev.01");
        td.setRevision("Rev.01");
        td.setIssueDate(LocalDate.of(2026, 3, 5));
        var first = before.getCeCertificates();
        after.setCeCertificates(List.of(first.get(0), first.get(1), qms, td));
        assertDoesNotThrow(after::validateCreation);
        assertDoesNotThrow(() -> after.validateChangeFrom(before));
        assertEquals(after.getCeCertificates(), DccRegistrationCertificateFacts.parse(after.toJson()).getCeCertificates());
        td.setCertificateNo(" ");
        assertThrows(ServiceException.class, after::validateCreation);
        td.setCertificateNo("TD-2");
        td.setRevision("Rev.00");
        assertThrows(ServiceException.class, () -> after.validateChangeFrom(before));
        after.setCeCertificates(List.of(first.get(0), qms));
        assertThrows(ServiceException.class, after::validateCreation);
        assertThrows(ServiceException.class, () -> after.validateChangeFrom(before));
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

    @Test void preserveImportedDuplicateRevisionsWithoutIncreasingTheirCount() {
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
