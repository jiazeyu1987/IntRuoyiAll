package cn.iocoder.yudao.module.signature.api.dto;

import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import java.time.LocalDateTime;

public record ElectronicSignatureResult(
        Long signatureId,
        String verificationStatus,
        LocalDateTime signedAt,
        LocalDateTime businessOccurredAt,
        String timeEvidenceId,
        String subjectVersion,
        String contentHash,
        String evidenceHash,
        String algorithm,
        String keyVersion) {
    public LocalDateTime completedAt() {
        return SignatureBusinessTime.completedAt(businessOccurredAt, signedAt);
    }

}
