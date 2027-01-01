package cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - MES 工艺路线工序流程配置保存 Request VO")
@Data
public class MesProRouteFlowProcessConfigSaveReqVO {

    @Schema(description = "工艺路线工序ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "工艺路线工序不能为空")
    private Long routeProcessId;

    @Schema(description = "当前用途是否启用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "启用状态不能为空")
    private Boolean enabled;

    @Schema(description = "批记录执行模式：SEQUENTIAL/PARALLEL", example = "SEQUENTIAL")
    private String executionMode;

    @Schema(description = "生产数量系数，工序计划数量=成品数量*生产数量系数，默认 1", example = "3.000000")
    private BigDecimal productionQuantityFactor;

    @Schema(description = "当前工序输入物料ID列表")
    private List<Long> inputMaterialIds;

    private Map<String, String> inputBalanceClasses;
    private List<MesInputReplacementVO> inputReplacements;

    @Schema(description = "当前工序输出物料ID列表，一线报工需要填写完成数量、损耗数量和批号")
    private List<Long> outputMaterialIds;

    private List<MesRouteMaterialGroupVO> inputMaterialGroups;
    private List<MesRouteMaterialGroupVO> outputMaterialGroups;

    @Schema(description = "输出物料数量系数，键为物料ID，值为订单生产数量的倍数")
    private Map<Long, BigDecimal> outputMaterialQuantityFactors;

    @Schema(description = "产出完成判定：ALL 全部完成，ANY 按生产用料清单选用一种，REPORT_ANY 报工任选一种达标")
    private String outputCompletionMode;

    @Schema(description = "用途内批记录报表列表")
    @Valid
    private List<MesProRouteFlowBatchRecordSaveReqVO> batchRecordReports;

    @Schema(description = "用途内动态表单中心绑定列表")
    @Valid
    private List<MesProRouteFlowFormBindingSaveReqVO> formBindings;

    @Schema(description = "是否显式保存过批记录表单绑定快照")
    private Boolean batchRecordBindingSnapshotExplicit;

    @Schema(description = "备注")
    private String remark;

}
