package cn.iocoder.yudao.module.dcc.service.file;

import java.math.BigInteger;
import java.util.Comparator;
import java.util.List;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.regex.Pattern;

/** Read-only ordering of QMS file numbers; never rewrites the stored number. */
final class DccQmsClauseOrder {
    private static final Pattern NUMBER = Pattern.compile(
            "^[A-Za-z]+(?:/[A-Za-z]+)+/([0-9]+(?:\\.[0-9]+)*)(?:-([0-9]+))?$");
    private static final Comparator<String> TEXT = Comparator.nullsLast(Comparator.naturalOrder());
    private record Entry(DccControlledFileSelectorRecord row, Clause clause) {}
    private static final Comparator<Long> ID = Comparator.nullsLast(Long::compareTo);
    private static final Comparator<Entry> ROWS = (a, b) -> {
        var left = a.row();
        var right = b.row();
        int result = compareNumbers(left.getFileNumber(), right.getFileNumber(), a.clause(), b.clause());
        if (result != 0) return result;
        result = ID.compare(left.getMasterId(), right.getMasterId());
        if (result != 0) return result;
        result = ID.compare(left.getId(), right.getId());
        return result != 0 ? result : ID.compare(left.getReferenceId(), right.getReferenceId());
    };

    private DccQmsClauseOrder() {}

    static List<DccControlledFileSelectorRecord> page(List<DccControlledFileSelectorRecord> matches, long offset, int size) {
        if (offset >= matches.size()) return List.of();
        var ordered = new ArrayList<Entry>(matches.size());
        for (var row : matches) ordered.add(new Entry(row, parse(row.getFileNumber())));
        ordered.sort(ROWS);
        int to = (int) Math.min(offset + size, ordered.size());
        return ordered.subList((int) offset, to).stream().map(Entry::row).toList();
    }

    static int compareNumbers(String left, String right) {
        return compareNumbers(left, right, parse(left), parse(right));
    }

    private static int compareNumbers(String left, String right, Clause a, Clause b) {
        if (a == null || b == null) {
            if (a != null) return -1;
            if (b != null) return 1;
            return TEXT.compare(left, right);
        }
        for (int index = 0; index < Math.min(a.clauses.size(), b.clauses.size()); index++) {
            int result = a.clauses.get(index).compareTo(b.clauses.get(index));
            if (result != 0) return result;
        }
        int result = Integer.compare(a.clauses.size(), b.clauses.size());
        if (result != 0) return result;
        // A main clause and all its numbered attachments precede the next deeper clause.
        result = Comparator.nullsFirst(BigInteger::compareTo).compare(a.suffix, b.suffix);
        return result != 0 ? result : TEXT.compare(left, right);
    }

    private static Clause parse(String value) {
        if (value == null) return null;
        var match = NUMBER.matcher(value.trim());
        if (!match.matches()) return null;
        return new Clause(Arrays.stream(match.group(1).split("\\."))
                .map(BigInteger::new).toList(), match.group(2) == null ? null : new BigInteger(match.group(2)));
    }

    private record Clause(List<BigInteger> clauses, BigInteger suffix) {}
}
