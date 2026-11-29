package cn.iocoder.yudao.module.erp.controller.admin.sync.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class ErpKingdeeResumeSyncReqVO {
    @NotNull
    @Positive
    private Long runId;
    @NotBlank
    private String syncType;
}
