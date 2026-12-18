package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** 闭区间；上下限相同即固定值。型号省略时适用于所有型号。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MesDeviceParameterRange {
    private BigDecimal lowerLimit;
    private BigDecimal upperLimit;
    private String productSpecification;

    boolean contains(BigDecimal value) {
        return lowerLimit.compareTo(value) <= 0 && upperLimit.compareTo(value) >= 0;
    }
}
