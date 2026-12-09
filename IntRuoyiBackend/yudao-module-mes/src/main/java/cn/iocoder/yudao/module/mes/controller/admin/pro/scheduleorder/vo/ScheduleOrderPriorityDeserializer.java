package cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;

/** Reject fractional JSON numbers before they can be truncated to a priority. */
public class ScheduleOrderPriorityDeserializer extends JsonDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return context.reportInputMismatch(Integer.class, "排产优先级必须为 JSON 整数");
        }
        // getIntValue rejects overflow; null remains subject to the request's validation rules.
        return parser.getIntValue();
    }
}
