package cn.iocoder.yudao.module.erp.service.purchase.sync;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ErpKingdeeProductionOrderClientImplTest {
    private ErpKingdeeProductionOrderClientImpl clientWithFailureReporting(RestTemplate rest) {
        var client = new ErpKingdeeProductionOrderClientImpl(rest);
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.mockito.Mockito.doAnswer(invocation -> { throw (RuntimeException) invocation.getArgument(3); })
                .when(executor).rejectRead(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);
        return client;
    }

    @org.junit.jupiter.api.Test
    void rejectedLineDiscardsAllRowsOfItsSourceBill() {
        var client = new ErpKingdeeProductionOrderClientImpl(new org.springframework.web.client.RestTemplate());
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);
        java.util.List<com.fasterxml.jackson.databind.JsonNode> rows = new java.util.ArrayList<>();
        for (String id : java.util.List.of("1", "2", "2", "3")) {
            var row = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
            for (int i = 0; i < 25; i++) row.add("");
            row.set(0, com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.textNode(id));
            row.set(1, com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.textNode("B" + id));
            for (int index : new int[] {2, 4, 5, 7, 11}) row.set(index,
                    com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.textNode("1"));
            row.set(3, com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.textNode("2026-01-01 00:00:00"));
            row.set(24, com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.textNode("2026-01-01 00:00:00"));
            row.set(21, com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.booleanNode(false));
            rows.add(row);
        }
        ((com.fasterxml.jackson.databind.node.ArrayNode) rows.get(2)).set(7,
                com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.textNode("invalid"));
        java.util.List<ErpKingdeeProductionOrder> result = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                client, "parseCompleteOrders", rows, false);
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("1", "3"),
                result.stream().map(ErpKingdeeProductionOrder::getFid).toList());
        org.mockito.Mockito.verify(executor).rejectRead(org.mockito.Mockito.eq("2"), org.mockito.Mockito.eq("B2"),
                org.mockito.Mockito.eq("READ"), org.mockito.Mockito.any(RuntimeException.class));
    }


    private static final String EXPECTED_SAVE_FIELDS_JSON = "[\"FPrdOrgId\",\"FMaterialId\",\"FUnitId\",\"FQty\","
            + "\"FPlanStartDate\",\"FPlanFinishDate\",\"FSrcBillNo\",\"FLot\",\"FBillNo\",\"FDate\"]";

    @Test
    void fetchProductionOrders_usesConfiguredEndpointAndParsesRows() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("username=kingdee-user")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("%22Limit%22%3A500")))
                .andExpect(content().string(containsString("FWorkShopID.FName")))
                .andExpect(content().string(containsString("FBomId.FNumber")))
                .andExpect(content().string(containsString("FMaterialId.F_PAEZ_TUHAO")))
                .andExpect(content().string(containsString("FMaterialId.F_PAEZ_REFNO")))
                .andExpect(content().string(containsString("FPrdOrgId.FNumber")))
                .andExpect(content().string(containsString("FPrdOrgId.FName")))
                .andExpect(content().string(containsString("FISBACKFLUSH")))
                .andExpect(content().string(containsString("FMaterialId.FMnemonicCode")))
                .andExpect(content().string(containsString("FScheduleStatus")))
                .andExpect(content().string(containsString("FCreateDate")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("F_PAEZ_Remark1"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FBizStatus"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("F_PAEZ_PaiChanStatus"))))
                .andExpect(content().string(containsString("FBillNo+%3C%3E+%27%27")))
                .andExpect(content().string(containsString("FMaterialId.FNumber+%3C%3E+%27%27")))
                .andExpect(content().string(containsString("FDocumentStatus+%3C%3E+%27Z%27")))
                .andExpect(content().string(containsString("FDate+%3E%3D+%272025-06-10%27")))
                .andExpect(content().string(containsString("FDate+%3C%3D+%272026-06-10%27")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FStatus+%3C%3E+%275%27"))))
                .andRespond(withSuccess("""
                        [[310119,"881MO091049","A","2026-03-25T00:00:00","A001.01.053.001","ABS","TR558A",1.0,"2026-03-25T00:00:00","2026-03-25T00:00:00"," ","1","kg","千克","BATCH-001","组装车间","BOM-2026-01","255ACSXXXX","REF-2026-001","100","生产组织",true,"SHAQ002-1","1","2026-03-24T09:15:00"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeProductionOrder> orders = client.fetchProductionOrdersByBillDateRange(
                properties, LocalDate.of(2025, 6, 10), LocalDate.of(2026, 6, 10));

        assertEquals(1, orders.size());
        assertEquals("310119", orders.get(0).getFid());
        assertEquals("881MO091049", orders.get(0).getBillNo());
        assertEquals(LocalDateTime.of(2026, 3, 24, 9, 15), orders.get(0).getSourceCreateTime());
        assertEquals("A001.01.053.001", orders.get(0).getMaterialNumber());
        assertEquals("kg", orders.get(0).getUnitCode());
        assertEquals("千克", orders.get(0).getUnitName());
        assertEquals("BATCH-001", orders.get(0).getBatchNumber());
        assertEquals("组装车间", orders.get(0).getWorkshopName());
        assertEquals("BOM-2026-01", orders.get(0).getBomVersion());
        assertEquals("是", orders.get(0).getPickMode());
        assertEquals("SHAQ002-1", orders.get(0).getAuxiliaryCode());
        assertEquals("1", orders.get(0).getBusinessStatus());
        assertEquals("255ACSXXXX", orders.get(0).getDrawingNumber());
        assertEquals("REF-2026-001", orders.get(0).getRefNo());
        assertEquals("100", orders.get(0).getProductionOrgNumber());
        assertEquals("生产组织", orders.get(0).getProductionOrgName());
        assertEquals("1", orders.get(0).getScheduleStatus());
        server.verify();
    }

    @Test
    void fetchProductionOrdersByBillDateRange_usesBillDateWindowAndParsesBillDate() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("FDate+%3E%3D+%272025-06-10%27")))
                .andExpect(content().string(containsString("FDate+%3C%3D+%272026-06-10%27")))
                .andRespond(withSuccess("""
                        [[310121,"123123123","C","2026-03-19T00:00:00","A001.01.053.001","ABS","TR558A-MNP-1",12.0,"","","","2","Pcs","Pcs","","","","","","","",false,null,null,"2026-03-18T10:20:00"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeProductionOrder> orders = client.fetchProductionOrdersByBillDateRange(
                properties, LocalDate.of(2025, 6, 10), LocalDate.of(2026, 6, 10));

        assertEquals(1, orders.size());
        assertEquals("123123123", orders.get(0).getBillNo());
        assertEquals(LocalDateTime.of(2026, 3, 19, 0, 0), orders.get(0).getBillDate());
        assertEquals("2", orders.get(0).getStatus());
        assertEquals("否", orders.get(0).getPickMode());
        assertEquals("", orders.get(0).getAuxiliaryCode());
        assertEquals("2", orders.get(0).getBusinessStatus());
        assertEquals("", orders.get(0).getScheduleStatus());
        server.verify();
    }

    @Test
    void fetchProductionOrdersByBillDateRange_doesNotFilterFinishedStatusVisibleInErpList() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("FDate+%3E%3D+%272025-06-10%27")))
                .andExpect(content().string(containsString("FDate+%3C%3D+%272026-06-10%27")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FStatus+%3C%3E+%275%27"))))
                .andRespond(withSuccess("""
                        [[310121,"881MO101245","C","2026-08-20T00:00:00","A011.002.1085","1.5-2.7F管胚","0.80*1.18*1000mm",100.0,"","","","5","支","支","","中试车间1","BOM-2026-08","","","","",null,"","","2026-08-19T11:00:00"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeProductionOrder> orders = client.fetchProductionOrdersByBillDateRange(
                properties, LocalDate.of(2025, 6, 10), LocalDate.of(2026, 6, 10));

        assertEquals(1, orders.size());
        assertEquals("881MO101245", orders.get(0).getBillNo());
        assertEquals("5", orders.get(0).getStatus());
        assertEquals("5", orders.get(0).getBusinessStatus());
        assertNull(orders.get(0).getPickMode());
        server.verify();
    }

    @Test
    void fetchProductionOrdersModifiedBetween_usesModifyTimeWindowAndStableOrder() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("FModifyDate")))
                .andExpect(content().string(containsString("FModifyDate+%3E%3D+%272026-06-12+08%3A00%3A00%27")))
                .andExpect(content().string(containsString("FModifyDate+%3C+%272026-06-12+09%3A00%3A00%27")))
                .andExpect(content().string(containsString("FModifyDate+ASC")))
                .andExpect(content().string(containsString("FBillNo+%3C%3E+%27%27")))
                .andExpect(content().string(containsString("FMaterialId.FNumber+%3C%3E+%27%27")))
                .andRespond(withSuccess("""
                        [[310121,"123123123","C","2026-03-19T00:00:00","A001.01.053.001","ABS","TR558A-MNP-1",12.0,"","","","2","Pcs","Pcs","","","","DRAWING-001","REF-001","100","生产组织",false,"MNEMONIC-001","2","2026-03-18T09:30:00","2026-06-12T08:30:00"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeProductionOrder> orders = client.fetchProductionOrdersModifiedBetween(properties,
                LocalDateTime.of(2026, 6, 12, 8, 0),
                LocalDateTime.of(2026, 6, 12, 9, 0));

        assertEquals(1, orders.size());
        assertEquals("123123123", orders.get(0).getBillNo());
        assertEquals(LocalDateTime.of(2026, 6, 12, 8, 30), orders.get(0).getSourceModifyTime());
        assertEquals("否", orders.get(0).getPickMode());
        assertEquals("MNEMONIC-001", orders.get(0).getAuxiliaryCode());
        assertEquals("2", orders.get(0).getScheduleStatus());
        server.verify();
    }

    @Test
    void getProductionOrderByBillNo_queriesActiveProductionOrderByBillNo() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("FBillNo+%3D+%27WO-001%27")))
                .andExpect(content().string(containsString("FUnitId.FNumber")))
                .andExpect(content().string(containsString("FUnitId.FName")))
                .andExpect(content().string(containsString("FLot.FNumber")))
                .andExpect(content().string(containsString("FPrdOrgId.FNumber")))
                .andExpect(content().string(containsString("FDocumentStatus+%3C%3E+%27Z%27")))
                .andRespond(withSuccess("""
                        [[310119,"WO-001","A","2026-06-12T08:00:00","MAT-001","ABS","TR558A",12,"2026-06-12T08:00:00","2026-06-12T08:00:00","SO-001","1","kg","千克","BATCH-WO-001","","","","","100","生产组织",true,"WO-MEMO","1","2026-06-11T13:00:00"]]
                        """, MediaType.APPLICATION_JSON));

        ErpKingdeeProductionOrder order = client.getProductionOrderByBillNo(properties, "WO-001");

        assertEquals("310119", order.getFid());
        assertEquals("WO-001", order.getBillNo());
        assertEquals("MAT-001", order.getMaterialNumber());
        assertEquals("kg", order.getUnitCode());
        assertEquals("千克", order.getUnitName());
        assertEquals("BATCH-WO-001", order.getBatchNumber());
        assertEquals("100", order.getProductionOrgNumber());
        assertEquals("是", order.getPickMode());
        assertEquals("WO-MEMO", order.getAuxiliaryCode());
        assertEquals("1", order.getBusinessStatus());
        assertEquals("1", order.getScheduleStatus());
        server.verify();
    }

    @Test
    void fetchProductionOrdersByBillNos_queriesBillsWithoutActiveStatusFilter() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("FBillNo+%3D+%27WO-VOID%27")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FDocumentStatus+%3C%3E+%27Z%27"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FStatus+%3C%3E+%275%27"))))
                .andRespond(withSuccess("""
                        [[310122,"WO-VOID","Z","2026-06-12T08:00:00","MAT-001","ABS","TR558A",12,"2026-06-12T08:00:00","2026-06-12T08:00:00","SO-001","1","kg","千克","BATCH-VOID","","","","","","",null,"","","2026-06-11T13:00:00"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeProductionOrder> orders =
                client.fetchProductionOrdersByBillNos(properties, List.of("WO-VOID"));

        assertEquals(1, orders.size());
        assertEquals("WO-VOID", orders.get(0).getBillNo());
        assertEquals("Z", orders.get(0).getDocumentStatus());
        server.verify();
    }

    @Test
    void getProductionOrderByBillNo_rejectsTruncatedRow() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("FBillNo+%3D+%27WO-MIN%27")))
                .andRespond(withSuccess("""
                        [[310123,"WO-MIN","A","2026-06-12T08:00:00","MAT-001","ABS","TR558A",12,"","","","1"]]
                        """, MediaType.APPLICATION_JSON));

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> client.getProductionOrderByBillNo(properties, "WO-MIN"));
        assertThat(error.getMessage()).contains("expected=25", "actual=12");
        server.verify();
    }

    @Test
    void getProductionOrderByBillNo_rejectsInvalidBackflushType() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andRespond(withSuccess("""
                        [[310119,"WO-INVALID","C","2026-06-12T00:00:00","MAT-001","物料","规格",12,"","","","4","kg","千克","","","","","","100","生产组织","yes","助记码","1","2026-06-11T13:00:00"]]
                        """, MediaType.APPLICATION_JSON));

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> client.getProductionOrderByBillNo(buildProperties("https://k3.example.com"), "WO-INVALID"));

        assertThat(error.getMessage()).contains("FISBACKFLUSH is not a boolean");
        server.verify();
    }

    @Test
    void fetchProductionOrdersModifiedBetween_rejectsMissingModifyTime() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andRespond(withSuccess("""
                        [[310119,"WO-INVALID","C","2026-06-12T00:00:00","MAT-001","物料","规格",12,"","","","4","kg","千克","","","","","","100","生产组织",true,"助记码","1","2026-06-11T13:00:00",null]]
                        """, MediaType.APPLICATION_JSON));

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> client.fetchProductionOrdersModifiedBetween(buildProperties("https://k3.example.com"),
                        LocalDateTime.of(2026, 6, 12, 0, 0), LocalDateTime.of(2026, 6, 13, 0, 0)));

        assertThat(error.getMessage()).contains("FModifyDate is blank");
        server.verify();
    }

    @Test
    void getProductionOrderByBillNo_throwsRealKingdeeQueryErrorWhenFieldMetadataIsInvalid() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FIssueType"))))
                .andRespond(withSuccess("""
                        [[{"Result":{"ResponseStatus":{"ErrorCode":500,"IsSuccess":false,"Errors":[{"FieldName":null,"Message":"元数据中标识为FIssueType的字段不存在","DIndex":0}],"SuccessEntitys":[],"SuccessMessages":[],"MsgCode":9}}}]]
                        """, MediaType.APPLICATION_JSON));

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> client.getProductionOrderByBillNo(properties, "WO-ERR"));

        assertThat(exception.getMessage())
                .contains("PRD_MO ExecuteBillQuery failed")
                .contains("元数据中标识为FIssueType的字段不存在");
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_viewsTemplateSavesAndSubmitsPrdMo() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        expectNoDuplicate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.View.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("TEMPLATE-MO-001")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true},"Result":{
                          "FID":999,
                          "FBillNo":"TEMPLATE-MO-001",
                          "FBillType":{"FNumber":"SCDD01_SYS"},
                          "FPrdOrgId":{"FNumber":"100"},
                          "FWorkShopID":{"FNumber":"WS-01"},
                          "FOwnerTypeId":"BD_OwnerOrg",
                          "FOwnerId":{"FNumber":"100"},
                          "FTreeEntity":[{
                            "FMaterialId":{"FNumber":"OLD-MAT"},
                            "FUnitId":{"FNumber":"kg"},
                            "FQty":1,
                            "FPlanStartDate":"2026-06-01T00:00:00",
                            "FPlanFinishDate":"2026-06-01T00:00:00"
                          }]
                        }}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Save.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("%22NumberSearch%22%3Atrue")))
                .andExpect(request -> {
                    String decodedBody = URLDecoder.decode(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) request)
                                    .getBodyAsString(StandardCharsets.UTF_8),
                            StandardCharsets.UTF_8);
                    int entryOrgIndex = decodedBody.indexOf("\"FTreeEntity\":[{\"FPrdOrgId\"");
                    int entryMaterialIndex = decodedBody.indexOf("\"FMaterialId\"", entryOrgIndex);
                    assertThat(decodedBody)
                            .contains("\"NeedUpDateFields\":" + EXPECTED_SAVE_FIELDS_JSON)
                            .contains("\"FTreeEntity\":[{")
                            .contains("\"FPrdOrgId\":{\"FNumber\":\"100\"}")
                            .contains("\"FMaterialId\":{\"FNumber\":\"MAT-001\"}")
                            .contains("\"FUnitId\":{\"FNumber\":\"kg\"}");
                    assertThat(entryOrgIndex).isGreaterThanOrEqualTo(0);
                    assertThat(entryMaterialIndex).isGreaterThan(entryOrgIndex);
                })
                .andExpect(content().string(containsString("WO-001")))
                .andExpect(content().string(containsString("MAT-001")))
                .andExpect(content().string(containsString("BATCH-WO-001")))
                .andExpect(content().string(containsString("2026-06-12")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Submit.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("WO-001")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));

        ErpKingdeeProductionOrderCreateResult result =
                client.createAndSubmitProductionOrder(properties, buildCreateRequest());

        assertEquals("310119", result.getErpFid());
        assertEquals("WO-001", result.getErpBillNo());
        assertEquals(Boolean.TRUE, result.getSaved());
        assertEquals(Boolean.TRUE, result.getSubmitted());
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_usesRequestProductionOrgWhenViewTemplateOmitsPrdOrg() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        expectNoDuplicate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.View.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("TEMPLATE-MO-001")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true},"Result":{
                          "FID":999,
                          "FBillNo":"TEMPLATE-MO-001",
                          "FBillType":{"FNumber":"SCDD01_SYS"},
                          "FTreeEntity":[{"FMaterialId":{"FNumber":"OLD-MAT"},"FUnitId":{"FNumber":"kg"},"FQty":1}]
                        }}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Save.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("%22FPrdOrgId%22%3A%7B%22FNumber%22%3A%22100%22%7D")))
                .andExpect(request -> {
                    String body = URLDecoder.decode(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) request)
                                    .getBodyAsString(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
                    assertThat(body).contains("\"NeedUpDateFields\":" + EXPECTED_SAVE_FIELDS_JSON);
                })
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Submit.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));

        ErpKingdeeProductionOrderCreateRequest request = buildCreateRequest();
        request.setProductionOrgNumber("100");
        ErpKingdeeProductionOrderCreateResult result =
                client.createAndSubmitProductionOrder(properties, request);

        assertEquals("310119", result.getErpFid());
        assertEquals("WO-001", result.getErpBillNo());
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_preservesTemplateViewOrgAndMaterialWhenRequestMatchesTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        expectNoDuplicate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.View.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true},"Result":{
                          "FID":999,
                          "FBillNo":"TEMPLATE-MO-001",
                          "FBillType":{"FNumber":"SCDD01_SYS"},
                          "FPrdOrgId":{"FNumber":"100","FName":"正式生产组织"},
                          "FTreeEntity":[{
                            "FMaterialId":{"FNumber":"MAT-001","FName":"正式模板物料"},
                            "FUnitId":{"FNumber":"kg"},
                            "FQty":1
                          }]
                        }}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Save.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(request -> {
                    String decodedBody = URLDecoder.decode(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) request)
                                    .getBodyAsString(StandardCharsets.UTF_8),
                            StandardCharsets.UTF_8);
                    assertThat(decodedBody)
                            .contains("\"FPrdOrgId\":{\"FNumber\":\"100\",\"FName\":\"正式生产组织\"}")
                            .contains("\"FMaterialId\":{\"FNumber\":\"MAT-001\",\"FName\":\"正式模板物料\"}")
                            .doesNotContain("\"FPrdOrgId\":{\"FNumber\":\"881\"}");
                })
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Submit.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));

        ErpKingdeeProductionOrderCreateRequest request = buildCreateRequest();
        request.setProductionOrgNumber("881");
        ErpKingdeeProductionOrderCreateResult result =
                client.createAndSubmitProductionOrder(properties, request);

        assertEquals("310119", result.getErpFid());
        assertEquals("WO-001", result.getErpBillNo());
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_allowsDuplicateCheckRowsWithMinimalFields() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("FBillNo+%3D+%27WO-001%27")))
                .andExpect(content().string(containsString("FieldKeys%22%3A%22FBillNo%22")))
                .andRespond(withSuccess("""
                        []
                        """, MediaType.APPLICATION_JSON));
        expectTemplate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Save.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("WO-001")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Submit.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));

        ErpKingdeeProductionOrderCreateResult result =
                client.createAndSubmitProductionOrder(properties, buildCreateRequest());

        assertEquals("310119", result.getErpFid());
        assertEquals("WO-001", result.getErpBillNo());
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_usesTemplateEntryUnitWhenRequested() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        expectNoDuplicate(server);
        expectTemplate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Save.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andExpect(content().string(containsString("WO-001")))
                .andExpect(content().string(containsString("MAT-001")))
                .andExpect(content().string(containsString("kg")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Submit.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));

        ErpKingdeeProductionOrderCreateRequest request = buildCreateRequest();
        request.setUnitNumber(null);
        request.setUseTemplateEntryUnit(Boolean.TRUE);

        ErpKingdeeProductionOrderCreateResult result =
                client.createAndSubmitProductionOrder(properties, request);

        assertEquals("310119", result.getErpFid());
        assertEquals("WO-001", result.getErpBillNo());
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_rejectsMissingTemplateEntryUnitWhenRequested() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        expectNoDuplicate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.View.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true},"Result":{
                          "FID":999,
                          "FBillNo":"TEMPLATE-MO-001",
                          "FPrdOrgId":{"FNumber":"100"},
                          "FTreeEntity":[{"FMaterialId":{"FNumber":"OLD-MAT"},"FQty":1}]
                        }}}
                        """, MediaType.APPLICATION_JSON));
        ErpKingdeeProductionOrderCreateRequest request = buildCreateRequest();
        request.setUnitNumber(null);
        request.setUseTemplateEntryUnit(Boolean.TRUE);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> client.createAndSubmitProductionOrder(properties, request));

        assertThat(exception.getMessage()).contains("template FUnitId");
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_includesSavePayloadSummaryWhenSaveFails() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        expectNoDuplicate(server);
        expectTemplate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Save.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":false,"Errors":[{"Message":"请先录入生产组织(FPrdOrgId)的内容（物料编码(FMaterialId)）！"}]}}}
                        """, MediaType.APPLICATION_JSON));

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> client.createAndSubmitProductionOrder(properties, buildCreateRequest()));

        assertThat(exception.getMessage())
                .contains("PRD_MO Save payload summary")
                .contains("needUpdateFields=[FPrdOrgId, FMaterialId, FUnitId, FQty, FPlanStartDate, FPlanFinishDate, FSrcBillNo, FLot, FBillNo, FDate]")
                .contains("entryProductionOrgNumber=100")
                .contains("productionOrgNumber=100")
                .contains("materialNumber=MAT-001")
                .contains("entryKey=FTreeEntity");
        server.verify();
    }

    @Test
    void createAndSubmitProductionOrder_throwsWithSavedFidWhenSubmitFails() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionOrderClientImpl client = clientWithFailureReporting(restTemplate);
        ErpKingdeeProperties properties = buildProperties("https://k3.example.com");
        properties.getProductionOrder().setTemplateBillNo("TEMPLATE-MO-001");

        expectLogin(server);
        expectNoDuplicate(server);
        expectTemplate(server);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Save.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true,"SuccessEntitys":[{"Id":310119,"Number":"WO-001"}]}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.Submit.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":false,"Errors":[{"Message":"submit denied"}]}}}
                        """, MediaType.APPLICATION_JSON));

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> client.createAndSubmitProductionOrder(properties, buildCreateRequest()));

        org.assertj.core.api.Assertions.assertThat(exception.getMessage())
                .contains("WO-001")
                .contains("310119");
        server.verify();
    }

    private static ErpKingdeeProperties buildProperties(String baseUrl) {
        ErpKingdeeProperties properties = new ErpKingdeeProperties();
        properties.setBaseUrl(baseUrl);
        properties.setAcctId("acct");
        properties.setUsername("kingdee-user");
        properties.setPassword("kingdee-password");
        properties.setLcid(2052);
        properties.getProductionOrder().setQueryLimit(500);
        return properties;
    }

    private static ErpKingdeeProductionOrderCreateRequest buildCreateRequest() {
        return ErpKingdeeProductionOrderCreateRequest.builder()
                .billNo("WO-001")
                .templateBillNo("TEMPLATE-MO-001")
                .materialNumber("MAT-001")
                .unitNumber("kg")
                .quantity(new BigDecimal("12"))
                .plannedStartDate(LocalDateTime.of(2026, 6, 12, 8, 0))
                .plannedFinishDate(LocalDateTime.of(2026, 6, 12, 8, 0))
                .sourceBillNo("SO-001")
                .batchNumber("BATCH-WO-001")
                .build();
    }

    private static void expectLogin(MockRestServiceServer server) {
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("username=kingdee-user")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
    }

    private static void expectNoDuplicate(MockRestServiceServer server) {
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("FBillNo+%3D+%27WO-001%27")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    }

    private static void expectTemplate(MockRestServiceServer server) {
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.View.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("PRD_MO")))
                .andRespond(withSuccess("""
                        {"Result":{"ResponseStatus":{"IsSuccess":true},"Result":{
                          "FID":999,
                          "FBillNo":"TEMPLATE-MO-001",
                          "FBillType":{"FNumber":"SCDD01_SYS"},
                          "FPrdOrgId":{"FNumber":"100"},
                          "FTreeEntity":[{"FMaterialId":{"FNumber":"OLD-MAT"},"FUnitId":{"FNumber":"kg"},"FQty":1}]
                        }}}
                        """, MediaType.APPLICATION_JSON));
    }


    @Test
    void resumesProductionOrderFromCommittedFidAndVerifiesDocumentBeforeEmission() {
        RestTemplate rest = new RestTemplate();
        var server = MockRestServiceServer.bindTo(rest).build();
        expectLogin(server);
        String url = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc";
        String header = "[[310121,\"2026-06-12T08:30:00\"]]";
        server.expect(requestTo(url)).andExpect(content().string(containsString("FID+%3E+310120")))
                .andRespond(withSuccess(header, MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("FTreeEntity_FEntryID")))
                .andRespond(withSuccess("""
                       [[310121,"123123123","C","2026-03-19T00:00:00","A001.01.053.001","ABS","TR558A-MNP-1",12.0,"","","","2","Pcs","Pcs","","","","DRAWING-001","REF-001","100","生产组织",false,"MNEMONIC-001","2","2026-03-18T09:30:00","2026-06-12T08:30:00",101]]
                       """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withSuccess(header, MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(content().string(containsString("FID+%3E+310121")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        var bills = new java.util.ArrayList<String>();
        clientWithFailureReporting(rest).streamCompleteOrders(buildProperties("https://k3.example.com"), null,
                LocalDateTime.of(2026, 6, 13, 0, 0), "310120", (fid, lines) -> {
                    bills.add(fid);
                    assertEquals("123123123", lines.get(0).getBillNo());
                });
        assertEquals(List.of("310121"), bills);
        server.verify();
    }
}
