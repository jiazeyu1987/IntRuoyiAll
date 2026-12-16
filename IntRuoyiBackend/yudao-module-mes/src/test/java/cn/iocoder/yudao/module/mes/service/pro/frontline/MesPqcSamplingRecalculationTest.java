package cn.iocoder.yudao.module.mes.service.pro.frontline;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.Test;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import java.util.Map;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import java.util.List;
@ExtendWith(MockitoExtension.class)
class MesPqcSamplingRecalculationTest {
 @Mock private MesQaInspectionRegulationItemMapper regulationItemMapper;
 @Mock private MesQaInspectionRegulationMapper regulationMapper;
 @Mock private MesQaInspectionRegulationVersionMapper regulationVersionMapper;
 @Mock private MesQaInspectionRegulationProcessMapper regulationProcessMapper;
 @InjectMocks private MesPqcSamplingRecalculation recalculation;

 @Test void returnedPatrolRecalculatesIndependentItemPlansAcrossLotBoundaryWithoutChangingHistory() {
  var old = MesQcSamplingPlan.calculate(new BigDecimal("1200"), "I", new BigDecimal("0.4"));
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL")
   .inspectionItemPlanJson("{\"A\":32}").inspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of("A", old)))
   .plannedInspectionQuantity(32).build();
  var result = recalculation.calculate(task, 1201);
  assertEquals(32, result.get("A").inspectionQuantity());
  assertEquals(1201L, result.get("A").totalQuantity());
  assertEquals(32, task.getPlannedInspectionQuantity());
  assertEquals(1200L, old.totalQuantity());
  assertThrows(RuntimeException.class, () -> recalculation.calculate(task, 0));
 }

 @Test void invalidFrozenAqlFallsBackToTheCurrentCorrespondingInspectionRegulation() {
  var invalid = new MesQcSamplingPlan.Evidence("GB/T 2828.1-2012", 1200L, "I", new BigDecimal("9.9"),
    "K", 50, "K", 50, "NONE", 50, false);
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL").qaRegulationId(8801L)
    .regulationVersionId(9902L)
    .qaProcessId(7001L).inspectionItemPlanJson("{\"A\":50}")
    .inspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of("A", invalid))).plannedInspectionQuantity(50).build();
  var regulation = MesQaInspectionRegulationDO.builder().id(8801L).currentVersionId(9903L).build();
  var currentVersion = MesQaInspectionRegulationVersionDO.builder().id(9903L).regulationId(8801L)
    .lifecycleStatus("PUBLISHED").build();
  var frozenProcess = MesQaInspectionRegulationProcessDO.builder().id(7001L).regulationVersionId(9902L)
    .processCode("WASH").build();
  var currentProcess = MesQaInspectionRegulationProcessDO.builder().id(7002L).regulationVersionId(9903L)
    .processCode("WASH").build();
  var regulationItem = MesQaInspectionRegulationItemDO.builder().regulationVersionId(9903L).qaProcessId(7002L)
    .inspectionType("PATROL").itemCode("A").inspectionLevel("I").aql(new BigDecimal("0.4")).build();
  when(regulationMapper.selectById(8801L)).thenReturn(regulation);
  when(regulationVersionMapper.selectById(9903L)).thenReturn(currentVersion);
  when(regulationProcessMapper.selectById(7001L)).thenReturn(frozenProcess);
  when(regulationProcessMapper.selectListByVersionId(9903L)).thenReturn(List.of(currentProcess));
  when(regulationItemMapper.selectListByVersionId(9903L)).thenReturn(List.of(regulationItem));

  assertTrue(recalculation.requiresCurrentStandardFallback(task));
  var evidence = recalculation.calculate(task, 1200);
  assertEquals(new BigDecimal("0.4"), evidence.get("A").aql());
  assertEquals(MesQcSamplingPlan.calculate(new BigDecimal("1200"), "I", new BigDecimal("0.4")), evidence.get("A"));
  org.mockito.Mockito.verify(regulationItemMapper).selectListByVersionId(9903L);
 }
}
