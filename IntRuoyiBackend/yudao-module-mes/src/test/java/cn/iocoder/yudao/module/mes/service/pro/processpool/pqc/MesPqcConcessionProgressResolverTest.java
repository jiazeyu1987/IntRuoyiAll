package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrQaDispositionAggregateHash;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress.calculateInspectionProgressPercent;

class MesPqcConcessionProgressResolverTest {
    private final MesProEdhrNonconformanceReviewMapper mapper = mock(MesProEdhrNonconformanceReviewMapper.class);
    private final MesPqcConcessionProgressResolver resolver = new MesPqcConcessionProgressResolver(mapper);

    @Test
    void fifteenConfirmedAndOneTaskScopedConcessionCompleteWithoutChangingOriginalTask() {
        var tasks = new ArrayList<MesPqcInspectionTaskDO>();
        for (long id = 1; id <= 15; id++) tasks.add(task().setId(id).setTaskStatus("CONFIRMED"));
        tasks.add(task());
        when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L), 186L)).thenReturn(List.of(review()));
        assertEquals(new BigDecimal("93.750000"), calculateInspectionProgressPercent(tasks, 0));
        assertEquals(new BigDecimal("100.000000"), calculateInspectionProgressPercent(tasks, 0,
                resolver.completedTaskIds(order(), tasks)));
        assertEquals("SUBMITTED", tasks.get(15).getTaskStatus());
        verify(mapper).selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L), 186L);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void uncoveredTaskAndMissingStageStillReduceProgress() {
        var tasks = List.of(task(), task().setId(17L).setSubmittedEventId(101L));
        when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L, 101L), 186L)).thenReturn(List.of(review()));
        var covered = resolver.completedTaskIds(order(), tasks);
        assertEquals(Set.of(16L), covered);
        assertEquals(new BigDecimal("50.000000"), calculateInspectionProgressPercent(tasks, 0, covered));
        assertEquals(new BigDecimal("33.333333"), calculateInspectionProgressPercent(tasks, 1, covered));
    }

    @Test
    void confirmedTaskIsNotCountedTwiceAndPendingOrCancelledCannotBeCovered() {
        assertEquals(new BigDecimal("100.000000"), calculateInspectionProgressPercent(
                List.of(task().setTaskStatus("CONFIRMED")), 0, Set.of(16L)));
        for (String status : List.of("PENDING", "CANCELLED")) {
            assertEquals(BigDecimal.ZERO.setScale(6), calculateInspectionProgressPercent(
                    List.of(task().setTaskStatus(status)), 0, Set.of(16L)));
            assertTrue(resolver.completedTaskIds(order(), List.of(task().setTaskStatus(status))).isEmpty());
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void wholeOrderTextReferencesWrongCycleTenantOrSubmissionDoNotGrantCoverage() {
        List<Consumer<MesProEdhrNonconformanceReviewDO>> invalid = List.of(
                r -> r.setSourceType("ACTIVE_ORDER").setSourceId(10L).setReviewOpinion("同意事件100让步"),
                r -> r.setSourceType("PQC_RELEASE"), r -> r.setActiveOrderId(11L),
                r -> r.setTenantId(187L), r -> r.setWorkOrderId(21L), r -> r.setSourceId(101L));
        assertInvalid(invalid);
    }

    @Test
    void unclosedReworkedVoidedOrUnsignedDispositionsDoNotCount() {
        List<Consumer<MesProEdhrNonconformanceReviewDO>> invalid = List.of(
                r -> r.setReviewStatus("pending_review"), r -> r.setDisposition("rework"),
                r -> r.setDisposition("void"), r -> r.setVoidedAt(LocalDateTime.now()),
                r -> r.setClosedAt(null), r -> r.setUnfrozenAt(null), r -> r.setQaSignature(null),
                r -> r.setQaUserId(null), r -> r.setReviewMaterialUrl(null),
                r -> r.setReviewOpinion(null), r -> r.setTraceSnapshotJson("{}"),
                r -> r.setQaSignature("电子签名#99"));
        assertInvalid(invalid);
    }

    @Test
    void signedEmptyMaterialListCountsOnlyForTheReviewedSubmission() {
        var review = review().setReviewMaterialUrl("")
                .setReviewMaterialsJson("{\"activeMaterials\":[],\"reviewMaterialEvents\":[]}");
        String hash = MesEdhrQaDispositionAggregateHash.build(review, review.getDisposition(), "", null,
                review.getReviewMaterialsJson(), review.getReviewOpinion(), review.getQaUserId());
        review.setTraceSnapshotJson(review.getTraceSnapshotJson().replace("signed-content-hash", hash));
        when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L), 186L)).thenReturn(List.of(review));
        assertEquals(Set.of(16L), resolver.completedTaskIds(order(), List.of(task())));
        review.setReviewMaterialFileId(12L);
        assertTrue(resolver.completedTaskIds(order(), List.of(task())).isEmpty());
        review.setReviewMaterialFileId(null).setReviewOpinion("签名后修改");
        assertTrue(resolver.completedTaskIds(order(), List.of(task())).isEmpty());
    }

    @Test
    void latestPendingReviewDoesNotReuseEarlierConcession() {
        when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L), 186L))
                .thenReturn(List.of(review().setId(2L).setReviewStatus("pending_review")));
        assertTrue(resolver.completedTaskIds(order(), List.of(task())).isEmpty());
    }

    @Test
    void mismatchedTaskIdentityIsNotEligible() {
        var otherTenantTask = task();
        otherTenantTask.setTenantId(187L);
        for (var task : List.of(otherTenantTask, task().setActiveOrderId(11L),
                task().setRouteVersionId(41L), task().setWorkOrderId(21L), task().setSubmittedEventId(null))) {
            assertTrue(resolver.completedTaskIds(order(), List.of(task)).isEmpty());
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void malformedEvidenceFailsInsteadOfHidingCorruption() {
        when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L), 186L))
                .thenReturn(List.of(review().setTraceSnapshotJson("{invalid")));
        assertThrows(RuntimeException.class, () -> resolver.completedTaskIds(order(), List.of(task())));
    }

    @Test
    void historyShowsSignedDispositionOnlyForItsOwnSubmissionEvenAfterReview() {
        var other = task().setId(17L).setSubmittedEventId(101L);
        for (String disposition : List.of("rework", "void", "concession_release")) {
            var review = review().setDisposition(disposition).setReviewMaterialUrl("")
                    .setReviewMaterialsJson("{\"activeMaterials\":[],\"reviewMaterialEvents\":[]}");
            String hash = MesEdhrQaDispositionAggregateHash.build(review, disposition, "", null,
                    review.getReviewMaterialsJson(), review.getReviewOpinion(), review.getQaUserId());
            review.setTraceSnapshotJson(review.getTraceSnapshotJson().replace("concession_release", disposition)
                    .replace("signed-content-hash", hash));
            if ("void".equals(disposition)) review.setUnfrozenAt(null).setVoidedAt(LocalDateTime.now());
            when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L, 101L), 186L))
                    .thenReturn(List.of(review));
            var tasks = List.of(task().setTaskStatus("CONFIRMED"), other);
            assertEquals(java.util.Map.of(16L, disposition), resolver.closedDispositionsByTaskId(order(), tasks));
            assertTrue(resolver.completedTaskIds(order(), tasks).isEmpty());
            var original = List.of(task(), other);
            assertEquals(java.util.Map.of(16L, disposition), resolver.closedDispositionsByTaskId(order(), original));
            assertEquals("concession_release".equals(disposition) ? Set.of(16L) : Set.of(),
                    resolver.completedTaskIds(order(), original));
            review.setReviewStatus("pending_review");
            assertTrue(resolver.closedDispositionsByTaskId(order(), tasks).isEmpty());
        }
    }

    @Test
    void historyRejectsWrongCycleOrSourceAndMismatchedSignature() {
        for (var invalid : List.of(review().setActiveOrderId(11L), review().setSourceType("PQC_RELEASE"),
                review().setQaSignature(null), review().setDisposition("rework"),
                review().setDisposition("void").setVoidedAt(LocalDateTime.now()))) {
            when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L), 186L)).thenReturn(List.of(invalid));
            assertTrue(resolver.closedDispositionsByTaskId(order(), List.of(task())).isEmpty());
        }
    }

    private void assertInvalid(List<Consumer<MesProEdhrNonconformanceReviewDO>> changes) {
        for (var change : changes) {
            var review = review(); change.accept(review);
            when(mapper.selectLatestBySourceIds("PQC_SUBMISSION", Set.of(100L), 186L)).thenReturn(List.of(review));
            assertTrue(resolver.completedTaskIds(order(), List.of(task())).isEmpty());
        }
    }

    private MesProcessPoolActiveOrderDO order() {
        var order = new MesProcessPoolActiveOrderDO().setId(10L).setWorkOrderId(20L).setRouteId(30L).setRouteVersionId(40L);
        order.setTenantId(186L); return order;
    }

    private MesPqcInspectionTaskDO task() {
        var task = new MesPqcInspectionTaskDO().setId(16L).setActiveOrderId(10L).setWorkOrderId(20L)
                .setRouteId(30L).setRouteVersionId(40L).setSubmittedEventId(100L).setTaskStatus("SUBMITTED");
        task.setTenantId(186L); return task;
    }

    private MesProEdhrNonconformanceReviewDO review() {
        var review = new MesProEdhrNonconformanceReviewDO().setId(1L).setSourceType("PQC_SUBMISSION")
                .setSourceId(100L).setActiveOrderId(10L).setWorkOrderId(20L).setReviewStatus("closed")
                .setDisposition("concession_release").setClosedAt(LocalDateTime.now()).setUnfrozenAt(LocalDateTime.now())
                .setReviewMaterialUrl("/materials/1").setReviewOpinion("批准当前提交让步处置")
                .setQaUserId(50L).setQaSignature("电子签名#60").setTraceSnapshotJson("""
                        {"reviewId":1,"sourceType":"PQC_SUBMISSION","sourceId":100,"disposition":"concession_release",
                         "qaSignatureSnapshotJson":{"actionType":"QA_DISPOSITION","reviewId":1,"qaUserId":50,
                         "disposition":"concession_release","signatureId":60,"aggregateHash":"signed-content-hash"}}
                        """);
        review.setTenantId(186L); return review;
    }
}
