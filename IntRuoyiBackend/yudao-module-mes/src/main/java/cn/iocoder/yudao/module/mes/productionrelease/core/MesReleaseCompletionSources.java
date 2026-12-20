package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPendingLossFacts;
import com.fasterxml.jackson.databind.JsonNode;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact;

import java.util.LinkedHashSet;
import java.util.List;

/** Only the frozen owner receipt can explain an empty list. A backfill row is not a production or inspection event. */
public record MesReleaseCompletionSources(List<Long> production, List<Long> inspection,
                                          boolean productionEmpty, boolean incompleteProgress, boolean pendingLoss) {
    public static MesReleaseCompletionSources read(MesFlow6CompletionBackfillReceipt receipt) {
        String snapshot = receipt.getFormalSourceSnapshotJson();
        boolean productionIncomplete = MesOrderException.confirmedIncomplete(snapshot, MesOrderException.PRODUCTION_INCOMPLETE);
        boolean inspectionIncomplete = MesOrderException.confirmedIncomplete(snapshot, MesOrderException.PQC_INCOMPLETE);
        var production = ids(receipt.getBatchRecordSourceIdsJson(), productionIncomplete);
        var inspection = ids(receipt.getProcessInspectionSourceIdsJson(), inspectionIncomplete);
        var seed = parseExact(snapshot);
        boolean productionEmpty = productionEmpty(seed, production.isEmpty());
        if (productionEmpty && !productionIncomplete) throw new IllegalArgumentException("缺少生产报工且未确认生产进度不足");
        boolean pending = MesPendingLossFacts.isPending(receipt.getLossReportStatus(), receipt.getHasActualLoss(),
                receipt.getLossQuantity(), receipt.getLossRecordId(), receipt.getZeroLossConfirmationSnapshot(),
                receipt.getLossConditionFactsJson(), snapshot);
        if (pending != MesPendingLossFacts.PENDING.equals(receipt.getLossReportStatus())
                || pending != (receipt.getHasActualLoss() == null)
                || (!pending && (seed.path("pendingLossSources").size() > 0 || MesOrderException.fromSnapshot(snapshot).stream()
                        .anyMatch(issue -> MesPendingLossFacts.NOT_FORMED.equals(issue.code()))))) {
            throw new IllegalArgumentException("完工回执的损耗结论与冻结来源不符");
        }
        return new MesReleaseCompletionSources(production, inspection, productionEmpty,
                productionIncomplete || inspectionIncomplete, pending);
    }

    // Batch source IDs can be only pick bindings/items. They cannot prove a production submission.
    public static boolean productionEmpty(JsonNode snapshot, boolean idsEmpty) {
        var events = snapshot.path("productionFacts").path("events");
        if (idsEmpty && events.isArray() && !events.isEmpty()) {
            throw new IllegalArgumentException("生产来源编号与冻结报工不一致");
        }
        return idsEmpty || (events.isArray() && events.isEmpty());
    }

    private static List<Long> ids(String json, boolean confirmedIncomplete) {
        var values = parseExact(json);
        if (!values.isArray() || (values.isEmpty() && !confirmedIncomplete)) {
            throw new IllegalArgumentException("完工来源必须是非空数组，除非已确认对应进度不足");
        }
        var ids = new LinkedHashSet<Long>();
        for (var value : values) {
            if (!(value.isIntegralNumber() || value.isTextual()) || !value.asText().matches("[1-9][0-9]*")
                    || !ids.add(Long.valueOf(value.asText()))) {
                throw new IllegalArgumentException("完工来源编号无效或重复");
            }
        }
        return List.copyOf(ids);
    }

    boolean missingBackfillFacts() {
        return productionEmpty || inspection.isEmpty() || pendingLoss;
    }
}
