package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesFrontlinePqcTotalSamplingTest {
    @Mock MesPqcInspectionTaskMapper tasks;
    @Mock MesQaInspectionRegulationItemMapper items;
    @InjectMocks MesFrontlinePqcContextServiceImpl service;

    private MesPqcInspectionTaskDO task(String type) {
        var task = MesPqcInspectionTaskDO.builder().id(17L).qaProcessId(21L).regulationVersionId(31L)
                .inspectionType(type).taskStatus("PENDING").plannedInspectionQuantity(13)
                .inspectionSamplingPlanJson("{}")
                .inspectionItemPlanJson("{\"appearance\":13,\"pressure\":5}").build();
        return task;
    }

    private MesQaInspectionRegulationItemDO item(String code, String type, String level) {
        return MesQaInspectionRegulationItemDO.builder().regulationVersionId(31L).qaProcessId(21L)
                .itemCode(code).inspectionType(type).inspectionLevel(level).build();
    }

    @Test void firstAndFinalUseTheirBoundPublishedVersionAndIndependentItemLevels() {
        for (var type : List.of("FIRST", "FINAL")) {
            when(tasks.selectById(17L)).thenReturn(task(type));
            when(items.selectListByVersionId(31L)).thenReturn(List.of(
                    item("appearance", type, null), item("pressure", type, null),
                    item("appearance", "PATROL", "I"), item("pressure", "PATROL", "S3"),
                    item("appearance", "PATROL", "III").setQaProcessId(99L),
                    item("other-type", "PATROL", "III")));
            var evidence = service.previewInspectionSampling(17L, 130);
            assertEquals(8, evidence.get("appearance").inspectionQuantity());
            assertEquals(5, evidence.get("pressure").inspectionQuantity());
            assertEquals(2, evidence.size());
            assertEquals(8, service.previewInspectionSampling(17L, 150).get("appearance").inspectionQuantity());
            assertEquals(13, service.previewInspectionSampling(17L, 151).get("appearance").inspectionQuantity());
            assertEquals(1, service.previewInspectionSampling(17L, 1).get("appearance").inspectionQuantity());
            assertEquals(125, service.previewInspectionSampling(17L, 10030).get("appearance").inspectionQuantity());
        }
    }

    @Test void patrolStillUsesFrozenEvidenceWithoutReadingAnotherQaVersion() {
        var task = task("PATROL");
        when(tasks.selectById(17L)).thenReturn(task);
        task.setInspectionItemPlanJson("{\"appearance\":13,\"pressure\":8}");
        task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of(
                "appearance", MesQcSamplingPlan.calculate(BigDecimal.valueOf(230), "I"),
                "pressure", MesQcSamplingPlan.calculate(BigDecimal.valueOf(230), "S3"))));
        assertEquals(8, service.previewInspectionSampling(17L, 130).get("appearance").inspectionQuantity());
        verifyNoInteractions(items);
    }

    @Test void missingItemOrLevelFailsInsteadOfReturningEmptySuccess() {
        when(tasks.selectById(17L)).thenReturn(task("FIRST"));
        when(items.selectListByVersionId(31L)).thenReturn(List.of(
                item("appearance", "FIRST", null), item("appearance", "PATROL", "I")));
        assertThrows(RuntimeException.class, () -> service.previewInspectionSampling(17L, 130));
        when(items.selectListByVersionId(31L)).thenReturn(List.of(
                item("appearance", "FIRST", null), item("pressure", "FIRST", null),
                item("appearance", "PATROL", "I"), item("pressure", "PATROL", null)));
        assertThrows(IllegalArgumentException.class, () -> service.previewInspectionSampling(17L, 130));
    }

    @Test void firstAndFinalFrozenResultsCanBeReadAndValidatedForFormalEvidence() {
        for (var type : List.of("FIRST", "FINAL")) {
            var task = task(type);
            assertTrue(MesPqcInspectionItemPlan.requireSampling(task).isEmpty());
            assertEquals(Map.of("appearance", 13, "pressure", 5), MesPqcInspectionItemPlan.require(task));
            var evidence = Map.of("appearance", MesQcSamplingPlan.calculate(BigDecimal.valueOf(130), "I"),
                    "pressure", MesQcSamplingPlan.calculate(BigDecimal.valueOf(130), "S3"));
            task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(evidence));
            task.setInspectionItemPlanJson("{\"appearance\":8,\"pressure\":5}");
            task.setPlannedInspectionQuantity(8);
            assertEquals(evidence, MesPqcInspectionItemPlan.requireSampling(task));
            assertEquals(Map.of("appearance", 8, "pressure", 5), MesPqcInspectionItemPlan.require(task));
            task.setInspectionItemPlanJson("{\"appearance\":13,\"pressure\":5}");
            assertThrows(IllegalStateException.class, () -> MesPqcInspectionItemPlan.requireSampling(task));
        }
    }

    @Test void fixedOnlyItemsKeepTheirApprovedQuantityAlongsideSampledItems() {
        var task = task("FIRST");
        when(tasks.selectById(17L)).thenReturn(task);
        when(items.selectListByVersionId(31L)).thenReturn(List.of(
                item("appearance", "FIRST", null), item("pressure", "FIRST", null),
                item("appearance", "PATROL", "I")));
        var evidence = service.previewInspectionSampling(17L, 10030);
        assertEquals(125, evidence.get("appearance").inspectionQuantity());
        assertFalse(evidence.containsKey("pressure"));
        task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(evidence));
        task.setInspectionItemPlanJson("{\"appearance\":125,\"pressure\":5}");
        task.setPlannedInspectionQuantity(125);
        assertEquals(Map.of("appearance", 125, "pressure", 5), MesPqcInspectionItemPlan.require(task));
    }
}
