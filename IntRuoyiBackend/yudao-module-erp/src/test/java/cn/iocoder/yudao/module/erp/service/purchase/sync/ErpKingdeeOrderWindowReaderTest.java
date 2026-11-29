package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ErpKingdeeOrderWindowReaderTest {
    @Test
    void unchangedTimestampTiesAndDisappearingEarlierHeaderDoNotSkipNextOrder() {
        var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", line(1, 1), line(1, 2), "[]",
                "[[1,\"v\"]]", "[[2,\"v\"]]", line(2, 3), "[]", "[[2,\"v\"]]", "[]"));
        var result = ErpKingdeeOrderWindowReader.read(LocalDateTime.of(2026,1,1,0,0),
                LocalDateTime.of(2026,1,2,0,0), 1, "FORM", "FID > 0", "FID,FModifyDate", "ENTRY", 24, 27, query -> {
                    assertEquals(0, query.get("StartRow"));
                    if (replies.size() == 5) assertTrue(query.get("FilterString").toString().contains("FID > 1"));
                    return JsonUtils.parseTree(replies.remove());
                });
        assertEquals(3, result.size());
        assertTrue(replies.isEmpty());
    }

    @Test
    void changedVersionRejectsPartialDocument() {
        var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", line(1,1), "[]", "[[1,\"changed\"]]"));
        assertThrows(IllegalStateException.class, () -> ErpKingdeeOrderWindowReader.read(
                LocalDateTime.of(2026,1,1,0,0), LocalDateTime.of(2026,1,2,0,0), 1,
                "FORM", "FID > 0", "FID,FModifyDate", "ENTRY", 24, 27,
                query -> JsonUtils.parseTree(replies.remove())));
    }

    @Test
    void repeatedEntryKeyFailsRatherThanLoopingOrDroppingRows() {
        var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", line(1,1), line(1,1)));
        assertThrows(IllegalStateException.class, () -> ErpKingdeeOrderWindowReader.read(
                LocalDateTime.of(2026,1,1,0,0), LocalDateTime.of(2026,1,2,0,0), 1,
                "FORM", "FID > 0", "FID,FModifyDate", "ENTRY", 24, 27,
                query -> JsonUtils.parseTree(replies.remove())));
    }

    @Test
    void repeatedHeaderKeyFailsRatherThanSilentlyAdvancing() {
        var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", line(1,1), "[]", "[[1,\"v\"]]", "[[1,\"v\"]]"));
        assertThrows(IllegalStateException.class, () -> ErpKingdeeOrderWindowReader.read(
                LocalDateTime.of(2026,1,1,0,0), LocalDateTime.of(2026,1,2,0,0), 1,
                "FORM", "FID > 0", "FID,FModifyDate", "ENTRY", 24, 27,
                query -> JsonUtils.parseTree(replies.remove())));
    }

    @Test
    void fullReadRejectsNullOrNontextVersionsAtEveryReadStage() {
        for (String invalid : List.of("null", "123", "{}", "\"\"")) {
            for (int stage = 0; stage < 3; stage++) {
                var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", line(1,1), "[]", "[[1,\"v\"]]"));
                var sequence = new java.util.ArrayList<>(replies);
                if (stage == 0) sequence.set(0, "[[1," + invalid + "]]");
                if (stage == 1) {
                    var detail = (com.fasterxml.jackson.databind.node.ArrayNode) JsonUtils.parseTree(line(1,1));
                    ((com.fasterxml.jackson.databind.node.ArrayNode) detail.get(0)).set(27, JsonUtils.parseTree(invalid));
                    sequence.set(1, detail.toString());
                }
                if (stage == 2) sequence.set(3, "[[1," + invalid + "]]");
                var responses = new ArrayDeque<>(sequence);
                assertThrows(IllegalStateException.class, () -> ErpKingdeeOrderWindowReader.readAll(
                        java.util.Map.of("FilterString", "FID > 0 or FID = 1", "StartRow", 0),
                        1, "FORM", "FID > 0 or FID = 1", "FID,FModifyDate", "ENTRY", 24, 27,
                        query -> {
                            String filter = query.get("FilterString").toString();
                            assertTrue(filter.startsWith("(FID > 0 or FID = 1) and "));
                            return JsonUtils.parseTree(responses.remove());
                        }));
            }
        }
    }

    @Test
    void skippingChangedDiscardsWholeDocumentAndContinuesToNextHeader() {
        var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", line(1,1), "[]", "[[1,\"v\"]]",
                "[[2,\"v\"]]", line(2,2), "[]", "[[2,\"changed\"]]",
                "[[3,\"v\"]]", line(3,3), "[]", "[[3,\"v\"]]", "[]"));
        var result = ErpKingdeeOrderWindowReader.readAllSkippingChanged(
                java.util.Map.of("FilterString", "FID > 0", "StartRow", 0),
                1, "FORM", "FID > 0", "FID,FModifyDate", "ENTRY", 24, 27,
                query -> JsonUtils.parseTree(replies.remove()));
        assertEquals(2, result.rows().size());
        assertEquals(1, result.rows().get(0).get(0).asInt());
        assertEquals(3, result.rows().get(1).get(0).asInt());
        assertEquals("2", result.failures().get(0).fid());
        assertTrue(result.failures().get(0).cause().getMessage().contains("changed"));
        assertTrue(replies.isEmpty());
    }

    @Test
    void missingDetailsAndVanishedHeadersAreReportedAndCursorAdvances() {
        for (boolean missingDetails : List.of(true, false)) {
            var replies = new ArrayDeque<String>();
            replies.add("[[1,\"v\"]]");
            if (!missingDetails) replies.add(line(1,1));
            replies.add("[]");
            replies.add(missingDetails ? "[[1,\"v\"]]" : "[]");
            replies.add("[]");
            var result = ErpKingdeeOrderWindowReader.readAllSkippingChanged(
                    java.util.Map.of("FilterString", "FID > 0"), 1, "FORM", "FID > 0", "FIELDS", "ENTRY", 24, 27,
                    query -> JsonUtils.parseTree(replies.remove()));
            assertTrue(result.rows().isEmpty());
            assertEquals("1", result.failures().get(0).fid());
            assertTrue(replies.isEmpty());
        }
    }

    @Test
    void tolerantReadStillAbortsOnCancellationOrRepeatedCursor() {
        var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", line(1,1), line(1,1)));
        assertThrows(IllegalStateException.class, () -> ErpKingdeeOrderWindowReader.readAllSkippingChanged(
                java.util.Map.of("FilterString", "FID > 0"), 1, "FORM", "FID > 0", "FIELDS", "ENTRY", 24, 27,
                query -> JsonUtils.parseTree(replies.remove())));
        Thread.currentThread().interrupt();
        try {
            assertThrows(java.util.concurrent.CancellationException.class,
                    () -> ErpKingdeeOrderWindowReader.readAllSkippingChanged(
                            java.util.Map.of("FilterString", "FID > 0"), 1, "FORM", "FID > 0", "FIELDS", "ENTRY", 24, 27,
                            query -> fail("cancelled reader must not issue a source request")));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void skippingChangedDoesNotSwallowTransportOrInvalidResponse() {
        var transport = new IllegalStateException("network unavailable");
        assertSame(transport, assertThrows(IllegalStateException.class, () ->
                ErpKingdeeOrderWindowReader.readAllSkippingChanged(java.util.Map.of("FilterString", "FID > 0"),
                        1, "FORM", "FID > 0", "FIELDS", "ENTRY", 24, 27, query -> { throw transport; })));
        var replies = new ArrayDeque<>(List.of("[[1,\"v\"]]", "[[1]]"));
        assertThrows(IllegalStateException.class, () ->
                ErpKingdeeOrderWindowReader.readAllSkippingChanged(java.util.Map.of("FilterString", "FID > 0"),
                        1, "FORM", "FID > 0", "FIELDS", "ENTRY", 24, 27,
                        query -> JsonUtils.parseTree(replies.remove())));
    }

    private static String line(int id, int entry) {
        var row = JsonNodeFactory.instance.arrayNode();
        for (int i = 0; i < 28; i++) row.add("");
        row.set(0, JsonNodeFactory.instance.numberNode(id));
        row.set(24, JsonNodeFactory.instance.numberNode(entry));
        row.set(27, JsonNodeFactory.instance.textNode("v"));
        return "[" + row + "]";
    }
}
