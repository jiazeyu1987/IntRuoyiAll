package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.invalid;

/** 路线/工艺保存、订单冻结、生产录入和更正共用的数值规则。 */
public final class MesDeviceParameterRanges {
    private static final Set<String> FIELDS = Set.of("lowerLimit", "upperLimit", "productSpecification");
    private MesDeviceParameterRanges() {}

    public static void validate(JSONObject rule) {
        if (rule.get("ranges") == null && rule.get("validationMode") == null) return;
        String label = "参数“" + rule.getString("parameterName") + "”（" + rule.getString("parameterCode") + "）";
        String type = rule.getString("valueType");
        if (!("INTEGER".equals(type) || "DECIMAL".equals(type))
                || rule.get("lowerLimit") != null || rule.get("upperLimit") != null) {
            throw invalid(label + "：多区间仅适用于数值参数，不能同时设置原单区间上下限");
        }
        requireMode(label, rule.getString("validationMode"));
        if (!(rule.get("ranges") instanceof List<?> entries) || entries.isEmpty()) {
            throw invalid(label + "：请至少填写一个区间或固定值");
        }
        JSONArray ranges = rule.getJSONArray("ranges");
        for (Object entry : ranges) {
            if (!(entry instanceof JSONObject row) || !FIELDS.containsAll(row.keySet())
                    || !(row.get("lowerLimit") instanceof Number) || !(row.get("upperLimit") instanceof Number)) {
                throw invalid(label + "：每个区间都要填写数值上下限，固定值请填写相同的上下限");
            }
            if (row.get("productSpecification") != null && !(row.get("productSpecification") instanceof String)) {
                throw invalid(label + "：产品型号必须是文本");
            }
        }
        List<MesDeviceParameterRange> values = ranges.toJavaList(MesDeviceParameterRange.class);
        Integer scale = rule.getInteger("decimalScale");
        requireRanges(label, values, type, scale);
        BigDecimal target = rule.getBigDecimal("defaultValue");
        if (target != null) {
            requirePrecision(label, type, scale, target);
            for (String model : values.stream().map(MesDeviceParameterRange::getProductSpecification).distinct().toList()) {
                if (values.stream().noneMatch(r -> Objects.equals(model, r.getProductSpecification()) && r.contains(target))) {
                    throw invalid(label + "：默认值必须位于" + (model == null ? "" : "型号“" + model + "”的")
                            + "允许区间内；各型号无共同默认值时请留空");
                }
            }
        }
    }

    private static void requireRanges(String label, List<MesDeviceParameterRange> ranges, String type, Integer scale) {
        if (ranges == null || ranges.isEmpty()) throw invalid(label + "：缺少区间或固定值");
        for (MesDeviceParameterRange range : ranges) {
            if (range == null || range.getLowerLimit() == null || range.getUpperLimit() == null) {
                throw invalid(label + "：每个区间都要填写上下限");
            }
            String model = range.getProductSpecification();
            if (model != null && (model.isBlank() || !model.equals(model.strip()))) {
                throw invalid(label + "：产品型号不能为空白或带首尾空格");
            }
            if ((ranges.get(0).getProductSpecification() == null) != (model == null)) {
                throw invalid(label + "：不能混用通用区间和分型号区间，请为每条区间填写型号或全部留空");
            }
            if (range.getLowerLimit().compareTo(range.getUpperLimit()) > 0) {
                throw invalid(label + "：区间下限不能大于上限");
            }
            requirePrecision(label, type, scale, range.getLowerLimit());
            requirePrecision(label, type, scale, range.getUpperLimit());
        }
    }

    private static void requireMode(String label, String mode) {
        if (!"REFERENCE".equals(mode) && !"REQUIRED".equals(mode)) {
            throw invalid(label + "：请选择参考或强制校验");
        }
    }

    private static void requirePrecision(String label, String type, Integer scale, BigDecimal value) {
        int digits = "INTEGER".equals(type) ? 0 : scale == null ? 6 : scale;
        if (value.stripTrailingZeros().scale() > digits) {
            throw invalid(label + "：最多允许 " + digits + " 位小数");
        }
    }

    /** 仅在加入/重建订单时匹配工单规格型号，生产和更正不重查当前工艺或产品。 */
    static List<MesDeviceParameterRange> forOrder(MesDeviceParameterSnapshotRule rule, String specification) {
        List<MesDeviceParameterRange> ranges = rule.getRanges();
        if (ranges == null && rule.getValidationMode() == null) return null;
        String label = "设备 " + rule.getDeviceId() + " 的参数“" + rule.getParameterName() + "”";
        requireMode(label, rule.getValidationMode());
        if (rule.getStandardText() == null || rule.getStandardText().isBlank()) throw invalid(label + "：缺少标准说明");
        requireRanges(label, ranges, rule.getValueType(), rule.getDecimalScale());
        if (ranges.get(0).getProductSpecification() == null) return ranges;
        if (specification == null || specification.isBlank()) throw invalid(label + "：工单缺少产品规格型号");
        List<MesDeviceParameterRange> selected = ranges.stream()
                .filter(r -> specification.strip().equals(r.getProductSpecification())).toList();
        if (selected.isEmpty()) throw invalid(label + "：未配置工单型号“" + specification + "”的区间");
        return selected;
    }

    /** 旧规则仍只标记越界；新规则按区间并集校验，不能把两个区间中间的空档判作正常。 */
    public static String status(String code, BigDecimal value, BigDecimal lower, BigDecimal upper,
                                String mode, List<MesDeviceParameterRange> ranges, String type, Integer scale) {
        if (mode == null && ranges == null) {
            if (value == null) return null;
            if (lower != null && value.compareTo(lower) < 0) return "BELOW_LOWER";
            if (upper != null && value.compareTo(upper) > 0) return "ABOVE_UPPER";
            return "NORMAL";
        }
        String label = "参数“" + code + "”";
        requireMode(label, mode);
        requireRanges(label, ranges, type, scale);
        String model = ranges.get(0).getProductSpecification();
        if (ranges.stream().anyMatch(r -> !Objects.equals(model, r.getProductSpecification()))) {
            throw invalid(label + "：冻结标准包含多个产品型号，不能跨型号校验");
        }
        if (value == null) throw invalid(label + "：请填写数值");
        requirePrecision(label, type, scale, value);
        if (ranges.stream().anyMatch(r -> r.contains(value))) return "NORMAL";
        if ("REFERENCE".equals(mode)) return "OUT_OF_RANGE";
        String allowed = ranges.stream().map(r -> r.getLowerLimit().compareTo(r.getUpperLimit()) == 0
                ? r.getLowerLimit().toPlainString() : r.getLowerLimit() + "～" + r.getUpperLimit())
                .collect(Collectors.joining("、"));
        throw invalid(label + "：实测值 " + value + " 不在强制范围内，请填写 " + allowed);
    }
}
