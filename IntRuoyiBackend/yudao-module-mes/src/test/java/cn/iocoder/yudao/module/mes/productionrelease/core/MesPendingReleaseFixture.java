package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;

/** One frozen process without any production submission or completed inspection. */
public final class MesPendingReleaseFixture {
    private MesPendingReleaseFixture() { }

    public static final String SNAPSHOT = """
            {"confirmIncompleteProgress":true,"productionFacts":{"events":[],"reviews":[]},
             "snapshots":[{"routeProcessId":301,"processId":401}],
             "pendingLossSources":[{"blockerType":"LOSS_SOURCE_NOT_FORMED","objectType":"ROUTE_PROCESS",
               "objectId":"301","routeProcessId":301,"processId":401}],
             "orderExceptions":[{"code":"PRODUCTION_INCOMPLETE","message":"无正式报工"},
               {"code":"PQC_INCOMPLETE","message":"必检未完成"},
               {"code":"LOSS_SOURCE_NOT_FORMED","message":"损耗待核实（ROUTE_PROCESS #301）"}]}
            """;

    public static MesFlow6CompletionBackfillReceipt pending(MesFlow6CompletionBackfillReceipt receipt) {
        return receipt.setFormalSourceSnapshotJson(SNAPSHOT).setLossConditionFactsJson("[]")
                .setBatchRecordSourceIdsJson("[]").setProcessInspectionSourceIdsJson("[]")
                .setLossReportStatus("PENDING").setHasActualLoss(null).setLossQuantity(null)
                .setLossRecordId(null).setZeroLossConfirmationSnapshot(null);
    }
}
