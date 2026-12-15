package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_REQUEST_FAIL;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID;

@Component
@Slf4j
@RequiredArgsConstructor
public class ErpKingdeeMaterialClientImpl implements ErpKingdeeMaterialClient {

    private static final String AUTH_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
    private static final String QUERY_SERVICE =
            "Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
    private static final String FIELD_KEYS = String.join(",",
            "FNumber",
            "FName",
            "FSpecification",
            "FCategoryID.FNumber",
            "FCategoryID.FName",
            "FBaseUnitId.FName",
            "FForbidStatus",
            "FDocumentStatus",
            "FCreateDate");
    private static final String INCREMENTAL_FIELD_KEYS = FIELD_KEYS + ",FModifyDate";
    private static final int PAGE_LIMIT = 1000;
    // Only Shanghai INT's usage-organization material records are synchronized.
    // Organization numbers are Kingdee business identifiers, not local tenant IDs.
    private static final String MATERIAL_ORGANIZATION_FILTER = "FUseOrgId.FNumber = '881'";
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter ISO_DATE_TIME_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    @Resource
    private ErpKingdeeSyncItemExecutor itemExecutor;

    @Qualifier("erpKingdeeRestTemplate")
    private final RestTemplate restTemplate;

    @Override
    public List<ErpKingdeeMaterial> fetchMaterials(ErpKingdeeProperties properties) {
        long started = System.nanoTime();
        String trace = java.util.UUID.randomUUID().toString();
        int startRow = 0;
        int page = 0;
        String stage = "validate";
        try {
            properties.validateProductSyncConfig();
            log.info("[material-full] trace={} tenant={} stage=login-start clientFactory={}", trace,
                    cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId(),
                    restTemplate.getRequestFactory().getClass().getSimpleName());
            stage = "login";
            String cookieHeader = login(properties);
            log.info("[material-full] trace={} stage=login-complete elapsedMs={}", trace,
                    (System.nanoTime() - started) / 1_000_000);
            int pageLimit = Math.min(PAGE_LIMIT, properties.getProduct().getQueryLimit());
            List<ErpKingdeeMaterial> materials = new ArrayList<>();
        java.util.Set<String> rejectedCodes = new LinkedHashSet<>();
            while (true) {
                page++;
                stage = "page-request";
                long pageStarted = System.nanoTime();
                log.info("[material-full] trace={} stage=page-request page={} startRow={} limit={} accumulated={}",
                        trace, page, startRow, pageLimit, materials.size());
                JsonNode rows = executeBillQuery(properties, cookieHeader, startRow, pageLimit);
                stage = "page-parse";
                if (!rows.isArray()) {
                    throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "BD_MATERIAL response is not an array");
                }
                log.info("[material-full] trace={} stage=page-response page={} startRow={} rows={} fingerprint={} elapsedMs={}",
                        trace, page, startRow, rows.size(),
                        cn.hutool.crypto.digest.DigestUtil.sha256Hex(rows.toString()),
                        (System.nanoTime() - pageStarted) / 1_000_000);
                if (rows.isEmpty()) {
                    break;
                }
                for (JsonNode row : rows) {
                    collectMaterial(row, false, materials, rejectedCodes);
                }
                startRow += rows.size();
            }
            log.info("[material-full] trace={} stage=fetch-complete pages={} rows={} elapsedMs={}",
                    trace, page, materials.size(), (System.nanoTime() - started) / 1_000_000);
            return materials;
        } catch (RuntimeException failure) {
            log.error("[material-full] trace={} stage={} page={} startRow={} elapsedMs={} errorType={}",
                    trace, stage, page, startRow, (System.nanoTime() - started) / 1_000_000,
                    failure.getClass().getName());
            throw failure;
        }
    }

    @Override
    public List<ErpKingdeeMaterial> fetchMaterialsModifiedBetween(ErpKingdeeProperties properties,
                                                                  LocalDateTime windowStart,
                                                                  LocalDateTime windowEnd) {
        properties.validateProductSyncConfig();
        String cookieHeader = login(properties);
        String sourceId = null;
        java.util.Set<String> seenSourceIds = new java.util.HashSet<>();
        int pageLimit = Math.min(PAGE_LIMIT, properties.getProduct().getQueryLimit());
        List<ErpKingdeeMaterial> materials = new ArrayList<>();
        java.util.Set<String> rejectedCodes = new LinkedHashSet<>();
        while (true) {
            JsonNode rows = executeIncrementalBillQuery(properties, cookieHeader, windowStart, windowEnd, sourceId,
                    pageLimit);
            if (!rows.isArray()) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "BD_MATERIAL response is not an array");
            }
            if (rows.isEmpty()) {
                break;
            }
            for (JsonNode row : rows) {
                sourceId = ErpKingdeeSourceIdCursor.advance(row, 10, sourceId);
                if (!seenSourceIds.add(sourceId)) throw new IllegalStateException("Kingdee source ID repeated");
                collectMaterial(row, true, materials, rejectedCodes);
            }

        }
        return materials;
    }

    @Override
    public List<ErpKingdeeMaterial> fetchMaterialsByNumbers(ErpKingdeeProperties properties,
                                                            Collection<String> materialNumbers) {
        properties.validateProductSyncConfig();
        LinkedHashSet<String> normalizedNumbers = materialNumbers.stream()
                .map(StrUtil::trimToEmpty)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (normalizedNumbers.isEmpty()) {
            return List.of();
        }
        String cookieHeader = login(properties);
        JsonNode rows = executeMaterialNumbersBillQuery(properties, cookieHeader, normalizedNumbers, normalizedNumbers.size());
        if (!rows.isArray()) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "BD_MATERIAL by numbers response is not an array");
        }
        List<ErpKingdeeMaterial> materials = new ArrayList<>();
        java.util.Set<String> rejectedCodes = new LinkedHashSet<>();
        for (JsonNode row : rows) {
            collectMaterial(row, true, materials, rejectedCodes);
        }
        return materials;
    }

    @Override
    public List<ErpKingdeeMaterial> fetchMaterialsForReconciliation(ErpKingdeeProperties properties,
                                                                   Collection<String> materialNumbers) {
        if (materialNumbers == null || materialNumbers.isEmpty() || materialNumbers.size() > 100
                || materialNumbers.stream().anyMatch(n -> n == null || n.isBlank() || !n.equals(n.strip())))
            throw new IllegalArgumentException("请提供1到100个有效物料编码");
        properties.validateProductSyncConfig();
        var keys = new LinkedHashSet<>(materialNumbers);
        String filter = keys.stream().map(n -> "'" + n.replace("'", "''") + "'").collect(Collectors.joining(","));
        String cookie = login(properties);
        int limit = Math.min(PAGE_LIMIT, properties.getProduct().getQueryLimit());
        String sourceId = null;
        var seen = new LinkedHashSet<String>();
        List<ErpKingdeeMaterial> materials = new ArrayList<>();
        while (true) {
            Map<String,Object> query = new LinkedHashMap<>();
            query.put("FormId", ErpKingdeeMaterial.FORM_ID);
            query.put("FieldKeys", INCREMENTAL_FIELD_KEYS + ",FMATERIALID");
            query.put("FilterString", "(FNumber in (" + filter + ")) and (" + MATERIAL_ORGANIZATION_FILTER + ")");
            query.put("Limit", limit);
            ErpKingdeeSourceIdCursor.query(query, "FMATERIALID", sourceId);
            MultiValueMap<String,String> body = new LinkedMultiValueMap<>();
            body.add("data", JsonUtils.toJsonString(query));
            var response = restTemplate.postForEntity(buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                    new HttpEntity<>(body, buildFormHeaders(cookie)), String.class);
            var rows = parseJson(response.getBody(), "BD_MATERIAL reconciliation response");
            throwIfKingdeeErrorResponse(rows);
            if (!rows.isArray()) throw new IllegalStateException("对账物料响应不是数组");
            if (rows.isEmpty()) return materials;
            for (var row : rows) {
                sourceId = ErpKingdeeSourceIdCursor.advance(row, 10, sourceId);
                if (!seen.add(sourceId)) throw new IllegalStateException("对账物料来源ID重复");
                var material = buildIncrementalMaterial(row);
                if (!keys.contains(material.getMaterialNumber())) throw new IllegalStateException("对账返回了未请求的物料编码");
                materials.add(material);
            }
        }
    }

    @Override
    public ErpKingdeeMaterial fetchUniqueMaterialByNumber(ErpKingdeeProperties properties, String code) {
        if (code == null || code.isBlank() || !code.equals(code.strip())) throw new IllegalArgumentException("物料编码无效");
        properties.validateProductSyncConfig();
        JsonNode rows = executeMaterialNumbersBillQuery(properties, login(properties), List.of(code), 2);
        if (!rows.isArray() || rows.size() != 1 || !rows.get(0).isArray() || !code.equals(rows.get(0).path(0).textValue()))
            throw new IllegalStateException("按原编码查询未返回唯一匹配物料");
        return buildIncrementalMaterial(rows.get(0));
    }

    private void collectMaterial(JsonNode row, boolean incremental, List<ErpKingdeeMaterial> materials,
                                 java.util.Set<String> rejectedCodes) {
        // Structural damage, unknown identity and invalid cursors cannot be skipped safely.
        if (!row.isArray() || row.size() < (incremental ? 10 : 9)) {
            throw new IllegalStateException("BD_MATERIAL row field count mismatch");
        }
        JsonNode codeNode = row.get(0);
        if (codeNode == null || !codeNode.isTextual() || StrUtil.isBlank(codeNode.asText())) {
            throw new IllegalStateException("BD_MATERIAL FNumber has no reliable identity");
        }
        String code = codeNode.asText();
        if (incremental) parseDateTime(requiredText(row, 9, "FModifyDate"), "FModifyDate");
        try {
            ErpKingdeeMaterial material = incremental ? buildIncrementalMaterial(row) : buildMaterial(row);
            if (!rejectedCodes.contains(code)) materials.add(material);
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException failure) {
            rejectedCodes.add(code);
            materials.removeIf(material -> code.equals(material.getMaterialNumber()));
            itemExecutor.rejectRead(code, code, "MATERIAL_READ",
                    new ErpKingdeeSyncDataException(failure.getMessage()));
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
        query.put("FormId", ErpKingdeeMaterial.FORM_ID);
        query.put("FieldKeys", FIELD_KEYS);
        query.put("FilterString", "(FNumber <> '') and (FDocumentStatus = 'C') and (" + MATERIAL_ORGANIZATION_FILTER + ")");
        query.put("OrderString", "FNumber ASC");
        query.put("StartRow", startRow);
        query.put("Limit", limit);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(query));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), "BD_MATERIAL ExecuteBillQuery response");
        throwIfKingdeeErrorResponse(responseJson);
        return responseJson;
    }

    private JsonNode executeIncrementalBillQuery(ErpKingdeeProperties properties,
                                                 String cookieHeader,
                                                 LocalDateTime windowStart,
                                                 LocalDateTime windowEnd,
                                                 String sourceId,
                                                 int limit) {
        ErpKingdeeIncrementalQuerySpec spec = ErpKingdeeIncrementalQuerySpec.builder()
                .formId(ErpKingdeeMaterial.FORM_ID)
                .fieldKeys(INCREMENTAL_FIELD_KEYS + ",FMATERIALID")
                .baseFilter("(FNumber <> '') and (" + MATERIAL_ORGANIZATION_FILTER + ")")
                .startRow(0)
                .limit(limit)
                .build();

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(ErpKingdeeSourceIdCursor.query(spec.toQuery(windowStart, windowEnd), "FMATERIALID", sourceId)));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), "BD_MATERIAL incremental ExecuteBillQuery response");
        throwIfKingdeeErrorResponse(responseJson);
        return responseJson;
    }

    private JsonNode executeMaterialNumbersBillQuery(ErpKingdeeProperties properties,
                                                     String cookieHeader,
                                                     Collection<String> materialNumbers, int limit) {
        String numberFilter = materialNumbers.stream()
                .map(number -> "'" + number.replace("'", "''") + "'")
                .collect(Collectors.joining(","));
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("FormId", ErpKingdeeMaterial.FORM_ID);
        query.put("FieldKeys", INCREMENTAL_FIELD_KEYS);
        query.put("FilterString", "(FNumber in (" + numberFilter + ")) and (" + MATERIAL_ORGANIZATION_FILTER + ")");
        query.put("OrderString", "FNumber ASC");
        query.put("StartRow", 0);
        query.put("Limit", limit);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("data", JsonUtils.toJsonString(query));
        ResponseEntity<String> response = restTemplate.postForEntity(
                buildServiceUrl(properties.getBaseUrl(), QUERY_SERVICE),
                new HttpEntity<>(body, buildFormHeaders(cookieHeader)),
                String.class);
        JsonNode responseJson = parseJson(response.getBody(), "BD_MATERIAL by numbers ExecuteBillQuery response");
        throwIfKingdeeErrorResponse(responseJson);
        return responseJson;
    }

    private void throwIfKingdeeErrorResponse(JsonNode responseJson) {
        if (responseJson.isObject()) {
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL, responseJson.toString());
        }
        JsonNode responseStatus = responseJson.path(0).path(0).path("Result").path("ResponseStatus");
        if (!responseStatus.isMissingNode() && !responseStatus.path("IsSuccess").asBoolean(true)) {
            throw exception(KINGDEE_PURCHASE_ORDER_REQUEST_FAIL, responseStatus.toString());
        }
    }

    private ErpKingdeeMaterial buildMaterial(JsonNode row) {
        if (!row.isArray() || row.size() < 9) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "BD_MATERIAL row field count mismatch");
        }
        ErpKingdeeMaterial material = new ErpKingdeeMaterial();
        JsonNode numberNode = row.get(0);
        String materialNumber = numberNode == null || numberNode.isNull() ? null : numberNode.asText();
        if (StrUtil.isBlank(materialNumber)) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "FNumber is blank");
        }
        // FNumber is an identity. Source codes with spaces must remain distinct.
        material.setMaterialNumber(materialNumber);
        material.setMaterialName(requiredText(row, 1, "FName"));
        material.setSpecification(optionalText(row, 2));
        material.setCategoryCode(requiredText(row, 3, "FCategoryID.FNumber"));
        material.setCategoryName(requiredText(row, 4, "FCategoryID.FName"));
        material.setUnitName(requiredText(row, 5, "FBaseUnitId.FName"));
        material.setForbidStatus(requiredText(row, 6, "FForbidStatus"));
        material.setDocumentStatus(requiredText(row, 7, "FDocumentStatus"));
        material.setSourceCreateTime(parseOptionalDateTime(optionalText(row, 8), "FCreateDate"));
        return material;
    }

    private ErpKingdeeMaterial buildIncrementalMaterial(JsonNode row) {
        if (!row.isArray() || row.size() < 10) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "BD_MATERIAL incremental row field count mismatch");
        }
        ErpKingdeeMaterial material = buildMaterial(row);
        material.setSourceModifyTime(parseDateTime(requiredText(row, 9, "FModifyDate"), "FModifyDate"));
        return material;
    }

    private LocalDateTime parseOptionalDateTime(String value, String fieldName) {
        return StrUtil.isBlank(value) ? null : parseDateTime(value, fieldName);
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
        if (value == null || value.isNull()) {
            return "";
        }
        return ErpKingdeeTextNormalizer.normalize(value.asText());
    }

    private LocalDateTime parseDateTime(String value, String fieldName) {
        try {
            return LocalDateTime.parse(value, DATE_TIME_FORMATTER);
        } catch (DateTimeParseException ex) {
            try {
                return LocalDateTime.parse(value, ISO_DATE_TIME_FORMATTER);
            } catch (DateTimeParseException isoEx) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, fieldName + " is invalid");
            }
        }
    }

}
