package cn.iocoder.yudao.module.dcc.registrationcertificate.enums;

import java.util.Arrays;
import java.util.Set;

public enum DccRegistrationCertificateFileKind {

    REGISTRATION_CERTIFICATE,
    CERTIFICATE_ATTACHMENT,
    DOMESTIC_MODEL_SPECIFICATION,
    DOMESTIC_TECHNICAL_REQUIREMENTS,
    DOMESTIC_INSTRUCTIONS,
    DOMESTIC_OTHER_FILE,
    CE_PRODUCT_PROOF_LETTER,
    CE_PRODUCT_LIST_PROOF,
    CE_DOC,
    CE_IFU,
    CE_OTHER_FILE,
    FDA_PRODUCT_DESCRIPTION,
    FDA_SE_LETTER,
    FDA_INDICATIONS_FOR_USE,
    FDA_LISTING_SCREENSHOT,
    FDA_PRODUCT_DESCRIPTION_SUMMARY,
    FDA_PRODUCT_DESCRIPTION_LABELING,
    FDA_PRODUCT_DESCRIPTION_OTHER,
    CHANGE_APPROVAL,
    CHANGE_MODEL_SPECIFICATION,
    CHANGE_TECHNICAL_REQUIREMENTS,
    CHANGE_OTHER_FILE,
    RENEWAL_ACCEPTANCE_RECEIPT,
    RENEWAL_SUPPLEMENT_NOTICE;

    private static final Set<String> SHARED = Set.of("REGISTRATION_CERTIFICATE", "CERTIFICATE_ATTACHMENT",
            "CE_PRODUCT_PROOF_LETTER", "CE_PRODUCT_LIST_PROOF", "CE_DOC", "CE_IFU", "CE_OTHER_FILE", "FDA_PRODUCT_DESCRIPTION",
            "FDA_INDICATIONS_FOR_USE", "FDA_LISTING_SCREENSHOT", "FDA_PRODUCT_DESCRIPTION_SUMMARY",
            "FDA_PRODUCT_DESCRIPTION_LABELING", "FDA_PRODUCT_DESCRIPTION_OTHER");
    private static final Set<String> VERSION_ONLY = Set.of("DOMESTIC_MODEL_SPECIFICATION",
            "DOMESTIC_TECHNICAL_REQUIREMENTS", "DOMESTIC_INSTRUCTIONS", "DOMESTIC_OTHER_FILE");
    private static final Set<String> CHANGE_ONLY = Set.of("CHANGE_APPROVAL", "CHANGE_MODEL_SPECIFICATION",
            "CHANGE_TECHNICAL_REQUIREMENTS", "CHANGE_OTHER_FILE", "FDA_SE_LETTER", "DOMESTIC_INSTRUCTIONS");

    /** Business owner/category only. Tenant, status, role and per-file grants are checked separately. */
    public static boolean supports(String owner, String kind) {
        if (owner == null || kind == null) return false;
        return switch (owner) {
            case "VERSION" -> SHARED.contains(kind) || VERSION_ONLY.contains(kind);
            case "CHANGE" -> SHARED.contains(kind) || CHANGE_ONLY.contains(kind);
            case "SUPPORTING_DOCUMENT" -> "RENEWAL_ACCEPTANCE_RECEIPT".equals(kind)
                    || "RENEWAL_SUPPLEMENT_NOTICE".equals(kind);
            default -> false;
        };
    }

    public static DccRegistrationCertificateFileKind fromCode(String code) {
        return Arrays.stream(values())
                .filter(value -> value.name().equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知的注册证文件类别：" + code));
    }
}
