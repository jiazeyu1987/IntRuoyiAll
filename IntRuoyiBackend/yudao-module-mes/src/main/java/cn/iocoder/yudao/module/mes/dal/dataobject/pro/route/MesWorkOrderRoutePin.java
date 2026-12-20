package cn.iocoder.yudao.module.mes.dal.dataobject.pro.route;

import lombok.Data;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 迁移发布时一次性记录，以工单而非产品为键。只保留入池时已冻结的工艺版本。 */
@Data
public class MesWorkOrderRoutePin {
    private Long workOrderId;
    private Long itemId;
    private Long routeId;
    private Long routeVersionId;

    public MesProRouteVersionDO requireVersion(Long productId, MesProRouteVersionDO version) {
        if (!itemId.equals(productId) || version == null || !routeVersionId.equals(version.getId())
                || !routeId.equals(version.getRouteId()) || !("ACTIVE".equals(version.getLifecycleStatus())
                || "SUPERSEDED".equals(version.getLifecycleStatus()))) {
            throw invalidParamException("工单 {} 保留的工艺版本不可用，请核对原工艺", workOrderId);
        }
        return version;
    }
}
