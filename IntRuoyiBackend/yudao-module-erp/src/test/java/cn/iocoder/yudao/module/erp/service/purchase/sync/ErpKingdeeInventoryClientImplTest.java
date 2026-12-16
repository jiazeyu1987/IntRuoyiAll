package cn.iocoder.yudao.module.erp.service.purchase.sync;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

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

class ErpKingdeeInventoryClientImplTest {

    @Test
    void invalidIncrementalCursorIsFatalBeforeRecordIsolation() {
        var client = new ErpKingdeeInventoryClientImpl(new RestTemplate());
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);
        var row = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                "[\"M\",\"Product\",\"spec\",2,\"W\",\"Warehouse\",\"L\",\"PCS\",\"O\",\"Org\",\"invalid-time\"]");
        assertThrows(RuntimeException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(client, "readRow", row, true));
        org.mockito.Mockito.verifyNoInteractions(executor);
    }

    @Test
    void fetchInventoryRows_parsesWarehouseAndOrgFields() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeInventoryClientImpl client = new ErpKingdeeInventoryClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("username=kingdee-user")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("STK_Inventory")))
                .andRespond(withSuccess("""
                        [["MAT-001","产品A","12ml",5.0,"CK001","璞霖仓","LOT001","支","892","上海璞霖医疗器械有限公司"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeInventoryRow> rows = client.fetchInventoryRows(properties);

        assertEquals(1, rows.size());
        assertEquals("MAT-001", rows.get(0).getMaterialNumber());
        assertEquals("CK001", rows.get(0).getWarehouseNumber());
        assertEquals("璞霖仓", rows.get(0).getWarehouseName());
        assertEquals("892", rows.get(0).getStockOrgNumber());
        server.verify();
    }

    @Test
    void fetchInventoryRows_keepsBadGroupIdentityAndContinuesReading() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeInventoryClientImpl client = new ErpKingdeeInventoryClientImpl(restTemplate);
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);

        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("username=kingdee-user")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("STK_Inventory")))
                .andRespond(withSuccess("""
                        [["MAT-001","Product","12ml",5.0,"CK001","Warehouse","LOT001","PCS","892","Org"],
                         ["MAT-BAD","Product","12ml","invalid","CK001","Warehouse","LOT001","PCS","892","Org"],
                         ["MAT-003","Product","12ml",7.0,"CK001","Warehouse","LOT001","PCS","892","Org"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeInventoryRow> rows = client.fetchInventoryRows(properties);

        assertEquals(3, rows.size());
        assertEquals("MAT-001", rows.get(0).getMaterialNumber());
        assertEquals("MAT-BAD", rows.get(1).getMaterialNumber());
        org.junit.jupiter.api.Assertions.assertNotNull(rows.get(1).getSourceReadFailure());
        assertEquals("MAT-003", rows.get(2).getMaterialNumber());
        org.mockito.Mockito.verify(executor).rejectRead(org.mockito.ArgumentMatchers.eq("892|CK001|MAT-BAD|LOT001"),
                org.mockito.ArgumentMatchers.eq("MAT-BAD"), org.mockito.ArgumentMatchers.eq("INVENTORY_READ"),
                org.mockito.ArgumentMatchers.any(RuntimeException.class));
        server.verify();
    }

    @Test
    void fetchInventoryRowsModifiedBetween_usesModifyTimeWindowAndKeepsZeroQuantityRows() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeInventoryClientImpl client = new ErpKingdeeInventoryClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("FUpdateTime")))
                .andExpect(content().string(containsString("FUpdateTime+%3E%3D+%272026-01-01+08%3A30%3A00%27")))
                .andExpect(content().string(containsString("FUpdateTime+%3C+%272026-01-02+08%3A30%3A00%27")))
                .andExpect(content().string(containsString("FID+ASC")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FBaseQty+%3E+0"))))
                .andRespond(withSuccess("""
                        [["MAT-001","产品A","12ml",0,"CK001","璞霖仓","LOT001","支","892","上海璞霖医疗器械有限公司","2026-01-01 09:00:00","source-1"]]
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<ErpKingdeeInventoryRow> rows = client.fetchInventoryRowsModifiedBetween(properties,
                LocalDateTime.of(2026, 1, 1, 8, 30, 0),
                LocalDateTime.of(2026, 1, 2, 8, 30, 0));

        assertEquals(1, rows.size());
        assertEquals("MAT-001", rows.get(0).getMaterialNumber());
        assertEquals(0, rows.get(0).getQuantity().signum());
        assertEquals(LocalDateTime.of(2026, 1, 1, 9, 0, 0), rows.get(0).getSourceModifyTime());
        server.verify();
    }

    @Test
    void fetchInventoryRowsModifiedBetween_parsesKingdeeIsoUpdateTime() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeInventoryClientImpl client = new ErpKingdeeInventoryClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        [["MAT-001","产品A","12ml",0,"CK001","璞霖仓","LOT001","支","892","上海璞霖医疗器械有限公司","2026-03-23T10:44:38.64","source-1"]]
                        """, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<ErpKingdeeInventoryRow> rows = client.fetchInventoryRowsModifiedBetween(properties,
                LocalDateTime.of(2026, 3, 23, 10, 44, 0),
                LocalDateTime.of(2026, 3, 23, 10, 45, 0));

        assertEquals(LocalDateTime.of(2026, 3, 23, 10, 44, 38, 640_000_000),
                rows.get(0).getSourceModifyTime());
        server.verify();
    }

    @Test
    void fetchInventoryRowsModifiedBetween_exposesKingdeeArrayWrappedErrorResponse() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeInventoryClientImpl client = new ErpKingdeeInventoryClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        [[{"Result":{"ResponseStatus":{"IsSuccess":false,"Errors":[{"Message":"元数据中标识为FUpdateTime的字段不存在"}]}}}]]
                        """, MediaType.APPLICATION_JSON));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> client.fetchInventoryRowsModifiedBetween(properties,
                        LocalDateTime.of(2026, 1, 1, 8, 30, 0),
                        LocalDateTime.of(2026, 1, 2, 8, 30, 0)));

        org.assertj.core.api.Assertions.assertThat(ex.getMessage()).contains("FUpdateTime");
        server.verify();
    }

    @Test
    void fetchInventoryGroup_retriesDeadlockOnSameQueryAndThenSucceeds() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        var waits = new java.util.ArrayList<Integer>();
        var client = new ErpKingdeeInventoryClientImpl(rest) {
            @Override void waitBeforeRetry(int attempt) { waits.add(attempt); }
        };
        var properties = buildProperties("https://k3.example.com");
        String authUrl = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
        String queryUrl = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
        server.expect(requestTo(authUrl))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        String deadlock = """
                {"ErrorCode":500,"IsSuccess":false,"Errors":[{"Message":"事务(进程 ID 243)与另一个进程被死锁在 锁 资源上，并且已被选作死锁牺牲品。请重新运行该事务。"}]}
                """;
        for (int i = 0; i < 2; i++) {
            server.expect(requestTo(queryUrl))
                    .andExpect(content().string(containsString("FMATERIALID.FNumber+%3D+%27MAT-001%27")))
                    .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                    .andRespond(withSuccess(i == 0 ? deadlock : "[[\"MAT-001\",\"物料\",null,2,\"CK001\",\"仓库\",\"LOT1\",\"个\",\"892\",\"组织\"]]",
                            MediaType.APPLICATION_JSON));
        }
        server.expect(requestTo(queryUrl))
                .andExpect(content().string(containsString("%22StartRow%22%3A1")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        var rows = client.fetchInventoryGroup(properties, "MAT-001", "892", "CK001");

        assertEquals(1, rows.size());
        assertEquals(List.of(1), waits);
        server.verify();
    }

    @Test
    void fetchInventoryGroup_stopsAfterThreeDeadlockResponses() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        var waits = new java.util.ArrayList<Integer>();
        var client = new ErpKingdeeInventoryClientImpl(rest) {
            @Override void waitBeforeRetry(int attempt) { waits.add(attempt); }
        };
        var properties = buildProperties("https://k3.example.com");
        String authUrl = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
        String queryUrl = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
        server.expect(requestTo(authUrl))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        String deadlock = """
                {"ErrorCode":500,"IsSuccess":false,"Errors":[{"Message":"deadlock victim; retry transaction"}]}
                """;
        for (int i = 0; i < 3; i++) {
            server.expect(requestTo(queryUrl))
                    .andExpect(content().string(containsString("FMATERIALID.FNumber+%3D+%27MAT-001%27")))
                    .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                    .andRespond(withSuccess(deadlock, MediaType.APPLICATION_JSON));
        }

        assertThrows(RuntimeException.class, () -> client.fetchInventoryGroup(properties, "MAT-001", "892", "CK001"));

        assertEquals(List.of(1, 2), waits);
        server.verify();
    }

    @Test
    void incrementalRetryKeepsCursorAndNeverTreatsInventoryDataAsAnError() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        var waits = new java.util.ArrayList<Integer>();
        var client = new ErpKingdeeInventoryClientImpl(rest) {
            @Override void waitBeforeRetry(int attempt) { waits.add(attempt); }
        };
        var properties = buildProperties("https://k3.example.com");
        String authUrl = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc";
        String queryUrl = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
        server.expect(requestTo(authUrl))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        server.expect(requestTo(queryUrl)).andRespond(withSuccess("""
                [["MAT-001","deadlock victim",null,2,"CK001","仓库","LOT1","个","892","组织","2026-01-01 09:00:00","source-1"]]
                """, MediaType.APPLICATION_JSON));
        String deadlock = """
                [[{"Result":{"ResponseStatus":{"IsSuccess":false,"Errors":[{"Message":"deadlock victim"}]}}}]]
                """;
        for (String response : List.of(deadlock, "[]")) {
            server.expect(requestTo(queryUrl))
                    .andExpect(content().string(containsString("source-1")))
                    .andExpect(content().string(containsString("2026-01-01+08%3A30%3A00")))
                    .andExpect(content().string(containsString("2026-01-02+08%3A30%3A00")))
                    .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
        }

        var rows = client.fetchInventoryRowsModifiedBetween(properties,
                LocalDateTime.of(2026, 1, 1, 8, 30), LocalDateTime.of(2026, 1, 2, 8, 30));

        assertEquals(1, rows.size());
        assertEquals(List.of(1), waits);
        server.verify();
    }

    private static ErpKingdeeProperties buildProperties(String baseUrl) {
        ErpKingdeeProperties properties = new ErpKingdeeProperties();
        properties.setBaseUrl(baseUrl);
        properties.setAcctId("acct");
        properties.setUsername("kingdee-user");
        properties.setPassword("kingdee-password");
        properties.setLcid(2052);
        return properties;
    }


    @Test void completeInventoryGroupIncludesUnchangedAndZeroQuantityLots() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        var properties = buildProperties("https://k3.example.com");
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "session=test"));
        String url = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
        server.expect(requestTo(url))
                .andExpect(content().string(containsString("FMATERIALID.FNumber+%3D+%27MAT-001%27")))
                .andExpect(content().string(containsString("FStockOrgId.FNumber+%3D+%27892%27")))
                .andExpect(content().string(containsString("FStockId.FNumber+%3D+%27CK001%27")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FUpdateTime"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FBaseQty+%3E+0"))))
                .andRespond(withSuccess("""
                    [["MAT-001","物料",null,2,"CK001","仓库","LOT1","个","892","组织"],
                     ["MAT-001","物料",null,8,"CK001","仓库","LOT2","个","892","组织"],
                     ["MAT-001","物料",null,0,"CK001","仓库","LOT3","个","892","组织"]]
                    """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("%22StartRow%22%3A3")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        var rows = new ErpKingdeeInventoryClientImpl(rest).fetchInventoryGroup(properties,"MAT-001","892","CK001");
        assertEquals(3, rows.size());
        assertEquals(0,new java.math.BigDecimal("10").compareTo(rows.stream()
                .map(ErpKingdeeInventoryRow::getQuantity).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add)));
        server.verify();
    }
}
