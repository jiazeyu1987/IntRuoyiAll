package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.certificate.vo.command.DccRegistrationCertificateDraftReqVO;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateCreationDateTest {
    private DccRegistrationCertificateFacts facts(String type) {
        var facts = new DccRegistrationCertificateFacts();
        facts.setCertificateType(type);
        facts.setOwnProduct(false);
        facts.setClassification("DOMESTIC".equals(type) ? "第二类" : "CE".equals(type) ? "Class IIa" : "Class II");
        facts.setExpiryDate(LocalDate.of(2027, 1, 20));
        if ("CE".equals(type)) {
            facts.setApprovalDate(LocalDate.of(2026, 11, 27));
            facts.setProductNameEn("Test device");
            facts.setNotifiedBodyCode("0123");
            var certificate = new DccRegistrationCertificateFacts.CeCertificate();
            certificate.setCertificateNo("CE-1");
            facts.setCeCertificates(java.util.List.of(certificate));
        }
        if ("DOMESTIC".equals(type)) {
            facts.setApprovalDate(LocalDate.of(2026, 11, 27));
            facts.setCertificateNo("DATE-TEST");
            facts.setProjectCode("DATE-PROJECT");
            facts.setFirstObtainedDate(LocalDate.of(2026, 11, 26));
            facts.setEffectiveDate(LocalDate.of(2026, 11, 28));
        }
        return facts;
    }

    @Test
    void domesticAndCeExpireOnlyOnTheDayAfterTheLastValidDate() {
        for (String type : java.util.List.of("DOMESTIC", "CE")) {
            var facts = facts(type);
            facts.validateCreation();
            var saved = DccRegistrationCertificateFacts.parse(facts.toJson());
            assertFalse(saved.isExpired(saved.getExpiryDate().minusDays(1)));
            assertFalse(saved.isExpired(saved.getExpiryDate()));
            assertTrue(saved.isExpired(saved.getExpiryDate().plusDays(1)));
        }
    }

    @Test
    void creationRejectsManualValidityStatusWhileRetainingAutomaticDateValidation() {
        for (String type : java.util.List.of("DOMESTIC", "CE")) {
            for (String status : java.util.List.of("VALID", "EXPIRED")) {
                var facts = facts(type);
                facts.setCertificateStatus(status);
                assertEquals("有效期状态由系统自动判断，请勿手动选择",
                        assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
            }
        }
    }

    @Test
    void domesticUsesEffectiveDateAndCeKeepsItsOwnRule() {
        var domestic = facts("DOMESTIC");
        domestic.setApprovalDate(LocalDate.of(2025, 6, 30));
        domestic.setEffectiveDate(LocalDate.of(2026, 6, 19));
        domestic.setFirstObtainedDate(LocalDate.of(2007, 6, 13));
        domestic.validateCreation();
        assertEquals(LocalDate.of(2031, 6, 18), domestic.getExpiryDate());
        domestic.setClassification("第三类");
        domestic.setApprovalDate(LocalDate.of(2024, 2, 28));
        domestic.setEffectiveDate(LocalDate.of(2024, 2, 29));
        domestic.setFirstObtainedDate(LocalDate.of(2024, 2, 28));
        domestic.validateCreation();
        assertEquals(LocalDate.of(2029, 2, 27), domestic.getExpiryDate());
        var ce = facts("CE");
        assertDoesNotThrow(ce::validateCreation);
        assertEquals(ce.getApprovalDate(), ce.getEffectiveDate());
        assertEquals(LocalDate.of(2027, 1, 20), ce.getExpiryDate());
        ce.setApprovalDate(null);
        assertEquals("CE注册证必须填写批准日期", assertThrows(RuntimeException.class, ce::validateCreation).getMessage());
    }

    @Test
    void draftDatesHandleYearBoundariesAndFilingHasNoExpiry() {
        var req = new DccRegistrationCertificateDraftReqVO();
        req.setApprovalDate(LocalDate.of(2025, 6, 30));
        req.setExpiryDate(LocalDate.of(2030, 6, 29));
        req.setClassification("第一类");
        assertNull(req.toDraftData().expiryDate());
        req.setClassification("第二类");
        req.setEffectiveDate(LocalDate.of(2027, 1, 1));
        assertEquals(LocalDate.of(2031, 12, 31), req.toDraftData().expiryDate());
        req.setClassification("第三类");
        req.setEffectiveDate(LocalDate.of(2027, 3, 1));
        assertEquals(LocalDate.of(2032, 2, 29), req.toDraftData().expiryDate());
        req.setApprovalDate(LocalDate.of(2026, 1, 1));
        assertEquals(LocalDate.of(2032, 2, 29), req.toDraftData().expiryDate());
    }

    @Test
    void creationAllowsAbsentProjectCodeForOwnAndOtherProducts() {
        var facts = facts("DOMESTIC");
        facts.setProjectCode("  ");
        assertDoesNotThrow(facts::validateCreation);
        facts.setOwnProduct(true);
        assertDoesNotThrow(facts::validateCreation);
        assertDoesNotThrow(facts("CE")::validateCreation);
    }

    @Test
    void domesticCreationRequiresApprovalDateForOwnAndOtherProducts() {
        for (boolean ownProduct : new boolean[]{true, false}) {
            var facts = facts("DOMESTIC");
            facts.setOwnProduct(ownProduct);
            facts.setApprovalDate(null);
            assertEquals("国内首次获批日期必填", assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
            assertNull(DccRegistrationCertificateFacts.parse(facts.toJson()).getApprovalDate());
            facts.setApprovalDate(LocalDate.of(2026, 11, 27));
            facts.setFirstObtainedDate(facts.getEffectiveDate().plusDays(1));
            assertEquals("首次获证日期不能晚于生效日期", assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
        }
    }

    @Test
    void ceCreationAcceptsNumberedCertificateWithOptionalIssueDateAndApprovalDate() {
        var facts = facts("CE");
        assertDoesNotThrow(facts::validateCreation);
        var saved = DccRegistrationCertificateFacts.parse(facts.toJson());
        assertEquals(LocalDate.of(2026, 11, 27), saved.getApprovalDate());
        assertEquals(1, saved.getCeCertificates().size());
        assertEquals("CE-1", saved.getCeCertificates().get(0).getCertificateNo());
        assertEquals("Rev.00", saved.getCeCertificates().get(0).getRevision());
        assertNull(saved.getCeCertificates().get(0).getIssueDate());
        facts.setExpiryDate(null);
        assertEquals("请填写有效期至", assertThrows(RuntimeException.class, facts::validateCreation).getMessage());
    }
}
