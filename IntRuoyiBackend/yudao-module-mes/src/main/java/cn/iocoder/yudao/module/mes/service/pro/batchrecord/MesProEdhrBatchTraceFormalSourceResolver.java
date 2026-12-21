package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Validates the server-side source bundle used by Tx-C.  This class deliberately
 * accepts only persisted receipt objects and persisted audit evidence; it has no
 * client payload or work-order lookup fallback.
 */
public final class MesProEdhrBatchTraceFormalSourceResolver {

    public static final String ACTIVE_ORDER_COMPLETION = "ACTIVE_ORDER_COMPLETION";
    private static final Set<String> ACTIVE_ORDER_ENTRY_TYPES = Set.of(
            ACTIVE_ORDER_COMPLETION, "ACTIVE_ORDER_SCHEDULED", "ACTIVE_ORDER_PQC", "MANUAL_CONTROLLED_RETRY");

    private MesProEdhrBatchTraceFormalSourceResolver() {
    }

    public static boolean isActiveOrderEntryType(String entryType) {
        return entryType != null && ACTIVE_ORDER_ENTRY_TYPES.contains(entryType);
    }

    record ActiveSources(Long receiptId, String receiptHash, String sourceBundleHash,
                         List<MesBatchExecutionPickListSource> pickListSources, List<MesOrderException> exceptions,
                         MesCompletionSourceGaps gaps) {
        boolean matches(MesProEdhrBatchTraceCaptureCommand command) {
            return Objects.equals(receiptId, command.getCompletionBackfillReceiptId())
                    && Objects.equals(receiptHash, command.getCompletionBackfillReceiptHash())
                    && Objects.equals(sourceBundleHash, command.getSourceBundleHash())
                    && pickListSources.equals(command.getPickListSources());
        }

        boolean missingPickList() {
            return exceptions.stream().anyMatch(row -> MesOrderException.PICK_LIST_MISSING.equals(row.code()));
        }
    }

    static ActiveSources resolveActive(Long tenantId, MesFlow6CompletionBackfillReceipt receipt,
                                       JSONObject metadata, JSONArray persistedEvidence,
                                       List<MesBatchExecutionPickListSource> sources) {
        if (receipt == null) {
            throw blocked("FORMAL_SOURCE_RECEIPT_REQUIRED", "Flow 4 completion receipt is missing");
        }
        if (tenantId == null || receipt.getReceiptId() == null || !Objects.equals(tenantId, receipt.getTenantId())
                || !MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED.equals(receipt.getStatus())) {
            throw blocked("FORMAL_SOURCE_RECEIPT_REQUIRED", "Flow 4 completion receipt is not tenant-visible and successful");
        }
        require(metadata, "sourceCredentialId");
        require(metadata, "completionBackfillReceiptHash");
        if (!isActiveOrderEntryType(metadata.getString("entryType"))
                || !Objects.equals(receipt.getReceiptId(), metadata.getLong("completionBackfillReceiptId"))
                || !Objects.equals(String.valueOf(receipt.getReceiptId()), metadata.getString("sourceCredentialId"))
                || !Objects.equals(receipt.getReceiptHash(), metadata.getString("completionBackfillReceiptHash"))) {
            throw blocked("SOURCE_SNAPSHOT_HASH_MISMATCH", "Flow 4 receipt witness does not match Flow 6 context");
        }
        if (!Objects.equals(receipt.getSourceSnapshotHash(), metadata.getString("sourceSnapshotHash"))
                || !Objects.equals(receipt.getWorkOrderId(), metadata.getLong("workOrderId"))
                || !Objects.equals(receipt.getActiveOrderId(), metadata.getLong("activeOrderId"))) {
            throw blocked("SOURCE_SNAPSHOT_HASH_MISMATCH", "Flow 4 receipt identity or snapshot changed");
        }
        var gaps = MesCompletionSourceGaps.fromReceipt(receipt);
        if (gaps == null || !Objects.equals(receipt.getHasActualLoss(), metadata.get("hasActualLoss"))) {
            throw blocked("SOURCE_SNAPSHOT_HASH_MISMATCH", "loss decision changed after Flow 4 completion");
        }
        requireEvidence(persistedEvidence);
        List<MesOrderException> exceptions = MesOrderException.fromSnapshot(receipt.getFormalSourceSnapshotJson());
        if (!exceptions.equals(MesOrderException.fromSnapshot(metadata.toJSONString()))
                || !matchesFrozenSources(receipt, sources, exceptions)) {
            throw blocked("SOURCE_SNAPSHOT_HASH_MISMATCH", "Flow 6 exceptions or pick lists differ from the receipt");
        }
        if (sources.isEmpty() && (!ACTIVE_ORDER_COMPLETION.equals(metadata.getString("entryType"))
                || !"CompletionBackfillReceipt".equals(metadata.getString("sourceCredentialType"))
                || !(metadata.get("pickListSources") instanceof JSONArray rows) || !rows.isEmpty()
                || !Integer.valueOf(0).equals(metadata.get("activeOrderPickListBindingCount"))
                || metadata.get("pickListBindingId") != null || metadata.get("pickListId") != null
                || metadata.get("bindingVersion") != null || metadata.get("batchPickListRelationId") != null
                || metadata.get("pickListHeaderSnapshotHash") != null || metadata.get("pickListLineSnapshotHash") != null)) {
            throw blocked("FLOW1_BINDING_REQUIRED", "Missing pick-list exception conflicts with provision metadata");
        }
        boolean hasActiveEvidence = false;
        for (Object raw : persistedEvidence) {
            JSONObject item = (JSONObject) raw;
            String type = item.getString("sourceType");
            if (sources.isEmpty() && (MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE.equals(type)
                    || MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE_LINE.equals(type))) {
                throw blocked("SOURCE_SNAPSHOT_HASH_MISMATCH", "Unexpected material evidence without a pick list");
            }
            if (gaps.excludes(type)) {
                throw blocked("SOURCE_SNAPSHOT_HASH_MISMATCH", "Unexpected evidence for absent completion source");
            }
            if (MesProEdhrBatchTraceLinkType.ACTIVE_ORDER.equals(type)) {
                if (!exceptions.equals(MesOrderException.fromSnapshot(item.getString("snapshotJson")))
                        || !gaps.equals(MesCompletionSourceGaps.fromEvidence(item.getString("snapshotJson")))) {
                    throw blocked("SOURCE_SNAPSHOT_HASH_MISMATCH", "Active-order evidence differs from the receipt");
                }
                hasActiveEvidence = true;
            }
        }
        if ((sources.isEmpty() || !gaps.equals(MesCompletionSourceGaps.NONE)) && !hasActiveEvidence) {
            throw blocked("FORMAL_SOURCE_EVIDENCE_REQUIRED", "Missing active-order exception evidence");
        }
        return new ActiveSources(receipt.getReceiptId(), receipt.getReceiptHash(), metadata.getString("sourceBundleHash"),
                List.copyOf(sources), exceptions, gaps);
    }

