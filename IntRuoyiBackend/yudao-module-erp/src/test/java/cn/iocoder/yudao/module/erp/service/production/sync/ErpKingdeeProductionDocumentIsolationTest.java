package cn.iocoder.yudao.module.erp.service.production.sync;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpKingdeeProductionDocumentIsolationTest {
    @Test
    void damagedLaterLineRejectsWholeBillAndKeepsFollowingBills() {
        for (Object client : new Object[] {new ErpKingdeeProductionPickListClientImpl(new RestTemplate()),
                new ErpKingdeeProductionReplenishmentListClientImpl(new RestTemplate())}) {
            var executor = mock(ErpKingdeeSyncItemExecutor.class);
            ReflectionTestUtils.setField(client, "itemExecutor", executor);
            Map<String, Object> result = new LinkedHashMap<>();
            ReflectionTestUtils.invokeMethod(client, "addRows", rows(row("1", "1"), row("2", "1")), result, false);
            ReflectionTestUtils.invokeMethod(client, "addRows", rows(row("2", "bad"), row("2", "1"), row("3", "1")), result, false);
            assertNotNull(result.get("1"));
            assertTrue(result.containsKey("2"));
            assertNull(result.get("2"));
            assertNotNull(result.get("3"));
            verify(executor).rejectRead(eq("2"), eq("B2"), eq("READ"), any(RuntimeException.class));
        }
    }

    @Test
    void missingSourceIdentityIsFatalAndNeverRecordedAsBadBill() {
        var client = new ErpKingdeeProductionPickListClientImpl(new RestTemplate());
        var executor = mock(ErpKingdeeSyncItemExecutor.class);
        ReflectionTestUtils.setField(client, "itemExecutor", executor);
        assertThrows(RuntimeException.class, () -> ReflectionTestUtils.invokeMethod(client,
                "addRows", rows(row("", "1")), new LinkedHashMap<>(), false));
        verifyNoInteractions(executor);
    }

    private ArrayNode rows(ArrayNode... rows) {
        var result = JsonNodeFactory.instance.arrayNode();
        for (var row : rows) result.add(row);
        return result;
    }
    private ArrayNode row(String id, String quantity) {
        var result = JsonNodeFactory.instance.arrayNode();
        for (int i = 0; i < 32; i++) result.add("");
        result.set(0, JsonNodeFactory.instance.textNode(id));
        result.set(1, JsonNodeFactory.instance.textNode("B" + id));
        for (int index : new int[] {11, 12, 13, 18}) result.set(index, JsonNodeFactory.instance.textNode("1"));
        result.set(16, JsonNodeFactory.instance.textNode(quantity));
        return result;
    }
}
