package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.framework.edhr.EdhrServiceFailureAspect;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import static org.junit.jupiter.api.Assertions.*;

public class EdhrFailureProxyTest {
    public static class Work {
        Work nested;
        boolean recover;
        ServiceException failure;
        public void submit(Long workOrderId) {
            if (nested != null) {
                try { nested.submit(workOrderId); } catch (ServiceException error) { if (!recover) throw error; }
            }
            else throw failure;
        }
    }
    @Test
    void caughtInnerFailureIsLoggedWithoutChangingSuccess() {
        Logger logger = (Logger) LoggerFactory.getLogger(EdhrServiceFailureAspect.class);
        ListAppender<ILoggingEvent> capture = new ListAppender<>();
        capture.start(); logger.addAppender(capture);
        try {
            Work inner = new Work(); inner.failure = new ServiceException(123, "blocked");
            Work outer = new Work(); outer.nested = proxy(inner); outer.recover = true;
            assertDoesNotThrow(() -> proxy(outer).submit(42L));
            assertEquals(1, capture.list.size());
            assertTrue(capture.list.get(0).getFormattedMessage().contains("workOrderId=42"));
        } finally { logger.detachAppender(capture); capture.stop(); }
    }
    private Work proxy(Work target) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAspect(new EdhrServiceFailureAspect());
        return factory.getProxy();
    }
    @Test
    void nestedProxiesLogOnceAndPreserveBusinessIdentity() {
        Logger logger = (Logger) LoggerFactory.getLogger(EdhrServiceFailureAspect.class);
        ListAppender<ILoggingEvent> capture = new ListAppender<>();
        capture.start(); logger.addAppender(capture);
        try {
            ServiceException failure = new ServiceException(123, "状态错误 password=private-value\r\n请检查");
            Work inner = new Work(); inner.failure = failure;
            Work outer = new Work(); outer.nested = proxy(inner);
            assertSame(failure, assertThrows(ServiceException.class, () -> proxy(outer).submit(42L)));
            assertEquals(1, capture.list.size());
            String message = capture.list.get(0).getFormattedMessage();
            assertTrue(message.contains("workOrderId=42"));
            assertTrue(message.contains("状态错误"));
            assertTrue(message.contains("EdhrFailureProxyTest.java"));
            assertFalse(message.contains("private-value"));
            assertFalse(message.contains("\n"));
        } finally { logger.detachAppender(capture); capture.stop(); }
    }
}
