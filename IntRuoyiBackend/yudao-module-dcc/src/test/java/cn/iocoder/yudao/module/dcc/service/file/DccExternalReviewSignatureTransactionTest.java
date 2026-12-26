package cn.iocoder.yudao.module.dcc.service.file;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Exercise the actual public Spring transaction with a failing downstream workflow and an H2 write. */
class DccExternalReviewSignatureTransactionTest {
    @ParameterizedTest
    @ValueSource(strings = {"rejectTask", "returnTask", "transferTask", "createSignTask"})
    void workflowFailureRollsBackEarlierWrite(String method) {
        var db = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(db);
        jdbc.execute("create table review_test_write(id int primary key)");
        var target = new DccExternalFileReviewServiceImpl();
        var failure = new IllegalStateException("workflow change failed");
        var workflow = mock(DccControlledFileWorkflowServiceImpl.class, call -> {
            assertEquals(method + "WithProcessDefinitionKey", call.getMethod().getName());
            assertEquals(DccExternalFileReviewServiceImpl.BPM_PROCESS_DEFINITION_KEY, call.getArgument(3));
            assertEquals(1, jdbc.update("insert into review_test_write values(1)"));
            throw failure;
        });
        ReflectionTestUtils.setField(target, "workflowService", workflow);
        var tx = new TransactionInterceptor();
        tx.setTransactionManager(new DataSourceTransactionManager(db));
        tx.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(tx);
        var service = (DccExternalFileReviewService) proxy.getProxy();
        try {
            assertSame(failure, assertThrows(IllegalStateException.class, () -> {
                switch (method) {
                    case "rejectTask" -> service.rejectTask(7L, 9L, null);
                    case "returnTask" -> service.returnTask(7L, 9L, null);
                    case "transferTask" -> service.transferTask(7L, 9L, null);
                    case "createSignTask" -> service.createSignTask(7L, 9L, null);
                    default -> fail(method);
                }
            }));
            assertEquals(0, jdbc.queryForObject("select count(*) from review_test_write", Integer.class));
        } finally {
            jdbc.execute("shutdown");
        }
    }
}
