package cn.iocoder.yudao.module.system.service.permission;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.transaction.support.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoleMenuTimingCacheResolverTest {
    @Test void clearKeepsCacheIdentityAndActuallyEvictsEntries() {
        var original = new ConcurrentMapCache("menu_role_ids:91");
        var timed = new RoleMenuTimingCacheResolver.TimedCache(original);
        timed.put(1L,"role");
        assertSame(original.getNativeCache(),timed.getNativeCache());
        assertEquals("menu_role_ids:91",timed.getName());
        assertEquals("role",timed.get(1L,String.class));
        timed.clear();
        assertNull(timed.get(1L));
    }
    @Test void failedEvictionStillFails() {
        var original=mock(Cache.class);
        var error=new IllegalStateException("redis unavailable");
        doThrow(error).when(original).clear();
        assertSame(error,assertThrows(IllegalStateException.class,
                () -> new RoleMenuTimingCacheResolver.TimedCache(original).clear()));
        verify(original,times(1)).clear();
    }
    @Test void transactionTimingKeepsSynchronizationOutcomeAndContext() {
        TransactionSynchronizationManager.initSynchronization();
        TenantContextHolder.setTenantId(91L);
        try {
            RoleMenuTiming.trackCommit(91L,12L,"server-generated-hash");
            var callbacks=TransactionSynchronizationManager.getSynchronizations();
            assertEquals(1,callbacks.size());
            callbacks.get(0).beforeCommit(false);
            callbacks.get(0).afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            assertEquals(91L,TenantContextHolder.getTenantId());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TenantContextHolder.clear();
        }
    }
    @Test void springEvictionUsesBothTimedCachesOnlyAfterSuccessfulSave() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext(CacheConfig.class)) {
            var manager=context.getBean(org.springframework.cache.CacheManager.class);
            var probe=context.getBean(SaveProbe.class);
            for(String name:java.util.List.of("menu_role_ids","permission_menu_ids"))
                manager.getCache(name).put(1L,"before");
            assertThrows(IllegalStateException.class, () -> probe.save(true));
            for(String name:java.util.List.of("menu_role_ids","permission_menu_ids"))
                assertNotNull(manager.getCache(name).get(1L));
            probe.save(false);
            for(String name:java.util.List.of("menu_role_ids","permission_menu_ids"))
                assertNull(manager.getCache(name).get(1L));
        }
    }
    @org.springframework.context.annotation.Configuration(proxyBeanMethods=false)
    @org.springframework.cache.annotation.EnableCaching
    static class CacheConfig {
        @org.springframework.context.annotation.Bean
        org.springframework.cache.CacheManager cacheManager() {
            return new org.springframework.cache.concurrent.ConcurrentMapCacheManager("menu_role_ids","permission_menu_ids");
        }
        @org.springframework.context.annotation.Bean
        RoleMenuTimingCacheResolver roleMenuTimingCacheResolver(org.springframework.cache.CacheManager manager) {
            return new RoleMenuTimingCacheResolver(manager);
        }
        @org.springframework.context.annotation.Bean SaveProbe saveProbe() { return new SaveProbe(); }
    }
    static class SaveProbe {
        @org.springframework.cache.annotation.Caching(evict={
            @org.springframework.cache.annotation.CacheEvict(cacheResolver="roleMenuTimingCacheResolver",value="menu_role_ids",allEntries=true),
            @org.springframework.cache.annotation.CacheEvict(cacheResolver="roleMenuTimingCacheResolver",value="permission_menu_ids",allEntries=true)
        })
        public void save(boolean fail) {
            if(fail) throw new IllegalStateException("save failed");
        }
    }

}
