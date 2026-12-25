package cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

public record DccRegistrationCertificateRenewalSubmitCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        Long currentVersionId,
        LocalDate approvalDate,
        LocalDate effectiveDate,
        LocalDate expiryDate,
        Boolean categoryChanged,
        String certificateNo,
        String classification,
        MultipartFile file,
        List<MultipartFile> attachments,
        List<MultipartFile> ceProductProofFiles,
        List<MultipartFile> ceDocFiles,
        List<MultipartFile> ceIfuFiles,
        List<MultipartFile> ceOtherFiles,
        Boolean voidOriginalCertificate,
        List<Long> voidChangeIds,
        List<MultipartFile> domesticModelFiles, List<MultipartFile> domesticTechnicalFiles, List<MultipartFile> domesticOtherFiles,
        List<MultipartFile> domesticInstructionFiles, Long sourceRequestId, String ceCertificatesJson) {

    public DccRegistrationCertificateRenewalSubmitCommand(Long tenantId, Long actorId, String idempotencyKey,
            String requestTraceId, Long certificateId, Integer expectedRowVersion, Long currentVersionId,
            LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate, Boolean categoryChanged,
            String certificateNo, String classification, MultipartFile file, List<MultipartFile> attachments,
            List<MultipartFile> ceProductProofFiles, List<MultipartFile> ceDocFiles, List<MultipartFile> ceIfuFiles,
            List<MultipartFile> ceOtherFiles, Boolean voidOriginalCertificate, List<Long> voidChangeIds,
            List<MultipartFile> domesticModelFiles, List<MultipartFile> domesticTechnicalFiles,
            List<MultipartFile> domesticOtherFiles, List<MultipartFile> domesticInstructionFiles, Long sourceRequestId) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, currentVersionId,
                approvalDate, effectiveDate, expiryDate, categoryChanged, certificateNo, classification, file,
                attachments, ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, voidOriginalCertificate,
                voidChangeIds, domesticModelFiles, domesticTechnicalFiles, domesticOtherFiles,
                domesticInstructionFiles, sourceRequestId, null);
    }

    public DccRegistrationCertificateRenewalSubmitCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        Long currentVersionId,
        LocalDate approvalDate,
        LocalDate effectiveDate,
        LocalDate expiryDate,
        Boolean categoryChanged,
        String certificateNo,
        String classification,
        MultipartFile file,
        List<MultipartFile> attachments,
        List<MultipartFile> ceProductProofFiles,
        List<MultipartFile> ceDocFiles,
        List<MultipartFile> ceIfuFiles,
        List<MultipartFile> ceOtherFiles,
        Boolean voidOriginalCertificate,
        List<Long> voidChangeIds,
        List<MultipartFile> domesticModelFiles, List<MultipartFile> domesticTechnicalFiles, List<MultipartFile> domesticOtherFiles) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, currentVersionId, approvalDate, effectiveDate, expiryDate, categoryChanged, certificateNo, classification, file, attachments, ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, voidOriginalCertificate, voidChangeIds, domesticModelFiles, domesticTechnicalFiles, domesticOtherFiles, List.of(), null);
    }
    public DccRegistrationCertificateRenewalSubmitCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        Long currentVersionId,
        LocalDate approvalDate,
        LocalDate effectiveDate,
        LocalDate expiryDate,
        Boolean categoryChanged,
        String certificateNo,
        String classification,
        MultipartFile file,
        List<MultipartFile> attachments,
        List<MultipartFile> ceProductProofFiles,
        List<MultipartFile> ceDocFiles,
        List<MultipartFile> ceIfuFiles,
        List<MultipartFile> ceOtherFiles,
        Boolean voidOriginalCertificate,
        List<Long> voidChangeIds) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, currentVersionId, approvalDate, effectiveDate, expiryDate, categoryChanged, certificateNo, classification, file, attachments, ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, voidOriginalCertificate, voidChangeIds, List.of(), List.of(), List.of());
    }

    public DccRegistrationCertificateRenewalSubmitCommand(Long tenantId, Long actorId, String idempotencyKey,
            String requestTraceId, Long certificateId, Integer expectedRowVersion, Long currentVersionId,
            LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate, Boolean categoryChanged,
            String certificateNo, String classification, MultipartFile file) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, currentVersionId,
                approvalDate, effectiveDate, expiryDate, categoryChanged, certificateNo, classification, file,
                List.of(), List.of(), List.of(), List.of(), List.of(), false, List.of());
    }
    public DccRegistrationCertificateRenewalSubmitCommand(Long tenantId, Long actorId, String idempotencyKey,
            String requestTraceId, Long certificateId, Integer expectedRowVersion, Long currentVersionId,
            LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate, Boolean categoryChanged,
            String certificateNo, String classification, MultipartFile file, List<MultipartFile> attachments,
            List<MultipartFile> ceProductProofFiles, List<MultipartFile> ceDocFiles, List<MultipartFile> ceIfuFiles,
            List<MultipartFile> ceOtherFiles) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, currentVersionId,
                approvalDate, effectiveDate, expiryDate, categoryChanged, certificateNo, classification, file, attachments,
                ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, false, List.of());
    }
    public DccRegistrationCertificateRenewalSubmitCommand {
        domesticInstructionFiles = domesticInstructionFiles == null ? List.of() : List.copyOf(domesticInstructionFiles);
        domesticModelFiles = domesticModelFiles == null ? List.of() : List.copyOf(domesticModelFiles);
        domesticTechnicalFiles = domesticTechnicalFiles == null ? List.of() : List.copyOf(domesticTechnicalFiles);
        domesticOtherFiles = domesticOtherFiles == null ? List.of() : List.copyOf(domesticOtherFiles);

        attachments = attachments == null ? List.of() : List.copyOf(attachments);
        ceProductProofFiles = ceProductProofFiles == null ? List.of() : List.copyOf(ceProductProofFiles);
        ceDocFiles = ceDocFiles == null ? List.of() : List.copyOf(ceDocFiles);
        ceIfuFiles = ceIfuFiles == null ? List.of() : List.copyOf(ceIfuFiles);
        ceOtherFiles = ceOtherFiles == null ? List.of() : List.copyOf(ceOtherFiles);
        voidOriginalCertificate = Boolean.TRUE.equals(voidOriginalCertificate);
        voidChangeIds = voidChangeIds == null ? List.of() : List.copyOf(voidChangeIds);
    }
}
