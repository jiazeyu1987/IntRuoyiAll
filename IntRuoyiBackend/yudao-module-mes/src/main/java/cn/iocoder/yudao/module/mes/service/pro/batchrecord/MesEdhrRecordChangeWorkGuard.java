package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrRecordChangeEventDO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import java.util.Objects;

/** Approved changes are scoped to the exact batch, source and target record. */
@Component
public class MesEdhrRecordChangeWorkGuard {
    @Resource private MesProEdhrRecordChangeEventMapper events;
    @Resource private MesProBatchRecordExecutionMapper executions;
    @Resource private MesEdhrRecordChangeApprovalEvidence evidence;
    @Resource private MesProEdhrBatchExecutionArchiveMapper archives;

    public void requireApproved(Long eventId, Long batchId, Long sourceId, Long targetId, boolean released) {
        var event = events.selectById(eventId);
        if (event == null || !Objects.equals(batchId, event.getBatchExecutionId())
                || !"EXECUTION".equals(event.getTargetScope())) fail();
        evidence.requireApproved(event);
        var target = executions.selectById(targetId);
        if (target == null || !Objects.equals(batchId, target.getBatchExecutionId())
                || Boolean.FALSE.equals(target.getActiveRevisionFlag()) || target.getSupersededByExecutionId() != null) fail();
        if ("REOPEN".equals(event.getChangeType())) {
            if (!Objects.equals(event.getExecutionId(), targetId) || !Objects.equals(sourceId, targetId)
                    || !Integer.valueOf(5).equals(target.getStatus())
                    || !Objects.equals(target.getReopenedByChangeEventId(), eventId)) fail();
        } else if ("SUPPLEMENT".equals(event.getChangeType())) {
            if (!Objects.equals(event.getSourceExecutionId(), sourceId) || !Objects.equals(event.getNewExecutionId(), targetId)
                    || !Boolean.TRUE.equals(target.getSupplementFlag())
                    || !Objects.equals(target.getSupplementSourceExecutionId(), sourceId)
                    || !Integer.valueOf(MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_DRAFT).equals(target.getStatus())) fail();
        } else fail();
        if (released) {
            var reopen = events.selectList(new LambdaQueryWrapperX<MesProEdhrRecordChangeEventDO>()
                    .eq(MesProEdhrRecordChangeEventDO::getBatchExecutionId, batchId)
                    .eq(MesProEdhrRecordChangeEventDO::getTargetScope, "BATCH")
                    .eq(MesProEdhrRecordChangeEventDO::getChangeType, "REOPEN")
                    .eq(MesProEdhrRecordChangeEventDO::getChangeStatus, "EFFECTIVE")
                    .orderByDesc(MesProEdhrRecordChangeEventDO::getId));
            if (reopen.isEmpty()) fail();
            var batchEvent = reopen.get(0);
            evidence.requireApproved(batchEvent);
            if (event.getEffectiveAt().isBefore(batchEvent.getEffectiveAt())) fail();
            var history = archives.selectListByBatchExecutionId(batchId);
            if (!history.isEmpty()) {
                var latest = history.get(0);
                if (!Boolean.FALSE.equals(latest.getArchiveValidFlag())
                        || !Objects.equals(latest.getInvalidatedByChangeEventId(), batchEvent.getId())
                        || !Objects.equals(batchEvent.getSourceArchiveId(), latest.getId())) fail();
            } else if (batchEvent.getSourceArchiveId() != null) fail();
        }
    }
    private void fail() { throw new IllegalStateException("记录变更批准与当前批次、来源或目标表单不一致"); }
}
