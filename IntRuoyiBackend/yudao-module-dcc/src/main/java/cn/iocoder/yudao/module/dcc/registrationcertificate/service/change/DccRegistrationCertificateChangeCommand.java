package cn.iocoder.yudao.module.dcc.registrationcertificate.service.change;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record DccRegistrationCertificateChangeCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        LocalDate approvalDate,
        Map<String, String> structuredValues,
        String otherDescription,
        Boolean entrustedProduction,
        Boolean selfProduction,
        String entrustedEnterprisesJson,
        String voidReason,
        MultipartFile file,
        List<String> changeTypes, List<MultipartFile> attachments, List<MultipartFile> productDescriptionFiles, Long sourceRequestId, List<Long> retainedFileIds, List<MultipartFile> additionalPrimaryFiles,
        List<MultipartFile> fdaSummaryFiles, List<MultipartFile> fdaLabelingFiles, List<MultipartFile> fdaOtherFiles,
        List<MultipartFile> ceProductProofFiles, List<MultipartFile> ceDocFiles, List<MultipartFile> ceIfuFiles, List<MultipartFile> ceOtherFiles,
        List<MultipartFile> modelSpecificationFiles, List<MultipartFile> technicalRequirementFiles, List<MultipartFile> otherChangeFiles,
        List<MultipartFile> fdaIndicationsFiles, List<MultipartFile> domesticInstructionFiles, List<MultipartFile> fdaListingFiles) {
    public DccRegistrationCertificateChangeCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        LocalDate approvalDate,
        Map<String, String> structuredValues,
        String otherDescription,
        Boolean entrustedProduction,
        Boolean selfProduction,
        String entrustedEnterprisesJson,
        String voidReason,
        MultipartFile file,
        List<String> changeTypes, List<MultipartFile> attachments, List<MultipartFile> productDescriptionFiles, Long sourceRequestId, List<Long> retainedFileIds, List<MultipartFile> additionalPrimaryFiles,
        List<MultipartFile> fdaSummaryFiles, List<MultipartFile> fdaLabelingFiles, List<MultipartFile> fdaOtherFiles,
        List<MultipartFile> ceProductProofFiles, List<MultipartFile> ceDocFiles, List<MultipartFile> ceIfuFiles, List<MultipartFile> ceOtherFiles,
        List<MultipartFile> modelSpecificationFiles, List<MultipartFile> technicalRequirementFiles, List<MultipartFile> otherChangeFiles,
        List<MultipartFile> fdaIndicationsFiles) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, approvalDate, structuredValues, otherDescription, entrustedProduction, selfProduction, entrustedEnterprisesJson, voidReason, file, changeTypes, attachments, productDescriptionFiles, sourceRequestId, retainedFileIds, additionalPrimaryFiles, fdaSummaryFiles, fdaLabelingFiles, fdaOtherFiles, ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, modelSpecificationFiles, technicalRequirementFiles, otherChangeFiles, fdaIndicationsFiles, List.of(), List.of());
    }

    public DccRegistrationCertificateChangeCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        LocalDate approvalDate,
        Map<String, String> structuredValues,
        String otherDescription,
        Boolean entrustedProduction,
        Boolean selfProduction,
        String entrustedEnterprisesJson,
        String voidReason,
        MultipartFile file,
        List<String> changeTypes, List<MultipartFile> attachments, List<MultipartFile> productDescriptionFiles, Long sourceRequestId, List<Long> retainedFileIds, List<MultipartFile> additionalPrimaryFiles,
        List<MultipartFile> fdaSummaryFiles, List<MultipartFile> fdaLabelingFiles, List<MultipartFile> fdaOtherFiles,
        List<MultipartFile> ceProductProofFiles, List<MultipartFile> ceDocFiles, List<MultipartFile> ceIfuFiles, List<MultipartFile> ceOtherFiles,
        List<MultipartFile> modelSpecificationFiles, List<MultipartFile> technicalRequirementFiles, List<MultipartFile> otherChangeFiles) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, approvalDate, structuredValues, otherDescription, entrustedProduction, selfProduction, entrustedEnterprisesJson, voidReason, file, changeTypes, attachments, productDescriptionFiles, sourceRequestId, retainedFileIds, additionalPrimaryFiles, fdaSummaryFiles, fdaLabelingFiles, fdaOtherFiles, ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, modelSpecificationFiles, technicalRequirementFiles, otherChangeFiles, List.of());
    }

    public DccRegistrationCertificateChangeCommand {
        fdaListingFiles = fdaListingFiles == null ? List.of() : List.copyOf(fdaListingFiles);
        domesticInstructionFiles = domesticInstructionFiles == null ? List.of() : List.copyOf(domesticInstructionFiles);
        fdaIndicationsFiles = fdaIndicationsFiles == null ? List.of() : List.copyOf(fdaIndicationsFiles);
 additionalPrimaryFiles = additionalPrimaryFiles == null ? List.of() : List.copyOf(additionalPrimaryFiles); fdaSummaryFiles=fdaSummaryFiles==null?List.of():List.copyOf(fdaSummaryFiles); fdaLabelingFiles=fdaLabelingFiles==null?List.of():List.copyOf(fdaLabelingFiles); fdaOtherFiles=fdaOtherFiles==null?List.of():List.copyOf(fdaOtherFiles); ceProductProofFiles=ceProductProofFiles==null?List.of():List.copyOf(ceProductProofFiles); ceDocFiles=ceDocFiles==null?List.of():List.copyOf(ceDocFiles); ceIfuFiles=ceIfuFiles==null?List.of():List.copyOf(ceIfuFiles); ceOtherFiles=ceOtherFiles==null?List.of():List.copyOf(ceOtherFiles); modelSpecificationFiles=modelSpecificationFiles==null?List.of():List.copyOf(modelSpecificationFiles); technicalRequirementFiles=technicalRequirementFiles==null?List.of():List.copyOf(technicalRequirementFiles); otherChangeFiles=otherChangeFiles==null?List.of():List.copyOf(otherChangeFiles); }

    public DccRegistrationCertificateChangeCommand(Long tenantId,Long actorId,String idempotencyKey,String requestTraceId,Long certificateId,Integer expectedRowVersion,LocalDate approvalDate,Map<String,String> structuredValues,String otherDescription,Boolean entrustedProduction,Boolean selfProduction,String entrustedEnterprisesJson,String voidReason,MultipartFile file,List<String> changeTypes,List<MultipartFile> attachments,List<MultipartFile> productDescriptionFiles,Long sourceRequestId,List<Long> retainedFileIds,List<MultipartFile> additionalPrimaryFiles,List<MultipartFile> fdaSummaryFiles,List<MultipartFile> fdaLabelingFiles,List<MultipartFile> fdaOtherFiles,List<MultipartFile> ceProductProofFiles,List<MultipartFile> ceDocFiles,List<MultipartFile> ceIfuFiles,List<MultipartFile> ceOtherFiles){this(tenantId,actorId,idempotencyKey,requestTraceId,certificateId,expectedRowVersion,approvalDate,structuredValues,otherDescription,entrustedProduction,selfProduction,entrustedEnterprisesJson,voidReason,file,changeTypes,attachments,productDescriptionFiles,sourceRequestId,retainedFileIds,additionalPrimaryFiles,fdaSummaryFiles,fdaLabelingFiles,fdaOtherFiles,ceProductProofFiles,ceDocFiles,ceIfuFiles,ceOtherFiles,List.of(),List.of(),List.of());}

    public DccRegistrationCertificateChangeCommand(Long tenantId,Long actorId,String idempotencyKey,String requestTraceId,Long certificateId,Integer expectedRowVersion,LocalDate approvalDate,Map<String,String> structuredValues,String otherDescription,Boolean entrustedProduction,Boolean selfProduction,String entrustedEnterprisesJson,String voidReason,MultipartFile file,List<String> changeTypes,List<MultipartFile> attachments,List<MultipartFile> productDescriptionFiles,Long sourceRequestId,List<Long> retainedFileIds,List<MultipartFile> additionalPrimaryFiles){this(tenantId,actorId,idempotencyKey,requestTraceId,certificateId,expectedRowVersion,approvalDate,structuredValues,otherDescription,entrustedProduction,selfProduction,entrustedEnterprisesJson,voidReason,file,changeTypes,attachments,productDescriptionFiles,sourceRequestId,retainedFileIds,additionalPrimaryFiles,List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of());}

    public DccRegistrationCertificateChangeCommand(
        Long tenantId,
        Long actorId,
        String idempotencyKey,
        String requestTraceId,
        Long certificateId,
        Integer expectedRowVersion,
        LocalDate approvalDate,
        Map<String, String> structuredValues,
        String otherDescription,
        Boolean entrustedProduction,
        Boolean selfProduction,
        String entrustedEnterprisesJson,
        String voidReason,
        MultipartFile file,
        List<String> changeTypes, List<MultipartFile> attachments, List<MultipartFile> productDescriptionFiles, Long sourceRequestId, List<Long> retainedFileIds) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion, approvalDate, structuredValues, otherDescription, entrustedProduction, selfProduction, entrustedEnterprisesJson, voidReason, file, changeTypes, attachments, productDescriptionFiles, sourceRequestId, retainedFileIds, List.of());
    }


    public DccRegistrationCertificateChangeCommand(Long tenantId,Long actorId,String idempotencyKey,String requestTraceId,
            Long certificateId,Integer expectedRowVersion,LocalDate approvalDate,Map<String,String> structuredValues,
            String otherDescription,Boolean entrustedProduction,Boolean selfProduction,String entrustedEnterprisesJson,
            String voidReason,MultipartFile file,List<String> changeTypes,List<MultipartFile> attachments,List<MultipartFile> productDescriptionFiles) {
        this(tenantId,actorId,idempotencyKey,requestTraceId,certificateId,expectedRowVersion,approvalDate,structuredValues,
                otherDescription,entrustedProduction,selfProduction,entrustedEnterprisesJson,voidReason,file,changeTypes,attachments,productDescriptionFiles,null,List.of());
    }

    public DccRegistrationCertificateChangeCommand(Long tenantId,Long actorId,String idempotencyKey,String requestTraceId,
            Long certificateId,Integer expectedRowVersion,LocalDate approvalDate,Map<String,String> structuredValues,
            String otherDescription,Boolean entrustedProduction,Boolean selfProduction,String entrustedEnterprisesJson,
            String voidReason,MultipartFile file,List<String> changeTypes) {
        this(tenantId,actorId,idempotencyKey,requestTraceId,certificateId,expectedRowVersion,approvalDate,structuredValues,
                otherDescription,entrustedProduction,selfProduction,entrustedEnterprisesJson,voidReason,file,changeTypes,List.of(),List.of());
    }

    public DccRegistrationCertificateChangeCommand(Long tenantId, Long actorId, String idempotencyKey,
                                                   String requestTraceId, Long certificateId,
                                                   Integer expectedRowVersion, LocalDate approvalDate,
                                                   Map<String, String> structuredValues, String otherDescription,
                                                   Boolean entrustedProduction, Boolean selfProduction,
                                                   String entrustedEnterprisesJson, String voidReason,
                                                   MultipartFile file) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion,
                approvalDate, structuredValues, otherDescription, entrustedProduction, selfProduction,
                entrustedEnterprisesJson, voidReason, file, null);
    }

    public DccRegistrationCertificateChangeCommand(Long tenantId, Long actorId, String idempotencyKey,
                                                   String requestTraceId, Long certificateId,
                                                   Integer expectedRowVersion, LocalDate approvalDate,
                                                   Map<String, String> structuredValues, String otherDescription,
                                                   Boolean entrustedProduction, Boolean selfProduction,
                                                   String entrustedEnterprisesJson, String voidReason) {
        this(tenantId, actorId, idempotencyKey, requestTraceId, certificateId, expectedRowVersion,
                approvalDate, structuredValues, otherDescription, entrustedProduction, selfProduction,
                entrustedEnterprisesJson, voidReason, null, null);
    }
}
