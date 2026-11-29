package cn.iocoder.yudao.module.erp.service.stock.sync;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeIncrementalQuerySpec;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncFailures;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_REQUEST_FAIL;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID;

@Component
@RequiredArgsConstructor
public class ErpKingdeeStockMoveClientImpl implements ErpKingdeeStockMoveClient {

    @Resource
    private ErpKingdeeSyncItemExecutor syncItemExecutor;

    private static final String FORM_ID = "STK_TransferDirect";
    private static final String AUTH_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
    private static final String QUERY_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
    private static final int PAGE_LIMIT = 1000;
    private static final String MODIFY_TIME_FIELD = "FModifyDate";
    private static final String FIELD_KEYS = String.join(",",
            "FID",
            "FBillNo",
            "FDate",
            "FDocumentStatus",
            "FTransferDirect",
            "FBizType",
            "FNote",
            "FBillEntry_FEntryID",
            "FMaterialId.FNumber",
            "FMaterialId.FName",
            "FMaterialId.FSpecification",
            "FUnitID.FName",
            "FQty",
            "FSrcStockId.FNumber",
            "FSrcStockId.FName",
            "FDestStockId.FNumber",
            "FDestStockId.FName",
            "FSrcStockLocId",
            "FDestStockLocId",
            "FLot.FNumber");
    private static final String INCREMENTAL_FIELD_KEYS = FIELD_KEYS + "," + MODIFY_TIME_FIELD;
    private static final int FIELD_COUNT = 20;
    private static final int INCREMENTAL_FIELD_COUNT = 21;
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Qualifier("erpKingdeeRestTemplate")
    private final RestTemplate restTemplate;

