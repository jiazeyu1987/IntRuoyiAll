package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestTemplate;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ErpKingdeeMaterialOrganizationTest {
    @ParameterizedTest
    @ValueSource(strings = {"full", "incremental", "numbers", "retry"})
    void allMaterialReadPathsRestrictUsageOrganizationOnEveryPage(String path) {
        var template = new RestTemplate();
        var server = MockRestServiceServer.bindTo(template).build();
        var client = new ErpKingdeeMaterialClientImpl(template);
        var properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://k3.example.com");
        properties.setAcctId("acct");
        properties.setUsername("user");
        properties.setPassword("password");
        properties.setLcid(2052);
        properties.getProduct().setQueryLimit(1);
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "session=test; Path=/"));
        RequestMatcher organization = request -> {
            String body = ((MockClientHttpRequest) request).getBodyAsString();
            var query = JsonUtils.parseTree(URLDecoder.decode(body.substring(5), StandardCharsets.UTF_8));
            String filter = query.path("FilterString").asText();
            assertTrue(filter.contains("and (FUseOrgId.FNumber = '881')"), filter);
            assertFalse(filter.contains("FCreateOrgId"), "Allocated copies must not be selected by their creation organization");
            if (path.equals("incremental")) assertTrue(filter.contains("FModifyDate"), filter);
            if (List.of("numbers", "retry").contains(path))
                assertTrue(filter.contains("FNumber in ('AW.129.01')"), filter);
        };
        server.expect(requestTo(containsString("ExecuteBillQuery"))).andExpect(organization)
                .andRespond(withSuccess("""
                        [["AW.129.01","Shanghai material","","CAT","Category","PCS","A","C","2026-11-30T14:07:20","1070639"]]
                        """, MediaType.APPLICATION_JSON));
        if (List.of("full", "incremental").contains(path)) {
            server.expect(requestTo(containsString("ExecuteBillQuery"))).andExpect(organization)
                    .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        }
        var materials = switch (path) {
            case "full" -> client.fetchMaterials(properties);
            case "incremental" -> client.fetchMaterialsModifiedBetween(properties,
                    LocalDateTime.of(2026, 11, 27, 0, 0), LocalDateTime.of(2026, 12, 1, 0, 0));
            case "numbers" -> client.fetchMaterialsByNumbers(properties, List.of("AW.129.01"));
            case "retry" -> List.of(client.fetchUniqueMaterialByNumber(properties, "AW.129.01"));
            default -> throw new IllegalArgumentException(path);
        };
        assertEquals(1, materials.size());
        assertEquals("AW.129.01", materials.get(0).getMaterialNumber());
        server.verify();
    }
}
