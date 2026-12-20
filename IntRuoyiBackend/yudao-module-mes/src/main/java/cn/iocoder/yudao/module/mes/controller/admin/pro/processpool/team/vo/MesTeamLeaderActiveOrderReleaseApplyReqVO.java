package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "管理后台 - MES 生产组长活跃订单申请放行 Request VO")
@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderReleaseApplyReqVO {

    @Schema(description = "活跃订单记录编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "8101")
    @NotNull
    private Long activeOrderId;

    @Schema(description = "完工时未查到补料单，明确确认无补料信息")
    private Boolean confirmNoReplenishmentInfo;

    /** 用户明确确认按当前实际进度完工。 */
    private Boolean confirmIncompleteProgress;
    /** 本轮成品计量工序快照，数量只能由服务端从已复核产出计算。 */
    private Long outputSnapshotId;
    /** 仅整单返工经组长明确确认时使用本轮产出替代前轮。 */
    private Boolean wholeOrderRework;
    /** 组长在预览中确认的旧版模拟零损耗来源摘要；不得用于正式报工。 */
    @jakarta.validation.constraints.Pattern(regexp = "[a-f0-9]{64}")
    private String simulationLossReviewKey;

    @Schema(description = "请求幂等键", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "active-order-release-8101-20260808120000")
    @NotBlank
    @Size(max = 128)
    @Pattern(regexp = "[\\x21-\\x7E]+")
    private String idempotencyKey;

    @Schema(description = "申请说明", example = "生产与检验均已完成，申请负责人放行")
    @Size(max = 500)
    private String applyRemark;
}
