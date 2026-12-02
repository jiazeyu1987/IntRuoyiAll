package cn.iocoder.yudao.module.bpm.api.task.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

/** Domain services supply task facts; names and tenant are read from persisted accounts. */
@Data
public class BpmLifecycleHandoverRecordReqDTO {
    @NotBlank @Pattern(regexp = "EDHR_TASK|DCC_TASK") private String sourceType;
    @NotBlank @Size(max = 64) private String taskId;
    @NotBlank @Size(max = 255) private String taskName;
    @Size(max = 64) private String processInstanceId;
    @NotNull @Positive private Long previousUserId;
    @NotNull @Positive private Long recipientId;
    @NotBlank @Pattern(regexp = "RESIGNATION|TRANSFER") private String documentType;
    @NotBlank @Size(max = 64) private String documentNo;
    @NotBlank @Size(max = 500) private String reason;
    @NotNull @Positive private Long actorId;
}
