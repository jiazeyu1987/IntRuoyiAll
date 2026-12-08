package cn.iocoder.yudao.module.mes;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;

class MesProScheduleOrderFreezeAuditMapperTest extends BaseDbUnitTest {

    @Resource
    private MesProScheduleOrderMapper mapper;

    @Resource
    private PlatformTransactionManager transactionManager;

    @Test
    void unfreezeFillsApplicationAuditAndClearsFrozenMetadata() {
        MesProScheduleOrderDO row = new MesProScheduleOrderDO();
        row.setCode("FREEZE-AUDIT");
        row.setFrozen(true);
        row.setFrozenTime(LocalDateTime.of(2020, 1, 1, 0, 0));
        row.setFrozenBy(12L);
        row.setFreezeReason("冻结原因");
        row.setUpdateTime(LocalDateTime.of(2020, 1, 1, 0, 0));
        row.setUpdater("12");
        mapper.insert(row);

        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(34L);
            LocalDateTime before = LocalDateTime.now().minusSeconds(1);

            assertEquals(1, mapper.clearFrozen(row.getId()));

            MesProScheduleOrderDO actual = mapper.selectById(row.getId());
            assertFalse(actual.getFrozen());
            assertNull(actual.getFrozenTime());
            assertNull(actual.getFrozenBy());
            assertNull(actual.getFreezeReason());
            assertEquals("34", actual.getUpdater());
            assertFalse(actual.getUpdateTime().isBefore(before));
            assertFalse(actual.getUpdateTime().isAfter(LocalDateTime.now().plusSeconds(1)));
            assertEquals("FREEZE-AUDIT", actual.getCode());
        }
    }

    @Test
    void concurrentLockingReadWaitsAndSeesCommittedFrozenState() throws Exception {
        MesProScheduleOrderDO row = new MesProScheduleOrderDO();
        row.setCode("FREEZE-CONCURRENT");
        row.setFrozen(false);
        mapper.insert(row);
        var locked = new CountDownLatch(1);
        var competing = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        var tx = new TransactionTemplate(transactionManager);
        try {
            var first = executor.submit(() -> tx.execute(status -> {
                assertFalse(mapper.selectByIdForUpdate(row.getId()).getFrozen());
                locked.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to commit freeze");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                MesProScheduleOrderDO update = new MesProScheduleOrderDO();
                update.setId(row.getId());
                update.setFrozen(true);
                assertEquals(1, mapper.updateById(update));
                return true;
            }));
            assertTrue(locked.await(5, TimeUnit.SECONDS));
            var second = executor.submit(() -> tx.execute(status -> {
                competing.countDown();
                return mapper.selectByIdForUpdate(row.getId()).getFrozen();
            }));
            assertTrue(competing.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class,
                    () -> second.get(150, TimeUnit.MILLISECONDS));
            release.countDown();
            assertTrue(first.get(5, TimeUnit.SECONDS));
            assertTrue(second.get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
