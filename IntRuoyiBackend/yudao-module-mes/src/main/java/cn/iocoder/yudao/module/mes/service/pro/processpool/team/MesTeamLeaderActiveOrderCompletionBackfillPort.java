package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;

import java.util.List;

/**
 * Flow-2/3/5 adapter for formal completion sources and Tx-A material writes.
 * Implementations must participate in the caller transaction and must never create a batch execution.
 */
public interface MesTeamLeaderActiveOrderCompletionBackfillPort {

    /** Read-only check of the production evidence used by prepare; never locks or freezes a source. */
    List<MesOrderException> previewProductionBlockers(MesProcessPoolActiveOrderDO order,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots, List<MesProcessPoolReportAllocationDO> allocations,
            List<MesProcessPoolOrderProcessCompletionDO> completions, MesTeamLeaderActiveOrderCompletionProgress progress,
            MesTeamLeaderActiveOrderReleaseLossSourceReadResult loss);

    /**
     * Reads the current formal source snapshot without materializing any Tx-A document.
     * Replay handling uses this read to prevent returning a stale immutable receipt.
     */
    boolean matchesReceiptSources(Long leaderUserId, MesProcessPoolActiveOrderDO activeOrder,
                                  MesTeamLeaderActiveOrderCompletionCommand command,
                                  cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO receipt);

    MesTeamLeaderActiveOrderCompletionBackfillDraft prepare(
            Long leaderUserId, MesProcessPoolActiveOrderDO activeOrder,
            MesTeamLeaderActiveOrderCompletionCommand command);

    void write(MesTeamLeaderActiveOrderCompletionBackfillDraft draft, Long activeOrderId);
}
