package cn.iocoder.yudao.module.erp.service.purchase.sync;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Discover headers by immutable ID; read each document completely and reject concurrent edits. */
public final class ErpKingdeeOrderWindowReader {
    private ErpKingdeeOrderWindowReader() {}

    static ArrayNode read(LocalDateTime start, LocalDateTime end, int limit, String formId,
                          String baseFilter, String fields, String entryField, int entryIndex, int modifyIndex,
                          Function<Map<String, Object>, JsonNode> execute) {
        Map<String, Object> window = ErpKingdeeIncrementalQuerySpec.builder().formId(formId)
                .fieldKeys("FID,FModifyDate").baseFilter(baseFilter).limit(limit).build().toQuery(start, end);
        return readAll(window, limit, formId, baseFilter, fields, entryField, entryIndex, modifyIndex, execute);
    }

    static ArrayNode readAll(Map<String, Object> window, int limit, String formId,
                            String baseFilter, String fields, String entryField, int entryIndex, int modifyIndex,
                            Function<Map<String, Object>, JsonNode> execute) {
        return readAllInternal(window, limit, formId, baseFilter, fields, entryField, entryIndex, modifyIndex, execute, false).rows();
    }

    public record DocumentFailure(String fid, RuntimeException cause) {}
    public record ReadResult(ArrayNode rows, List<DocumentFailure> failures) {}

    static ReadResult readSkippingChanged(LocalDateTime start, LocalDateTime end, int limit, String formId,
                          String baseFilter, String fields, String entryField, int entryIndex, int modifyIndex,
                          Function<Map<String, Object>, JsonNode> execute) {
        Map<String, Object> window = ErpKingdeeIncrementalQuerySpec.builder().formId(formId)
                .fieldKeys("FID,FModifyDate").baseFilter(baseFilter).limit(limit).build().toQuery(start, end);
        return readAllSkippingChanged(window, limit, formId, baseFilter, fields, entryField, entryIndex, modifyIndex, execute);
    }

    static ReadResult readAllSkippingChanged(Map<String, Object> window, int limit, String formId,
                            String baseFilter, String fields, String entryField, int entryIndex, int modifyIndex,
                            Function<Map<String, Object>, JsonNode> execute) {
        return readAllInternal(window, limit, formId, baseFilter, fields, entryField, entryIndex, modifyIndex, execute, true);
    }

    private static final class DocumentChanged extends IllegalStateException {
        DocumentChanged(long id, String reason) {
            super("Kingdee document changed or disappeared while reading: " + id + "; " + reason);
        }
    }

    private static ReadResult readAllInternal(Map<String, Object> window, int limit, String formId,
                            String baseFilter, String fields, String entryField, int entryIndex, int modifyIndex,
                            Function<Map<String, Object>, JsonNode> execute, boolean skipChanged) {
        return readAfter(window, limit, formId, baseFilter, fields, entryField, entryIndex, modifyIndex, execute, skipChanged, 0, false);
    }

    public static ReadResult readAfter(Map<String, Object> window, int limit, String formId,
                            String baseFilter, String fields, String entryField, int entryIndex, int modifyIndex,
                            Function<Map<String, Object>, JsonNode> execute, boolean skipChanged, long lastId, boolean single) {
        List<DocumentFailure> failures = new ArrayList<>();
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        if (lastId < 0) throw new IllegalArgumentException("Invalid order cursor");
        while (true) {
            checkInterrupted();
            Map<String, Object> discovery = new LinkedHashMap<>(window);
            discovery.put("FilterString", "(" + window.get("FilterString") + ") and FID > " + lastId);
            discovery.put("OrderString", "FID ASC");
            // One header at a time also works if the server repeats header projections per entry.
            discovery.put("Limit", 1);
            JsonNode headers = array(execute.apply(discovery));
            if (headers.isEmpty()) break;
            for (JsonNode header : headers) {
                if (!header.isArray() || header.size() != 2 || !header.path(0).isValueNode()) {
                    throw new IllegalStateException("Kingdee invalid header response: " + header);
                }
                long id = positiveId(header.path(0));
                if (id <= lastId) throw new IllegalStateException("Kingdee header cursor did not advance");
                String version = requiredVersion(header.path(1));
                String filter = "(" + baseFilter + ") and FID = " + id;
                ArrayNode document = JsonNodeFactory.instance.arrayNode();
                try {
                    long lastEntry = 0;
                    int count = 0;
                    while (true) {
                        checkInterrupted();
                        Map<String, Object> detail = query(formId, fields, filter + " and " + entryField + " > " + lastEntry,
                                entryField + " ASC", limit);
                        JsonNode rows = array(execute.apply(detail));
                        if (rows.isEmpty()) break;
                        for (JsonNode row : rows) {
                            if (!row.isArray() || row.size() <= Math.max(modifyIndex, entryIndex)
                                    || positiveId(row.path(0)) != id) {
                                throw new IllegalStateException("Kingdee invalid detail response for: " + id);
                            }
                            if (!version.equals(requiredVersion(row.path(modifyIndex)))) {
                                throw new DocumentChanged(id, "detail version differs from discovered header");
                            }
                            long entry = positiveId(row.path(entryIndex));
                            if (entry <= lastEntry) throw new IllegalStateException("Kingdee entry cursor did not advance");
                            lastEntry = entry;
                            document.add(row);
                            count++;
                        }
                        if (rows.size() < limit) break;
                    }
                    JsonNode check = array(execute.apply(query(formId, "FID,FModifyDate", filter, "FID ASC", 1)));
                    if (check.size() > 1 || (!check.isEmpty() && (!check.get(0).isArray()
                            || check.get(0).size() != 2 || positiveId(check.get(0).path(0)) != id))) {
                        throw new IllegalStateException("Kingdee invalid header recheck for: " + id);
                    }
                    if (count == 0) throw new DocumentChanged(id, "no matching details");
                    if (check.isEmpty()) throw new DocumentChanged(id, "header missing on recheck");
                    if (!version.equals(requiredVersion(check.get(0).path(1)))) {
                        throw new DocumentChanged(id, "header version changed on recheck");
                    }
                    result.addAll(document);
                } catch (DocumentChanged changed) {
                    if (!skipChanged) throw changed;
                    failures.add(new DocumentFailure(String.valueOf(id), changed));
                    org.slf4j.LoggerFactory.getLogger(ErpKingdeeOrderWindowReader.class).warn(
                            "ERP源单校验失败，整单跳过并继续 form={} fid={} reason={}", formId, id, changed.getMessage());
                }
                lastId = id;
                if (single) return new ReadResult(result, List.copyOf(failures));
            }
        }
        return new ReadResult(result, List.copyOf(failures));
    }

    private static void checkInterrupted() {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("ERP同步已停止");
        }
    }

    private static Map<String, Object> query(String form, String fields, String filter, String order, int limit) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("FormId", form);
        query.put("FieldKeys", fields);
        query.put("FilterString", filter);
        query.put("OrderString", order);
        query.put("StartRow", 0);
        query.put("Limit", limit);
        return query;
    }

    private static JsonNode array(JsonNode value) {
        if (value == null || !value.isArray()) throw new IllegalStateException("Kingdee query is not an array");
        return value;
    }

    private static String requiredVersion(JsonNode value) {
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalStateException("Kingdee FModifyDate must be nonblank text");
        }
        return value.asText();
    }

    private static long positiveId(JsonNode value) {
        long id = Long.parseLong(value.asText());
        if (id <= 0) throw new IllegalStateException("Kingdee source ID must be positive");
        return id;
    }
}
