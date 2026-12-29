package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.net.SocketTimeoutException;
import java.net.SocketException;
import java.io.EOFException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PRODUCTION_ORDER_CONFIG_INVALID;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PRODUCTION_ORDER_REQUEST_FAIL;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID;

@Component
public class ErpKingdeeProductionMaterialListClientImpl implements ErpKingdeeProductionMaterialListClient {

    private static final Logger log = LoggerFactory.getLogger(ErpKingdeeProductionMaterialListClientImpl.class);
    private static final int MAX_QUERY_ATTEMPTS = 3;

    private static final String AUTH_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
    private static final String QUERY_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
    private static final String FIELD_KEYS = String.join(",",
            "FMOEntryID",
            "FBillNo",
            "FMaterialID.FNumber",
            "FMoBillNo",
            "FMoEntrySeq",
            "FDocumentStatus",
            "FMaterialID2.FNumber",
            "FMaterialID2.FName",
            "FMaterialID2.FSpecification",
            "FMaterialType",
            "FNumerator",
            "FDenominator",
            "FUnitID.FName",
            "FMaterialID2.F_PAEZ_TUHAO",
            "FMustQty",
            "FIssueType",
            "FNeedDate2",
            "FModifyDate",
            "FCreateDate");
    private static final int INDEX_ENTRY_ID = 0;
    private static final int INDEX_BILL_NO = 1;
    private static final int INDEX_PRODUCT_CODE = 2;
    private static final int INDEX_PRODUCTION_ORDER_NO = 3;
    private static final int INDEX_PRODUCTION_ORDER_LINE_NO = 4;
    private static final int INDEX_PRODUCTION_ORDER_STATUS = 5;
    private static final int INDEX_CHILD_MATERIAL_CODE = 6;
    private static final int INDEX_CHILD_MATERIAL_NAME = 7;
    private static final int INDEX_CHILD_MATERIAL_SPECIFICATION = 8;
    private static final int INDEX_CHILD_MATERIAL_TYPE = 9;
    private static final int INDEX_NUMERATOR = 10;
    private static final int INDEX_DENOMINATOR = 11;
    private static final int INDEX_CHILD_UNIT_NAME = 12;
    private static final int INDEX_DRAWING_NUMBER = 13;
    private static final int INDEX_REQUIRED_QUANTITY = 14;
    private static final int INDEX_ISSUE_METHOD = 15;
    private static final int INDEX_DEMAND_TIME = 16;
    private static final int INDEX_SOURCE_MODIFY_TIME = 17;
    private static final int INDEX_SOURCE_CREATE_TIME = 18;
    private static final int FIELD_COUNT = 19;
    private static final int PAGE_LIMIT = 1000;
    private static final int ORDER_NO_QUERY_BATCH_SIZE = 50;
    private static final DateTimeFormatter KINGDEE_DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCancellation cancellation;

    private final RestTemplate restTemplate;

