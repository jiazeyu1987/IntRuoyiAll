package cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - DCC 项目代码 Response VO")
@Data
public class DccProjectCodeRespVO {

    private Long id;
    private boolean canReadProjectFiles;
    private Long productMasterId;
    private String docControlNo;
    private String projectName;
    private String projectCode;
    private String category;
    private String commissionedProduction;
    private String projectLeader;
    private Long projectLeaderUserId;
    private String defaultAttributesJson;
    private String projectEngineer;
    private String storageLocation;
    private String priority;
    private String status;
    private Long associatedFileCount;
    @Schema(description = "Word 批记录总识别 JSON")
    private String batchRecordTotalRecognitionJson;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
