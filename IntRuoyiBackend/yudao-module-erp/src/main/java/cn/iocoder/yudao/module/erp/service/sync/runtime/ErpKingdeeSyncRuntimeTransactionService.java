package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncRunDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncWatermarkDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncRunMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncWatermarkMapper;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncRunStatusEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class ErpKingdeeSyncRuntimeTransactionService {

    private static final int FAILURE_MESSAGE_MAX_LENGTH = 1000;

    private final ErpKingdeeSyncWatermarkMapper watermarkMapper;
    private final ErpKingdeeSyncRunMapper runMapper;
    @jakarta.annotation.Resource
    private ErpKingdeeSyncCheckpointService checkpointService;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncCheckpointMapper checkpointMapper;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncFailureMapper failureMapper;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceFingerprint retrySource;

    /** Caller must own both source and execution locks; a previous owner can no longer write. */
    @Transactional(rollbackFor = Exception.class)
    public void recoverInterruptedAfterLock(String syncType) {
        var previous = runMapper.selectRunningBySyncType(syncType);
        if (previous == null) return;
        runMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpKingdeeSyncRunDO>()
                .eq(ErpKingdeeSyncRunDO::getSyncType, syncType)
                .in(ErpKingdeeSyncRunDO::getStatus, 10, 40)
                .set(ErpKingdeeSyncRunDO::getStatus, ErpKingdeeSyncRunStatusEnum.FAILED.getStatus())
                .set(ErpKingdeeSyncRunDO::getEndedAt, LocalDateTime.now())
                .set(ErpKingdeeSyncRunDO::getFailureMessage,
                        "旧执行已中断：已取得来源及同步执行锁，保留已提交计数和原水位，开始重试"));
        acknowledgePause(previous.getId());
    }
    /** Commits ordinary business imports, their result and watermark together. */
    @Transactional(rollbackFor = Exception.class)
    public ErpKingdeeSyncRunResult execute(ErpKingdeeSyncExecution execution,
                                          ErpKingdeeSyncTask task,
                                          ErpKingdeeSyncCancellation cancellation) {
        ErpKingdeeSyncRunResult result = execution.run(task);
        cancellation.check(execution.getRunId());
        complete(execution, result);
        return result;
    }
    @Transactional(rollbackFor = Exception.class)
    public ErpKingdeeSyncExecution start(ErpKingdeeSyncCommand command) {
        command.setWindowEnd(toSeconds(command.getWindowEnd()));
        command.setInitialWindowStart(toSeconds(command.getInitialWindowStart()));
        if (command.getResumeRunId() != null) return resume(command);
        ErpKingdeeSyncRunDO running = runMapper.selectRunningBySyncType(command.getSyncType().getType());
        if (running != null) {
            throw new IllegalStateException("Kingdee sync task already running: " + command.getSyncType().name());
        }
        LocalDateTime now = LocalDateTime.now();
        boolean targeted = command.getTargetCode() != null;
        ErpKingdeeSyncWatermarkDO watermark = targeted ? null
                : watermarkMapper.selectBySyncType(command.getSyncType().getType());
        boolean initialSync = !targeted && (watermark == null || command.isForceInitialWindowStart());
        LocalDateTime windowStart = targeted ? null
                : initialSync ? resolveInitialWindowStart(command) : toSeconds(watermark.getLastSuccessTime());
        // The per-type execution lock is held here, including recovery after a process exit.
        // A later schedule must neither bypass a human pause nor reread a committed prefix.
        if (command.isPageTransactions() && !targeted && command.getTriggerType() == ErpKingdeeSyncTriggerTypeEnum.AUTO
                && command.getSyncType() == ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST) {
            var previous = runMapper.selectLatestAuto(command.getSyncType().getType());
            if (previous != null && (Integer.valueOf(30).equals(previous.getStatus())
                    || Integer.valueOf(60).equals(previous.getStatus()))
                    && checkpointService.get(previous.getId()) != null
                    && !runMapper.hasLaterWrites(previous.getId(), previous.getSyncType())) {
                if (Integer.valueOf(60).equals(previous.getStatus())) {
                    throw new IllegalStateException("用料清单同步已暂停，请从原运行记录继续");
                }
                if (windowStart.equals(previous.getWindowStartTime())) {
                    command.setResumeRunId(previous.getId());
                    return resume(command);
                }
            }
        }
        ErpKingdeeSyncRunDO run = ErpKingdeeSyncRunDO.builder()
                .syncType(command.getSyncType().getType())
                .triggerType(command.getTriggerType().getTriggerType())
                .targetCode(command.getTargetCode())
                .status(ErpKingdeeSyncRunStatusEnum.RUNNING.getStatus())
                .windowStartTime(windowStart)
                .windowEndTime(command.getWindowEnd())
                .startedAt(now)
                .createdCount(0)
                .updatedCount(0)
                .skippedCount(0)
                .failedCount(0)
                .build();
        runMapper.insert(run);
        return new ErpKingdeeSyncExecution(run.getId(), ErpKingdeeSyncContext.builder()
                .runId(run.getId())
                .syncType(command.getSyncType())
                .triggerType(command.getTriggerType())
                .targetCode(command.getTargetCode())
                .initialSync(initialSync)
                .pageTransactions(command.isPageTransactions())
                .windowStart(windowStart)
                .windowEnd(command.getWindowEnd())
                .build());
    }

    @Transactional(rollbackFor = Exception.class)
    public void complete(ErpKingdeeSyncExecution execution, ErpKingdeeSyncRunResult result) {
        ErpKingdeeSyncRunDO persistedRun = runMapper.selectById(execution.getRunId());
        if (persistedRun != null && persistedRun.getFailedCount() != null && persistedRun.getFailedCount() > 0) {
            throw new ErpKingdeeSyncPartialFailure(persistedRun.getFailedCount(), "历史失败明细仍未处理");
        }
        if (execution.getContext().getTargetCode() != null && result.getWatermarkTime() != null) {
            throw new IllegalStateException("按编号同步不得推进增量同步水位");
        }
        if (result.getFailedCount() > 0) {
            throw new IllegalStateException("同步结果包含失败记录，禁止推进水位");
        }
        var context = execution.getContext();
        if (context.isPageTransactions() && context.getSyncType() == ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST
                && context.getTriggerType() == ErpKingdeeSyncTriggerTypeEnum.AUTO) {
            var checkpoint = checkpointService.get(execution.getRunId());
            if (checkpoint == null || !Boolean.TRUE.equals(checkpoint.getExhausted())
                    || !context.getSyncType().getType().equals(checkpoint.getSyncType())
                    || !ErpKingdeeResumeCapabilities.AUTO_UPDATE.equals(checkpoint.getMode())
                    || result.getWatermarkTime() == null || !result.getWatermarkTime().equals(context.getWindowEnd())) {
                throw new IllegalStateException("用料清单自动同步窗口未完整结束，不能推进同步时间");
            }
        }
        if (result.getWatermarkTime() != null) {
            ErpKingdeeSyncWatermarkDO watermark = watermarkMapper.selectBySyncType(
                    execution.getContext().getSyncType().getType());
            if (watermark == null) {
                watermark = new ErpKingdeeSyncWatermarkDO();
                watermark.setSyncType(execution.getContext().getSyncType().getType());
                watermark.setLastSuccessTime(result.getWatermarkTime());
                watermarkMapper.insert(watermark);
            } else if (watermark.getLastSuccessTime() == null
                    || !result.getWatermarkTime().isBefore(watermark.getLastSuccessTime())) {
                // A resumed older window must not undo a newer successful window.
                watermark.setLastSuccessTime(result.getWatermarkTime());
                watermarkMapper.updateById(watermark);
            }
        }
        // Short transactions already committed exact counters with each entity.
        // Do not overwrite them with a legacy handler's approximate "synced rows" count.
        updateRun(execution.getRunId(), ErpKingdeeSyncRunStatusEnum.SUCCESS.getStatus(),
                execution.getContext().isPageTransactions() ? null : result,
                null, execution.getContext().getWindowEnd());
    }

    @Transactional(rollbackFor = Exception.class)
    public void fail(ErpKingdeeSyncExecution execution, RuntimeException failure) {
        // All committed entity progress is durable, including targeted runs. A later
        // connection/cancellation failure must never replace these counters with zeros.
        ErpKingdeeSyncRunResult result = null;
        if (failure instanceof ErpKingdeeOrderBatchSyncFailure batch) {
            ErpKingdeeSyncRunDO update = new ErpKingdeeSyncRunDO();
            update.setId(execution.getRunId());
            update.setStatus(ErpKingdeeSyncRunStatusEnum.FAILED.getStatus());
            update.setEndedAt(LocalDateTime.now());
            update.setFailedCount(batch.getFailedCount());
            update.setFailureMessage(truncateFailureMessage(failure.getMessage()));
            if (runMapper.update(update, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpKingdeeSyncRunDO>()
                    .eq(ErpKingdeeSyncRunDO::getId, execution.getRunId())
                    .in(ErpKingdeeSyncRunDO::getStatus, 10, 40)) != 1) {
                throw new IllegalStateException("失败记录状态已变化，未覆盖终态");
            }
            return;
        }
        if (failure instanceof ErpKingdeeOrderSyncFailure) {
            // These order imports are one transaction: none of the attempted writes committed.
            result = ErpKingdeeSyncRunResult.builder().createdCount(0).updatedCount(0)
                    .skippedCount(0).failedCount(1).build();
        }
        updateRun(execution.getRunId(), ErpKingdeeSyncRunStatusEnum.FAILED.getStatus(), result,
                failure.getMessage(), execution.getContext().getWindowEnd());
    }

    /** Progress and business data commit in the same entity transaction. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor = Exception.class)
    public void recordProgress(Long runId, ErpKingdeeSyncRunResult progress) {
        if (progress == null || progress.getCreatedCount() < 0 || progress.getUpdatedCount() < 0
                || progress.getSkippedCount() < 0 || progress.getFailedCount() != 0) {
            throw new IllegalStateException("ERP单条进度无效");
        }
        if (runMapper.addProgress(runId, progress.getCreatedCount(), progress.getUpdatedCount(),
                progress.getSkippedCount(), 0) != 1) {
            throw new java.util.concurrent.CancellationException("ERP同步任务已结束，当前记录未提交");
        }
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor = Exception.class)
    public void recordProgressAndAdvance(Long runId, ErpKingdeeSyncRunResult result, String cursor) {
        java.util.Objects.requireNonNull(runId, "推进断点必须有运行记录");
        recordProgress(runId, result);
        checkpointService.advance(runId, cursor);
    }

    /** A failed entity has rolled back; persist its complete identity and reason independently. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void recordFailure(Long runId, String sourceId, String sourceCode, String stage, RuntimeException failure) {
        ErpKingdeeSyncRunDO run = runMapper.selectById(runId);
        if (run == null || !Integer.valueOf(10).equals(run.getStatus())) {
            throw new java.util.concurrent.CancellationException("ERP同步运行已结束，未跳过当前记录");
        }
        String reason = failure.getMessage() == null ? failure.getClass().getName() : failure.getMessage();
        failureMapper.insert(cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncFailureDO.builder()
                .runId(runId).syncType(run.getSyncType()).sourceId(sourceId).sourceCode(sourceCode)
                .sourceFingerprint(retrySource.current()).stage(stage).reason(reason).build());
        if (runMapper.addProgress(runId, 0, 0, 0, 1) != 1) {
            throw new java.util.concurrent.CancellationException("ERP同步状态已变化，失败明细未提交");
        }
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void recordFailureAndAdvance(Long runId, String sourceId, String sourceCode, String stage, RuntimeException failure) {
        // Self invocation deliberately joins this transaction: the audit, count and cursor are indivisible.
        recordFailure(runId, sourceId, sourceCode, stage, failure);
        checkpointService.advance(runId, sourceId);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void recordFailureAtCursor(Long run,String id,String code,String stage,RuntimeException error,String cursor) {
        recordFailure(run,id,code,stage,error);
        checkpointService.advance(run,cursor);
    }

    /** Must share the page transaction so progress never precedes committed business data. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY,
            rollbackFor = Exception.class)
    public void recordProductionMaterialListProgress(Long runId, ErpKingdeeSyncRunResult page) {
        if (runId == null || runMapper.addProductionMaterialListProgress(runId, page.getCreatedCount(),
                page.getUpdatedCount(), page.getSkippedCount()) != 1) {
            throw new IllegalStateException("生产用料清单任务已结束或不存在，当前批次未提交");
        }
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor = Exception.class)
    public void recordOrderProgress(Long runId, ErpKingdeeSyncRunResult progress) {
        if (runId == null || runMapper.addOrderProgress(runId, progress.getCreatedCount(),
                progress.getUpdatedCount(), progress.getSkippedCount()) != 1) {
            throw new IllegalStateException("采购销售任务已结束或不存在，当前订单未提交");
        }
    }

    private ErpKingdeeSyncExecution resume(ErpKingdeeSyncCommand command) {
        if (!command.isPageTransactions()
                || command.getTriggerType() == null
                || !ErpKingdeeResumeCapabilities.supportsRun(command.getSyncType().getType(),
                        command.getTriggerType().getTriggerType())
                || command.getTargetCode() != null) {
            throw new IllegalStateException("该类型或触发方式不支持分页续传");
        }
        var checkpoint = checkpointService.requireResumable(command.getResumeRunId());
        ErpKingdeeSyncRunDO run = runMapper.selectById(command.getResumeRunId());
        if (!command.getSyncType().getType().equals(run.getSyncType())
                || !command.getTriggerType().getTriggerType().equals(run.getTriggerType()))
            throw new IllegalStateException("续传类型或触发方式与原任务不符");
        if (command.getTriggerType() == ErpKingdeeSyncTriggerTypeEnum.AUTO) {
            var mark = watermarkMapper.selectBySyncType(run.getSyncType());
            LocalDateTime currentStart = mark == null ? resolveInitialWindowStart(command)
                    : toSeconds(mark.getLastSuccessTime());
            if (!currentStart.equals(toSeconds(run.getWindowStartTime()))) {
                throw new IllegalStateException("自动同步起点已变化，不能从旧断点继续");
            }
        }
        if (runMapper.selectRunningBySyncType(run.getSyncType()) != null)
            throw new IllegalStateException("同类型已有运行中的任务");
        if (runMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpKingdeeSyncRunDO>()
                .eq(ErpKingdeeSyncRunDO::getId, run.getId()).in(ErpKingdeeSyncRunDO::getStatus, 30, 60)
                .set(ErpKingdeeSyncRunDO::getStatus, 10)
                .set(ErpKingdeeSyncRunDO::getEndedAt, null)
                .set(ErpKingdeeSyncRunDO::getFailureMessage, null)) != 1)
            throw new IllegalStateException("续传运行状态已变化");
        if (checkpointMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO>()
                .eq(cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO::getId, checkpoint.getId())
                .setSql("resume_count = resume_count + 1")) != 1)
            throw new IllegalStateException("续传次数保存失败");
        return new ErpKingdeeSyncExecution(run.getId(), ErpKingdeeSyncContext.builder()
                .runId(run.getId()).syncType(command.getSyncType()).triggerType(command.getTriggerType())
                .targetCode(null).initialSync("FULL".equals(run.getTriggerType())).pageTransactions(true)
                .windowStart(toSeconds(run.getWindowStartTime())).windowEnd(toSeconds(run.getWindowEndTime())).build());
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean acknowledgePause(Long runId) {
        return runMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpKingdeeSyncRunDO>()
                .eq(ErpKingdeeSyncRunDO::getId, runId).eq(ErpKingdeeSyncRunDO::getStatus, 50)
                .set(ErpKingdeeSyncRunDO::getStatus, 60).set(ErpKingdeeSyncRunDO::getEndedAt, LocalDateTime.now())) == 1;
    }

    private static LocalDateTime toSeconds(LocalDateTime time) {
        return time == null ? null : time.withNano(0);
    }

    private LocalDateTime resolveInitialWindowStart(ErpKingdeeSyncCommand command) {
        if (command.getInitialWindowStart() != null) {
            return command.getInitialWindowStart();
        }
        return LocalDateTime.of(1970, 1, 1, 0, 0);
    }

    private void updateRun(Long runId, Integer status, ErpKingdeeSyncRunResult result,
                           String failureMessage, LocalDateTime windowEnd) {
        ErpKingdeeSyncRunDO update = new ErpKingdeeSyncRunDO();
        update.setId(runId);
        update.setStatus(status);
        update.setEndedAt(LocalDateTime.now());
        if (result != null) {
            update.setCreatedCount(result.getCreatedCount());
            update.setUpdatedCount(result.getUpdatedCount());
            update.setSkippedCount(result.getSkippedCount());
            update.setFailedCount(result.getFailedCount());
            update.setWindowEndTime(result.getWatermarkTime() != null ? result.getWatermarkTime() : windowEnd);
        }
        update.setFailureMessage(truncateFailureMessage(failureMessage));
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpKingdeeSyncRunDO> guard =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpKingdeeSyncRunDO>()
                        .eq(ErpKingdeeSyncRunDO::getId, runId);
        if (status.equals(ErpKingdeeSyncRunStatusEnum.SUCCESS.getStatus())) {
            guard.eq(ErpKingdeeSyncRunDO::getStatus, ErpKingdeeSyncRunStatusEnum.RUNNING.getStatus());
        } else {
            guard.in(ErpKingdeeSyncRunDO::getStatus, 10, 40);
        }
        if (runMapper.update(update, guard) != 1) {
            throw new java.util.concurrent.CancellationException("同步状态已变化，当前结果未提交");
        }
    }

    private String truncateFailureMessage(String failureMessage) {
        if (failureMessage == null || failureMessage.length() <= FAILURE_MESSAGE_MAX_LENGTH) {
            return failureMessage;
        }
        return failureMessage.substring(0, FAILURE_MESSAGE_MAX_LENGTH);
    }

}
