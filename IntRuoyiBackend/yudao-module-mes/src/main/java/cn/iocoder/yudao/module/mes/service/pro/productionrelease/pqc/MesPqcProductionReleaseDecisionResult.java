package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

@Data
@Accessors(chain = true)
public class MesPqcProductionReleaseDecisionResult {

    private Long applicationId;
    private Long pqcReleaseWorkTaskId;
    private String decision;
    private String status;
    private String rejectReason;
    private List<MesOrderException> orderExceptions;
    private Long batchExecutionId;
    private Long signatureId;
    private List<Long> batchRecordEvidenceIds;
    private List<Long> processInspectionEvidenceIds;
    private List<Long> processInspectionFormCenterInstanceIds;
    private List<Long> lossReportEvidenceIds;
    private List<Long> lossReportFormCenterInstanceIds;
    private List<Long> lossReportFieldAuditIds;
    private List<String> lossReportFieldAuditHeadHashes;
    private String lossReportStatus;
    private Boolean hasActualLoss;
    private BigDecimal lossQuantity;
    private String lossSourceSnapshotHash;
    private String sourceSnapshotHash;
    private String reportSnapshotHash;
    private Integer version;
    private Long decidedBy;
    private LocalDateTime decidedAt;
    private String decisionIdempotencyKey;
    private String decisionPayloadHash;
}
