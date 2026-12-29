package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MesRouteOrderListSpecificationTest {
    private static final long ORDER_ID = 80L;
    private static final long VERSION_ID = 73L;
    private static final long PRESSURE_30_ID = 106L;
    private static final long PRESSURE_40_ID = 107L;
    private static final String PRESSURE_30_CODE = "A001.02.033.106";
    private static final String PRESSURE_40_CODE = "A001.02.033.107";

    @Test
    void singleConfigured30AtmCannotFreezeAgainstFormal40AtmList() {
        var route = route(List.of(PRESSURE_30_ID), "ORDER_LIST");
        var failure = assertThrows(ServiceException.class, () -> freeze(route,
                List.of(row(PRESSURE_40_ID, PRESSURE_40_CODE, BigDecimal.valueOf(100)))));
        assertTrue(failure.getMessage().contains("清洁"));
        assertTrue(failure.getMessage().contains(PRESSURE_30_CODE));
        assertTrue(failure.getMessage().contains("实际匹配：[]"));
    }

    @Test
    void singleConfigured40AtmRequiresPositiveFormalDemandAndFreezesItsBillEvidence() {
        var route = route(List.of(PRESSURE_40_ID), "ORDER_LIST");
        var frozen = freeze(route, List.of(row(PRESSURE_40_ID, PRESSURE_40_CODE, BigDecimal.valueOf(100))));
        assertEquals(List.of(PRESSURE_40_ID), frozen.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        assertEquals(java.util.Set.of(String.valueOf(PRESSURE_40_ID)),
                frozen.getJSONObject("outputMaterialQuantityFactors").keySet());
        assertEquals(BigDecimal.ONE, frozen.getJSONObject("outputMaterialQuantityFactors")
                .getBigDecimal(String.valueOf(PRESSURE_40_ID)));
        var decision = frozen.getJSONObject("materialGroupSelections")
                .getJSONObject("73:101:outputMaterialGroups:0");
        assertEquals(PRESSURE_40_CODE, decision.getString("code"));
        assertEquals(List.of("881PPBOM00005026"), decision.getJSONArray("bills").toJavaList(String.class));
        MesRouteMaterialGroups.validateFrozen(frozen);
        assertFalse(route.containsKey("materialGroupSelections"));
    }

    @Test
    void twoConfiguredSpecificationsSelectOnlyTheExactFormal40AtmCode() {
        var frozen = freeze(route(List.of(PRESSURE_30_ID, PRESSURE_40_ID), "ORDER_LIST"), List.of(
                row(PRESSURE_30_ID, PRESSURE_30_CODE, BigDecimal.ZERO),
                row(PRESSURE_40_ID, PRESSURE_40_CODE, BigDecimal.valueOf(100))));
        assertEquals(List.of(PRESSURE_40_ID), frozen.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        assertEquals(java.util.Set.of(PRESSURE_30_ID, PRESSURE_40_ID), MesOutputCompletionRule.candidates(
                frozen, frozen.getJSONArray("outputMaterialIds").toJavaList(Long.class)));
    }

    @Test
    void missingZeroNegativeOrAmbiguousFormalDemandCannotBecomeASelectedSpecification() {
        var single = route(List.of(PRESSURE_30_ID), "ORDER_LIST");
        assertThrows(ServiceException.class, () -> freeze(single, List.of()));
        assertThrows(ServiceException.class, () -> freeze(single,
                List.of(row(PRESSURE_30_ID, PRESSURE_30_CODE, BigDecimal.ZERO))));
        assertThrows(ServiceException.class, () -> freeze(single,
                List.of(row(PRESSURE_30_ID, PRESSURE_30_CODE, BigDecimal.ONE.negate()))));
        assertThrows(ServiceException.class, () -> freeze(route(List.of(PRESSURE_30_ID, PRESSURE_40_ID), "ORDER_LIST"),
                List.of(row(PRESSURE_30_ID, PRESSURE_30_CODE, BigDecimal.ONE),
                        row(PRESSURE_40_ID, PRESSURE_40_CODE, BigDecimal.ONE))));
    }

    @Test
    void codeIdentityOrderAndFormalBillAreRequiredEvenForSingleCandidate() {
        var route = route(List.of(PRESSURE_40_ID), "ORDER_LIST");
        assertThrows(ServiceException.class, () -> freeze(route,
                List.of(row(PRESSURE_30_ID, PRESSURE_40_CODE, BigDecimal.ONE))));
        assertThrows(ServiceException.class, () -> freeze(route,
                List.of(row(PRESSURE_40_ID, PRESSURE_40_CODE, BigDecimal.ONE).setWorkOrderId(81L))));
        assertThrows(ServiceException.class, () -> freeze(route,
                List.of(row(PRESSURE_40_ID, PRESSURE_40_CODE, BigDecimal.ONE).setSourceBillNo(" "))));
    }

    @Test
    void allRequiredOutputsKeepBothMaterialsWithoutConsultingFormalList() {
        var route = route(List.of(PRESSURE_30_ID, PRESSURE_40_ID), "ALL");
        var frozen = JSON.parseObject(route.toJSONString());
        MesRouteMaterialGroups.freeze(route, frozen, VERSION_ID, ORDER_ID, "清洗工序", new HashMap<>(), null,
                MesRouteOrderListSpecificationTest::masters,
                () -> { throw new AssertionError("全部必需的物料不得按用料清单推断或替换"); });
        assertEquals(List.of(PRESSURE_30_ID, PRESSURE_40_ID),
                frozen.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        MesRouteMaterialGroups.validateFrozen(frozen);
    }

    @Test
    void manualAndModelChoicesStillRequireTwoCandidates() {
        for (var mode : List.of("ANY", "MODEL")) {
            assertThrows(ServiceException.class,
                    () -> MesRouteMaterialGroups.validateRoute(route(List.of(PRESSURE_40_ID), mode)));
        }
    }

    private static JSONObject route(List<Long> ids, String mode) {
        var route = JSON.parseObject("{\"routeProcessId\":101,\"inputMaterialIds\":[],\"outputMaterialIds\":[]}");
        route.put("outputMaterialIds", JSON.toJSON(ids));
        route.put("outputMaterialGroups", JSON.toJSON(List.of(Map.of("mode", mode, "materialIds", ids))));
        var factors = new JSONObject(true);
        ids.forEach(id -> factors.put(id.toString(), BigDecimal.ONE));
        route.put("outputMaterialQuantityFactors", factors);
        return JSON.parseObject(route.toJSONString());
    }

    private static JSONObject freeze(JSONObject route, List<MesKingdeeProductionMaterialListDO> rows) {
        var snapshot = JSON.parseObject(route.toJSONString());
        MesRouteMaterialGroups.freeze(route, snapshot, VERSION_ID, ORDER_ID, "清洁工序", new HashMap<>(), "KBI-40atm",
                MesRouteOrderListSpecificationTest::masters, () -> rows);
        return JSON.parseObject(snapshot.toJSONString());
    }

    private static List<MesMdItemDO> masters(List<Long> ids) {
        return ids.stream().map(id -> MesMdItemDO.builder().id(id)
                .code(id == PRESSURE_30_ID ? PRESSURE_30_CODE : PRESSURE_40_CODE).build()).toList();
    }

    private static MesKingdeeProductionMaterialListDO row(Long id, String code, BigDecimal quantity) {
        return MesKingdeeProductionMaterialListDO.builder().workOrderId(ORDER_ID)
                .sourceBillNo("881PPBOM00005026").childMaterialId(id).childMaterialCode(code)
                .requiredQuantity(quantity).build();
    }
}
