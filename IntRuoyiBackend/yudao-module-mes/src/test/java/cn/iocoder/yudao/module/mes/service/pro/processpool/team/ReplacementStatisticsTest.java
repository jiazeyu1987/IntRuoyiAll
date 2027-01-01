package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementStatisticsMapper.Order;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.ReplacementStatistics.*;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ReplacementStatisticsTest {
    private final LocalDateTime start = LocalDateTime.of(2027, 1, 1, 10, 58, 40);
    private final Order order = order(1L);
    private final Document issue = new Document(false, 11L, 1L, "L1");
    private final Document supplement = new Document(true, 11L, 1L, "S1");
    private final Material material = new Material(101L, "组装", "A", "B", "按钮");

    private Order order(Long id) {
        var row = new Order();
        row.setActiveOrderId(id);
        row.setCode("MO" + id);
        row.setReceiptId(88L);
        row.setJoined(start.minusDays(2));
        row.setCompleted(start.minusHours(1));
        row.setProduction(start);
        row.setMarket(start.plusMinutes(2));
        return row;
    }

    private Entry line(Document source, String qty) {
        return new Entry(order, material, source, "001", "002", new BigDecimal(qty), "支");
    }

    private Period period(Basis basis) {
        return new Period(basis, start, start.plusDays(1));
    }

    @Test void orderEventsAreIndependentInclusiveAndNeverUseAnotherEvent() {
        assertFalse(period(Basis.JOINED).includes(order));
        assertFalse(period(Basis.COMPLETED).includes(order));
        assertTrue(period(Basis.PRODUCTION).includes(order));
        assertTrue(period(Basis.MARKET).includes(order));
        assertEquals("2027-01-01 10:58:40", Reference.of(order).production());
        order.setMarket(null);
        assertFalse(period(Basis.MARKET).includes(order));
        order.setJoined(start.plusDays(1));
        assertTrue(period(Basis.JOINED).includes(order));
        order.setCompleted(start.plusDays(1).plusSeconds(1));
        assertFalse(period(Basis.COMPLETED).includes(order));
    }

    @Test void billDateCountsOnlyLaterSupplementsButOrderTimeKeepsBothDocuments() {
        var rows = List.of(line(issue, "1000"), line(supplement, "100"));
        var dates = Map.of(issue, start.minusDays(2), supplement, start);
        var byDate = ReplacementStatistics.summarize(rows, period(Basis.BILL), dates, Map.of());
        assertEquals(1, byDate.sources());
        assertEquals("0", byDate.rows().get(0).picked());
        assertEquals("100", byDate.rows().get(0).supplied());
        assertEquals("2027-01-01 10:58:40", byDate.rows().get(0).lines().get(0).includedAt());
        var byOrder = ReplacementStatistics.summarize(rows, period(Basis.MARKET), dates, Map.of());
        assertEquals("1000", byOrder.rows().get(0).picked());
        assertEquals("100", byOrder.rows().get(0).supplied());
        assertEquals(1, byOrder.rows().get(0).lotCount());
        assertEquals("2027-01-01 11:00:40", byOrder.rows().get(0).lines().get(0).includedAt());
    }

    @Test void currentOrderHasNoInventedReleaseOrLotAndUnknownQuantityIsNotZero() {
        order.setReceiptId(null);
        order.setMarket(null);
        order.setProduction(null);
        order.setCompleted(null);
        order.setJoined(start);
        var row = new Entry(order, material, issue, null, null, null, "支");
        var joined = ReplacementStatistics.summarize(List.of(row), period(Basis.JOINED), Map.of(), Map.of());
        var summary = joined.rows().get(0);
        assertEquals(0, summary.lotCount());
        assertNull(summary.picked());
        assertEquals("0", summary.supplied());
        assertTrue(summary.lines().get(0).preview());
        assertNull(Reference.of(order).market());
        assertEquals(0, ReplacementStatistics.summarize(List.of(row), period(Basis.MARKET), Map.of(), Map.of()).orders());
    }

    @Test void dateWithoutTimeOnSameDayIsNotGuessed() {
        var day = start.toLocalDate().atStartOfDay();
        assertThrows(ServiceException.class, () -> period(Basis.BILL).includes(issue, day));
        assertThrows(ServiceException.class, () -> period(Basis.BILL).includes(issue, null));
        assertTrue(new Period(Basis.BILL, day, start).includes(issue, day));
        assertFalse(period(Basis.BILL).includes(issue, day.minusDays(1)));
    }

    @Test void separateLineIdsSameLotAndDifferentUnitsArePreserved() {
        var item = line(issue, "1.01");
        var other = line(new Document(false, 11L, 2L, "L1"), "2.02");
        var grams = new Entry(order, material, new Document(false, 11L, 3L, "L1"),
                "001", "002", BigDecimal.TEN, "克");
        var result = ReplacementStatistics.summarize(List.of(item, item, other, grams),
                period(Basis.MARKET), Map.of(), Map.of("A", "原料"));
        assertEquals(3, result.sources());
        assertEquals(2, result.rows().size());
        assertEquals("3.03", result.rows().get(0).picked());
        assertEquals("10", result.rows().get(1).picked());
        assertEquals(1, result.rows().get(0).lotCount());
    }

    @Test void explicitlySharedInputsKeepFrozenAliasesWithoutDuplicatingPhysicalSource() {
        var evidence = MappedMaterialEvidence.frozen(JSON.parseObject("""
                {"pickListBindings":[{"id":7,"pickListId":11,"sourceBillNo":"L1"}],
                 "pickListBindingItems":{"7":[{"materialNumber":"B","actualQuantity":5,
                 "lotNumber":"001","unitName":"支","sourceLineKey":"7-1","pickListItemId":1}]},
                 "mappedLotNumbers":[{"node":21,"input":11,"code":"B","lot":"001","number":"002"},
                                     {"node":21,"input":12,"code":"B","lot":"001","number":"003"}]}
                """));
        List<Entry> rows = new ArrayList<>();
        ReplacementStatisticsService.collectProcess(order, 101L, "组装", """
                {"routeProcessId":21,"inputMaterialIds":[11,12],"replacementInputCodes":{"11":"A","12":"D"},
                 "inputReplacements":[{"productCode":"P","inputIds":["11","12"],"materialCode":"B"}]}
                """, evidence, rows);
        var result = ReplacementStatistics.summarize(rows, period(Basis.MARKET), Map.of(), Map.of());
        assertEquals(1, result.sources());
        assertEquals(2, result.rows().size());
        assertEquals(List.of("002","003"), result.rows().stream().map(r -> r.lines().get(0).number()).toList());
        assertTrue(result.rows().stream().allMatch(r -> r.lines().get(0).shared()));
    }
}
