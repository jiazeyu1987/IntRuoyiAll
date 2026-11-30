package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.module.erp.dal.dataobject.sync.*;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class ErpKingdeeSyncCheckpointService {
    private final ErpKingdeeSyncCheckpointMapper checkpointMapper;
    private final ErpKingdeeSyncRunMapper runMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public ErpKingdeeSyncCheckpointDO open(Long runId, String fingerprint, String mode) {
        var run = requireRun(runId, 10);
        if (fingerprint == null || fingerprint.isBlank()
                || !ErpKingdeeResumeCapabilities.supportsMode(run.getSyncType(), mode))
            throw new IllegalArgumentException("断点来源指纹和模式不能为空");
        ErpKingdeeSyncCheckpointDO checkpoint = get(runId);
        if (checkpoint != null) {
            if (!run.getSyncType().equals(checkpoint.getSyncType()) || !fingerprint.equals(checkpoint.getSourceFingerprint()) || !mode.equals(checkpoint.getMode()))
                throw new IllegalStateException("断点来源或同步模式与原任务不一致");
            return checkpoint;
        }
        checkpoint = ErpKingdeeSyncCheckpointDO.builder().runId(runId)
                .syncType(run.getSyncType()).sourceFingerprint(fingerprint).mode(mode)
                .exhausted(false).resumeCount(0).build();
        checkpointMapper.insert(checkpoint);
        return checkpoint;
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void advance(Long runId, String cursor) {
        requireRun(runId, 10);
        if (cursor == null || cursor.isBlank()) throw new IllegalArgumentException("断点游标不能为空");
        ErpKingdeeSyncCheckpointDO checkpoint = get(runId);
        if (checkpoint == null || !Boolean.FALSE.equals(checkpoint.getExhausted()))
            throw new IllegalStateException("断点不存在或已完成");
        checkpoint.setCursorJson(cursor);
        if (checkpointMapper.updateById(checkpoint) != 1) throw new IllegalStateException("断点保存失败");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void finish(Long runId) {
        requireRun(runId, 10);
        ErpKingdeeSyncCheckpointDO checkpoint = get(runId);
        if (checkpoint == null) throw new IllegalStateException("断点不存在");
        if (Boolean.TRUE.equals(checkpoint.getExhausted())) return;
        checkpoint.setExhausted(true);
        if (checkpointMapper.updateById(checkpoint) != 1) throw new IllegalStateException("断点完成保存失败");
    }

    @Transactional(readOnly = true)
    public ErpKingdeeSyncCheckpointDO get(Long runId) {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        if (runId == null) throw new IllegalArgumentException("运行编号不能为空");
        return checkpointMapper.selectByRunId(runId);
    }

    @Transactional(readOnly = true)
    public ErpKingdeeSyncCheckpointDO requireResumable(Long runId) {
        var run = requireRun(runId, 30);
        if (runMapper.hasLaterWrites(runId, run.getSyncType()))
            throw new IllegalStateException("同类型后续运行已写入数据，请重新全量同步，避免旧断点覆盖新数据");
        ErpKingdeeSyncCheckpointDO checkpoint = get(runId);
        if (checkpoint == null || !run.getSyncType().equals(checkpoint.getSyncType())
                || !ErpKingdeeResumeCapabilities.supportsMode(run.getSyncType(), checkpoint.getMode()) || (Boolean.TRUE.equals(checkpoint.getExhausted())
                && run.getFailedCount() != null && run.getFailedCount() > 0))
            throw new IllegalStateException("该运行没有未完成的持久断点，不能续传");
        return checkpoint;
    }

    private ErpKingdeeSyncRunDO requireRun(Long runId, int status) {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        if (runId == null) throw new IllegalArgumentException("运行编号不能为空");
        ErpKingdeeSyncRunDO run = status == 10 ? runMapper.lockForCheckpoint(runId) : runMapper.selectById(runId);
        if (run == null || (!Integer.valueOf(status).equals(run.getStatus()) && !(status == 30 && Integer.valueOf(60).equals(run.getStatus())))
                || !ErpKingdeeResumeCapabilities.supportsType(run.getSyncType())
                || !"FULL".equals(run.getTriggerType()) || run.getTargetCode() != null)
            throw new IllegalStateException("当前租户运行不存在或不满足全量断点状态");
        return run;
    }
}
