package cn.iocoder.yudao.module.signature.api.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ElectronicSignatureVerificationDTO(
        Long signatureId,
        String verificationStatus,
        String storedContentHash,
        String calculatedContentHash,
        String storedEvidenceHash,
        String calculatedEvidenceHash,
        String algorithm,
        String keyVersion,
        String verificationScope,
        String digestStatus,
        String timeConsistencyStatus,
        String timeSource,
        String timeTrustStatus,
        String auditBindingStatus,
        List<String> reasonCodes,
        LocalDateTime verifiedAt,
        String evidenceFormatVersion
) {
    /** Missing proof is distinct from contradictory proof. Neither permits formal consumption. */
    public static String overallStatus(String digest, String time, String audit) {
        if ("MISMATCH".equals(digest) || "MISMATCH".equals(time) || "MISMATCH".equals(audit)) return "MISMATCH";
        return "CONSISTENT".equals(digest) && "CONSISTENT".equals(time)
                && cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.auditBindingAccepted(audit)
                ? "VALID" : "INCOMPLETE";
    }

    public ElectronicSignatureVerificationDTO {
        reasonCodes = List.copyOf(reasonCodes);
    }
}
