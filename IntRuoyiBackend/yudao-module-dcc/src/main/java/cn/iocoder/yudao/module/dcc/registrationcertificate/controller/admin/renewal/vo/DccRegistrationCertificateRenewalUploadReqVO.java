package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.renewal.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

@Data
public class DccRegistrationCertificateRenewalUploadReqVO {

    @NotNull
    @Positive
    private Integer expectedRowVersion;
    @Positive
    private Long sourceRequestId;
    @NotNull
    @Positive
    private Long currentVersionId;
    @NotNull(message = "请填写批准日期")
    @DateTimeFormat(iso = DATE)
    private LocalDate approvalDate;
    @DateTimeFormat(iso = DATE)
    private LocalDate effectiveDate;
    @NotNull(message = "请填写有效期至")
    @DateTimeFormat(iso = DATE)
    private LocalDate expiryDate;
    private Boolean categoryChanged;
    @Size(max = 128)
    private String certificateNo;
    @Size(max = 64)
    private String classification;
    @Size(max = 65535)
    private String ceCertificatesJson;
    @NotNull
    private MultipartFile file;
    private List<MultipartFile> attachments;
    private List<MultipartFile> domesticModelFiles;
    private List<MultipartFile> domesticTechnicalFiles;
    private List<MultipartFile> domesticOtherFiles;
    private List<MultipartFile> domesticInstructionFiles;

    private List<MultipartFile> ceProductProofFiles;
    private List<MultipartFile> ceDocFiles;
    private List<MultipartFile> ceIfuFiles;
    private List<MultipartFile> ceOtherFiles;
    private Boolean voidOriginalCertificate;
    private List<@Positive Long> voidChangeIds;
}
