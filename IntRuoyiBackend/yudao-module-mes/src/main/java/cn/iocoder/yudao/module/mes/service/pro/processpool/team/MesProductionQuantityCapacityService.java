package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import com.alibaba.fastjson.JSON;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class MesProductionQuantityCapacityService {
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshots;
    private final MesProcessPoolReportAllocationMapper allocations;
    private final MesProProcessPoolEventMapper events;

    public record Capacity(MesProcessPoolActiveOrderDO order, BigDecimal previous,
                           BigDecimal requested, BigDecimal projected, BigDecimal upper) {
        public boolean exceeded() { return projected.compareTo(upper) > 0; }
    }

    /** Called inside the submit transaction, under the common GxP ledger lock. */
    public Capacity evaluate(MesProFrontlineFeedbackSubmitReqVO request) {
        var context = request.getProcessPoolContext();
        var order = orders.selectByIdForUpdate(context.getActiveOrderId());
        if (order == null || !"ACTIVE".equals(order.getActiveStatus())
                || !Objects.equals(order.getWorkOrderId(), context.getWorkOrderId())) {
            throw new IllegalStateException("提交目标不是当前可生产的活跃订单");
        }
        var snapshot = snapshots.selectByActiveOrderAndProcess(order.getId(), context.getRouteProcessId(),
                context.getProcessId());
        var range = MesProductionQuantityRange.of(snapshot);
        var rows = allocations.selectListByActiveOrderIdsAndProcessForUpdate(List.of(order.getId()),
                context.getProcessId()).stream()
                .filter(row -> Objects.equals(row.getRouteProcessId(), context.getRouteProcessId())).toList();
        var eventIds = rows.stream().map(row -> row.getEventId()).distinct().toList();
        var sourceEvents = eventIds.isEmpty() ? List.<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO>of()
                : events.selectProductionSubmitsByIdsForUpdate(eventIds);
        BigDecimal requested = request.getFeedbackPayload().getOutputQuantity();
        var config = JSON.parseObject(snapshot.getProductionConfigSnapshotJson());
        if (MesOutputCompletionRule.REPORT_ANY.equals(config.getString(MesOutputCompletionRule.MODE))) {
            var positive = request.getMaterialDetails().stream().filter(detail -> detail.getOutputQuantity().signum() > 0).toList();
            MesOutputCompletionRule.validateReport(config, positive.size());
            var selected = positive.get(0);
            var projection = MesOutputMaterialProgressCalculator.projectSingleOutput(order, snapshot, sourceEvents,
                    rows, selected.getMaterialId(), selected.getOutputQuantity());
            return new Capacity(order, projection.previous(), requested, projection.projected(), range.upper());
        }
        BigDecimal previous = MesOutputMaterialProgressCalculator.calculateMaximumProcessQuantity(
                order, snapshot, sourceEvents, rows);
        BigDecimal projected = previous.add(requested);
        return new Capacity(order, previous, requested, projected, range.upper());
    }
}
