package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import cn.iocoder.yudao.module.system.api.signature.dto.*;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowIdempotency;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.support.*;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class MesPqcReleaseAuthenticationBoundaryTest {
    @AfterEach void clear(){TenantContextHolder.clear();}
    @Test void failedPasswordAttemptCommitsBeforeReleaseFailureAndNeverAcquiresBusinessLocks() {
        var f=new Fixture(false);
        var command = f.command().setApprovalOpinion(" 核对通过 ");
        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                ()->new TransactionTemplate(f.transactions).executeWithoutResult(tx->f.proxy.approve(2L,command)));
        assertEquals(1,f.db.queryForObject("SELECT attempts FROM auth",Integer.class));
        verifyNoInteractions(f.ledger,f.authority);
        assertEquals(MesReleaseFlowBlockerType.SIGNATURE_AUTHENTICATION_FAILED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        var receipt = failure.getFailure().getRejectedDecision();
        assertEquals("NOT_STARTED", receipt.getOutcome());
        assertEquals("3", receipt.getApplicationId());
        assertEquals("4", receipt.getWorkTaskId());
        assertEquals("2", receipt.getActorId());
        assertEquals(1, receipt.getExpectedVersion());
        assertEquals("approve", receipt.getIdempotencyKey());
        assertEquals(MesReleaseFlowIdempotency.payloadHash("APPROVE", "3", "4", "1", "2", "核对通过"),
                receipt.getPayloadHash());
    }
    @Test void uncertainAuthenticationFailureNeverBecomesCorrectableDecisionRejection() {
        var f = new Fixture(false);
        var original = new IllegalStateException("authentication audit outcome unknown");
        doThrow(original).when(f.authentication).authenticate(any());
        assertSame(original, assertThrows(IllegalStateException.class, () -> f.proxy.approve(2L, f.command())));
        assertEquals(0, f.db.queryForObject("SELECT attempts FROM auth", Integer.class));
        verifyNoInteractions(f.ledger, f.authority);
    }
    @Test void successfulAuthenticationIsRevalidatedInsideBusinessTransactionAndSurvivesBusinessFailure() {
        var f=new Fixture(true);
        doAnswer(c->{assertTrue(TransactionSynchronizationManager.isActualTransactionActive());throw new IllegalStateException("credential disabled after authentication");})
                .when(f.authentication).lockAndRevalidate(any(),any());
        assertThrows(RuntimeException.class,()->f.proxy.approve(2L,f.command()));
        assertEquals(1,f.db.queryForObject("SELECT attempts FROM auth",Integer.class));
        var order=inOrder(f.authentication,f.ledger);
        order.verify(f.authentication).authenticate(any());order.verify(f.ledger).acquireLedgerLock();
        order.verify(f.authentication).lockAndRevalidate(any(),any());
        verifyNoInteractions(f.authority);
    }
    @Test void signerLocksBeforeAuthorityAndBusinessFailureRollsBackDecisionOnly() {
        var f = new Fixture(true);
        doAnswer(call -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            f.db.update("UPDATE auth SET attempts=attempts+10");
            return call.getArgument(0);
        }).when(f.authentication).lockAndRevalidate(any(), any());
        var failure = new IllegalStateException("authority unavailable");
        doThrow(failure).when(f.authority).lockTenantApprovalAuthority(71L);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> f.proxy.approve(2L, f.command())));
        assertEquals(1, f.db.queryForObject("SELECT attempts FROM auth", Integer.class));
        var order=inOrder(f.authentication,f.ledger,f.authority);
        order.verify(f.authentication).authenticate(any());order.verify(f.ledger).acquireLedgerLock();
        order.verify(f.authentication).lockAndRevalidate(any(),any());order.verify(f.authority).lockTenantApprovalAuthority(71L);
    }
    @Test void lockConflictReturnsBoundReceiptOnlyAfterDecisionRollback() {
        var f = new Fixture(true);
        var command = f.command().setApprovalOpinion(" 核对通过 ");
        var conflict = new CannotAcquireLockException("locked production task");
        doAnswer(call -> {
            f.db.update("UPDATE auth SET attempts=attempts+10");
            throw conflict;
        }).when(f.ledger).acquireLedgerLock();

        var failure = assertThrows(MesReleaseFlowBlockerException.class, () -> f.proxy.approve(2L, command));
        assertSame(conflict, failure.getCause());
        assertEquals(1, f.db.queryForObject("SELECT attempts FROM auth", Integer.class));
        verify(f.ledger, times(1)).acquireLedgerLock();
        assertEquals(MesReleaseFlowBlockerType.PQC_RELEASE_LOCK_CONFLICT,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        var receipt = failure.getFailure().getRejectedDecision();
        assertEquals("ROLLED_BACK", receipt.getOutcome());
        assertEquals("3", receipt.getApplicationId());
        assertEquals("4", receipt.getWorkTaskId());
        assertEquals("2", receipt.getActorId());
        assertEquals(1, receipt.getExpectedVersion());
        assertEquals("approve", receipt.getIdempotencyKey());
        assertEquals(MesReleaseFlowIdempotency.payloadHash("APPROVE", "3", "4", "1", "2", "核对通过"),
                receipt.getPayloadHash());
    }
    @Test void lockFailureOutsideDecisionCannotAuthorizeResubmission() {
        var f = new Fixture(true);
        var conflict = new CannotAcquireLockException("authentication outcome unknown");
        doThrow(conflict).when(f.authentication).authenticate(any());
        assertSame(conflict, assertThrows(CannotAcquireLockException.class, () -> f.proxy.approve(2L, f.command())));
        verifyNoInteractions(f.ledger, f.authority);
    }
    static class Fixture {
        final SystemSignatureAuthenticationService authentication=mock(SystemSignatureAuthenticationService.class);
        final GxpAuditService ledger=mock(GxpAuditService.class);
        final ApprovalAuthorityApi authority=mock(ApprovalAuthorityApi.class);
        final DataSourceTransactionManager transactions;
        final JdbcTemplate db;
        final MesPqcProductionReleaseService proxy;
        Fixture(boolean success) {
            TenantContextHolder.setTenantId(71L);
            var ds=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa","");
            transactions=new DataSourceTransactionManager(ds);db=new JdbcTemplate(ds);
            db.execute("CREATE TABLE auth(attempts INT)");db.update("INSERT INTO auth VALUES(0)");
            var service=new MesPqcProductionReleaseServiceImpl(null,null,null,null,null,null,null,null,null,null,null,java.time.Clock.systemUTC());
            ReflectionTestUtils.setField(service,"signatureAuthentication",authentication);ReflectionTestUtils.setField(service,"transactionManager",transactions);
            ReflectionTestUtils.setField(service,"gxpAuditService",ledger);ReflectionTestUtils.setField(service,"approvalAuthority",authority);
            when(authentication.authenticate(any())).thenAnswer(c->{
                assertFalse(TransactionSynchronizationManager.isActualTransactionActive(),"Authentication must precede the release transaction");
                var independent=new TransactionTemplate(transactions);independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                return independent.execute(tx->{db.update("UPDATE auth SET attempts=attempts+1");
                    return new SignatureAuthenticationOutcome(success?new AuthenticatedSigner(71L,"SYSTEM_USER",2L,2L,UUID.randomUUID().toString(),1L,"request"):null,success?null:"WRONG_PASSWORD");});
            });
            var factory=new ProxyFactory(service);factory.addAdvice(new TransactionInterceptor(transactions,new AnnotationTransactionAttributeSource()));
            proxy=(MesPqcProductionReleaseService)factory.getProxy();
        }
        MesPqcProductionReleaseApproveCommand command(){return new MesPqcProductionReleaseApproveCommand().setApplicationId(3L).setPqcReleaseWorkTaskId(4L)
                .setExpectedVersion(1).setSignaturePassword("test-credential").setIdempotencyKey("approve");}
    }
}
