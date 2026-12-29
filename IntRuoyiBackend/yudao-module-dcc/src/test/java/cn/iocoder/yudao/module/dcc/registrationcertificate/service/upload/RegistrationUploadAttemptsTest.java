package cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationUploadAttemptsTest {
    private final RedissonClient redis = mock(RedissonClient.class);
    private final RLock lock = mock(RLock.class);
    private final RBucket<String> ticket = mock(RBucket.class);
    private final RegistrationUploadAttempts attempts = new RegistrationUploadAttempts(redis);
    private final String key = "DCC-REG-CERT-UPLOAD-" + java.util.UUID.randomUUID();
    private String attempt;

    @BeforeEach
    void setup() {
        when(redis.<String>getBucket(anyString(), eq(StringCodec.INSTANCE))).thenReturn(ticket);
        when(redis.getLock(anyString())).thenReturn(lock);
        attempt = attempts.begin(1L, 2L, key);
    }

    @Test
    void inFlightCannotBeDeclaredFailed() {
        when(lock.tryLock()).thenReturn(false);
        var result = attempts.reconcile(1L, 2L, key, attempt, () -> fail("must not read an uncommitted receipt"));
        assertEquals("UPLOADING", result.state());
        verify(ticket, never()).delete();
    }

    @Test
    void confirmedFailureRetiresLateRequest() {
        when(lock.tryLock()).thenReturn(true);
        var result = attempts.reconcile(1L, 2L, key, attempt, () -> {
            verify(ticket).delete();
            return null;
        });
        assertEquals("FAILED", result.state());
        assertNull(attempts.enter(1L, 2L, key, attempt));
        verify(lock, times(2)).unlock();
    }

    @Test
    void committedReceiptWinsAndTicketCannotBeUsedTwice() {
        when(lock.tryLock()).thenReturn(true);
        when(ticket.getAndDelete()).thenReturn("ready").thenReturn(null);
        assertSame(lock, attempts.enter(1L, 2L, key, attempt));
        lock.unlock();
        assertNull(attempts.enter(1L, 2L, key, attempt));
        var result = attempts.reconcile(1L, 2L, key, attempt, () -> "419");
        assertEquals("SUCCESS", result.state());
        assertEquals("419", result.requestId());
    }

    @Test
    void lookupFailureNeverAuthorizesRetry() {
        when(lock.tryLock()).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> attempts.reconcile(1L, 2L, key, attempt,
                () -> { throw new IllegalStateException("unavailable"); }));
        verify(lock).unlock();
    }
}
