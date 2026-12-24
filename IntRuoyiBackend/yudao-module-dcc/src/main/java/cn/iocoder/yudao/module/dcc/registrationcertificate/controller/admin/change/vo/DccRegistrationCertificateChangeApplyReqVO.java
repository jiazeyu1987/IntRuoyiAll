package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Data
public class DccRegistrationCertificateChangeApplyReqVO {

    @NotNull
    @Positive
    private Integer expectedRowVersion;
    private LocalDate approvalDate;
    private List<@Size(max = 64) String> changeTypes;
    private Map<@Size(max = 64) String, @Size(max = 65535) String> structuredValues;
    @Size(max = 4096)
    private String otherDescription;
    private Boolean entrustedProduction;
    private Boolean selfProduction;
    private String entrustedEnterprisesJson;
    private MultipartFile file;
    private List<MultipartFile> additionalPrimaryFiles;
    @Positive
    private Long sourceRequestId;
    private List<@Positive Long> retainedFileIds;
    private List<MultipartFile> attachments;
    private List<MultipartFile> fdaIndicationsFiles;
    private List<MultipartFile> fdaListingFiles;

    private List<MultipartFile> productDescriptionFiles;
    private List<MultipartFile> fdaSummaryFiles;
    private List<MultipartFile> fdaLabelingFiles;
    private List<MultipartFile> fdaOtherFiles;
    private List<MultipartFile> ceProductProofFiles;
    private List<MultipartFile> ceDocFiles;
    private List<MultipartFile> ceIfuFiles;
    private List<MultipartFile> ceOtherFiles;
    private List<MultipartFile> modelSpecificationFiles;
    private List<MultipartFile> technicalRequirementFiles;
    private List<MultipartFile> otherChangeFiles;
    private List<MultipartFile> domesticInstructionFiles;
}
