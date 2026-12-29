package cn.iocoder.yudao.module.erp.service.purchase.sync;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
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

class ErpKingdeeBomClientImplTest {

    @Test
    void fetchApprovedBomByParentMaterialNumber_returnsApprovedUniqueBomRows() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeBomClientImpl client = new ErpKingdeeBomClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 200);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("ENG_BOM")))
                .andExpect(content().string(containsString("FMATERIALID.FNumber+%3D+%27MAT-001%27")))
                .andExpect(content().string(containsString("FDocumentStatus+%3D+%27C%27")))
                .andExpect(content().string(containsString("%22Limit%22%3A200")))
                .andRespond(withSuccess("""
[[310119, "YXN.069.001.1012_V1", "C", "MAT-001", "Parent Product", "Spec P", "A001.02.070.105", "Lace Wire", "0.66", "2", "1", "Pcs", "1", "100", 1, 1]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeBomLine> lines = client.fetchApprovedBomByParentMaterialNumber(properties, "MAT-001");

        assertEquals(1, lines.size());
        assertEquals("310119", lines.get(0).getFid());
        assertEquals("YXN.069.001.1012_V1", lines.get(0).getBomVersion());
        assertEquals("标准BOM", lines.get(0).getBomType());
        assertEquals("MAT-001", lines.get(0).getParentMaterialNumber());
        assertEquals("A001.02.070.105", lines.get(0).getChildMaterialNumber());
        assertEquals(new BigDecimal("2"), lines.get(0).getNumerator());
        assertEquals(new BigDecimal("1"), lines.get(0).getDenominator());
        server.verify();
    }

    @Test
    void fetchApprovedBomByParentMaterialNumber_failsWhenUsageFieldIsInvalid() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeBomClientImpl client = new ErpKingdeeBomClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 200);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
[[310119, "YXN.069.001.1012_V1", "C", "MAT-001", "Parent Product", "Spec P", "A001.02.070.105", "Lace Wire", "0.66", "bad", "1", "Pcs", "1", "100", 1, 1]]
                        """, MediaType.APPLICATION_JSON));

        assertThrows(RuntimeException.class,
                () -> client.fetchApprovedBomByParentMaterialNumber(properties, "MAT-001"));
        server.verify();
    }

    @Test
    void fetchBomLinesModifiedBetween_usesModifyTimeWindowAndStableOrder() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeBomClientImpl client = new ErpKingdeeBomClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com", 200);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(content().string(containsString("FModifyDate+%3E%3D+%272026-06-12+08%3A00%3A00%27")))
                .andExpect(content().string(containsString("FModifyDate+%3C+%272026-06-12+09%3A00%3A00%27")))
                .andExpect(content().string(containsString("FID+ASC")))
                .andRespond(withSuccess("[[310119, \"2026-06-12T08:30:00\"]]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("ENG_BOM")))
                .andExpect(content().string(containsString("FModifyDate")))
                .andExpect(content().string(containsString("FDocumentStatus+%3D+%27C%27")))
                .andExpect(content().string(containsString("FTreeEntity_FEntryID+ASC")))
                .andRespond(withSuccess("""
[[310119, "YXN.069.001.1012_V1", "C", "MAT-001", "Parent Product", "Spec P", "A001.02.070.105", "Lace Wire", "0.66", "2", "1", "Pcs", "2", "100", 1, 1, "2026-06-12T08:30:00"]]
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andRespond(withSuccess("[[310119, \"2026-06-12T08:30:00\"]]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        List<ErpKingdeeBomLine> lines = client.fetchBomLinesModifiedBetween(properties,
                LocalDateTime.of(2026, 6, 12, 8, 0),
                LocalDateTime.of(2026, 6, 12, 9, 0));

        assertEquals(1, lines.size());
        assertEquals("YXN.069.001.1012_V1", lines.get(0).getBomVersion());
        assertEquals("配置BOM", lines.get(0).getBomType());
        assertEquals(LocalDateTime.of(2026, 6, 12, 8, 30), lines.get(0).getSourceModifyTime());
        server.verify();
    }

    @Test
    void incrementalClientRejectsChangedHeaderAfterCompleteDetails() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.anything())
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON).header(HttpHeaders.SET_COOKIE, "session=test"));
        for (String reply : List.of("[[1,\"2026-01-01 01:00:00\"]]",
                "[[1,\"BOM\",\"C\",\"P\",\"Parent\",\"\",\"CHILD\",\"Child\",\"\",1,1,\"PCS\",\"1\",10,1,1,\"2026-01-01 01:00:00\"]]",
                "[[1,\"2026-01-01 02:00:00\"]]")) {
            server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.anything())
                    .andRespond(withSuccess(reply, MediaType.APPLICATION_JSON));
        }
        assertThrows(IllegalStateException.class, () -> new ErpKingdeeBomClientImpl(rest).fetchBomLinesModifiedBetween(
                buildProperties("https://k3.example.com", 200), LocalDateTime.of(2026,1,1,0,0), LocalDateTime.of(2026,1,2,0,0)));
        server.verify();
    }

    private static ErpKingdeeProperties buildProperties(String baseUrl, int queryLimit) {
        ErpKingdeeProperties properties = new ErpKingdeeProperties();
        properties.setBaseUrl(baseUrl);
        properties.setAcctId("acct");
        properties.setUsername("kingdee-user");
        properties.setPassword("kingdee-password");
        properties.setLcid(2052);
        properties.getBom().setQueryLimit(queryLimit);
        return properties;
    }


    @Test
    void incrementalReadsAllPagesWhenConfiguredLimitFallsInsideOneDocument() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        var properties = buildProperties("https://k3.example.com/K3Cloud", 1);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "session=test"));
        String url = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andRespond(withSuccess("[[310119, \"2026-06-12T08:30:00\"]]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[[310119, \"YXN.069.001.1012_V1\", \"C\", \"MAT-001\", \"Parent Product\", \"Spec P\", \"A001.02.070.105\", \"Lace Wire\", \"0.66\", \"2\", \"1\", \"Pcs\", \"1\", \"101\", 1, 1, \"2026-06-12T08:30:00\"]]",MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[[310119, \"YXN.069.001.1012_V1\", \"C\", \"MAT-001\", \"Parent Product\", \"Spec P\", \"A001.02.070.105\", \"Lace Wire\", \"0.66\", \"2\", \"1\", \"Pcs\", \"1\", \"102\", 2, 1, \"2026-06-12T08:30:00\"]]",MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[]",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andRespond(withSuccess("[[310119, \"2026-06-12T08:30:00\"]]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        var rows = new ErpKingdeeBomClientImpl(rest).fetchBomLinesModifiedBetween(properties,
                LocalDateTime.of(2026,1,1,0,0),LocalDateTime.of(2026,1,2,0,0));
        assertEquals(2, rows.size());
        assertEquals("102", rows.get(1).getEntryId());
        server.verify();
    }
    @Test
    void resumeStartsAfterCommittedBillAndEmitsOneCompleteBillAcrossPages() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        var properties = buildProperties("https://k3.example.com/K3Cloud", 1);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "session=test"));
        String url = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andExpect(content().string(containsString("FID+%3E+310118"))).andRespond(withSuccess("[[310119, \"2026-06-12T08:30:00\"]]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[[310119, \"YXN.069.001.1012_V1\", \"C\", \"MAT-001\", \"Parent Product\", \"Spec P\", \"A001.02.070.105\", \"Lace Wire\", \"0.66\", \"2\", \"1\", \"Pcs\", \"1\", \"101\", 1, 1, \"2026-06-12T08:30:00\"]]",MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[[310119, \"YXN.069.001.1012_V1\", \"C\", \"MAT-001\", \"Parent Product\", \"Spec P\", \"A001.02.070.105\", \"Lace Wire\", \"0.66\", \"2\", \"1\", \"Pcs\", \"1\", \"102\", 2, 1, \"2026-06-12T08:30:00\"]]",MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[]",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andRespond(withSuccess("[[310119, \"2026-06-12T08:30:00\"]]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc")).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        var bills = new java.util.ArrayList<List<ErpKingdeeBomLine>>();
        new ErpKingdeeBomClientImpl(rest).streamCompleteBoms(properties, null, LocalDateTime.of(2026, 7, 1, 0, 0),
                "310118", (fid, lines) -> { assertEquals("310119", fid); bills.add(lines); });
        assertEquals(1, bills.size());
        assertEquals(List.of("101", "102"), bills.get(0).stream().map(ErpKingdeeBomLine::getEntryId).toList());
        server.verify();
    }
}
