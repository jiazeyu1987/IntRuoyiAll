package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 生产组长活跃订单列表读模型。
 */
@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderRow {

    /** 当前记录数据不可用于业务操作；保留身份和诊断供处理。 */
    private Boolean readBlocked;
    private String readBlockReason;


    private Long id;
    private Long leaderUserId;
    private Long workOrderId;
    private String workOrderCode;
    private Boolean temporaryFrozen;
    private Long productId;
    private String productName;
    private String productCode;
    private String batchCode;
    private BigDecimal quantity;
    private Long routeId;
    private String routeName;
    private Long routeVersionId;
    private String routeVersionNo;
    private BigDecimal erpFixedQuantitySnapshot;
    private List<ProcessRemainingQuantity> processRemainingQuantities = List.of();
    private BigDecimal reportedProductionProgressPercent;
    private BigDecimal productionProgressPercent;
    private BigDecimal inspectionProgressPercent;
    private Boolean formalProductionReviewComplete;
    private String releaseApplyBlockReason;
    private String activeStatus;
    private String businessStatus;
    /** Only formally bound, pending NCR reviews for this active order. */
    private List<PendingNonconformanceReview> pendingNonconformanceReviews = List.of();
    private LocalDateTime joinedAt;
    private LocalDateTime removedAt;
    private Integer version;
    private Boolean abnormal;
    private String abnormalReason;
    private LocalDateTime abnormalReportedAt;
    private Long releaseApplicationId;
    private Long pqcReleaseWorkTaskId;
    private String releaseApplicationStatus;
    private Boolean completionWithdrawable;
    private Boolean releaseCorrectionReceivable;
    private String releaseSourceSnapshotHash;
    private Integer releaseApplicationVersion;
    private Boolean quantityConflict;
    private Boolean hasQuantityConflict;
    /** 当前正式分配的生产记录存在参数异常，仅提示。 */
    private Boolean hasParameterAbnormal;
    private Integer quantityConflictProcessCount;
    private BigDecimal overageQuantity;
    private Boolean simulated;
    private String simulationStage;
    private String simulationRunId;
    private Long stage1GeneratedActiveOrderId;
    private String stage1GeneratedWorkOrderCode;

    @Data
    @Accessors(chain = true)
    public static class PendingNonconformanceReview {
        private String reviewId;
        private String reviewCode;
        private String qaReviewerUserId;
        private String qaReviewerName;
    }

    @Data
    @Accessors(chain = true)
    public static class ProcessRemainingQuantity {

        private Long routeProcessId;
        private Long processId;
        private BigDecimal plannedQuantity;
        private BigDecimal upperQuantity;
        private BigDecimal allocatedQuantity;
        private BigDecimal remainingQuantity;
        private Boolean quantityConflict;
        private BigDecimal overageQuantity;
    }
}
