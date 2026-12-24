package cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - MES QA 检验规程发布版本 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesQaInspectionRegulationPublishedVersionRespVO implements MesQaInspectionRegulationContent {

    private Long dccProjectCodeId;
    private Long regulationId;

    private MesVersionFile regulationFile;
    private Long fileSourceVersionId;

    private Long publishedVersionId;
    private String versionNo;
    private Long draftRevision;

    @Schema(description = "草稿待补字段；仅表示内容缺项，不代表已发布或可生产")
    private List<MesQaInspectionRegulationMissingFieldVO> missingFields;

    @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate effectiveDate;
    private LocalDateTime publishedAt;
    private Boolean immutable;
    private String lifecycleStatus;
    private String regulationCode;
    private String regulationName;
    private Boolean finalInspectionApplicable;
    private String finalInspectionNotApplicableReason;
    private List<InspectionTypeRule> inspectionTypeRules;
    private List<InspectionProcess> processes;
    private List<MesQaInspectionRegulationSaveReqVO.BatchRange> batchRanges;
    @Schema(description = "该版本发布时的关联快照；null 表示旧版本未记录，空列表表示无关联")
    private List<MesQaCommonRegulationVersionOptionRespVO> commonRegulationVersions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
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
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InspectionProcess implements MesQaInspectionRegulationContent.ProcessContent {
        private Long qaProcessId;
        private String processCode;
        private String processName;
        private Integer sort;
        private List<InspectionItem> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InspectionItem implements MesQaInspectionRegulationContent.ItemContent {
        private Integer itemSort;
        private String itemCode;
        private String itemName;
        private String inspectionMethod;
        private String inspectionTool;
        @Schema(description = "发布时的器具未绑定原因，执行前仍需检查当前有效设备配置")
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
        private List<EquipmentOption> equipmentOptions;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EquipmentOption {
        private Long equipmentId;
        private String equipmentCode;
        private String equipmentName;
        private String equipmentNumber;
        private Boolean defaultFlag;
        private Integer sort;
    }

}
