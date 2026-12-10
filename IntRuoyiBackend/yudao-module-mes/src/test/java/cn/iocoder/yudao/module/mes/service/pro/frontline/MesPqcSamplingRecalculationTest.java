package cn.iocoder.yudao.module.mes.service.pro.frontline;
import org.junit.jupiter.api.Test;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import java.util.Map;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
class MesPqcSamplingRecalculationTest {
 @Test void returnedPatrolRecalculatesIndependentItemPlansAcrossLotBoundaryWithoutChangingHistory() {
  var old = MesQcSamplingPlan.calculate(new BigDecimal("1200"), "I");
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL")
   .inspectionItemPlanJson("{\"A\":32}").inspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of("A", old)))
   .plannedInspectionQuantity(32).build();
  var result = new MesPqcSamplingRecalculation().calculate(task, 1201);
  assertEquals(50, result.get("A").inspectionQuantity());
  assertEquals(1201L, result.get("A").totalQuantity());
  assertEquals(32, task.getPlannedInspectionQuantity());
  assertEquals(1200L, old.totalQuantity());
  assertThrows(RuntimeException.class, () -> new MesPqcSamplingRecalculation().calculate(task, 0));
 }
}
