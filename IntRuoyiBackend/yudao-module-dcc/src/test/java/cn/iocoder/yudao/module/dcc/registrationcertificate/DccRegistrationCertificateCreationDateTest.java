package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateCreationDateTest {
    private DccRegistrationCertificateFacts facts(String type) {
        var facts = new DccRegistrationCertificateFacts();
        facts.setCertificateType(type);
        facts.setOwnProduct(false);
        facts.setCertificateStatus("VALID");
        facts.setClassification("II");
        facts.setExpiryDate(LocalDate.of(2027, 1, 20));
        if ("DOMESTIC".equals(type)) {
            facts.setCertificateNo("DATE-TEST");
            facts.setProjectCode("DATE-PROJECT");
            facts.setFirstObtainedDate(LocalDate.of(2026, 11, 26));
            facts.setEffectiveDate(LocalDate.of(2026, 11, 28));
        }
        return facts;
    }

    @Test
    void domesticAndCeCreationRejectRemovedApprovalDate() {
        for (String type : new String[]{"DOMESTIC", "CE"}) {
            var facts = facts(type);
            assertDoesNotThrow(facts::validateCreation);
            facts.setApprovalDate(LocalDate.of(2026, 11, 27));
            assertEquals("国内和CE新建注册证不支持批准日期字段", assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
        }
    }

    @Test
    void otherDomesticCreationRequiresActualProjectCodeButOwnProductUsesSystemProject() {
        var facts = facts("DOMESTIC");
        facts.setProjectCode("  ");
        assertEquals("请填写实际项目代码", assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
        facts.setOwnProduct(true);
        assertDoesNotThrow(facts::validateCreation);
        assertDoesNotThrow(facts("CE")::validateCreation);
    }

    @Test
    void domesticCreationAcceptsMissingApprovalDateForOwnAndOtherProducts() {
        for (boolean ownProduct : new boolean[]{true, false}) {
            var facts = facts("DOMESTIC");
            facts.setOwnProduct(ownProduct);
            facts.setApprovalDate(null);
            assertDoesNotThrow(facts::validateCreation);
            assertNull(DccRegistrationCertificateFacts.parse(facts.toJson()).getApprovalDate());
            facts.setFirstObtainedDate(facts.getEffectiveDate().plusDays(1));
            assertEquals("首次获证日期不能晚于生效日期", assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
        }
    }

    @Test
    void ceCreationAcceptsMultipleRevisionsWithIndependentOptionalDetailsAndNoApprovalDate() {
        var facts = facts("CE");
        facts.setApprovalDate(null);
        var numbered = new DccRegistrationCertificateFacts.CeCertificate();
        numbered.setRevision("1");
        numbered.setCertificateNo("CE-1");
        var dated = new DccRegistrationCertificateFacts.CeCertificate();
        dated.setRevision("2");
        dated.setIssueDate(LocalDate.of(2026, 11, 27));
        var revisionOnly = new DccRegistrationCertificateFacts.CeCertificate();
        revisionOnly.setRevision("3");
        facts.setCeCertificates(java.util.List.of(numbered, dated, revisionOnly));
        assertDoesNotThrow(facts::validateCreation);
        var saved = DccRegistrationCertificateFacts.parse(facts.toJson());
        assertNull(saved.getApprovalDate());
        assertEquals(3, saved.getCeCertificates().size());
        assertNull(saved.getCeCertificates().get(0).getIssueDate());
        assertNull(saved.getCeCertificates().get(1).getCertificateNo());
        facts.setExpiryDate(null);
        assertEquals("请填写有效期至", assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
    }
}
