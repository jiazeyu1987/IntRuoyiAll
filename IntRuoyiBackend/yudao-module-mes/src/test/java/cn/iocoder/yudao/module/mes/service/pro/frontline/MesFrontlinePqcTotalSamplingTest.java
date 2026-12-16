package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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
    @InjectMocks MesPqcSamplingRecalculation sampling;

    @BeforeEach void wireSampling() {
        ReflectionTestUtils.setField(service, "samplingRecalculation", sampling);
    }

    private MesPqcInspectionTaskDO task(String type) {
        var task = MesPqcInspectionTaskDO.builder().id(17L).qaProcessId(21L).regulationVersionId(31L)
                .inspectionType(type).taskStatus("PENDING").plannedInspectionQuantity(13)
                .inspectionSamplingPlanJson("{}")
                .inspectionItemPlanJson("{\"appearance\":13,\"pressure\":5}").build();
        return task;
    }

    private MesQaInspectionRegulationItemDO item(String code, String type, String level) {
        return MesQaInspectionRegulationItemDO.builder().regulationVersionId(31L).qaProcessId(21L)
                .itemCode(code).inspectionType(type).inspectionLevel(level)
                .aql("I".equals(level) ? new BigDecimal("1.5") : "S3".equals(level) ? new BigDecimal("2.5") : new BigDecimal("0.4"))
                .build();
    }

    @Test void firstInspectionCannotBeRecalculatedFromLotSize() {
        when(tasks.selectById(17L)).thenReturn(task("FIRST"));
        var error = assertThrows(ServiceException.class, () -> service.previewInspectionSampling(17L, 130));
        assertTrue(error.getMessage().contains("首检数量按规程固定值执行"));
        verifyNoInteractions(items);
    }

    @Test void finalInspectionRetainsItsPublishedLevelSampling() {
        when(tasks.selectById(17L)).thenReturn(task("FINAL"));
        when(items.selectListByVersionId(31L)).thenReturn(List.of(
                item("appearance", "FINAL", null), item("pressure", "FINAL", null),
                item("appearance", "PATROL", "I"), item("pressure", "PATROL", "S3"),
                item("appearance", "PATROL", "III").setQaProcessId(99L),
                item("other-type", "PATROL", "III")));
        var evidence = service.previewInspectionSampling(17L, 130);
        assertEquals(8, evidence.get("appearance").inspectionQuantity());
        assertEquals(5, evidence.get("pressure").inspectionQuantity());
        assertEquals(2, evidence.size());
        assertEquals(8, service.previewInspectionSampling(17L, 150).get("appearance").inspectionQuantity());
        assertEquals(8, service.previewInspectionSampling(17L, 151).get("appearance").inspectionQuantity());
        assertEquals(1, service.previewInspectionSampling(17L, 1).get("appearance").inspectionQuantity());
        assertEquals(125, service.previewInspectionSampling(17L, 10030).get("appearance").inspectionQuantity());
    }

    @Test void missingItemOrLevelFailsInsteadOfReturningEmptySuccess() {
        when(tasks.selectById(17L)).thenReturn(task("FINAL"));
        when(items.selectListByVersionId(31L)).thenReturn(List.of(
                item("appearance", "FINAL", null), item("appearance", "PATROL", "I")));
        assertThrows(RuntimeException.class, () -> service.previewInspectionSampling(17L, 130));
        when(items.selectListByVersionId(31L)).thenReturn(List.of(
                item("appearance", "FINAL", null), item("pressure", "FINAL", null),
                item("appearance", "PATROL", "I"), item("pressure", "PATROL", null)));
        assertThrows(IllegalArgumentException.class, () -> service.previewInspectionSampling(17L, 130));
    }

    @Test void firstAndFinalFrozenResultsCanBeReadAndValidatedForFormalEvidence() {
        for (var type : List.of("FIRST", "FINAL")) {
            var task = task(type);
            assertTrue(MesPqcInspectionItemPlan.requireSampling(task).isEmpty());
            assertEquals(Map.of("appearance", 13, "pressure", 5), MesPqcInspectionItemPlan.require(task));
            var evidence = Map.of("appearance", MesQcSamplingPlan.calculate(BigDecimal.valueOf(130), "I", new BigDecimal("1.5")),
                    "pressure", MesQcSamplingPlan.calculate(BigDecimal.valueOf(130), "S3", new BigDecimal("2.5")));
            task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(evidence));
            task.setInspectionItemPlanJson("{\"appearance\":8,\"pressure\":5}");
            task.setPlannedInspectionQuantity(8);
            assertEquals(evidence, MesPqcInspectionItemPlan.requireSampling(task));
            assertEquals(Map.of("appearance", 8, "pressure", 5), MesPqcInspectionItemPlan.require(task));
            task.setInspectionItemPlanJson("{\"appearance\":13,\"pressure\":5}");
            assertThrows(IllegalStateException.class, () -> MesPqcInspectionItemPlan.requireSampling(task));
        }
    }


}
