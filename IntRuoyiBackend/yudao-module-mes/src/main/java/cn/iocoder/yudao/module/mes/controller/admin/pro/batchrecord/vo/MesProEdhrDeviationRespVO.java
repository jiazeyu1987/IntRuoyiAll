package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo;

import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
public class MesProEdhrDeviationRespVO {

    // Current read eligibility; lifecycle is revalidated by the transfer write transaction.
    private Boolean canTransferToNcr;
    private String transferToNcrBlockedReason;
    private Long id;
    private Integer version;
    private Long receiverId;
    private String deviationCode;
    private Long activeOrderId;
    private Long batchExecutionId;
    private String batchExecutionCode;
    private String batchCode;
    private String workOrderCode;
    private String level;
    private String status;
    private String description;
    private String discoveryDepartmentName;
    private String discovererName;
    private LocalDateTime discoveredAt;
    private String discoveryLocation;
    private String productName;
    private String productSpecification;
    private String equipmentOrSystem;
    private LocalDateTime reportedAt;
    private String receiverName;
    private String categoryCodesJson;
    private String emergencyAction;
    private String levelBasis;
    private String closeReason;
    private LocalDateTime closedAt;
    private Long closedBy;
    private Integer closedContentVersion;
    private String closedContentHash;
    private String closedSignatureIdsJson;
    private Long nonconformanceReviewId;
    private String nonconformanceReviewCode;
    private String nonconformanceReviewStatus;
    private String nonconformanceDisposition;
    private LocalDateTime nonconformanceClosedAt;
    private LocalDateTime initiatedAt;
    private Long initiatorSignatureId;
    private LocalDateTime initiatorSignedAt;
    private LocalDateTime initiatorCompletedAt;
    private String initiatorContentHash;
}
