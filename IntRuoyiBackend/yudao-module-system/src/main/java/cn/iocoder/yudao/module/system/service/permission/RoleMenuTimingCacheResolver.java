package cn.iocoder.yudao.module.system.service.permission;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.CacheOperationInvocationContext;
import org.springframework.cache.interceptor.SimpleCacheResolver;
import org.springframework.stereotype.Component;
import java.util.Collection;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Keeps the existing cache manager, tenant suffixes and eviction order; only times clear(). */
@Component("roleMenuTimingCacheResolver")
public class RoleMenuTimingCacheResolver extends SimpleCacheResolver {
    public RoleMenuTimingCacheResolver(CacheManager cacheManager) { super(cacheManager); }

    @Override public Collection<? extends Cache> resolveCaches(CacheOperationInvocationContext<?> context) {
        return super.resolveCaches(context).stream().map(cache -> (Cache) new TimedCache(cache)).toList();
    }

    @Slf4j
    record TimedCache(Cache delegate) implements Cache {
        @Override public String getName() { return delegate.getName(); }
        @Override public Object getNativeCache() { return delegate.getNativeCache(); }
        @Override public ValueWrapper get(Object key) { return delegate.get(key); }
        @Override public <T> T get(Object key, Class<T> type) { return delegate.get(key, type); }
        @Override public <T> T get(Object key, Callable<T> loader) { return delegate.get(key, loader); }
        @Override public CompletableFuture<?> retrieve(Object key) { return delegate.retrieve(key); }
        @Override public <T> CompletableFuture<T> retrieve(Object key, Supplier<CompletableFuture<T>> loader) {
            return delegate.retrieve(key, loader);
        }
        @Override public void put(Object key, Object value) { delegate.put(key, value); }
        @Override public ValueWrapper putIfAbsent(Object key, Object value) { return delegate.putIfAbsent(key, value); }
        @Override public void evict(Object key) { delegate.evict(key); }
        @Override public boolean evictIfPresent(Object key) { return delegate.evictIfPresent(key); }
        @Override public boolean invalidate() { return delegate.invalidate(); }
        @Override public void clear() {
            long started = System.nanoTime();
            boolean success = false;
            try {
                delegate.clear();
                success = true;
            } finally {
                log.info("permission.role-menu phase=cache-clear tenantId={} cache={} success={} elapsedMs={}",
                        TenantContextHolder.getTenantId(), getName(), success,
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            }
        }
    }
}
