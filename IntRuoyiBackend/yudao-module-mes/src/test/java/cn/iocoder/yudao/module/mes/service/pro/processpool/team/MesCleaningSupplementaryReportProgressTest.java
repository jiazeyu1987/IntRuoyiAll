package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MesCleaningSupplementaryReportProgressTest {
    private static final BigDecimal TARGET = BigDecimal.valueOf(1015);
    private static final long CLEANING_NODE = 71L;
    private static final long OTHER_NODE = 72L;

    @Test
    void twoThenFourOutputsCountOnceOnlyWhenBothReportsBelongToTheCleaningNode() {
        var order = MesProcessPoolActiveOrderDO.builder().id(81L).workOrderId(41L).routeId(21L).build();
        var snapshot = MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .activeOrderId(81L).workOrderId(41L).routeId(21L).routeProcessId(CLEANING_NODE).processId(31L)
                .plannedQuantitySnapshot(TARGET)
                .productionConfigSnapshotJson("""
                    {"outputMaterialIds":[1,2,3,4,5,6],"outputMaterialQuantityFactors":{"1":1,"2":1,"3":1,"4":1,"5":1,"6":1}}
                    """).build();
        var events = List.of(
                report(1L, List.of(1, 2), Map.of(2, 2)),
                report(2L, List.of(3, 4, 5, 6), Map.of(6, 1)));
        var original = allocation(1L, CLEANING_NODE);

        assertEquals(0, MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                order, snapshot, events, List.of(original)).signum(), "只完成两种物料时工序进度为零");
        assertEquals(0, MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                order, snapshot, events, List.of(original, allocation(2L, OTHER_NODE))).signum(),
                "同一工序主档下其他路线节点的分配不能补齐清洗进度");
        var completed = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                order, snapshot, events, List.of(original, allocation(2L, CLEANING_NODE)));
        assertEquals(TARGET, completed.stripTrailingZeros(), "补齐六种物料后仅计 1015 件");
    }

    private MesProProcessPoolEventDO report(long id, List<Integer> completedIds, Map<Integer, Integer> losses) {
        var materials = IntStream.rangeClosed(1, 6).mapToObj(i -> Map.of(
                "materialId", i,
                "outputQuantity", completedIds.contains(i) ? TARGET : BigDecimal.ZERO,
                "lossQuantity", losses.getOrDefault(i, 0))).toList();
        return MesProProcessPoolEventDO.builder().id(id).workOrderId(41L).routeId(21L)
                .routeProcessId(CLEANING_NODE).processId(31L)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT).reportOutputQuantity(TARGET)
                .rawPayload(JSON.toJSONString(Map.of("outputQuantity", TARGET, "materialDetails", materials))).build();
    }

    private MesProcessPoolReportAllocationDO allocation(long eventId, long nodeId) {
        return MesProcessPoolReportAllocationDO.builder().id(eventId + 10).eventId(eventId).activeOrderId(81L)
                .workOrderId(41L).routeProcessId(nodeId).processId(31L).allocatedQuantity(TARGET).build();
    }
}
