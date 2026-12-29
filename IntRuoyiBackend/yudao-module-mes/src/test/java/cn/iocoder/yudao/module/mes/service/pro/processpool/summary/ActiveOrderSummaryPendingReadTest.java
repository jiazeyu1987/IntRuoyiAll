package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_SUMMARY_PENDING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ActiveOrderSummaryPendingReadTest {
    private static final String DIRTY_QUERY =
            "SELECT EXISTS(SELECT 1 FROM mes_pro_active_order_dirty WHERE tenant_id = :tenant)";

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void allReadEntrypointsRejectPendingTenantBeforeReadingPayloadOrDownstreamServices() {
        TenantContextHolder.setTenantId(7L);
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        var access = mock(MesPackagingLeaderAccess.class);
        var signatureFlows = mock(MesReleaseRehearsalService.class);
        var reader = new ActiveOrderSummaryReader(jdbc, access, signatureFlows);
        when(jdbc.queryForObject(eq(DIRTY_QUERY),
                argThat((MapSqlParameterSource args) -> Long.valueOf(7L).equals(args.getValue("tenant"))),
                eq(Boolean.class))).thenReturn(true);

        Runnable[] reads = {
                () -> reader.leaderPage(11L, new PageParam(), null),
                () -> reader.leaderList(11L),
                () -> reader.production(11L),
                reader::pqc,
                () -> reader.requirePqcVisible(101L)
        };
        for (Runnable read : reads) {
            ServiceException error = assertThrows(ServiceException.class, read::run);
            assertEquals(PRO_PROCESS_POOL_ACTIVE_ORDER_SUMMARY_PENDING.getCode(), error.getCode());
            assertEquals(PRO_PROCESS_POOL_ACTIVE_ORDER_SUMMARY_PENDING.getMsg(), error.getMessage());
        }

        verify(jdbc, times(reads.length)).queryForObject(eq(DIRTY_QUERY),
                argThat((MapSqlParameterSource args) -> Long.valueOf(7L).equals(args.getValue("tenant"))),
                eq(Boolean.class));
        verifyNoMoreInteractions(jdbc);
        verifyNoInteractions(access, signatureFlows);
    }
}
