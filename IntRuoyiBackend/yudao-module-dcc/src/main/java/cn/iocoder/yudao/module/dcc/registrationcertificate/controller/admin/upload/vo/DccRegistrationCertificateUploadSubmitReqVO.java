package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

@Schema(description = "管理后台 - 注册证上传提交请求参数")
@Data
public class DccRegistrationCertificateUploadSubmitReqVO {

    @Schema(description = "实际项目代码编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择系统项目代码")
    @Positive(message = "请选择系统项目代码")
    private Long projectCodeId;

    @Schema(description = "授权公司编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择公司名称")
    @Positive(message = "请选择公司名称")
    private Long companyId;

    @Schema(description = "国内产品中文名称必填，CE、FDA 产品名称备注选填")
    @Size(max = 255, message = "产品名称长度不能超过255个字符")
    private String productName;

    @Schema(description = "注册证号", requiredMode = Schema.RequiredMode.REQUIRED)
    @Size(max = 128, message = "注册证号长度不能超过128个字符")
    private String certificateNo;

    @Schema(description = "首次获证日期：国内必填，CE可选")
    @DateTimeFormat(iso = DATE)
    private LocalDate firstObtainedDate;

    @Schema(description = "生效日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @DateTimeFormat(iso = DATE)
    private LocalDate effectiveDate;

    @Schema(description = "有效期至", requiredMode = Schema.RequiredMode.REQUIRED)
    @DateTimeFormat(iso = DATE)
    private LocalDate expiryDate;

    @Schema(description = "类别", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "类别不能为空")
    @Size(max = 64, message = "类别长度不能超过64个字符")
    private String classification;

    @Schema(description = "是否委托生产", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean entrustedProduction;

    @Schema(description = "是否自行生产", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean selfProduction;

    @Schema(description = "受托企业编号列表")
    private List<@NotNull(message = "受托企业不能为空") @Positive(message = "受托企业不能为空") Long> entrustedEnterpriseIds;
    private List<String> entrustedEnterpriseNames;

    @Schema(description = "备注")
    @Size(max = 1024, message = "备注长度不能超过1024个字符")
    private String remark;

    @Schema(description = "注册证文件", requiredMode = Schema.RequiredMode.REQUIRED)
    private MultipartFile file;
    private List<MultipartFile> additionalPrimaryFiles;
    @NotBlank(message = "请选择注册证类型并填写完整证件信息")
    @Size(max = 65535)
    private String factsJson;
    private List<MultipartFile> attachments;
    private List<MultipartFile> domesticModelFiles;
    private List<MultipartFile> domesticTechnicalFiles;
    private List<MultipartFile> domesticInstructionFiles;
    private List<MultipartFile> domesticOtherFiles;
    private List<MultipartFile> fdaIndicationsFiles;
    private List<MultipartFile> fdaListingFiles;

    private List<MultipartFile> productDescriptionFiles;
    private List<MultipartFile> fdaSummaryFiles;
    private List<MultipartFile> fdaLabelingFiles;
    private List<MultipartFile> fdaOtherFiles;
    private List<MultipartFile> ceProductProofFiles;
    private List<MultipartFile> ceProductListProofFiles;
    private List<MultipartFile> ceDocFiles;
    private List<MultipartFile> ceIfuFiles;
    private List<MultipartFile> ceOtherFiles;
    @Positive private Long sourceRequestId;
    private java.util.UUID draftId;
    @Positive private Integer draftRevision;
    private List<@NotNull @Positive Long> draftFileIds;
    @Schema(description = "从办理任务提交时的任务编号，普通新建不填写")
    @Positive private Long handlingTaskId;
    private List<@Positive Long> retainedFileIds;

    @jakarta.validation.constraints.AssertTrue(message = "请选择受托企业")
    public boolean isEntrustedEnterpriseValid() {
        if (entrustedProduction == null) {
            return true;
        }
        boolean hasEntrustedEnterprise = (entrustedEnterpriseIds != null && !entrustedEnterpriseIds.isEmpty()) || (entrustedEnterpriseNames != null && !entrustedEnterpriseNames.isEmpty());
        return entrustedProduction ? hasEntrustedEnterprise : !hasEntrustedEnterprise;
    }

    /** Only invoked with the authenticated draft's server-owned slot, never a client-provided target field. */
    public void attachDraftFile(String slot, MultipartFile saved) {
        switch (slot) {
            case "file" -> {
                if (file == null) file = saved;
                else additionalPrimaryFiles = append(additionalPrimaryFiles, saved);
            }
            case "domesticModelFiles" -> domesticModelFiles = append(domesticModelFiles, saved);
            case "domesticTechnicalFiles" -> domesticTechnicalFiles = append(domesticTechnicalFiles, saved);
            case "domesticInstructionFiles" -> domesticInstructionFiles = append(domesticInstructionFiles, saved);
            case "domesticOtherFiles" -> domesticOtherFiles = append(domesticOtherFiles, saved);
            case "ceProductProofFiles" -> ceProductProofFiles = append(ceProductProofFiles, saved);
            case "ceProductListProofFiles" -> ceProductListProofFiles = append(ceProductListProofFiles, saved);
            case "ceDocFiles" -> ceDocFiles = append(ceDocFiles, saved);
            case "ceIfuFiles" -> ceIfuFiles = append(ceIfuFiles, saved);
            case "ceOtherFiles" -> ceOtherFiles = append(ceOtherFiles, saved);
            case "fdaSummaryFiles" -> fdaSummaryFiles = append(fdaSummaryFiles, saved);
            case "fdaIndicationsFiles" -> fdaIndicationsFiles = append(fdaIndicationsFiles, saved);
            case "fdaLabelingFiles" -> fdaLabelingFiles = append(fdaLabelingFiles, saved);
            case "fdaOtherFiles" -> fdaOtherFiles = append(fdaOtherFiles, saved);
            case "fdaListingFiles" -> fdaListingFiles = append(fdaListingFiles, saved);
            default -> throw new IllegalArgumentException("未知的草稿材料分类：" + slot);
        }
    }

    private static List<MultipartFile> append(List<MultipartFile> files, MultipartFile saved) {
        var result = files == null ? new java.util.ArrayList<MultipartFile>() : new java.util.ArrayList<>(files);
        result.add(saved);
        return result;
    }

    public DccRegistrationCertificateUploadCommand toCommand() {
        return new DccRegistrationCertificateUploadCommand(
                projectCodeId, companyId, productName, certificateNo, firstObtainedDate,
                effectiveDate, expiryDate, classification, entrustedProduction, selfProduction,
                entrustedEnterpriseIds, remark, file, factsJson, attachments, productDescriptionFiles, sourceRequestId, retainedFileIds, handlingTaskId, additionalPrimaryFiles, fdaSummaryFiles, fdaLabelingFiles, fdaOtherFiles, ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, domesticModelFiles, domesticTechnicalFiles, domesticInstructionFiles, domesticOtherFiles, fdaIndicationsFiles, ceProductListProofFiles, entrustedEnterpriseNames, fdaListingFiles);
    }
}
