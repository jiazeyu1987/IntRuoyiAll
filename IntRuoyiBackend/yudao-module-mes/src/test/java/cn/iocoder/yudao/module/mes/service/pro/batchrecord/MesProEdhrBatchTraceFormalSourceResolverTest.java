package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MesProEdhrBatchTraceFormalSourceResolverTest {

    @Test
    void activeReceiptWitnessMustMatchPersistedFlow6Context() {
        JSONObject metadata = metadata("ACTIVE_ORDER_COMPLETION", "900", "receipt-hash", "snapshot-a");
        MesFlow6CompletionBackfillReceipt receipt = new MesFlow6CompletionBackfillReceipt()
                .setBatchRecordSourceIdsJson("[11]").setProcessInspectionSourceIdsJson("[12]").setHasActualLoss(false).setFormalSourceSnapshotJson("{}")
                .setReceiptId(900L).setTenantId(7L).setStatus(MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                .setReceiptHash("receipt-hash").setSourceSnapshotHash("snapshot-a")
                .setActiveOrderId(10L).setWorkOrderId(20L);
        metadata.put("activeOrderId", 10L);
        metadata.put("workOrderId", 20L);
        JSONArray evidence = evidence();

        var sources = List.of(new MesBatchExecutionPickListSource().setPickListBindingId(4L)
                .setPickListId(5L).setBindingVersion(1L).setSourceSnapshotHash("pick-hash"));
        receipt.setFormalSourceSnapshotJson("{}").setPickListSources(sources);
        assertEquals(sources, MesProEdhrBatchTraceFormalSourceResolver
                .resolveActive(7L, receipt, metadata, evidence, sources).pickListSources());

        receipt.setReceiptHash("changed-after-precheck");
        MesProEdhrBatchTraceFormalSourceResolver.MesProEdhrBatchTraceFormalSourceBlocked error =
                assertThrows(MesProEdhrBatchTraceFormalSourceResolver.MesProEdhrBatchTraceFormalSourceBlocked.class,
                        () -> MesProEdhrBatchTraceFormalSourceResolver.resolveActive(7L, receipt, metadata, evidence, sources));
        assertEquals("SOURCE_SNAPSHOT_HASH_MISMATCH", error.getReasonCode());
    }

    @Test
    void missingPickListRequiresConsistentFrozenBindingsAuditAndEvidence() {
        String snapshot = """
                {"orderExceptions":[{"code":"PICK_LIST_MISSING","message":"未领料"}],
                 "pickListBindings":[],"pickListBindingItems":{}}
                """;
        var receipt = new MesFlow6CompletionBackfillReceipt().setReceiptId(900L)
                .setBatchRecordSourceIdsJson("[11]").setProcessInspectionSourceIdsJson("[12]").setHasActualLoss(false).setTenantId(7L)
                .setStatus("BACKFILL_SUCCEEDED").setReceiptHash("receipt-hash").setSourceSnapshotHash("snapshot-a")
                .setActiveOrderId(10L).setWorkOrderId(20L).setFormalSourceSnapshotJson(snapshot).setPickListSources(List.of());
        var metadata = metadata("ACTIVE_ORDER_COMPLETION", "900", "receipt-hash", "snapshot-a")
                .fluentPut("activeOrderId", 10L).fluentPut("workOrderId", 20L)
                .fluentPut("sourceCredentialType", "CompletionBackfillReceipt").fluentPut("sourceBundleHash", "bundle-a")
                .fluentPut("activeOrderPickListBindingCount", 0).fluentPut("pickListSources", new JSONArray())
                .fluentPut("orderExceptions", JSONObject.parseObject(snapshot).getJSONArray("orderExceptions"));
        var evidence = evidence();
        evidence.getJSONObject(0).fluentPut("sourceType", "ACTIVE_ORDER").fluentPut("sourceObjectType", "ACTIVE_ORDER")
                .fluentPut("sourceObjectId", "10").fluentPut("snapshotJson", snapshot);
        java.util.function.Supplier<MesProEdhrBatchTraceFormalSourceResolver.ActiveSources> resolve = () ->
                MesProEdhrBatchTraceFormalSourceResolver.resolveActive(7L, receipt, metadata, evidence, List.of());
        var blocked = MesProEdhrBatchTraceFormalSourceResolver.MesProEdhrBatchTraceFormalSourceBlocked.class;
        assertEquals("未领料", resolve.get().exceptions().get(0).message());
        receipt.setFormalSourceSnapshotJson(snapshot.replace("[]", "[{\"id\":7}]"));
        assertThrows(blocked, resolve::get);
        receipt.setFormalSourceSnapshotJson(snapshot.replace("{}", "{\"7\":[{}]}"));
        assertThrows(blocked, resolve::get);
        receipt.setFormalSourceSnapshotJson(snapshot.replace("未领料", "消息不同"));
        assertThrows(blocked, resolve::get);
        receipt.setFormalSourceSnapshotJson(snapshot).setPickListSources(null);
        assertThrows(blocked, resolve::get);
        receipt.setPickListSources(List.of());
        metadata.put("activeOrderPickListBindingCount", 1);
        assertThrows(blocked, resolve::get);
        metadata.put("activeOrderPickListBindingCount", 0);
        metadata.remove("pickListSources");
        assertThrows(blocked, resolve::get);
        metadata.put("pickListSources", new JSONArray());
        evidence.getJSONObject(0).put("sourceType", "MATERIAL_ISSUE_LINE");
        assertThrows(blocked, resolve::get);
        evidence.getJSONObject(0).put("sourceType", "ACTIVE_ORDER");
        evidence.getJSONObject(0).put("snapshotJson", "{}");
        assertThrows(blocked, resolve::get);
        evidence.getJSONObject(0).put("snapshotJson", snapshot);
        metadata.remove("orderExceptions");
        assertThrows(blocked, resolve::get);
    }

    @Test
    void activeOrderEntryAliasesUseTheFlow4ReceiptContract() {
        for (String entryType : java.util.List.of("ACTIVE_ORDER_COMPLETION", "ACTIVE_ORDER_SCHEDULED",
                "ACTIVE_ORDER_PQC", "MANUAL_CONTROLLED_RETRY")) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(entryType));
        }
        org.junit.jupiter.api.Assertions.assertFalse(
                MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType("PQC_INDEPENDENT"));
    }

    @Test
    void missingPersistedEvidenceStillBlocksActiveOrder() {
        JSONObject metadata = metadata("ACTIVE_ORDER_COMPLETION", "900", "receipt-hash", "snapshot-a");
        metadata.put("activeOrderId", 10L); metadata.put("workOrderId", 20L);
        MesFlow6CompletionBackfillReceipt receipt = new MesFlow6CompletionBackfillReceipt()
                .setBatchRecordSourceIdsJson("[11]").setProcessInspectionSourceIdsJson("[12]").setHasActualLoss(false).setFormalSourceSnapshotJson("{}")
                .setReceiptId(900L).setTenantId(7L).setStatus("BACKFILL_SUCCEEDED")
                .setReceiptHash("receipt-hash").setSourceSnapshotHash("snapshot-a")
                .setActiveOrderId(10L).setWorkOrderId(20L);
        var failure = assertThrows(MesProEdhrBatchTraceFormalSourceResolver.MesProEdhrBatchTraceFormalSourceBlocked.class,
                () -> MesProEdhrBatchTraceFormalSourceResolver.resolveActive(7L, receipt, metadata, null, List.of()));
        assertEquals("FORMAL_SOURCE_EVIDENCE_REQUIRED", failure.getReasonCode());
    }

    private static JSONObject metadata(String entryType, String credentialId, String credentialHash, String snapshotHash) {
        return new JSONObject().fluentPut("hasActualLoss", false).fluentPut("entryType", entryType).fluentPut("sourceCredentialId", credentialId)
                .fluentPut("completionBackfillReceiptId", 900L)
                .fluentPut("completionBackfillReceiptHash", credentialHash).fluentPut("sourceCredentialHash", credentialHash)
                .fluentPut("sourceSnapshotHash", snapshotHash);
    }

    private static JSONArray evidence() {
        return new JSONArray().fluentAdd(new JSONObject().fluentPut("sourceType", "WORK_ORDER")
                .fluentPut("sourceObjectType", "WORK_ORDER").fluentPut("sourceObjectId", "20")
                .fluentPut("snapshotJson", "{\"id\":20}").fluentPut("sourceSnapshotHash", "hash")
                .fluentPut("sourceIdentityKey", "WORK_ORDER:20").fluentPut("relationStatus", "LINKED"));
    }
}
