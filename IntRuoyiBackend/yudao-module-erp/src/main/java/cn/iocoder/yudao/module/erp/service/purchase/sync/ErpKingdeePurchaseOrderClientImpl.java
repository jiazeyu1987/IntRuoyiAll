package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.net.URLEncoder;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_REQUEST_FAIL;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID;

@Component
@RequiredArgsConstructor
public class ErpKingdeePurchaseOrderClientImpl implements ErpKingdeePurchaseOrderClient {

    private static final String AUTH_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
    private static final String QUERY_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
    private static final String VIEW_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.View.common.kdsvc";
    private static final int PAGE_LIMIT = 1000;
    private static final String FIELD_KEYS = String.join(",",
            "FID",
            "FBillNo",
            "FDate",
            "FDocumentStatus",
            "FCloseStatus",
            "FCancelStatus",
            "FPurchaseOrgId.FNumber",
            "FSupplierId.FNumber",
            "FSupplierId.FName",
            "FMaterialId.FNumber",
            "FMaterialId.FName",
            "FQty",
            "FPrice",
            "FEntryTaxRate",
            "FEntryNote",
            "FUnitId.FName",
            "FEntryTaxAmount",
            "FEntryAmount",
            "FAllAmount",
            "FAllDisCount",
            "FDeposit",
            "FBillAmount",
            "FBillTaxAmount",
            "FBillAllAmount",
            "FPOOrderEntry_FEntryID",
            "FPriceUnitId.FName",
            "FPriceUnitQty");
    private static final String INCREMENTAL_FIELD_KEYS = FIELD_KEYS + ",FModifyDate";

    private static final int INDEX_FID = 0;
    private static final int INDEX_BILL_NO = 1;
    private static final int INDEX_BILL_DATE = 2;
    private static final int INDEX_DOCUMENT_STATUS = 3;
    private static final int INDEX_CLOSE_STATUS = 4;
    private static final int INDEX_CANCEL_STATUS = 5;
    private static final int INDEX_SUPPLIER_NUMBER = 7;
    private static final int INDEX_SUPPLIER_NAME = 8;
    private static final int INDEX_MATERIAL_NUMBER = 9;
    private static final int INDEX_MATERIAL_NAME = 10;
    private static final int INDEX_QTY = 11;
    private static final int INDEX_PRICE = 12;
    private static final int INDEX_TAX_RATE = 13;
    private static final int INDEX_LINE_REMARK = 14;
    private static final int FIELD_COUNT = 27;
    private static final int INDEX_ENTRY_ID = 24;
    private static final int INDEX_SOURCE_MODIFY_TIME = 27;
    private static final int INCREMENTAL_FIELD_COUNT = 28;

    @Qualifier("erpKingdeeRestTemplate")
    private final RestTemplate restTemplate;

    @Override
    public ErpKingdeePurchaseOrderReadResult fetchPurchaseOrderBatch(ErpKingdeeProperties properties, boolean fullHistory,
                                                           LocalDateTime windowStart, LocalDateTime windowEnd) {
        return reader(properties, fullHistory, windowStart, windowEnd, false).apply(0);
    }

    @Override
    public java.util.function.LongFunction<ErpKingdeePurchaseOrderReadResult> openPurchaseOrderReader(ErpKingdeeProperties properties, boolean fullHistory,
                                                           LocalDateTime windowStart, LocalDateTime windowEnd) {
        return reader(properties, fullHistory, windowStart, windowEnd, true);
    }

