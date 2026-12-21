package cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Accessors(chain = true)
public class MesPqcProductionReleaseDecisionRespVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long applicationId;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long pqcReleaseWorkTaskId;

    private String decision;
    private String status;
    private String rejectReason;
    private List<MesOrderException> orderExceptions;
    // Read-only identity from the persisted formal decision; historical absence is preserved.
    private String decisionIdempotencyKey;
    private String decisionPayloadHash;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long batchExecutionId;
    private Long signatureId;

    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> batchRecordEvidenceIds;

    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> processInspectionEvidenceIds;

    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> processInspectionFormCenterInstanceIds;

    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> lossReportEvidenceIds;
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> lossReportFormCenterInstanceIds;
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> lossReportFieldAuditIds;
    private List<String> lossReportFieldAuditHeadHashes;

    private String sourceSnapshotHash;
    private String reportSnapshotHash;
    private Integer version;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long decidedBy;

    private LocalDateTime decidedAt;
}
