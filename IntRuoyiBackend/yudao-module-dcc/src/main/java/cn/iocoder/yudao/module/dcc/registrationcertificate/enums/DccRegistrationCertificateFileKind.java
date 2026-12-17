package cn.iocoder.yudao.module.dcc.registrationcertificate.enums;

import java.util.Arrays;

public enum DccRegistrationCertificateFileKind {

    REGISTRATION_CERTIFICATE,
    CERTIFICATE_ATTACHMENT,
    CE_PRODUCT_PROOF_LETTER,
    CE_DOC,
    CE_IFU,
    CE_OTHER_FILE,
    FDA_PRODUCT_DESCRIPTION,
    FDA_PRODUCT_DESCRIPTION_SUMMARY,
    FDA_PRODUCT_DESCRIPTION_LABELING,
    FDA_PRODUCT_DESCRIPTION_OTHER,
    CHANGE_APPROVAL,
    CHANGE_MODEL_SPECIFICATION,
    CHANGE_TECHNICAL_REQUIREMENTS,
    CHANGE_OTHER_FILE,
    RENEWAL_ACCEPTANCE_RECEIPT,
    RENEWAL_SUPPLEMENT_NOTICE;

    public static DccRegistrationCertificateFileKind fromCode(String code) {
        return Arrays.stream(values())
                .filter(value -> value.name().equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知的注册证文件类别：" + code));
    }
}
