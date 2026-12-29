package cn.iocoder.yudao.module.dcc.controller.admin.file.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DccSignoffAssignmentReqVO {
    @NotBlank private String taskId;
    @jakarta.validation.constraints.NotEmpty
    private java.util.List<@NotNull @jakarta.validation.constraints.Positive Long> assigneeUserIds;
    @NotBlank private String password;
    @jakarta.validation.constraints.Size(max = 1000, message = "指派意见不能超过1000个字符")
    private String reason;
    /** Original associations removed by this signed assignment; earlier evidence remains immutable. */
    private java.util.List<@NotNull @jakarta.validation.constraints.Positive Long> removedRelatedMasterIds;
    /** Selected related-file responsibilities, persisted inside this signed assignment transaction. */
    private java.util.List<cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationContracts.Arrangement> relationArrangements;
    /** New fixed versions appended in this signed assignment; never replaces an earlier stage's snapshot. */
    private java.util.List<@NotNull @jakarta.validation.constraints.Positive Long> supplementalRelatedControlledFileIds;
}
