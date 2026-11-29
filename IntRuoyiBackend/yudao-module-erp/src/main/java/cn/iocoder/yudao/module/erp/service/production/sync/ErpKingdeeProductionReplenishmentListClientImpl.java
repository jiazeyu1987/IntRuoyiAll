package cn.iocoder.yudao.module.erp.service.production.sync;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeIncrementalQuerySpec;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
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
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PRODUCTION_REPLENISHMENT_LIST_REQUEST_FAIL;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID;

@Component
@RequiredArgsConstructor
public class ErpKingdeeProductionReplenishmentListClientImpl implements ErpKingdeeProductionReplenishmentListClient {

    private static final String FORM_ID = "PRD_FeedMtrl";
    private static final String AUTH_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
    private static final String QUERY_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
    private static final int FULL_QUERY_PAGE_LIMIT = 200;
    private static final int FULL_QUERY_CHUNK_DAYS = 7;
    private static final int INCREMENTAL_QUERY_PAGE_LIMIT = 1000;
    private static final String MODIFY_TIME_FIELD = "FModifyDate";
    private static final String FIELD_KEYS = String.join(",",
            "FID",
            "FBillNo",
            "FDate",
            "FDocumentStatus",
            "FStockOrgId.FNumber",
            "FStockOrgId.FName",
            "FPrdOrgId.FNumber",
            "FPrdOrgId.FName",
            "FOwnerId0.FNumber",
            "FOwnerId0.FName",
            "FDescription",
            "FEntity_FEntryID",
            "FMaterialId.FNumber",
            "FMaterialId.FName",
            "FMaterialId.FSpecification",
            "FUnitID.FName",
            "FActualQty",
            "FBaseActualQty",
            "FAppQty",
            "FStockId.FNumber",
            "FStockId.FName",
            "FStockLocId.FF100002.FNumber",
            "FStockLocId.FF100002.FName",
            "FLot.FNumber",
            "FMoBillNo",
            "FMoEntrySeq",
            "FPPBomBillNo",
            "FEntryWorkShopId.FNumber",
            "FEntryWorkShopId.FName",
            "FStockStatusId.FNumber",
            "FStockStatusId.FName",
            "FPPBomEntryId");
    private static final String INCREMENTAL_FIELD_KEYS = FIELD_KEYS + "," + MODIFY_TIME_FIELD;
    private static final int FIELD_COUNT = 32;
    private static final int INCREMENTAL_FIELD_COUNT = 33;
    private static final List<DateTimeFormatter> DATE_TIME_FORMATTERS = Arrays.asList(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/M/d H:mm:ss"),
            DateTimeFormatter.ofPattern("M/d/yyyy H:mm:ss"));

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    @Qualifier("erpKingdeeRestTemplate")
    private final RestTemplate restTemplate;

    @Override
    public void forEachAfter(ErpKingdeeProperties properties, LocalDateTime start, LocalDateTime end, boolean recent,
                      long cursor, java.util.function.Consumer<ErpKingdeeProductionReplenishmentList> consume) {
        properties.validateBaseConfig();
        validateWindow(start, end);
        String cookie = login(properties);
        String base = "(FBillNo <> '')";
        Map<String, Object> discovery = new LinkedHashMap<>();
        if (recent) {
            discovery = ErpKingdeeIncrementalQuerySpec.builder().formId(FORM_ID).fieldKeys("FID,FModifyDate")
                    .baseFilter(base).modifyTimeField(MODIFY_TIME_FIELD).limit(1).build().toQuery(start, end);
        } else {
            discovery.put("FormId", FORM_ID);
            discovery.put("FieldKeys", "FID,FModifyDate");
            discovery.put("StartRow", 0);
            discovery.put("FilterString", base + " and (FDate >= '" + start.toLocalDate()
                    + "' and FDate < '" + end.toLocalDate().plusDays(1) + "')");
        }
        while (true) {
            var read = cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeOrderWindowReader.readAfter(
                    discovery, INCREMENTAL_QUERY_PAGE_LIMIT, FORM_ID, base, INCREMENTAL_FIELD_KEYS,
                    "FEntity_FEntryID", 11, 32, q -> postQuery(properties, cookie, q, FORM_ID), true, cursor, true);
            if (!read.failures().isEmpty()) {
                var failure = read.failures().get(0);
                itemExecutor.rejectReadAndAdvance(failure.fid(), null, "READ",
                        new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("Source document changed", failure.cause()));
                cursor = Long.parseLong(failure.fid());
                continue;
            }
            if (read.rows().isEmpty()) return;
            Map<String, ErpKingdeeProductionReplenishmentList> result = new LinkedHashMap<>();
            addRows(read.rows(), result, true, true);
            resolveMaterialLines(properties, cookie, result);
            result.values().stream().filter(java.util.Objects::nonNull).forEach(consume);
            cursor = Long.parseLong(read.rows().get(0).path(0).asText());
        }
    }

