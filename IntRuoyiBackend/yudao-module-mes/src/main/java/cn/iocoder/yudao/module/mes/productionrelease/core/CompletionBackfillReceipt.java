package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchExecutionPickListSource;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Immutable success receipt issued by flow 4 after the completion transaction commits.
 * It deliberately has no batch-execution status or retry fields; flow 6 owns provision state.
 */
@Data
@Accessors(chain = true)
public class CompletionBackfillReceipt {

    public static final String CANONICAL_NAME = "CompletionBackfillReceipt";
    public static final String STATUS_BACKFILL_SUCCEEDED = "BACKFILL_SUCCEEDED";

    private String receiptId;
    private Long tenantId;
    private Long activeOrderId;
    private Long workOrderId;
    private String batchCode;
    private Long routeId;
    private Long routeVersionId;
    private String pickListBindingId;
    private Long pickListId;
    private List<MesBatchExecutionPickListSource> pickListSources;
    /** Set only by the authoritative port after comparing the frozen receipt and trace. */
    @JsonIgnore
    private boolean verifiedMissingPickList;
    private String sourceSnapshotHash;
    private Integer bindingVersion;
    private Integer completionVersion;
    private String completionTransactionId;
    private String completionEventId;
    private Long batchRecordId;
    private Long processInspectionId;
    private List<Long> batchRecordSourceIds;
    private List<Long> processInspectionSourceIds;
    // In-memory proof from the verified owner, never a flag supplied by a finalization request.
    @JsonIgnore
    @lombok.Getter(lombok.AccessLevel.PACKAGE)
    @lombok.Setter(lombok.AccessLevel.PACKAGE)
    private MesReleaseCompletionSources verifiedSources;
    private Boolean hasActualLoss;
    private String lossDecision;
    private String lossReportStatus;
    private Long lossRecordId;
    private String lossQuantity;
    private List<String> sourceEventIds;
    private String receiptHash;
    private String idempotencyKey;
    private String auditEventId;
    private String status;
    private LocalDateTime issuedAt;

    private boolean hasConsistentPickListSources() {
        if (pickListSources == null) return false;
        if (verifiedMissingPickList) {
            return pickListSources.isEmpty() && pickListBindingId == null && pickListId == null && bindingVersion == null;
        }
        return !pickListSources.isEmpty() && pickListSources.stream().allMatch(source -> source != null
                && source.getPickListBindingId() != null && source.getPickListId() != null
                && source.getBindingVersion() != null && source.getBindingVersion() > 0
                && source.getSourceSnapshotHash() != null && !source.getSourceSnapshotHash().isBlank());
    }

    boolean incompleteProgress() {
        return verifiedSources != null && verifiedSources.incompleteProgress();
    }

    boolean missingBackfillFacts() {
        return verifiedSources != null && verifiedSources.missingBackfillFacts();
    }

    private boolean hasConsistentSources() {
        if (batchRecordSourceIds == null || processInspectionSourceIds == null) return false;
        if (verifiedSources == null) {
            if (batchRecordSourceIds.isEmpty() || processInspectionSourceIds.isEmpty()) return false;
        } else if (!batchRecordSourceIds.equals(verifiedSources.production())
                || !processInspectionSourceIds.equals(verifiedSources.inspection())) {
            return false;
        }
        if (verifiedSources != null && verifiedSources.pendingLoss()) {
            return "PENDING".equals(lossDecision) && "PENDING".equals(lossReportStatus)
                    && hasActualLoss == null && lossQuantity == null && lossRecordId == null;
        }
        return hasActualLoss != null && !"PENDING".equals(lossDecision) && !"PENDING".equals(lossReportStatus);
    }

    public boolean isSuccessfulFor(Long expectedActiveOrderId, String expectedSourceSnapshotHash) {
        return receiptId != null && !receiptId.isBlank()
                && tenantId != null
                && activeOrderId != null
                && activeOrderId.equals(expectedActiveOrderId)
                && workOrderId != null
                && hasConsistentPickListSources()
                && sourceSnapshotHash != null && !sourceSnapshotHash.isBlank()
                && sourceSnapshotHash.equals(expectedSourceSnapshotHash)
                && completionVersion != null && completionVersion > 0
                && completionTransactionId != null && !completionTransactionId.isBlank()
                && completionEventId != null && !completionEventId.isBlank()
                && batchRecordId != null
                && processInspectionId != null
                && hasConsistentSources()
                && lossDecision != null && !lossDecision.isBlank()
                && lossReportStatus != null && !lossReportStatus.isBlank()
                && receiptHash != null && !receiptHash.isBlank()
                && idempotencyKey != null && !idempotencyKey.isBlank()
                && auditEventId != null && !auditEventId.isBlank()
                && STATUS_BACKFILL_SUCCEEDED.equals(status)
                && issuedAt != null;
    }
}
