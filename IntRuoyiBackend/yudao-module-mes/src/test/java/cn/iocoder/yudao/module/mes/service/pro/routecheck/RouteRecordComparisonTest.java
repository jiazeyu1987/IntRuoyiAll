package cn.iocoder.yudao.module.mes.service.pro.routecheck;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordDocParser;
import cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordComparison.Selection;
import cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordReader.*;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RouteRecordComparisonTest {
    private final Source source = new Source("表1·分表1·第4行", "检验项目原文");
    @Test void selectedItemsOnly_preserveOriginalStandardAndLeaveUnknownFieldsBlank() {
        var original = JSON.parseObject("""
                {"processes":[{"processName":"组装Ⅱ","processCode":"P-1","sort":1,"items":[
                {"itemName":"外观","itemCode":"Q-1","itemSort":1,"standardText":"原标准","applicableInspectionTypes":["PATROL"],"inspectionTool":"目测"},
                {"itemName":"原有项","itemCode":"Q-2","itemSort":2,"applicableInspectionTypes":["PATROL"]}]}]}
                """, MesQaInspectionRegulationSaveReqVO.class);
        var comparison = new RouteRecordComparison();
        comparison.compareQa(List.of(
                new Check("精洗", "外观", List.of("PATROL"), null, "目测", source),
                new Check("组装 II", "外观", List.of("PATROL"), null, "目测", source),
                new Check("组装 II", "接头 / 扭力", List.of("FIRST", "PATROL"), 5, "扭力扳手", source)), original);
        var added = comparison.rows().stream().filter(r -> r.action().equals("QA_ADD")).map(r -> new Selection(r.id(), null, null)).toList();
        assertEquals(2, added.size());
        assertEquals(1, original.getProcesses().size());
        assertEquals(Set.of("qa"), comparison.apply(added));
        var first = original.getProcesses().get(0).getItems().get(0);
        assertEquals("精洗", original.getProcesses().get(0).getProcessName());
        assertNull(first.getInspectionMethod());
        assertNull(first.getSamplingPlanText());
        assertNull(first.getStandardText());
        assertNull(first.getEquipmentRequired());
        assertEquals("检验项目原文", first.getSourceOriginalExcerpt());
        var items = original.getProcesses().get(1).getItems();
        assertEquals(3, items.size());
        assertEquals("原标准", items.get(0).getStandardText());
        assertTrue(items.stream().anyMatch(i -> "原有项".equals(i.getItemName())));
        assertEquals(5, items.stream().filter(i -> i.getItemName().endsWith("扭力")).findFirst().orElseThrow().getFirstInspectionQuantity());
    }

    @Test void compareIntervalsNotTheirEnvelopeAndDoNotInferModelOrDevice() {
        var p = new Parameter("刻度", "□8-9 □10-11", Set.of(), false, source);
        JSONObject rule = JSON.parseObject("""
                {"valueType":"DECIMAL","standardText":"8-9或10-11","lowerLimit":8,"upperLimit":11}
                """);
        assertEquals("修改", RouteSnapshotComparison.parameterVerdict(p, rule)[0]);
        rule.remove("lowerLimit");
        rule.remove("upperLimit");
        rule.put("ranges", JSON.parseArray("[{\"lowerLimit\":8,\"upperLimit\":9},{\"lowerLimit\":10,\"upperLimit\":11}]"));
        assertEquals("一致", RouteSnapshotComparison.parameterVerdict(p, rule)[0]);
        rule.getJSONArray("ranges").getJSONObject(0).put("productSpecification", "A");
        assertEquals("冲突", RouteSnapshotComparison.parameterVerdict(p, rule)[0]);
        rule.remove("ranges");
        rule.put("validationMode", "REQUIRED");
        assertEquals("冲突", RouteSnapshotComparison.parameterVerdict(new Parameter("次数", "2", Set.of(), true, source), rule)[0]);
        assertEquals("冲突", RouteSnapshotComparison.parameterVerdict(new Parameter("速度", "□8-9 □10-11", Set.of("M1","M2"), false, source), rule)[0]);
    }

    @Test void keyFlagDoesNotRewriteEdgesSlotsOrReportsAndInvalidSelectionsCannotApply() {
        var config = JSON.parseObject("""
                {"flowGraph":{"nodes":[{"routeProcessId":1,"sort":1,"keyFlag":false,"processName":"检测工序"}],
                "edges":[],"boundaryEdges":[{"boundaryType":"START","routeProcessId":1},{"boundaryType":"END","routeProcessSort":1}]},
                "batchUseConfigs":[{"routeProcessId":1,"formBindings":[{"slot":"a"}],"batchRecordReports":[{"id":2}]}],
                "productionProcessConfigs":[{"routeProcessId":1,"deviceSelectionGroups":[],"parameterRules":[]}]}
                """);
        var batch = config.getString("batchUseConfigs");
        var result = new RouteRecordComparison();
        new RouteSnapshotComparison(result, Map.of(), List.of(), List.of()).compare(config,
                new Production(List.of(new Step("检测工序", true, source, Map.of(), Map.of(), List.of(), List.of())), Map.of()));
        var id = result.rows().stream().filter(r -> r.action().equals("KEY")).findFirst().orElseThrow().id();
        var change = new Selection(id, null, null);
        assertThrows(ServiceException.class, () -> result.apply(List.of(change, change)));
        assertThrows(ServiceException.class, () -> result.apply(List.of(new Selection(1, null, null))));
        assertFalse(config.getJSONObject("flowGraph").getJSONArray("nodes").getJSONObject(0).getBoolean("keyFlag"));
        assertEquals(Set.of("flowGraph"), result.apply(List.of(change)));
        assertTrue(config.getJSONObject("flowGraph").getJSONArray("nodes").getJSONObject(0).getBoolean("keyFlag"));
        assertEquals(batch, config.getString("batchUseConfigs"));
        assertEquals(2, result.rows().stream().filter(r -> r.category().equals("连线") && r.status().equals("一致")).count());
    }

    @Test void reportConflictingOrderWithoutWritingEitherDocument() {
        var result = new RouteRecordComparison();
        var step = new Step("检测工序", true, source, Map.of(), Map.of(), List.of(),
                List.of(new Source("表1·第3行", "检验方法：低压检测：检查；高压检测：检查。")));
        result.compareFileOrder(List.of(step), List.of(new Check("检测", "高压检测", List.of("PATROL"), null, "", source),
                new Check("检测", "低压检测", List.of("PATROL"), null, "", source)));
        assertEquals(1, result.rows().size());
        assertEquals("冲突", result.rows().get(0).status());
        assertTrue(result.rows().get(0).action().isEmpty());
    }

    @Test void rejectUnreadableDocuments() {
        var reader = new RouteRecordReader(new MesProBatchRecordDocParser());
        assertThrows(ServiceException.class, () -> reader.inspection(new byte[]{1,2,3}, "record.docx", "AB"));
    }
}
