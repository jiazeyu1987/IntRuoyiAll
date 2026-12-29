package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ErpKingdeeProductionOrderStatusBatchTest {

    private static final String SERVICE = "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.";
    private static final String QUERY = SERVICE + "DynamicFormService.ExecuteBillQuery.common.kdsvc";
    private static final List<String> BILLS = IntStream.rangeClosed(1, 51).mapToObj(i -> "WO-" + i).toList();
    private final RestTemplate rest = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
    private final ErpKingdeeProductionOrderClientImpl client = new ErpKingdeeProductionOrderClientImpl(rest);
    private final ErpKingdeeProperties properties = new ErpKingdeeProperties();

    @BeforeEach
    void oneLogin() {
        properties.setBaseUrl("https://k3.example.com");
        properties.setAcctId("acct");
        properties.setUsername("test");
        properties.setPassword("test");
        properties.setLcid(2052);
        properties.getProductionOrder().setQueryLimit(500);
        server.expect(requestTo(SERVICE + "AuthService.ValidateUser.common.kdsvc"))
                .andRespond(withSuccess("{\"LoginResultType\":1}", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "kdservice-sessionid=test; Path=/"));
    }

    @Test
    void validatesFirstBatchBeforeSendingNextRequest() {
        page("[[1]]");
        assertThrows(ServiceException.class, () -> client.fetchProductionOrdersByBillNos(properties, BILLS));
        server.verify();
    }

    @Test
    void retainsWholeOrdersAcrossBatchesWithoutExtraLogin() {
        page("[" + line(1, 1, "A") + "," + line(1, 1, "B") + "]");
        page("[" + line(2, 51, "C") + "]");
        var rows = client.fetchProductionOrdersByBillNos(properties, BILLS);
        assertEquals(List.of("A", "B", "C"), rows.stream().map(ErpKingdeeProductionOrder::getMaterialNumber).toList());
        server.verify();
    }

    @Test
    void rejectsRepeatedPage() {
        page("[" + line(1, 1, "A") + "]");
        page("[" + line(1, 1, "A") + "]");
        var error = assertThrows(IllegalStateException.class,
                () -> client.fetchProductionOrdersByBillNos(properties, BILLS));
        assertTrue(error.getMessage().contains("repeated a page"));
        server.verify();
    }

    @Test
    void rejectsConflictingBillsForOneFidAcrossBatches() {
        page("[" + line(1, 1, "A") + "]");
        page("[" + line(1, 51, "B") + "]");
        var error = assertThrows(ServiceException.class,
                () -> client.fetchProductionOrdersByBillNos(properties, BILLS));
        assertTrue(error.getMessage().contains("conflicting bill numbers"));
        server.verify();
    }

    @Test
    void rejectsOneBillSplitAcrossDifferentResponses() {
        page("[" + line(1, 1, "A") + "]");
        page("[" + line(1, 1, "B") + "]");
        var error = assertThrows(ServiceException.class,
                () -> client.fetchProductionOrdersByBillNos(properties, BILLS));
        assertTrue(error.getMessage().contains("repeated across bill batches"));
        server.verify();
    }

    private void page(String body) {
        server.expect(requestTo(QUERY)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private static String line(int fid, int no, String material) {
        return """
                [%d,"WO-%d","C","2026-06-12T08:00:00","%s","ABS","TR558A",12,"2026-06-12T08:00:00",
                "2026-06-12T08:00:00","SO-001","1","kg","unit","BATCH","","","","","","",null,"","","2026-06-11T13:00:00"]
                """.formatted(fid, no, material);
    }
}
