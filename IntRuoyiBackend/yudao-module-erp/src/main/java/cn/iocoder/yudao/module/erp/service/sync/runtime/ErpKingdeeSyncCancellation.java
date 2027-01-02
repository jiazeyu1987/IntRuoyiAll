package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncRunDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncRunMapper;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;

/** Each node observes durable stop requests for only its own executing threads. */
@Component
@RequiredArgsConstructor
public class ErpKingdeeSyncCancellation {
    private final ErpKingdeeSyncRunMapper runMapper;
    private final org.redisson.api.RedissonClient redisson;

    public static String lockKey(Long tenantId, String syncType) {
        return "erp:kingdee:execution:" + tenantId + ":" + syncType;
    }

    void lockForSync(ErpKingdeeSyncCommand command) {
        String syncType = command.getSyncType().getType();
        if (!command.manualProductionOrderByCode()) {
            lock(syncType);
            return;
        }
        // 按单获取仍与整批同步共享执行锁。只限制等待时间，不缩短持锁任务的执行时间。
        var executionLock = redisson.getLock(lockKey(TenantContextHolder.getRequiredTenantId(), syncType));
        try {
            if (!executionLock.tryLock(10, TimeUnit.SECONDS)) {
                throw new ErpOperationRejectedException("生产订单正在同步，已等待10秒，本次未获取，请稍后重试");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ErpOperationRejectedException("等待生产订单同步时被中断，本次未获取，请重新操作", interrupted);
        }
    }

    public void lock(String syncType) {
        if (!redisson.getLock(lockKey(TenantContextHolder.getRequiredTenantId(), syncType)).tryLock()) {
            throw new IllegalStateException("该同步任务仍在执行或停止中");
        }
        if (writesProducts(syncType)) {
            try {
                if (!redisson.getLock(lockKey(TenantContextHolder.getRequiredTenantId(), "product-writers")).tryLock()) {
                    throw new IllegalStateException("物料、库存或采购销售同步正在写入物料，请等待完成后重试");
                }
            } catch (RuntimeException failure) {
                redisson.getLock(lockKey(TenantContextHolder.getRequiredTenantId(), syncType)).unlock();
                throw failure;
            }
        }
    }

    public void unlock(String syncType) {
        try {
            if (writesProducts(syncType)) {
                redisson.getLock(lockKey(TenantContextHolder.getRequiredTenantId(), "product-writers")).unlock();
            }
        } finally {
            redisson.getLock(lockKey(TenantContextHolder.getRequiredTenantId(), syncType)).unlock();
        }
    }

    private boolean writesProducts(String syncType) {
        return java.util.Set.of("PRODUCT", "STOCK", "PURCHASE_ORDER", "SALE_ORDER").contains(syncType);
    }
    private final ConcurrentHashMap<Long, Execution> executions = new ConcurrentHashMap<>();

    public void register(Long runId) {
        executions.put(runId, new Execution(TenantContextHolder.getRequiredTenantId(), Thread.currentThread()));
    }

    public boolean isRequested(Long runId) {
        Execution execution = executions.get(runId);
        if (execution != null && execution.requested) return true;
        ErpKingdeeSyncRunDO run = runMapper.selectById(runId);
        return run != null && Integer.valueOf(40).equals(run.getStatus());
    }

    @org.springframework.transaction.annotation.Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, readOnly = true)
    public void check(Long runId) {
        Execution execution = executions.get(runId);
        if (execution != null && execution.requested) throw new CancellationException("同步任务已按删除请求停止");
        ErpKingdeeSyncRunDO run = runMapper.selectById(runId);
        if (run != null && Integer.valueOf(50).equals(run.getStatus())) throw new CancellationException("同步任务已请求暂停");
        if (run != null && Integer.valueOf(40).equals(run.getStatus())) throw new CancellationException("同步任务已按删除请求停止");
    }

    public void unregister(Long runId) {
        Execution execution = executions.get(runId);
        if (execution != null) synchronized (execution) {
            executions.remove(runId, execution);
            // Do not leak our cancellation signal into the Quartz pooled thread's next job.
            if (execution.requested) Thread.interrupted();
        }
    }

    @Scheduled(fixedDelay = 1000)
    public void interruptRequestedExecutions() {
        executions.forEach((id, execution) -> TenantUtils.execute(execution.tenantId, () -> {
            ErpKingdeeSyncRunDO run = runMapper.selectById(id);
            synchronized (execution) {
                if (executions.get(id) == execution && run != null && Integer.valueOf(40).equals(run.getStatus()) && !execution.requested) {
                    execution.requested = true;
                    execution.thread.interrupt();
                }
            }
        }));
    }

    private static final class Execution {
        private final Long tenantId;
        private final Thread thread;
        private volatile boolean requested;
        private Execution(Long tenantId, Thread thread) { this.tenantId = tenantId; this.thread = thread; }
    }
}
