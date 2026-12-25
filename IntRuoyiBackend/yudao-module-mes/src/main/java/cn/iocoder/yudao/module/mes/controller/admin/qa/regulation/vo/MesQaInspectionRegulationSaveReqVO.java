package cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - MES QA 检验规程保存/发布 Request VO")
@Data
public class MesQaInspectionRegulationSaveReqVO implements MesQaInspectionRegulationContent {

    @Schema(description = "QA 检验规程 ID")
    private Long regulationId;

    private MesVersionFile regulationFile;
    private Long fileSourceVersionId;


    @NotNull(message = "缺少草稿编辑版本，请重新加载")
    @jakarta.validation.constraints.Min(0)
    private Long expectedDraftRevision;

    @Schema(description = "DCC 项目代码 ID；产品 QA 必填，通用规程不使用")
    private Long dccProjectCodeId;

    @Schema(description = "规程归属模块：MES_QA=产品 QA；MES_QA_COMMON=通用检验规程")
    private String ownerModule;

    @Schema(description = "按顺序保存到草稿快照的通用规程版本列表；空列表清空，未传保留已有版本选择；无快照时沿用正式绑定；发布后才生效")
    private List<Long> commonRegulationVersionIds;

    @Schema(description = "产品规程批量操作范围；空数组明确表示不分段")
    private List<BatchRange> batchRanges;

    @Data
    public static class BatchRange {
        private String name;
        private String mode;
        private String startKey;
        private String endKey;
        private Boolean includeStart;
        private Boolean includeEnd;
        private List<String> processKeys;
    }

    @Schema(description = "规程编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "规程编码不能为空")
    private String regulationCode;

    @Schema(description = "规程名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "规程名称不能为空")
    private String regulationName;

    @Schema(description = "版本号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "版本号不能为空")
    private String versionNo;

    @Schema(description = "生效日期")
    @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate effectiveDate;

    @Schema(description = "末检是否适用", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "末检适用性不能为空")
    private Boolean finalInspectionApplicable;

    @Schema(description = "末检不适用依据")
    private String finalInspectionNotApplicableReason;

    @Schema(description = "检验类型规则", requiredMode = Schema.RequiredMode.REQUIRED)
    @Valid
    private List<InspectionTypeRule> inspectionTypeRules;

    @Schema(description = "QA 工序及检验项目", requiredMode = Schema.RequiredMode.REQUIRED)
    @Valid
    private List<InspectionProcess> processes;

    @Data
    public static class InspectionTypeRule {
        private String key;
        private String inspectionType;
        private String label;
        private String roundLabel;
        private Boolean required;
        private Integer fixedQuantity;
        private String notApplicableReason;
        private String taskRule;
        private String releaseGate;
    }

    @Data
    public static class InspectionProcess implements MesQaInspectionRegulationContent.ProcessContent {
        private String processCode;
        private String processName;
        private Integer sort;
        @Valid
        private List<InspectionItem> items;
    }

    @Schema(description = "产品 QA 草稿只要求项目排序、编码和名称。未确定的检验内容留空，发布时必须补齐。")
    @Data
    public static class InspectionItem implements MesQaInspectionRegulationContent.ItemContent {
        private Integer itemSort;
        private String itemCode;
        private String itemName;
        private String inspectionMethod;
        private String inspectionTool;
        @Schema(description = "器具未绑定原因；仅记录待补齐台账，不代表可执行检验")
        private String equipmentUnboundReason;
        @Schema(description = "人工确认是否需要设备；false 表示无需设备，保留原文检验要求")
        private Boolean equipmentRequired;
        private String samplingPlanText;
        private String standardText;
        private BigDecimal standardLowerLimit;
        private BigDecimal standardUpperLimit;
        private String standardUnit;
        private Integer standardPrecision;
        private String resultType;
        private List<String> applicableInspectionTypes;
        private Integer firstInspectionQuantity;
        private Integer finalInspectionQuantity;
        private String inspectionLevel;
        private BigDecimal aql;
        private Boolean critical;
        private String failureRule;
        private String sourceNote;
        private Integer sourceOriginalPage;
        private String sourceOriginalItem;
        private String sourceOriginalExcerpt;
        private String sourceOriginalMethod;
        @Valid
        private List<EquipmentOption> equipmentOptions;
    }

    @Data
    public static class EquipmentOption {
        private Long equipmentId;
        private String equipmentCode;
        private String equipmentName;
        private String equipmentNumber;
        private Boolean defaultFlag;
        private Integer sort;
    }
}
