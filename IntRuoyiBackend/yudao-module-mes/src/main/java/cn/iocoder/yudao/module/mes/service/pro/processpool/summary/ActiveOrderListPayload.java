package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineActiveOrderCandidate;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRow;

/** Production uses the ERP snapshot; PQC uses the work order quantity and its own block reasons. */
public final class ActiveOrderListPayload {
    private ActiveOrderListPayload() {}

    public static boolean productionVisible(MesTeamLeaderActiveOrderRow row) {
        return "ACTIVE".equals(row.getBusinessStatus());
    }

    public static MesFrontlineActiveOrderRespVO pqc(MesFrontlineActiveOrderCandidate candidate) {
        MesFrontlineActiveOrderRespVO respVO = new MesFrontlineActiveOrderRespVO();
        respVO.setReadBlocked(candidate.readBlocked());
        respVO.setReadBlockReason(candidate.readBlockReason());
        respVO.setActiveOrderId(candidate.activeOrderId());
        respVO.setWorkOrderId(candidate.workOrderId());
        respVO.setWorkOrderCode(candidate.workOrderCode());
        respVO.setWorkOrderName(candidate.workOrderName());
        respVO.setProductId(candidate.productId());
        respVO.setProductCode(candidate.productCode());
        respVO.setProductName(candidate.productName());
        respVO.setBatchCode(candidate.batchCode());
        respVO.setQuantity(candidate.quantity());
        respVO.setInspectionProgressPercent(candidate.inspectionProgressPercent());
        respVO.setRouteId(candidate.routeId());
        respVO.setRouteVersionId(candidate.routeVersionId());
        respVO.setRouteCode(candidate.routeCode());
        respVO.setRouteName(candidate.routeName());
        respVO.setLatestSubmitTime(candidate.latestSubmitTime());
        return respVO;
    }

    public static MesFrontlineActiveOrderRespVO production(
            MesTeamLeaderActiveOrderRow activeOrder) {
        return new MesFrontlineActiveOrderRespVO()
                .setReadBlocked(activeOrder.getReadBlocked())
                .setReadBlockReason(activeOrder.getReadBlockReason())
                .setActiveOrderId(activeOrder.getId())
                .setWorkOrderId(activeOrder.getWorkOrderId())
                .setWorkOrderCode(activeOrder.getWorkOrderCode())
                .setProductId(activeOrder.getProductId())
                .setProductCode(activeOrder.getProductCode())
                .setProductName(activeOrder.getProductName())
                .setBatchCode(activeOrder.getBatchCode())
                .setProductionProgressPercent(activeOrder.getProductionProgressPercent())
                .setQuantity(activeOrder.getErpFixedQuantitySnapshot())
                .setRouteId(activeOrder.getRouteId())
                .setRouteVersionId(activeOrder.getRouteVersionId())
                .setRouteVersionNo(activeOrder.getRouteVersionNo())
                .setRouteName(activeOrder.getRouteName())
                .setLatestSubmitTime(activeOrder.getJoinedAt());
    }
}
