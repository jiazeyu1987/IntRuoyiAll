package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MesRouteMaterialGroupsTest {
    private static final String ROUTE = """
            {"routeProcessId":101,"inputMaterialIds":[11,12,13,14,15,16,17],"outputMaterialIds":[21,22,23,24,25,26,27],
             "outputMaterialQuantityFactors":{"21":1,"22":2,"23":3,"24":4,"25":5,"26":6,"27":7},
             "inputMaterialGroups":[{"mode":"ALL","materialIds":[11]}, {"mode":"ANY","materialIds":[12,13]},
                 {"mode":"ORDER_LIST","materialIds":[14,15]},
                 {"mode":"MODEL","materialIds":[16,17],"modelByMaterialId":{"16":"A","17":"AB"}}],
             "outputMaterialGroups":[{"mode":"ALL","materialIds":[21]}, {"mode":"ANY","materialIds":[22,23]},
                 {"mode":"ORDER_LIST","materialIds":[24,25]},
                 {"mode":"MODEL","materialIds":[26,27],"modelByMaterialId":{"26":"AB","27":"A"}}]}
            """;
    private static final Map<String, Long> SELECTED = Map.of("73:101:inputMaterialGroups:1", 13L,
            "73:101:outputMaterialGroups:1", 22L);

    private static JSONObject freeze(Map<String, Long> choices, String model, Long... planned) {
        var route = JSON.parseObject(ROUTE);
        var frozen = JSON.parseObject(ROUTE);
        var pending = new HashMap<>(choices);
        MesRouteMaterialGroups.freeze(route, frozen, 73L, 80L, "组装", pending, model,
                ids -> ids.stream().map(id -> MesMdItemDO.builder().id(id).code("C" + id).build()).toList(),
                () -> Arrays.stream(planned).map(id -> MesKingdeeProductionMaterialListDO.builder().workOrderId(80L)
                        .sourceBillNo("B" + id).childMaterialId(id).childMaterialCode("C" + id)
                        .requiredQuantity(BigDecimal.ONE).build()).toList());
        assertTrue(pending.isEmpty());
        return JSON.parseObject(frozen.toJSONString());
    }

    @Test void eachDirectionCombinesFourIndependentGroupsAndRetainsOnlyEffectiveFactors() {
        var snapshot = freeze(SELECTED, " AB ", 14L, 14L, 25L);
        assertEquals(List.of(11L, 13L, 14L, 17L), snapshot.getJSONArray("inputMaterialIds").toJavaList(Long.class));
        List<Long> outputs = List.of(21L, 22L, 25L, 26L);
        assertEquals(outputs, snapshot.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        assertEquals(Set.of("21", "22", "25", "26"), snapshot.getJSONObject("outputMaterialQuantityFactors").keySet());
        assertEquals(5, snapshot.getJSONObject("outputMaterialQuantityFactors").getIntValue("25"));
        assertEquals(7, MesOutputCompletionRule.candidates(snapshot, outputs).size());
        var decisions = snapshot.getJSONObject("materialGroupSelections");
        assertEquals("B14", decisions.getJSONObject("73:101:inputMaterialGroups:2").getJSONArray("bills").getString(0));
        assertEquals("AB", decisions.getJSONObject("73:101:outputMaterialGroups:3").getString("model"));
        snapshot.getJSONArray("inputMaterialIds").set(1, 12);
        assertThrows(ServiceException.class, () -> MesRouteMaterialGroups.validateFrozen(snapshot));
    }

    @Test void manualSelectionMustBelongToThisVersionProcessDirectionAndGroup() {
        assertThrows(ServiceException.class, () -> freeze(Map.of(), "AB", 14L, 25L));
        assertThrows(ServiceException.class, () -> freeze(Map.of("74:101:inputMaterialGroups:1", 13L), "AB", 14L, 25L));
        assertThrows(ServiceException.class, () -> freeze(Map.of("73:101:inputMaterialGroups:1", 22L), "AB", 14L, 25L));
    }

    @Test void noImplicitChoiceWhenListOrModelIsMissingAmbiguousOrOnlyPartial() {
        assertThrows(ServiceException.class, () -> freeze(SELECTED, "AB", 14L));
        assertThrows(ServiceException.class, () -> freeze(SELECTED, "AB", 14L, 15L, 25L));
        assertThrows(ServiceException.class, () -> freeze(SELECTED, "AB", 14L, 24L, 25L));
        assertThrows(ServiceException.class, () -> freeze(SELECTED, null, 14L, 25L));
        assertThrows(ServiceException.class, () -> freeze(SELECTED, "ABC", 14L, 25L));
    }

    @Test void invalidPartitionsAndConflictingRulesAreRejectedAtPublication() {
        for (String invalid : List.of(ROUTE.replace("[12,13]", "[11,13]"), ROUTE.replace("[12,13]", "[12]"),
                ROUTE.replace("\"17\":\"AB\"", "\"17\":\" A \""), ROUTE.replace("\"ANY\"", "\"UNKNOWN\""),
                ROUTE.replace("\"routeProcessId\"", "\"outputCompletionMode\":\"ANY\",\"routeProcessId\""))) {
            assertNotNull(MesRouteOutputFactors.problem(JSON.parseObject("{\"batchUseConfigs\":[" + invalid + "]}")));
        }
    }
}
