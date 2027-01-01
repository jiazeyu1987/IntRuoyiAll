package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline;

import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - MES 一线 PQC QA 工序 Response VO")
@Data
public class MesFrontlinePqcProcessRespVO {

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private Boolean internalReportingEnabled;

    @Schema(description = "工艺路线编号，仅用于追溯订单所属 DCC 项目")
    private Long routeId;
    @Schema(description = "工艺路线编码")
    private String routeCode;
    @Schema(description = "工艺路线名称")
    private String routeName;
    @Schema(description = "DCC 项目代码编号")
    private Long dccProjectCodeId;
    @Schema(description = "QA 规程根编号")
    private Long regulationId;
    @Schema(description = "QA 规程编码")
    private String regulationCode;
    @Schema(description = "QA 规程名称")
    private String regulationName;
    @Schema(description = "QA 规程来源类型：PRODUCT_QA/COMMON_PACKAGING")
    private String regulationSourceType;
    @Schema(description = "QA 规程发布版本编号")
    private Long regulationVersionId;
    @Schema(description = "QA 工序编号")
    private Long qaProcessId;
    @Schema(description = "QA 工序编码")
    private String qaProcessCode;

    private String batchRangeName;
    @Schema(description = "QA 工序名称")
    private String qaProcessName;
    @Schema(description = "QA 工序排序")
    private Integer qaProcessSort;
    @Schema(description = "活跃订单编号")
    private Long activeOrderId;
    @Schema(description = "发布态 QA 规程是否启用末检")
    private Boolean finalInspectionApplicable;
    @Schema(description = "锁定 QA 发布版本的首检、巡检、末检规则")
    private List<QaInspectionTypeRule> inspectionTypeRules;
    @Schema(description = "当前任务的 QA 检验项目")
    private List<PqcInspectionItem> inspectionItems;
    @Schema(description = "当前 QA 工序的 PQC 任务摘要")
    private PqcTaskSummary taskSummary;
    @Schema(description = "当前 QA 工序待检任务选项")
    private List<PqcTaskOption> pqcTaskOptions;
    private List<cn.iocoder.yudao.module.mes.service.pro.frontline.MesPqcDailyProduction.Day> productionDays;
    private String productionProblem;
    @Schema(description = "当前订单可绑定的正式生产提交事件")
    private List<ProductionSubmitCandidate> productionSubmitCandidates;

    @Data
    public static class PqcTaskOption {
        private Long inspectionTotal;
        private Long dailyProductionQuantity;
        private Long reportedDailyQuantity;
        private String productionEvidence;
        private String productionNotice;
        @Schema(description = "仅用于检验填报签名颜色，不影响提交")
        private boolean productionTimeWarning;
        private Long quantitySourceEventId;
        @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
        private LocalDate submittedDate;
        private String submittedByName;
        private Long submittedById;
        private LocalDateTime submittedAt;
        @Schema(description = "检验员本次签名时选填的实际完成时间（北京时间）")
        @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime businessOccurredAt;
        private LocalDateTime signedAt;
        private Long pqcTaskId;
        private Integer inspectionGroupNo;
        private Long routeProcessId;
        private Long processId;
        private String productionProcessName;
        private Long regulationVersionId;
        private Long qaProcessId;
        private String qaItemCode;
        private String inspectionRuleKey;
        private String taskStatus;
        private String cancelReason;
        private Long submittedEventId;
        private String submittedContentHash;
        private SubmittedInspection submittedInspection;
        private List<PqcReviewHistory> reviewHistory;
        private String currentReviewStatus;
        private Integer ruleSort;
        private QaInspectionTypeRule inspectionTypeRule;
        private Boolean finalInspectionApplicable;
        private String inspectionType;
        private LocalDate businessDate;
        private String shiftCode;
        private Integer roundNo;
        @Schema(description = "任务实际创建时间")
        private LocalDateTime createTime;
        private Integer plannedInspectionQuantity;
        private java.util.Map<String, Integer> draftInspectionItemQuantities;
        private List<PqcInspectionItem> inspectionItems;
    }

    @Data
    public static class PqcReviewHistory {
        private Long reviewId;
        private Long eventId;
        private String reviewStatus;
        private String reviewRemark;
        private LocalDateTime reviewedAt;
        private Long reviewerUserId;
        private String reviewerName;
        private String reviewSignatureName;
        private LocalDateTime reviewSignedAt;
        private LocalDateTime reviewBusinessOccurredAt;
        private Integer reviewRound;
        private Long revisionId;
    }

    @Data
    public static class SubmittedInspection {
        private Integer actualInspectionQuantity;
        private Integer scrapQuantity;
        private List<SubmittedInspectionItem> items;
    }

    @Data
    public static class SubmittedInspectionItem {
        private String itemCode;
        private String selectedEquipmentNumber;
        private List<String> sampleValues;
    }

    @Data
    public static class QaInspectionTypeRule {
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
    public static class PqcTaskSummary {
        private String state;
        private Integer totalCount;
        private Integer pendingCount;
        private Integer submittedCount;
        private Integer confirmedCount;
        private Integer cancelledCount;
    }

    @Data
    public static class PqcInspectionItem {
        private Integer plannedInspectionQuantity;
        private MesQcSamplingPlan.Evidence samplingEvidence;
        private Integer itemSort;
        private String itemCode;
        private String itemName;
        private String inspectionMethod;
        private String standardText;
        private String inspectionTool;
        @Schema(description = "规程发布时的器具未绑定原因")
        private String equipmentUnboundReason;
        private String samplingPlanText;
        private BigDecimal standardLowerLimit;
        private BigDecimal standardUpperLimit;
        private String standardUnit;
        private Integer standardPrecision;
        private Boolean equipmentRequired;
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
        private List<PqcEquipmentOption> equipmentOptions;
        private Long lastSelectedEquipmentId;
        private String lastSelectedEquipmentNumber;
    }

    @Data
    public static class ProductionSubmitCandidate {
        private Long eventId;
        private LocalDateTime serverSubmitTime;
        private Long activeOrderId;
        private Long routeProcessId;
        private Long processId;
    }

    @Data
    public static class PqcEquipmentOption {
        private Long equipmentId;
        private String equipmentCode;
        private String equipmentName;
        private String equipmentNumber;
        private Boolean defaultFlag;
        private Integer sort;
        private List<PqcDeviceParameter> parameters;
    }

    @Data
    public static class PqcDeviceParameter {
        private String parameterCode;
        private String parameterName;
        private String unit;
        private BigDecimal lowerLimit;
        private BigDecimal upperLimit;
        private BigDecimal defaultValue;
        private String valueType;
        private String standardText;
        private List<String> optionValues;
        private String defaultText;
        private Integer decimalScale;
    }
}
