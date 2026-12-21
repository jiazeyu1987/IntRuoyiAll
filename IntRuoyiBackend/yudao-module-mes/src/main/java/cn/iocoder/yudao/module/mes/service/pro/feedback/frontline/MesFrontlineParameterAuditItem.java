package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRange;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

@Data
@Accessors(chain = true)
public class MesFrontlineParameterAuditItem {

    private Integer readingIndex;
    private Long materialId;
    private String materialName;
    private Long deviceId;
    private String parameterCode;
    private String parameterName;
    private String unit;
    private BigDecimal value;
    private String textValue;
    private BigDecimal lowerLimit;
    private BigDecimal upperLimit;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String validationMode;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<MesDeviceParameterRange> ranges;
    private String parameterStatus;
    private String resolutionStatus;
    private String reasonCode;
    private String snapshotSource;
}
