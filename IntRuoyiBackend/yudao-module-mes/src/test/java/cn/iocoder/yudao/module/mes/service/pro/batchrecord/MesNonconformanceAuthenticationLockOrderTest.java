package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationNcrCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MesNonconformanceAuthenticationLockOrderTest {
    private static final AuthenticatedSigner SIGNER = new AuthenticatedSigner(1L, "SYSTEM_USER", 99L, 99L,
            "46bcfeb1-bd42-4536-973f-51a73ce8ed80", 1L, "request-1");
    private final MesProEdhrNonconformanceReviewServiceImpl service = new MesProEdhrNonconformanceReviewServiceImpl();
    private final MesProBatchRecordExecutionSignatureService signatures = mock(MesProBatchRecordExecutionSignatureService.class);
    private final MesWorkflowSignatureLockService locks = mock(MesWorkflowSignatureLockService.class);
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProEdhrBatchExecutionMapper batches = mock(MesProEdhrBatchExecutionMapper.class);
    private final MesProEdhrNonconformanceReviewMapper reviews = mock(MesProEdhrNonconformanceReviewMapper.class);

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        ReflectionTestUtils.setField(service, "signatureService", signatures);
        ReflectionTestUtils.setField(service, "workflowSignatureLocks", locks);
        ReflectionTestUtils.setField(service, "activeOrderMapper", orders);
        ReflectionTestUtils.setField(service, "batchExecutionMapper", batches);
        ReflectionTestUtils.setField(service, "reviewMapper", reviews);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"active", "batch", "deviation"})
    void independentAuthenticationCompletesBeforeWorkflowAndBusinessLocks(String entry) {
        when(signatures.authenticateNonconformance(eq(99L), eq("unit-credential"), anyString())).thenReturn(SIGNER);
        IllegalStateException stop = new IllegalStateException("stop after authentication");
        doThrow(stop).when(locks).acquire(99L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            assertSame(stop, assertThrows(IllegalStateException.class, () -> create(entry)));
        }
        var order = inOrder(signatures, locks);
        order.verify(signatures).authenticateNonconformance(eq(99L), eq("unit-credential"), anyString());
        order.verify(locks).acquire(99L);
        verifyNoInteractions(orders, batches);
        verify(reviews, never()).selectByIdForUpdate(anyLong());
        verify(reviews, never()).selectByTenantAndIdempotencyKeyForUpdate(anyLong(), anyString());
        verify(reviews, never()).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"active", "batch", "deviation"})
    void credentialFailureDoesNotStartWorkflowLocksOrWrites(String entry) {
        IllegalStateException failure = new IllegalStateException("authentication rejected");
        when(signatures.authenticateNonconformance(eq(99L), anyString(), anyString())).thenThrow(failure);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            assertSame(failure, assertThrows(IllegalStateException.class, () -> create(entry)));
        }
        verifyNoInteractions(locks, orders, batches);
        verify(reviews, never()).selectByTenantAndIdempotencyKeyForUpdate(anyLong(), anyString());
        verify(reviews, never()).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO.class));
    }

    @Test
    void authenticationIdentityIncludesCreationIntentWithoutCredential() {
        when(signatures.authenticateNonconformance(anyLong(), anyString(), anyString()))
                .thenThrow(new IllegalStateException("authentication rejected"));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            assertThrows(IllegalStateException.class, () -> service.create(request().setQaReviewerUserId(21L)));
            assertThrows(IllegalStateException.class, () -> service.create(request().setQaReviewerUserId(22L)));
            assertThrows(IllegalStateException.class, () -> service.create(request().setNonconformanceReason("changed reason")));
        }
        var keys = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(signatures, times(3)).authenticateNonconformance(eq(99L), eq("unit-credential"), keys.capture());
        assertEquals(3, keys.getAllValues().stream().distinct().count());
        keys.getAllValues().forEach(key -> assertFalse(key.contains("unit-credential")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "dispose"})
    void authenticatedWriterRevalidatesCredentialVersionWithoutIndependentAuthentication(String action) {
        var writer = new MesProBatchRecordExecutionSignatureService();
        var authentication = mock(MesSystemSignatureAuthenticator.class);
        var users = mock(SystemSignatureAuthenticationService.class);
        var audit = mock(GxpAuditService.class);
        Clock signingClock = Clock.fixed(Instant.parse("2026-12-27T00:00:00Z"), ZoneOffset.UTC);
        ReflectionTestUtils.setField(writer, "authentication", authentication);
        ReflectionTestUtils.setField(writer, "systemSigners", users);
        ReflectionTestUtils.setField(writer, "gxpAuditService", audit);
        ReflectionTestUtils.setField(writer, "clock", signingClock);
        IllegalStateException stale = new IllegalStateException("CREDENTIAL_VERSION_CHANGED");
        when(users.lockAndRevalidate(SIGNER, signingClock.instant())).thenThrow(stale);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            assertSame(stale, assertThrows(IllegalStateException.class, () -> {
                if ("create".equals(action)) {
                    writer.recordAuthenticatedNonconformanceReviewCreateSignature(99L, 81L, SIGNER, "reason", "a".repeat(64));
                } else {
                    writer.recordAuthenticatedQaDispositionSignature(99L, 81L, SIGNER, "reason", "a".repeat(64));
                }
            }));
        }
        var order = inOrder(audit, users);
        order.verify(audit).assertLedgerLockHeld();
        order.verify(users).lockAndRevalidate(SIGNER, signingClock.instant());
        verifyNoInteractions(authentication);
    }

    @Test
    void authenticatedWriterRejectsAnotherActorBeforeLocking() {
        var writer = new MesProBatchRecordExecutionSignatureService();
        var users = mock(SystemSignatureAuthenticationService.class);
        ReflectionTestUtils.setField(writer, "systemSigners", users);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(100L);
            assertThrows(RuntimeException.class, () -> writer.recordAuthenticatedNonconformanceReviewCreateSignature(
                    100L, 81L, SIGNER, "reason", "a".repeat(64)));
        }
        verifyNoInteractions(users);
    }

    private void create(String entry) {
        if ("deviation".equals(entry)) {
            service.createCriticalDeviationReview(99L, new MesProEdhrDeviationNcrCreateReqVO()
                    .setActiveOrderId(6001L).setDeviationIds(List.of(3001L)).setQaReviewerUserId(21L)
                    .setNonconformanceReason("reason").setIdempotencyKey("request-key").setSignaturePassword("unit-credential"));
        } else {
            var request = request();
            if ("batch".equals(entry)) request.setActiveOrderId(null).setBatchExecutionId(9001L);
            service.create(request);
        }
    }

    private MesProEdhrNonconformanceReviewCreateReqVO request() {
        return new MesProEdhrNonconformanceReviewCreateReqVO().setActiveOrderId(6001L)
                .setQaReviewerUserId(21L).setNonconformanceReason("reason").setSignaturePassword("unit-credential");
    }
}
