package cn.iocoder.yudao.module.erp.service.purchase.sync;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ErpKingdeeProductionMaterialListClientImplTest {

    @Test
    void repeatedPageIsFatalBeforePublishingIncompleteKey() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        expectLogin(server, "session=test");
        String row = "[[1001,\"B001\",\"P001\",\"MO001\",1,\"C\",\"M001\",\"material\",\"\",\"\",1,1,\"unit\",\"\",1,\"\",\"\",\"\",\"2026-06-12 08:00:00\"]]";
        expectPage(server, 0, "session=test", row);
        expectPage(server, 1, "session=test", row);
        var properties = buildProperties();
        properties.getProductionOrder().setQueryLimit(1);
        ServiceException failure = assertThrows(ServiceException.class, () ->
                new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                        properties, ignored -> org.junit.jupiter.api.Assertions.fail("incomplete key was published")));
        assertTrue(failure.getMessage().contains("repeated page"));
        server.verify();
    }

    @Test
    void malformedModificationCursorIsFatalEvenWithReliableBusinessKey() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        expectLogin(server, "session=test");
        expectPage(server, 0, "session=test",
                "[[1001,\"B001\",\"P001\",\"MO001\",1,\"C\",\"M001\",\"material\",\"\",\"\",1,1,\"unit\",\"\",1,\"\",\"\",\"invalid-time\",\"2026-06-12 08:00:00\"]]");
        var client = new ErpKingdeeProductionMaterialListClientImpl(template);
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);
        ServiceException failure = assertThrows(ServiceException.class, () ->
                client.forEachProductionMaterialListPage(buildProperties(), ignored -> org.junit.jupiter.api.Assertions.fail()));
        assertTrue(failure.getMessage().contains("FModifyDate"));
        org.mockito.Mockito.verifyNoInteractions(executor);
        server.verify();
    }
    @Test
    void crossPageKeyWithBadLastRowNeverPublishesAnyPartOfThatKey() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.SET_COOKIE, "session=test; Path=/"));
        String good = "[1001,\"B001\",\"P001\",\"MO001\",1,\"C\",\"M001\",\"material\",\"\",\"\",1,1,\"unit\",\"\",1,\"\",\"\",\"\",\"2026-06-12 08:00:00\"]";
        String bad = good.replace(",1,\"unit\",\"\",1,", ",1,\"unit\",\"\",\"invalid\",");
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess("[" + good + "]", MediaType.TEXT_PLAIN));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess("[" + bad + "]", MediaType.TEXT_PLAIN));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess("[]", MediaType.TEXT_PLAIN));
        var client = new ErpKingdeeProductionMaterialListClientImpl(template);
        var executor = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "itemExecutor", executor);
        var properties = buildProperties();
        properties.getProductionOrder().setQueryLimit(1);
        List<ErpKingdeeProductionMaterialList> published = new java.util.ArrayList<>();
        client.forEachProductionMaterialListPage(properties, published::addAll);
        assertTrue(published.isEmpty());
        org.mockito.Mockito.verify(executor).rejectRead(org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.contains("B001"), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(RuntimeException.class));
        server.verify();
    }
    @Test
    void plainTextJsonIsSupported() {
        RestTemplate template = new ErpKingdeeRestTemplateConfiguration()
                .erpKingdeeProductionMaterialListRestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.SET_COOKIE, "session=test; Path=/"));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess("[]", MediaType.TEXT_PLAIN));
        new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                buildProperties(), page -> org.junit.jupiter.api.Assertions.fail("empty response must not emit a page"));
        server.verify();
    }

    @Test
    void responseBodyTimeoutReportsPageAndPreservesCause() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.SET_COOKIE, "session=test; Path=/"));
        SocketTimeoutException timeout = new SocketTimeoutException("Read timed out");
        server.expect(org.springframework.test.web.client.ExpectedCount.times(3),
                requestTo(containsString("ExecuteBillQuery"))).andRespond(request -> {
            MockClientHttpResponse response = new MockClientHttpResponse(new InputStream() {
                private boolean started;

                @Override
                public int read() throws SocketTimeoutException {
                    if (!started) {
                        started = true;
                        return '[';
                    }
                    throw timeout;
                }
            }, HttpStatus.OK);
            response.getHeaders().setContentType(MediaType.TEXT_PLAIN);
            return response;
        });
        RestClientException error = assertThrows(RestClientException.class,
                () -> new ErpKingdeeProductionMaterialListClientImpl(template) {
                    @Override void waitBeforeRetry(int attempt) { }
                }
                        .forEachProductionMaterialListPage(buildProperties(), page -> { }));
        assertTrue(error.getMessage().contains("生产用料清单读取超时"));
        assertTrue(error.getMessage().contains("StartRow=0"));
        assertEquals(timeout, error.getMostSpecificCause());
        assertTrue(error.getMessage().contains("连续3次尝试失败"));
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void retriesOnlyFailedPageAndContinuesWithoutDuplicatingRows(boolean deadlock) {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        java.util.concurrent.atomic.AtomicInteger committed = new java.util.concurrent.atomic.AtomicInteger();
        java.util.ArrayList<Integer> waits = new java.util.ArrayList<>();
        ErpKingdeeProductionMaterialListClientImpl client = new ErpKingdeeProductionMaterialListClientImpl(template) {
            @Override void waitBeforeRetry(int attempt) { waits.add(attempt); }
        };
        ErpKingdeeProperties properties = buildProperties();
        properties.getProductionOrder().setQueryLimit(1);
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.SET_COOKIE, "session=test"));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andExpect(content().string(containsString("FBillNo+ASC%2CFMoBillNo+ASC%2CFMoEntrySeq+ASC%2CFMaterialID2.FNumber+ASC%2CFMOEntryID+ASC")))
                .andRespond(withSuccess("[[1001,\"B001\",\"P001\",\"MO001\",1,\"C\",\"M001\",\"物料\",\"\",\"\",1,1,\"支\",\"\",1,\"\",\"\",\"\",\"2026-06-12 08:00:00\"]]", MediaType.TEXT_PLAIN));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(request -> assertEquals(0, committed.get()))
                .andExpect(content().string(containsString("%22StartRow%22%3A1")))
                .andRespond(deadlock ? withSuccess(deadlockResponse(), MediaType.APPLICATION_JSON)
                        : org.springframework.test.web.client.response.MockRestResponseCreators.withException(new SocketTimeoutException()));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(request -> assertEquals(0, committed.get()))
                .andExpect(content().string(containsString("%22StartRow%22%3A1")))
                .andRespond(deadlock ? withSuccess(deadlockResponse(), MediaType.APPLICATION_JSON)
                        : org.springframework.test.web.client.response.MockRestResponseCreators.withException(new java.net.SocketException("Connection reset")));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(request -> assertEquals(0, committed.get()))
                .andExpect(content().string(containsString("%22StartRow%22%3A1")))
                .andRespond(withSuccess("[]", MediaType.TEXT_PLAIN));
        java.util.ArrayList<ErpKingdeeProductionMaterialList> received = new java.util.ArrayList<>();
        client.forEachProductionMaterialListPage(properties, page -> { received.addAll(page); committed.incrementAndGet(); });
        assertEquals(1, received.size());
        assertEquals(List.of(1, 2), waits);
        server.verify();
    }

    private static final String SESSION_LOST = """
            [[{"Result":{"ResponseStatus":{"IsSuccess":false,"ErrorCode":500,"Errors":[{"Message":"会话信息已丢失，请重新登录"}]}}}]]
            """;

    private void expectLogin(MockRestServiceServer server, String cookie) {
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, cookie));
    }

    private void expectPage(MockRestServiceServer server, int offset, String cookie, String response) {
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(header(HttpHeaders.COOKIE, cookie))
                .andExpect(content().string(containsString("%22StartRow%22%3A" + offset + "%2C")))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    @Test
    void renewsExpiredSessionOnSamePageAndReusesCookieOnNextPage() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        ErpKingdeeProperties properties = buildProperties();
        properties.getProductionOrder().setQueryLimit(1);
        String row = "[[1001,\"B001\",\"P001\",\"MO001\",1,\"C\",\"M001\",\"物料\",\"\",\"\",1,1,\"支\",\"\",1,\"\",\"\",\"\",\"2026-06-12 08:00:00\"]]";
        expectLogin(server, "session=old");
        expectPage(server, 0, "session=old", row);
        expectPage(server, 1, "session=old", SESSION_LOST);
        expectLogin(server, "session=new");
        expectPage(server, 1, "session=new", row.replace("1001", "1002"));
        expectPage(server, 2, "session=new", "[]");
        java.util.ArrayList<String> delivered = new java.util.ArrayList<>();
        new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                properties, page -> page.forEach(rowItem -> delivered.add(rowItem.getEntryId())));
        assertEquals(List.of("1001", "1002"), delivered);
        server.verify();
    }

    @Test
    void repeatedSessionLossStopsAfterSingleRenewal() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        expectLogin(server, "session=old");
        expectPage(server, 0, "session=old", SESSION_LOST);
        expectLogin(server, "session=new");
        expectPage(server, 0, "session=new", SESSION_LOST);
        ServiceException error = assertThrows(ServiceException.class, () ->
                new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                        buildProperties(), page -> org.junit.jupiter.api.Assertions.fail()));
        assertTrue(error.getMessage().contains("会话信息已丢失"));
        server.verify();
    }

    @Test
    void failedRenewalDoesNotQueryAgainOrExposeLoginResponse() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        expectLogin(server, "session=old");
        expectPage(server, 0, "session=old", SESSION_LOST);
        server.expect(requestTo(containsString("ValidateUser"))).andRespond(withSuccess(
                "{\"LoginResultType\":0,\"Message\":\"private-marker\"}", MediaType.APPLICATION_JSON));
        ServiceException error = assertThrows(ServiceException.class, () ->
                new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                        buildProperties(), page -> org.junit.jupiter.api.Assertions.fail()));
        assertTrue(error.getMessage().contains("authentication failed"));
        org.junit.jupiter.api.Assertions.assertFalse(error.getMessage().contains("private-marker"));
        server.verify();
    }

    @Test
    void unrelatedError500DoesNotRenewSession() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        expectLogin(server, "session=old");
        expectPage(server, 0, "session=old", SESSION_LOST.replace("会话信息已丢失，请重新登录", "字段不可用"));
        ServiceException error = assertThrows(ServiceException.class, () ->
                new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                        buildProperties(), page -> org.junit.jupiter.api.Assertions.fail()));
        assertTrue(error.getMessage().contains("字段不可用"));
        server.verify();
    }

    private static String deadlockResponse() {
        return "[[{\"Result\":{\"ResponseStatus\":{\"IsSuccess\":false,\"ErrorCode\":\"500\","
                + "\"Errors\":[{\"Message\":\"事务(进程 ID 349)与另一个进程被死锁在锁资源上，并且已被选作死锁牺牲品。请重新运行该事务。\"}]}}}]]";
    }

    @Test
    void repeatedDeadlockFailsAfterThreeAttempts() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.SET_COOKIE, "session=test"));
        server.expect(org.springframework.test.web.client.ExpectedCount.times(3),
                requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess(deadlockResponse(), MediaType.APPLICATION_JSON));
        ServiceException error = assertThrows(ServiceException.class, () ->
                new ErpKingdeeProductionMaterialListClientImpl(template) {
                    @Override void waitBeforeRetry(int attempt) { }
                }.forEachProductionMaterialListPage(buildProperties(), page -> org.junit.jupiter.api.Assertions.fail()));
        assertTrue(error.getMessage().contains("死锁牺牲品"));
        server.verify();
    }

    @Test
    void consumerFailureStopsImmediatelyWithoutRetryingOrReadingNextPage() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.SET_COOKIE, "session=test"));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(withSuccess("[[1001,\"B001\",\"P001\",\"MO001\",1,\"C\",\"M001\",\"物料\",\"\",\"\",1,1,\"支\",\"\",1,\"\",\"\",\"\",\"2026-06-12 08:00:00\"]]", MediaType.TEXT_PLAIN));
        ErpKingdeeProperties properties = buildProperties();
        properties.getProductionOrder().setQueryLimit(500);
        IllegalStateException databaseFailure = new IllegalStateException("database failed");
        assertEquals(databaseFailure, assertThrows(IllegalStateException.class, () ->
                new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                        properties, page -> { throw databaseFailure; })));
        server.verify();
    }

    @Test
    void interruptedBackoffStopsWithoutAnotherQuery() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(requestTo(containsString("ValidateUser")))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.SET_COOKIE, "session=test"));
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withException(new SocketTimeoutException()));
        try {
            RestClientException failure = assertThrows(RestClientException.class, () ->
                    new ErpKingdeeProductionMaterialListClientImpl(template) {
                        @Override void waitBeforeRetry(int attempt) throws InterruptedException {
                            throw new InterruptedException();
                        }
                    }.forEachProductionMaterialListPage(buildProperties(), page -> { }));
            assertTrue(failure.getMessage().contains("被中断"));
            assertTrue(Thread.currentThread().isInterrupted());
            server.verify();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void incompleteRowsStillFailWithoutSubstitutingMissingFields() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionMaterialListClientImpl client =
                new ErpKingdeeProductionMaterialListClientImpl(restTemplate);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andRespond(withSuccess("[[1001,\"PPBOM001\"]]", MediaType.APPLICATION_JSON));
        ServiceException error = assertThrows(ServiceException.class,
                () -> client.forEachProductionMaterialListPage(buildProperties(), page -> { }));
        assertTrue(error.getMessage().contains("schema mismatch"));
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void queryErrorsAreReportedBeforeParsingRows(int mode) {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionMaterialListClientImpl client =
                new ErpKingdeeProductionMaterialListClientImpl(restTemplate);
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andRespond(withSuccess("""
                        [[{"Result":{"ResponseStatus":{"IsSuccess":false,"ErrorCode":"FIELD_INVALID","Errors":[{"Message":"查询字段不存在"}]}}}]]
                        """, MediaType.APPLICATION_JSON));
        ServiceException error = assertThrows(ServiceException.class, () -> {
            if (mode == 0) {
                client.forEachProductionMaterialListPage(buildProperties(), page -> { });
            } else if (mode == 1) {
                client.fetchProductionMaterialListsModifiedBetween(buildProperties(),
                        LocalDateTime.of(2026, 10, 29, 0, 0), LocalDateTime.of(2026, 10, 30, 0, 0));
            } else {
                client.fetchProductionMaterialListsByProductionOrderNos(buildProperties(), Set.of("MO001"));
            }
        });
        assertTrue(error.getMessage().contains("查询字段不存在"));
        assertTrue(error.getMessage().contains("FIELD_INVALID"));
        server.verify();
    }

    @Test
    void fetchProductionMaterialListsModifiedBetween_queriesPrdPpbomAndParsesRows() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionMaterialListClientImpl client =
                new ErpKingdeeProductionMaterialListClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties();

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.COOKIE, containsString("kdservice-sessionid=abc")))
                .andExpect(content().string(containsString("PRD_PPBOM")))
                .andExpect(content().string(containsString("FMOEntryID")))
                .andExpect(content().string(containsString("FCreateDate")))
                .andExpect(content().string(containsString("FBillNo")))
                .andExpect(content().string(containsString("FMoBillNo")))
                .andExpect(content().string(containsString("FDocumentStatus")))
                .andExpect(content().string(containsString("FMaterialID.FNumber")))
                .andExpect(content().string(containsString("FMaterialID2.FNumber")))
                .andExpect(content().string(containsString("FMaterialID2.F_PAEZ_TUHAO")))
                .andExpect(content().string(containsString("FNeedDate2")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FNeedDate%2C"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FProductId"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FMoStatus"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("FPlanBeginDate"))))
                .andExpect(content().string(containsString("FModifyDate+%3E%3D+%272026-06-12+08%3A00%3A00%27")))
                .andExpect(content().string(containsString("FModifyDate+%3C+%272026-06-12+09%3A00%3A00%27")))
                .andRespond(withSuccess("""
                        [[1001,"PPBOM0030888","AW.106.03.08.10","CODXMO20260",1,"C","A001.02.014.300","造影导管软端","4F","标准件",3,1000,"支","ZYDG-001",1,"直接领料","2026-06-13","2026-06-12T08:30:00","2026-05-28 14:20:00"]]
                        """, MediaType.APPLICATION_JSON));

        List<ErpKingdeeProductionMaterialList> rows = client.fetchProductionMaterialListsModifiedBetween(properties,
                LocalDateTime.of(2026, 6, 12, 8, 0),
                LocalDateTime.of(2026, 6, 12, 9, 0));

        assertEquals(1, rows.size());
        ErpKingdeeProductionMaterialList row = rows.get(0);
        assertEquals("PRD_PPBOM", row.getFormId());
        assertEquals("1001", row.getEntryId());
        assertEquals("PPBOM0030888", row.getBillNo());
        assertEquals("AW.106.03.08.10", row.getProductCode());
        assertEquals("CODXMO20260", row.getProductionOrderNo());
        assertEquals("C", row.getProductionOrderStatus());
        assertEquals("A001.02.014.300", row.getChildMaterialCode());
        assertEquals("ZYDG-001", row.getDrawingNumber());
        assertEquals(new BigDecimal("1"), row.getRequiredQuantity());
        assertEquals(LocalDateTime.of(2026, 6, 13, 0, 0), row.getDemandTime());
        assertEquals(LocalDateTime.of(2026, 6, 12, 8, 30), row.getSourceModifyTime());
        assertEquals(LocalDateTime.of(2026, 5, 28, 14, 20), row.getSourceCreateTime());
        server.verify();
    }

    @Test
    void fetchProductionMaterialListsByProductionOrderNos_queriesByOrderNoWithPaging() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ErpKingdeeProductionMaterialListClientImpl client =
                new ErpKingdeeProductionMaterialListClientImpl(restTemplate);
        ErpKingdeeProperties properties = buildProperties();
        properties.getProductionOrder().setQueryLimit(1);

        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=abc; Path=/"));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("FMoBillNo+in+%28%27881MO090863%27%29")))
                .andExpect(content().string(containsString("%22StartRow%22%3A0")))
                .andExpect(content().string(containsString("%22Limit%22%3A1")))
                .andRespond(withSuccess("""
                        [[1001,"PPBOM0030818","YXN.037.011.1002","881MO090863",1,"C","A001.02.014.300","造影导管软端","4F","标准件",3,1000,"支","ZYDG-001",1,"直接领料","2024-02-13","2024-02-12 08:30:00","2023-12-20 09:15:00"]]
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(containsString("%22StartRow%22%3A1")))
                .andExpect(content().string(containsString("%22Limit%22%3A1")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<ErpKingdeeProductionMaterialList> rows = client.fetchProductionMaterialListsByProductionOrderNos(
                properties, Set.of("881MO090863"));

        assertEquals(1, rows.size());
        assertEquals("881MO090863", rows.get(0).getProductionOrderNo());
        assertEquals("PPBOM0030818", rows.get(0).getBillNo());
        server.verify();
    }

    @Test
    void resumeSeeksInErpAndKeepsCrossPageBusinessGroupComplete() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        expectLogin(server, "session=test");
        var cursor = new ErpKingdeeMaterialListCursor("B'0", "MO000", 9, "M000");
        String a = resumeRow(1001, "M001");
        String b = resumeRow(1002, "M001");
        String c = resumeRow(1003, "M002");
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(request -> {
                    String body = java.net.URLDecoder.decode(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString(),
                            java.nio.charset.StandardCharsets.UTF_8);
                    var query = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(body.substring(5));
                    assertEquals(0, query.path("StartRow").intValue());
                    String filter = query.path("FilterString").textValue();
                    assertTrue(filter.contains(cursor.filterAfter()));
                    assertTrue(filter.contains("FModifyDate <= '2026-11-29 15:00:00'"));
                    assertTrue(filter.contains("FMoEntrySeq > 9"));
                }).andRespond(withSuccess("[" + a + "]", MediaType.APPLICATION_JSON));
        expectSeekPage(server, 1001, "[" + b + "]");
        expectSeekPage(server, 1002, "[" + c + "]");
        expectSeekPage(server, 1003, "[]");
        var properties = buildProperties();
        properties.getProductionOrder().setQueryLimit(1);
        List<ErpKingdeeProductionMaterialList> output = new java.util.ArrayList<>();
        new ErpKingdeeProductionMaterialListClientImpl(template).forEachProductionMaterialListPage(
                properties, null, LocalDateTime.of(2026, 11, 29, 15, 0), cursor.toJson(), output::addAll);
        assertEquals(3, output.size());
        assertEquals(List.of("M001", "M001", "M002"),
                output.stream().map(ErpKingdeeProductionMaterialList::getChildMaterialCode).toList());
        server.verify();
    }

    @Test
    void consumerFailureStopsReadsAndFreshInvocationResumesWithSeek() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        expectLogin(server, "session=test");
        expectPage(server, 0, "session=test", "[" + resumeRow(1, "M001") + "]");
        RuntimeException disconnected = new RuntimeException("consumer disconnected");
        var client = new ErpKingdeeProductionMaterialListClientImpl(template);
        var end = LocalDateTime.of(2026, 11, 29, 15, 0);
        assertEquals(disconnected, assertThrows(RuntimeException.class, () ->
                client.forEachProductionMaterialListPage(buildProperties(), null, end, null,
                        rows -> { throw disconnected; })));
        server.verify(); // Any extra read would have failed the expectation.
        server.reset();
        expectLogin(server, "session=test");
        var checkpoint = new ErpKingdeeMaterialListCursor("B001", "MO001", 1, "M001");
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(request -> {
                    String body = java.net.URLDecoder.decode(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString(),
                            java.nio.charset.StandardCharsets.UTF_8);
                    var query = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(body.substring(5));
                    assertEquals(0, query.path("StartRow").intValue());
                    assertTrue(query.path("FilterString").textValue().contains(checkpoint.filterAfter()));
                }).andRespond(withSuccess("[" + resumeRow(2, "M002") + "]", MediaType.APPLICATION_JSON));
        List<ErpKingdeeProductionMaterialList> output = new java.util.ArrayList<>();
        client.forEachProductionMaterialListPage(buildProperties(), null, end, checkpoint.toJson(), output::addAll);
        assertEquals(1, output.size());
        assertEquals("M002", output.get(0).getChildMaterialCode());
        server.verify();
    }

    private static void expectSeekPage(MockRestServiceServer server, int previousId, String response) {
        server.expect(requestTo(containsString("ExecuteBillQuery")))
                .andExpect(request -> {
                    String body = java.net.URLDecoder.decode(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString(),
                            java.nio.charset.StandardCharsets.UTF_8);
                    var query = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(body.substring(5));
                    assertEquals(0, query.path("StartRow").intValue());
                    assertTrue(query.path("FilterString").textValue().contains("FEntity_FEntryID > " + previousId));
                    assertTrue(query.path("OrderString").textValue().endsWith("FEntity_FEntryID ASC"));
                    assertTrue(query.path("FieldKeys").textValue().endsWith(",FEntity_FEntryID"));
                }).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private static String resumeRow(int id, String child) {
        return "[" + id + ",\"B001\",\"P001\",\"MO001\",1,\"C\",\"" + child
                + "\",\"material\",\"\",\"\",1,1,\"unit\",\"\",1,\"\",\"\",\"2026-11-28 08:00:00\",\"2026-11-27 07:00:00\"," + id + "]";
    }

    private static ErpKingdeeProperties buildProperties() {
        ErpKingdeeProperties properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://k3.example.com");
        properties.setAcctId("acct");
        properties.setUsername("kingdee-user");
        properties.setPassword("kingdee-pass");
        properties.setLcid(2052);
        properties.getProductionOrder().setQueryLimit(500);
        return properties;
    }


    @Test void interruptedWindowStopsBeforeLogin() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        var client = new ErpKingdeeProductionMaterialListClientImpl(template);
        var end = LocalDateTime.of(2026, 12, 27, 15, 0);
        Thread.currentThread().interrupt();
        try {
            org.junit.jupiter.api.Assertions.assertThrows(java.util.concurrent.CancellationException.class,
                    () -> client.forEachProductionMaterialListPage(buildProperties(), end.minusDays(2),
                            end, null, rows -> org.junit.jupiter.api.Assertions.fail("unexpected page")));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        server.verify();
    }
}
