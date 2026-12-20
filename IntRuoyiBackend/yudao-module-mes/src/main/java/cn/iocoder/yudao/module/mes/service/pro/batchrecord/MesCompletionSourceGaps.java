package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPendingLossFacts;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;
import java.util.List;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceLinkType.*;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact;

/** Empty inputs are not completed work. Only the frozen owner receipt may authorize a gap. */
record MesCompletionSourceGaps(boolean productionEmpty, boolean inspectionEmpty, boolean pendingLoss) {
    static final MesCompletionSourceGaps NONE = new MesCompletionSourceGaps(false, false, false);
    static final List<String> PRODUCTION = List.of(PRODUCTION_SUBMIT, PRODUCTION_SIGNATURE, PRODUCTION_LEADER_REVIEW);
    static final List<String> INSPECTION = List.of(PQC_TASK, PQC_SUBMISSION, PQC_SIGNATURE,
            PQC_LEADER_CONFIRMATION, PQC_AGGREGATE_DETAIL);

    static MesCompletionSourceGaps fromReceipt(MesFlow6CompletionBackfillReceipt receipt) {
        boolean pending = MesPendingLossFacts.isPending(receipt.getLossReportStatus(), receipt.getHasActualLoss(),
                receipt.getLossQuantity(), receipt.getLossRecordId(), receipt.getZeroLossConfirmationSnapshot(),
                receipt.getLossConditionFactsJson(), receipt.getFormalSourceSnapshotJson());
        if (pending != (receipt.getHasActualLoss() == null) || pending != "PENDING".equals(receipt.getLossReportStatus())
                || receipt.getBatchRecordSourceIdsJson() == null || receipt.getProcessInspectionSourceIdsJson() == null) {
            return null;
        }
        return inspect(parseExact(receipt.getBatchRecordSourceIdsJson()), parseExact(receipt.getProcessInspectionSourceIdsJson()),
                receipt.getFormalSourceSnapshotJson(), pending);
    }

    // null denotes an invalid contract, never a receipt with no gaps.
    static MesCompletionSourceGaps inspect(JsonNode production, JsonNode inspection, String snapshot, boolean pending) {
        if (!validIds(production) || !validIds(inspection) || snapshot == null || snapshot.isBlank()) return null;
        // Batch IDs may also include pick-list bindings. Those do not prove a production submission.
        var events = parseExact(snapshot).path("productionFacts").path("events");
        if (production.isEmpty() && events.isArray() && !events.isEmpty()) return null;
        boolean noProduction = production.isEmpty() || events.isArray() && events.isEmpty();
        return checked(noProduction, inspection.isEmpty(), pending, snapshot);
    }

    private static boolean validIds(JsonNode ids) {
        if (ids == null || !ids.isArray()) return false;
        for (var id : ids) {
            if (!(id.isIntegralNumber() || id.isTextual()) || !id.asText().matches("[1-9][0-9]*")) return false;
        }
        return true;
    }

    private static MesCompletionSourceGaps checked(boolean production, boolean inspection, boolean pending, String json) {
        if (production && !MesOrderException.confirmedIncomplete(json, MesOrderException.PRODUCTION_INCOMPLETE)
                || inspection && !MesOrderException.confirmedIncomplete(json, MesOrderException.PQC_INCOMPLETE)
                || pending != MesOrderException.fromSnapshot(json).stream()
                        .anyMatch(issue -> "LOSS_SOURCE_NOT_FORMED".equals(issue.code()))) return null;
        return new MesCompletionSourceGaps(production, inspection, pending);
    }

    // These fields are part of the content-hashed ACTIVE_ORDER link and therefore of the source bundle.
    void writeEvidence(Map<String, Object> snapshot) {
        if (productionEmpty || inspectionEmpty) snapshot.put("confirmIncompleteProgress", true);
        if (productionEmpty) snapshot.put("productionSourcesEmpty", true);
        if (inspectionEmpty) snapshot.put("inspectionSourcesEmpty", true);
        if (pendingLoss) snapshot.put("lossReportStatus", "PENDING");
    }

    static MesCompletionSourceGaps fromEvidence(String json) {
        var node = parseExact(json);
        return checked(node.path("productionSourcesEmpty").booleanValue(), node.path("inspectionSourcesEmpty").booleanValue(),
                "PENDING".equals(node.path("lossReportStatus").textValue()), json);
    }

    boolean excludes(String type) {
        return productionEmpty && PRODUCTION.contains(type) || inspectionEmpty && INSPECTION.contains(type)
                || pendingLoss && (LOSS_FACT.equals(type) || LOSS_REPORT_RECEIPT.equals(type) || NO_LOSS_CONFIRMED.equals(type));
    }
}