    // The owning port validates the receipt hash and decodes the immutable binding set.
    static boolean matchesFrozenSources(MesFlow6CompletionBackfillReceipt receipt,
                                        List<MesBatchExecutionPickListSource> sources, List<MesOrderException> exceptions) {
        List<MesBatchExecutionPickListSource> frozen = receipt.getPickListSources();
        if (frozen == null || sources == null || frozen.size() != sources.size()
                || !new HashSet<>(frozen).equals(new HashSet<>(sources))) {
            return false;
        }
        boolean missing = exceptions.stream().anyMatch(row -> MesOrderException.PICK_LIST_MISSING.equals(row.code()));
        if (!missing) {
            return !sources.isEmpty();
        }
        var snapshot = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(
                receipt.getFormalSourceSnapshotJson());
        return sources.isEmpty() && snapshot.path("pickListBindings").isArray()
                && snapshot.path("pickListBindings").isEmpty() && snapshot.path("pickListBindingItems").isObject()
                && snapshot.path("pickListBindingItems").isEmpty() && receipt.getPickListBindingId() == null
                && receipt.getPickListId() == null && receipt.getBatchPickListRelationId() == null
                && receipt.getBindingVersion() == null && receipt.getPickListHeaderSnapshotHash() == null
                && receipt.getPickListLineSnapshotHash() == null;
    }

    private static void requireEvidence(JSONArray evidence) {
        if (evidence == null || evidence.isEmpty()) {
            throw blocked("FORMAL_SOURCE_EVIDENCE_REQUIRED",
                    "Flow 6 persisted sourceEvidence is missing; client evidence is not accepted");
        }
        for (Object raw : evidence) {
            if (!(raw instanceof JSONObject item)) {
                throw blocked("FORMAL_SOURCE_EVIDENCE_REQUIRED", "persisted sourceEvidence item is not an object");
            }
            require(item, "sourceType");
            require(item, "sourceObjectType");
            require(item, "sourceObjectId");
            require(item, "snapshotJson");
            require(item, "sourceSnapshotHash");
            require(item, "sourceIdentityKey");
            require(item, "relationStatus");
        }
    }

    private static void require(JSONObject object, String key) {
        if (object == null || object.get(key) == null || object.getString(key).isBlank()) {
            throw blocked("FORMAL_SOURCE_EVIDENCE_REQUIRED", "formal source field is missing: " + key);
        }
    }

    private static MesProEdhrBatchTraceFormalSourceBlocked blocked(String code, String message) {
        return new MesProEdhrBatchTraceFormalSourceBlocked(code, message);
    }

    public static final class MesProEdhrBatchTraceFormalSourceBlocked extends RuntimeException {
        private final String reasonCode;

        public MesProEdhrBatchTraceFormalSourceBlocked(String reasonCode, String message) {
            super(message);
            this.reasonCode = reasonCode;
        }

        public String getReasonCode() {
            return reasonCode;
        }
    }
}
