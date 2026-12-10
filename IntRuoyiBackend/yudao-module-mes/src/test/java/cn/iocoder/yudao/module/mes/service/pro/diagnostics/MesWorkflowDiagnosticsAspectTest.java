package cn.iocoder.yudao.module.mes.service.pro.diagnostics;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.content.ApprovalReviewDiagnostics;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewRespVO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrDeviationHandlingServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderAddReqBO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import java.util.Map;
import java.util.HashMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import javax.sql.DataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real Spring AOP + H2 transactions; business dependencies fail at a controlled ledger boundary. */
class MesWorkflowDiagnosticsAspectTest {
    private final Map<Class<?>, Object> services = new HashMap<>();
    private PlatformTransactionManager transactionManager;
    private JdbcTemplate jdbc;
    private final Logger logger = (Logger) LoggerFactory.getLogger(ApprovalReviewDiagnostics.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final IllegalStateException failure = new IllegalStateException("private-password-and-opinion");

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        appender.start(); logger.addAppender(appender);
        var source = new DriverManagerDataSource("jdbc:h2:mem:workflow_log_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(source);
        transactionManager = new DataSourceTransactionManager(source);
        var audit = mock(GxpAuditService.class);
        var orders = mock(MesTeamLeaderActiveOrderServiceImpl.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(orders, "gxpAuditService", audit);
        services.put(MesTeamLeaderActiveOrderServiceImpl.class, proxy(orders));
        var reviews = new MesProEdhrNonconformanceReviewServiceImpl();
        ReflectionTestUtils.setField(reviews, "unifiedAudit", audit);
        services.put(MesProEdhrNonconformanceReviewServiceImpl.class, proxy(reviews));
        var deviations = mock(MesProEdhrDeviationHandlingServiceImpl.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(deviations, "gxpAuditService", audit);
        var security = mock(SecurityFrameworkService.class);
        when(security.hasAnyPermissions(any(String[].class))).thenReturn(true);
        ReflectionTestUtils.setField(deviations, "securityFrameworkService", security);
        services.put(MesProEdhrDeviationHandlingServiceImpl.class, proxy(deviations));
        services.put(Flow.class, proxy(new Flow(jdbc)));
        services.put(GxpAuditService.class, audit);
        jdbc.execute("CREATE TABLE effects(id INT)");
        doAnswer(call -> { jdbc.update("INSERT INTO effects VALUES(1)"); throw failure; })
                .when(service(GxpAuditService.class)).acquireLedgerLock();
    }

    @AfterEach void cleanup() {
        logger.detachAppender(appender); appender.stop(); TenantContextHolder.clear();
        assertNull(MesWorkflowDiagnostics.CURRENT.get());
    }

    @ParameterizedTest @ValueSource(strings = {"ACTIVE_ORDER_ADD", "NCR_ASSIGN", "DEVIATION_CLOSE"})
    void realBusinessEntrypointsLogFailureAndRollbackWithoutChangingOriginalException(String operation) {
        var thrown = assertThrows(IllegalStateException.class, () -> {
            switch (operation) {
                case "ACTIVE_ORDER_ADD" -> {
                    var service = service(MesTeamLeaderActiveOrderServiceImpl.class);
                    assertTrue(AopUtils.isAopProxy(service));
                    service.addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                            .leaderUserId(100L).workOrderId(301L).idempotencyKey(UUID.randomUUID().toString()).build());
                }
                case "NCR_ASSIGN" -> service(MesProEdhrNonconformanceReviewServiceImpl.class).assignReviewer(77L, 100L);
                case "DEVIATION_CLOSE" -> service(MesProEdhrDeviationHandlingServiceImpl.class).closeNormally(100L, 88L, 1, "hash");
                default -> throw new AssertionError(operation);
            }
        });
        assertSame(failure, thrown);
        String logs = logs();
        assertTrue(logs.contains("operation=" + operation));
        assertTrue(logs.contains("event=FAILED stage=AUDIT_LEDGER_LOCK"));
        assertTrue(logs.contains("outcome=ROLLED_BACK"));
        assertFalse(logs.contains("outcome=COMMITTED"));
        assertFalse(logs.contains("private-password-and-opinion"));
        String expected = switch (operation) {
            case "ACTIVE_ORDER_ADD" -> "workOrderId=301";
            case "NCR_ASSIGN" -> "reviewId=77";
            default -> "deviationId=88";
        };
        assertTrue(logs.contains(expected));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM effects", Integer.class));
    }

    @Test void successLogsActualCommitAndAllowsOnlyResultIdentifiersAndStates() {
        var result = service(Flow.class).succeed();
        assertEquals(77L, result.getId());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM effects", Integer.class));
        assertTrue(logs().contains("outcome=COMMITTED"));
        assertEquals(1, appender.list.stream().filter(e -> e.getFormattedMessage().contains("event=TRANSACTION_COMPLETED")).count(),
                "Self-invocation checkpoints must not register duplicate callbacks");
        assertTrue(logs().contains("reviewId=77"));
        assertTrue(logs().contains("reviewStatus=closed"));
        assertTrue(logs().contains("disposition=concession_release"));
        assertFalse(logs().contains("private-product-facts"));
        assertFalse(logs().contains("private-review-opinion"));
    }

    @Test void checkedFailureIsRethrownUnchangedAndScopeIsCleared() {
        var expected = new Exception("private-checked-message");
        var thrown = assertThrows(Exception.class, () -> service(Flow.class).checkedFailure(expected));
        assertSame(expected, thrown);
        assertTrue(logs().contains("event=FAILED stage=CHECKED_BOUNDARY"));
        assertFalse(logs().contains("private-checked-message"));
        assertNull(MesWorkflowDiagnostics.CURRENT.get());
    }

    @Test void nestedServicesKeepOneAttemptAndRestoreParentStageContext() {
        proxy(new Parent(service(Flow.class))).run();
        var lines = appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
        assertEquals(1, lines.stream().map(line -> line.split(" attemptId=")[1].split(" ")[0]).distinct().count());
        assertTrue(lines.stream().anyMatch(line -> line.contains("operation=ACTIVE_ORDER_PARENT")
                && line.contains("event=STAGE_BEGIN stage=PARENT_AFTER_CHILD")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("operation=NCR_TEST_SUCCESS") && line.contains("outcome=COMMITTED")));
        assertNull(MesWorkflowDiagnostics.CURRENT.get());
    }

    @Test void unannotatedReadsDoNotProduceWorkflowLogs() {
        assertEquals("read", service(Flow.class).unobservedRead());
        assertTrue(appender.list.isEmpty());
    }

    private String logs() { return appender.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (a,b) -> a + "\n" + b); }

    @SuppressWarnings("unchecked")
    private <T> T proxy(T target) {
        var factory = new AspectJProxyFactory(target);
        factory.setProxyTargetClass(true);
        // Same order as production: workflow aspect outside Spring's transaction advice.
        factory.addAspect(new MesWorkflowDiagnosticsAspect());
        factory.addAdvice(new TransactionInterceptor(transactionManager, new AnnotationTransactionAttributeSource()));
        return (T) factory.getProxy();
    }

    private <T> T service(Class<T> type) { return type.cast(services.get(type)); }

    static class Flow {
        private final JdbcTemplate jdbc;
        Flow(JdbcTemplate jdbc) { this.jdbc = jdbc; }
        @Transactional @MesWorkflowOperation("NCR_TEST_SUCCESS")
        public MesProEdhrNonconformanceReviewRespVO succeed() {
            MesWorkflowDiagnostics.transaction(); MesWorkflowDiagnostics.transaction();
            MesWorkflowDiagnostics.stage("PERSIST_DISPOSITION");
            jdbc.update("INSERT INTO effects VALUES(1)");
            return new MesProEdhrNonconformanceReviewRespVO().setId(77L).setReviewStatus("closed")
                    .setDisposition("concession_release").setNonconformanceReason("private-product-facts")
                    .setReviewOpinion("private-review-opinion");
        }
        @MesWorkflowOperation("DEVIATION_TEST_CHECKED")
        public void checkedFailure(Exception failure) throws Exception {
            MesWorkflowDiagnostics.stage("CHECKED_BOUNDARY"); throw failure;
        }
        public String unobservedRead() { return "read"; }
    }

    static class Parent {
        private final Flow child;
        Parent(Flow child) { this.child = child; }
        @MesWorkflowOperation("ACTIVE_ORDER_PARENT")
        public MesProEdhrNonconformanceReviewRespVO run() {
            MesWorkflowDiagnostics.reference("workOrderId", 301L);
            var result = child.succeed();
            MesWorkflowDiagnostics.stage("PARENT_AFTER_CHILD");
            return result;
        }
    }
}