    @Override
    public List<ErpKingdeeProductionReplenishmentList> fetchProductionReplenishmentLists(
            ErpKingdeeProperties properties, LocalDateTime windowStart, LocalDateTime windowEnd) {
        properties.validateBaseConfig();
        validateWindow(windowStart, windowEnd);
        String cookieHeader = login(properties);
        LocalDate endDateExclusive = windowEnd.toLocalDate().plusDays(1);
        Map<String, ErpKingdeeProductionReplenishmentList> result = new LinkedHashMap<>();
        LocalDate chunkStart = windowStart.toLocalDate();
        while (chunkStart.isBefore(endDateExclusive)) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException("同步任务已停止");
            LocalDate chunkEndExclusive = windowStart.getYear() == 1970 ? endDateExclusive
                    : chunkStart.plusDays(FULL_QUERY_CHUNK_DAYS);
            if (chunkEndExclusive.isAfter(endDateExclusive)) {
                chunkEndExclusive = endDateExclusive;
            }
            fetchFullChunk(properties, cookieHeader, chunkStart, chunkEndExclusive, result);
            chunkStart = chunkEndExclusive;
        }
        resolveMaterialLines(properties, cookieHeader, result);
        return result.values().stream().filter(java.util.Objects::nonNull).collect(Collectors.toList());
    }

    private void resolveMaterialLines(ErpKingdeeProperties properties, String cookieHeader, Map<String, ErpKingdeeProductionReplenishmentList> result) {
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        for (var order : result.values()) {
            if (order == null) continue;
            for (var line : order.getLines()) {
                String id = line.getProductionMaterialListEntryId();
                if (id != null && !id.isBlank() && !"0".equals(id)) { ids.add(id); }
            }
        }
        var sequences = new ErpKingdeeProductionMaterialLineResolver(restTemplate).resolve(properties, cookieHeader, ids);
        for (var order : result.values()) {
            if (order == null) continue;
            for (var line : order.getLines()) {
                line.setProductionMaterialListLineNo(sequences.get(line.getProductionMaterialListEntryId()));
            }
        }
    }

    private void fetchFullChunk(ErpKingdeeProperties properties, String cookieHeader,
                                LocalDate chunkStart, LocalDate chunkEndExclusive,
                                Map<String, ErpKingdeeProductionReplenishmentList> result) {
        int startRow = 0;
        java.util.Set<String> seenPages = new java.util.HashSet<>();
        while (true) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException("同步任务已停止");
            JsonNode rows = executeBillQuery(
                    properties, cookieHeader, chunkStart, chunkEndExclusive,
                    startRow, FULL_QUERY_PAGE_LIMIT);
            validateRows(rows);
            if (!rows.isEmpty() && !seenPages.add(rows.toString())) {
                throw new IllegalStateException("ERP page cursor repeated a page");
            }
            if (rows.isEmpty()) {
                return;
            }
            addRows(rows, result, false);
            if (rows.size() < FULL_QUERY_PAGE_LIMIT) {
                return;
            }
            startRow += rows.size();
        }
    }

    @Override
    public List<ErpKingdeeProductionReplenishmentList> fetchProductionReplenishmentListsModifiedBetween(
            ErpKingdeeProperties properties, LocalDateTime windowStart, LocalDateTime windowEnd) {
        properties.validateBaseConfig();
        String cookieHeader = login(properties);
        int startRow = 0;
        java.util.Set<String> seenPages = new java.util.HashSet<>();
        Map<String, ErpKingdeeProductionReplenishmentList> result = new LinkedHashMap<>();
        while (true) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException("同步任务已停止");
            JsonNode rows = executeIncrementalBillQuery(
                    properties, cookieHeader, windowStart, windowEnd, startRow);
            validateRows(rows);
            if (!rows.isEmpty() && !seenPages.add(rows.toString())) {
                throw new IllegalStateException("ERP page cursor repeated a page");
            }
            if (rows.isEmpty()) {
                break;
            }
            addRows(rows, result, true);
            if (rows.size() < INCREMENTAL_QUERY_PAGE_LIMIT) {
                break;
            }
            startRow += rows.size();
        }
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        for (var order : result.values()) {
            if (order == null) continue;
            for (var line : order.getLines()) {
                String id = line.getProductionMaterialListEntryId();
                if (id != null && !id.isBlank() && !"0".equals(id)) { ids.add(id); }
            }
        }
        var sequences = new ErpKingdeeProductionMaterialLineResolver(restTemplate).resolve(properties, cookieHeader, ids);
        for (var order : result.values()) {
            if (order == null) continue;
            for (var line : order.getLines()) {
                line.setProductionMaterialListLineNo(sequences.get(line.getProductionMaterialListEntryId()));
            }
        }
        return result.values().stream().filter(java.util.Objects::nonNull).collect(Collectors.toList());
    }

    private String login(ErpKingdeeProperties properties) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("acctID", properties.getAcctId());
        form.put("username", properties.getUsername());
        form.put("password", properties.getPassword());
        form.put("lcid", String.valueOf(properties.getLcid()));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), AUTH_SERVICE),
                new HttpEntity<>(toFormUrlEncodedBody(form), buildFormHeaders(null)), String.class);
        JsonNode responseJson = parseJson(response.getBody(), "ValidateUser response");
        if (!isLoginSuccess(responseJson)) {
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_REQUEST_FAIL, responseJson.toString());
        }
        List<String> cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        if (cookies == null || cookies.isEmpty()) {
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                    "ValidateUser response missing Set-Cookie");
        }
        return cookies.stream()
                .map(cookie -> StrUtil.subBefore(cookie, ";", false))
                .collect(Collectors.joining("; "));
    }

    private JsonNode executeBillQuery(ErpKingdeeProperties properties, String cookieHeader,
                                      LocalDate startDate, LocalDate endDateExclusive,
                                      int startRow, int limit) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("FormId", FORM_ID);
        query.put("FieldKeys", FIELD_KEYS);
        query.put("FilterString",
                "(FBillNo <> '') and (FDate >= '" + startDate + "' and FDate < '" + endDateExclusive + "')");
        query.put("OrderString", "FModifyDate DESC,FID DESC");
        query.put("StartRow", startRow);
        query.put("Limit", limit);
        return postQuery(properties, cookieHeader, query, "PRD_FeedMtrl ExecuteBillQuery response");
    }

    private JsonNode executeIncrementalBillQuery(ErpKingdeeProperties properties, String cookieHeader,
                                                 LocalDateTime windowStart, LocalDateTime windowEnd,
                                                 int startRow) {
        ErpKingdeeIncrementalQuerySpec spec = ErpKingdeeIncrementalQuerySpec.builder()
                .formId(FORM_ID)
                .fieldKeys(INCREMENTAL_FIELD_KEYS)
                .baseFilter("(FBillNo <> '')")
                .modifyTimeField(MODIFY_TIME_FIELD)
                .startRow(startRow)
                .limit(INCREMENTAL_QUERY_PAGE_LIMIT)
                .build();
        return postQuery(properties, cookieHeader, spec.toQuery(windowStart, windowEnd),
                "PRD_FeedMtrl incremental ExecuteBillQuery response");
    }

    private JsonNode postQuery(ErpKingdeeProperties properties, String cookieHeader,
                               Map<String, Object> query, String label) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(query));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)), String.class);
        JsonNode responseJson = parseJson(response.getBody(), label);
        if (responseJson.isObject()) {
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_REQUEST_FAIL, responseJson.toString());
        }
        return responseJson;
    }

    private void validateWindow(LocalDateTime windowStart, LocalDateTime windowEnd) {
        if (windowStart == null) {
            throw new IllegalArgumentException("ERP production replenishment list full sync windowStart is null");
        }
        if (windowEnd == null || !windowEnd.isAfter(windowStart)) {
            throw new IllegalArgumentException(
                    "ERP production replenishment list full sync windowEnd must be after windowStart");
        }
    }

    private void validateRows(JsonNode rows) {
        if (!rows.isArray()) {
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                    "PRD_FeedMtrl response is not an array");
        }
        JsonNode nestedStatus = rows.path(0).path(0).path("Result").path("ResponseStatus");
        if (nestedStatus.isObject() && !nestedStatus.path("IsSuccess").asBoolean(true)) {
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_REQUEST_FAIL, nestedStatus.toString());
        }
    }

    private void addRows(JsonNode rows, Map<String, ErpKingdeeProductionReplenishmentList> result,
                         boolean incremental) {
        addRows(rows, result, incremental, false);
    }

    private void addRows(JsonNode rows, Map<String, ErpKingdeeProductionReplenishmentList> result,
                         boolean incremental, boolean checkpoint) {
        for (JsonNode row : rows) {
            int expected = incremental ? INCREMENTAL_FIELD_COUNT : FIELD_COUNT;
            if (!row.isArray() || row.size() < expected) {
                throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                        "PRD_FeedMtrl row field count mismatch");
            }
            String fid = requiredText(row, 0, "FID");
            String billNo = requiredText(row, 1, "FBillNo");
            if (result.get(fid) != null && !billNo.equals(result.get(fid).getBillNo())) {
                throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID, "FID has conflicting bill numbers");
            }
            if (result.containsKey(fid) && result.get(fid) == null) continue;
            try {

            ErpKingdeeProductionReplenishmentList replenishmentList =
                    result.computeIfAbsent(fid, ignored -> buildHeader(row));
            if (incremental && replenishmentList.getSourceModifyTime() == null) {
                replenishmentList.setSourceModifyTime(parseDateTime(
                        requiredText(row, 32, MODIFY_TIME_FIELD), MODIFY_TIME_FIELD));
            }
            replenishmentList.getLines().add(buildLine(row));
            } catch (RuntimeException failure) {
                if (checkpoint) itemExecutor.rejectReadAndAdvance(fid, billNo, "READ", failure);
                else itemExecutor.rejectRead(fid, billNo, "READ", failure);
                result.put(fid, null); // Rejected bill stays rejected across its remaining rows/pages.
            }
        }
    }

    private ErpKingdeeProductionReplenishmentList buildHeader(JsonNode row) {
        ErpKingdeeProductionReplenishmentList replenishmentList = new ErpKingdeeProductionReplenishmentList();
        replenishmentList.setFid(requiredText(row, 0, "FID"));
        replenishmentList.setBillNo(requiredText(row, 1, "FBillNo"));
        replenishmentList.setBillDate(parseDateTime(optionalText(row, 2), "FDate"));
        replenishmentList.setDocumentStatus(optionalText(row, 3));
        replenishmentList.setStockOrgNumber(optionalText(row, 4));
        replenishmentList.setStockOrgName(optionalText(row, 5));
        replenishmentList.setProductionOrgNumber(optionalText(row, 6));
        replenishmentList.setProductionOrgName(optionalText(row, 7));
        replenishmentList.setOwnerNumber(optionalText(row, 8));
        replenishmentList.setOwnerName(optionalText(row, 9));
        replenishmentList.setDescription(optionalText(row, 10));
        return replenishmentList;
    }

    private ErpKingdeeProductionReplenishmentList.Line buildLine(JsonNode row) {
        ErpKingdeeProductionReplenishmentList.Line line = new ErpKingdeeProductionReplenishmentList.Line();
        line.setEntryId(requiredText(row, 11, "FEntity_FEntryID"));
        line.setMaterialNumber(requiredText(row, 12, "FMaterialId.FNumber"));
        line.setMaterialName(requiredText(row, 13, "FMaterialId.FName"));
        line.setMaterialSpecification(optionalText(row, 14));
        line.setUnitName(optionalText(row, 15));
        line.setActualQuantity(parseDecimal(requiredText(row, 16, "FActualQty"), "FActualQty"));
        line.setBaseActualQuantity(parseOptionalDecimal(row, 17, "FBaseActualQty"));
        line.setRequestedQuantity(parseDecimal(requiredText(row, 18, "FAppQty"), "FAppQty"));
        line.setWarehouseNumber(optionalText(row, 19));
        line.setWarehouseName(optionalText(row, 20));
        line.setStockLocationNumber(optionalText(row, 21));
        line.setStockLocationName(optionalText(row, 22));
        line.setLotNumber(optionalText(row, 23));
        line.setProductionOrderNo(optionalText(row, 24));
        line.setProductionOrderLineNo(parseOptionalInteger(row, 25, "FMoEntrySeq"));
        line.setProductionMaterialListNo(optionalText(row, 26));
        line.setWorkshopNumber(optionalText(row, 27));
        line.setWorkshopName(optionalText(row, 28));
        line.setStockStatusNumber(optionalText(row, 29));
        line.setStockStatusName(optionalText(row, 30));
        line.setProductionMaterialListEntryId(optionalText(row, 31));
        return line;
    }

    private HttpHeaders buildFormHeaders(String cookieHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(
                "application/x-www-form-urlencoded;charset=UTF-8"));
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
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                    label + " is not valid JSON");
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
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                    fieldName + " is blank");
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
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                    fieldName + " is not a decimal");
        }
    }

    private BigDecimal parseOptionalDecimal(JsonNode row, int index, String fieldName) {
        String value = optionalText(row, index);
        return StrUtil.isBlank(value) ? null : parseDecimal(value, fieldName);
    }

    private Integer parseOptionalInteger(JsonNode row, int index, String fieldName) {
        String value = optionalText(row, index);
        if (StrUtil.isBlank(value)) {
            return null;
        }
        try {
            return new BigDecimal(value).intValueExact();
        } catch (ArithmeticException | NumberFormatException ex) {
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                    fieldName + " is not an integer");
        }
    }

    private LocalDateTime parseDateTime(String value, String fieldName) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        for (DateTimeFormatter formatter : DATE_TIME_FORMATTERS) {
            try {
                return LocalDateTime.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // Kingdee returns different formal date formats across deployments.
            }
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ex) {
            throw exception(KINGDEE_PRODUCTION_REPLENISHMENT_LIST_RESPONSE_INVALID,
                    fieldName + " is invalid");
        }
    }


    @Override
    public List<ErpKingdeeProductionReplenishmentList> fetchByCode(ErpKingdeeProperties properties, String code) {
        properties.validateBaseConfig();
        String cookieHeader = login(properties);
        int startRow = 0;
        java.util.Set<String> seenPages = new java.util.HashSet<>();
        Map<String, ErpKingdeeProductionReplenishmentList> result = new LinkedHashMap<>();
        while (true) {
            Map<String, Object> query = new LinkedHashMap<>();
            query.put("FormId", FORM_ID);
            query.put("FieldKeys", INCREMENTAL_FIELD_KEYS);
            query.put("FilterString", "FBillNo = '" + code.replace("'", "''") + "'");
            query.put("OrderString", "FID ASC,FEntity_FEntryID ASC");
            query.put("StartRow", startRow);
            query.put("Limit", INCREMENTAL_QUERY_PAGE_LIMIT);
            JsonNode rows = postQuery(properties, cookieHeader, query, "ERP bill query by code");
            validateRows(rows);
            if (!rows.isEmpty() && !seenPages.add(rows.toString())) {
                throw new IllegalStateException("ERP page cursor repeated a page");
            }
            if (rows.isEmpty()) {
                break;
            }
            addRows(rows, result, true);
            if (rows.size() < INCREMENTAL_QUERY_PAGE_LIMIT) {
                break;
            }
            startRow += rows.size();
        }
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        for (var order : result.values()) {
            if (order == null) continue;
            for (var line : order.getLines()) {
                String id = line.getProductionMaterialListEntryId();
                if (id != null && !id.isBlank() && !"0".equals(id)) { ids.add(id); }
            }
        }
        var sequences = new ErpKingdeeProductionMaterialLineResolver(restTemplate).resolve(properties, cookieHeader, ids);
        for (var order : result.values()) {
            if (order == null) continue;
            for (var line : order.getLines()) {
                line.setProductionMaterialListLineNo(sequences.get(line.getProductionMaterialListEntryId()));
            }
        }
        return result.values().stream().filter(java.util.Objects::nonNull).collect(Collectors.toList());
    }


}
