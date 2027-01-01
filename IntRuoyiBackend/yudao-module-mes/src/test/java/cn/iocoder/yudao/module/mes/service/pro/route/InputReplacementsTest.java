package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.ReplacementLotRegistry;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderReplenishmentQueryService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFormalProductionPickListSourceResolver;

class InputReplacementsTest {
    private static final String CONFIG = """
            {"routeProcessId":101,"inputMaterialIds":[11,12,13],"outputMaterialIds":[21],
             "outputMaterialQuantityFactors":{"21":1},
             "inputMaterialGroups":[{"mode":"ORDER_LIST","materialIds":[11,12]},{"mode":"ALL","materialIds":[13]}],
             "inputReplacements":[
                {"productCode":"P","inputIds":["11"],"materialCode":"B","quantity":2,"unit":"件","plan":"配套"},
                {"productCode":"P","inputIds":["11"],"materialCode":"C","quantity":1,"unit":"件","plan":"配套"},
                {"productCode":"P","inputIds":["11","13"],"materialCode":"X","plan":"组合"},
                {"productCode":"Q","inputIds":["12"],"materialCode":"Y","plan":"单件"}]}
            """;

    @Test void previewUsesTheOrderProductAndDoesNotTreatDemandAsAnIssuedLot() {
        var orders = mock(MesProWorkOrderMapper.class);
        var items = mock(MesMdItemMapper.class);
        var plans = mock(MesKingdeeProductionMaterialListMapper.class);
        var picks = mock(MesFormalProductionPickListSourceResolver.class);
        var supplements = mock(MesActiveOrderReplenishmentQueryService.class);
        var service = new InputReplacementPreviewService(orders, items, plans, picks, supplements, mock(ReplacementLotRegistry.class));
        var work = MesProWorkOrderDO.builder().id(80L).code("MO80").productId(5L).build();
        when(orders.selectByCode("MO80")).thenReturn(work);
        when(items.selectByCode(anyString())).thenAnswer(call ->
                MesMdItemDO.builder().code(call.getArgument(0)).build());
        when(items.selectById(5L)).thenReturn(MesMdItemDO.builder().code("P").build());
        when(plans.selectListByWorkOrderId(80L)).thenReturn(List.of(MesKingdeeProductionMaterialListDO.builder()
                .workOrderId(80L).childMaterialCode("B").requiredQuantity(BigDecimal.TEN).sourceBillNo("BOM").build()));
        when(picks.inspectForPreview(work)).thenReturn(new MesFormalProductionPickListSourceResolver.CompletionSources(
                "MO80", List.of(), List.of(new MesOrderException("PICK_LIST_UNAPPROVED", "单据未审核"))));
        var draft = new InputReplacementPreviewService.Draft(101L, List.of(11L,12L,13L), null,
                InputReplacements.read(JSON.parseObject(CONFIG)));
        assertThrows(ServiceException.class, () -> service.preview(
                new InputReplacementPreviewService.Request("MO80", 73L, 101L, false, List.of(draft))));
        verifyNoInteractions(orders, plans, picks, supplements);
        var request = new InputReplacementPreviewService.Request("MO80", 73L, 101L, true, List.of(draft));
        var result = service.preview(request);
        assertEquals(List.of("11", "13"), result.inputs().stream()
                .map(InputReplacementPreviewService.Input::inputId).toList());
        var input = result.inputs().get(0);
        assertEquals(BigDecimal.TEN, input.demands().get(0).quantity());
        assertTrue(input.evidence().materials().stream().allMatch(m -> m.picks().isEmpty()));
        assertEquals(List.of("单据未审核"), result.warnings());
        verify(picks).inspectForPreview(work);
        verifyNoMoreInteractions(picks);
        draft.inputReplacements().get(2).setEnabled(false);
        assertEquals(List.of("11"), service.preview(request).inputs().stream()
                .map(InputReplacementPreviewService.Input::inputId).toList());
        when(items.selectById(5L)).thenReturn(MesMdItemDO.builder().code("R").build());
        assertThrows(ServiceException.class, () -> service.preview(request));
    }

