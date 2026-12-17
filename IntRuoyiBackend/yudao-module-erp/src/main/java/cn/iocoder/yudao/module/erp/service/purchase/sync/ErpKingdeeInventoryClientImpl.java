package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_REQUEST_FAIL;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ErpKingdeeInventoryClientImpl implements ErpKingdeeInventoryClient {

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    private static final String AUTH_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
    private static final String QUERY_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
    private static final int PAGE_LIMIT = 1000;
    private static final int MAX_QUERY_ATTEMPTS = 3;
    private static final String FIELD_KEYS = String.join(",",
            "FMATERIALID.FNumber",
            "FMATERIALID.FName",
            "FMATERIALID.FSpecification",
            "FBaseQty",
            "FStockId.FNumber",
            "FStockId.FName",
            "FLOT.FNumber",
            "FBaseUnitId.FName",
            "FStockOrgId.FNumber",
            "FStockOrgId.FName");
    private static final String MODIFY_TIME_FIELD = "FUpdateTime";
    private static final String INCREMENTAL_FIELD_KEYS = FIELD_KEYS + "," + MODIFY_TIME_FIELD;
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Qualifier("erpKingdeeRestTemplate")
    private final RestTemplate restTemplate;

    @Override
    public List<ErpKingdeeInventoryRow> fetchInventoryRows(ErpKingdeeProperties properties) {
        properties.validateBaseConfig();
        String cookieHeader = login(properties);
        int startRow = 0;
        List<ErpKingdeeInventoryRow> rows = new ArrayList<>();
        while (true) {
            JsonNode responseRows = executeBillQuery(properties, cookieHeader, startRow);
            if (!responseRows.isArray()) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_Inventory response is not an array");
            }
            if (responseRows.isEmpty()) {
                break;
            }
            for (JsonNode row : responseRows) {
                rows.add(readRow(row, false));
            }
            if (responseRows.size() < PAGE_LIMIT) {
                break;
            }
            startRow += PAGE_LIMIT;
        }
        return rows;
    }

    @Override
    public List<ErpKingdeeInventoryRow> fetchInventoryRowsModifiedBetween(ErpKingdeeProperties properties,
                                                                          LocalDateTime windowStart,
                                                                          LocalDateTime windowEnd) {
        return fetchInventoryRowsModifiedBetween(properties, windowStart, windowEnd, true);
    }

    @Override
    public List<ErpKingdeeInventoryRow> fetchInventoryRowsModifiedBetweenForSnapshot(ErpKingdeeProperties properties,
                                                                          LocalDateTime windowStart,
                                                                          LocalDateTime windowEnd) {
        return fetchInventoryRowsModifiedBetween(properties, windowStart, windowEnd, false);
    }

    private List<ErpKingdeeInventoryRow> fetchInventoryRowsModifiedBetween(ErpKingdeeProperties properties, LocalDateTime windowStart, LocalDateTime windowEnd, boolean reportReadFailure) {
        properties.validateBaseConfig();
        String cookieHeader = login(properties);
        String sourceId = null;
        java.util.Set<String> seenSourceIds = new java.util.HashSet<>();
        List<ErpKingdeeInventoryRow> rows = new ArrayList<>();
        while (true) {
            JsonNode responseRows = executeIncrementalBillQuery(properties, cookieHeader, windowStart, windowEnd,
                    sourceId);
            if (!responseRows.isArray()) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_Inventory response is not an array");
            }
            if (responseRows.isEmpty()) {
                break;
            }
            for (JsonNode row : responseRows) {
                sourceId = ErpKingdeeSourceIdCursor.advance(row, 11, sourceId);
                if (!seenSourceIds.add(sourceId)) throw new IllegalStateException("Kingdee source ID repeated");
                rows.add(readRow(row, true, reportReadFailure));
            }

        }
        return rows;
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

    @Override
    public List<ErpKingdeeInventoryRow> fetchInventoryGroup(ErpKingdeeProperties properties,
            String materialNumber, String stockOrgNumber, String warehouseNumber) {
        return fetchInventoryGroup(properties, materialNumber, stockOrgNumber, warehouseNumber, true);
    }

    @Override
    public List<ErpKingdeeInventoryRow> fetchInventoryGroupForSnapshot(ErpKingdeeProperties properties,
            String materialNumber, String stockOrgNumber, String warehouseNumber) {
        return fetchInventoryGroup(properties, materialNumber, stockOrgNumber, warehouseNumber, false);
    }

    private List<ErpKingdeeInventoryRow> fetchInventoryGroup(ErpKingdeeProperties properties, String materialNumber, String stockOrgNumber, String warehouseNumber, boolean reportReadFailure) {
        properties.validateBaseConfig();
        for (String key : List.of(materialNumber, stockOrgNumber, warehouseNumber)) {
            if (StrUtil.isBlank(key) || key.contains("'")) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "invalid inventory group key");
            }
        }
        String filter = "FMATERIALID.FNumber = '" + materialNumber + "' and FStockOrgId.FNumber = '"
                + stockOrgNumber + "' and FStockId.FNumber = '" + warehouseNumber + "'";
        String cookie = login(properties);
        List<ErpKingdeeInventoryRow> result = new ArrayList<>();
        int offset = 0;
        while (true) {
            JsonNode rows = executeBillQuery(properties, cookie, offset, filter);
            if (!rows.isArray()) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_Inventory response is not an array");
            }
            if (rows.isEmpty()) { break; }
            for (JsonNode row : rows) { result.add(readRow(row, false, reportReadFailure)); }
            offset += rows.size();
        }
        return result;
    }

    private JsonNode executeBillQuery(ErpKingdeeProperties properties, String cookieHeader, int startRow) {
        return executeBillQuery(properties, cookieHeader, startRow, "");
    }

    private JsonNode executeBillQuery(ErpKingdeeProperties properties, String cookieHeader, int startRow,
                                      String filter) {
        return executeBillQuery(properties, cookieHeader, startRow, filter, FIELD_KEYS);
    }

    private JsonNode executeBillQuery(ErpKingdeeProperties properties, String cookieHeader, int startRow,
                                      String filter, String fieldKeys) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("FormId", ErpKingdeeInventoryRow.FORM_ID);
        query.put("FieldKeys", fieldKeys);
        query.put("FilterString", filter);
        query.put("OrderString", "FID DESC");
        query.put("StartRow", startRow);
        query.put("Limit", PAGE_LIMIT);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(query));
        return executeInventoryQuery(properties, cookieHeader, body,
                "STK_Inventory ExecuteBillQuery response", "startRow=" + startRow);
    }

    private JsonNode executeIncrementalBillQuery(ErpKingdeeProperties properties,
                                                 String cookieHeader,
                                                 LocalDateTime windowStart,
                                                 LocalDateTime windowEnd,
                                                 String sourceId) {
        ErpKingdeeIncrementalQuerySpec spec = ErpKingdeeIncrementalQuerySpec.builder()
                .formId(ErpKingdeeInventoryRow.FORM_ID)
                .fieldKeys(INCREMENTAL_FIELD_KEYS + ",FID")
                .modifyTimeField(MODIFY_TIME_FIELD)
                .startRow(0)
                .limit(PAGE_LIMIT)
                .build();

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(ErpKingdeeSourceIdCursor.query(spec.toQuery(windowStart, windowEnd), "FID", sourceId)));
        return executeInventoryQuery(properties, cookieHeader, body,
                "STK_Inventory incremental ExecuteBillQuery response", "sourceId=" + sourceId);
    }

    private JsonNode executeInventoryQuery(ErpKingdeeProperties properties, String cookieHeader,
                                           MultiValueMap<String, String> body, String responseContext,
                                           String queryContext) {
        for (int attempt = 1; ; attempt++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("ERP 库存查询已中断");
            }
            ResponseEntity<String> response = restTemplate.postForEntity(
                    buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                    new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                    String.class);
            JsonNode responseJson = parseJson(response.getBody(), responseContext);
            JsonNode error = responseJson.isObject() ? responseJson
                    : responseJson.path(0).path(0).path("Result").path("ResponseStatus");
            if (!responseJson.isObject() && error.path("IsSuccess").asBoolean(true)) {
                return responseJson;
            }
            if (attempt >= MAX_QUERY_ATTEMPTS || !isDeadlockVictim(error)) {
                throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL, error.toString());
            }
            log.warn("STK_Inventory ExecuteBillQuery deadlock victim: {}, attempt={}/{}; retrying same query",
                    queryContext, attempt, MAX_QUERY_ATTEMPTS);
            waitBeforeRetry(attempt);
        }
    }

    private boolean isDeadlockVictim(JsonNode error) {
        // Only retry an explicit failed query. Inventory values are never error messages.
        JsonNode errors = error.path("Errors");
        if (!error.path("IsSuccess").isBoolean() || error.path("IsSuccess").asBoolean()
                || !errors.isArray() || errors.isEmpty()) {
            return false;
        }
        for (JsonNode detail : errors) {
            String message = detail.path("Message").asText("").toLowerCase(Locale.ROOT);
            if (!(message.contains("死锁") && message.contains("牺牲品"))
                    && !message.contains("deadlock victim")
                    && !(message.contains("deadlocked") && message.contains("victim"))) {
                return false;
            }
        }
        return true;
    }

    void waitBeforeRetry(int failedAttempt) {
        try {
            Thread.sleep(failedAttempt == 1 ? 5_000L : 15_000L);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            var cancelled = new java.util.concurrent.CancellationException("ERP 库存查询重试被中断");
            cancelled.initCause(interrupted);
            throw cancelled;
        }
    }

    private ErpKingdeeInventoryRow readRow(JsonNode row, boolean incremental) { return readRow(row, incremental, true); }

    private ErpKingdeeInventoryRow readRow(JsonNode row, boolean incremental, boolean reportReadFailure) {
        if (!row.isArray() || row.size() < (incremental ? 11 : 10))
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_Inventory row field count mismatch");
        String material = requiredText(row, 0, "FMATERIALID.FNumber");
        String warehouse = requiredText(row, 4, "FStockId.FNumber");
        String org = requiredText(row, 8, "FStockOrgId.FNumber");
        String key = org + "|" + warehouse + "|" + material + "|" + optionalText(row, 6);
        LocalDateTime modifyTime = incremental
                ? parseDateTime(requiredText(row, 10, MODIFY_TIME_FIELD), MODIFY_TIME_FIELD) : null;
        try {
            ErpKingdeeInventoryRow parsed = buildRow(row);
            parsed.setSourceModifyTime(modifyTime);
            return parsed;
        } catch (RuntimeException error) {
            if (!cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncFailures.isRecordFailure(error)) throw error;
            if (reportReadFailure) itemExecutor.rejectRead(key, material, "INVENTORY_READ",
                    new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException(error.getMessage(), error));
            ErpKingdeeInventoryRow invalid = new ErpKingdeeInventoryRow();
            invalid.setSourceReadFailure(error.getMessage());
            invalid.setMaterialNumber(material);
            invalid.setWarehouseNumber(warehouse);
            invalid.setStockOrgNumber(org);
            invalid.setLotNumber(optionalText(row, 6));
            return invalid;
        }
    }

    private ErpKingdeeInventoryRow buildRow(JsonNode row) {
        if (!row.isArray() || row.size() < 10) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_Inventory row field count mismatch");
        }
        ErpKingdeeInventoryRow inventoryRow = new ErpKingdeeInventoryRow();
        inventoryRow.setMaterialNumber(requiredText(row, 0, "FMATERIALID.FNumber"));
        inventoryRow.setMaterialName(requiredText(row, 1, "FMATERIALID.FName"));
        inventoryRow.setMaterialSpecification(optionalText(row, 2));
        inventoryRow.setQuantity(parseDecimal(requiredText(row, 3, "FBaseQty"), "FBaseQty"));
        inventoryRow.setWarehouseNumber(requiredText(row, 4, "FStockId.FNumber"));
        inventoryRow.setWarehouseName(requiredText(row, 5, "FStockId.FName"));
        inventoryRow.setLotNumber(optionalText(row, 6));
        inventoryRow.setUnitName(optionalText(row, 7));
        inventoryRow.setStockOrgNumber(requiredText(row, 8, "FStockOrgId.FNumber"));
        inventoryRow.setStockOrgName(requiredText(row, 9, "FStockOrgId.FName"));
        return inventoryRow;
    }

    private ErpKingdeeInventoryRow buildIncrementalRow(JsonNode row) {
        if (!row.isArray() || row.size() < 11) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "STK_Inventory incremental row field count mismatch");
        }
        ErpKingdeeInventoryRow inventoryRow = buildRow(row);
        inventoryRow.setSourceModifyTime(parseDateTime(requiredText(row, 10, MODIFY_TIME_FIELD), MODIFY_TIME_FIELD));
        return inventoryRow;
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


    @Override
    public List<ErpKingdeeInventoryRow> fetchInventoryRowsByCode(ErpKingdeeProperties properties, String code) {
        properties.validateBaseConfig();
        String cookie = login(properties);
        String filter = "FMATERIALID.FNumber = '" + code.replace("'", "''") + "'";
        List<ErpKingdeeInventoryRow> result = new ArrayList<>();
        int offset = 0;
        while (true) {
            JsonNode rows = executeBillQuery(properties, cookie, offset, filter, INCREMENTAL_FIELD_KEYS);
            if (!rows.isArray()) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "STK_Inventory response is not an array");
            }
            for (JsonNode row : rows) { result.add(readRow(row, true)); }
            if (rows.size() < PAGE_LIMIT) { break; }
            offset += rows.size();
        }
        return result;
    }
}
