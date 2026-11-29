package cn.iocoder.yudao.module.mes.service.md.item;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.batchconfig.MesMdItemBatchConfigRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.batchconfig.MesMdItemBatchConfigSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemBatchConfigDO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MesMdItemBatchConfigContractTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void selectedWorkOrderAttributeSurvivesSaveAndReadConversion() throws Exception {
        assertRoundTrip(Boolean.TRUE);
    }

    @Test
    void deselectedWorkOrderAttributeSurvivesSaveAndReadConversion() throws Exception {
        assertRoundTrip(Boolean.FALSE);
    }

    @Test
    void omittedWorkOrderAttributeRemainsUnset() throws Exception {
        assertRoundTrip(null);
    }

    private void assertRoundTrip(Boolean selected) throws Exception {
        String flag = selected == null ? "" : ",\"workorderFlag\":" + selected;
        var request = json.readValue("{\"itemId\":79,\"produceDateFlag\":false," +
                "\"lotNumberFlag\":true" + flag + "}", MesMdItemBatchConfigSaveReqVO.class);

        // Match both insert/update save conversions and the controller's read conversion.
        var persisted = BeanUtils.toBean(request, MesMdItemBatchConfigDO.class);
        assertEquals(selected, persisted.getWorkOrderFlag());
        assertEquals(79L, persisted.getItemId());
        assertEquals(Boolean.FALSE, persisted.getProduceDateFlag());
        assertEquals(Boolean.TRUE, persisted.getLotNumberFlag());

        var response = BeanUtils.toBean(persisted, MesMdItemBatchConfigRespVO.class);
        JsonNode body = json.readTree(json.writeValueAsString(response));
        assertTrue(body.has("workorderFlag"), "Keep the existing frontend JSON field");
        assertFalse(body.has("workOrderFlag"), "Do not expose a second JSON spelling");
        if (selected == null) {
            assertTrue(body.get("workorderFlag").isNull());
        } else {
            assertEquals(selected.booleanValue(), body.get("workorderFlag").booleanValue());
        }
        String nextRequest = json.createObjectNode().set("workorderFlag", body.get("workorderFlag")).toString();
        assertEquals(selected, json.readValue(nextRequest, MesMdItemBatchConfigSaveReqVO.class)
                .getWorkOrderFlag());
    }
}
