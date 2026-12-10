package cn.iocoder.yudao.module.mes.framework.edhr;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EdhrServiceFailureAspectTest {
    public void operation(Long workOrderId) { }

    @Test
    void recordsSafeLocationAndCodeAndPreservesOriginalException() throws Throwable {
        Logger logger = (Logger) LoggerFactory.getLogger(EdhrServiceFailureAspect.class);
        ListAppender<ILoggingEvent> capture = new ListAppender<>();
        capture.start();
        logger.addAppender(capture);
        try {
            ProceedingJoinPoint call = mock(ProceedingJoinPoint.class);
            MethodSignature signature = mock(MethodSignature.class);
            when(call.getSignature()).thenReturn(signature);
            when(signature.getMethod()).thenReturn(getClass().getMethod("operation", Long.class));
            when(call.getTarget()).thenReturn(this);
            when(call.getArgs()).thenReturn(new Object[]{42L});
            ServiceException original = new ServiceException(123, "password=secret-password");
            when(call.proceed()).thenThrow(original);
            assertSame(original, assertThrows(ServiceException.class, () -> new EdhrServiceFailureAspect().recordFailure(call)));
            assertEquals(1, capture.list.size());
            String message = capture.list.get(0).getFormattedMessage();
            assertTrue(message.contains("123"), message);
            assertTrue(message.matches("(?s).*origin=.*\\.java:[0-9]+\\).*"), message);
            assertFalse(message.contains("secret-password"));
            assertNull(capture.list.get(0).getThrowableProxy());
        } finally {
            logger.detachAppender(capture);
            capture.stop();
        }
    }

    @Test
    void diagnosticFailureCannotReplaceOriginalException() throws Throwable {
        ProceedingJoinPoint call = mock(ProceedingJoinPoint.class);
        RuntimeException original = new RuntimeException("sensitive SQL");
        when(call.proceed()).thenThrow(original);
        when(call.getSignature()).thenThrow(new IllegalStateException("broken diagnostic"));
        assertSame(original, assertThrows(RuntimeException.class, () -> new EdhrServiceFailureAspect().recordFailure(call)));
    }
}
