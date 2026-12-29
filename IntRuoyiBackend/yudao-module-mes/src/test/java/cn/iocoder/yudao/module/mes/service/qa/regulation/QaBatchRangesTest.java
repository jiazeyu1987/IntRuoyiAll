package cn.iocoder.yudao.module.mes.service.qa.regulation;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.BatchRange;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QaBatchRangesTest {
    private final List<QaBatchRanges.Step> steps = List.of(
            new QaBatchRanges.Step(2L, null, "B", "清洁", 2),
            new QaBatchRanges.Step(1L, null, "A", "清洗", 1),
            new QaBatchRanges.Step(4L, 20L, "A", "大中包装", 1),
            new QaBatchRanges.Step(3L, 10L, "A", "初包装", 1));

    private BatchRange rule(String mode, String start) {
        BatchRange rule = new BatchRange();
        rule.setMode(mode);
        rule.setName(mode);
        rule.setStartKey(start);
        return rule;
    }

    @Test
    void resolvesBySourceAndOrderRatherThanNameOrSharedCode() {
        assertEquals(Map.of(1L, "THROUGH", 2L, "THROUGH", 3L, "FROM", 4L, "FROM"),
                QaBatchRanges.resolve(List.of(rule("THROUGH", "P:B"), rule("FROM", "C:10:A")), steps));
        assertEquals(Map.of(), QaBatchRanges.resolve(List.of(), steps));
    }

    @Test
    void commonOrderHandlesIncompleteHistoricalLabelsAndRetainsUnrelatedNames() {
        assertEquals("小包装", QaProcessDisplayName.forCommonRegulation(" 小包装 "));
        assertEquals("中大包装", QaProcessDisplayName.forCommonRegulation(" 中大包装 "));
        assertEquals(" 其他检验 ", QaProcessDisplayName.forCommonRegulation(" 其他检验 "));
        assertEquals(0, QaProcessDisplayName.compareCommon(null, null, "其他检验", 10L));
        assertEquals(1, QaProcessDisplayName.compareCommon(" 小包装 ", null, "初包装", 1L));
    }

    @Test
    void meilianSmallPackagingIsBeforeLargePackagingForRangeBoundaries() {
        var reversed = List.of(steps.get(2), new QaBatchRanges.Step(5L, 10L, "A", "美联初包装过程检验规程", 1));
        assertEquals(Map.of(5L, "ONLY", 4L, "AFTER"),
                QaBatchRanges.resolve(List.of(rule("ONLY", "C:10:A"), rule("AFTER", "C:10:A")), reversed));
    }

    @Test
    void supportsOpenClosedAndNoncontiguousRanges() {
        var middle = rule("BETWEEN", "P:A");
        middle.setEndKey("C:20:A");
        middle.setIncludeStart(false);
        middle.setIncludeEnd(false);
        var other = rule("CUSTOM", null);
        other.setProcessKeys(List.of("P:A", "C:20:A"));
        assertEquals(Map.of(1L, "CUSTOM", 2L, "BETWEEN", 3L, "BETWEEN", 4L, "CUSTOM"),
                QaBatchRanges.resolve(List.of(middle, other), steps));
        middle.setIncludeStart(true);
        middle.setIncludeEnd(true);
        assertEquals(4, QaBatchRanges.resolve(List.of(middle), steps).size());
    }

    @Test
    void rejectsGapsOverlapEmptyUnknownOrRenamedAnchors() {
        for (List<BatchRange> invalid : List.of(
                List.of(rule("ONLY", "P:B")),
                List.of(rule("THROUGH", "P:B"), rule("FROM", "P:B")),
                List.of(rule("BEFORE", "P:A"), rule("FROM", "P:A")),
                List.of(rule("FROM", "P:unknown")),
                List.of(rule("MISSING", "P:A")),
                List.of(rule("ONLY", "P:A"), rule("ONLY", "P:B")))) {
            assertThrows(ServiceException.class, () -> QaBatchRanges.resolve(invalid, steps));
        }
    }
}
