package cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

public record DccRegistrationCertificateUploadCommand(
        Long projectCodeId,
        Long companyId,
        String productName,
        String certificateNo,
        LocalDate firstObtainedDate,
        LocalDate effectiveDate,
        LocalDate expiryDate,
        String classification,
        Boolean entrustedProduction,
        Boolean selfProduction,
        List<Long> entrustedEnterpriseIds,
        String remark,
        MultipartFile file,
        String factsJson,
        List<MultipartFile> attachments,
        List<MultipartFile> productDescriptionFiles,
        Long sourceRequestId, List<Long> retainedFileIds, Long handlingTaskId, List<MultipartFile> additionalPrimaryFiles, List<MultipartFile> ceContracts, List<MultipartFile> ceQuotations,
        List<MultipartFile> fdaSummaryFiles, List<MultipartFile> fdaLabelingFiles, List<MultipartFile> fdaOtherFiles,
        List<MultipartFile> ceProductProofFiles, List<MultipartFile> ceDocFiles, List<MultipartFile> ceIfuFiles, List<MultipartFile> ceOtherFiles) {

    public DccRegistrationCertificateUploadCommand(Long projectCodeId, Long companyId, String productName,
            String certificateNo, LocalDate firstObtainedDate, LocalDate effectiveDate, LocalDate expiryDate,
            String classification, Boolean entrustedProduction, Boolean selfProduction,
            List<Long> entrustedEnterpriseIds, String remark, MultipartFile file, String factsJson,
            List<MultipartFile> attachments, List<MultipartFile> productDescriptionFiles,
            Long sourceRequestId, List<Long> retainedFileIds, Long handlingTaskId,
            List<MultipartFile> additionalPrimaryFiles, List<MultipartFile> ceContracts, List<MultipartFile> ceQuotations) {
        this(projectCodeId, companyId, productName, certificateNo, firstObtainedDate, effectiveDate, expiryDate,
                classification, entrustedProduction, selfProduction, entrustedEnterpriseIds, remark, file, factsJson,
                attachments, productDescriptionFiles, sourceRequestId, retainedFileIds, handlingTaskId,
                additionalPrimaryFiles, ceContracts, ceQuotations, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    public DccRegistrationCertificateUploadCommand(
        Long projectCodeId,
        Long companyId,
        String productName,
        String certificateNo,
        LocalDate firstObtainedDate,
        LocalDate effectiveDate,
        LocalDate expiryDate,
        String classification,
        Boolean entrustedProduction,
        Boolean selfProduction,
        List<Long> entrustedEnterpriseIds,
        String remark,
        MultipartFile file,
        String factsJson,
        List<MultipartFile> attachments,
        List<MultipartFile> productDescriptionFiles,
        Long sourceRequestId, List<Long> retainedFileIds, Long handlingTaskId, List<MultipartFile> additionalPrimaryFiles) {
        this(projectCodeId, companyId, productName, certificateNo, firstObtainedDate, effectiveDate, expiryDate, classification, entrustedProduction, selfProduction, entrustedEnterpriseIds, remark, file, factsJson, attachments, productDescriptionFiles, sourceRequestId, retainedFileIds, handlingTaskId, additionalPrimaryFiles, List.of(), List.of());
    }

    public DccRegistrationCertificateUploadCommand(
        Long projectCodeId,
        Long companyId,
        String productName,
        String certificateNo,
        LocalDate firstObtainedDate,
        LocalDate effectiveDate,
        LocalDate expiryDate,
        String classification,
        Boolean entrustedProduction,
        Boolean selfProduction,
        List<Long> entrustedEnterpriseIds,
        String remark,
        MultipartFile file,
        String factsJson,
        List<MultipartFile> attachments,
        List<MultipartFile> productDescriptionFiles,
        Long sourceRequestId, List<Long> retainedFileIds, Long handlingTaskId) {
        this(projectCodeId, companyId, productName, certificateNo, firstObtainedDate, effectiveDate, expiryDate, classification, entrustedProduction, selfProduction, entrustedEnterpriseIds, remark, file, factsJson, attachments, productDescriptionFiles, sourceRequestId, retainedFileIds, handlingTaskId, List.of());
    }

    public DccRegistrationCertificateUploadCommand(Long projectCodeId, Long companyId, String productName,
            String certificateNo, LocalDate firstObtainedDate, LocalDate effectiveDate, LocalDate expiryDate,
            String classification, Boolean entrustedProduction, Boolean selfProduction,
            List<Long> entrustedEnterpriseIds, String remark, MultipartFile file) {
        this(projectCodeId, companyId, productName, certificateNo, firstObtainedDate, effectiveDate, expiryDate,
                classification, entrustedProduction, selfProduction, entrustedEnterpriseIds, remark, file,
                new cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateDraftData(
                    companyId, null, productName, projectCodeId, firstObtainedDate, certificateNo, null,
                    effectiveDate, expiryDate, classification, null, null, null, null, null, null, null,
                    entrustedProduction, selfProduction, entrustedEnterpriseIds, remark).factsJson(), List.of(), List.of(), null, List.of(), null);
    }
    public DccRegistrationCertificateUploadCommand {
        entrustedEnterpriseIds = entrustedEnterpriseIds == null ? null : List.copyOf(entrustedEnterpriseIds);
        additionalPrimaryFiles = additionalPrimaryFiles == null ? List.of() : List.copyOf(additionalPrimaryFiles);
        fdaSummaryFiles = fdaSummaryFiles == null ? List.of() : List.copyOf(fdaSummaryFiles);
        fdaLabelingFiles = fdaLabelingFiles == null ? List.of() : List.copyOf(fdaLabelingFiles);
        fdaOtherFiles = fdaOtherFiles == null ? List.of() : List.copyOf(fdaOtherFiles);
        ceProductProofFiles = ceProductProofFiles == null ? List.of() : List.copyOf(ceProductProofFiles);
        ceDocFiles = ceDocFiles == null ? List.of() : List.copyOf(ceDocFiles);
        ceIfuFiles = ceIfuFiles == null ? List.of() : List.copyOf(ceIfuFiles);
        ceOtherFiles = ceOtherFiles == null ? List.of() : List.copyOf(ceOtherFiles);
    }
}
