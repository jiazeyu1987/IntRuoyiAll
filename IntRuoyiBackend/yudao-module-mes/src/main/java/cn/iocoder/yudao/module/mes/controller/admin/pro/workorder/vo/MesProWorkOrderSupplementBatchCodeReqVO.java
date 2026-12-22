package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.IOException;

@Schema(description = "管理后台 - 补录生产订单正式批号")
public record MesProWorkOrderSupplementBatchCodeReqVO(
        @JsonDeserialize(using = MesProWorkOrderSupplementBatchCodeReqVO.IdDeserializer.class) Long id,
        @Schema(description = "原始凭证上的正式批号，保留前导零")
        @JsonDeserialize(using = MesProWorkOrderSupplementBatchCodeReqVO.TextDeserializer.class) String batchCode) {

    // 禁止 Jackson 将小数截断为 ID，或将已经丢失精度的 JS 数字作为大 ID。
    public static class IdDeserializer extends JsonDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                long id = parser.getLongValue();
                if (id > 0 && id <= 9007199254740991L) return id;
            } else if (parser.hasToken(JsonToken.VALUE_STRING)) {
                String text = parser.getText();
                if (text.matches("[1-9][0-9]{0,18}")
                        && (text.length() < 19 || text.compareTo(Long.toString(Long.MAX_VALUE)) <= 0)) {
                    return Long.valueOf(text);
                }
            }
            return context.reportInputMismatch(Long.class, "编号必须为正整数，大编号须使用字符串");
        }
    }

    public static class TextDeserializer extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "字段 %s 必须为字符串", parser.currentName());
            }
            return parser.getText();
        }
    }
}
