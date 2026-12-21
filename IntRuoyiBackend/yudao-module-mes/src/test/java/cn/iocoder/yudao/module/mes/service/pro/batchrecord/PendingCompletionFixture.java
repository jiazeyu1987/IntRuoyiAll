package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer;

final class PendingCompletionFixture {
    private PendingCompletionFixture() { }

    static final String SNAPSHOT = """
            {"confirmIncompleteProgress":true,"pickListBindings":[],"pickListBindingItems":{},
             "snapshots":[{"routeProcessId":101,"processId":201}],
             "pendingLossSources":[{"blockerType":"LOSS_SOURCE_NOT_FORMED","objectType":"ROUTE_PROCESS",
                 "objectId":"101","routeProcessId":101,"processId":201}],
             "orderExceptions":[{"code":"LOSS_SOURCE_NOT_FORMED","message":"损耗待核实（ROUTE_PROCESS #101）"},
                 {"code":"PRODUCTION_INCOMPLETE","message":"报工未完成"},
                 {"code":"PQC_INCOMPLETE","message":"检验未完成"},
                 {"code":"PICK_LIST_MISSING","message":"未领料"}]}
            """;

    static MesFlow6CompletionBackfillReceipt receipt() {
        var hash = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(SNAPSHOT, "[]");
        return new MesFlow6CompletionBackfillReceipt().setReceiptId(5001L).setTenantId(1L)
                .setActiveOrderId(8101L).setWorkOrderId(3001L).setBatchCode("LOT-1").setRouteId(10L).setRouteVersionId(11L)
                .setStatus("BACKFILL_SUCCEEDED").setCompletionVersion(1).setRequestIdempotencyKey("current-completion")
                .setBatchRecordId(6001L).setProcessInspectionId(6002L).setBatchRecordStatus("SUCCESS")
                .setProcessInspectionStatus("SUCCESS").setPickListSources(java.util.List.of())
                .setBatchRecordSourceIdsJson("[]").setProcessInspectionSourceIdsJson("[]")
                .setFormalSourceSnapshotJson(SNAPSHOT).setLossConditionFactsJson("[]").setLossReportStatus("PENDING")
                .setSourceSnapshotHash(hash).setReceiptHash("b".repeat(64));
    }
}
