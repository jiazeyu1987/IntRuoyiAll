package cn.iocoder.yudao.module.dcc.controller.admin.file.vo;

import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@Data
public class DccControlledFileHistoricalImportReqVO {
    @NotNull @Positive private Long dccProjectCodeId;
    @NotNull @Positive private Long projectFolderId;
    @NotNull @Positive private Long categoryId;
    @NotNull @Positive private Long fileTypeTaxonomyId;
    @NotBlank @Size(max=128) private String fileNumber;
    @NotBlank @Size(max=64) private String versionNo;
    @NotBlank @Size(max=100) private String idempotencyKey;
    @Positive private Long predecessorId;
    @Positive private Long originalFolderId;
    @PositiveOrZero private Long obsoleteFolderId; // 0 为作废文件夹根节点
    @Size(max=256) private String fileName;
    private Boolean changeFormIncluded;
    @lombok.ToString.Exclude
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String signaturePassword;
    private MultipartFile changeForm;
    @NotNull private MultipartFile file;
    private List<@NotNull MultipartFile> attachments;
}
