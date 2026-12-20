package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesWorkOrderRoutePin;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesOrderExceptionInspectorTest {
    private final MesProWorkOrderMapper works = mock(MesProWorkOrderMapper.class);
    private final MesProRouteProductMapper products = mock(MesProRouteProductMapper.class);
    private final MesProRouteMapper routes = mock(MesProRouteMapper.class);
    private final MesProRouteVersionMapper versions = mock(MesProRouteVersionMapper.class);
    private final MesProEdhrDeviationMapper deviations = mock(MesProEdhrDeviationMapper.class);
    private final MesOrderExceptionInspector inspector = new MesOrderExceptionInspector(works, products, routes, versions, deviations);

    @Test void changedRouteAndOpenDeviationRemainSeparateFromTheProductionIdentity() {
        var order = orderWithCurrentRoute(70L);
        when(deviations.selectOpenCodesByActiveOrder(1L, 10L)).thenReturn(List.of("PC-TEST"));
        var issues = inspector.inspect(order, inspector.requireProductId(order));
        assertEquals(List.of("ROUTE_CHANGED", "DEVIATION_OPEN"), issues.stream().map(MesOrderException::code).toList());
        assertTrue(issues.get(1).message().contains("PC-TEST"));
        assertEquals(40L, order.getRouteId());
        assertEquals(41L, order.getRouteVersionId());
        verifyNoInteractions(versions);
    }

    @Test void retainedVersionDoesNotRaiseFalseAlarmOrHideDeviations() {
        var order = orderWithCurrentRoute(40L);
        var pin = new MesWorkOrderRoutePin();
        pin.setItemId(50L);
        pin.setWorkOrderId(30L);
        pin.setRouteId(40L);
        pin.setRouteVersionId(41L);
        when(products.selectOrderPin(30L)).thenReturn(pin);
        when(versions.selectById(41L)).thenReturn(MesProRouteVersionDO.builder().id(41L).routeId(40L)
                .lifecycleStatus("SUPERSEDED").build());
        when(deviations.selectOpenCodesByActiveOrder(1L, 10L)).thenReturn(List.of("PC-TEST"));
        assertEquals(List.of("DEVIATION_OPEN"), inspector.inspect(order, inspector.requireProductId(order)).stream().map(MesOrderException::code).toList());
        verify(versions, never()).selectActiveByRouteId(anyLong());
        verify(products, never()).selectListByItemId(anyLong());
        pin.setRouteVersionId(42L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> inspector.inspect(order, inspector.requireProductId(order)));
    }

    @Test void mismatchedWorkOrderIsNotAProcessWarning() {
        var order = orderWithCurrentRoute(40L);
        order.setTenantId(2L);
        assertThrows(IllegalStateException.class, () -> inspector.inspect(order, inspector.requireProductId(order)));
        verifyNoInteractions(deviations);
    }

    @Test void noExtraWarningsUntilVersionChanges() {
        var order = orderWithCurrentRoute(40L);
        when(versions.selectActiveByRouteId(40L)).thenReturn(MesProRouteVersionDO.builder().id(41L).build(),
                MesProRouteVersionDO.builder().id(42L).build());
        assertTrue(inspector.inspect(order, inspector.requireProductId(order)).isEmpty());
        assertEquals("ROUTE_VERSION_CHANGED", inspector.inspect(order, inspector.requireProductId(order)).get(0).code());
    }

    @Test void missingOrMalformedEvidenceCannotAuthorizeEmptyPickList() {
        assertFalse(MesOrderException.hasMissingPickList("{}"));
        assertThrows(IllegalArgumentException.class, () -> MesOrderException.hasMissingPickList("{\"orderExceptions\":{}}"));
        assertThrows(IllegalArgumentException.class, () -> MesOrderException.hasMissingPickList(
                "{\"orderExceptions\":[{\"code\":\"PICK_LIST_MISSING\"}]}"));
    }

    private MesProcessPoolActiveOrderDO orderWithCurrentRoute(Long current) {
        var order = MesProcessPoolActiveOrderDO.builder().id(10L).workOrderId(30L).routeId(40L).routeVersionId(41L).build();
        order.setTenantId(1L);
        var work = MesProWorkOrderDO.builder().id(30L).productId(50L).build();
        work.setTenantId(1L);
        when(works.selectById(30L)).thenReturn(work);
        when(products.selectListByItemId(50L)).thenReturn(List.of(MesProRouteProductDO.builder().routeId(current).build()));
        when(routes.selectList(org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.toolkit.support.SFunction<MesProRouteDO, ?>>any(),
                eq(List.of(current)))).thenReturn(List.of(MesProRouteDO.builder().id(current).status(0).build()));
        return order;
    }
}
