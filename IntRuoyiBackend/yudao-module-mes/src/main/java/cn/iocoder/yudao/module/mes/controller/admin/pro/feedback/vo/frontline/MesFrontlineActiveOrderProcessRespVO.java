package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "管理后台 - MES 一线生产活跃订单冻结工序 Response VO")
@Data
public class MesFrontlineActiveOrderProcessRespVO {

    private Long activeOrderId;
    private Long routeId;
    private Long routeVersionId;
    private String routeCode;
    private String routeName;
    private Long routeProcessId;
    private Long processId;
    private String processCode;
    private String processName;
    private Integer sort;
    private Long workstationId;
    private String workstationCode;
    private String workstationName;
    private BigDecimal lossCoefficient;
    private BigDecimal targetQuantity;
    private BigDecimal submittedQuantity;
    @Schema(description = "当前工序最近一次有效报工的工序数量，无报工时为空")
    private BigDecimal lastSubmittedQuantity;
    @Schema(description = "当前工序关联正式生产事件的累计损耗，每个事件仅计一次")
    private BigDecimal totalLossQuantity;
    @Schema(description = "按冻结输出零件统计的累计提交量（含待复核），键为物料ID")
    private Map<Long, BigDecimal> outputSubmittedQuantities;
    @Schema(description = "当前工序最近一次有效报工的各物料原始产出数量，键为物料ID，无报工时为空映射")
    private Map<Long, BigDecimal> lastOutputQuantities;
    @Schema(description = "报工任选一种输出物料，任一种累计达标即完成")
    private boolean reportAnyOutput;
}
