package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import com.alibaba.fastjson.JSON;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_ACTIVE_ORDER_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED;

/** Shared report bytes are evidence for the source and every positive CURRENT consumer. */
@Component
public class MesSharedProductionReportCorrectionGuard {
    @Resource private MesProcessPoolReportAllocationMapper allocations;
    @Resource private MesProcessPoolActiveOrderMapper orders;
    @Resource private MesProcessPoolActiveOrderCompletionReceiptMapper receipts;
    @Resource private MesReportAllocationReleaseStateService releases;
    @Resource private MesProEdhrNonconformanceReviewService freezes;
    @Resource private MesProcessPoolActiveOrderProcessSnapshotMapper snapshots;

    public void assertCorrectionAllowed(MesProProcessPoolEventDO event,
            List<MesProcessPoolProductionReportCorrectionCommand.MaterialDetailCommand> details) {
        var affected = assertEditable(event);
        if (details == null || details.isEmpty()) return;
        // 原报工保留的未选规格零数量行，不能通过更正变成其他规格的产出。
        for (var snapshot : affected) {
            var config = JSON.parseObject(snapshot.getProductionConfigSnapshotJson());
            require(config != null && config.getJSONArray("outputMaterialIds") != null, "报工更正缺少工序产出配置");
            var selected = config.getJSONArray("outputMaterialIds").toJavaList(Long.class);
            MesRouteMaterialGroups.validateSnapshot(config, snapshot);
            if (config.get(MesRouteMaterialGroups.OUTPUT) != null) {
                require(details.size() == selected.size() && selected.stream().allMatch(id ->
                        details.stream().anyMatch(detail -> id.equals(detail.getMaterialId()))), "更正产出必须与订单冻结物料完全一致");
            }
            MesOutputCompletionRule.candidates(config, selected);
            MesOutputCompletionRule.validateReport(config,
                    details.stream().filter(detail -> detail.getOutputQuantity().signum() > 0).count());
            if (MesOutputCompletionRule.ANY.equals(config.getString(MesOutputCompletionRule.MODE))) {
                for (var detail : details) {
                    require(selected.contains(detail.getMaterialId()) || detail.getOutputQuantity().signum() == 0,
                            "非本单规格的产出数量必须为零，请核对报工");
                }
            }
        }
    }

    public List<MesProcessPoolActiveOrderProcessSnapshotDO> assertEditable(MesProProcessPoolEventDO event) {
        Long tenant=TenantContextHolder.getTenantId();
        require(event!=null&&Objects.equals(tenant,event.getTenantId()),"共享报工来源租户不一致");
        var raw=JsonUtils.parseTree(event.getRawPayload());
        var sourceId=raw.get("activeOrderId");
        require(sourceId!=null&&sourceId.isIntegralNumber()&&sourceId.canConvertToLong()&&sourceId.asLong()>0,"共享报工缺少正式来源活跃订单");
        var current=allocations.selectListByEventIdForUpdate(event.getId());
        require(current!=null,"共享报工分配查询失败");
        var ids=new TreeSet<Long>();ids.add(sourceId.asLong());
        var positive=new ArrayList<MesProcessPoolReportAllocationDO>();
        for(var allocation:current) {
            require(allocation!=null&&Objects.equals(tenant,allocation.getTenantId())
                    &&Objects.equals(event.getId(),allocation.getEventId())
                    &&MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT.equals(allocation.getLifecycleStatus())
                    &&allocation.getAllocatedQuantity()!=null&&allocation.getAllocatedQuantity().compareTo(BigDecimal.ZERO)>=0,
                    "共享报工分配来源不一致");
            if(allocation.getAllocatedQuantity().signum()>0) {
                require(allocation.getActiveOrderId()!=null&&allocation.getActiveOrderId()>0,"共享报工目标活跃订单缺失");
                ids.add(allocation.getActiveOrderId());positive.add(allocation);
            }
        }
        var locked=new HashMap<Long,MesProcessPoolActiveOrderDO>();
        for(Long id:ids) {
            var order=orders.selectByIdForUpdate(id);
            require(order!=null&&Objects.equals(tenant,order.getTenantId())&&Objects.equals(id,order.getId()),"共享报工活跃订单身份不一致");
            if (!"ACTIVE".equals(order.getActiveStatus())) {
                throw exception(PRO_PROCESS_POOL_REPORT_ALLOCATION_ACTIVE_ORDER_REQUIRED, id);
            }
            if (!"ACTIVE".equals(order.getBusinessStatus())
                    || receipts.selectByActiveOrderIdForUpdate(id) != null) {
                throw exception(PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED, id);
            }
            freezes.ensureWorkOrderNotFrozen(order.getWorkOrderId(),"共享报工正文更正");locked.put(id,order);
        }
        var source=locked.get(sourceId.asLong());
        require(Objects.equals(event.getWorkOrderId(),source.getWorkOrderId())&&Objects.equals(event.getRouteId(),source.getRouteId()),
                "共享报工来源工单或路线不一致");
        var affected = new ArrayList<MesProcessPoolActiveOrderProcessSnapshotDO>();
        affected.add(requireSnapshot(source, event.getRouteProcessId(), event.getProcessId(), tenant));
        for(var allocation:positive) {
            var target=locked.get(allocation.getActiveOrderId());
            require(Objects.equals(target.getWorkOrderId(),allocation.getWorkOrderId())
                    &&Objects.equals(event.getProcessId(),allocation.getProcessId()),"共享报工目标分配身份不一致");
            affected.add(requireSnapshot(target, allocation.getRouteProcessId(), allocation.getProcessId(), tenant));
        }
        require(releases.findReleaseApplicationLockedActiveOrderIdsForUpdate(ids).isEmpty(),"共享报工已有生产放行申请，不能修改正文");
        return affected;
    }
    private MesProcessPoolActiveOrderProcessSnapshotDO requireSnapshot(MesProcessPoolActiveOrderDO order,
            Long routeProcessId, Long processId, Long tenant) {
        var snapshot = snapshots.selectByActiveOrderAndProcess(order.getId(), routeProcessId, processId);
        require(snapshot != null && order.getRouteVersionId() != null
                && Objects.equals(tenant, snapshot.getTenantId())
                && Objects.equals(order.getId(), snapshot.getActiveOrderId())
                && Objects.equals(order.getWorkOrderId(), snapshot.getWorkOrderId())
                && Objects.equals(order.getRouteId(), snapshot.getRouteId())
                && Objects.equals(order.getRouteVersionId(), snapshot.getRouteVersionId())
                && Objects.equals(routeProcessId, snapshot.getRouteProcessId())
                && Objects.equals(processId, snapshot.getProcessId()), "共享报工冻结工序快照身份不一致");
        return snapshot;
    }
    private static void require(boolean valid,String message){if(!valid)throw new IllegalStateException(message);}
}
