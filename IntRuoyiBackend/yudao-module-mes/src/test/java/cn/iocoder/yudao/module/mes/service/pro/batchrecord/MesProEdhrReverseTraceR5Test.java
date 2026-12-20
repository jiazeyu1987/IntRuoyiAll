package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReverseTraceModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Service versioning contract only; adapters are explicit test doubles, not historical-source proof. */
class MesProEdhrReverseTraceR5Test {
    private final MesProEdhrBatchExecutionMapper batches = mock(MesProEdhrBatchExecutionMapper.class);
    private final MesProEdhrBatchExecutionOriginMapper origins = mock(MesProEdhrBatchExecutionOriginMapper.class);
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProcessPoolActiveOrderCompletionReceiptMapper receipts = mock(MesProcessPoolActiveOrderCompletionReceiptMapper.class);
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications = mock(MesProcessPoolActiveOrderReleaseApplicationMapper.class);
    private final MesProEdhrReleaseTransactionMapper transactions = mock(MesProEdhrReleaseTransactionMapper.class);
    private final MesProEdhrBatchExecutionVisibilityService visibility = mock(MesProEdhrBatchExecutionVisibilityService.class);
    private final MesProEdhrBatchExecutionDO anchor = batch(200L);
    private final MesProEdhrBatchExecutionDO target = batch(100L);
    private final TargetScope scope = new TargetScope().setKind("RELEASED_HISTORY")
            .setReleaseApprovedFrom(LocalDateTime.of(2026, 9, 1, 0, 0))
            .setReleaseApprovedTo(LocalDateTime.of(2026, 9, 2, 0, 0));
    private List<MesProEdhrBatchExecutionDO> candidates;
    private List<MesProEdhrReverseTraceSourceAdapter> adapters;
    private MesProEdhrReverseTraceServiceImpl service;
    private String anchorVersion;
    private String targetVersion;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        candidates = List.of(target);
        anchorVersion = "anchor-source-v1";
        targetVersion = "fixture-v1-100";
        stubChain(anchor);
        stubChain(target);
        when(batches.selectPage(any(EdhrBatchExecutionPageReqVO.class))).thenAnswer(invocation -> {
            EdhrBatchExecutionPageReqVO request = invocation.getArgument(0);
            // Mirrors the mapper contract: independent ID lookup versus date-filtered candidate rows.
            return request.getBatchExecutionIds() == null
                    ? new PageResult<>(candidates, (long) candidates.size())
                    : new PageResult<>(List.of(anchor), 1L);
        });
        when(visibility.canViewBatch(any(), any())).thenReturn(true);
        when(batches.selectScanWindow(any(), org.mockito.ArgumentMatchers.nullable(Long.class)))
                .thenAnswer(invocation -> {
                    Long beforeId = invocation.getArgument(1);
                    return candidates.stream().filter(batch -> beforeId == null || batch.getId() < beforeId)
                            .sorted(java.util.Comparator.comparing(MesProEdhrBatchExecutionDO::getId).reversed())
                            .limit(128).toList();
                });
        adapters = Arrays.stream(Category.values()).map(category -> {
            MesProEdhrReverseTraceSourceAdapter adapter = spy(new MesProEdhrReverseTraceTestFixtureAdapter(category));
            doAnswer(invocation -> {
                var original = (MesProEdhrReverseTraceSourceAdapter.CatalogResult) invocation.callRealMethod();
                var batch = invocation.getArgument(0, MesProEdhrBatchExecutionDO.class);
                return new MesProEdhrReverseTraceSourceAdapter.CatalogResult(
                        batch.getId().equals(anchor.getId()) && category == Category.FIELD
                                ? anchorVersion : batch.getId().equals(target.getId()) && category == Category.FIELD
                                ? targetVersion : original.sourceVersion(),
                        original.sourceIdentity(), original.status(), original.reasonCode(), original.reason(), original.items());
            }).when(adapter).readCatalog(any());
            return adapter;
        }).toList();
        service = new MesProEdhrReverseTraceServiceImpl(batches, origins, orders, receipts,
                applications, transactions, visibility, adapters);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void openingSearchCatalogReadsOnlyAnchorEvenWhenHistoricalCandidateScanIsUnavailable() {
        when(batches.selectPage(any(EdhrBatchExecutionPageReqVO.class))).thenAnswer(invocation -> {
            EdhrBatchExecutionPageReqVO request = invocation.getArgument(0);
            assertEquals(List.of(anchor.getId()), request.getBatchExecutionIds(),
                    "Opening conditions must not count or scan historical candidates");
            return new PageResult<>(List.of(anchor), 1L);
        });
        var catalog = service.getSearchCatalog(new CatalogRequest().setAnchorBatchExecutionId("200"));
        assertEquals(6, catalog.getCategories().size());
        assertEquals(6L, catalog.getTotal());
        assertNotNull(catalog.getCatalogVersion());
        verify(batches, never()).selectScanWindow(any(), any());
        verify(visibility).requireVisibleBatch(anchor, null);
        for (var adapter : adapters) verify(adapter, never()).readCatalog(target);
        verify(origins, never()).selectListByBatchExecutionId(target.getId());
    }

