package cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRange;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - MES 工艺路线工序设备参数 Response VO")
@Data
@Accessors(chain = true)
public class MesProRouteDeviceParameterRespVO {

    @Schema(description = "参数规则编号")
    private Long ruleId;

    @Schema(description = "参数编码")
    private String parameterCode;

    @Schema(description = "参数名称")
    private String parameterName;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "值类型")
    private String valueType;

    @Schema(description = "参数标准原文")
    private String standardText;

    @Schema(description = "下限")
    private BigDecimal lowerLimit;

    @Schema(description = "目标值")
    private BigDecimal targetValue;

    @Schema(description = "上限")
    private BigDecimal upperLimit;

    @Schema(description = "数值校验：REFERENCE 参考，REQUIRED 强制；未设置时沿用原单区间规则")
    private String validationMode;

    @Schema(description = "数值闭区间；上下限相同为固定值，可按产品规格型号区分")
    private List<MesDeviceParameterRange> ranges;

    @Schema(description = "下拉选项")
    private List<String> optionValues;

    @Schema(description = "默认文本")
    private String defaultText;

    @Schema(description = "小数位数")
    private Integer decimalScale;
}
