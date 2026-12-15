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
    void rejectsMissingExtraAndNonPositiveFactors() {
        assertThrows(ServiceException.class, () -> normalize(List.of(1L), null));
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
        assertThrows(ServiceException.class, () -> ReflectionTestUtils.invokeMethod(
                new MesProRouteServiceImpl(), "validateOutputMaterialQuantityFactors", config, 100L));
    }

    private Object normalize(List<Long> ids, Map<Long, BigDecimal> factors) {
        return ReflectionTestUtils.invokeMethod(service, "normalizeOutputMaterialQuantityFactors", ids, factors);
    }
}
