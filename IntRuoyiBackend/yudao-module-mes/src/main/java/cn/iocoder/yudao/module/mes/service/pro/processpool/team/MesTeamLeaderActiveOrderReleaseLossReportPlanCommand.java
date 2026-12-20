package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderReleaseLossReportPlanCommand {

    /** 完工预览与锁定提交使用同一校验；普通详情和其他损耗写入不接受旧模拟来源。 */
    private boolean completionCheck;
    private Long tenantId;
    private Long activeOrderId;
    private Long workOrderId;
    private Long routeId;
    private Long routeVersionId;
    private Long productId;
    private String batchCode;
    private String sourceSnapshotHash;
    /** Additional unreviewed reports already recorded as exceptions, never formal loss evidence. */
    private java.util.Set<Long> pendingEventIds = java.util.Set.of();
    private List<MesProcessPoolActiveOrderProcessSnapshotDO> processSnapshots;
}
