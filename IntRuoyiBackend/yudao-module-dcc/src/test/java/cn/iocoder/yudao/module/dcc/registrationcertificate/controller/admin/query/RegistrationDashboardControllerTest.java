package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query;

import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.RegistrationDashboardMapper.Source;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class RegistrationDashboardControllerTest {
    private RegistrationDashboardController.Entry entry(long id, String json) {
        return RegistrationDashboardController.entry(new Source(id, "ACTIVE", 10L, "乙", "产品", json, null),
                LocalDate.of(2026, 12, 30));
    }

    @Test
    void ceUsesProductTradeAndUnorderedSetOfCertificateNumbers() {
        String facts = """
            {"certificateType":"CE","classification":"IIa","productNameEn":" Catheter  set ",
             "tradeName":"One","ceCertificates":[{"certificateNo":"A"},{"certificateNo":"B"}]}
            """;
        var first = entry(1, facts);
        var other = entry(2, facts.replace(" Catheter  set ", "CATHETER SET")
                .replace("\"A\"", "\"b\"").replace("\"B\"", "\"a\""));
        assertEquals(first.identity(), other.identity());
        assertNotEquals(first.identity(), entry(3, facts.replace("One", "Two")).identity());
        assertNotEquals(first.identity(), entry(4, facts.replace("Catheter", "Guide")).identity());
        assertNotEquals(first.identity(), entry(5, facts.replace("\"B\"", "\"C\"")).identity());
        assertNull(first.issued());
    }

    @Test
    void exemptUsesItsOwnThreeFieldsAndListingYear() {
        String facts = """
            {"certificateType":"FDA","submissionType":"EXEMPT","productNameEn":"Pressure Bandage",
             "productCode":"QTY","listingNumber":"D1230Q7","listingDate":"2024-12-11"}
            """;
        var first = entry(1, facts);
        assertEquals("豁免", first.category());
        assertEquals("2024-12-11", first.issued());
        assertEquals(first.identity(), entry(2, facts.replace("QTY", " qty ")).identity());
        for (String field : new String[]{"Pressure Bandage","QTY","D1230Q7"}) {
            assertNotEquals(first.identity(), entry(3, facts.replace(field, "DIFFERENT")).identity());
        }
    }

    @Test
    void filingAndWholeVoidUseSeparateDatesAndThreeIndependentCompanyFields() {
        var row = new Source(8L, "VOIDED", 9L, "丙", "产品", """
            {"certificateType":"DOMESTIC","classification":"第一类","approvalDate":"2025-08-11",
             "productCompanyId":12,"productCompanyName":"甲","certificateHolder":"乙"}
            """, "{\"approvalDate\":[2026,6,17]}");
        var result = RegistrationDashboardController.entry(row, LocalDate.of(2026, 12, 30));
        assertEquals("2025-08-11", result.issued());
        assertEquals("2026-06-17", result.revoked());
        assertEquals("撤销", result.state());
        assertEquals("甲", result.company());
        assertEquals("乙", result.holder());
        assertEquals("丙", result.owner());
    }
}
