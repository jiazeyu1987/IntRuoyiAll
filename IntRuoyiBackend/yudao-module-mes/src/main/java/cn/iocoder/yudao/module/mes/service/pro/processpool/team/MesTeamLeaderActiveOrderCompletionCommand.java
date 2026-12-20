package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderCompletionCommand {

    private Long activeOrderId;
    private Boolean confirmNoReplenishmentInfo;

    /** 用户明确确认按当前实际进度完工。 */
    private Boolean confirmIncompleteProgress;
    /** 本轮成品计量工序快照，数量只能由服务端从已复核产出计算。 */
    private Long outputSnapshotId;
    /** 仅整单返工经组长明确确认时使用本轮产出替代前轮。 */
    private Boolean wholeOrderRework;
    /** 组长在预览中确认的旧版模拟零损耗来源摘要；不得用于正式报工。 */
    private String simulationLossReviewKey;
    /** Internal only: rebuilt from server evidence, never copied from a request VO. */
    private java.util.List<MesOrderException> orderExceptions = java.util.List.of();
    private Integer expectedVersion;
    private String idempotencyKey;
}
