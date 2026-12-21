package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Compare only. Never upgrade the route, resolve the deviation or modify a work order here. */
@Service
@RequiredArgsConstructor
public class MesOrderExceptionInspector {
    private final MesProWorkOrderMapper workOrders;
    private final MesProRouteProductMapper products;
    private final MesProRouteMapper routes;
    private final MesProRouteVersionMapper versions;
    private final MesProEdhrDeviationMapper deviations;

    Long requireProductId(MesProcessPoolActiveOrderDO order) {
        if (order == null || order.getId() == null || order.getWorkOrderId() == null || order.getTenantId() == null) {
            throw new IllegalStateException("无法核对活跃订单或工单归属");
        }
        var workOrder = workOrders.selectById(order.getWorkOrderId());
        if (workOrder == null || workOrder.getProductId() == null || order.getRouteId() == null
                || order.getRouteVersionId() == null || !order.getWorkOrderId().equals(workOrder.getId())
                || !order.getTenantId().equals(workOrder.getTenantId())) {
            throw new IllegalStateException("无法核对订单所属产品或冻结工艺");
        }
        return workOrder.getProductId();
    }

    List<MesOrderException> inspect(MesProcessPoolActiveOrderDO order, Long productId) {
        List<MesOrderException> issues = new ArrayList<>();
        var pin = products.selectOrderPin(order.getWorkOrderId());
        var routeIds = pin != null ? List.of(pin.getRouteId()) : products.selectListByItemId(productId).stream()
                .map(MesProRouteProductDO::getRouteId).filter(Objects::nonNull).distinct().toList();
        var enabledIds = routeIds.isEmpty() ? List.<Long>of() : routes.selectList(MesProRouteDO::getId, routeIds)
                .stream().filter(route -> CommonStatusEnum.isEnable(route.getStatus()))
                .map(MesProRouteDO::getId).sorted().toList();
        if (!enabledIds.contains(order.getRouteId())) {
            issues.add(new MesOrderException("ROUTE_CHANGED", "生产时路线ID " + order.getRouteId()
                    + "、版本ID " + order.getRouteVersionId() + "；产品当前启用路线ID："
                    + (enabledIds.isEmpty() ? "无" : enabledIds) + "。保留原生产记录，请复核工艺差异。"));
        } else {
            var current = pin == null ? versions.selectActiveByRouteId(order.getRouteId())
                    : pin.requireVersion(productId, versions.selectById(pin.getRouteVersionId()));
            if (current == null || !order.getRouteVersionId().equals(current.getId())) {
                issues.add(new MesOrderException("ROUTE_VERSION_CHANGED", "生产时路线版本ID " + order.getRouteVersionId()
                        + "；当前启用版本ID：" + (current == null ? "无" : current.getId()) + "。请复核版本差异。"));
            }
        }
        for (String code : deviations.selectOpenCodesByActiveOrder(order.getTenantId(), order.getId())) {
            issues.add(new MesOrderException("DEVIATION_OPEN", "偏差 " + code + " 尚未关闭，请在上市放行前核实处置结果。"));
        }
        return issues;
    }
}
