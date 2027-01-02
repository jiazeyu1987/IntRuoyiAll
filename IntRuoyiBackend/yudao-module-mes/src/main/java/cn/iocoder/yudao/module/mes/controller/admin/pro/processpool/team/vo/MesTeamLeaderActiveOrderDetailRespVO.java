package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MappedMaterialEvidence;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

@Schema(description = "管理后台 - 生产组长活跃订单工序提交详情 Response VO")
@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderDetailRespVO {

    private Boolean releasedCorrectionReviewRequired;
    private List<cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesReleasedRecordCorrectionService.FieldView> releasedCorrections;
    private Long activeOrderId;
    private Integer version;
    /** Batch-only supplemental opinions; original decision and signature remain immutable. */
    private java.util.Map<String, String> releasedOpinionCorrections;
    private java.util.Map<String, Object> releasedAttachmentCorrections;
    private Long workOrderId;
    private String workOrderCode;
    private String batchCode;
    private BigDecimal workOrderQuantity;
    private String demandBillNo;
    private String drawingNumber;
    private String productCode;
    private String productName;
    private String productSpecification;
    private LocalDateTime erpCreateTime;
    private String routeName;
    private boolean completionPickSnapshotPresent;
    private List<InputMaterialDetail> inputMaterialUsages;
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.ReviewPickTrace reviewPickTrace;
    private List<ProcessDetail> processes;
    private List<PqcSubmissionDetail> pqcSubmissions;
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFormalProductionLossSummary formalLossSummary;
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource materialLossUnitSource;
    private ActiveOrderStatusSummary activeOrderStatus;
    private PqcProductionReleaseSummary pqcProductionRelease;
    private ReworkSourceDetail reworkSource;
    private List<PreviousLossCycle> previousLossCycles;
    public record PreviousLossCycle(Long activeOrderId, List<ProcessDetail> processes,
            cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFormalProductionLossSummary formalLossSummary) { }
    private List<OperationFact> operationFacts;
    /** Released formal batch-record cell corrections projected onto this detached view. */
    private Map<String,Object> releasedFormCorrections = new LinkedHashMap<>();


    @Data
    @Accessors(chain = true)
    public static class ReworkSourceDetail {
        private Long currentActiveOrderId;
        private Long sourceActiveOrderId;
        private String sourceBusinessStatus;
        private Long reviewId;
        private String reviewCode;
        private String nonconformanceReason;
        private String reviewOpinion;
        private Long qaUserId;
        private LocalDateTime disposedAt;
        private SignatureDetail qaSignature;
        private cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO qaSignatureEvidence;
        private cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO qaSignatureVerification;
    }

    @Data
    @Accessors(chain = true)
    public static class ProcessDetail {
        private Long routeProcessId;
        private Long processId;
        private String processCode;
        private String processName;
        private Boolean keyFlag;
        private BigDecimal requiredQuantity;
        private BigDecimal submittedQuantity;
        private Integer submissionCount;
        private Boolean quantityConflict;
        private BigDecimal overageQuantity;
        private List<InputMaterialDetail> inputMaterials;
        private List<SupplementMaterialDetail> supplementMaterials;
        private List<SubmissionDetail> submissions;
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY)
        private List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.InternalSubmission> internalSubmissions;
        private List<PqcSubmissionDetail> pqcSubmissions;
    }

    @Data
    @Accessors(chain = true)
    public static class InputMaterialDetail {
        private List<String> registrationRequirements;
        private List<MappedMaterialEvidence.Replacement> replacements;
        private List<MappedMaterialEvidence.Supplement> mappedSupplements;
        private String balanceClass;
        private String balanceUnit;
        private BigDecimal bomQuantity;
        private Long materialId;
        private String materialCode;
        private String materialName;
        private String materialSpecification;
        private String unitName;
        private Boolean unitConflict;
        private List<String> batchCodes;
        private BigDecimal requestedQuantity;
        private BigDecimal actualQuantity;
        private BigDecimal baseActualQuantity;
        private List<Long> sourcePickListIds;
        private List<String> sourcePickListNos;
        private List<Long> sourcePickListItemIds;
        private List<SourcePickListDocument> sourcePickListDocuments;
        private String sourceSnapshotHash;
        @Schema(description = "冻结输入物料未匹配正式领料时的非阻断提示")
        private String sourceMatchWarning;
        @Schema(description = "冻结路线中配置该物料为产出的工序名称，不代表实际消耗")
        private List<String> routeOutputProcessNames;
    }

    @Data
    @Accessors(chain = true)
    public static class SourcePickListDocument {
        private Long id;
        private String billNo;
        private String documentStatus;
        private LocalDateTime billDate;
        private List<String> productionOrderNos;
        private List<Long> sourcePickListItemIds;
        private List<String> batchCodes;
        private BigDecimal actualQuantity;
    }

    @Data
    @Accessors(chain = true)
    public static class SupplementMaterialDetail {
        private String documentStatus;
        private Long materialId;
        private String materialCode;
        private String materialName;
        private String materialSpecification;
        private List<String> batchCodes;
        private BigDecimal requestedQuantity;
        private BigDecimal actualQuantity;
        private BigDecimal baseActualQuantity;
        private List<Long> sourceReplenishmentListIds;
        private List<String> sourceReplenishmentListNos;
        private List<Long> sourceReplenishmentListItemIds;
    }

    @Data
    @Accessors(chain = true)
    public static class SubmissionDetail {
        private List<cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.InputMaterialLoss> inputLosses;
        private List<cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.InputMaterialLoss.Reason> inputLossReasons;
        private List<LossDetail> lossDetails = List.of();
        private Long eventId;
        private String originalBusinessIdentityJson;
        /** 当前订单分配量，累计和进度使用此值。 */
        private BigDecimal submittedQuantity;
        /** 正式事件原始生产量，跨单分配前，一次事件仅计算一次。 */
        private BigDecimal originalOutputQuantity;
        private String reviewStatus;
        private BigDecimal currentOutputQuantity;
        private BigDecimal currentLossQuantity;
        /** 正式事件原始损耗量，非物料明细推算或订单分配量。 */
        private BigDecimal originalLossQuantity;
        /** 已签结构明确为无输出物料的产品损耗时，按产品计量契约返回支。 */
        private String productLossQuantityUnit;
        private String submitterName;
        private String reviewerName;
        private LocalDateTime submittedAt;
        private SignatureDetail submitterSignature;
        private SignatureDetail reviewerSignature;
        private Boolean quantityConflict;
        private List<SubmissionDeviceDetail> devices;
        private List<SubmissionDeviceParameterDetail> deviceParameters;
        private List<ClearanceConfirmationDetail> clearanceConfirmations;
        private List<SubmissionMaterialDetail> materials;
    }

    @Data
    @Accessors(chain = true)
    public static class LossDetail {
        private Long reasonId;
        private String reasonCode;
        private String reasonName;
        private BigDecimal quantity;
    }

    @Data
    @Accessors(chain = true)
    public static class SubmissionDeviceDetail {
        private Long deviceId;
        private String deviceCode;
        private String deviceName;
        private Boolean inMeteringValidityPeriod;
    }

    @Data
    @Accessors(chain = true)
    public static class SubmissionMaterialDetail {
        private Long materialId;
        private String materialCode;
        private String materialName;
        private String materialSpecification;
        private BigDecimal outputQuantity;
        private BigDecimal lossQuantity;
        private List<LossDetail> lossDetails = List.of();
        private List<SubmissionDeviceDetail> devices;
        private List<SubmissionDeviceParameterDetail> deviceParameters;
        private List<ClearanceConfirmationDetail> clearanceConfirmations;
    }

    @Data
    @Accessors(chain = true)
    public static class SubmissionDeviceParameterDetail {
        private String correctionKey;
        private String correctionBlockedReason;
        private List<cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesReleasedParameterService.Entry> correctionHistory;
        private Long deviceId;
        private String deviceCode;
        private String deviceName;
        private String parameterCode;
        private String parameterName;
        private String unit;
        private BigDecimal value;
        private String textValue;
        private BigDecimal lowerLimit;
        private BigDecimal upperLimit;
        private String validationMode;
        private List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRange> ranges;
        private String parameterStatus;
    }

    @Data
    @Accessors(chain = true)
    public static class ClearanceConfirmationDetail {
        private String key;
        private String label;
        private Boolean confirmed;
        private String description;
    }

    @Data
    @Accessors(chain = true)
    public static class PqcSubmissionDetail {
        private Long pqcTaskId;
        private List<Long> pqcTaskIds;
        private Long submittedEventId;
        private List<Long> submittedEventIds;
        private List<String> originalBusinessIdentities;
        private Long productionEventId;
        private List<Long> productionEventIds;
        private List<SignatureDetail> productionSubmitterSignatures;
        private Long qaProcessId;
        private String qaProcessCode;
        private String qaProcessName;
        private Integer qaProcessSort;
        private String qaItemCode;
        private String inspectionRuleKey;
        private String inspectionType;
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        private LocalDate businessDate;
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        private LocalDate inspectionDate;
        private String shiftCode;
        private Integer roundNo;
        private Integer inspectionGroupNo;
        private java.util.List<String> reviewStatuses;
        private Boolean qaConcessionClosed;
        private String qaClosedDisposition;
        private Integer actualInspectionQuantity;
        private Integer scrapQuantity;
        private Integer submittedInspectionQuantity;
        private Integer submittedScrapQuantity;
        private String taskStatus;
        private String submitterName;
        private String reviewerName;
        private List<SignatureDetail> submitterSignatures;
        private List<SignatureDetail> reviewerSignatures;
        private List<PqcSubmissionItemDetail> submittedItems;
        private List<PqcSubmissionItemDetail> processInspectionItems;
    }

    @Data
    @Accessors(chain = true)
    public static class SignatureDetail {
        private Long signatureId;
        private String signerName;
        private LocalDateTime signedAt;
        @Schema(description = "生产表单中本次操作或复核的实际完成时间（北京时间）")
        private LocalDateTime completedAt;
        private String role;
        private String signerNameStatus;
        private cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO verification;
    }

    @Data
    @Accessors(chain = true)
    public static class PqcProductionReleaseSummary {
        private String status;
        private String statusLabel;
        private SignatureDetail signature;
    }

    @Data
    @Accessors(chain = true)
    public static class ActiveOrderStatusSummary {
        private String status;
        private String statusLabel;
    }

    @Data
    @Accessors(chain = true)
    public static class OperationFact {
        private String handoverFromName;
        private String handoverToName;
        private String handoverReason;
        private Long id;
        private String operationType;
        private String operationName;
        private String sourceType;
        private String sourceId;
        private Long actorUserId;
        private String actorName;
        private Long signatureId;
        private LocalDateTime completedAt;
        private LocalDateTime signedAt;
        private String nonconformanceReason;
        private String reviewMaterialUrl;
        private Long reviewMaterialFileId;
        private String reviewMaterialsJson;
        private String reviewOpinion;
        private String disposition;
        private String qaSignature;
        private Long qaUserId;
        private String resultStatus;
        private LocalDateTime occurredAt;
        private String sourceSnapshotHash;
    }

    @Data
    @Accessors(chain = true)
    public static class PqcSubmissionItemDetail {
        private Long pqcTaskId;
        private Long submittedEventId;
        private Long aggregateDetailId;
        private Integer sampleNo;
        private String itemCode;
        private String itemName;
        private String inspectionMethod;
        private String standardText;
        private String measuredValue;
        private String itemResult;
        private String judgement;
        private Long selectedEquipmentId;
        private String selectedEquipmentCode;
        private String selectedEquipmentName;
        private String selectedEquipmentNumber;
    }
}
