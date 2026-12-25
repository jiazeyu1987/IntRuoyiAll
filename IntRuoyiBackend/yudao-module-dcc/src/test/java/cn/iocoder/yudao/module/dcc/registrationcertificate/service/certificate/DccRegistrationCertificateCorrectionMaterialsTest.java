package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import org.apache.pdfbox.pdmodel.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayOutputStream;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateCorrectionMaterialsTest {
    MultipartFile pdf(String name) throws Exception {
        try(var document=new PDDocument();var output=new ByteArrayOutputStream()) {
            document.addPage(new PDPage());document.save(output);
            return new MockMultipartFile("file",name,"application/pdf",output.toByteArray());
        }
    }
    DccRegistrationCertificateFacts facts(String type){var f=new DccRegistrationCertificateFacts();f.setCertificateType(type);f.setClassification("第二类");return f;}
    @Test void instructionOnlyCorrectionAcceptsMultipleFilesWithoutRequiringPrimary() throws Exception {
        var f=facts("DOMESTIC");
        var read=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("domesticInstructionFiles",List.of(pdf("first.pdf"),pdf("second.pdf"))));
        var groups=DccRegistrationCertificateCorrectionMaterials.byKind(f,f,read);
        assertEquals(Set.of("DOMESTIC_INSTRUCTIONS"),groups.keySet());
        assertEquals(List.of("first.pdf","second.pdf"),groups.get("DOMESTIC_INSTRUCTIONS").stream().map(DccRegistrationCertificateCorrectionMaterials.Upload::name).toList());
        assertFalse(groups.containsKey("REGISTRATION_CERTIFICATE"));
    }
    @Test void fileFingerprintIncludesEveryNameAndContent() throws Exception {
        var one=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("domesticInstructionFiles",List.of(pdf("one.pdf"))));
        var two=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("domesticInstructionFiles",List.of(pdf("one.pdf"),pdf("two.pdf"))));
        assertNotEquals(DccRegistrationCertificateCorrectionMaterials.fingerprint(one),DccRegistrationCertificateCorrectionMaterials.fingerprint(two));
    }
    @Test void wrongTypeCategoryAndEmptyOrFakeFilesFail() throws Exception {
        var domestic=facts("DOMESTIC");var ceFiles=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("ceDocFiles",List.of(pdf("doc.pdf"))));
        assertThrows(RuntimeException.class,()->DccRegistrationCertificateCorrectionMaterials.byKind(domestic,domestic,ceFiles));
        assertThrows(RuntimeException.class,()->DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("domesticInstructionFiles",List.of(new MockMultipartFile("file","fake.pdf","application/pdf","fake".getBytes())))));
        assertThrows(RuntimeException.class,()->DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("domesticInstructionFiles",List.of(new MockMultipartFile("file","empty.pdf","application/pdf",new byte[0])))));
    }
    @Test void newKNumberRequiresAllThreeIndependentMaterials() throws Exception {
        var original=facts("FDA");original.setSubmissionType("TRADITIONAL_510K");original.setKpNumber("K1");
        var target=facts("FDA");target.setSubmissionType("TRADITIONAL_510K");target.setKpNumber("K2");
        var primary=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("file",List.of(pdf("letter.pdf"))));
        assertThrows(RuntimeException.class,()->DccRegistrationCertificateCorrectionMaterials.byKind(original,target,primary));
        var full=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("file",List.of(pdf("letter.pdf")),"fdaSummaryFiles",List.of(pdf("summary.pdf")),"fdaIndicationsFiles",List.of(pdf("ifu.pdf"))));
        var groups=DccRegistrationCertificateCorrectionMaterials.byKind(original,target,full);
        assertEquals(1,groups.get("REGISTRATION_CERTIFICATE").size());assertEquals(1,groups.get("FDA_PRODUCT_DESCRIPTION_SUMMARY").size());assertEquals(1,groups.get("FDA_INDICATIONS_FOR_USE").size());
    }
    @Test void exemptHasOnlyListingCategoryAndFilingHasNoNewFiles() throws Exception {
        var exempt=facts("FDA");exempt.setSubmissionType("EXEMPT");
        var listing=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("fdaListingFiles",List.of(pdf("listing.pdf"))));
        assertEquals(Set.of("FDA_LISTING_SCREENSHOT"),DccRegistrationCertificateCorrectionMaterials.byKind(exempt,exempt,listing).keySet());
        var primary=DccRegistrationCertificateCorrectionMaterials.readFiles(Map.of("file",List.of(pdf("letter.pdf"))));
        assertThrows(RuntimeException.class,()->DccRegistrationCertificateCorrectionMaterials.byKind(exempt,exempt,primary));
        var filing=facts("DOMESTIC");filing.setClassification("第一类");
        assertThrows(RuntimeException.class,()->DccRegistrationCertificateCorrectionMaterials.byKind(filing,filing,primary));
    }
}
