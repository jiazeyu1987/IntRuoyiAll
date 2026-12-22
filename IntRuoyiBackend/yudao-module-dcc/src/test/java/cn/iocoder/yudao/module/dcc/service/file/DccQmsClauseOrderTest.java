package cn.iocoder.yudao.module.dcc.service.file;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DccQmsClauseOrderTest {
    @Test void ordersRequestedExamplesAndMultiDigitClauses() {
        var expected = List.of("4.2.4", "4.2.5", "4.2.5-01", "5.4.2", "5.6", "6.2", "6.3", "6.4",
                "7.1", "7.1-01", "7.2", "7.3", "7.3.9", "7.3.9-01", "7.4", "7.5.1", "7.5.1-01", "7.5.2", "7.9", "7.10")
                .stream().map(number -> "INT/PD/" + number).toList();
        var actual = new ArrayList<>(expected);
        Collections.reverse(actual);
        actual.sort(DccQmsClauseOrder::compareNumbers);
        assertEquals(expected, actual);
    }

    @Test void mainAndNumberedAttachmentsPrecedeDeeperAndLaterClauses() {
        var values = new ArrayList<>(List.of("INT/PD/7.1.1", "INT/PD/7.2", "INT/PD/7.1-10",
                "INT/PD/7.1-2", "INT/PD/7.1", "INT/PD/7.1-01"));
        values.sort(DccQmsClauseOrder::compareNumbers);
        assertEquals(List.of("INT/PD/7.1", "INT/PD/7.1-01", "INT/PD/7.1-2", "INT/PD/7.1-10", "INT/PD/7.1.1", "INT/PD/7.2"), values);
    }

    @Test void handlesLeadingZerosLongNumbersAndNonstandardNumbersWithoutChangingThem() {
        var values = new ArrayList<String>();
        Collections.addAll(values, null, "bad", "INT/PD/7..1", "INT/PD/7.0002", "INT/PD/7.10",
                "INT/PD/9999999999999999999999999999999999999");
        values.sort(DccQmsClauseOrder::compareNumbers);
        assertEquals("INT/PD/7.0002", values.get(0));
        assertEquals("INT/PD/7.10", values.get(1));
        assertEquals("INT/PD/9999999999999999999999999999999999999", values.get(2));
        assertEquals("INT/PD/7..1", values.get(3));
        assertEquals("bad", values.get(4));
        assertNull(values.get(5));
    }

    @Test void versionsAndEqualNumbersHaveStableFileIdentityOrder() {
        var old = row(1L, "INT/PD/7.2", "A/0");
        var current = row(2L, "INT/PD/7.2", "B/0");
        var later = row(3L, "INT/PD/7.10", "A/0");
        var rows = DccQmsClauseOrder.page(List.of(later, current, old), 0, 3);
        assertEquals(List.of(old, current, later), rows);
        assertEquals(List.of(later), rows.subList(2, 3));
        assertEquals("B/0", current.getVersionNo());
    }

    private DccControlledFileSelectorRecord row(long id, String number, String version) {
        var row = new DccControlledFileSelectorRecord();
        row.setId(id); row.setMasterId(1L); row.setFileNumber(number); row.setVersionNo(version);
        return row;
    }

    @Test void sortsCompleteResultsBeforePagingIncludingAfterQueryAndAcrossVersionScopes() {
        var matches = new ArrayList<DccControlledFileSelectorRecord>();
        for (int clause = 41; clause > 0; clause--) {
            matches.add(row(clause * 2L, "INT/PD/7." + clause, "B/0"));
            matches.add(row(clause * 2L - 1, "INT/PD/7." + clause, "A/0"));
        }
        var latest = matches.stream().filter(row -> row.getVersionNo().equals("B/0")).toList();
        assertEquals("INT/PD/7.20", DccQmsClauseOrder.page(latest, 0, 20).get(19).getFileNumber());
        assertEquals("INT/PD/7.21", DccQmsClauseOrder.page(latest, 20, 20).get(0).getFileNumber());
        assertEquals("INT/PD/7.41", DccQmsClauseOrder.page(latest, 40, 20).get(0).getFileNumber());
        assertTrue(DccQmsClauseOrder.page(latest, Long.MAX_VALUE - 200, 20).isEmpty());
        assertEquals("INT/PD/7.11", DccQmsClauseOrder.page(matches, 20, 20).get(0).getFileNumber());
        var filtered = latest.stream().filter(row -> row.getFileNumber().startsWith("INT/PD/7.2")).toList();
        assertEquals(List.of("INT/PD/7.2", "INT/PD/7.20", "INT/PD/7.21"),
                DccQmsClauseOrder.page(filtered, 0, 3).stream().map(row -> row.getFileNumber()).toList());
        assertEquals("INT/PD/7.41", matches.get(0).getFileNumber());
    }
}
