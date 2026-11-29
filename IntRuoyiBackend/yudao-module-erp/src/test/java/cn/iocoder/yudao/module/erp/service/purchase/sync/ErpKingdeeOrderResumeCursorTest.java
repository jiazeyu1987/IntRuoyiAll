package cn.iocoder.yudao.module.erp.service.purchase.sync;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class ErpKingdeeOrderResumeCursorTest {
    @Test
    void resumesStrictlyAfterCommittedOrderAndReadsAllItsRows() {
        var nodes = JsonNodeFactory.instance;
        var calls = new AtomicInteger();
        var result = ErpKingdeeOrderWindowReader.readAfter(Map.of("FilterString", "ACTIVE"), 3,
                "order", "ACTIVE", "FID,entry,version", "entry", 1, 2, query -> {
                    var rows = nodes.arrayNode();
                    switch (calls.getAndIncrement()) {
                        case 0 -> {
                            assertEquals("(ACTIVE) and FID > 41", query.get("FilterString"));
                            rows.addArray().add(42).add("v1");
                        }
                        case 1 -> {
                            rows.addArray().add(42).add(1).add("v1");
                            rows.addArray().add(42).add(2).add("v1");
                        }
                        case 2 -> rows.addArray().add(42).add("v1");
                        default -> fail("Must return before fetching another order");
                    }
                    return rows;
                }, true, 41, true);
        assertEquals(2, result.rows().size());
        assertTrue(result.failures().isEmpty());
    }
}
