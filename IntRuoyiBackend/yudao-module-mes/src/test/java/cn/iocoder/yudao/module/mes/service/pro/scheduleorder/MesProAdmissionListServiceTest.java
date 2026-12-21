package cn.iocoder.yudao.module.mes.service.pro.scheduleorder;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo.MesProScheduleOrderAdmissionDiffPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProAdmissionListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionOrderSyncRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.mysql.md.workstation.MesMdWorkstationMapper;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessService;
import cn.iocoder.yudao.module.mes.enums.pro.MesProRouteFlowConfigTypeEnum;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MesProAdmissionListServiceTest {
    @Test
    void basicProductPageSharesEnabledRouteAndResourceReadsAndPropagatesFailure() {
        var fixture = new Fixture();
        var admission = fixture.admission;
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
            request.setProductName("球囊");
            when(admission.countBasic(eq(1L), org.mockito.ArgumentMatchers.any(), eq(request))).thenReturn(2L);
            when(admission.selectBasicPageIds(eq(1L), org.mockito.ArgumentMatchers.any(), eq(request), eq(0L)))
                    .thenReturn(List.of(100L, 101L));
            when(fixture.workOrder.selectListByIds(List.of(100L, 101L))).thenReturn(List.of(
                    MesProWorkOrderDO.builder().id(100L).productId(10L).status(1).build(),
                    MesProWorkOrderDO.builder().id(101L).productId(11L).status(1).build()));
            fixture.mockReadyRoute(10L, 201L, 301L, 401L, 501L);
            when(fixture.routeProduct.selectListByItemId(11L)).thenReturn(List.of(
                    MesProRouteProductDO.builder().routeId(201L).itemId(11L).build()));
            var result = fixture.service.getAdmissionDiff(request);
            assertEquals(2L, result.getTotal());
            assertEquals(2, result.getList().size());
            verify(fixture.routeMapper).selectById(201L);
            verify(fixture.routeVersionMapper).selectActiveByRouteId(201L);
            verify(fixture.routeProcessMapper).selectListByRouteId(201L);
            verify(fixture.routeScheduleConfigMapper).selectListByRouteVersionId(301L);
            verify(fixture.routeFlowProcessConfigMapper).selectListByRouteIdAndUseType(201L, "SCHEDULE");
            verify(fixture.workstationMapper).selectListByProcessIds(List.of(501L), CommonStatusEnum.ENABLE.getStatus());
            var failure = new IllegalStateException("resource read failed");
            when(fixture.workstationMapper.selectListByProcessIds(List.of(501L), CommonStatusEnum.ENABLE.getStatus()))
                    .thenThrow(failure);
            org.junit.jupiter.api.Assertions.assertSame(failure,
                    org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                            () -> fixture.service.getAdmissionDiff(request)));
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
    }


    @Test
    void sharesRouteReadsOnlyWithinRequestAndPreservesProductActions() {
        TenantContextHolder.setTenantId(1L);
        try {
            var fixture = new Fixture();
            var routes = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper.class);
            ReflectionTestUtils.setField(fixture.service, "routeMapper", routes);
            when(fixture.routeProduct.selectListByItemId(any())).thenReturn(List.of(
                    cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO.builder().routeId(7L).build()));
            when(fixture.admission.selectRouteCheckProductIds(eq(1L), any())).thenReturn(List.of(21L, 22L));
            when(fixture.admission.selectSummary(eq(1L), any(), any(), anyList(), anyList())).thenReturn(
                    Map.of("total", 2L, "warnCount", 0, "readyCount", 0, "alreadyAdmittedCount", 0, "blockedCount", 2));
            when(fixture.admission.selectPageIds(eq(1L), any(), any(), anyList(), anyList(), any(), anyLong()))
                    .thenReturn(List.of(101L, 102L));
            when(fixture.workOrder.selectListByIds(any())).thenReturn(List.of(
                    MesProWorkOrderDO.builder().id(101L).productId(21L).status(1).build(),
                    MesProWorkOrderDO.builder().id(102L).productId(22L).status(1).build()));
            var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
            request.setAdmissionStatus("BLOCKED");
            var result = fixture.service.getAdmissionDiff(request);
            verify(routes).selectById(7L);
            assertEquals(21L, result.getList().get(0).getActions().get(0).getTargetQuery().get("productId"));
            assertEquals(22L, result.getList().get(1).getActions().get(0).getTargetQuery().get("productId"));
            request.setAdmissionStatus(null);
            request.setProductName("球囊");
            when(fixture.admission.countBasic(eq(1L), any(), same(request))).thenReturn(2L);
            when(fixture.admission.selectBasicPageIds(eq(1L), any(), same(request), eq(0L)))
                    .thenReturn(List.of(101L, 102L));
            var basicResult = fixture.service.getAdmissionDiff(request);
            assertEquals(21L, basicResult.getList().get(0).getActions().get(0).getTargetQuery().get("productId"));
            assertEquals(22L, basicResult.getList().get(1).getActions().get(0).getTargetQuery().get("productId"));
            verify(routes, times(2)).selectById(7L);
        } finally { TenantContextHolder.clear(); }
    }

    @Test
    void validatesEachCandidateProductOnceAndFetchesOnlySqlSelectedWorkOrders() {
        TenantContextHolder.setTenantId(1L);
        try {
            var fixture = new Fixture();
            when(fixture.admission.selectRouteCheckProductIds(eq(1L), any())).thenReturn(List.of(21L, 22L));
            when(fixture.routeProduct.selectListByItemId(any())).thenReturn(List.of());
            when(fixture.admission.selectSummary(eq(1L), any(), any(), anyList(), anyList())).thenReturn(
                    Map.of("total", 103L, "warnCount", 0, "readyCount", 0, "alreadyAdmittedCount", 0, "blockedCount", 103));
            var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
            request.setPageNo(3); request.setPageSize(10); request.setMessage("未绑定");
            when(fixture.admission.selectPageIds(eq(1L), any(), any(), anyList(), anyList(), same(request), eq(20L))).thenReturn(List.of(102L, 101L));
            when(fixture.workOrder.selectListByIds(List.of(102L, 101L))).thenReturn(List.of(
                    MesProWorkOrderDO.builder().id(101L).productId(21L).status(1).build(),
                    MesProWorkOrderDO.builder().id(102L).productId(21L).status(1).build()));
            when(fixture.schedule.selectListByWorkOrderIds(any())).thenReturn(List.of());
            var result = fixture.service.getAdmissionDiff(request);
            assertEquals(103L, result.getTotal());
            assertEquals(List.of(102L, 101L), result.getList().stream().map(row -> row.getWorkOrderId()).toList());
            assertTrue(result.getList().stream().allMatch(row -> "BLOCKED_MISSING_ROUTE".equals(row.getReasonCode())));
            assertEquals(103, result.getSummary().getBlockedCount());
            verify(fixture.routeProduct).selectListByItemId(21L);
            verify(fixture.routeProduct).selectListByItemId(22L);
            verify(fixture.routeProduct).selectOrderPins(List.of(102L, 101L));
            verifyNoMoreInteractions(fixture.routeProduct);
            verify(fixture.workOrder).selectListByIds(List.of(102L, 101L));
            verifyNoMoreInteractions(fixture.workOrder);
        } finally { TenantContextHolder.clear(); }
    }

    @Test
    void malformedColumnStopsBeforeRealtimeReadsAndValidatorFailureIsNotSwallowed() {
        TenantContextHolder.setTenantId(1L);
        try {
            var fixture = new Fixture();
            var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
            request.setListFilters("[{\"key\":\"untrusted\",\"operator\":\"eq\",\"value\":1}]");
            assertThrows(RuntimeException.class, () -> fixture.service.getAdmissionDiff(request));
            verifyNoInteractions(fixture.admission, fixture.workOrder, fixture.routeProduct);
            request.setListFilters(null);
            request.setAdmissionStatus("BLOCKED");
            when(fixture.admission.selectRouteCheckProductIds(eq(1L), any())).thenReturn(List.of(21L));
            var failure = new IllegalStateException("authoritative configuration failure");
            when(fixture.routeProduct.selectListByItemId(21L)).thenThrow(failure);
            assertSame(failure, assertThrows(IllegalStateException.class, () -> fixture.service.getAdmissionDiff(request)));
            verify(fixture.admission, never()).selectSummary(any(), any(), any(), anyList(), anyList());
        } finally { TenantContextHolder.clear(); }
    }

    @Test
    void productCodeSearchChecksRoutesWithoutRequiringErpIdentities() {
        TenantContextHolder.setTenantId(1L);
        try {
            var fixture = new Fixture();
            var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
            request.setProductCode("YXN.002");
            request.setPageNo(2);
            request.setPageSize(3);
            when(fixture.admission.countBasic(eq(1L), any(), same(request))).thenReturn(24L);
            when(fixture.admission.selectBasicPageIds(eq(1L), any(), same(request), eq(3L)))
                    .thenReturn(List.of(103L, 102L, 101L));
            when(fixture.workOrder.selectListByIds(List.of(103L, 102L, 101L))).thenReturn(List.of(
                    MesProWorkOrderDO.builder().id(101L).productId(21L).status(1).build(),
                    MesProWorkOrderDO.builder().id(102L).productId(21L).status(1).build(),
                    MesProWorkOrderDO.builder().id(103L).productId(21L).status(1).build()));

            var result = fixture.service.getAdmissionDiff(request);
            assertEquals(24L, result.getTotal());
            assertEquals(3, result.getSummary().getBlockedCount());
            assertEquals(List.of("BLOCKED_MISSING_ROUTE", "BLOCKED_MISSING_ROUTE", "BLOCKED_MISSING_ROUTE"),
                    result.getList().stream().map(row -> row.getReasonCode()).toList());
            verifyNoInteractions(fixture.sync);
            verify(fixture.routeProduct).selectListByItemId(21L);
            verify(fixture.admission, never()).selectRouteCheckProductIds(any(), any());
        } finally { TenantContextHolder.clear(); }
    }

    @Test
    void browserProductColumnFilterUsesPageRowsOnlyWhenTheyCoverTheWholeSummary() {
        TenantContextHolder.setTenantId(1L);
        try {
            var fixture = new Fixture();
            var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
            request.setPageSize(20);
            request.setListFilters("[{\"key\":\"productCode\",\"operator\":\"contains\",\"value\":\"YXN.002.001.2003\"}]");
            when(fixture.admission.countBasic(eq(1L), any(), same(request))).thenReturn(1L, 21L);
            when(fixture.admission.selectBasicPageIds(eq(1L), any(), same(request), eq(0L))).thenReturn(List.of(101L));
            when(fixture.workOrder.selectListByIds(List.of(101L))).thenReturn(List.of(
                    MesProWorkOrderDO.builder().id(101L).productId(21L).status(1).build()));
            assertEquals(1, fixture.service.getAdmissionDiff(request).getSummary().getBlockedCount());
            verify(fixture.admission, never()).selectRouteCheckProductIds(any(), any());
            when(fixture.admission.selectSummary(eq(1L), any(), any(), anyList(), anyList())).thenReturn(
                    Map.of("total", 21L, "warnCount", 1, "readyCount", 0, "alreadyAdmittedCount", 0, "blockedCount", 20));
            request.setPageNo(2);
            var second = fixture.service.getAdmissionDiff(request);
            assertEquals(21L, second.getTotal());
            assertEquals(20, second.getSummary().getBlockedCount());
            assertEquals(1, second.getSummary().getWarnCount());
        } finally { TenantContextHolder.clear(); }
    }

    private static final class Fixture {
        final MesProScheduleOrderServiceImpl service = new MesProScheduleOrderServiceImpl();
        final MesProAdmissionListMapper admission = mock(MesProAdmissionListMapper.class);
        final MesProWorkOrderMapper workOrder = mock(MesProWorkOrderMapper.class);
        final MesProScheduleOrderMapper schedule = mock(MesProScheduleOrderMapper.class);
        final MesProRouteProductMapper routeProduct = mock(MesProRouteProductMapper.class);
        final MesKingdeeProductionOrderSyncRecordMapper sync = mock(MesKingdeeProductionOrderSyncRecordMapper.class);
        final MesProRouteMapper routeMapper = mock(MesProRouteMapper.class);
        final MesProRouteVersionMapper routeVersionMapper = mock(MesProRouteVersionMapper.class);
        final MesProRouteProcessMapper routeProcessMapper = mock(MesProRouteProcessMapper.class);
        final MesProRouteScheduleConfigMapper routeScheduleConfigMapper = mock(MesProRouteScheduleConfigMapper.class);
        final MesProRouteFlowProcessConfigMapper routeFlowProcessConfigMapper = mock(MesProRouteFlowProcessConfigMapper.class);
        final MesProRouteFlowConfigMapper routeFlowConfigMapper = mock(MesProRouteFlowConfigMapper.class);
        final MesProRouteProcessService routeProcessService = mock(MesProRouteProcessService.class);
        final MesMdWorkstationMapper workstationMapper = mock(MesMdWorkstationMapper.class);
        final cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryProcessMapper machineryProcessMapper = mock(cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryProcessMapper.class);

    private void mockReadyRoute(Long productId, Long routeId, Long routeVersionId, Long routeProcessId, Long processId) {
        when(routeProduct.selectListByItemId(productId)).thenReturn(List.of(MesProRouteProductDO.builder()
                .routeId(routeId)
                .itemId(productId)
                .build()));
        when(routeMapper.selectById(routeId)).thenReturn(MesProRouteDO.builder()
                .id(routeId)
                .status(CommonStatusEnum.ENABLE.getStatus())
                .build());
        when(routeVersionMapper.selectActiveByRouteId(routeId)).thenReturn(MesProRouteVersionDO.builder()
                .id(routeVersionId)
                .routeId(routeId)
                .active(Boolean.TRUE)
                .versionNo("V1")
                .build());
        when(routeProcessMapper.selectListByRouteId(routeId)).thenReturn(List.of(MesProRouteProcessDO.builder()
                .id(routeProcessId)
                .routeId(routeId)
                .processId(processId)
                .build()));
        when(routeFlowProcessConfigMapper.selectListByRouteIdAndUseType(routeId, MesProRouteFlowConfigTypeEnum.SCHEDULE.getType()))
                .thenReturn(List.of(MesProRouteFlowProcessConfigDO.builder()
                        .routeFlowConfigId(routeId)
                        .routeId(routeId)
                        .routeProcessId(routeProcessId)
                        .useType(MesProRouteFlowConfigTypeEnum.SCHEDULE.getType())
                        .enabled(Boolean.TRUE)
                        .build()));
        when(routeScheduleConfigMapper.selectListByRouteVersionId(routeVersionId)).thenReturn(List.of(
                MesProRouteScheduleConfigDO.builder()
                        .id(601L)
                        .routeVersionId(routeVersionId)
                        .routeProcessId(routeProcessId)
                        .capacityMode("FINITE_HOURLY")
                        .hourlyCapacity(new BigDecimal("10.000000"))
                        .build()));
        when(workstationMapper.selectListByProcessIds(List.of(processId), CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(List.of());
    }

        Fixture() {
            ReflectionTestUtils.setField(service, "scheduleDefaultCompatibilityPolicy",
                    new cn.iocoder.yudao.module.mes.service.pro.schedule.component.ScheduleDefaultCompatibilityPolicy());
            ReflectionTestUtils.setField(service, "routeMapper", routeMapper);
            ReflectionTestUtils.setField(service, "routeVersionMapper", routeVersionMapper);
            ReflectionTestUtils.setField(service, "routeProcessMapper", routeProcessMapper);
            ReflectionTestUtils.setField(service, "routeScheduleConfigMapper", routeScheduleConfigMapper);
            ReflectionTestUtils.setField(service, "routeFlowProcessConfigMapper", routeFlowProcessConfigMapper);
            ReflectionTestUtils.setField(service, "routeFlowConfigMapper", routeFlowConfigMapper);
            ReflectionTestUtils.setField(service, "routeProcessService", routeProcessService);
            ReflectionTestUtils.setField(service, "workstationMapper", workstationMapper);
            ReflectionTestUtils.setField(service, "machineryProcessMapper", machineryProcessMapper);
            when(routeProcessService.resolveFrozenRouteProcess(any(), any(), any())).thenAnswer(invocation ->
                    MesProRouteProcessDO.builder().id(invocation.getArgument(0)).build());
            when(routeProcessService.getProcessIdentityMap(anyCollection())).thenReturn(Map.of(501L, 501L));
            when(routeFlowConfigMapper.selectByRouteIdAndUseType(any(), any())).thenAnswer(invocation ->
                    MesProRouteFlowConfigDO.builder().id(invocation.getArgument(0)).routeId(invocation.getArgument(0))
                            .useType("SCHEDULE").enabled(true).build());

            ReflectionTestUtils.setField(service, "admissionListMapper", admission);
            ReflectionTestUtils.setField(service, "workOrderMapper", workOrder);
            ReflectionTestUtils.setField(service, "scheduleOrderMapper", schedule);
            ReflectionTestUtils.setField(service, "routeProductMapper", routeProduct);
            ReflectionTestUtils.setField(service, "syncRecordMapper", sync);
        }
    }
}
