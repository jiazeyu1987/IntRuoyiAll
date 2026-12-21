package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;

import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_EXECUTION_STATE_BLOCKED;

/** 现场执行以活跃订单为准；ERP 同步的工单完成标记不代表现场完工。 */
public final class MesFrontlineExecutionStateGuard {
    private MesFrontlineExecutionStateGuard() {
    }

    static void requireOpenActiveOrder(MesProcessPoolActiveOrderDO order) {
        String reason = activeOrderBlockReason(order);
        if (reason != null) reject(reason);
    }

    public static boolean isOpenActiveOrder(MesProcessPoolActiveOrderDO order) {
        return activeOrderBlockReason(order) == null;
    }

    private static String activeOrderBlockReason(MesProcessPoolActiveOrderDO order) {
        if (order == null || !"ACTIVE".equals(order.getActiveStatus())) {
            return "订单已移出或关闭，请刷新订单列表";
        }
        if (order.getReleaseDecisionId() != null || order.getReleasedAt() != null) {
            return "订单已放行，不能继续报工或检验";
        }
        if (!"ACTIVE".equals(order.getBusinessStatus())) {
            return "订单已完工或已进入后续流程，不能继续报工或检验";
        }
        return null;
    }

    static void requireExecutableWorkOrder(MesProWorkOrderDO order, Long tenantId) {
        String reason = workOrderBlockReason(order, tenantId);
        if (reason != null) reject(reason);
    }

    public static boolean isExecutableWorkOrder(MesProWorkOrderDO order, Long tenantId) {
        return workOrderBlockReason(order, tenantId) == null;
    }

    private static String workOrderBlockReason(MesProWorkOrderDO order, Long tenantId) {
        if (order == null || !Objects.equals(tenantId, order.getTenantId())) {
            return "生产工单不存在或不属于当前订单租户";
        }
        if (Boolean.TRUE.equals(order.getTemporaryFrozen())) {
            return "生产工单已冻结或作废";
        }
        if (order.getReleaseDecisionId() != null || order.getReleasedAt() != null) {
            return "生产工单已上市放行";
        }
        // FINISHED 同时被 ERP 同步使用。现场完工由活跃订单的 COMPLETED 状态控制。
        if (!MesProWorkOrderStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())
                && !MesProWorkOrderStatusEnum.FINISHED.getStatus().equals(order.getStatus())) {
            return MesProWorkOrderStatusEnum.CANCELED.getStatus().equals(order.getStatus())
                    ? "生产工单已取消" : "生产工单尚未确认或状态无效";
        }
        return null;
    }

    private static void reject(String reason) {
        throw exception(PRO_FRONTLINE_EXECUTION_STATE_BLOCKED, reason);
    }
}
