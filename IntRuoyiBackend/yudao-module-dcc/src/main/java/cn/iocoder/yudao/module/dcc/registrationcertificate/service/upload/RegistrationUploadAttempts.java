package cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload;

import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
public class RegistrationUploadAttempts {
    private static final String PREFIX = "DCC-UP2-";
    private static final Pattern KEY = Pattern.compile(PREFIX + "[a-f0-9-]{36}");
    private final RedissonClient redis;

    public RegistrationUploadAttempts(RedissonClient redis) {
        this.redis = redis;
    }

    public record Result(String state, String requestId) {}

    private static final Pattern BUSINESS_KEY = Pattern.compile(
            "DCC-REG-CERT-(UPLOAD|CHANGE|RENEWAL)-[0-9a-fA-F-]{36}");

    private String scope(Long tenant, Long user, String key) {
        if (tenant == null || user == null || key == null || !BUSINESS_KEY.matcher(key).matches()) throw invalidParamException("上传编号无效");
        return "dcc:registration:upload:" + tenant + ":" + user + ":" + key;
    }

    private RBucket<String> ticket(String scope, String attempt) {
        if (attempt == null || !KEY.matcher(attempt).matches()) throw invalidParamException("上传凭据无效");
        return redis.getBucket(scope + ":" + attempt, StringCodec.INSTANCE);
    }

    public String begin(Long tenant, Long user, String key) {
        String attempt = PREFIX + UUID.randomUUID();
        ticket(scope(tenant, user, key), attempt).set("ready", Duration.ofMinutes(30));
        return attempt;
    }

    // The caller holds the watchdog lock through multipart parsing and transaction completion.
    public RLock enter(Long tenant, Long user, String key, String attempt) {
        String scope = scope(tenant, user, key);
        RLock lock = redis.getLock(scope + ":lock");
        if (!lock.tryLock()) return null;
        boolean accepted = false;
        try {
            accepted = "ready".equals(ticket(scope, attempt).getAndDelete());
            return accepted ? lock : null;
        } finally {
            if (!accepted) lock.unlock();
        }
    }

    public Result reconcile(Long tenant, Long user, String key, String attempt, Supplier<String> receipt) {
        String scope = scope(tenant, user, key);
        RLock lock = redis.getLock(scope + ":lock");
        if (!lock.tryLock()) return new Result("UPLOADING", null);
        try {
            // Retire an unconsumed ticket before looking up the committed row. A late
            // multipart request cannot enter after we report a definitive failure.
            ticket(scope, attempt).delete();
            String id = receipt.get();
            return id == null ? new Result("FAILED", null) : new Result("SUCCESS", id);
        } finally {
            lock.unlock();
        }
    }
}
