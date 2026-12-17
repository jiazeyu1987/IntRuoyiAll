package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MesProRouteOutputMaterialQuantityFactorsTest {
    private final MesProRouteFlowConfigServiceImpl service = new MesProRouteFlowConfigServiceImpl();

    @Test
    void preservesIndependentFactorsAndAllowsNoOutputs() {
        Map<Long, BigDecimal> factors = Map.of(1L, BigDecimal.ONE, 2L, new BigDecimal("2"),
                3L, new BigDecimal("3"));
        assertEquals(factors, normalize(List.of(1L, 2L, 3L), factors));
        assertEquals(Map.of(), normalize(List.of(), Map.of()));
    }

    @Test
    void defaultsOnlyMissingFactorsOnSave() {
        assertEquals(Map.of(1L, BigDecimal.ONE, 2L, BigDecimal.ONE), normalize(List.of(1L, 2L), null));
        assertEquals(Map.of(1L, new BigDecimal("0.5"), 2L, BigDecimal.ONE),
                normalize(List.of(1L, 2L), Map.of(1L, new BigDecimal("0.5"))));
    }

    @Test
    void rejectsExtraAndNonPositiveFactors() {
        assertThrows(ServiceException.class, () -> normalize(List.of(1L), Map.of(2L, BigDecimal.ONE)));
        assertThrows(ServiceException.class, () -> normalize(List.of(1L), Map.of(1L, BigDecimal.ZERO)));
        assertThrows(ServiceException.class, () -> normalize(List.of(), Map.of(1L, BigDecimal.ONE)));
    }

    @Test
    void snapshotKeepsFactorsUnderMaterialIdentity() {
        JSONObject config = JSON.parseObject("{\"outputMaterialIds\":[8,9],"
                + "\"outputMaterialQuantityFactors\":{\"8\":2,\"9\":3}}");
        JSONObject factors = ReflectionTestUtils.invokeMethod(new MesProRouteServiceImpl(),
                "validateOutputMaterialQuantityFactors", config, 100L);
        assertEquals(new BigDecimal("2"), factors.getBigDecimal("8"));
        assertEquals(new BigDecimal("3"), factors.getBigDecimal("9"));
        config.getJSONObject("outputMaterialQuantityFactors").remove("9");
        JSONObject completed = ReflectionTestUtils.invokeMethod(new MesProRouteServiceImpl(),
                "validateOutputMaterialQuantityFactors", config, 100L);
        assertEquals(new BigDecimal("2"), completed.getBigDecimal("8"));
        assertEquals(BigDecimal.ONE, completed.getBigDecimal("9"));
        assertFalse(config.getJSONObject("outputMaterialQuantityFactors").containsKey("9"));
    }

    @Test
    void freezeCompletesMissingFactorsWithoutChangingThePublishedRoute() {
        JSONObject batch = JSON.parseObject("{\"outputMaterialIds\":[8,9]}");
        var frozen = MesRouteOutputFactors.requireForFreeze(batch, "清洗工序");
        assertEquals(Map.of("8", BigDecimal.ONE, "9", BigDecimal.ONE), frozen);
        assertFalse(batch.containsKey("outputMaterialQuantityFactors"));
        batch.put("outputMaterialQuantityFactors", JSON.parseObject("{\"8\":0.5}"));
        assertEquals(Map.of("8", new BigDecimal("0.5"), "9", BigDecimal.ONE),
                MesRouteOutputFactors.requireForFreeze(batch, "清洗工序"));
        assertFalse(batch.getJSONObject("outputMaterialQuantityFactors").containsKey("9"));
    }

    @Test
    void freezeRejectsBadFactorsButAcceptsIndependentPositiveFactorsAndNoOutputs() {
        JSONObject batch = JSON.parseObject("{\"outputMaterialIds\":[8,9]}");
        for (String raw : List.of("{\"8\":1,\"9\":null}", "{\"8\":0,\"9\":1}",
                "{\"8\":1,\"9\":-1}", "{\"8\":1,\"9\":\"bad\"}", "{\"8\":1,\"10\":2}", "{\"8\":1,\"9\":2,\"10\":1}", "[]")) {
            batch.put("outputMaterialQuantityFactors", JSON.parse(raw));
            var ex = assertThrows(ServiceException.class, () -> MesRouteOutputFactors.requireForFreeze(batch, "清洗工序"));
            assertTrue(ex.getMessage().contains("清洗工序"));
        }
        batch.put("outputMaterialQuantityFactors", JSON.parseObject("{\"8\":0.5,\"9\":2}"));
        var frozen = MesRouteOutputFactors.requireForFreeze(batch, "清洗工序");
        assertEquals(new BigDecimal("0.5"), frozen.getBigDecimal("8"));
        assertEquals(new BigDecimal("2"), frozen.getBigDecimal("9"));
        assertTrue(MesRouteOutputFactors.requireForFreeze(JSON.parseObject("{\"outputMaterialIds\":[]}"), "包装").isEmpty());
    }

    private Object normalize(List<Long> ids, Map<Long, BigDecimal> factors) {
        return ReflectionTestUtils.invokeMethod(service, "normalizeOutputMaterialQuantityFactors", ids, factors);
    }
}
