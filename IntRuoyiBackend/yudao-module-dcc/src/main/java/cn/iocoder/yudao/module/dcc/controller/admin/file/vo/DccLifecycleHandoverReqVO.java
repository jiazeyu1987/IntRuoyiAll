package cn.iocoder.yudao.module.dcc.controller.admin.file.vo;
import jakarta.validation.constraints.*;
import lombok.Data;
@Data
public class DccLifecycleHandoverReqVO {
 @NotBlank @Size(max=64) private String id;
 @NotNull @Positive private Long previousAssigneeUserId;
 @NotNull @Positive private Long assigneeUserId;
 @NotBlank @Pattern(regexp="RESIGNATION|TRANSFER") private String lifecycleDocumentType;
 @NotBlank @Size(max=64) private String lifecycleDocumentNo;
 @NotBlank @Size(max=500) private String reason;
 @NotBlank private String password;
}
