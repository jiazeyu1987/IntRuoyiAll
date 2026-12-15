package cn.iocoder.yudao.module.mes.service.qc.sampling;

import java.math.BigDecimal;

/** Frozen evidence for the Table 1 nominal size and Table 2-A AQL arrow adjustment. */
public final class MesQcSamplingPlan {
    private MesQcSamplingPlan() { }

    public record Evidence(String standard, long totalQuantity, String inspectionLevel, BigDecimal aql,
                           String sampleCode, Integer nominalSampleSize,
                           String adjustedSampleCode, Integer adjustedSampleSize, String aqlArrow,
                           int inspectionQuantity, boolean fullInspection) { }

    public record Rule(String inspectionLevel, BigDecimal aql) { }

    public static MesQcSamplingTable.InspectionLevel requireLevel(String level) {
        if (level == null || level.isBlank()) throw new IllegalArgumentException("巡检检验水平不能为空");
        try {
            return MesQcSamplingTable.InspectionLevel.valueOf(level);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("巡检检验水平无效：" + level, ex);
        }
    }

    public static Evidence calculate(BigDecimal totalQuantity, String inspectionLevel, BigDecimal aql) {
        var level = requireLevel(inspectionLevel);
        MesQcAqlAdjustmentTable.requireAql(aql);
        if (totalQuantity == null || totalQuantity.signum() <= 0)
            throw new IllegalArgumentException("抽样批量必须是大于0的整数");
        final long quantity;
        try {
            quantity = totalQuantity.longValueExact();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("抽样批量必须为有效的整数", ex);
        }
        // A one-piece lot is inspected in full; table 1 begins at 2 and has no code for 1.
        if (quantity == 1) return new Evidence(MesQcSamplingTable.STANDARD, quantity, level.name(), aql,
                null, null, null, null, "NONE", 1, true);
        var result = MesQcSamplingTable.lookup(quantity, level);
        var adjustment = MesQcAqlAdjustmentTable.adjust(result.sampleCode(), aql);
        int actual = (int) Math.min(quantity, adjustment.sampleSize());
        return new Evidence(result.standard(), quantity, level.name(), aql, result.sampleCode(),
                result.nominalSampleSize(), adjustment.sampleCode(), adjustment.sampleSize(), adjustment.arrow(),
                actual, actual == quantity);
    }
}
