package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.InputMaterialLoss;
import com.alibaba.fastjson.JSON;
import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderDetail {

    public record InternalSubmission(Long eventId, Long feedbackId, int sequence, String name, boolean lastStep,
                                     BigDecimal outputQuantity, BigDecimal lossQuantity,
                                     List<InputMaterialLoss> inputLosses, List<InputMaterialLoss.Reason> inputLossReasons,
                                     LocalDateTime submittedAt,
                                     Long employeeId, String signerName, Long signatureId, LocalDateTime signedAt,
                                     List<LossDetail> lossDetails, String reviewStatus, Long reviewId, Long reviewSignatureId) {
        static InternalSubmission from(MesProProcessPoolEventDO event, SignatureDetail signature) {
            return from(event, signature, null);
        }

        static InternalSubmission from(MesProProcessPoolEventDO event, SignatureDetail signature,
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO approved) {
            var payload = JSON.parseObject(event.getRawPayload());
            var step = payload.getJSONObject("internalProcess");
            boolean last = MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType());
            if (step == null || step.getInteger("sequence") == null
                    || step.getInteger("count") == null || step.getIntValue("sequence") < 1
                    || step.getIntValue("sequence") > step.getIntValue("count")
                    || last != step.getInteger("sequence").equals(step.getInteger("count"))
                    || step.getString("name") == null || step.getString("name").trim().isEmpty()
                    || payload.getBigDecimal("outputQuantity") == null || payload.getBigDecimal("lossQuantity") == null) {
                throw new IllegalStateException("内部工序报工记录不完整，事件 " + event.getId());
            }
            return new InternalSubmission(event.getId(), event.getFeedbackSourceId(),
                    step.getInteger("sequence"), step.getString("name"), last,
                    payload.getBigDecimal("outputQuantity"), payload.getBigDecimal("lossQuantity"),
                    JsonUtils.parseArray(payload.getString("inputLosses"), InputMaterialLoss.class),
                    JsonUtils.parseArray(payload.getString("inputLossReasons"), InputMaterialLoss.Reason.class),
                    event.getServerSubmitTime(), event.getActualEmployeeId(), signature.getSignerName(),
                    signature.getSignatureId(), signature.getSignedAt(),
                    JsonUtils.parseArray(payload.getString("lossDetails"), LossDetail.class),
                    approved == null ? "PENDING" : "APPROVED",
                    approved == null ? null : approved.getId(),
                    approved == null ? null : approved.getReviewSignatureId());
        }
    }

    public record PqcOrderContext(BigDecimal workOrderQuantity, String batchCode, String productSpecification,
                                  List<ProcessDetail> processes) {}

    private Long activeOrderId;
    private Integer version;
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
    private List<InputMaterialDetail> inputMaterialUsages = List.of();
    // 只供评审读取时区分空快照与未生成快照，不作为正式订单或签名数据序列化。
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean completionPickSnapshotPresent;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private ReviewPickTrace reviewPickTrace;

    public record ReviewPickTrace(String source, String note, List<ReviewPickLine> lines) {}
    public record ReviewPickLine(String pickListId, String billNo, String materialCode, String materialName, BigDecimal actualQuantity,
                                 String unit, String lotNumber, String missingReason) {}

    private List<ProcessDetail> processes = List.of();
    private List<PqcSubmissionDetail> pqcSubmissions = List.of();
    private MesFormalProductionLossSummary formalLossSummary;
    private MaterialLossUnitSource materialLossUnitSource;

    /** Read-only loss units expose no additional pick document, line, batch or quantity. */
    public record MaterialLossUnit(String materialCode, String unitName, boolean unitConflict) {}
    public record MaterialLossUnitSource(String source, String status, String message, List<MaterialLossUnit> units) {}

    private ActiveOrderStatusSummary activeOrderStatus;
    private PqcProductionReleaseSummary pqcProductionRelease;
    private ReworkSourceDetail reworkSource;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private List<PreviousLossCycle> previousLossCycles = List.of();
    public record PreviousLossCycle(Long activeOrderId, List<ProcessDetail> processes,
                                    MesFormalProductionLossSummary formalLossSummary) { }
    private List<OperationFact> operationFacts = List.of();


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
        private List<InputMaterialDetail> inputMaterials = List.of();
        private List<SupplementMaterialDetail> supplementMaterials = List.of();
        private List<SubmissionDetail> submissions = List.of();
        @com.fasterxml.jackson.annotation.JsonIgnore
        private List<InternalSubmission> internalSubmissions = List.of();
        private List<PqcSubmissionDetail> pqcSubmissions = List.of();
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
        /** 正式领料冻结来源的单位，不使用当前主数据推断历史单位。 */
        private String unitName;
        private Boolean unitConflict;
        private List<String> batchCodes = List.of();
        private BigDecimal requestedQuantity;
        private BigDecimal actualQuantity;
        private BigDecimal baseActualQuantity;
        private List<Long> sourcePickListIds = List.of();
        private List<String> sourcePickListNos = List.of();
        private List<Long> sourcePickListItemIds = List.of();
        private List<SourcePickListDocument> sourcePickListDocuments = List.of();
        private String sourceSnapshotHash;
        private String sourceMatchWarning;
        private List<String> routeOutputProcessNames = List.of();
    }

    @Data
    @Accessors(chain = true)
    public static class SourcePickListDocument {
        private Long id;
        private String billNo;
        private String documentStatus;
        private LocalDateTime billDate;
        private List<String> productionOrderNos = List.of();
        // This document's issue for the enclosing material, not the order/process usage.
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
        private List<String> batchCodes = List.of();
        private BigDecimal requestedQuantity;
        private BigDecimal actualQuantity;
        private BigDecimal baseActualQuantity;
        private List<Long> sourceReplenishmentListIds = List.of();
        private List<String> sourceReplenishmentListNos = List.of();
        private List<Long> sourceReplenishmentListItemIds = List.of();
    }

    @Data
    @Accessors(chain = true)
    public static class SubmissionDetail {
        private List<cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.InputMaterialLoss> inputLosses;
        private List<cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.InputMaterialLoss.Reason> inputLossReasons;
        private List<LossDetail> lossDetails = List.of();
        private Long eventId;
        /** Original business event fields, independent of signature content. */
        private String originalBusinessIdentityJson;
        /** 当前订单分配量，累计和进度使用此值。 */
        private BigDecimal submittedQuantity;
        /** 正式事件原始生产量，跨单分配前，一次事件仅计算一次。 */
        private BigDecimal originalOutputQuantity;
        private String reviewStatus;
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
        private List<SubmissionDeviceDetail> devices = List.of();
        private List<SubmissionDeviceParameterDetail> deviceParameters = List.of();
        private List<ClearanceConfirmationDetail> clearanceConfirmations = List.of();
        private List<SubmissionMaterialDetail> materials = List.of();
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
        private List<SubmissionDeviceDetail> devices = List.of();
        private List<SubmissionDeviceParameterDetail> deviceParameters = List.of();
        private List<ClearanceConfirmationDetail> clearanceConfirmations = List.of();
    }

    @Data
    @Accessors(chain = true)
    public static class SubmissionDeviceParameterDetail {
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
        private List<MesDeviceParameterRange> ranges;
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
        private Long regulationVersionId;
        private List<Long> pqcTaskIds = List.of();
        private Long submittedEventId;
        private List<Long> submittedEventIds = List.of();
        private List<String> originalBusinessIdentities = List.of();
        private Long productionEventId;
        private List<Long> productionEventIds = List.of();
        private List<SignatureDetail> productionSubmitterSignatures = List.of();
        private Long qaProcessId;
        private String qaProcessCode;
        private String qaProcessName;
        private Integer qaProcessSort;
        private String qaItemCode;
        private String inspectionRuleKey;
        private String inspectionType;
        private LocalDate businessDate;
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
        private List<SignatureDetail> submitterSignatures = List.of();
        private List<SignatureDetail> reviewerSignatures = List.of();
        private List<PqcSubmissionItemDetail> submittedItems = List.of();
        private List<PqcSubmissionItemDetail> processInspectionItems = List.of();

        public LocalDate getInspectionDate() {
            if (submitterSignatures.isEmpty()) return null;
            // 首次提交后按修订顺序追加有效重提。只取同一次签名的两个时间，生产归属日保持独立。
            var signature = submitterSignatures.get(submitterSignatures.size() - 1);
            var completedAt = SignatureBusinessTime.completedAt(signature.getBusinessOccurredAt(), signature.getSignedAt());
            return completedAt == null ? null : completedAt.toLocalDate();
        }
    }

    @Data
    @Accessors(chain = true)
    public static class SignatureDetail {
        private Long signatureId;
        private String signerName;
        private LocalDateTime signedAt;
        private LocalDateTime businessOccurredAt;
        private String role;
        private String signerNameStatus;
        private cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO verification;

        public LocalDateTime getCompletedAt() {
            return SignatureBusinessTime.completedAt(businessOccurredAt, signedAt);
        }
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
        private LocalDateTime businessOccurredAt;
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
