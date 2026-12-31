package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.PqcOrderContext;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionFileService;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - MES 工序池提交事件只读详情 Response VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProcessPoolTimelineDetailRespVO extends ProcessPoolTimelineEventRespVO {

    @Schema(description = "只读动作边界")
    private ReadonlyActions readonlyActions;

    @Schema(description = "PQC工序详情中本人有权查看的逐次提交，独立于复核签名分组")
    private List<PqcProcessSubmission> pqcProcessSubmissions;

    @Schema(description = "本工序可见检验提交实际使用的检验规程原件")
    private List<MesPqcInspectionFileService.Link> inspectionFiles;

    @Schema(description = "已授权检验记录对应的生产订单和逐工序报工")
    private PqcOrderContext pqcOrderContext;

    @Data
    @Accessors(chain = true)
    public static class PqcProcessSubmission {
        private Long id;
        private LocalDateTime submittedAt;
        private LocalDateTime initialSubmittedAt;
        private String actualEmployeeUserName;
        private Long signatureId;
        private String signerName;
        private LocalDateTime signedAt;
        private LocalDateTime completedAt;
        private Long qaProcessId;
        private String qaProcessName;
        private String inspectionType;
        private Integer roundNo;
        private String submissionReviewStatus;
        private String originalPayloadJson;
    }

    @Schema(description = "管理后台 - MES 工序池时间轴只读动作边界")
    @Data
    @Accessors(chain = true)
    public static class ReadonlyActions {

        @Schema(description = "是否允许修改原始记录")
        private Boolean canModifyOriginalRecord;

        @Schema(description = "是否允许生成审核副本")
        private Boolean canGenerateAuditCopy;

        @Schema(description = "是否允许执行 FIFO 分配")
        private Boolean canExecuteFifoAllocation;

    }

}
