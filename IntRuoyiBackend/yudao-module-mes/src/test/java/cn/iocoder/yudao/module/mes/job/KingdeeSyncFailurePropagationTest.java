package cn.iocoder.yudao.module.mes.job;

import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJobAspect;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KingdeeSyncFailurePropagationTest {
    @Test
    void everyFormalHandlerPropagatesTenantFailureAfterAttemptingHealthyTenants() throws Throwable {
        String[] handlers = {
            "erp.job.purchase.KingdeePurchaseOrderSyncJob", "erp.job.sale.KingdeeSaleOrderSyncJob",
            "erp.job.stock.KingdeeStockSyncJob", "erp.job.stock.KingdeeStockMoveSyncJob",
            "erp.job.production.KingdeeProductionPickListSyncJob",
            "erp.job.production.KingdeeProductionReplenishmentListSyncJob",
            "mes.job.md.KingdeeProductItemSyncJob", "mes.job.md.KingdeeBomSyncJob",
            "mes.job.workorder.KingdeeProductionOrderSyncJob",
            "mes.job.workorder.KingdeeProductionMaterialListSyncJob"
        };
        for (String handler : handlers) {
            TenantJob annotation = Class.forName("cn.iocoder.yudao.module." + handler)
                    .getMethod("execute", String.class).getAnnotation(TenantJob.class);
            assertNotNull(annotation, handler);
            assertTrue(annotation.failOnError(), handler);
            TenantFrameworkService tenants = mock(TenantFrameworkService.class);
            when(tenants.getTenantIds()).thenReturn(List.of(1L, 2L));
            ProceedingJoinPoint invocation = mock(ProceedingJoinPoint.class);
            when(invocation.getArgs()).thenReturn(new Object[]{"SCHEDULED"});
            Set<Long> attempted = ConcurrentHashMap.newKeySet();
            when(invocation.proceed()).thenAnswer(call -> {
                long tenant = TenantContextHolder.getRequiredTenantId();
                attempted.add(tenant);
                if (tenant == 1L) throw new IllegalStateException("ERP failed");
                return "ok";
            });
            RuntimeException failure = assertThrows(RuntimeException.class,
                    () -> new TenantJobAspect(tenants).around(invocation, annotation), handler);
            assertTrue(failure.getMessage().contains("ERP failed"), handler);
            assertEquals(Set.of(1L, 2L), attempted, handler);
        }
    }
}
