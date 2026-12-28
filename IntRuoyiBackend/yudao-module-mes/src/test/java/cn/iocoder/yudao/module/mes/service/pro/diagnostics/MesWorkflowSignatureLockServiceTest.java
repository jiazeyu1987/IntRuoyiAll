package cn.iocoder.yudao.module.mes.service.pro.diagnostics;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesWorkflowSignatureLockServiceTest {
    @Mock private GxpAuditService audits;
    @Mock private AdminUserApi users;
    @Mock private ApprovalAuthorityApi authority;
    private MesWorkflowSignatureLockService service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        service = new MesWorkflowSignatureLockService(audits, users, authority);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void disabledAuditStillLocksIdentityThenAuthority() {
        // A disabled audit ledger returns normally without taking a lock.
        service.acquire(3001L);
        var order = inOrder(audits, users, authority);
        order.verify(audits).acquireLedgerLock();
        order.verify(users).lockSignatureIdentity(3001L);
        order.verify(authority).lockTenantApprovalAuthority(1L);
        verifyNoMoreInteractions(audits, users, authority);
    }

    @Test
    void missingSignerStopsBeforeAnyLocks() {
        assertThrows(IllegalArgumentException.class, () -> service.acquire(null));
        assertThrows(IllegalArgumentException.class, () -> service.acquire(0L));
        verifyNoInteractions(audits, users, authority);
    }

    @Test
    void missingTenantStopsBeforeAnyLocks() {
        TenantContextHolder.clear();
        assertThrows(RuntimeException.class, () -> service.acquire(3001L));
        verifyNoInteractions(audits, users, authority);
    }

    @Test
    void failedIdentityLockStopsBeforeAuthority() {
        doThrow(new IllegalStateException("identity unavailable")).when(users).lockSignatureIdentity(3001L);
        assertThrows(IllegalStateException.class, () -> service.acquire(3001L));
        verifyNoInteractions(authority);
    }

    @Test
    void waitingForAuthorityLeavesBusinessRowsAvailableToItsOwner() throws Exception {
        var authorityLock = new ReentrantLock();
        var businessRowLock = new ReentrantLock();
        var waitingForAuthority = new CountDownLatch(1);
        var businessCompleted = new CountDownLatch(1);
        when(authority.lockTenantApprovalAuthority(1L)).thenAnswer(call -> {
            waitingForAuthority.countDown();
            authorityLock.lockInterruptibly();
            return null;
        });
        var executor = Executors.newSingleThreadExecutor();
        authorityLock.lock();
        try {
            var approval = executor.submit(() -> {
                TenantContextHolder.setTenantId(1L);
                try {
                    service.acquire(3001L);
                    businessRowLock.lock();
                    try {
                        businessCompleted.countDown();
                    } finally {
                        businessRowLock.unlock();
                    }
                } finally {
                    if (authorityLock.isHeldByCurrentThread()) authorityLock.unlock();
                    TenantContextHolder.clear();
                }
            });
            assertTrue(waitingForAuthority.await(5, TimeUnit.SECONDS));
            // The existing authority owner can finish using the same business row.
            // Taking business rows before authority would prevent this progress.
            boolean available = businessRowLock.tryLock();
            assertTrue(available);
            if (available) businessRowLock.unlock();
            authorityLock.unlock();
            approval.get(5, TimeUnit.SECONDS);
            assertTrue(businessCompleted.await(5, TimeUnit.SECONDS));
        } finally {
            if (authorityLock.isHeldByCurrentThread()) authorityLock.unlock();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }
}
