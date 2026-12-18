package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver.ConcessionEvidence;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseFormalFactSnapshots;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MesTeamLeaderActiveOrderReleaseSourceSnapshotHasherTest {

    private final MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher hasher =
            new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher();

    @Test
    void hashIsStableAcrossAuthoritativeListOrder() {
        MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input first = input(
                List.of(snapshot(2L, 20L), snapshot(1L, 10L)),
                List.of(completion(2L, 20L, "hash-2"), completion(1L, 10L, "hash-1")),
                List.of(task(2L, 20L), task(1L, 10L)),
                List.of(detail(2L, 20L), detail(1L, 10L)));
        MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input reordered = input(
                List.of(snapshot(1L, 10L), snapshot(2L, 20L)),
                List.of(completion(1L, 10L, "hash-1"), completion(2L, 20L, "hash-2")),
                List.of(task(1L, 10L), task(2L, 20L)),
                List.of(detail(1L, 10L), detail(2L, 20L)));

        assertEquals(hasher.hash(first), hasher.hash(reordered));
    }

    @Test
    void updatedOrderBindsBothPublishedProcessAndInspectionPlanToRelease() {
        var process = snapshot(1L, 10L);
        var signed = task(1L, 10L);
        var source = input(List.of(process), List.of(), List.of(signed), List.of());
        String original = hasher.hash(source);
        process.setPublishedRouteProcessId(200L);
        String updatedRoute = hasher.hash(source);
        assertNotEquals(original, updatedRoute);
        signed.setPlanRouteVersionId(20L).setPlanRegulationVersionId(30L).setPlanQaProcessId(40L);
        String updatedPlan = hasher.hash(source);
        assertNotEquals(updatedRoute, updatedPlan);
        signed.setPlanQaProcessId(41L);
        assertNotEquals(updatedPlan, hasher.hash(source));
    }

    @Test
    void ordinaryReleaseKeepsOriginalV1DigestWithoutEmptyConcessionField() {
        var ordinary = task(1L, 10L).setInspectionItemPlanJson("{}").setInspectionSamplingPlanJson("{}");
        var source = input(List.of(snapshot(1L, 10L)), List.of(completion(1L, 10L, "hash-1")),
                List.of(ordinary), List.of(detail(1L, 10L)));
        source.pickListBindings().get(0).setSourceModifyTime(LocalDateTime.of(2026, 8, 14, 9, 1, 2));
        assertEquals("d98aba1c722c7f64e0e5ed209510cd66d77726c5887c3f2aadc438ba89bf8cd6", hasher.hash(source));
    }

    @Test
    void concessionsAreSortedAndTheirTraceIsBoundThroughPqcAndManagerSnapshots() {
        var tasks = List.of(task(1L, 10L).setTaskStatus("SUBMITTED").setSubmittedEventId(7101L),
                task(2L, 20L).setTaskStatus("SUBMITTED").setSubmittedEventId(7102L));
        var first = concession(6001L, "original");
        var second = concession(6002L, "second");
        String original = hasher.hash(input(List.of(), List.of(), tasks, List.of(), first, second));
        String changed = hasher.hash(input(List.of(), List.of(), tasks, List.of(), concession(6001L, "updated"), second));
        assertEquals(original, hasher.hash(input(List.of(), List.of(), tasks, List.of(), second, first)));
        assertNotEquals(original, hasher.hash(input(List.of(), List.of(), tasks, List.of(), first)));
        assertNotEquals(original, changed);

        var decidedAt = LocalDateTime.of(2026, 8, 14, 14, 30);
        var app = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(77L).setActiveOrderId(2001L)
                .setWorkOrderId(3001L).setWorkOrderCode("WO-001").setBatchCode("BATCH-001")
                .setBatchExecutionId(78L).setPqcReleaseWorkTaskId(79L).setSourceSnapshotHash(original);
        String pqcHash = MesProductionReleaseFormalFactSnapshots.activeOrderFactsSnapshotHash(
                app, "APPROVE", 80L, decidedAt);
        app.setPqcDecision("APPROVE").setPqcDecidedBy(80L).setPqcDecidedAt(decidedAt);
        assertEquals(pqcHash, MesProductionReleaseFormalFactSnapshots.recomputeActiveOrderFactsSnapshot(app));
        app.setSourceSnapshotHash(changed);
        assertNotEquals(pqcHash, MesProductionReleaseFormalFactSnapshots.recomputeActiveOrderFactsSnapshot(app));
    }

    private static ConcessionEvidence concession(Long taskId, String opinion) {
        return new ConcessionEvidence(taskId, taskId + 1100, taskId + 1200, "concession_release", 50L,
                "电子签名#" + (taskId + 1300), LocalDateTime.of(2026, 8, 14, 11, 30),
                "{\"reviewOpinion\":\"" + opinion + "\"}");
    }

    @Test
    void productionOrInspectionEvidenceChangeChangesHash() {
        String baseline = hasher.hash(input(
                List.of(snapshot(1L, 10L)),
                List.of(completion(1L, 10L, "hash-1")),
                List.of(task(1L, 10L)),
                List.of(detail(1L, 10L))));
        String productionChanged = hasher.hash(input(
                List.of(snapshot(1L, 10L)),
                List.of(completion(1L, 10L, "hash-changed")),
                List.of(task(1L, 10L)),
                List.of(detail(1L, 10L))));
        MesPqcInspectionTaskDO changedTask = task(1L, 10L).setTaskStatus("REJECTED");
        String inspectionChanged = hasher.hash(input(
                List.of(snapshot(1L, 10L)),
                List.of(completion(1L, 10L, "hash-1")),
                List.of(changedTask),
                List.of(detail(1L, 10L))));

        assertNotEquals(baseline, productionChanged);
        assertNotEquals(baseline, inspectionChanged);
    }

    @Test
    void secondPickListSourceChangesHash() {
        MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input baseline = input(
                List.of(snapshot(1L, 10L)), List.of(completion(1L, 10L, "hash-1")),
                List.of(task(1L, 10L)), List.of(detail(1L, 10L)));
        MesProcessPoolActiveOrderPickListBindingDO second = MesProcessPoolActiveOrderPickListBindingDO.builder()
                .id(8002L).activeOrderId(2001L).workOrderId(3001L).pickListId(8102L)
                .sourceFid("FID-2").sourceBillNo("PL-2").sourceDocumentStatus("C")
                .sourceSnapshotHash("pick-hash-2").bindingVersion(1).build();
        MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input withSecond =
                new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input(
                        baseline.tenantId(), baseline.activeOrder(), baseline.workOrder(),
                        List.of(baseline.pickListBindings().get(0), second), baseline.processSnapshots(),
                        baseline.productionCompletions(), baseline.inspectionTasks(), baseline.inspectionDetails(),
                        baseline.pqcConcessions());

        assertNotEquals(hasher.hash(baseline), hasher.hash(withSecond));
    }

    private static MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input input(
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesProcessPoolOrderProcessCompletionDO> completions,
            List<MesPqcInspectionTaskDO> tasks,
            List<MesPqcProcessInspectionAggregateDetailDO> details,
            ConcessionEvidence... concessions) {
        return new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input(
                1L,
                MesProcessPoolActiveOrderDO.builder().id(2001L).leaderUserId(1001L).workOrderId(3001L)
                        .routeId(4001L).routeVersionId(4002L).activeStatus("ACTIVE")
                        .businessStatus("PRODUCING").erpFixedQuantitySnapshot(BigDecimal.TEN).build(),
                MesProWorkOrderDO.builder().id(3001L).code("WO-001").batchCode("BATCH-001")
                        .productId(3101L).quantity(BigDecimal.TEN).build(),
                List.of(MesProcessPoolActiveOrderPickListBindingDO.builder().id(8001L).activeOrderId(2001L)
                        .workOrderId(3001L).pickListId(8101L).sourceFid("FID-1").sourceBillNo("PL-1")
                        .sourceDocumentStatus("C").sourceSnapshotHash("pick-hash-1").bindingVersion(1).build()),
                snapshots, completions, tasks, details, List.of(concessions));
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO snapshot(Long routeProcessId, Long processId) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .id(4000L + routeProcessId).activeOrderId(2001L).workOrderId(3001L)
                .routeId(4001L).routeVersionId(4002L)
                .routeProcessId(routeProcessId).processId(processId).build();
    }

    private static MesProcessPoolOrderProcessCompletionDO completion(
            Long routeProcessId, Long processId, String aggregateHash) {
        return MesProcessPoolOrderProcessCompletionDO.builder()
                .id(5000L + routeProcessId).workOrderId(3001L)
                .routeProcessId(routeProcessId).processId(processId)
                .targetQuantity(BigDecimal.TEN).confirmedQuantity(BigDecimal.TEN)
                .completionStatus(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED)
                .completedAt(LocalDateTime.of(2026, 8, 14, 10, 0))
                .backfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_SUCCESS)
                .backfillExecutionId(5200L + routeProcessId).lastEventId(5300L + routeProcessId)
                .lastReviewId(5400L + routeProcessId).sourceEventIdsJson("[5301]")
                .sourceAllocationIdsJson("[5501]").aggregateHash(aggregateHash)
                .backfillIdempotencyKey("backfill-" + routeProcessId).build();
    }

    private static MesPqcInspectionTaskDO task(Long routeProcessId, Long processId) {
        return MesPqcInspectionTaskDO.builder().id(6000L + routeProcessId)
                .activeOrderId(2001L).workOrderId(3001L).routeId(4001L).routeVersionId(4002L)
                .routeProcessId(routeProcessId).processId(processId)
                .regulationVersionId(9001L).qaProcessId(routeProcessId)
                .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED).build();
    }

    private static MesPqcProcessInspectionAggregateDetailDO detail(Long routeProcessId, Long processId) {
        return MesPqcProcessInspectionAggregateDetailDO.builder().id(7000L + routeProcessId)
                .pqcTaskId(6000L + routeProcessId).activeOrderId(2001L).workOrderId(3001L)
                .routeId(4001L).routeVersionId(4002L)
                .routeProcessId(routeProcessId).processId(processId).itemCode("ITEM-" + routeProcessId).build();
    }
}
