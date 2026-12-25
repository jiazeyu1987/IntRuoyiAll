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

    private static final LocalDateTime START = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final String SERVICES = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.";

    private static String inventoryRow(int id, String material, String warehouse, String lot, int qty, boolean change) {
        return "[\"%s\",\"Product\",null,%d,\"%s\",\"Warehouse\",\"%s\",\"PCS\",\"O\",\"Org\",%s%d]"
                .formatted(material, qty, warehouse, lot, change ? "\"2026-01-01 10:00:00\"," : "", id);
    }

    private static void expectPage(MockRestServiceServer server, String filter, String rows) {
        server.expect(requestTo(SERVICES + "DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(header(HttpHeaders.COOKIE, "session=inventory"))
                .andExpect(content().string(containsString(filter)))
                .andExpect(content().string(containsString("FID+ASC")))
                .andRespond(withSuccess(rows, MediaType.APPLICATION_JSON));
    }

    private static void expectChanges(MockRestServiceServer server, String changes) {
        server.expect(requestTo(SERVICES + "AuthService.ValidateUser.common.kdsvc"))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "session=inventory; Path=/"));
        expectPage(server, "FUpdateTime", changes);
        if (!changes.equals("[]")) expectPage(server, "FID+%3E", "[]");
    }

    @Test void autoSnapshotLogsInOnceAndUsesThreeBatchesFor65Groups() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        var client = new ErpKingdeeInventoryClientImpl(rest);
        expectChanges(server, groupRows(1, 65, true));
        for (int first : List.of(1, 33, 65)) {
            int last = Math.min(first + 31, 65);
            expectPage(server, "FMATERIALID.FNumber+%3D+%27M" + first + "%27", groupRows(first, last, false));
            expectPage(server, "FID+%3E+%27" + last + "%27", "[]");
        }
        var rows = client.fetchChangedInventorySnapshot(buildProperties("https://k3.example.com"), START, START.plusDays(1));
        assertEquals(65, rows.size());
        for (int i = 0; i < rows.size(); i++) {
            assertEquals("M" + (i + 1), rows.get(i).getMaterialNumber());
            assertEquals(7, rows.get(i).getQuantity().intValueExact());
        }
        server.verify();
    }

    private static String groupRows(int first, int last, boolean changed) {
        return java.util.stream.IntStream.rangeClosed(first, last)
                .mapToObj(id -> inventoryRow(id, "M" + id, "W", "L", changed ? 1 : 7, changed))
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    @Test void autoSnapshotReadsAllPagesBeforeZeroingMissingGroupsAndRetainsUnchangedLots() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        expectChanges(server, "[" + inventoryRow(1, "M", "W1", "L1", 1, true) + ","
                + inventoryRow(2, "M", "W1", "L2", 2, true) + ","
                + inventoryRow(3, "M", "W2", "L3", 3, true) + ","
                + inventoryRow(4, "M", "W3", "L4", 4, true) + "]");
        expectPage(server, "+or+", "[" + inventoryRow(1, "M", "W1", "L1", 0, false) + "]");
        expectPage(server, "FID+%3E+%271%27", "[" + inventoryRow(3, "M", "W2", "L3", 8, false) + ","
                + inventoryRow(9, "M", "W1", "UNCHANGED", 6, false) + "]");
        expectPage(server, "FID+%3E+%279%27", "[]");
        var rows = new ErpKingdeeInventoryClientImpl(rest)
                .fetchChangedInventorySnapshot(buildProperties("https://k3.example.com"), START, START.plusDays(1));
        assertEquals(List.of("W1", "W1", "W2", "W3"), rows.stream().map(ErpKingdeeInventoryRow::getWarehouseNumber).toList());
        assertEquals(List.of("L1", "UNCHANGED", "L3", "L4"), rows.stream().map(ErpKingdeeInventoryRow::getLotNumber).toList());
        assertEquals(List.of(0, 6, 8, 0), rows.stream().map(row -> row.getQuantity().intValueExact()).toList());
        server.verify();
    }

    @Test void autoSnapshotRejectsUnexpectedGroupsAndRepeatedSourceIds() {
        for (String wrongPage : List.of("[" + inventoryRow(2, "M1", "OTHER", "L", 1, false) + "]",
                groupRows(1, 1, false))) {
            var rest = new RestTemplate();
            var server = MockRestServiceServer.bindTo(rest).build();
            expectChanges(server, groupRows(1, 1, true));
            expectPage(server, "FMATERIALID.FNumber", groupRows(1, 1, false));
            expectPage(server, "FID+%3E", wrongPage);
            assertThrows(IllegalStateException.class, () -> new ErpKingdeeInventoryClientImpl(rest)
                    .fetchChangedInventorySnapshot(buildProperties("https://k3.example.com"), START, START.plusDays(1)));
            server.verify();
        }
    }

    @Test void failedSecondPageMustNotTurnUnseenGroupsIntoZeroStock() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        expectChanges(server, groupRows(1, 2, true));
        expectPage(server, "+or+", groupRows(1, 1, false));
        expectPage(server, "FID+%3E", "{\"IsSuccess\":false,\"Errors\":[{\"Message\":\"query rejected\"}]}");
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> new ErpKingdeeInventoryClientImpl(rest).fetchChangedInventorySnapshot(
                        buildProperties("https://k3.example.com"), START, START.plusDays(1)));
        server.verify();
    }

    @Test void rejectedChangeIsReportedOnceAndCannotBeReplacedByAnotherLotInItsGroup() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        var client = new ErpKingdeeInventoryClientImpl(rest);
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);
        String invalid = inventoryRow(1, "M1", "W", "BAD", 1, true).replace("\"Product\"", "null");
        expectChanges(server, "[" + invalid + "," + inventoryRow(2, "M1", "W", "L", 1, true) + ","
                + inventoryRow(3, "M2", "W", "L", 2, true) + "]");
        expectPage(server, "FMATERIALID.FNumber+%3D+%27M2%27", groupRows(2, 2, false));
        expectPage(server, "FID+%3E", "[]");
        var rows = client.fetchChangedInventorySnapshot(buildProperties("https://k3.example.com"), START, START.plusDays(1));
        assertEquals(2, rows.size());
        org.junit.jupiter.api.Assertions.assertNotNull(rows.get(0).getSourceReadFailure());
        assertEquals("M2", rows.get(1).getMaterialNumber());
        org.mockito.Mockito.verify(executor).rejectRead(org.mockito.Mockito.eq("O|W|M1|BAD"),
                org.mockito.Mockito.eq("M1"), org.mockito.Mockito.eq("INVENTORY_READ"), org.mockito.Mockito.any());
        server.verify();
    }

    @Test void autoSnapshotWithoutChangesDoesNotReadAnyGroups() {
        var rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        expectChanges(server, "[]");
        assertEquals(List.of(), new ErpKingdeeInventoryClientImpl(rest)
                .fetchChangedInventorySnapshot(buildProperties("https://k3.example.com"), START, START.plusDays(1)));
        server.verify();
    }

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
