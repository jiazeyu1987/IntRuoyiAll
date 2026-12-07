package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Shared explicit upstream void branch. A void document takes priority over its completion status. */
@Service
@RequiredArgsConstructor
public class MesUpstreamWorkOrderStatusApplication {
    private final MesProWorkOrderService orders;

    public boolean applyExplicitVoid(Long workOrderId, String documentStatus, String productionStatus) {
        if (!"Z".equals(documentStatus)) return false;
        orders.cancelWorkOrderFromErp(workOrderId);
        return true;
    }
}