    @Test void previewUsesOnlyEffectiveModelInputsAndLeavesManualChoicesToTheLeader() {
        var orders = mock(MesProWorkOrderMapper.class);
        var items = mock(MesMdItemMapper.class);
        var picks = mock(MesFormalProductionPickListSourceResolver.class);
        var service = new InputReplacementPreviewService(orders, items, mock(MesKingdeeProductionMaterialListMapper.class),
                picks, mock(MesActiveOrderReplenishmentQueryService.class), mock(ReplacementLotRegistry.class));
        var work = MesProWorkOrderDO.builder().id(80L).code("MO80").productId(5L).materialSpecification("小").build();
        when(orders.selectByCode("MO80")).thenReturn(work);
        when(items.selectById(5L)).thenReturn(MesMdItemDO.builder().code("P").build());
        when(items.selectByCode(anyString())).thenAnswer(call -> MesMdItemDO.builder().code(call.getArgument(0)).build());
        when(items.selectListByIds(anyCollection())).thenAnswer(call -> call.<Collection<Long>>getArgument(0)
                .stream().map(id -> MesMdItemDO.builder().id(id).code("M" + id).build()).toList());
        when(picks.inspectForPreview(work)).thenReturn(new MesFormalProductionPickListSourceResolver.CompletionSources(
                "MO80", List.of(), List.of()));
        var route = JSON.parseObject("""
                {"inputMaterialGroups":[{"mode":"MODEL","materialIds":[11,12],"modelByMaterialId":{"11":"小","12":"大"}},
                  {"mode":"ANY","materialIds":[13,14]}],
                 "inputReplacements":[{"productCode":"P","inputIds":["11"],"materialCode":"B"},
                   {"productCode":"P","inputIds":["12"],"materialCode":"B"},
                   {"productCode":"P","inputIds":["13"],"materialCode":"X"}]}
                """);
        var draft = new InputReplacementPreviewService.Draft(101L, List.of(11L,12L,13L,14L),
                MesRouteMaterialGroups.read(route, MesRouteMaterialGroups.INPUT), InputReplacements.read(route));
        var result = service.preview(new InputReplacementPreviewService.Request("MO80", 73L, 101L, true, List.of(draft)));
        assertEquals(1, result.inputs().size());
        assertEquals("11", result.inputs().get(0).inputId());
        assertNull(result.inputs().get(0).evidence().warning());
        assertEquals("B", result.inputs().get(0).evidence().materials().get(0).materialCode());
        assertTrue(result.warnings().get(0).contains("待组长"));
        var otherGroup = JSON.parseObject("""
                {"inputMaterialGroups":[{"mode":"ANY","materialIds":[21,22]}]}
                """);
        var other = new InputReplacementPreviewService.Draft(102L, List.of(21L,22L),
                MesRouteMaterialGroups.read(otherGroup, MesRouteMaterialGroups.INPUT), List.of());
        when(items.selectListByIds(List.of(21L, 22L))).thenReturn(List.of(
                MesMdItemDO.builder().id(21L).code("B").build(), MesMdItemDO.builder().id(22L).code("C").build()));
        var pending = service.preview(new InputReplacementPreviewService.Request("MO80", 73L, 101L, true, List.of(draft, other)));
        assertTrue(pending.inputs().get(0).evidence().materials().isEmpty());
        assertTrue(pending.inputs().get(0).evidence().warning().contains("B 的去向待组长"));
    }

    private JSONObject freeze(String product) {
        var route = JSON.parseObject(CONFIG);
        var snapshot = JSON.parseObject(CONFIG);
        snapshot.remove(InputReplacements.KEY);
        InputReplacements.freeze(InputReplacements.read(route), snapshot, product);
        return JSON.parseObject(snapshot.toJSONString());
    }

    @Test void versionSwitchAffectsOnlyNewSnapshotsAndPreservesGroups() {
        var configs = JSON.parseObject("{\"batchUseConfigs\":[{}," + CONFIG + "]}");
        assertFalse(InputReplacements.enabled(JSON.parseObject("{\"batchUseConfigs\":[{}]}")));
        assertTrue(InputReplacements.enabled(configs));
        var process = configs.getJSONArray("batchUseConfigs").getJSONObject(1);
        var old = new JSONObject();
        InputReplacements.freeze(InputReplacements.activeRows(configs, process), old, "P");
        assertEquals(3, InputReplacements.read(old).size());
        configs.put(InputReplacements.ENABLED, false);
        var direct = new JSONObject();
        InputReplacements.freeze(InputReplacements.activeRows(configs, process), direct, "P");
        assertFalse(direct.containsKey(InputReplacements.KEY));
        assertEquals(4, InputReplacements.read(process).size());
        configs.put(InputReplacements.ENABLED, true);
        var rows = process.getJSONArray(InputReplacements.KEY);
        rows.getJSONObject(0).put("enabled", false);
        assertThrows(ServiceException.class, () -> InputReplacements.validate(List.of(11L,12L,13L),
                InputReplacements.read(process), code -> MesMdItemDO.builder().code(code).build()));
        rows.getJSONObject(1).put("enabled", false);
        InputReplacements.validate(List.of(11L,12L,13L), InputReplacements.read(process),
                code -> MesMdItemDO.builder().code(code).build());
        var partial = new JSONObject();
        InputReplacements.freeze(InputReplacements.activeRows(configs, process), partial, "P");
        assertEquals(List.of("X"), InputReplacements.frozen(partial).resolve(11L, Set.of()).codes());
        assertEquals(List.of("B","C"), InputReplacements.frozen(old).resolve(11L, Set.of("B")).codes());
        rows.getJSONObject(2).put("enabled", false);
        InputReplacements.freeze(InputReplacements.activeRows(configs, process), direct, "P");
        assertFalse(direct.containsKey(InputReplacements.KEY));
        configs.put(InputReplacements.ENABLED, "false");
        assertThrows(ServiceException.class, () -> InputReplacements.enabled(configs));
    }

