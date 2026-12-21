package cn.iocoder.yudao.module.mes.service.pro.processpool;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.regex.Pattern;

/** 报工事件中的 Long 由 NumberSerializer 写成整数或十进制字符串，不能用 asLong 做宽松转换。 */
public final class MesProductionPayloadId {
    private static final Pattern DECIMAL_ID = Pattern.compile("[1-9][0-9]{0,18}");

    private MesProductionPayloadId() {}

    public static Long positive(JsonNode node) {
        if (node == null) return null;
        if (node.isIntegralNumber() && node.canConvertToLong() && node.longValue() > 0) {
            return node.longValue();
        }
        return node.isTextual() ? positiveDecimal(node.textValue()) : null;
    }

    public static Long positiveDecimal(String text) {
        if (text == null || !DECIMAL_ID.matcher(text).matches()
                || (text.length() == 19 && text.compareTo(Long.toString(Long.MAX_VALUE)) > 0)) {
            return null;
        }
        return Long.valueOf(text);
    }
}
