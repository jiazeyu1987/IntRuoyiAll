package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ErpKingdeeMaterialClientImplTest {

    @Test
    void preciseMaterialReadRequestsTwoRowsAndRejectsDuplicatesBeforeParsing() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(req -> {
                    String form = ((org.springframework.mock.http.client.MockClientHttpRequest) req).getBodyAsString();
                    var query = JsonUtils.parseTree(java.net.URLDecoder.decode(form.substring(5), StandardCharsets.UTF_8));
                    assertEquals(2, query.path("Limit").asInt());
                    assertEquals("(FNumber in ('A')) and (FUseOrgId.FNumber = '881')", query.path("FilterString").asText());
                })
                .andRespond(withSuccess("[[\"A\"],[\"A\"]]", MediaType.APPLICATION_JSON));
        assertThrows(IllegalStateException.class, () -> new ErpKingdeeMaterialClientImpl(template)
                .fetchUniqueMaterialByNumber(buildProperties("https://k3.example.com", 500), "A"));
        server.verify();
    }
    @Test
    void collectMaterial_rejectsWholeCodeAcrossPagesAndContinuesNormalRows() {
        var client = new ErpKingdeeMaterialClientImpl(new RestTemplate());
        var executor = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);
        var materials = new java.util.ArrayList<ErpKingdeeMaterial>();
        var rejected = new java.util.LinkedHashSet<String>();
        for (String row : List.of(
                "[\"A\",\"First\",\"\",\"CAT\",\"Category\",\"PCS\",\"A\",\"C\",null]",
                "[\"BAD\",\"Before\",\"\",\"CAT\",\"Category\",\"PCS\",\"A\",\"C\",null]",
                "[\"BAD\",\"\",\"\",\"CAT\",\"Category\",\"PCS\",\"A\",\"C\",null]",
                "[\"BAD\",\"After\",\"\",\"CAT\",\"Category\",\"PCS\",\"A\",\"C\",null]",
                "[\"Z\",\"Last\",\"\",\"CAT\",\"Category\",\"PCS\",\"A\",\"C\",null]")) {
            org.springframework.test.util.ReflectionTestUtils.invokeMethod(client, "collectMaterial",
                    JsonUtils.parseTree(row), false, materials, rejected);
        }
        assertEquals(List.of("A", "Z"), materials.stream().map(ErpKingdeeMaterial::getMaterialNumber).toList());
        org.mockito.Mockito.verify(executor).rejectRead(org.mockito.ArgumentMatchers.eq("BAD"),
                org.mockito.ArgumentMatchers.eq("BAD"), org.mockito.ArgumentMatchers.eq("MATERIAL_READ"),
                org.mockito.ArgumentMatchers.any(RuntimeException.class));
    }

    @Test
    void collectMaterial_invalidCursorIsFatalEvenWithBadBusinessData() {
        var client = new ErpKingdeeMaterialClientImpl(new RestTemplate());
        assertThrows(RuntimeException.class, () ->
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(client, "collectMaterial",
                        JsonUtils.parseTree("[\"BAD\",\"\",\"\",\"CAT\",\"Category\",\"PCS\",\"A\",\"C\",\"2026-11-28 08:00:00\",\"not-a-date\"]"),
                        true, new java.util.ArrayList<ErpKingdeeMaterial>(), new java.util.LinkedHashSet<String>()));
    }

    @Test
    void fetchMaterials_preservesDistinctSourceNumbersWithLeadingWhitespace() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess("""
                        [[" PR6004005","Raw source material","","CAT","Category","PCS","A","C","2025-11-14 16:05:20"],
                         ["PR6004005","Different source material","","CAT","Category","PCS","B","C","2025-11-15 09:00:00"]]
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        var rows = new ErpKingdeeMaterialClientImpl(template)
                .fetchMaterials(buildProperties("https://k3.example.com", 500));

        assertEquals(List.of(" PR6004005", "PR6004005"),
                rows.stream().map(ErpKingdeeMaterial::getMaterialNumber).toList());
        assertEquals(List.of("Raw source material", "Different source material"),
                rows.stream().map(ErpKingdeeMaterial::getMaterialName).toList());
        server.verify();
    }

    @Test
    void fetchMaterials_filtersApprovedRowsAndParsesFields() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeMaterialClientImpl client = new ErpKingdeeMaterialClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 500);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("username=kingdee-user")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("BD_MATERIAL")))
                .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andExpect(content().string(containsString("FNumber+%3C%3E+%27%27")))
                .andExpect(content().string(containsString("FDocumentStatus+%3D+%27C%27")))
                .andExpect(content().string(containsString("FCreateDate")))
                .andExpect(content().string(containsString("%22Limit%22%3A500")))
                .andRespond(withSuccess("""
                        [["MAT-001","Product A","12ml","CHLB05_SYS","Finished Goods","PCS","A","C","2025-11-14 16:05:20"]]
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("%22StartRow%22%3A1")))
                .andExpect(content().string(containsString("%22Limit%22%3A500")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<ErpKingdeeMaterial> materials = client.fetchMaterials(properties);

        assertEquals(1, materials.size());
        assertEquals("MAT-001", materials.get(0).getMaterialNumber());
        assertEquals("Product A", materials.get(0).getMaterialName());
        assertEquals("CHLB05_SYS", materials.get(0).getCategoryCode());
        assertEquals("PCS", materials.get(0).getUnitName());
        assertEquals(LocalDateTime.of(2025, 11, 14, 16, 5, 20), materials.get(0).getSourceCreateTime());
        server.verify();
    }

    @Test
    void fetchMaterials_continuesPagingUntilEmptyPage() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeMaterialClientImpl client = new ErpKingdeeMaterialClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 1);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andExpect(content().string(containsString("%22Limit%22%3A1")))
                .andRespond(withSuccess("""
                        [["MAT-001","Product A","12ml","CHLB05_SYS","Finished Goods","PCS","A","C","2025-11-14 16:05:20"]]
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("%22StartRow%22%3A1")))
                .andExpect(content().string(containsString("%22Limit%22%3A1")))
                .andRespond(withSuccess("""
                        [["MAT-002","Product B","24ml","CHLB05_SYS","Finished Goods","PCS","A","C","2025-11-15 09:00:00"]]
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("%22StartRow%22%3A2")))
                .andExpect(content().string(containsString("%22Limit%22%3A1")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<ErpKingdeeMaterial> materials = client.fetchMaterials(properties);

        assertEquals(2, materials.size());
        assertEquals("MAT-001", materials.get(0).getMaterialNumber());
        assertEquals("MAT-002", materials.get(1).getMaterialNumber());
        server.verify();
    }

    @Test
    void fetchMaterials_normalizesUtf8MojibakeChineseText() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeMaterialClientImpl client = new ErpKingdeeMaterialClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 500);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        String responseBody = JsonUtils.toJsonString(List.of(List.of(
                "A002.11.001.000012",
                toUtf8Mojibake("合格证（内贸INT）"),
                toUtf8Mojibake("三类产品（包含 介入手术器械不带配件）（90*65mm）规格型号、数量根据订单变量 黑色 70克书写纸"),
                "CHLB05_SYS",
                "Finished Goods",
                "PCS",
                "A",
                "C",
                "2025-11-14 16:05:20"
        )));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess(responseBody, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<ErpKingdeeMaterial> materials = client.fetchMaterials(properties);

        assertEquals(1, materials.size());
        assertEquals("合格证（内贸INT）", materials.get(0).getMaterialName());
        assertEquals("三类产品（包含 介入手术器械不带配件）（90*65mm）规格型号、数量根据订单变量 黑色 70克书写纸",
                materials.get(0).getSpecification());
        server.verify();
    }

    @Test
    void fetchMaterialsModifiedBetween_usesModifyTimeWindowAndParsesSourceModifyTime() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeMaterialClientImpl client = new ErpKingdeeMaterialClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 500);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("FModifyDate")))
                .andExpect(content().string(containsString("FModifyDate+%3E%3D+%272026-01-01+08%3A30%3A00%27")))
                .andExpect(content().string(containsString("FModifyDate+%3C+%272026-01-02+08%3A30%3A00%27")))
                .andExpect(content().string(containsString("FMATERIALID+ASC")))
                .andRespond(withSuccess("""
                        [["MAT-001","Product A","12ml","CHLB05_SYS","Finished Goods","PCS","A","C","2025-11-14 16:05:20","2026-01-01T09:00:00.123","source-1"]]
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<ErpKingdeeMaterial> materials = client.fetchMaterialsModifiedBetween(properties,
                LocalDateTime.of(2026, 1, 1, 8, 30, 0),
                LocalDateTime.of(2026, 1, 2, 8, 30, 0));

        assertEquals(1, materials.size());
        assertEquals("MAT-001", materials.get(0).getMaterialNumber());
        assertEquals(LocalDateTime.of(2025, 11, 14, 16, 5, 20), materials.get(0).getSourceCreateTime());
        assertEquals(LocalDateTime.of(2026, 1, 1, 9, 0, 0, 123_000_000),
                materials.get(0).getSourceModifyTime());
        server.verify();
    }

    @Test
    void fetchMaterialsModifiedBetween_exposesKingdeeArrayWrappedErrorResponse() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeMaterialClientImpl client = new ErpKingdeeMaterialClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 500);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        [[{"Result":{"ResponseStatus":{"IsSuccess":false,"Errors":[{"Message":"会话信息已丢失，请重新登录"}]}}}]]
                        """, MediaType.APPLICATION_JSON));

        RuntimeException exception = assertThrows(RuntimeException.class, () -> client.fetchMaterialsModifiedBetween(
                properties, LocalDateTime.of(2026, 1, 1, 8, 30),
                LocalDateTime.of(2026, 1, 1, 8, 31)));

        org.junit.jupiter.api.Assertions.assertTrue(exception.getMessage().contains("会话信息已丢失"));
        server.verify();
    }

    @Test
    void fetchMaterialsByNumbers_queriesOnlyTargetMaterial() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeMaterialClientImpl client = new ErpKingdeeMaterialClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 500);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("BD_MATERIAL")))
                .andExpect(content().string(containsString("FNumber+in+%28%27A002.09.002.230396%27%29")))
                .andExpect(content().string(containsString("%22Limit%22%3A1")))
                .andRespond(withSuccess("""
                        [["A002.09.002.230396","外标签 (INT)","造影导管4F 通用","CHLB10_SYS","包装物","张","A","C","2025-11-14 16:05:20","2025-11-14T16:05:20.16"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeMaterial> materials = client.fetchMaterialsByNumbers(properties,
                List.of("A002.09.002.230396"));

        assertEquals(1, materials.size());
        assertEquals("A002.09.002.230396", materials.get(0).getMaterialNumber());
        assertEquals("外标签 (INT)", materials.get(0).getMaterialName());
        assertEquals("包装物", materials.get(0).getCategoryName());
        assertEquals(LocalDateTime.of(2025, 11, 14, 16, 5, 20), materials.get(0).getSourceCreateTime());
        server.verify();
    }

    @Test
    void reconciliationFiltersKeysAndPreservesDuplicatesAcrossSourceIdPages() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        for (int i = 0; i < 3; i++) {
            final int page = i;
            server.expect(requestTo(containsString("ExecuteBillQuery"))).andExpect(req -> {
                String form = ((org.springframework.mock.http.client.MockClientHttpRequest) req).getBodyAsString();
                var query = JsonUtils.parseTree(java.net.URLDecoder.decode(form.substring(5), StandardCharsets.UTF_8));
                String filter = query.path("FilterString").asText();
                org.junit.jupiter.api.Assertions.assertTrue(filter.contains("FNumber in ('A')"));
                if (page > 0) org.junit.jupiter.api.Assertions.assertTrue(filter.contains("FMATERIALID > '" + page + "'"));
                assertEquals("FMATERIALID ASC", query.path("OrderString").asText());
                assertEquals(0, query.path("StartRow").asInt());
            }).andRespond(withSuccess(i == 2 ? "[]" : "[[\"A\",\"Name\",\"Spec\",\"CAT\",\"Category\",\"PCS\",\"A\",\"C\",\"2025-01-02 03:04:05\",\"2026-11-29 12:00:00\"," + (i+1) + "]]", MediaType.APPLICATION_JSON));
        }
        var rows = new ErpKingdeeMaterialClientImpl(template)
                .fetchMaterialsForReconciliation(buildProperties("https://k3.example.com", 1), List.of("A"));
        assertEquals(List.of("A", "A"), rows.stream().map(ErpKingdeeMaterial::getMaterialNumber).toList());
        assertEquals(LocalDateTime.of(2025, 1, 2, 3, 4, 5), rows.get(0).getSourceCreateTime());
        server.verify();
    }

    private static ErpKingdeeProperties buildProperties(String baseUrl, int queryLimit) {
        ErpKingdeeProperties properties = new ErpKingdeeProperties();
        properties.setBaseUrl(baseUrl);
        properties.setAcctId("acct");
        properties.setUsername("kingdee-user");
        properties.setPassword("kingdee-password");
        properties.setLcid(2052);
        properties.getProduct().setQueryLimit(queryLimit);
        return properties;
    }

    private static String toUtf8Mojibake(String text) {
        return new String(text.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1);
    }

}
