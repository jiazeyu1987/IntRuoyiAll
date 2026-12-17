package cn.iocoder.yudao.module.mes.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.*;
import cn.iocoder.yudao.module.bpm.approval.service.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesActiveOrderHandoffInitialScopeProjectionTest {
    private MesActiveOrderHandoffApprovalProjection projection;
    private MesActiveOrderHandoffTaskMapper tasks;
    private MesActiveOrderHandoffService handoff;

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(1L);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "handoff-initial"), MesActiveOrderHandoffTaskDO.class);
        projection = new MesActiveOrderHandoffApprovalProjection();
        tasks = mock(MesActiveOrderHandoffTaskMapper.class);
        handoff = mock(MesActiveOrderHandoffService.class);
        var permissions = mock(PermissionApi.class);
        when(permissions.hasAnyPermissions(anyLong(), any(String[].class))).thenReturn(true);
        var workOrders = mock(MesProWorkOrderMapper.class);
        var order = new MesProWorkOrderDO().setId(274L).setCode("MO-274");
        order.setTenantId(1L);
        when(workOrders.selectById(274L)).thenReturn(order);
        var outcomes = mock(MesEdhrApprovalOutcomeReader.class);
        doCallRealMethod().when(outcomes).readAuthorizedHandoff(any());
        for (var entry : Map.of("tasks", tasks, "handoff", handoff, "permissions", permissions,
                "workOrders", workOrders, "users", mock(AdminUserApi.class), "outcomeReader", outcomes).entrySet()) {
            ReflectionTestUtils.setField(projection, entry.getKey(), entry.getValue());
        }
    }

    @AfterEach
    void clear() { TenantContextHolder.clear(); }

    @Test
    void globalLegacyListUsesSameSourcePredicateAndPersonalListUsesScopedOwnQuery() {
        doAnswer(call -> {
            Wrapper<?> query = call.getArgument(0);
            assertTrue(query.getSqlSegment().contains(MesActiveOrderHandoffTaskMapper.visiblePqcHandoffSql()));
            assertTrue(query.getSqlSegment().contains("ao.work_order_id=mes_active_order_handoff_task.work_order_id"));
            return List.of();
        }).when(tasks).selectList(any(Wrapper.class));
        assertTrue(projection.list(context(ApprovalTaskViewType.TODO, true)).isEmpty());
        when(tasks.own(1L, 344L)).thenReturn(List.of());
        assertTrue(projection.list(context(ApprovalTaskViewType.TODO, false)).isEmpty());
        verify(tasks).own(1L, 344L);
        verify(tasks).selectList(any(Wrapper.class));
    }

    @Test
    void prefixAndWindowPreserveSqlTotalAndCountOnlyDoesNotProjectFakeRows() {
        var row = task();
        var context = context(ApprovalTaskViewType.TODO, false);
        when(tasks.selectApprovalCenterPrefix(1L, 344L, false, false, null, 1L, null))
                .thenReturn(new PageResult<>(List.of(row), 3L));
        var prefix = projection.prefix(context, 1);
        assertEquals(3L, prefix.getTotal());
        assertEquals(Set.of("PROCESS_IN_MODULE"), prefix.getList().get(0).getAvailableActions());
        when(tasks.selectApprovalCenterWindow(1L, 344L, false, false, null, 2L, 1L, null))
                .thenReturn(new PageResult<>(List.of(row), 3L));
        var window = projection.window(context, new ApprovalQueryWindow(2, 1));
        assertEquals(3L, window.getTotal());
        assertEquals("41", window.getList().get(0).getSourceTaskId());
        when(tasks.selectApprovalCenterPrefix(1L, 344L, false, false, null, 0L, null))
                .thenReturn(new PageResult<>(List.of(), 3L));
        var count = projection.prefix(context, 0);
        assertEquals(3L, count.getTotal());
        assertTrue(count.getList().isEmpty());
        verify(tasks, never()).own(anyLong(), anyLong());
        verify(tasks, never()).selectList(any(Wrapper.class));
        verifyNoInteractions(handoff);
    }

    @Test
    void doneHistoricalReceptionStillProjectsItsOriginalActorTimeAndReadOnlyRoute() {
        var row = task().setStatus("DONE").setCompletedBy(344L).setCompletionSourceId(176L)
                .setCompletedAt(LocalDateTime.of(2026, 12, 16, 18, 0));
        var before = JsonUtils.toJsonString(row);
        when(tasks.selectApprovalCenterPrefix(1L, 344L, false, true, null, 10L, null))
                .thenReturn(new PageResult<>(List.of(row), 1L));
        var summary = projection.prefix(context(ApprovalTaskViewType.DONE, false), 10).getList().get(0);
        assertEquals(344L, summary.getTaskCompletedByUserId());
        assertEquals(row.getCompletedAt(), summary.getTaskCompletedAt());
        assertEquals("1", summary.getDetailQuery().get("handoffReadOnly"));
        assertEquals("55", summary.getDetailQuery().get("pqcTaskId"));
        assertEquals("COMPLETED", summary.getTaskOutcome());
        assertTrue(summary.getAvailableActions().isEmpty());
        assertEquals(before, JsonUtils.toJsonString(row));
        verifyNoInteractions(handoff);
        verify(tasks, never()).isInitialPqcHandoffSource(any(), any());
    }

    private ApprovalTaskQueryContext context(ApprovalTaskViewType view, boolean global) {
        return ApprovalTaskQueryContext.of(344L, view, ApprovalModuleCode.EDHR, null, 1, 10, global);
    }

    private MesActiveOrderHandoffTaskDO task() {
        var row = new MesActiveOrderHandoffTaskDO().setId(41L).setActiveOrderId(413L).setWorkOrderId(274L)
                .setTaskType("PQC_HANDOFF").setSourceType("PQC_INSPECTION_TASK").setSourceId(55L).setRoundId(55L)
                .setCandidateUserSnapshot("344").setNotificationOnly(false).setStatus("TODO")
                .setActionUrl("/mes/pro/feedback/edhr-batch-pqc-fill?activeOrderId=413&pqcTaskId=55&handoffTaskId=41&roundId=55&handoffType=PQC_HANDOFF");
        row.setTenantId(1L);
        return row;
    }
}
