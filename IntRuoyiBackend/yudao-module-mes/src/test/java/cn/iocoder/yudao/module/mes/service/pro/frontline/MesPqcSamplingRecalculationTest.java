package cn.iocoder.yudao.module.mes.service.pro.frontline;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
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

 @Test void legacyEvidenceIsReconstructedFromTheTaskFrozenVersionWhenCurrentVersionRenumbersItems() {
  var legacy = new MesQcSamplingPlan.Evidence("GB/T 2828.1-2012 / ISO 2859-1:1999", 1200L, "I", null,
    "G", 32, null, null, null, 32, false);
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL").qaRegulationId(8801L)
    .regulationVersionId(9902L)
    .qaProcessId(7001L).inspectionItemPlanJson("{\"A\":32}")
    .inspectionSamplingPlanJson(legacyJson("A", legacy)).plannedInspectionQuantity(32).build();
  var frozenVersion = MesQaInspectionRegulationVersionDO.builder().id(9902L).regulationId(8801L)
    .lifecycleStatus("RETIRED").build();
  var frozenProcess = MesQaInspectionRegulationProcessDO.builder().id(7001L).regulationVersionId(9902L)
    .processCode("WASH").build();
  var frozenItem = MesQaInspectionRegulationItemDO.builder().regulationVersionId(9902L).qaProcessId(7001L)
    .inspectionType("PATROL").itemCode("A").inspectionLevel("I").aql(new BigDecimal("0.4")).build();
  when(regulationVersionMapper.selectById(9902L)).thenReturn(frozenVersion);
  when(regulationProcessMapper.selectById(7001L)).thenReturn(frozenProcess);
  when(regulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(frozenItem));

  assertTrue(recalculation.usesTableOnePatrolPlan(task));
  var evidence = recalculation.calculate(task, 1200);
  assertEquals(new BigDecimal("0.4"), evidence.get("A").aql());
  assertEquals(32, evidence.get("A").inspectionQuantity());
  assertEquals(9902L, frozenItem.getRegulationVersionId());
  org.mockito.Mockito.verify(regulationItemMapper).selectListByVersionId(9902L);
  var adjusted = recalculation.calculate(task, 5000);
  assertEquals(125, adjusted.get("A").inspectionQuantity());
  assertEquals(32, task.getPlannedInspectionQuantity());
 }

 @Test void legacyEvidenceWithWrongNominalQuantityIsRejectedBeforeReadingRegulation() {
  var legacy = new MesQcSamplingPlan.Evidence("GB/T 2828.1-2012 / ISO 2859-1:1999", 1200L, "I", null,
    "G", 32, null, null, null, 80, false);
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL").qaRegulationId(8801L)
    .regulationVersionId(9902L).qaProcessId(7001L).inspectionItemPlanJson("{\"A\":80}")
    .inspectionSamplingPlanJson(legacyJson("A", legacy)).plannedInspectionQuantity(80).build();
  assertThrows(IllegalStateException.class, () -> recalculation.calculate(task, 1200));
  org.mockito.Mockito.verifyNoInteractions(regulationVersionMapper, regulationProcessMapper, regulationItemMapper);
 }

 @Test void legacyEvidenceThatDisagreesWithFrozenInspectionLevelRemainsBlocked() {
  var legacy = new MesQcSamplingPlan.Evidence("GB/T 2828.1-2012 / ISO 2859-1:1999", 1200L, "I", null,
    "G", 32, null, null, null, 32, false);
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL").qaRegulationId(8801L)
    .regulationVersionId(9902L).qaProcessId(7001L).inspectionItemPlanJson("{\"A\":32}")
    .inspectionSamplingPlanJson(legacyJson("A", legacy)).plannedInspectionQuantity(32).build();
  var frozenVersion = MesQaInspectionRegulationVersionDO.builder().id(9902L).regulationId(8801L).lifecycleStatus("RETIRED").build();
  var frozenProcess = MesQaInspectionRegulationProcessDO.builder().id(7001L).regulationVersionId(9902L).build();
  var frozenItem = MesQaInspectionRegulationItemDO.builder().regulationVersionId(9902L).qaProcessId(7001L)
    .inspectionType("PATROL").itemCode("A").inspectionLevel("II").aql(new BigDecimal("0.4")).build();
  when(regulationVersionMapper.selectById(9902L)).thenReturn(frozenVersion);
  when(regulationProcessMapper.selectById(7001L)).thenReturn(frozenProcess);
  when(regulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(frozenItem));
  var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
    () -> recalculation.calculate(task, 1200));
  assertTrue(error.getMessage().contains("itemCode=A"));
 }

 @Test void emptyOrPartialEvidenceDoesNotEnterLegacyRecovery() {
  var empty = MesPqcInspectionTaskDO.builder().inspectionType("PATROL")
    .inspectionItemPlanJson("{\"A\":50}").inspectionSamplingPlanJson("{}").build();
  var partial = MesPqcInspectionTaskDO.builder().inspectionType("PATROL")
    .inspectionItemPlanJson("{\"A\":50,\"B\":20}")
    .inspectionSamplingPlanJson("{\"A\":{\"standard\":\"GB/T 2828.1-2012 / ISO 2859-1:1999\",\"totalQuantity\":1200,\"inspectionLevel\":\"I\",\"sampleCode\":\"G\",\"nominalSampleSize\":32,\"inspectionQuantity\":32,\"fullInspection\":false}}").build();
  assertFalse(recalculation.usesTableOnePatrolPlan(empty));
  assertFalse(recalculation.usesTableOnePatrolPlan(partial));
  assertThrows(RuntimeException.class, () -> recalculation.calculate(empty, 1200));
  assertThrows(RuntimeException.class, () -> recalculation.calculate(partial, 1200));
 }

 @Test void modernEvidenceWithInvalidAqlIsRejectedWithoutLegacyRecovery() {
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL").inspectionItemPlanJson("{\"A\":32}")
    .inspectionSamplingPlanJson("{\"A\":{\"standard\":\"GB/T 2828.1-2012 / ISO 2859-1:1999\",\"totalQuantity\":1200,\"inspectionLevel\":\"I\",\"aql\":9.9,\"sampleCode\":\"G\",\"nominalSampleSize\":32,\"inspectionQuantity\":32,\"fullInspection\":false}}").build();
  assertFalse(recalculation.usesTableOnePatrolPlan(task));
  assertThrows(RuntimeException.class, () -> recalculation.calculate(task, 1200));
 }

 @Test void historicalFirstInspectionKeepsItsRecordedLotAndTableOneQuantity() {
  var legacy = new MesQcSamplingPlan.Evidence("GB/T 2828.1-2012 / ISO 2859-1:1999", 826L, "S3", null,
    "E", 13, null, null, null, 13, false);
  String original = legacyJson("A", legacy);
  var task = MesPqcInspectionTaskDO.builder().inspectionType("FIRST").inspectionItemPlanJson("{\"A\":13}")
    .inspectionSamplingPlanJson(original).plannedInspectionQuantity(13).build();
  recalculation.validateHistoricalSamplingEvidence(task);
  assertEquals(original, task.getInspectionSamplingPlanJson());
  task.setInspectionSamplingPlanJson(original.replace("false", "null"));
  assertThrows(IllegalArgumentException.class, () -> recalculation.validateHistoricalSamplingEvidence(task));
 }

 @Test void mixedTableOneLotsAreRejectedEvenIfBothLotsGiveTheSameSampleSize() {
  var legacy = new MesQcSamplingPlan.Evidence("GB/T 2828.1-2012 / ISO 2859-1:1999", 826L, "S3", null,
    "E", 13, null, null, null, 13, false);
  String original = legacyJson("A", legacy);
  var task = MesPqcInspectionTaskDO.builder().inspectionType("PATROL").inspectionItemPlanJson("{\"A\":13,\"B\":13}")
    .inspectionSamplingPlanJson(original.substring(0, original.length()-1) + "," +
      legacyJson("B", legacy).substring(1).replace("826", "827")).plannedInspectionQuantity(13).build();
  assertThrows(IllegalStateException.class, () -> recalculation.validateHistoricalSamplingEvidence(task));
 }

 private static String legacyJson(String itemCode, MesQcSamplingPlan.Evidence evidence) {
  return "{\"" + itemCode + "\":{\"standard\":\"" + evidence.standard()
    + "\",\"totalQuantity\":" + evidence.totalQuantity() + ",\"inspectionLevel\":\""
    + evidence.inspectionLevel() + "\",\"sampleCode\":\"" + evidence.sampleCode()
    + "\",\"nominalSampleSize\":" + evidence.nominalSampleSize()
    + ",\"inspectionQuantity\":" + evidence.inspectionQuantity()
    + ",\"fullInspection\":" + evidence.fullInspection() + "}}";
 }
}
