package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import java.util.List;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "管理后台 - MES 班组长活跃订单候选 Response VO")
@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderCandidateRespVO {

    @Schema(description = "生产工单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "9001")
    private Long workOrderId;

    @Schema(description = "生产工单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "WO-9001")
    private String workOrderCode;

    @Schema(description = "正式绑定的项目代码")
    private String projectCode;

    @Schema(description = "产品名称")
    private String productName;
    private List<MesRouteMaterialGroups.Choice> materialChoices;

    @Schema(description = "候选动作状态", requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"ADDABLE", "REUSABLE", "RECOVERABLE", "BLOCKED"}, example = "RECOVERABLE")
    private String candidateState;

    @Schema(description = "是否满足加入活跃订单池前置条件", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean eligible;

    @Schema(description = "暂不符合加入条件的原因", example = "缺少已发布QA规程")
    private String ineligibleReason;
}
