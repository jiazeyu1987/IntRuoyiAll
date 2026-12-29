package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
public class ProcessPoolTimelineEventReadDO {

    private Long id;
    /** 报工管理在分页前统计的匹配总数，不作为单条报工字段返回。 */
    private Long workbenchTotal;
    private String eventType;
    private Long processPoolId;
    private LocalDateTime submittedAt;
    private LocalDateTime initialSubmittedAt;
    private Long loginUserId;
    private String loginUserName;
    private Long actualEmployeeUserId;
    private String actualEmployeeUserName;
    private Long signatureEmployeeUserId;
    private String signatureEmployeeUserName;
    private Long electronicSignatureId;
    private Long deviceId;
    private String deviceCode;
    private String deviceName;
    private Long workstationId;
    private String workstationCode;
    private String workstationName;
    private Long routeId;
    private String routeCode;
    private Long routeProcessId;
    private Long processId;
    private String processCode;
    private String processName;
    private Long qaProcessId;
    private String qaProcessCode;
    private String qaProcessName;
    private String qaRegulationOwnerModule;
    private String templateType;
    private String templateTypeName;
    private Long workOrderId;
    private String workOrderCode;
    private String workOrderName;
    private Boolean nonconformanceReviewPending;
    private Boolean temporaryFrozen;
    private Long productId;
    private String productCode;
    private String productName;
    private Long activeOrderId;
    private Long batchExecutionId;
    private Boolean released;
    private Boolean productionReportLocked;
    private Long pqcTaskId;
    private String inspectionType;
    private LocalDate pqcBusinessDate;
    private String pqcShiftCode;
    private Integer roundNo;
    private String pqcSubmissionGroupId;
    private java.util.List<Long> groupedEventIds;
    private java.util.List<String> groupedOriginalPayloadJsons;
    private Long sourceFeedbackId;
    private Long sourceRecordbookEntryId;
    private Long sourceRecordbookEventId;
    private java.util.List<cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO>
            feedbackMaterials;
    private String reportManagementStatus;
    private BigDecimal reportOutputQuantity;
    private BigDecimal workOrderQuantity;
    private BigDecimal processReportedQuantity;
    private BigDecimal reportAllocatedQuantity;
    private BigDecimal reportUnallocatedQuantity;
    private String reportReleaseStatus;
    private String submittedSummary;
    private String originalPayloadJson;
    private Long displayedRevisionId;
    private Long displayedReviewId;
    private Integer displayedReviewRound;
    private Integer displayedAllocationVersion;
    // Formal latest decision; the page may separately project a signed correction as pending.
    private String displayedReviewStatus;
    private java.util.List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionReviewExpectedContext> expectedReviews;
    private String pqcResult;
    private String pqcSummary;
    private String processInspectionAggregationStatus;
    private Long processInspectionReviewId;
    private LocalDateTime processInspectionAggregatedAt;
    private String fifoAllocationStatus;
    private String fifoAllocationSummary;
    private String auditCopyStatus;
    private String auditCopySummary;
    private String submissionReviewStatus;
    private String submissionReviewRemark;
    private Long submissionReviewLeaderUserId;
    private String submissionReviewLeaderUserName;
    private LocalDateTime submissionReviewedAt;
    private String modificationHistorySummary;

}
