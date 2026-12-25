package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ErpKingdeeIncrementalPagingRegressionTest {
    @Test
    void inventoryClientRejectsNonAdjacentDuplicateOpaqueSourceIds() {
        var rest = new org.springframework.web.client.RestTemplate();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(rest).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.anything()).andRespond(
                org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("{\"LoginResultType\":1}", org.springframework.http.MediaType.APPLICATION_JSON)
                        .header("Set-Cookie", "session=test"));
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        server.expect(org.springframework.test.web.client.ExpectedCount.manyTimes(),
                org.springframework.test.web.client.match.MockRestRequestMatchers.anything()).andRespond(request -> {
            String body = ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString();
            var query = JsonUtils.parseTree(java.net.URLDecoder.decode(body.substring(5), java.nio.charset.StandardCharsets.UTF_8));
            assertEquals(0, query.path("StartRow").asInt());
            assertEquals("FID ASC", query.path("OrderString").asText());
            int call = calls.getAndIncrement();
            if (call == 1) assertTrue(query.path("FilterString").asText().contains("FID > 'opaque-A'"));
            String id = call == 1 ? "opaque-B" : "opaque-A";
            String result = JsonUtils.toJsonString(List.of(List.of("M", "Material", "", 1, "W", "Warehouse", "LOT", "PCS", "ORG", "Org", "2026-01-01 01:00:00", id)));
            return org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(result,
                    org.springframework.http.MediaType.APPLICATION_JSON).createResponse(request);
        });
        var p = new ErpKingdeeProperties();
        p.setBaseUrl("https://kingdee.invalid"); p.setAcctId("test"); p.setUsername("test"); p.setPassword("test"); p.setLcid(2052);
        assertThrows(IllegalStateException.class, () -> new ErpKingdeeInventoryClientImpl(rest)
                .fetchInventoryRowsModifiedBetween(p, LocalDateTime.of(2026,1,1,0,0), LocalDateTime.of(2026,1,2,0,0)));
        assertEquals(3, calls.get());
        server.verify();
    }

    @Test
    void realMaterialClientReadsSuccessorsAfterEarlierRecordLeavesWindow() {
        var rest = new org.springframework.web.client.RestTemplate();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(rest).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.anything()).andRespond(
                org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("{\"LoginResultType\":1}", org.springframework.http.MediaType.APPLICATION_JSON)
                        .header("Set-Cookie", "session=test"));
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        server.expect(org.springframework.test.web.client.ExpectedCount.manyTimes(),
                org.springframework.test.web.client.match.MockRestRequestMatchers.anything()).andRespond(request -> {
            String body = ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString();
            var query = JsonUtils.parseTree(java.net.URLDecoder.decode(body.substring(5), java.nio.charset.StandardCharsets.UTF_8));
            assertEquals(0, query.path("StartRow").asInt());
            assertEquals("FMATERIALID ASC", query.path("OrderString").asText());
            int call = calls.getAndIncrement();
            if (call > 0) assertTrue(query.path("FilterString").asText().contains("FMATERIALID > '" + call + "'"));
            // Source A moved past window end. Offset pagination would now return C instead of B.
            assertTrue(query.path("FieldKeys").asText().endsWith(",FCreateDate,FModifyDate,FMATERIALID"));
            String result = call < 3 ? JsonUtils.toJsonString(List.of(List.of("M" + (call + 1), "Material", "",
                    "CAT", "Category", "PCS", "A", "C", "2025-12-01 00:00:00", "2026-01-01 01:00:00", call + 1))) : "[]";
            return org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(result,
                    org.springframework.http.MediaType.APPLICATION_JSON).createResponse(request);
        });
        var p = new ErpKingdeeProperties();
        p.setBaseUrl("https://kingdee.invalid"); p.setAcctId("test"); p.setUsername("test"); p.setPassword("test"); p.setLcid(2052);
        p.getProduct().setQueryLimit(1);
        var result = new ErpKingdeeMaterialClientImpl(rest).fetchMaterialsModifiedBetween(p,
                LocalDateTime.of(2026,1,1,0,0), LocalDateTime.of(2026,1,2,0,0));
        assertEquals(List.of("M1", "M2", "M3"), result.stream().map(ErpKingdeeMaterial::getMaterialNumber).toList());
        server.verify();
    }

    @Test
    void disappearingEarlierRowDoesNotSkipSameTimestampSuccessors() {
        String cursor = null;
        List<String> read = new ArrayList<>();
        for (int page = 0; page < 4; page++) {
            var query = ErpKingdeeSourceIdCursor.query(new LinkedHashMap<>(Map.of(
                    "FilterString", "FModifyDate >= '2026-01-01' and FModifyDate < '2026-01-02'")),
                    "FMATERIALID", cursor);
            assertEquals(0, query.get("StartRow"));
            assertEquals("FMATERIALID ASC", query.get("OrderString"));
            List<String> eligible = page == 0 ? List.of("1", "2", "3") : List.of("2", "3");
            String previous = cursor;
            var next = eligible.stream().filter(id -> previous == null || id.compareTo(previous) > 0).findFirst();
            if (next.isEmpty()) break;
            cursor = ErpKingdeeSourceIdCursor.advance(JsonUtils.parseTree("[\"" + next.get() + "\"]"), 0, cursor);
            read.add(cursor);
        }
        assertEquals(List.of("1", "2", "3"), read);
    }

    @Test
    void opaqueInventoryIdIsEscapedAndMissingOrRepeatedIdFails() {
        String id = ErpKingdeeSourceIdCursor.advance(JsonUtils.parseTree("[\"opaque'ID\"]"), 0, null);
        var query = ErpKingdeeSourceIdCursor.query(new LinkedHashMap<>(Map.of("FilterString", "FUpdateTime > 'x'")), "FID", id);
        assertTrue(query.get("FilterString").toString().contains("FID > 'opaque''ID'"));
        assertThrows(IllegalStateException.class, () -> ErpKingdeeSourceIdCursor.advance(JsonUtils.parseTree("[\"opaque'ID\"]"), 0, id));
        assertThrows(IllegalStateException.class, () -> ErpKingdeeSourceIdCursor.advance(JsonUtils.parseTree("[]"), 0, null));
    }

    @Test
    void bomMultiPageDocumentIsCompleteAndVersionChangeFails() {
        for (boolean changed : List.of(false, true)) {
            var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", bom(10), bom(11), "[]",
                    changed ? "[[1,\"changed\"]]" : "[[1,\"v\"]]", "[]"));
            java.util.function.Supplier<com.fasterxml.jackson.databind.node.ArrayNode> read = () ->
                    ErpKingdeeOrderWindowReader.read(LocalDateTime.of(2026,1,1,0,0), LocalDateTime.of(2026,1,2,0,0),
                            1, "ENG_BOM", "FDocumentStatus = 'C'", "FID,FModifyDate", "FTreeEntity_FEntryID", 13, 16,
                            query -> {
                                assertEquals(0, query.get("StartRow"));
                                if (replies.size() == 4) assertTrue(query.get("FilterString").toString().contains("FTreeEntity_FEntryID > 10"));
                                return JsonUtils.parseTree(replies.remove());
                            });
            if (changed) assertThrows(IllegalStateException.class, read::get);
            else {
                var result = read.get();
                assertEquals(2, result.size());
                assertEquals(10, result.get(0).get(13).asInt());
                assertEquals(11, result.get(1).get(13).asInt());
                assertTrue(replies.isEmpty());
            }
        }
    }

    private static String bom(int entry) {
        return JsonUtils.toJsonString(List.of(List.of(1,"BOM","C","P","Parent","","CHILD","Child","",1,1,"PCS","1",entry,entry,1,"v")));
    }
}