    @Test
    void candidateMutationKeepsAnchorConditionsButInvalidatesPreviouslyMatchedEvidence() {
        var catalog = service.getSearchCatalog(new CatalogRequest().setAnchorBatchExecutionId("200"));
        var query = queryRequest(catalog.getCatalogVersion());
        var result = service.query(query);
        assertEquals("MATCHED", result.getQueryStatus());
        var evidence = evidenceRequest(query, result.getQueryHash());
        assertEquals("MATCHED", service.evidence(evidence).getEvidenceStatus());
        targetVersion = "target-source-v2";
        assertEquals(catalog.getCatalogVersion(), service.getSearchCatalog(
                new CatalogRequest().setAnchorBatchExecutionId("200")).getCatalogVersion());
        var stale = service.evidence(evidence);
        assertEquals("BLOCKED", stale.getEvidenceStatus());
        assertEquals("RESULT_STALE", stale.getReasonCode());
        assertTrue(stale.getItems().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anchorSourceMutationChangesCatalogPagingVersionEvenWithoutCandidates(boolean empty) {
        if (empty) candidates = List.of();
        var first = service.getCatalog(catalogRequest());
        assertEquals(1L, first.getTotal());
        anchorVersion = "anchor-source-v2";
        var next = service.getCatalog(catalogRequest().setPageNo(2).setPageSize(1));
        assertEquals(1L, next.getTotal());
        assertNotEquals(first.getCatalogVersion(), next.getCatalogVersion());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void oldQueryVersionIsRejectedAfterOutOfRangeAnchorMutation(boolean empty) {
        if (empty) candidates = List.of();
        var request = queryRequest(service.getCatalog(catalogRequest()).getCatalogVersion());
        var initial = service.query(request);
        assertEquals(empty ? "NO_MATCH" : "MATCHED", initial.getQueryStatus());
        assertEquals(empty ? 0L : 1L, initial.getTotal());
        anchorVersion = "anchor-source-v2";
        var stale = service.query(request);
        assertEquals("BLOCKED", stale.getQueryStatus());
        assertEquals("CATALOG_STALE", stale.getReasonCode());
        assertNull(stale.getTotal());
        assertTrue(stale.getList().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void oldEvidenceVersionIsRejectedAfterOutOfRangeAnchorMutation(boolean empty) {
        if (empty) candidates = List.of();
        var query = queryRequest(service.getCatalog(catalogRequest()).getCatalogVersion());
        var result = service.query(query);
        assertEquals("COMPLETE", result.getCoverageStatus());
        var request = evidenceRequest(query, result.getQueryHash());
        if (!empty) assertEquals("MATCHED", service.evidence(request).getEvidenceStatus());
        anchorVersion = "anchor-source-v2";
        var stale = service.evidence(request);
        assertEquals("BLOCKED", stale.getEvidenceStatus());
        assertEquals("CATALOG_STALE", stale.getReasonCode());
        assertNull(stale.getTotal());
        assertTrue(stale.getItems().isEmpty());
    }

    @Test
    void unchangedSourcesAgreeAcrossEndpointsWithoutAddingAnchorToResults() {
        var catalog = service.getCatalog(catalogRequest());
        var request = queryRequest(catalog.getCatalogVersion());
        var query = service.query(request);
        var evidence = service.evidence(evidenceRequest(request, query.getQueryHash()));
        assertEquals("MATCHED", query.getQueryStatus());
        assertEquals("MATCHED", evidence.getEvidenceStatus());
        assertEquals(catalog.getCatalogVersion(), query.getCatalogVersion());
        assertEquals(catalog.getCatalogVersion(), evidence.getCatalogVersion());
        assertEquals(1, query.getCoverage().getCandidateBatchCount());
        assertEquals(1L, query.getTotal());
        assertEquals(List.of("100"), query.getList().stream().map(QueryItem::getBatchExecutionId).toList());
        var calls = ArgumentCaptor.forClass(EdhrBatchExecutionPageReqVO.class);
        verify(batches, atLeastOnce()).selectPage(calls.capture());
        calls.getAllValues().stream().filter(call -> call.getBatchExecutionIds() == null).forEach(call -> {
            assertEquals(Boolean.TRUE, call.getReleasedOnly());
            assertArrayEquals(new LocalDateTime[]{scope.getReleaseApprovedFrom(), scope.getReleaseApprovedTo()},
                    call.getReleaseApprovedTime());
        });
        verify(visibility, atLeastOnce()).requireVisibleBatch(anchor, null);
        verify(visibility, atLeastOnce()).canViewBatch(target, null);
    }

    @Test
    void emptyRangeDoesNotEvaluateOrReturnAnchorAsCandidate() {
        candidates = List.of();
        var result = service.query(queryRequest(service.getCatalog(catalogRequest()).getCatalogVersion()));
        assertEquals("NO_MATCH", result.getQueryStatus());
        assertEquals("COMPLETE", result.getCoverageStatus());
        assertEquals(0, result.getCoverage().getCandidateBatchCount());
        assertEquals(0, result.getCoverage().getEvaluatedBatchCount());
        assertEquals(0L, result.getTotal());
        assertTrue(result.getList().isEmpty());
        for (var adapter : adapters) verify(adapter, never()).evaluate(any(), any());
    }

    @Test
    void anchorAlreadyInCandidatesIsVersionedOncePerCategory() {
        candidates = List.of(anchor);
        // Keep source versions consistent with this existing fixture's evaluation contract.
        anchorVersion = "fixture-v1-200";
        var catalog = service.getCatalog(catalogRequest());
        for (var adapter : adapters) {
            verify(adapter, times(adapter.category() == Category.FIELD ? 2 : 1)).readCatalog(anchor);
        }
        var result = service.query(queryRequest(catalog.getCatalogVersion()));
        assertEquals("MATCHED", result.getQueryStatus());
        assertEquals(1, result.getCoverage().getCandidateBatchCount());
        assertEquals(1L, result.getTotal());
    }

    private CatalogRequest catalogRequest() {
        return new CatalogRequest().setAnchorBatchExecutionId("200").setCategory(Category.FIELD).setTargetScope(scope);
    }

    @Test
    void conditionsSatisfiedByDifferentBatchesCannotBeCombinedIntoAnAndMatch() {
        candidates = List.of(anchor, target);
        anchorVersion = "fixture-v1-200";
        for (var adapter : adapters) {
            if (adapter.category() != Category.FIELD && adapter.category() != Category.MATERIAL) continue;
            doAnswer(invocation -> {
                var original = (MesProEdhrReverseTraceSourceAdapter.EvaluationResult) invocation.callRealMethod();
                var batch = invocation.getArgument(0, MesProEdhrBatchExecutionDO.class);
                boolean matches = adapter.category() == Category.FIELD
                        ? batch.getId().equals(anchor.getId()) : batch.getId().equals(target.getId());
                return new MesProEdhrReverseTraceSourceAdapter.EvaluationResult(original.sourceVersion(),
                        original.sourceIdentity(), "COMPLETE", null, null,
                        original.matches().stream().map(match -> new MesProEdhrReverseTraceSourceAdapter.ConditionMatch(
                                match.conditionId(), matches, "fixture", "fixture-ref")).toList());
            }).when(adapter).evaluate(any(), any());
        }
        var query = queryRequest(service.getCatalog(catalogRequest()).getCatalogVersion());
        query.setConditions(List.of(query.getConditions().get(0), new Condition().setConditionId("C2")
                .setEvidenceKey("fixture-material").setSourceView("RECORDED").setOperator("EQ").setValue("fixture")));
        var result = service.query(query);
        assertEquals("NO_MATCH", result.getQueryStatus());
        assertEquals("COMPLETE", result.getCoverageStatus());
        assertEquals(2, result.getCoverage().getEvaluatedBatchCount());
        assertEquals(0L, result.getTotal());
        assertTrue(result.getList().isEmpty());
        assertEquals("BATCH_SCOPE_INVALID", service.evidence(evidenceRequest(query, result.getQueryHash())).getReasonCode());
    }

    @Test
    void allCandidatePagesAreEvaluatedBeforeIndependentResultPagingAndTargetEvidence() {
        candidates = java.util.stream.LongStream.rangeClosed(400, 500).mapToObj(id -> batch(900 - id)).toList();
        candidates.forEach(this::stubChain);
        when(batches.selectPage(any(EdhrBatchExecutionPageReqVO.class))).thenAnswer(invocation -> {
            EdhrBatchExecutionPageReqVO request = invocation.getArgument(0);
            if (request.getBatchExecutionIds() != null) return new PageResult<>(List.of(anchor), 1L);
            assertEquals(1, request.getPageSize(), "Candidate count uses a single row before keyset scanning");
            int from = Math.min((request.getPageNo() - 1) * request.getPageSize(), candidates.size());
            int to = Math.min(from + request.getPageSize(), candidates.size());
            return new PageResult<>(candidates.subList(from, to), (long) candidates.size());
        });
        var query = queryRequest(service.getCatalog(catalogRequest()).getCatalogVersion()).setPageSize(100);
        var first = service.query(query);
        var second = service.query(query.setPageNo(2));
        assertEquals("MATCHED", second.getQueryStatus());
        assertEquals(101L, second.getTotal());
        assertEquals(101, second.getCoverage().getEvaluatedBatchCount());
        assertEquals(100, first.getList().size());
        assertEquals("500", first.getList().get(0).getBatchExecutionId());
        assertEquals(List.of("400"), second.getList().stream().map(QueryItem::getBatchExecutionId).toList());
        assertEquals(first.getQueryHash(), second.getQueryHash());
        assertTrue(first.getList().stream().noneMatch(QueryItem::isAnchor));
        var evidence = service.evidence(evidenceRequest(query, second.getQueryHash()).setTargetBatchExecutionId("400"));
        assertEquals("MATCHED", evidence.getEvidenceStatus());
        assertEquals("400", evidence.getTargetBatchExecutionId());
        assertTrue(evidence.getItems().stream().allMatch(item -> "400".equals(item.getTargetBatchExecutionId())));
    }

    @Test
    void invisibleAndForeignTenantCandidatesNeverReachSourceReadsOrEvidence() {
        var foreign = batch(300L).setTenantId(2L);
        var hidden = batch(150L);
        candidates = List.of(foreign, hidden, target);
        when(visibility.canViewBatch(hidden, null)).thenReturn(false);
        var query = queryRequest(service.getCatalog(catalogRequest()).getCatalogVersion());
        var result = service.query(query);
        assertEquals("MATCHED", result.getQueryStatus());
        assertEquals(1L, result.getTotal());
        assertEquals(List.of("100"), result.getList().stream().map(QueryItem::getBatchExecutionId).toList());
        for (String forbidden : List.of("150", "300")) {
            var evidence = service.evidence(evidenceRequest(query, result.getQueryHash()).setTargetBatchExecutionId(forbidden));
            assertEquals("BLOCKED", evidence.getEvidenceStatus());
            assertEquals("BATCH_SCOPE_INVALID", evidence.getReasonCode());
            assertTrue(evidence.getItems().isEmpty());
        }
        verify(visibility, never()).canViewBatch(foreign, null);
        for (var adapter : adapters) {
            verify(adapter, never()).readCatalog(foreign);
            verify(adapter, never()).readCatalog(hidden);
        }
        verify(origins, never()).selectListByBatchExecutionId(hidden.getId());
        verify(origins, never()).selectListByBatchExecutionId(foreign.getId());
    }

    private QueryRequest queryRequest(String version) {
        return new QueryRequest().setAnchorBatchExecutionId("200").setCatalogVersion(version)
                .setTargetScope(scope).setLogic("AND").setConditions(List.of(new Condition()
                        .setConditionId("C1").setEvidenceKey("fixture-field").setSourceView("RECORDED")
                        .setOperator("EQ").setValue("fixture")));
    }

    private EvidenceRequest evidenceRequest(QueryRequest query, String hash) {
        return new EvidenceRequest().setAnchorBatchExecutionId("200").setTargetBatchExecutionId("100")
                .setCatalogVersion(query.getCatalogVersion()).setQueryHash(hash).setTargetScope(scope)
                .setLogic(query.getLogic()).setConditions(query.getConditions());
    }

    private static MesProEdhrBatchExecutionDO batch(long id) {
        return new MesProEdhrBatchExecutionDO().setId(id).setTenantId(1L).setWorkOrderId(id + 1)
                .setRouteId(3000L)
                .setRouteVersionId(3001L).setBatchExecutionCode("BE-" + id).setBatchCode("B-" + id);
    }

    private void stubChain(MesProEdhrBatchExecutionDO batch) {
        long id = batch.getId();
        when(orders.selectById(id + 2)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(id + 2).setWorkOrderId(batch.getWorkOrderId()).setQaRegulationVersionId(7005L));
        String snapshot = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(Map.of(
                "activeOrderBinding", Map.of("id", id + 2, "tenantId", 1L,
                        "workOrderId", batch.getWorkOrderId(), "routeId", batch.getRouteId(), "routeVersionId", batch.getRouteVersionId()),
                "workOrderBinding", Map.of("id", batch.getWorkOrderId())));
        var receipt = new MesProcessPoolActiveOrderCompletionReceiptDO().setId(id + 3)
                .setActiveOrderId(id + 2).setWorkOrderId(batch.getWorkOrderId())
                .setRouteId(batch.getRouteId()).setRouteVersionId(batch.getRouteVersionId())
                .setCompletedVersion(1).setBatchRecordId(id + 8).setProcessInspectionId(id + 9)
                .setReceiptStatus(MesProcessPoolActiveOrderCompletionReceiptDO.RECEIPT_STATUS_BACKFILL_SUCCEEDED)
                .setCompletionStatus(MesProcessPoolActiveOrderCompletionReceiptDO.STATUS_SUCCESS)
                .setBatchRecordStatus(MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS)
                .setProcessInspectionStatus(MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS)
                .setFormalSourceSnapshotJson(snapshot).setBatchRecordSourceIdsJson("[11]").setProcessInspectionSourceIdsJson("[12]")
                .setLossConditionFactsJson("[]");
        receipt.setTenantId(1L);
        receipt.setSourceSnapshotHash(cn.iocoder.yudao.module.mes.service.pro.processpool.team
                .MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(snapshot, "[]"));
        receipt.setReceiptHash(cn.iocoder.yudao.module.mes.service.pro.processpool.team
                .MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt));
        when(origins.selectListByBatchExecutionId(id)).thenReturn(List.of(new MesProEdhrBatchExecutionOriginDO()
                .setBatchExecutionId(id).setTenantId(1L).setWorkOrderId(batch.getWorkOrderId())
                .setActiveOrderId(id + 2).setCompletionBackfillReceiptId(receipt.getId())
                .setCompletionVersion(receipt.getCompletedVersion())
                .setCompletionBackfillReceiptHash(receipt.getReceiptHash())
                .setSourceSnapshotHash(receipt.getSourceSnapshotHash())));
        when(receipts.selectByIdAndTenantId(id + 3, 1L)).thenReturn(receipt);
        when(applications.selectListByBatchExecutionIds(List.of(id))).thenReturn(List.of(
                new MesProcessPoolActiveOrderReleaseApplicationDO().setId(id + 4).setActiveOrderId(id + 2)
                        .setBatchExecutionId(id).setPqcReleaseWorkTaskId(id + 5)
                        .setReleaseTransactionId(id + 6).setReleaseApprovalWorkTaskId(id + 7)));
        when(transactions.selectByBatchExecutionId(id)).thenReturn(new MesProEdhrReleaseTransactionDO()
                .setId(id + 6).setBatchExecutionId(id).setReleaseStatus("RELEASED"));
    }
}