    public ErpKingdeeProductionMaterialListClientImpl(
            @Qualifier("erpKingdeeProductionMaterialListRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Override
    public void forEachProductionMaterialListPage(ErpKingdeeProperties properties,
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> pageConsumer) {
        forEachProductionMaterialListPage(properties, null, null, pageConsumer);
    }

    @Override
    public void forEachProductionMaterialListPage(ErpKingdeeProperties properties,
            LocalDateTime windowStart, LocalDateTime windowEnd,
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> pageConsumer) {
        forEachFilteredPage(properties, windowStart == null ? buildFullFilterString()
                : buildFilterString(windowStart, windowEnd), pageConsumer);
    }

    @Override
    public void forEachProductionMaterialListPage(ErpKingdeeProperties properties,
            LocalDateTime windowStart, LocalDateTime windowEnd, String afterCursor,
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> pageConsumer) {
        if (windowEnd == null || (windowStart != null && windowStart.isAfter(windowEnd)))
            throw new IllegalArgumentException("Invalid fixed sync window");
        String filter = windowStart == null ? buildFullFilterString()
                + " and (FModifyDate <= '" + formatDateTime(windowEnd) + "')"
                : buildFilterString(windowStart, windowEnd);
        if (afterCursor != null) filter += " and " + ErpKingdeeMaterialListCursor.parse(afterCursor).filterAfter();
        forEachFilteredPage(properties, filter, pageConsumer, true);
    }

    private void forEachFilteredPage(ErpKingdeeProperties properties, String filter,
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> pageConsumer) {
        forEachFilteredPage(properties, filter, pageConsumer, false);
    }

    private void forEachFilteredPage(ErpKingdeeProperties properties, String filter,
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> pageConsumer,
            boolean requireModifyTime) {
        properties.validateProductionOrderSyncConfig();
        Long runId = requireModifyTime
                ? cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeOrderSyncContext.getRunId() : null;
        checkBeforeRead(runId);
        QuerySession session = new QuerySession(login(properties));
        java.util.Objects.requireNonNull(pageConsumer, "pageConsumer");
        Set<String> pageHashes = new java.util.HashSet<>();
        Set<Long> seekIdentities = new java.util.HashSet<>();
        int startRow = 0;
        String seekFilter = filter;
        String pendingKey = null;
        List<JsonNode> pending = new ArrayList<>();
        List<ErpKingdeeProductionMaterialList> output = new ArrayList<>();
        java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> completeConsumer = group -> {
            if (!output.isEmpty() && output.size() + group.size() > PAGE_LIMIT) {
                pageConsumer.accept(new ArrayList<>(output));
                output.clear();
            }
            output.addAll(group);
        };
        while (true) {
            checkBeforeRead(runId);
            int limit = Math.min(PAGE_LIMIT, properties.getProductionOrder().getQueryLimit());
            JsonNode rows = executeBillQuery(properties, session, requireModifyTime ? seekFilter : filter,
                    requireModifyTime ? 0 : startRow, limit, requireModifyTime);
            if (!rows.isArray()) {
                throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, "PRD_PPBOM response is not an array");
            }
            if (rows.isEmpty()) {
                if (!pending.isEmpty()) publishCompleteKey(pendingKey, pending, completeConsumer);
                if (!output.isEmpty()) pageConsumer.accept(new ArrayList<>(output));
                break;
            }
            String hash = cn.hutool.crypto.digest.DigestUtil.sha256Hex(rows.toString());
            if (!pageHashes.add(hash)) {
                throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                        "PRD_PPBOM repeated page; cursor did not advance");
            }
            for (JsonNode sourceRow : rows) {
                JsonNode row = sourceRow;
                if (requireModifyTime) {
                    if (!sourceRow.isArray() || sourceRow.size() != FIELD_COUNT + 1
                            || !sourceRow.get(FIELD_COUNT).isIntegralNumber()
                            || !sourceRow.get(FIELD_COUNT).canConvertToLong()
                            || sourceRow.get(FIELD_COUNT).longValue() <= 0) {
                        throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, "Invalid FEntity_FEntryID seek identity");
                    }
                    if (!seekIdentities.add(sourceRow.get(FIELD_COUNT).longValue())) {
                        throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, "FEntity_FEntryID seek did not advance");
                    }
                    com.fasterxml.jackson.databind.node.ArrayNode normalized =
                            ((com.fasterxml.jackson.databind.node.ArrayNode) sourceRow).deepCopy();
                    normalized.remove(FIELD_COUNT);
                    row = normalized;
                }
                String key = sourceKey(row, requireModifyTime);
                if (pendingKey != null && !pendingKey.equals(key)) {
                    publishCompleteKey(pendingKey, pending, completeConsumer);
                    pending.clear();
                }
                pendingKey = key;
                pending.add(row);
            }
            if (rows.size() < limit) {
                if (!pending.isEmpty()) publishCompleteKey(pendingKey, pending, completeConsumer);
                if (!output.isEmpty()) pageConsumer.accept(new ArrayList<>(output));
                break;
            }
            // Only the final row is used to seek the next page. Every row above is still validated.
            if (requireModifyTime) {
                ErpKingdeeMaterialListCursor cursor = ErpKingdeeMaterialListCursor.parse(pendingKey);
                String equal = "FBillNo = '" + cursor.billNo().replace("'", "''")
                        + "' and FMoBillNo = '" + cursor.orderNo().replace("'", "''")
                        + "' and FMoEntrySeq = " + cursor.lineNo()
                        + " and FMaterialID2.FNumber = '" + cursor.childCode().replace("'", "''") + "'";
                seekFilter = filter + " and (" + cursor.filterAfter() + " or (" + equal
                        + " and FEntity_FEntryID > " + rows.get(rows.size() - 1).get(FIELD_COUNT).longValue() + "))";
            }
            startRow += rows.size();
        }
    }

    private void checkBeforeRead(Long runId) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("生产用料清单同步已中断");
        }
        // Pause can arrive while collecting a cross-page key, before there is a page to commit.
        if (runId != null) cancellation.check(runId);
    }

    private String sourceKey(JsonNode row, boolean requireModifyTime) {
        if (!row.isArray() || row.size() != FIELD_COUNT) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, "PRD_PPBOM row schema mismatch");
        }
        String bill = requiredText(row, INDEX_BILL_NO, "FBillNo");
        String order = requiredText(row, INDEX_PRODUCTION_ORDER_NO, "FMoBillNo");
        Integer line = parseInteger(requiredText(row, INDEX_PRODUCTION_ORDER_LINE_NO, "FMoEntrySeq"), "FMoEntrySeq");
        if (line == null || line <= 0) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, "FMoEntrySeq is not positive; unreliable source identity");
        }
        parseDateTime(requireModifyTime ? requiredText(row, INDEX_SOURCE_MODIFY_TIME, "FModifyDate")
                : optionalText(row, INDEX_SOURCE_MODIFY_TIME), "FModifyDate");
        String child = requiredText(row, INDEX_CHILD_MATERIAL_CODE, "FMaterialID2.FNumber");
        return JsonUtils.toJsonString(java.util.Arrays.asList(bill, order, line, child));
    }

    private void publishCompleteKey(String key, List<JsonNode> rows,
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> consumer) {
        List<ErpKingdeeProductionMaterialList> parsed = new ArrayList<>(rows.size());
        try {
            for (JsonNode row : rows) parsed.add(buildRow(row));
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException failure) {
            itemExecutor.rejectRead(null, key, "生产用料清单解析",
                    new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException(failure.getMessage()));
            return;
        }
        consumer.accept(parsed);
    }
    @Override
    public List<ErpKingdeeProductionMaterialList> fetchProductionMaterialListsModifiedBetween(
            ErpKingdeeProperties properties, LocalDateTime windowStart, LocalDateTime windowEnd) {
        properties.validateProductionOrderSyncConfig();
        if (windowStart == null || windowEnd == null || windowStart.isAfter(windowEnd)) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, "PRD_PPBOM sync window is invalid");
        }
        List<ErpKingdeeProductionMaterialList> result = new ArrayList<>();
        forEachProductionMaterialListPage(properties, windowStart, windowEnd, result::addAll);
        return result;
    }
    @Override
    public List<ErpKingdeeProductionMaterialList> fetchProductionMaterialListsByProductionOrderNos(
            ErpKingdeeProperties properties, Collection<String> productionOrderNos) {
        properties.validateProductionOrderSyncConfig();
        List<String> normalizedOrderNos = normalizeProductionOrderNos(productionOrderNos);
        if (normalizedOrderNos.isEmpty()) {
            return Collections.emptyList();
        }
        List<ErpKingdeeProductionMaterialList> result = new ArrayList<>();
        for (int index = 0; index < normalizedOrderNos.size(); index += ORDER_NO_QUERY_BATCH_SIZE) {
            List<String> batch = normalizedOrderNos.subList(index,
                    Math.min(index + ORDER_NO_QUERY_BATCH_SIZE, normalizedOrderNos.size()));
            forEachFilteredPage(properties, buildProductionOrderNoFilterString(batch), result::addAll);
        }
        return result;
    }
    private static final class QuerySession {
        private String cookieHeader;

        private QuerySession(String cookieHeader) {
            this.cookieHeader = cookieHeader;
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
            throw exception(KINGDEE_PRODUCTION_ORDER_REQUEST_FAIL, "ValidateUser authentication failed");
        }
        List<String> cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        if (cookies == null || cookies.isEmpty()) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, "ValidateUser response missing Set-Cookie");
        }
        return cookies.stream().map(cookie -> StrUtil.subBefore(cookie, ";", false)).collect(Collectors.joining("; "));
    }

    private ErpKingdeeProductionMaterialList buildRow(JsonNode row) {
        if (!row.isArray() || row.size() < FIELD_COUNT) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "PRD_PPBOM row field count mismatch: expected " + FIELD_COUNT
                            + ", actual " + row.size() + ", type " + row.getNodeType());
        }
        return ErpKingdeeProductionMaterialList.builder()
                .formId(ErpKingdeeProductionMaterialList.FORM_ID)
                .entryId(requiredText(row, INDEX_ENTRY_ID, "FMOEntryID"))
                .billNo(requiredText(row, INDEX_BILL_NO, "FBillNo"))
                .productCode(requiredText(row, INDEX_PRODUCT_CODE, "FMaterialID.FNumber"))
                .productionOrderNo(requiredText(row, INDEX_PRODUCTION_ORDER_NO, "FMoBillNo"))
                .productionOrderLineNo(parseInteger(requiredText(row, INDEX_PRODUCTION_ORDER_LINE_NO, "FMoEntrySeq"), "FMoEntrySeq"))
                .productionOrderStatus(optionalText(row, INDEX_PRODUCTION_ORDER_STATUS))
                .childMaterialCode(requiredText(row, INDEX_CHILD_MATERIAL_CODE, "FMaterialID.FNumber"))
                .childMaterialName(requiredText(row, INDEX_CHILD_MATERIAL_NAME, "FMaterialID.FName"))
                .childMaterialSpecification(optionalText(row, INDEX_CHILD_MATERIAL_SPECIFICATION))
                .childMaterialType(optionalText(row, INDEX_CHILD_MATERIAL_TYPE))
                .numerator(parseDecimal(optionalText(row, INDEX_NUMERATOR), "FNumerator"))
                .denominator(parseDecimal(optionalText(row, INDEX_DENOMINATOR), "FDenominator"))
                .childUnitName(optionalText(row, INDEX_CHILD_UNIT_NAME))
                .drawingNumber(optionalText(row, INDEX_DRAWING_NUMBER))
                .requiredQuantity(parseRequiredDecimal(row, INDEX_REQUIRED_QUANTITY, "FMustQty"))
                .issueMethod(optionalText(row, INDEX_ISSUE_METHOD))
                .demandTime(parseDateTime(optionalText(row, INDEX_DEMAND_TIME), "FNeedDate2"))
                .sourceModifyTime(parseDateTime(optionalText(row, INDEX_SOURCE_MODIFY_TIME), "FModifyDate"))
                .sourceCreateTime(parseDateTime(optionalText(row, INDEX_SOURCE_CREATE_TIME), "FCreateDate"))
                .rawPayload(JsonUtils.toJsonString(row))
                .build();
    }

    private JsonNode postJsonData(ErpKingdeeProperties properties, QuerySession session, String serviceName,
                                  Map<String, Object> payload, String label) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(payload));
        boolean renewed = false;
        for (int attempt = 1; ; ) {
            long started = System.nanoTime();
            ResponseEntity<String> response;
            try {
                response = restTemplate.postForEntity(
                    buildServiceUrl(properties.getBaseUrl(), serviceName),
                    new HttpEntity<>(body, buildFormHeaders(session.cookieHeader)), String.class);
            } catch (RestClientException ex) {
                Throwable cause = ex.getMostSpecificCause();
                if (!(cause instanceof SocketTimeoutException || cause instanceof SocketException
                        || cause instanceof EOFException)) {
                    throw ex;
                }
                log.warn("PRD_PPBOM query failed: startRow={}, limit={}, attempt={}/{}, elapsedMs={}, cause={}",
                        payload.get("StartRow"), payload.get("Limit"), attempt, MAX_QUERY_ATTEMPTS,
                        (System.nanoTime() - started) / 1_000_000, cause.getClass().getSimpleName());
                if (attempt >= MAX_QUERY_ATTEMPTS) {
                    throw new RestClientException("金蝶生产用料清单读取超时或连接中断（PRD_PPBOM，StartRow="
                            + payload.get("StartRow") + "，Limit=" + payload.get("Limit")
                            + "），连续3次尝试失败，本次同步已失败，请检查金蝶查询耗时及网络连接", ex);
                }
                try {
                    waitBeforeRetry(attempt++);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    RestClientException cancelled = new RestClientException("生产用料清单同步等待重试时被中断", interrupted);
                    cancelled.addSuppressed(ex);
                    throw cancelled;
                }
                continue;
            }
            JsonNode result = parseJson(response.getBody(), label);
            JsonNode status = firstFailedStatus(result);
            if (status == null) {
                log.info("PRD_PPBOM query completed: startRow={}, limit={}, attempt={}, elapsedMs={}",
                        payload.get("StartRow"), payload.get("Limit"), attempt,
                        (System.nanoTime() - started) / 1_000_000);
                return result;
            }
            JsonNode errors = status.path("Errors");
            if (!renewed && "500".equals(status.path("ErrorCode").asText()) && errors.isArray()
                    && errors.size() == 1 && "会话信息已丢失，请重新登录".equals(errors.get(0).path("Message").asText())) {
                log.warn("PRD_PPBOM session expired: startRow={}, limit={}; authenticating once",
                        payload.get("StartRow"), payload.get("Limit"));
                session.cookieHeader = login(properties);
                renewed = true;
                continue;
            }
            ServiceException ex = queryError(status);
            String message = ex.getMessage();
            // SQL Server explicitly rolls back a deadlock victim; retry this read-only page only.
            boolean deadlockVictim = message != null && ((message.contains("死锁") && message.contains("牺牲品"))
                    || message.toLowerCase(java.util.Locale.ROOT).contains("deadlock victim"));
            if (!deadlockVictim || attempt >= MAX_QUERY_ATTEMPTS) {
                throw ex;
            }
            log.warn("PRD_PPBOM deadlock victim: startRow={}, limit={}, attempt={}/{}, cause={}",
                    payload.get("StartRow"), payload.get("Limit"), attempt, MAX_QUERY_ATTEMPTS, message);
            try {
                waitBeforeRetry(attempt++);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                RestClientException cancelled = new RestClientException("生产用料清单死锁重试等待被中断", interrupted);
                cancelled.addSuppressed(ex);
                throw cancelled;
            }
        }
    }

    void waitBeforeRetry(int failedAttempt) throws InterruptedException {
        Thread.sleep(failedAttempt == 1 ? 5_000L : 15_000L);
    }

    private JsonNode firstFailedStatus(JsonNode node) {
        if (node.isArray()) {
            for (JsonNode child : node) {
                if (child.isContainerNode()) {
                    JsonNode failed = firstFailedStatus(child);
                    if (failed != null) return failed;
                }
            }
        }
        JsonNode status = node.path("Result").path("ResponseStatus");
        return status.path("IsSuccess").isBoolean() && !status.path("IsSuccess").booleanValue() ? status : null;
    }

    private ServiceException queryError(JsonNode status) {
        List<String> messages = new ArrayList<>();
        for (JsonNode error : status.path("Errors")) {
            if (error.path("Message").isTextual()) {
                messages.add(error.path("Message").textValue());
            }
        }
        return exception(KINGDEE_PRODUCTION_ORDER_REQUEST_FAIL,
                "PRD_PPBOM ExecuteBillQuery failed (ErrorCode="
                        + status.path("ErrorCode").asText() + "): " + String.join("; ", messages));
    }

    private JsonNode executeBillQuery(ErpKingdeeProperties properties, QuerySession session, String filterString,
                                      int startRow, int limit, boolean seek) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("FormId", ErpKingdeeProductionMaterialList.FORM_ID);
        query.put("FieldKeys", seek ? FIELD_KEYS + ",FEntity_FEntryID" : FIELD_KEYS);
        query.put("FilterString", filterString);
        // Include the persisted business key so children of the same production line have stable page boundaries.
        query.put("OrderString", "FBillNo ASC,FMoBillNo ASC,FMoEntrySeq ASC,FMaterialID2.FNumber ASC,"
                + (seek ? "FEntity_FEntryID ASC" : "FMOEntryID ASC"));
        query.put("StartRow", startRow);
        query.put("Limit", limit);
        JsonNode responseJson = postJsonData(properties, session, QUERY_SERVICE,
                query, "PRD_PPBOM ExecuteBillQuery response");
        if (responseJson.isObject()) {
            throw exception(KINGDEE_PRODUCTION_ORDER_REQUEST_FAIL, responseJson.toString());
        }
        return responseJson;
    }

    private String buildFilterString(LocalDateTime windowStart, LocalDateTime windowEnd) {
        return "(FBillNo <> '') and (FMoBillNo <> '') and (FMaterialID.FNumber <> '')"
                + " and (FMaterialID2.FNumber <> '')"
                + " and (FModifyDate >= '" + formatDateTime(windowStart) + "')"
                + " and (FModifyDate < '" + formatDateTime(windowEnd) + "')";
    }

    private String buildProductionOrderNoFilterString(Collection<String> productionOrderNos) {
        return "(FBillNo <> '') and (FMoBillNo in (" + productionOrderNos.stream()
                .map(orderNo -> "'" + orderNo + "'")
                .collect(Collectors.joining(",")) + "))";
    }

    private String buildFullFilterString() {
        return "(FBillNo <> '') and (FMoBillNo <> '') and (FMaterialID.FNumber <> '')"
                + " and (FMaterialID2.FNumber <> '')";
    }

    private String formatDateTime(LocalDateTime dateTime) {
        return dateTime.format(KINGDEE_DATE_TIME_FORMAT);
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

    private String toFormUrlEncodedBody(Map<String, String> form) {
        return form.entrySet().stream()
                .map(entry -> encodeFormItem(entry.getKey()) + "=" + encodeFormItem(entry.getValue()))
                .collect(Collectors.joining("&"));
    }

    private String encodeFormItem(String value) {
        return URLEncoder.encode(StrUtil.nullToEmpty(value), StandardCharsets.UTF_8);
    }

    private JsonNode parseJson(String body, String label) {
        try {
            return JsonUtils.parseTree(body);
        } catch (RuntimeException ex) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, label + " is not valid JSON");
        }
    }

    private boolean isLoginSuccess(JsonNode responseJson) {
        return responseJson.path("LoginResultType").asInt() == 1
                || responseJson.path("IsSuccessByAPI").asBoolean(false);
    }

    private String requiredText(JsonNode row, int index, String fieldName) {
        String value = optionalText(row, index);
        if (StrUtil.isBlank(value)) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, fieldName + " is blank");
        }
        return value;
    }

    private String optionalText(JsonNode row, int index) {
        JsonNode value = row.get(index);
        return value == null || value.isNull() ? "" : value.asText();
    }

    private Integer parseInteger(String text, String fieldName) {
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException ex) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, fieldName + " is not an integer");
        }
    }

    private BigDecimal parseRequiredDecimal(JsonNode row, int index, String fieldName) {
        String text = requiredText(row, index, fieldName);
        return parseDecimal(text, fieldName);
    }

    private BigDecimal parseDecimal(String text, String fieldName) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ex) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, fieldName + " is not a decimal");
        }
    }

    private LocalDateTime parseDateTime(String text, String fieldName) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            if (text.contains("T")) {
                return LocalDateTime.parse(text);
            }
            return LocalDateTime.parse(text, KINGDEE_DATE_TIME_FORMAT);
        } catch (RuntimeException ex) {
            throw exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID, fieldName + " is not a datetime");
        }
    }

    private List<String> normalizeProductionOrderNos(Collection<String> productionOrderNos) {
        if (productionOrderNos == null || productionOrderNos.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String productionOrderNo : productionOrderNos) {
            String trimmed = StrUtil.trimToEmpty(productionOrderNo);
            if (StrUtil.isBlank(trimmed)) {
                continue;
            }
            if (trimmed.contains("'")) {
                throw exception(KINGDEE_PRODUCTION_ORDER_CONFIG_INVALID, "productionOrderNos contains single quote");
            }
            normalized.add(trimmed);
        }
        return new ArrayList<>(normalized);
    }


    @Override
    public List<ErpKingdeeProductionMaterialList> fetchProductionMaterialListsByCode(ErpKingdeeProperties properties, String code) {
        String filter = "FBillNo = '" + code.replace("'", "''") + "'";
        List<ErpKingdeeProductionMaterialList> result = new ArrayList<>();
        forEachFilteredPage(properties, filter, result::addAll);
        return result;
    }
}
