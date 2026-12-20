package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTraceLinkDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTraceLinkMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionFieldAuditItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReverseTraceModels.Category;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReverseTraceModels.Condition;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionReceiptHash;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import cn.hutool.crypto.digest.DigestUtil;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProEdhrFormalReverseTraceActiveOrderFieldTest {

    @Mock private MesProBatchRecordExecutionMapper executionMapper;
    @Mock private MesProEdhrBatchExecutionOriginMapper originMapper;
    @Mock private MesProEdhrBatchExecutionTraceLinkMapper traceLinkMapper;
    @Mock private MesProEdhrBatchExecutionTaskMapper taskMapper;
    @Mock private cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormActionInstanceMapper bpmInstanceMapper;
    @Mock private MesProBatchRecordExecutionFieldAuditItemMapper fieldAuditMapper;
    @Mock private MesProProcessPoolEventMapper eventMapper;
    @Mock private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Mock private MesProcessPoolSubmissionReviewMapper reviewMapper;
    @Mock private MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    @Mock private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Mock private MesProcessPoolActiveOrderCompletionReceiptMapper completionReceiptMapper;

    private MesProEdhrBatchExecutionDO batch;
    private List<MesProProcessPoolEventDO> frozenProductionEvents = List.of();

    @BeforeEach
    void setUp() {
        batch = new MesProEdhrBatchExecutionDO().setId(9001L).setWorkOrderId(1001L).setRouteId(2001L)
                .setRouteVersionId(2002L)
                .setAggregateHash("batch-hash").setTenantId(1L);
        batch.setUpdateTime(LocalDateTime.of(2026, 9, 25, 1, 0));
    }


    private Condition field(String path, String operator, Object value) {
        return new Condition().setConditionId("field").setEvidenceKey("FIELD:PRODUCTION_SUBMIT:" + path)
                .setSourceView("SAVED_RECORD").setOperator(operator).setValue(value)
                .setQualifiers(Map.of("routeVersionId", "2002", "routeProcessId", "3001", "processId", "4001"));
    }

    @Test
    void frozenFieldsExposeNumericRangesBooleansAndOperationEvidence() {
        stubEvent("{\"outputQuantity\":\"12.50\",\"lossQuantity\":0,\"hasActualLoss\":false,\"zeroLossConfirmed\":true,\"clearanceConfirmations\":[{\"key\":\"CLEAN\",\"label\":\"清场\",\"confirmed\":true}]}");
        var adapter = adapter(Category.FIELD);
        var catalog = adapter.readCatalog(batch);
        assertEquals("AVAILABLE", catalog.status());
        var item = catalog.items().stream().filter(row -> row.getEvidenceKey().endsWith(":outputQuantity")).findFirst().orElseThrow();
        assertEquals("number", item.getValueType());
        assertEquals("粗洗工序 · 本次提交完成数量", item.getLabel());
        assertEquals("SAVED_RECORD", item.getSourceView());
        assertEquals("event:5001#field:outputQuantity", item.getSourceRef());
        assertEquals("event:5001#routeProcess:3001#process:4001", item.getSourceContext().get("operationKey"));
        var condition = field("outputQuantity", "BETWEEN", "12.5,12.5").setProcessId("4001");
        assertTrue(adapter.evaluate(batch, List.of(condition)).matches().get(0).matched());
        assertEquals(1, adapter.readEvidence(batch, List.of(condition)).items().size());
        condition.setProcessId("4002");
        assertFalse(adapter.evaluate(batch, List.of(condition)).matches().get(0).matched());
        assertTrue(catalog.items().stream().anyMatch(row -> row.getEvidenceKey().endsWith("clearanceConfirmations:CLEAN") && "true".equals(row.getSavedValue())));
        assertTrue(catalog.items().stream().noneMatch(row -> row.getEvidenceKey().contains("DEVICE_PARAMETERS")));
        org.mockito.Mockito.verifyNoInteractions(eventMapper, executionMapper, taskMapper);
    }

    @Test
    void malformedQuantityDoesNotDowngradeToLegacyFields() {
        stubEvent("{\"outputQuantity\":\"twelve\"}");
        var exception = assertThrows(IllegalStateException.class, () -> adapter(Category.FIELD).readCatalog(batch));
        assertTrue(exception.getMessage().startsWith("SOURCE_CONFLICT:"));
        org.mockito.Mockito.verifyNoInteractions(executionMapper, taskMapper);
    }

    @Test
    void wrongTenantFrozenEventIsRejectedWithoutLegacyRead() {
        stubEvent("{\"outputQuantity\":12,\"lossQuantity\":0}");
        frozenProductionEvents.get(0).setTenantId(2L);
        stubReceipt("{\"allocations\":[{\"eventId\":5001}]}");
        assertThrows(IllegalStateException.class, () -> adapter(Category.FIELD).readCatalog(batch));
        org.mockito.Mockito.verifyNoInteractions(executionMapper, taskMapper);
    }

    @Test
    void missingFrozenProcessCannotFallBackToLegacyExecution() {
        stubEvent("{\"outputQuantity\":12,\"lossQuantity\":0}");
        stubReceipt("{\"allocations\":[{\"eventId\":5001}],\"snapshots\":[]}");
        assertThrows(IllegalStateException.class, () -> adapter(Category.FIELD).readCatalog(batch));
        org.mockito.Mockito.verifyNoInteractions(executionMapper, taskMapper);
    }
    @Test
    void matchingSimplifiedFieldValuesAreAccepted() {
        stubEvent("{\"templateCode\":\"PRODUCTION_SIMPLIFIED\",\"outputQuantity\":12,\"lossQuantity\":0,\"fieldValues\":{\"OUTPUT_QUANTITY\":\"12.0\",\"SCRAP_QUANTITY\":0}}");
        assertEquals("AVAILABLE", adapter(Category.FIELD).readCatalog(batch).status());
    }

    @Test
    void productionFieldCannotLoseItsFrozenProcessAndVersionIdentity() {
        stubEvent("{\"outputQuantity\":12,\"lossQuantity\":0}");
        var adapter = adapter(Category.FIELD);
        var item = adapter.readCatalog(batch).items().get(0);
        var condition = field("outputQuantity", "EQ", 12).setQualifiers(Map.of());
        assertFalse(adapter.validateCondition(item, condition).valid());
        assertFalse(adapter.evaluate(batch, List.of(condition)).matches().get(0).matched());
        condition.setQualifiers(Map.of("routeVersionId", "9999", "routeProcessId", "3001", "processId", "4001"));
        assertFalse(adapter.evaluate(batch, List.of(condition)).matches().get(0).matched());
    }

    @Test
    void conflictingSimplifiedFieldValuesAreRejected() {
        stubEvent("{\"templateCode\":\"PRODUCTION_SIMPLIFIED\",\"outputQuantity\":12,\"lossQuantity\":0,\"fieldValues\":{\"OUTPUT_QUANTITY\":13,\"SCRAP_QUANTITY\":0}}");
        assertTrue(assertThrows(IllegalStateException.class, () -> adapter(Category.FIELD).readCatalog(batch))
                .getMessage().startsWith("SOURCE_CONFLICT:"));
    }

    @Test
    void unsupportedFieldTemplateIsRejected() {
        stubEvent("{\"templateCode\":\"OTHER\",\"outputQuantity\":12,\"lossQuantity\":0,\"fieldValues\":{\"OUTPUT_QUANTITY\":12}}");
        assertThrows(IllegalStateException.class, () -> adapter(Category.FIELD).readCatalog(batch));
    }

    @Test
    void missingLossQuantityIsReportedAsMissing() {
        stubEvent("{\"outputQuantity\":12}");
        assertTrue(assertThrows(IllegalStateException.class, () -> adapter(Category.FIELD).readCatalog(batch))
                .getMessage().startsWith("SOURCE_MISSING:"));
    }

    private MesProEdhrFormalReverseTraceAdapter adapter(Category category) {
        return new MesProEdhrFormalReverseTraceAdapter(category, executionMapper, originMapper, traceLinkMapper, taskMapper,
                bpmInstanceMapper, fieldAuditMapper, eventMapper,
                pqcRecordMapper, reviewMapper, releaseApplicationMapper, releaseTransactionMapper, completionReceiptMapper);
    }

    private MesProEdhrBatchExecutionTraceLinkDO stubEvent(String payload) {
        return stubEvent(payload, batch.getRouteVersionId(), 3001L, 4001L);
    }

    private MesProEdhrBatchExecutionTraceLinkDO stubEvent(String payload, Long routeVersionId,
                                                          Long routeProcessId, Long processId) {
        var event = new MesProProcessPoolEventDO().setId(5001L).setEventType("PRODUCTION_SUBMIT")
                .setWorkOrderId(batch.getWorkOrderId()).setRouteId(batch.getRouteId()).setRouteProcessId(routeProcessId).setProcessId(processId)
                .setRawPayload(payload).setServerSubmitTime(batch.getUpdateTime());
        event.setTenantId(1L);
        frozenProductionEvents = List.of(event);
        stubReceipt("{\"allocations\":[{\"eventId\":5001,\"routeProcessId\":" + routeProcessId
                + ",\"processId\":" + processId + "}]}", routeVersionId, routeProcessId, processId);
        var snapshot = com.alibaba.fastjson.JSON.toJSONString(event);
        var link = new MesProEdhrBatchExecutionTraceLinkDO().setBatchExecutionId(batch.getId()).setTenantId(1L)
                .setLinkType("PRODUCTION_SUBMIT").setSourceEventId(5001L).setRelationStatus("BOUND")
                .setSnapshotJson(snapshot).setSnapshotHash(MesProEdhrBatchTraceSourceHash.calculate("PRODUCTION_SUBMIT", snapshot));
        org.mockito.Mockito.lenient().when(traceLinkMapper.selectListByBatchExecutionId(batch.getId())).thenReturn(List.of(link));
        return link;
    }

    private void stubReceipt(String snapshot) {
        stubReceipt(snapshot, batch.getRouteVersionId());
    }

    private void stubReceipt(String snapshot, Long routeVersionId) {
        stubReceipt(snapshot, routeVersionId, 3001L, 4001L);
    }

    private void stubReceipt(String snapshot, Long routeVersionId, Long routeProcessId, Long processId) {
        var receipt = formalReceipt(snapshot, routeVersionId, routeProcessId, processId);
        org.mockito.Mockito.lenient().when(originMapper.selectListByBatchExecutionId(batch.getId())).thenReturn(List.of(
                new MesProEdhrBatchExecutionOriginDO().setBatchExecutionId(batch.getId()).setTenantId(1L)
                        .setEntryType("ACTIVE_ORDER_COMPLETION").setActiveOrderId(6001L).setWorkOrderId(batch.getWorkOrderId()).setCompletionBackfillReceiptId(8101L)
                        .setCompletionVersion(receipt.getCompletedVersion()).setCompletionBackfillReceiptHash(receipt.getReceiptHash())
                        .setSourceSnapshotHash(receipt.getSourceSnapshotHash())));
        org.mockito.Mockito.lenient().when(completionReceiptMapper.selectByIdAndTenantId(8101L, 1L)).thenReturn(receipt);
    }

    private MesProcessPoolActiveOrderCompletionReceiptDO formalReceipt(String snapshot) {
        return formalReceipt(snapshot, batch.getRouteVersionId());
    }

    private MesProcessPoolActiveOrderCompletionReceiptDO formalReceipt(String snapshot, Long routeVersionId) {
        return formalReceipt(snapshot, routeVersionId, 3001L, 4001L);
    }

    private MesProcessPoolActiveOrderCompletionReceiptDO formalReceipt(String snapshot, Long routeVersionId,
                                                                         Long routeProcessId, Long processId) {
        var parsed = com.alibaba.fastjson.JSON.parseObject(snapshot);
        if (!parsed.containsKey("allocations")) parsed.put("allocations", List.of());
        var activeOrderBinding = new java.util.LinkedHashMap<String, Object>(java.util.Map.of(
                "id", 6001L, "tenantId", 1L, "workOrderId", batch.getWorkOrderId(), "routeId", batch.getRouteId()));
        if (routeVersionId != null) activeOrderBinding.put("routeVersionId", routeVersionId);
        parsed.putIfAbsent("activeOrderBinding", activeOrderBinding);
        parsed.putIfAbsent("workOrderBinding", new java.util.LinkedHashMap<>(java.util.Map.of(
                "id", batch.getWorkOrderId())));
        if (!parsed.containsKey("pqcTasks")) parsed.put("pqcTasks", List.of());
        if (!parsed.containsKey("pqcDetails")) parsed.put("pqcDetails", List.of());
        parsed.putIfAbsent("snapshots", List.of(new java.util.LinkedHashMap<>(java.util.Map.of(
                "routeProcessId", routeProcessId, "processId", processId, "processNameSnapshot", "粗洗工序"))));
        if (parsed.get("allocations") instanceof java.util.Collection<?> rows) {
            for (Object raw : rows) {
                if (raw instanceof com.alibaba.fastjson.JSONObject allocation) {
                    allocation.putIfAbsent("tenantId", 1L);
                    allocation.putIfAbsent("activeOrderId", 6001L);
                    allocation.putIfAbsent("workOrderId", batch.getWorkOrderId());
                    allocation.putIfAbsent("routeProcessId", routeProcessId);
                    allocation.putIfAbsent("processId", processId);
                    allocation.putIfAbsent("reviewId", allocation.getLong("eventId") + 200L);
                    allocation.putIfAbsent("leaderUserId", 31L);
                }
            }
        }
        if (!parsed.containsKey("productionFacts")) {
            var eventRows = new java.util.ArrayList<com.alibaba.fastjson.JSONObject>();
            var reviewRows = new java.util.ArrayList<java.util.Map<String, Object>>();
            for (var event : frozenProductionEvents) {
                var frozen = com.alibaba.fastjson.JSON.parseObject(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(event));
                if (event.getRawPayload() != null) frozen.put("payloadContentHash", DigestUtil.sha256Hex(event.getRawPayload()));
                eventRows.add(frozen);
                long reviewId = event.getId() + 200;
                reviewRows.add(java.util.Map.of("id", reviewId, "eventId", event.getId(), "tenantId", 1L,
                        "leaderUserId", 31L, "leaderType", "PRODUCTION", "reviewStatus", "APPROVED",
                        "reviewedAt", batch.getUpdateTime(), "reviewSignatureId", reviewId + 1,
                        "reviewSignatureUserId", 31L, "reviewSignatureSnapshotJson",
                        cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                                "signatureId", reviewId + 1, "actorId", 31L, "processPoolEventId", event.getId(),
                                "actionType", "TEAM_LEADER_REVIEW", "eventType", "PRODUCTION_SUBMIT",
                                "leaderType", "PRODUCTION", "reviewStatus", "APPROVED"))));
            }
            parsed.put("productionFacts", java.util.Map.of("formatVersion", 1, "events", eventRows, "reviews", reviewRows));
        }
        snapshot = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(parsed);
        MesProcessPoolActiveOrderCompletionReceiptDO receipt = new MesProcessPoolActiveOrderCompletionReceiptDO()
                .setId(8101L).setActiveOrderId(6001L).setWorkOrderId(batch.getWorkOrderId())
                .setRouteId(batch.getRouteId()).setRouteVersionId(routeVersionId)
                .setFormalSourceSnapshotJson(snapshot).setBatchRecordSourceIdsJson("[11]").setProcessInspectionSourceIdsJson("[12]")
                .setLossConditionFactsJson("[]")
                .setReceiptStatus(MesProcessPoolActiveOrderCompletionReceiptDO.RECEIPT_STATUS_BACKFILL_SUCCEEDED)
                .setCompletionStatus(MesProcessPoolActiveOrderCompletionReceiptDO.STATUS_SUCCESS)
                .setBatchRecordStatus(MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS)
                .setProcessInspectionStatus(MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS)
                .setCompletedVersion(1).setBatchRecordId(8201L).setProcessInspectionId(8301L);
        receipt.setTenantId(1L);
        receipt.setSourceSnapshotHash(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(
                snapshot, receipt.getLossConditionFactsJson()));
        receipt.setReceiptHash(MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        return receipt;
    }

}
