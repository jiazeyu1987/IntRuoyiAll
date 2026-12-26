package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** 折算不足一支时，分配行只标记原始物料的归属，不代表可拆分的生产数量。 */
public final class MesProductionOutputSource {
    private MesProductionOutputSource() {}

    public static boolean hasOutputSource(MesProcessPoolReportAllocationDO allocation) {
        if (allocation == null) return false;
        var quantity = allocation.getAllocatedQuantity();
        return quantity != null && (quantity.signum() > 0 || (quantity.signum() == 0
                && MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED.equals(allocation.getAllocationMode())));
    }

    static boolean matches(MesProProcessPoolEventDO event, MesProcessPoolReportAllocationDO allocation) {
        if (event == null || allocation == null || !hasOutputSource(allocation)
                || !Objects.equals(event.getId(), allocation.getEventId())
                || !Objects.equals(event.getWorkOrderId(), allocation.getWorkOrderId())
                || !Objects.equals(event.getRouteProcessId(), allocation.getRouteProcessId())
                || !Objects.equals(event.getProcessId(), allocation.getProcessId())) {
            return false;
        }
        return allocation.getAllocatedQuantity().signum() > 0
                || isMaterialRemainder(event, allocation.getActiveOrderId());
    }

    static boolean isMaterialRemainder(MesProProcessPoolEventDO event, Long activeOrderId) {
        if (event == null || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())
                || event.getReportOutputQuantity() == null || event.getReportOutputQuantity().signum() != 0
                || activeOrderId == null || activeOrderId <= 0 || event.getRawPayload() == null) {
            return false;
        }
        var payload = JsonUtils.parseTree(event.getRawPayload());
        if (payload == null) return false;
        var selected = payload.path("activeOrderId");
        var process = payload.path("activeOrderProcess");
        var processOrder = process.path("activeOrderId");
        var routeProcess = process.path("routeProcessId");
        var processId = process.path("processId");
        var snapshotId = process.path("activeOrderProcessSnapshotId");
        var output = payload.path("outputQuantity");
        var details = payload.path("materialDetails");
        if (!isLong(selected, activeOrderId) || !isLong(processOrder, activeOrderId)
                || !isLong(routeProcess, event.getRouteProcessId()) || !isLong(processId, event.getProcessId())
                || !snapshotId.isIntegralNumber() || !snapshotId.canConvertToLong() || snapshotId.longValue() <= 0
                || !output.isNumber() || output.decimalValue().signum() != 0 || !details.isArray() || details.isEmpty()) {
            return false;
        }
        Set<Long> materialIds = new LinkedHashSet<>();
        boolean produced = false;
        for (var detail : details) {
            var materialId = detail.path("materialId");
            var quantity = detail.path("outputQuantity");
            if (!materialId.isIntegralNumber() || !materialId.canConvertToLong() || materialId.longValue() <= 0
                    || !materialIds.add(materialId.longValue()) || !quantity.isIntegralNumber()
                    || quantity.decimalValue().signum() < 0) {
                return false;
            }
            produced |= quantity.decimalValue().signum() > 0;
        }
        return produced;
    }

    private static boolean isLong(com.fasterxml.jackson.databind.JsonNode node, Long expected) {
        return expected != null && node.isIntegralNumber() && node.canConvertToLong()
                && node.longValue() == expected;
    }
}