    private java.util.function.LongFunction<ErpKingdeePurchaseOrderReadResult> reader(ErpKingdeeProperties properties, boolean fullHistory,
                                                           LocalDateTime windowStart, LocalDateTime windowEnd, boolean single) {
        if ((windowStart == null) != (windowEnd == null) || (fullHistory && windowStart != null)) {
            throw new IllegalArgumentException("Sales batch requires either a complete window or a history mode");
        }
        properties.validatePurchaseOrderSyncConfig();
        String cookieHeader = login(properties);
        int limit = Math.min(PAGE_LIMIT, properties.getPurchaseOrder().getQueryLimit());
        return afterFid -> {
            ErpKingdeeOrderWindowReader.ReadResult read;
            if (windowStart != null) {
                String filter = "FPurchaseOrgId.FNumber = '" + properties.getPurchaseOrder().getPurchaseOrgNumber().replace("'", "''") + "'";
                var discovery = ErpKingdeeIncrementalQuerySpec.builder().formId(ErpKingdeePurchaseOrder.FORM_ID)
                        .fieldKeys("FID,FModifyDate").baseFilter(filter).limit(limit).build().toQuery(windowStart, windowEnd);
                read = ErpKingdeeOrderWindowReader.readAfter(discovery, limit, ErpKingdeePurchaseOrder.FORM_ID, filter, INCREMENTAL_FIELD_KEYS,
                        "FPurchaseOrderEntry_FEntryID", INDEX_ENTRY_ID, INDEX_SOURCE_MODIFY_TIME,
                        query -> executeIncrementalBillQuery(properties, cookieHeader, windowStart, windowEnd, query), true, afterFid, single);
            } else {
                String filter = buildPurchaseOrderQuery(properties, fullHistory).get("FilterString").toString();
                Map<String, Object> discovery = new LinkedHashMap<>();
                discovery.put("FormId", ErpKingdeePurchaseOrder.FORM_ID);
                discovery.put("FieldKeys", "FID,FModifyDate");
                discovery.put("FilterString", filter);
                discovery.put("StartRow", 0);
                read = ErpKingdeeOrderWindowReader.readAfter(discovery, limit, ErpKingdeePurchaseOrder.FORM_ID,
                        filter, INCREMENTAL_FIELD_KEYS, "FPurchaseOrderEntry_FEntryID", INDEX_ENTRY_ID, INDEX_SOURCE_MODIFY_TIME,
                        query -> executeIncrementalBillQuery(properties, cookieHeader, null, null, query), true, afterFid, single);
            }
            List<ErpKingdeePurchaseOrderReadResult.Failure> failures = new ArrayList<>();
            read.failures().forEach(failure -> failures.add(
                    new ErpKingdeePurchaseOrderReadResult.Failure(failure.fid(), null, failure.cause())));
            Map<String, com.fasterxml.jackson.databind.node.ArrayNode> documents = new LinkedHashMap<>();
            for (JsonNode row : read.rows()) {
                documents.computeIfAbsent(row.path(0).asText(),
                        ignored -> com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode()).add(row);
            }
            List<ErpKingdeePurchaseOrder> orders = new ArrayList<>();
            for (var document : documents.entrySet()) {
                try {
                    orders.addAll(rowsToOrders(document.getValue(), true));
                } catch (cn.iocoder.yudao.framework.common.exception.ServiceException invalidDocument) {
                    // Parsing is local to this identified document; no HTTP or database call is in this block.
                    failures.add(new ErpKingdeePurchaseOrderReadResult.Failure(document.getKey(),
                            optionalText(document.getValue().get(0), 1), invalidDocument));
                }
            }
            return new ErpKingdeePurchaseOrderReadResult(orders, failures);
        };
    }

    @Override
    public List<ErpKingdeePurchaseOrder> fetchPurchaseOrders(ErpKingdeeProperties properties) {
        return fetchPurchaseOrders(properties, false);
    }

    @Override
    public List<ErpKingdeePurchaseOrder> fetchAllPurchaseOrders(ErpKingdeeProperties properties) {
        return fetchPurchaseOrders(properties, true);
    }

