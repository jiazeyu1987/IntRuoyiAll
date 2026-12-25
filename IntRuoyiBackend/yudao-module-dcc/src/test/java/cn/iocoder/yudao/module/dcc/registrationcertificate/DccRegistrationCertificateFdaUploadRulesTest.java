package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateFdaUploadRulesTest {
    private DccRegistrationCertificateFacts fda(String type) {
        var f = new DccRegistrationCertificateFacts();
        f.setCertificateType("FDA");
        f.setSubmissionType(type);
        f.setOwnProduct(false);
        f.setClassification("Class II");
        f.setProductNameEn("Device name");
        f.setProductCode("ABC");
        f.setRegulationCode("21 CFR 000");
        f.setListingNumber("D12345");
        f.setListingDate(LocalDate.of(2026, 4, 5));
        f.setFactoryRegistrationStatus("ACTIVE");
        return f;
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRADITIONAL_510K", "SPECIAL_510K", "ABBREVIATED_510K", "EXEMPT"})
    void mandatoryEnglishAndProductCodeOnServer(String type) {
        var f = fda(type);
        f.setCustomerHeld(false);
        f.setKpNumber("K123456");
        f.setTradeName("Internal trade name");
        f.setApprovalDate(LocalDate.of(2026, 5, 7));
        f.setApprovalLetterStatus("VALID");
        f.validateCreation();
        f.setProductNameEn("  ");
        assertThrows(ServiceException.class, f::validateCreation);
        f.setProductNameEn("Device");
        f.setProductCode("  ");
        assertThrows(ServiceException.class, f::validateCreation);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRADITIONAL_510K", "SPECIAL_510K", "ABBREVIATED_510K"})
    void customerBranchesAndLetterRevocation(String type) {
        var f = fda(type);
        f.setKpNumber("K123456");
        f.setApprovalLetterStatus("VALID");
        f.setTradeName("Internal");
        assertThrows(ServiceException.class, f::validateCreation);
        f.setCustomerHeld(false);
        assertThrows(ServiceException.class, f::validateCreation);
        f.setApprovalDate(LocalDate.of(2026, 5, 7));
        f.validateCreation();
        f.setTradeName(" ");
        assertThrows(ServiceException.class, f::validateCreation);
        f.setCustomerHeld(true);
        f.setCustomerName("legacy customer is not a trade name");
        f.setCertificateHolder("Holder");
        assertThrows(ServiceException.class, f::validateCreation);
        f.setCustomerTradeName("Brand");
        f.setCertificateHolder(" ");
        assertThrows(ServiceException.class, f::validateCreation);
        f.setCertificateHolder("Holder");
        f.setTradeName(null);
        f.validateCreation();
        assertNull(f.getCustomerName());
        f.setTradeName("Internal");
        f.setApprovalLetterStatus("REVOKED");
        assertThrows(ServiceException.class, f::validateCreation);
        f.setApprovalLetterRevocationDate(LocalDate.of(2026, 6, 30));
        f.validateCreation();
        var stored = DccRegistrationCertificateFacts.parse(f.toJson());
        assertEquals("Internal", stored.getTradeName());
        assertEquals("Brand", stored.getCustomerTradeName());
        assertEquals("Holder", stored.getCertificateHolder());
        assertEquals("2026-06-30", stored.getApprovalLetterRevocationDate().toString());
        assertEquals("2026-05-07", stored.getApprovalDate().toString());
        assertNull(stored.getCertificateStatus());
        f.setApprovalLetterStatus("VALID");
        f.setCustomerHeld(false);
        f.validateCreation();
        assertNull(f.getApprovalLetterRevocationDate());
        assertNull(f.getCertificateHolder());
        assertNull(f.getCustomerTradeName());
    }

    @Test
    void exemptionCannotCarryApprovalAndCustomerValues() {
        var f = fda("EXEMPT");
        f.setCustomerHeld(true);
        f.setCertificateHolder("previous holder");
        f.setCustomerName("old name");
        f.setCustomerTradeName("Other");
        f.setKpNumber("K123456");
        f.setApprovalDate(LocalDate.of(2026, 5, 7));
        f.setApprovalLetterStatus("REVOKED");
        f.setApprovalLetterRevocationDate(LocalDate.of(2026, 6, 30));
        var original = f.toJson();
        f.validateCreation();
        assertNull(f.getTradeName());
        assertNull(f.getCustomerHeld());
        assertNull(f.getKpNumber());
        assertNull(f.getApprovalDate());
        assertNull(f.getApprovalLetterStatus());
        assertNull(f.getApprovalLetterRevocationDate());
        assertNull(f.getCustomerName());
        assertNull(f.getCertificateHolder());
        assertNull(f.getCustomerTradeName());
        assertEquals("old name", DccRegistrationCertificateFacts.parse(original).getCustomerName());
        assertEquals("Device name", f.displayName(""));
    }

    @Test
    void pmaRetainsItsPreviousFields() {
        var f = fda("PMA");
        f.setProductNameEn(null);
        f.setProductCode(null);
        f.setTradeName("PMA name");
        f.setKpNumber("P123456");
        f.setCustomerHeld(true);
        f.setCertificateHolder("PMA Holder");
        f.setApprovalLetterStatus("REVOKED");
        assertThrows(ServiceException.class, f::validateCreation);
        f.setCustomerName("PMA Customer");
        f.validateCreation();
        assertEquals("PMA Customer", f.getCustomerName());
        assertNull(f.getApprovalLetterRevocationDate());
    }
}
