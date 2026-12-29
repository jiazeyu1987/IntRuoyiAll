package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
public class MesProBatchRecordExecutionFieldAuditSignatureProjection {

    private Long id;

    private Long executionId;

    private String actionType;

    private Long actorId;

    private String actorName;

    private String signatureMode;

    private Boolean passwordVerified;

    private LocalDateTime signedAt;

    private LocalDateTime businessOccurredAt;

    private LocalDateTime selectedSignedAt;

    private LocalDateTime signatureDisplayAt;

    private String signatureTimeMode;

    private String selectedTimeZone;

    private String selectedTimeReason;

    private String selectedTimePolicyVersion;

    private String selectedTimeAuditHash;

    private String reasonCategory;

    private String reasonText;

    private Long auditBatchId;

    private String signatureChallengeHash;

    private Long fieldAuditRevision;

    private String fieldAuditHeadHash;

    private String cellValuesHash;

    static MesProBatchRecordExecutionFieldAuditSignatureProjection fromEvidence(
            MesProBatchRecordExecutionSignatureDO signature) {
        return new MesProBatchRecordExecutionFieldAuditSignatureProjection()
                .setId(signature.getId()).setExecutionId(signature.getExecutionId())
                .setActionType(signature.getActionType()).setActorId(signature.getActorId())
                .setActorName(signature.getActorName()).setSignatureMode(signature.getSignatureMode())
                .setPasswordVerified(signature.getPasswordVerified()).setSignedAt(signature.getSignedAt())
                .setBusinessOccurredAt(signature.getBusinessOccurredAt())
                .setSelectedSignedAt(signature.getSelectedSignedAt()).setSignatureDisplayAt(signature.getSignatureDisplayAt())
                .setSignatureTimeMode(signature.getSignatureTimeMode()).setSelectedTimeZone(signature.getSelectedTimeZone())
                .setSelectedTimeReason(signature.getSelectedTimeReason())
                .setSelectedTimePolicyVersion(signature.getSelectedTimePolicyVersion())
                .setSelectedTimeAuditHash(signature.getSelectedTimeAuditHash())
                .setReasonCategory(signature.getReasonCategory()).setReasonText(signature.getReason())
                .setAuditBatchId(signature.getAuditBatchId()).setSignatureChallengeHash(signature.getSignatureChallengeHash())
                .setFieldAuditRevision(signature.getFieldAuditRevision()).setFieldAuditHeadHash(signature.getFieldAuditHeadHash())
                .setCellValuesHash(signature.getCellValuesHash());
    }
}
