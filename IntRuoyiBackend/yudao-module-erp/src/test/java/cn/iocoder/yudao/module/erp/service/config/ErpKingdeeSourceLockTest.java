package cn.iocoder.yudao.module.erp.service.config;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import org.junit.jupiter.api.*;
import org.redisson.api.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpKingdeeSourceLockTest {
    private final RedissonClient redis = mock(RedissonClient.class);
    private final RReadWriteLock guard = mock(RReadWriteLock.class);
    private final RLock exclusive = mock(RLock.class);
    private final ErpKingdeeSourceLock locks = new ErpKingdeeSourceLock(redis);

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(167L);
        when(redis.getReadWriteLock("erp:kingdee:source:167")).thenReturn(guard);
        when(guard.writeLock()).thenReturn(exclusive);
    }

    @AfterEach void clear() {
        TenantContextHolder.clear();
    }

    @Test void configuringSourceRequiresExclusiveOwnership() {
        when(exclusive.tryLock()).thenReturn(true, false);
        locks.releaseAfterTransaction(locks.acquire());
        verify(exclusive).unlock();
        assertThrows(ErpOperationRejectedException.class, locks::acquire);
        verify(guard, never()).readLock();
    }

    @Test void writeMutexReleasesAfterRollbackAndRefusesContention() throws Exception {
        RLock mutex = mock(RLock.class);
        when(redis.getLock("erp:kingdee:production-write:167")).thenReturn(mutex);
        when(mutex.tryLock(anyLong(), eq(java.util.concurrent.TimeUnit.SECONDS))).thenReturn(true, false);
        var failure = new IllegalStateException("rollback");
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> locks.withProductionWrite(() -> { throw failure; })));
        assertThrows(ErpOperationRejectedException.class,
                () -> locks.withProductionWrite(() -> fail("no writes during contention")));
        verify(mutex).unlock();
    }

    @Test void onlyAutomaticMaterialsAndTargetedManualProductionShareTheSource() {
        var read = mock(RLock.class);
        when(guard.readLock()).thenReturn(read);
        when(read.tryLock()).thenReturn(true);
        when(exclusive.tryLock()).thenReturn(true);
        var cmd = cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand.builder()
                .pageTransactions(true).triggerType(cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .syncType(cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST).build();
        assertSame(read, locks.acquireForSync(cmd));
        cmd.setSyncType(cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER);
        assertSame(exclusive, locks.acquireForSync(cmd));
        cmd.setTriggerType(cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum.MANUAL);
        assertSame(exclusive, locks.acquireForSync(cmd));
        cmd.setTargetCode("MO-1");
        assertSame(read, locks.acquireForSync(cmd));
        cmd.setPageTransactions(false);
        assertSame(exclusive, locks.acquireForSync(cmd));
        cmd.setPageTransactions(true);
        cmd.setSyncType(cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum.SALE_ORDER);
        assertSame(exclusive, locks.acquireForSync(cmd));
    }
}
