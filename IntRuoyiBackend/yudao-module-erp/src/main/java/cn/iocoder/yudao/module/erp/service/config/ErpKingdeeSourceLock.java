package cn.iocoder.yudao.module.erp.service.config;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RedissonClient;
import org.redisson.api.RLock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Serializes source changes against all synchronization work across nodes. */
@Component
@RequiredArgsConstructor
public class ErpKingdeeSourceLock {
    private final RedissonClient redisson;

    public RLock acquire() {
        return acquire(false);
    }

    // Both paths serialize their business writes below. All other handlers and source
    // changes retain exclusive ownership, including full syncs, retries and tenant copies.
    public RLock acquireForSync(ErpKingdeeSyncCommand command) {
        boolean autoMaterials = command.getSyncType() == ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST
                && command.getTriggerType() == ErpKingdeeSyncTriggerTypeEnum.AUTO && command.getTargetCode() == null;
        boolean manualOrder = command.getSyncType() == ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER
                && command.getTriggerType() == ErpKingdeeSyncTriggerTypeEnum.MANUAL
                && command.getTargetCode() != null && !command.getTargetCode().isBlank();
        return acquire(command.isPageTransactions() && (autoMaterials || manualOrder));
    }

    private RLock acquire(boolean shared) {
        var guard = redisson.getReadWriteLock("erp:kingdee:source:" + TenantContextHolder.getRequiredTenantId());
        RLock lock = shared ? guard.readLock() : guard.writeLock();
        if (!lock.tryLock()) throw new ErpOperationRejectedException("金蝶同步或连接修改正在进行，请完成后重试");
        return lock;
    }

    // Cover transaction completion, including the case where no matching work order
    // existed at lookup time. Never wait for Kingdee pages while holding this mutex.
    public <T> T withProductionWrite(Supplier<T> work) {
        RLock lock = redisson.getLock("erp:kingdee:production-write:" + TenantContextHolder.getRequiredTenantId());
        try {
            if (!lock.tryLock(10, TimeUnit.SECONDS)) {
                throw new ErpOperationRejectedException("生产订单或用料清单正在写入，本批次未执行，请稍后重试");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待生产订单或用料清单写入时被中断", interrupted);
        }
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    public void releaseAfterTransaction(RLock lock) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) { lock.unlock(); }
            });
        } else lock.unlock();
    }
}