    @Test void onlyExplicitEdgesOnTheSpecifiedProductAreEffective() {
        assertFalse(freeze("R").containsKey(InputReplacements.KEY));
        var rules = InputReplacements.frozen(freeze("P"));
        assertFalse(rules.applies(12L));
        assertEquals(List.of("X"), rules.resolve(13L, Set.of("B","X")).codes());
        assertEquals(List.of("B","C"), rules.resolve(11L, Set.of("B")).codes());
        assertFalse(rules.resolve(11L, Set.of("B")).complete(Set.of("B")));
        assertNotNull(rules.resolve(11L, Set.of("B","C","X")).warning());
        assertTrue(rules.resolve(11L, Set.of("B","C")).complete(Set.of("B","C")));
        assertEquals(List.of("Y"), InputReplacements.frozen(freeze("Q")).resolve(12L, Set.of("Y")).codes());
    }

    @Test void theIssuedLotCannotSilentlySwitchAwayFromThePlanOnTheOrder() {
        var order = freeze("P");
        InputReplacements.freezePlan(order, List.of(MesKingdeeProductionMaterialListDO.builder()
                .workOrderId(80L).requiredQuantity(BigDecimal.TEN).childMaterialCode("X").build()), 80L);
        var rules = InputReplacements.frozen(JSON.parseObject(order.toJSONString()));
        assertEquals(List.of("X"), rules.resolve(11L, Set.of()).codes());
        assertNotNull(rules.resolve(11L, Set.of("B","C")).warning());
    }

    @Test void rejectForeignInputAndDuplicateEdges() {
        var rows = InputReplacements.read(JSON.parseObject(CONFIG));
        InputReplacements.validate(List.of(11L,12L,13L), rows, code -> MesMdItemDO.builder().code(code).build());
        assertThrows(ServiceException.class, () -> InputReplacements.validate(List.of(11L,12L), rows,
                code -> MesMdItemDO.builder().code(code).build()));
        var row = rows.get(0);
        assertThrows(ServiceException.class, () -> InputReplacements.validate(List.of(11L), List.of(row,row),
                code -> MesMdItemDO.builder().code(code).build()));
    }

    @Test void sharedRowHasOneOwnerButTwoProcessesCannotTakeTheSameIssue() {
        var s1 = new MesProcessPoolActiveOrderProcessSnapshotDO().setRouteProcessId(101L)
                .setProductionConfigSnapshotJson(freeze("P").toJSONString());
        var s2 = new MesProcessPoolActiveOrderProcessSnapshotDO().setRouteProcessId(102L)
                .setProductionConfigSnapshotJson(freeze("P").toJSONString());
        InputReplacements.freezeConflicts(List.of(s1), ids -> List.of());
        assertNull(InputReplacements.frozen(JSON.parseObject(s1.getProductionConfigSnapshotJson()))
                .resolve(11L, Set.of("X")).warning());
        InputReplacements.freezeConflicts(List.of(s1,s2), ids -> List.of());
        for (var snapshot : List.of(s1,s2)) {
            var rules = InputReplacements.frozen(JSON.parseObject(snapshot.getProductionConfigSnapshotJson()));
            assertNotNull(rules.resolve(11L, Set.of("X")).warning());
            assertNotNull(snapshot.getProductionConfigSnapshotSha256());
        }
    }

    private JSONObject fromList(String... codes) {
        var snapshot = freeze("P");
        MesRouteMaterialGroups.freeze(JSON.parseObject(CONFIG), snapshot, 73L, 80L, "组装", new HashMap<>(), null,
                ids -> ids.stream().map(id -> MesMdItemDO.builder().id(id).code("A" + id).build()).toList(),
                () -> Arrays.stream(codes).map(code -> MesKingdeeProductionMaterialListDO.builder().workOrderId(80L)
                        .sourceBillNo("单" + code).childMaterialCode(code).requiredQuantity(BigDecimal.ONE).build()).toList());
        return JSON.parseObject(snapshot.toJSONString());
    }

    @Test void requiredQuantitySelectsOriginalInputOnlyForACompleteUnambiguousPlan() {
        var result = fromList("B","C");
        assertEquals(List.of(11L,13L), result.getJSONArray("inputMaterialIds").toJavaList(Long.class));
        assertEquals("A11", result.getJSONObject("materialGroupSelections")
                .getJSONObject("73:101:inputMaterialGroups:0").getString("code"));
        assertThrows(ServiceException.class, () -> fromList("B"));
        assertThrows(ServiceException.class, () -> fromList("A11"));
        assertThrows(ServiceException.class, () -> fromList("B","C","X"));
        assertThrows(ServiceException.class, () -> fromList("B","C","A12"));
    }
}
