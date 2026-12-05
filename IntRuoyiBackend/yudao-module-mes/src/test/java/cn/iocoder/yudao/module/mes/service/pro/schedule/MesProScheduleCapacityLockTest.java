package cn.iocoder.yudao.module.mes.service.pro.schedule;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedule.MesProScheduleCapacityLockMapper;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.schedule.vo.MesProAutoSchedulePreviewReqVO;
import cn.iocoder.yudao.module.mes.service.pro.schedule.component.ScheduleApplyGuard;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.task.MesProTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;

class MesProScheduleCapacityLockTest {
    private final MesProAutoScheduleServiceImpl service = new MesProAutoScheduleServiceImpl();
    private final MesProScheduleCapacityLockMapper lock = mock(MesProScheduleCapacityLockMapper.class);
    private final MesProWorkOrderMapper orders = mock(MesProWorkOrderMapper.class);
    private final MesProTaskMapper tasks = mock(MesProTaskMapper.class);
    private final MesProScheduleOrderMapper schedules = mock(MesProScheduleOrderMapper.class);

    @org.junit.jupiter.api.BeforeEach
    void prepareService() {
        ReflectionTestUtils.setField(service, "capacityLockMapper", lock);
        ReflectionTestUtils.setField(service, "workOrderMapper", orders);
        ReflectionTestUtils.setField(service, "taskMapper", tasks);
        ReflectionTestUtils.setField(service, "scheduleOrderMapper", schedules);
        ReflectionTestUtils.setField(service, "scheduleApplyGuard", mock(ScheduleApplyGuard.class));
        TenantContextHolder.setTenantId(1L);
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    @org.junit.jupiter.api.AfterEach
    void clearContext() {
        TenantContextHolder.clear();
        TransactionSynchronizationManager.clear();
    }

    private MesProAutoSchedulePreviewReqVO request() {
        var request = new MesProAutoSchedulePreviewReqVO();
        request.setReason("产能并发回归");
        request.setWorkOrderIds(java.util.List.of(10L));
        return request;
    }

    @Test
    void missingTenantFailsBeforeAnyScopeOrOccupancyAccess() {
        var failure = assertThrows(IllegalStateException.class, () -> service.apply(request()));
        assertEquals("排产租户不存在，无法锁定共享产能", failure.getMessage());
        verify(lock).lockTenantCapacity(1L);
        verifyNoInteractions(orders, tasks, schedules);
    }

    @Test
    void missingTransactionFailsBeforeAnyDatabaseAccess() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        var failure = assertThrows(IllegalStateException.class, () -> service.apply(request()));
        assertEquals("排产产能锁必须在事务内获取", failure.getMessage());
        verifyNoInteractions(lock, orders, tasks, schedules);
    }

    @Test
    void tenantCapacityIsLockedBeforeWorkOrderScopeAndComputation() {
        when(lock.lockTenantCapacity(1L)).thenReturn(1L);
        var stop = new IllegalStateException("stop at work-order lock");
        when(orders.selectListByIdsForUpdate(anyCollection())).thenThrow(stop);
        assertSame(stop, assertThrows(IllegalStateException.class, () -> service.apply(request())));
        var sequence = inOrder(lock, orders);
        sequence.verify(lock).lockTenantCapacity(1L);
        sequence.verify(orders).selectListByIdsForUpdate(new java.util.TreeSet<>(java.util.List.of(10L)));
        verifyNoInteractions(tasks, schedules);
    }
    @Test
    void secondWorkOrderWaitsForCommitAndReadsCommittedOccupancy() throws Exception {
        String url = "jdbc:h2:mem:capacity" + java.util.UUID.randomUUID() + ";MODE=MySQL;LOCK_TIMEOUT=5000";
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (var first = java.sql.DriverManager.getConnection(url)) {
            first.createStatement().execute("CREATE TABLE system_tenant(id BIGINT PRIMARY KEY, deleted BIT)");
            first.createStatement().execute("INSERT INTO system_tenant VALUES(1, 0)");
            first.createStatement().execute("CREATE TABLE occupancy(work_order_id BIGINT PRIMARY KEY, quantity INT)");
            first.setAutoCommit(false);
            String sql = MesProScheduleCapacityLockMapper.class.getMethod("lockTenantCapacity", Long.class)
                    .getAnnotation(Select.class).value()[0].replace("#{tenantId}", "1");
            first.createStatement().executeQuery(sql).close();
            first.createStatement().executeUpdate("INSERT INTO occupancy VALUES(10, 300)");
            var started = new java.util.concurrent.CountDownLatch(1);
            var second = executor.submit(() -> {
                try (var db = java.sql.DriverManager.getConnection(url)) {
                    db.setAutoCommit(false);
                    db.setTransactionIsolation(java.sql.Connection.TRANSACTION_READ_COMMITTED);
                    started.countDown();
                    db.createStatement().executeQuery(sql).close();
                    var rows = db.createStatement().executeQuery("SELECT SUM(quantity) FROM occupancy");
                    rows.next();
                    int available = 480 - rows.getInt(1);
                    db.commit();
                    return available;
                }
            });
            assertTrue(started.await(2, java.util.concurrent.TimeUnit.SECONDS));
            assertThrows(java.util.concurrent.TimeoutException.class,
                    () -> second.get(150, java.util.concurrent.TimeUnit.MILLISECONDS));
            first.commit();
            assertEquals(180, second.get(3, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }
    @Test
    void capacityLockUsesStableTenantRowRatherThanRequestedWorkOrders() throws Exception {
        String sql = MesProScheduleCapacityLockMapper.class.getMethod("lockTenantCapacity", Long.class)
                .getAnnotation(Select.class).value()[0];
        assertEquals("SELECT id FROM system_tenant WHERE id = #{tenantId} AND deleted = 0 FOR UPDATE", sql);
    }

    @Test
    void everyApplyEntryUsesReadCommittedTransaction() {
        for (String name : java.util.Set.of("apply", "replanApply", "replanApplyForNightly")) {
            var method = java.util.Arrays.stream(MesProAutoScheduleServiceImpl.class.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().equals(name)).findFirst().orElseThrow();
            Transactional transaction = method.getAnnotation(Transactional.class);
            assertNotNull(transaction, method.getName());
            assertEquals(Isolation.READ_COMMITTED, transaction.isolation(), method.getName());
        }
    }
}
