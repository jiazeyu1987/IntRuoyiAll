package cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal;

import java.time.LocalDate;
import java.util.List;

public record DccRegistrationCertificateRenewalCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        Long currentVersionId,
        Long businessFileId,
        LocalDate approvalDate,
        LocalDate effectiveDate,
        LocalDate expiryDate,
        Boolean categoryChanged,
        String certificateNo,
        String classification,
        Boolean voidOriginalCertificate,
        List<Long> voidChangeIds, String ceCertificatesJson) {
    public DccRegistrationCertificateRenewalCommand(Long tenantId, Long actorId, String idempotencyKey,
            String requestTraceId, Long certificateId, Integer expectedRowVersion, Long currentVersionId,
            Long businessFileId, LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate,
            Boolean categoryChanged, String certificateNo, String classification, Boolean voidOriginalCertificate,
            List<Long> voidChangeIds) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, currentVersionId,
                businessFileId, approvalDate, effectiveDate, expiryDate, categoryChanged, certificateNo,
                classification, voidOriginalCertificate, voidChangeIds, null);
    }
    public DccRegistrationCertificateRenewalCommand(Long tenantId, Long actorId, String idempotencyKey,
            String requestTraceId, Long certificateId, Integer expectedRowVersion, Long currentVersionId,
            Long businessFileId, LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate,
            Boolean categoryChanged, String certificateNo, String classification) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, currentVersionId,
                businessFileId, approvalDate, effectiveDate, expiryDate, categoryChanged, certificateNo,
                classification, false, List.of());
    }
    public DccRegistrationCertificateRenewalCommand {
        voidOriginalCertificate = Boolean.TRUE.equals(voidOriginalCertificate);
        voidChangeIds = voidChangeIds == null ? List.of() : List.copyOf(voidChangeIds);
    }
}
