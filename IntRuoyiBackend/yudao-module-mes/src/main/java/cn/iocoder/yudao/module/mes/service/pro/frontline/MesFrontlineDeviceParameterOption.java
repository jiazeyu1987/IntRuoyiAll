package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRange;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.util.List;

public record MesFrontlineDeviceParameterOption(String parameterCode,
                                                String parameterName,
                                                String unit,
                                                BigDecimal lowerLimit,
                                                BigDecimal upperLimit,
                                                BigDecimal defaultValue,
                                                String valueType,
                                                String standardText,
                                                List<String> optionValues,
                                                String defaultText,
                                                Integer decimalScale,
                                                @JsonInclude(JsonInclude.Include.NON_NULL) String validationMode,
                                                @JsonInclude(JsonInclude.Include.NON_NULL) List<MesDeviceParameterRange> ranges) {
    // 未版本化的组长配置只有原上下限，不产生新版规则。
    public MesFrontlineDeviceParameterOption(String parameterCode, String parameterName, String unit,
            BigDecimal lowerLimit, BigDecimal upperLimit, BigDecimal defaultValue, String valueType,
            String standardText, List<String> optionValues, String defaultText, Integer decimalScale) {
        this(parameterCode, parameterName, unit, lowerLimit, upperLimit, defaultValue, valueType,
                standardText, optionValues, defaultText, decimalScale, null, null);
    }
}
