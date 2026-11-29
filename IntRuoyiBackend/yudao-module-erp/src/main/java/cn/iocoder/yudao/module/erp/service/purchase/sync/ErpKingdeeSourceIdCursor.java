package cn.iocoder.yudao.module.erp.service.purchase.sync;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

/** Immutable source identity pagination; window membership may change between requests. */
final class ErpKingdeeSourceIdCursor {
    private ErpKingdeeSourceIdCursor() { }

    static Map<String, Object> query(Map<String, Object> query, String idField, String sourceId) {
        if (sourceId != null) {
            query.put("FilterString", "(" + query.get("FilterString") + ") and " + idField + " > '"
                    + sourceId.replace("'", "''") + "'");
        }
        query.put("OrderString", idField + " ASC");
        query.put("StartRow", 0);
        return query;
    }

    static String advance(JsonNode row, int index, String previous) {
        if (!row.isArray() || row.size() <= index || row.get(index).isNull()
                || !row.get(index).isValueNode() || row.get(index).asText().isBlank()) {
            throw new IllegalStateException("Kingdee source ID is missing or invalid");
        }
        String id = row.get(index).asText();
        if (id.equals(previous)) {
            throw new IllegalStateException("Kingdee source ID did not advance");
        }
        return id;
    }
}