    private List<ErpKingdeePurchaseOrder> fetchPurchaseOrders(ErpKingdeeProperties properties, boolean fullHistory) {
        properties.validatePurchaseOrderSyncConfig();
        String cookieHeader = login(properties);
        int limit = Math.min(PAGE_LIMIT, properties.getPurchaseOrder().getQueryLimit());
        String filter = buildPurchaseOrderQuery(properties, fullHistory).get("FilterString").toString();
        Map<String, Object> discovery = new LinkedHashMap<>();
        discovery.put("FormId", ErpKingdeePurchaseOrder.FORM_ID);
        discovery.put("FieldKeys", "FID,FModifyDate");
        discovery.put("FilterString", filter);
        discovery.put("StartRow", 0);
        var rows = ErpKingdeeOrderWindowReader.readAll(discovery, limit, ErpKingdeePurchaseOrder.FORM_ID,
                filter, INCREMENTAL_FIELD_KEYS, "FPOOrderEntry_FEntryID", INDEX_ENTRY_ID, INDEX_SOURCE_MODIFY_TIME,
                query -> executeIncrementalBillQuery(properties, cookieHeader, null, null, query));
        return rowsToOrders(rows, true);
    }

    @Override
    public List<ErpKingdeePurchaseOrder> fetchPurchaseOrdersModifiedBetween(ErpKingdeeProperties properties,
                                                                            LocalDateTime windowStart,
                                                                            LocalDateTime windowEnd) {
        properties.validatePurchaseOrderSyncConfig();
        String cookieHeader = login(properties);
        int pageLimit = Math.min(PAGE_LIMIT, properties.getPurchaseOrder().getQueryLimit());
        var allRows = ErpKingdeeOrderWindowReader.read(windowStart, windowEnd, pageLimit,
                ErpKingdeePurchaseOrder.FORM_ID, "FPurchaseOrgId.FNumber = '" + properties.getPurchaseOrder().getPurchaseOrgNumber().replace("'", "''") + "'", INCREMENTAL_FIELD_KEYS, "FPOOrderEntry_FEntryID", INDEX_ENTRY_ID, 27,
                query -> executeIncrementalBillQuery(properties, cookieHeader, windowStart, windowEnd, query));
        return rowsToOrders(allRows, true);
    }

    @Override
    public Map<String, ErpKingdeeMaterialDetail> fetchMaterialDetails(ErpKingdeeProperties properties,
                                                                      Collection<String> materialNumbers) {
        properties.validatePurchaseOrderSyncConfig();
        if (CollUtil.isEmpty(materialNumbers)) {
            return Map.of();
        }
        String cookieHeader = login(properties);
        Map<String, ErpKingdeeMaterialDetail> details = new LinkedHashMap<>();
        for (String materialNumber : materialNumbers) {
            if (StrUtil.isBlank(materialNumber)) {
                continue;
            }
            details.put(materialNumber, fetchMaterialDetail(properties, cookieHeader, materialNumber));
        }
        return details;
    }

