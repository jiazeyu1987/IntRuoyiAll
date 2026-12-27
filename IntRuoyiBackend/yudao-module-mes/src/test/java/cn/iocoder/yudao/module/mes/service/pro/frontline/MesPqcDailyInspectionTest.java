package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MesPqcDailyInspectionTest {
    private final LocalDate first = LocalDate.of(2026, 1, 1);
    private final MesPqcSamplingRecalculation sampling = new MesPqcSamplingRecalculation();

    private MesPqcInspectionTaskDO task(long id, String type) {
        var task = MesPqcInspectionTaskDO.builder().id(id).activeOrderId(8L).qaProcessId(10L).regulationVersionId(2L)
                .inspectionRuleKey(type).inspectionType(type).businessDate(first).roundNo(1).taskStatus("PENDING")
                .qaItemCode("A").inspectionItemPlanJson("{\"A\":5}").plannedInspectionQuantity(5).build();
        if ("PATROL".equals(type)) {
            var rule = MesQcSamplingPlan.calculate(BigDecimal.valueOf(10000), "I", new BigDecimal("0.4"));
            task.setPlannedInspectionQuantity(rule.inspectionQuantity())
                    .setInspectionItemPlanJson(MesPqcInspectionItemPlan.encode(Map.of("A", rule.inspectionQuantity())))
                    .setInspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of("A", rule)));
        }
        return task;
    }

    @Test
    void splitOnlyRequestedProcessThenAppendThirdDayWithoutCopyingSignaturesOrFinal() {
        var tasks = new ArrayList<>(List.of(task(1, "FIRST"), task(2, "PATROL"), task(3, "FINAL"),
                task(4, "FIRST").setQaProcessId(11L)));
        var split = new MesPqcDailyInspection(8L, 1L, first, null, first.plusDays(1), 5000L, true, first, 5000L)
                .plan(tasks, sampling, 10000L);
        assertEquals(2, split.updates().size());
        assertEquals(2, split.additions().size());
        assertEquals(5, split.additions().get(0).getPlannedInspectionQuantity());
        assertEquals(10000L, MesPqcInspectionItemPlan.requireSampling(split.additions().get(1)).get("A").totalQuantity());
        var second = split.additions();
        for (int i = 0; i < second.size(); i++) {
            second.get(i).setId(11L + i).setTaskStatus("CONFIRMED").setActualInspectionQuantity(99)
                    .setSubmittedContentHash("signed").setSubmittedEventId(81L + i);
        }
        tasks.addAll(second);
        var next = new MesPqcDailyInspection(8L, 11L, first.plusDays(1), 5000L, first.plusDays(2), 1200L,
                true, null, null).plan(tasks, sampling, 10000L);
        assertTrue(next.updates().isEmpty());
        assertEquals(2, next.additions().size());
        assertEquals(split.additions().get(1).getPlannedInspectionQuantity(), next.additions().get(1).getPlannedInspectionQuantity());
        for (var t : next.additions()) {
            assertEquals("PENDING", t.getTaskStatus());
            assertEquals(0, t.getActualInspectionQuantity());
            assertNull(t.getSubmittedEventId());
            assertNull(t.getSubmittedContentHash());
            assertNull(t.getId());
        }
    }

    @Test
    void dayAfterEquivalentPlanUpdateUsesCurrentProcessWithoutChangingSignedHistory() {
        var signed = task(1, "FIRST").setTaskStatus("CONFIRMED").setSubmittedEventId(81L)
                .setPlanRegulationVersionId(3L).setPlanQaProcessId(11L).setPlanRouteVersionId(91L);
        var patrol = task(2, "PATROL").setRegulationVersionId(3L).setQaProcessId(11L).setRouteVersionId(91L);
        var next = new MesPqcDailyInspection(8L, 1L, first, null, first.plusDays(1), 5000L,
                true, null, null).plan(List.of(signed, patrol), sampling, 10000L);
        assertTrue(next.updates().isEmpty());
        assertEquals(2, next.additions().size());
        for (var added : next.additions()) {
            assertEquals(3L, added.getRegulationVersionId());
            assertEquals(11L, added.getQaProcessId());
            assertEquals(91L, added.getRouteVersionId());
        }
        assertEquals(2L, signed.getRegulationVersionId());
        assertEquals(10L, signed.getQaProcessId());
    }

    @Test
    void increasingTheOrderTotalReplacesAnInsufficientPatrolDraft() {
        var source = task(2, "PATROL").setDailyProductionQuantity(10000L)
                .setDraftInspectionItemQuantityJson("{\"A\":125}");
        var edit = new MesPqcDailyInspection(8L, 2L, first, 10000L, first, 100000L, false, null, null);
        var updated = edit.plan(List.of(source), sampling, 100000L).updates().get(0);
        assertTrue(updated.getPlannedInspectionQuantity() > 125);
        assertEquals("{}", updated.getDraftInspectionItemQuantityJson());
    }

    @Test
    void sameDayUsesOneTotalAndRejectsDuplicateStaleOrSignedEdits() {
        var source = task(1, "FIRST").setDailyProductionQuantity(2500L);
        var edit = new MesPqcDailyInspection(8L, 1L, first, 2500L, first, 5000L, false, null, null);
        var saved = edit.plan(List.of(source), sampling, 10000L);
        assertTrue(saved.additions().isEmpty());
        assertEquals(5000L, saved.updates().get(0).getDailyProductionQuantity());
        assertThrows(ServiceException.class, () -> new MesPqcDailyInspection(8L, 1L, first, 2500L, first, 5000L,
                true, null, null).plan(List.of(source), sampling, 10000L));
        assertThrows(ServiceException.class, () -> edit.plan(List.of(source.setDailyProductionQuantity(5000L)), sampling, 10000L));
        source.setDailyProductionQuantity(2500L).setTaskStatus("SUBMITTED");
        assertThrows(ServiceException.class, () -> edit.plan(List.of(source), sampling, 10000L));
    }
}
