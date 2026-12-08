package cn.iocoder.yudao.module.mes.service.pro.scheduleorder;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo.MesProScheduleOrderPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo.MesProScheduleOrderProcessWipRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProScheduleOrderSourceScopeTest {
    @Test
    void incompleteSourceFailsWithReadableBusinessError() {
        var service = new MesProScheduleOrderServiceImpl();
        var req = new MesProScheduleOrderPageReqVO();
        req.setSourceApplyLogId(10L);
        var error = assertThrows(ServiceException.class, () -> service.getScheduleOrderPage(req));
        assertTrue(error.getMessage().contains("来源统计范围不完整"));
    }

    @Test
    void staleLogFailsInsteadOfReturningAllOrders() {
        var service = spy(new MesProScheduleOrderServiceImpl());
        doReturn(11L).when(service).getLatestSuccessfulApplyLogId();
        var error = assertThrows(ServiceException.class, () -> service.getScheduleOrderPage(request()));
        assertTrue(error.getMessage().contains("排产范围已变化"));
    }

    @Test
    void exactSourceGroupIsRequiredAndInternalIdsCannotBeSuppliedByClient() {
        var service = spy(new MesProScheduleOrderServiceImpl());
        doReturn(10L).when(service).getLatestSuccessfulApplyLogId();
        doReturn(List.of(MesProScheduleOrderProcessWipRespVO.builder().routeId(1L).routeVersionId(2L)
                .routeProcessId(3L).processId(4L).scheduleOrderIds(List.of(7L)).build()))
                .when(service).getProcessWipStatistics();
        var req = request();
        req.setSourceScheduleOrderIds(List.of(7L, 8L));
        req.setResolvedSourceScheduleOrderIds(List.of(999L));
        assertThrows(ServiceException.class, () -> service.getScheduleOrderPage(req));
        assertNull(req.getResolvedSourceScheduleOrderIds());
    }

    @Test
    void exactSetResolvesOnlyServerGeneratedIds() {
        var service = spy(new MesProScheduleOrderServiceImpl());
        doReturn(10L).when(service).getLatestSuccessfulApplyLogId();
        doReturn(List.of(MesProScheduleOrderProcessWipRespVO.builder().routeId(1L).routeVersionId(2L)
                .routeProcessId(3L).processId(4L).scheduleOrderIds(List.of(7L)).build()))
                .when(service).getProcessWipStatistics();
        var req = request(); req.setResolvedSourceScheduleOrderIds(List.of(999L));
        ReflectionTestUtils.invokeMethod(service, "validateSourceStatisticsScope", req);
        assertEquals(List.of(7L), req.getResolvedSourceScheduleOrderIds());
    }

    @Test
    void clientInternalIdsWithoutSourceAreDiscarded() {
        var service = new MesProScheduleOrderServiceImpl();
        var req = new MesProScheduleOrderPageReqVO(); req.setResolvedSourceScheduleOrderIds(List.of(999L));
        ReflectionTestUtils.invokeMethod(service, "validateSourceStatisticsScope", req);
        assertNull(req.getResolvedSourceScheduleOrderIds());
    }

    @Test
    void scopeChangingDuringStatisticsFails() {
        var service = spy(new MesProScheduleOrderServiceImpl());
        doReturn(10L, 11L).when(service).getLatestSuccessfulApplyLogId();
        doReturn(List.of(MesProScheduleOrderProcessWipRespVO.builder().routeId(1L).routeVersionId(2L)
                .routeProcessId(3L).processId(4L).scheduleOrderIds(List.of(7L)).build()))
                .when(service).getProcessWipStatistics();
        var error = assertThrows(ServiceException.class, () -> service.getScheduleOrderPage(request()));
        assertTrue(error.getMessage().contains("来源统计订单已变化"));
    }
    @Test
    void sourcePageBypassesDynamicProcessFilterAndKeepsAllSourceIds() {
        var service = spy(new MesProScheduleOrderServiceImpl());
        var mapper = mock(MesProScheduleOrderMapper.class);
        ReflectionTestUtils.setField(service, "scheduleOrderMapper", mapper);
        doReturn(10L).when(service).getLatestSuccessfulApplyLogId();
        doReturn(List.of(MesProScheduleOrderProcessWipRespVO.builder().routeId(1L).routeVersionId(2L)
                .routeProcessId(3L).processId(4L).scheduleOrderIds(List.of(7L, 8L)).build()))
                .when(service).getProcessWipStatistics();
        var req = request(); req.setSourceScheduleOrderIds(List.of(7L, 8L));
        var rows = List.of(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO().setId(7L),
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO().setId(8L));
        when(mapper.selectPageByProductIds(eq(req), any())).thenReturn(new PageResult<>(rows, 2L));
        var result = service.getScheduleOrderPage(req);
        assertEquals(2L, result.getTotal());
        assertEquals(List.of(7L, 8L), req.getResolvedSourceScheduleOrderIds());
        assertTrue(req.getResolvedCurrentProcessFilterIds().isEmpty());
    }

    @Test
    void ordinaryPageRetainsCurrentProcessFilter() {
        var service = new MesProScheduleOrderServiceImpl();
        var mapper = mock(MesProScheduleOrderMapper.class);
        ReflectionTestUtils.setField(service, "scheduleOrderMapper", mapper);
        var req = new MesProScheduleOrderPageReqVO(); req.setCurrentProcessId(4L);
        when(mapper.selectPageByProductIds(eq(req), any())).thenReturn(new PageResult<>(List.of(), 0L));
        service.getScheduleOrderPage(req);
        assertEquals(List.of(4L), req.getResolvedCurrentProcessFilterIds());
        assertNull(req.getResolvedSourceScheduleOrderIds());
    }
    private MesProScheduleOrderPageReqVO request() {
        var req = new MesProScheduleOrderPageReqVO();
        req.setSourceApplyLogId(10L); req.setSourceRouteId(1L); req.setSourceRouteVersionId(2L);
        req.setSourceRouteProcessId(3L); req.setCurrentProcessId(4L); req.setSourceScheduleOrderIds(List.of(7L));
        return req;
    }
}