    @Override
    public ErpKingdeePurchaseOrder fetchUniqueByFid(ErpKingdeeProperties properties, String fid) {
        if (fid == null || !fid.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("源单FID无效");
        properties.validatePurchaseOrderSyncConfig();
        String cookie = login(properties);
        String filter = "FID = " + fid;
        Map<String,Object> discovery = new LinkedHashMap<>();
        discovery.put("FormId",ErpKingdeePurchaseOrder.FORM_ID);
        discovery.put("FieldKeys","FID,FModifyDate");
        discovery.put("FilterString",filter);
        discovery.put("StartRow",0);
        var rows = ErpKingdeeOrderWindowReader.readAll(discovery,Math.min(PAGE_LIMIT, properties.getPurchaseOrder().getQueryLimit()),
                ErpKingdeePurchaseOrder.FORM_ID,filter,INCREMENTAL_FIELD_KEYS,"FPOOrderEntry_FEntryID",INDEX_ENTRY_ID,INDEX_SOURCE_MODIFY_TIME,
                query -> executeIncrementalBillQuery(properties,cookie,null,null,query));
        var orders = rowsToOrders(rows,true);
        if (orders.size()!=1 || !fid.equals(orders.get(0).getFid())) throw new IllegalStateException("未找到唯一匹配原FID的完整订单");
        return orders.get(0);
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
            String message = firstNonBlank(responseJson.path("Message").asText(null),
                    responseJson.path("message").asText(null),
                    responseJson.toString());
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL, message);
        }
        List<String> cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        if (CollUtil.isEmpty(cookies)) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "ValidateUser response missing Set-Cookie");
        }
        return CollUtil.join(CollUtil.map(cookies, cookie -> StrUtil.subBefore(cookie, ";", false), true), "; ");
    }

    private JsonNode executeBillQuery(ErpKingdeeProperties properties, String cookieHeader, int offset, boolean fullHistory) {
        Map<String, Object> query = buildPurchaseOrderQuery(properties, fullHistory);
        query.put("StartRow", offset);
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(query));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), "ExecuteBillQuery response");
        if (responseJson.isObject()) {
            JsonNode status = responseJson.path("Result").path("ResponseStatus");
            if (status.path("IsSuccess").asBoolean(true)) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, responseJson.toString());
            }
            JsonNode errors = status.path("Errors");
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL,
                    errors.isMissingNode() || errors.isNull() ? status.toString() : errors.toString());
        }
        return responseJson;
    }

    private JsonNode executeIncrementalBillQuery(ErpKingdeeProperties properties,
                                                 String cookieHeader,
                                                 LocalDateTime windowStart,
                                                 LocalDateTime windowEnd,
                                                 Map<String, Object> query) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(query));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), "PUR_PurchaseOrder incremental ExecuteBillQuery response");
        if (responseJson.isObject()) {
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL, responseJson.toString());
        }
        return responseJson;
    }

    private ErpKingdeeMaterialDetail fetchMaterialDetail(ErpKingdeeProperties properties,
                                                         String cookieHeader,
                                                         String materialNumber) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("formid", "BD_MATERIAL");
        body.add("data", JsonUtils.toJsonString(Map.of("Number", materialNumber)));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), VIEW_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), "BD_MATERIAL view response");
        JsonNode result = responseJson.path("Result");
        JsonNode status = result.path("ResponseStatus");
        if (!status.path("IsSuccess").asBoolean(false)) {
            JsonNode errors = status.path("Errors");
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL,
                    errors.isMissingNode() || errors.isNull() ? status.toString() : errors.toString());
        }
        JsonNode material = result.path("Result");
        if (!material.isObject()) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "BD_MATERIAL view result is not an object");
        }
        return parseMaterialDetail(material, materialNumber);
    }

    private Map<String, Object> buildPurchaseOrderQuery(ErpKingdeeProperties properties, boolean fullHistory) {
        ErpKingdeeProperties.PurchaseOrderProperties purchaseOrder = properties.getPurchaseOrder();
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(purchaseOrder.getQueryDays());
        LocalDate nextDay = today.plusDays(1);

        String filterString = "FPurchaseOrgId.FNumber = '" + purchaseOrder.getPurchaseOrgNumber() + "'";
        if (!fullHistory) {
            filterString += " and ((FCreateDate >= '" + startDate + " 00:00:00' and FCreateDate < '" + nextDay + " 00:00:00')"
                    + " or (FDate >= '" + startDate + "' and FDate < '" + nextDay + "'))";
        }

        Map<String, Object> query = new LinkedHashMap<>();
        query.put("FormId", ErpKingdeePurchaseOrder.FORM_ID);
        query.put("FieldKeys", FIELD_KEYS);
        query.put("FilterString", filterString);
        query.put("OrderString", "FID DESC,FPOOrderEntry_FEntryID ASC");
        query.put("StartRow", 0);
        query.put("Limit", Math.min(PAGE_LIMIT, purchaseOrder.getQueryLimit()));
        return query;
    }

    private List<ErpKingdeePurchaseOrder> rowsToOrders(JsonNode rows) {
        return rowsToOrders(rows, false);
    }

    private List<ErpKingdeePurchaseOrder> rowsToOrders(JsonNode rows, boolean incremental) {
        Map<String, ErpKingdeePurchaseOrder> orderMap = new LinkedHashMap<>();
        for (JsonNode row : rows) {
            int expectedFieldCount = incremental ? INCREMENTAL_FIELD_COUNT : FIELD_COUNT;
            if (!row.isArray() || row.size() < expectedFieldCount) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "ExecuteBillQuery row field count mismatch");
            }
            String fid = requiredText(row, INDEX_FID, "FID");
            ErpKingdeePurchaseOrder order = orderMap.computeIfAbsent(fid, key -> buildOrder(row));
            if (incremental && order.getSourceModifyTime() == null) {
                order.setSourceModifyTime(parseDateTime(requiredText(row, INDEX_SOURCE_MODIFY_TIME, "FModifyDate"),
                        "FModifyDate"));
            }
            order.getLines().add(buildLine(row));
        }
        return new ArrayList<>(orderMap.values());
    }

    private ErpKingdeePurchaseOrder buildOrder(JsonNode row) {
        ErpKingdeePurchaseOrder order = new ErpKingdeePurchaseOrder();
        order.setFid(requiredText(row, INDEX_FID, "FID"));
        order.setBillNo(requiredText(row, INDEX_BILL_NO, "FBillNo"));
        order.setBillDate(parseDateTime(requiredText(row, INDEX_BILL_DATE, "FDate"), "FDate"));
        order.setDocumentStatus(requiredText(row, INDEX_DOCUMENT_STATUS, "FDocumentStatus"));
        order.setCloseStatus(optionalText(row, INDEX_CLOSE_STATUS));
        order.setCancelStatus(optionalText(row, INDEX_CANCEL_STATUS));
        order.setSupplierNumber(nullableText(row, INDEX_SUPPLIER_NUMBER));
        order.setSupplierName(optionalText(row, INDEX_SUPPLIER_NAME));
        order.setDiscountAmount(parseDecimal(requiredText(row, 19, "FAllDisCount"), "FAllDisCount"));
        order.setDepositAmount(parseDecimal(requiredText(row, 20, "FDeposit"), "FDeposit"));
        order.setTotalProductAmount(parseDecimal(requiredText(row, 21, "FBillAmount"), "FBillAmount"));
        order.setTotalTaxAmount(parseDecimal(requiredText(row, 22, "FBillTaxAmount"), "FBillTaxAmount"));
        order.setTotalAmount(parseDecimal(requiredText(row, 23, "FBillAllAmount"), "FBillAllAmount"));
        return order;
    }

    private ErpKingdeePurchaseOrder.Line buildLine(JsonNode row) {
        ErpKingdeePurchaseOrder.Line line = new ErpKingdeePurchaseOrder.Line();
        line.setMaterialNumber(nullableText(row, INDEX_MATERIAL_NUMBER));
        line.setMaterialName(optionalText(row, INDEX_MATERIAL_NAME));
        line.setQuantity(parseDecimal(requiredText(row, INDEX_QTY, "FQty"), "FQty"));
        line.setPrice(parseDecimal(requiredText(row, INDEX_PRICE, "FPrice"), "FPrice"));
        line.setTaxPercent(parseDecimal(requiredText(row, INDEX_TAX_RATE, "FEntryTaxRate"), "FEntryTaxRate"));
        line.setRemark(optionalText(row, INDEX_LINE_REMARK));
        line.setUnitName(nullableText(row, 15));
        line.setPriceUnitName(nullableText(row, 25));
        line.setPriceUnitQuantity(parseDecimal(requiredText(row, 26, "FPriceUnitQty"), "FPriceUnitQty"));
        line.setTaxAmount(parseDecimal(requiredText(row, 16, "FEntryTaxAmount"), "FEntryTaxAmount"));
        line.setNetAmount(parseDecimal(requiredText(row, 17, "FEntryAmount"), "FEntryAmount"));
        line.setEntryId(requiredText(row, 24, "ERP entry ID"));
        line.setTotalAmount(parseDecimal(requiredText(row, 18, "FAllAmount"), "FAllAmount"));
        return line;
    }

    private ErpKingdeeMaterialDetail parseMaterialDetail(JsonNode material, String materialNumber) {
        JsonNode materialBase = firstArrayObject(material.path("MaterialBase"), "MaterialBase", materialNumber);
        JsonNode purchaseInfo = firstArrayObject(material.path("MaterialPurchase"), "MaterialPurchase", materialNumber);
        JsonNode category = materialBase.path("CategoryID");
        JsonNode purchaseUnit = purchaseInfo.path("PurchaseUnitID");

        ErpKingdeeMaterialDetail detail = new ErpKingdeeMaterialDetail();
        detail.setMaterialNumber(requiredObjectText(material, "Number", "BD_MATERIAL.Number", materialNumber));
        detail.setMaterialName(requiredLocalizedText(material.path("Name"), "BD_MATERIAL.Name", materialNumber));
        detail.setSpecification(optionalLocalizedText(material.path("Specification")));
        detail.setCategoryCode(requiredObjectText(category, "Number", "BD_MATERIAL.CategoryID.Number", materialNumber));
        detail.setCategoryName(requiredLocalizedText(category.path("Name"), "BD_MATERIAL.CategoryID.Name", materialNumber));
        detail.setUnitName(requiredLocalizedText(purchaseUnit.path("Name"), "BD_MATERIAL.PurchaseUnitID.Name", materialNumber));
        return detail;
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

    private JsonNode firstArrayObject(JsonNode node, String fieldName, String materialNumber) {
        if (!node.isArray() || node.isEmpty() || !node.get(0).isObject()) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    fieldName + " is missing for material " + materialNumber);
        }
        return node.get(0);
    }

    private String requiredObjectText(JsonNode node, String propertyName, String fieldName, String materialNumber) {
        if (!node.isObject()) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    fieldName + " is missing for material " + materialNumber);
        }
        String text = StrUtil.trim(node.path(propertyName).asText(null));
        if (StrUtil.isBlank(text)) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    fieldName + " is blank for material " + materialNumber);
        }
        return text;
    }

    private String requiredLocalizedText(JsonNode node, String fieldName, String materialNumber) {
        String text = optionalLocalizedText(node);
        if (StrUtil.isBlank(text)) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    fieldName + " is blank for material " + materialNumber);
        }
        return text;
    }

    private String optionalLocalizedText(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return StrUtil.trim(node.asText());
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                if (!item.isObject()) {
                    continue;
                }
                String value = StrUtil.emptyToNull(firstNonBlank(
                        StrUtil.trim(item.path("Value").asText(null)),
                        StrUtil.trim(item.path("Name").asText(null))));
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    private String requiredText(JsonNode row, int index, String fieldName) {
        String value = optionalText(row, index);
        if (StrUtil.isBlank(value)) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, fieldName + " is blank");
        }
        return value;
    }

    private String nullableText(JsonNode row, int index) {
        JsonNode value = row.get(index);
        return value == null || value.isNull() ? null : value.asText();
    }

    private String optionalText(JsonNode row, int index) {
        JsonNode value = row.get(index);
        if (value == null || value.isNull()) {
            return "";
        }
        return value.asText();
    }

    private BigDecimal parseDecimal(String text, String fieldName) {
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ex) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, fieldName + " is not a decimal");
        }
    }

    private LocalDateTime parseDateTime(String text, String fieldName) {
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            if (text.contains("T")) {
                return LocalDateTime.parse(text);
            }
            return LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (RuntimeException ex) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, fieldName + " is not a datetime");
        }
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private String toFormUrlEncodedBody(Map<String, String> form) {
        return form.entrySet().stream()
                .map(entry -> encodeFormItem(entry.getKey()) + "=" + encodeFormItem(entry.getValue()))
                .collect(Collectors.joining("&"));
    }

    private String encodeFormItem(String value) {
        return URLEncoder.encode(StrUtil.nullToEmpty(value), StandardCharsets.UTF_8);
    }

}
