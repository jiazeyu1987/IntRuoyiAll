package cn.iocoder.yudao.module.mes.service.qc.sampling;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** GB/T 2828.1-2012 Table 2-A arrow adjustment for normal single sampling. */
public final class MesQcAqlAdjustmentTable {
    private static final String CODES = "ABCDEFGHJKLMNPQR";
    private static final List<BigDecimal> AQL_VALUES = List.of(
            new BigDecimal("0.010"), new BigDecimal("0.015"), new BigDecimal("0.025"),
            new BigDecimal("0.040"), new BigDecimal("0.065"), new BigDecimal("0.10"),
            new BigDecimal("0.15"), new BigDecimal("0.25"), new BigDecimal("0.40"),
            new BigDecimal("0.65"), new BigDecimal("1.0"), new BigDecimal("1.5"),
            new BigDecimal("2.5"), new BigDecimal("4.0"), new BigDecimal("6.5"),
            new BigDecimal("10"), new BigDecimal("15"), new BigDecimal("25"),
            new BigDecimal("40"), new BigDecimal("65"), new BigDecimal("100"),
            new BigDecimal("150"), new BigDecimal("250"), new BigDecimal("400"),
            new BigDecimal("650"), new BigDecimal("1000"));

    // For each AQL column, the first 0/1 plan is the anchor; the surrounding Table 2-A
    // arrows and Ac/Re rows repeat the same pattern. Values above 6.5 anchor at code A.
    private static final Map<BigDecimal, String> FIRST_PLAN_CODE = Map.ofEntries(
            Map.entry(new BigDecimal("0.010"), "Q"),
            Map.entry(new BigDecimal("0.015"), "P"),
            Map.entry(new BigDecimal("0.025"), "N"),
            Map.entry(new BigDecimal("0.040"), "M"),
            Map.entry(new BigDecimal("0.065"), "L"),
            Map.entry(new BigDecimal("0.10"), "K"),
            Map.entry(new BigDecimal("0.15"), "J"),
            Map.entry(new BigDecimal("0.25"), "H"),
            Map.entry(new BigDecimal("0.40"), "G"),
            Map.entry(new BigDecimal("0.65"), "F"),
            Map.entry(new BigDecimal("1.0"), "E"),
            Map.entry(new BigDecimal("1.5"), "D"),
            Map.entry(new BigDecimal("2.5"), "C"),
            Map.entry(new BigDecimal("4.0"), "B"),
            Map.entry(new BigDecimal("6.5"), "A"),
            Map.entry(new BigDecimal("10"), "A"),
            Map.entry(new BigDecimal("15"), "A"),
            Map.entry(new BigDecimal("25"), "A"),
            Map.entry(new BigDecimal("40"), "A"),
            Map.entry(new BigDecimal("65"), "A"),
            Map.entry(new BigDecimal("100"), "A"),
            Map.entry(new BigDecimal("150"), "A"),
            Map.entry(new BigDecimal("250"), "A"),
            Map.entry(new BigDecimal("400"), "A"),
            Map.entry(new BigDecimal("650"), "A"),
            Map.entry(new BigDecimal("1000"), "A"));

    public record Adjustment(String sampleCode, int sampleSize, String arrow) { }

    private MesQcAqlAdjustmentTable() { }

    public static void requireAql(BigDecimal aql) {
        if (aql == null) throw new IllegalArgumentException("巡检AQL不能为空");
        if (FIRST_PLAN_CODE.keySet().stream().noneMatch(value -> value.compareTo(aql) == 0)) {
            throw new IllegalArgumentException("巡检AQL不在GB/T 2828.1-2012表2-A标准列中：" + aql);
        }
    }

    public static Adjustment adjust(String originalCode, BigDecimal aql) {
        requireAql(aql);
        int originalIndex = CODES.indexOf(originalCode);
        if (originalIndex < 0) throw new IllegalArgumentException("样本量字码无效：" + originalCode);
        String anchor = FIRST_PLAN_CODE.entrySet().stream()
                .filter(entry -> entry.getKey().compareTo(aql) == 0)
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("巡检AQL无效：" + aql));
        int anchorIndex = CODES.indexOf(anchor);
        String firstArrow = null;
        int planIndex = originalIndex;
        while (true) {
            int offset = planIndex - anchorIndex;
            if (offset == 0 || offset >= 3 && offset <= 10) break;
            String arrow = offset < 0 || offset == 2 ? "DOWN" : offset == 1 ? "UP" : "UP";
            if (firstArrow == null) firstArrow = arrow;
            planIndex += "DOWN".equals(arrow) ? 1 : -1;
            if (planIndex < 0 || planIndex >= CODES.length()) {
                throw new IllegalStateException("AQL箭头超出GB/T 2828.1-2012表2-A字码范围：" + originalCode + "/" + aql);
            }
        }
        String code = String.valueOf(CODES.charAt(planIndex));
        int sampleSize = MesQcSamplingTable.sampleSize(code);
        return new Adjustment(code, sampleSize, firstArrow == null ? "NONE" : firstArrow);
    }

    public static List<BigDecimal> aqlValues() {
        return AQL_VALUES;
    }
}