    @Override
    public List<ErpKingdeeStockMove> fetchStockMoves(ErpKingdeeProperties properties) {
        properties.validateBaseConfig();
        String cookieHeader = login(properties);
        int startRow = 0;
        var snapshot = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
        while (true) {
            int pageLimit = PAGE_LIMIT;
            JsonNode rows = executeBillQuery(properties, cookieHeader, startRow, pageLimit);
            if (!rows.isArray()) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_TransferDirect response is not an array");
            }
            if (rows.isEmpty()) {
                break;
            }
            snapshot.addAll((com.fasterxml.jackson.databind.node.ArrayNode) rows);
            if (rows.size() < pageLimit) {
                break;
            }
            startRow += rows.size();
        }
        return parseSnapshot(snapshot, false);
    }

    @Override
    public List<ErpKingdeeStockMove> fetchStockMovesModifiedBetween(ErpKingdeeProperties properties,
                                                                    LocalDateTime windowStart,
                                                                    LocalDateTime windowEnd) {
        properties.validateBaseConfig();
        String cookieHeader = login(properties);
        int startRow = 0;
        var snapshot = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
        while (true) {
            JsonNode rows = executeIncrementalBillQuery(properties, cookieHeader, windowStart, windowEnd, startRow);
            if (!rows.isArray()) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_TransferDirect response is not an array");
            }
            if (rows.isEmpty()) {
                break;
            }
            snapshot.addAll((com.fasterxml.jackson.databind.node.ArrayNode) rows);
            if (rows.size() < PAGE_LIMIT) {
                break;
            }
            startRow += rows.size();
        }
        return parseSnapshot(snapshot, true);
    }

    private List<ErpKingdeeStockMove> parseSnapshot(JsonNode rows, boolean incremental) {
        Map<String, com.fasterxml.jackson.databind.node.ArrayNode> groups = new LinkedHashMap<>();
        Map<String, JsonNode> identities = new HashMap<>();
        for (JsonNode row : rows) {
            if (!row.isArray() || row.size() != (incremental ? INCREMENTAL_FIELD_COUNT : FIELD_COUNT))
                throw new IllegalStateException("STK_TransferDirect row field count mismatch");
            if (incremental) parseDateTime(requiredText(row, 20, MODIFY_TIME_FIELD), MODIFY_TIME_FIELD);
            String fid = requiredText(row, 0, "FID");
            String entry = requiredText(row, 7, "FBillEntry_FEntryID");
            JsonNode previous = identities.putIfAbsent(fid + "|" + entry, row);
            if (previous != null && !previous.equals(row)) throw new IllegalStateException(
                    "STK_TransferDirect conflicting duplicate entry: FID=" + fid + ", FEntryID=" + entry);
            groups.computeIfAbsent(fid, key -> com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode()).add(row);
        }
        List<ErpKingdeeStockMove> result = new ArrayList<>();
        for (var group : groups.entrySet()) {
            Map<String, ErpKingdeeStockMove> moves = new LinkedHashMap<>();
            try {
                addRowsToMoves(group.getValue(), moves, new HashMap<>(), incremental);
            } catch (RuntimeException error) {
                if (!ErpKingdeeSyncFailures.isRecordFailure(error)) throw error;
                syncItemExecutor.rejectRead(group.getKey(), optionalText(group.getValue().get(0), 1), "parse", error);
                continue;
            }
            result.addAll(moves.values());
        }
        return result;
    }

    @Override
    public void streamMoves(ErpKingdeeProperties properties, LocalDateTime start, LocalDateTime end,
                                   String afterFid, java.util.function.Consumer<ErpKingdeeStockMove> sink) {
        properties.validateBaseConfig();
        java.util.Objects.requireNonNull(end, "stock move sync requires a fixed upper bound");
        if (afterFid != null && !afterFid.matches("[1-9][0-9]*")) throw new IllegalStateException("Invalid stock move cursor");
        String session = login(properties);
        int limit = PAGE_LIMIT;
        if (limit < 1) throw new IllegalStateException("Invalid stock move query limit");
        String approved = "(FBillNo <> '')";
        Map<String, Object> scope = start == null ? Map.of("FormId", FORM_ID,
                "FieldKeys", "FID,FModifyDate", "FilterString", approved + " and FModifyDate < '"
                        + end.format(DATE_TIME_FORMATTER) + "'", "StartRow", 0)
                : ErpKingdeeIncrementalQuerySpec.builder().formId(FORM_ID)
                        .fieldKeys("FID,FModifyDate").baseFilter(approved).limit(limit).build().toQuery(start, end);
        long cursor = afterFid == null ? 0 : Long.parseLong(afterFid);
        while (true) {
            var doc = cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeOrderWindowReader.readAfter(scope, limit, FORM_ID,
                    approved, INCREMENTAL_FIELD_KEYS, "FBillEntry_FEntryID", 7, 20,
                    query -> postQuery(properties, session, query, FORM_ID), true, cursor, true);
            if (!doc.failures().isEmpty()) {
                var failure = doc.failures().get(0);
                syncItemExecutor.rejectReadAndAdvance(failure.fid(), null, "read",
                        new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException(
                                "stock move changed during read", failure.cause()));
                cursor = Long.parseLong(failure.fid());
                continue;
            }
            if (doc.rows().isEmpty()) return;
            String fid = requiredText(doc.rows().get(0), 0, "FID");
            Map<String, ErpKingdeeStockMove> moves = new LinkedHashMap<>();
            try {
                addRowsToMoves(doc.rows(), moves, new HashMap<>(), true);
            } catch (RuntimeException error) {
                if (!ErpKingdeeSyncFailures.isRecordFailure(error)) throw error;
                syncItemExecutor.rejectReadAndAdvance(fid, optionalText(doc.rows().get(0), 1), "parse", error);
                cursor = Long.parseLong(fid);
                continue;
            }
            sink.accept(moves.get(fid));
            cursor = Long.parseLong(fid);
        }
    }

    private String login(ErpKingdeeProperties properties) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("acctID", properties.getAcctId());
        form.put("username", properties.getUsername());
        form.put("password", properties.getPassword());
        form.put("lcid", String.valueOf(properties.getLcid()));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), AUTH_SERVICE),
                new HttpEntity<>(toFormUrlEncodedBody(form), buildFormHeaders(null)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), "ValidateUser response");
        if (!isLoginSuccess(responseJson)) {
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL, responseJson.toString());
        }
        List<String> cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        if (cookies == null || cookies.isEmpty()) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "ValidateUser response missing Set-Cookie");
        }
        return cookies.stream()
                .map(cookie -> StrUtil.subBefore(cookie, ";", false))
                .collect(Collectors.joining("; "));
    }

    private JsonNode executeBillQuery(ErpKingdeeProperties properties,
                                      String cookieHeader,
                                      int startRow,
                                      int limit) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("FormId", FORM_ID);
        query.put("FieldKeys", FIELD_KEYS);
        query.put("FilterString", "(FBillNo <> '')");
        // Full scans must not reorder earlier pages when an ERP bill is modified during the scan.
        query.put("OrderString", "FID ASC,FBillEntry_FEntryID ASC");
        query.put("StartRow", startRow);
        query.put("Limit", limit);
        return postQuery(properties, cookieHeader, query, "STK_TransferDirect ExecuteBillQuery response");
    }

    private JsonNode executeIncrementalBillQuery(ErpKingdeeProperties properties,
                                                 String cookieHeader,
                                                 LocalDateTime windowStart,
                                                 LocalDateTime windowEnd,
                                                 int startRow) {
        ErpKingdeeIncrementalQuerySpec spec = ErpKingdeeIncrementalQuerySpec.builder()
                .formId(FORM_ID)
                .fieldKeys(INCREMENTAL_FIELD_KEYS)
                .baseFilter("(FBillNo <> '')")
                .modifyTimeField(MODIFY_TIME_FIELD)
                .startRow(startRow)
                .limit(PAGE_LIMIT)
                .build();
        var query = spec.toQuery(windowStart, windowEnd);
        query.put("OrderString", "FModifyDate ASC,FID ASC,FBillEntry_FEntryID ASC");
        return postQuery(properties, cookieHeader, query,
                "STK_TransferDirect incremental ExecuteBillQuery response");
    }

    private JsonNode postQuery(ErpKingdeeProperties properties,
                               String cookieHeader,
                               Map<String, Object> query,
                               String label) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(query));
        long started = System.nanoTime();
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), label);
        if (responseJson.isObject()) {
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL, responseJson.toString());
        }
        org.slf4j.LoggerFactory.getLogger(ErpKingdeeStockMoveClientImpl.class).info(
                "STK_TransferDirect page received: startRow={}, limit={}, rows={}, elapsedMs={}",
                query.get("StartRow"), query.get("Limit"), responseJson.size(),
                (System.nanoTime() - started) / 1_000_000);
        return responseJson;
    }

    private void addRowsToMoves(JsonNode rows, Map<String, ErpKingdeeStockMove> moveMap,
                               Map<String, ErpKingdeeStockMove.Line> lineMap, boolean incremental) {
        for (JsonNode row : rows) {
            int expectedFieldCount = incremental ? INCREMENTAL_FIELD_COUNT : FIELD_COUNT;
            if (!row.isArray() || row.size() < expectedFieldCount) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                        "STK_TransferDirect row field count mismatch");
            }
            String fid = requiredText(row, 0, "FID");
            ErpKingdeeStockMove move = moveMap.computeIfAbsent(fid, key -> buildMove(row));
            if (incremental && move.getSourceModifyTime() == null) {
                move.setSourceModifyTime(parseDateTime(requiredText(row, 20, MODIFY_TIME_FIELD), MODIFY_TIME_FIELD));
            }
            ErpKingdeeStockMove.Line line = buildLine(row);
            ErpKingdeeStockMove.Line previous = lineMap.putIfAbsent(fid + "|" + line.getEntryId(), line);
            if (previous == null) {
                move.getLines().add(line);
            } else if (!previous.equals(line)) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                        "STK_TransferDirect conflicting duplicate entry: FID=" + fid
                                + ", FEntryID=" + line.getEntryId());
            } else {
                org.slf4j.LoggerFactory.getLogger(ErpKingdeeStockMoveClientImpl.class).warn(
                        "STK_TransferDirect repeated identical entry: FID={}, FEntryID={}", fid, line.getEntryId());
            }
        }
    }

    private ErpKingdeeStockMove buildMove(JsonNode row) {
        ErpKingdeeStockMove move = new ErpKingdeeStockMove();
        move.setFid(requiredText(row, 0, "FID"));
        move.setBillNo(requiredText(row, 1, "FBillNo"));
        move.setBillDate(parseDateTime(optionalText(row, 2), "FDate"));
        move.setDocumentStatus(optionalText(row, 3));
        move.setTransferDirect(optionalText(row, 4));
        move.setTransferBizType(optionalText(row, 5));
        move.setRemark(optionalText(row, 6));
        return move;
    }

    private ErpKingdeeStockMove.Line buildLine(JsonNode row) {
        ErpKingdeeStockMove.Line line = new ErpKingdeeStockMove.Line();
        line.setEntryId(requiredText(row, 7, "FBillEntry_FEntryID"));
        line.setMaterialNumber(requiredText(row, 8, "FMaterialId.FNumber"));
        line.setMaterialName(requiredText(row, 9, "FMaterialId.FName"));
        line.setMaterialSpecification(optionalText(row, 10));
        line.setUnitName(optionalText(row, 11));
        line.setQuantity(parseDecimal(requiredText(row, 12, "FQty"), "FQty"));
        line.setFromWarehouseNumber(optionalText(row, 13));
        line.setFromWarehouseName(optionalText(row, 14));
        line.setToWarehouseNumber(optionalText(row, 15));
        line.setToWarehouseName(optionalText(row, 16));
        line.setFromStockLocation(optionalText(row, 17));
        line.setToStockLocation(optionalText(row, 18));
        line.setLotNumber(optionalText(row, 19));
        return line;
    }

    private HttpHeaders buildFormHeaders(String cookieHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/x-www-form-urlencoded;charset=UTF-8"));
        if (StrUtil.isNotBlank(cookieHeader)) {
            headers.set(HttpHeaders.COOKIE, cookieHeader);
        }
        return headers;
    }

    private String buildServiceUrl(String baseUrl, String serviceName) {
        String normalizedBaseUrl = StrUtil.removeSuffix(baseUrl.trim(), "/");
        if (!StrUtil.endWithIgnoreCase(normalizedBaseUrl, "/K3Cloud")) {
            normalizedBaseUrl += "/K3Cloud";
        }
        return normalizedBaseUrl + "/" + serviceName;
    }

    private JsonNode parseJson(String body, String label) {
        try {
            return JsonUtils.parseTree(body);
        } catch (RuntimeException ex) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, label + " is not valid JSON");
        }
    }

    private boolean isLoginSuccess(JsonNode responseJson) {
        return responseJson.path("LoginResultType").asInt() == 1
                || responseJson.path("IsSuccessByAPI").asBoolean(false);
    }

    private String toFormUrlEncodedBody(Map<String, String> form) {
        return form.entrySet().stream()
                .map(entry -> encodeFormItem(entry.getKey()) + "=" + encodeFormItem(entry.getValue()))
                .collect(Collectors.joining("&"));
    }

    private String encodeFormItem(String value) {
        return URLEncoder.encode(StrUtil.nullToEmpty(value), StandardCharsets.UTF_8);
    }

    private String requiredText(JsonNode row, int index, String fieldName) {
        String value = optionalText(row, index);
        if (StrUtil.isBlank(value)) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, fieldName + " is blank");
        }
        return value;
    }

    private String optionalText(JsonNode row, int index) {
        JsonNode value = row.get(index);
        return value == null || value.isNull() ? "" : value.asText();
    }

    private BigDecimal parseDecimal(String text, String fieldName) {
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ex) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, fieldName + " is not a decimal");
        }
    }

    private LocalDateTime parseDateTime(String value, String fieldName) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        try {
            return LocalDateTime.parse(value, DATE_TIME_FORMATTER);
        } catch (DateTimeParseException ex) {
            try {
                return LocalDateTime.parse(value);
            } catch (DateTimeParseException ignored) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, fieldName + " is invalid");
            }
        }
    }

}
