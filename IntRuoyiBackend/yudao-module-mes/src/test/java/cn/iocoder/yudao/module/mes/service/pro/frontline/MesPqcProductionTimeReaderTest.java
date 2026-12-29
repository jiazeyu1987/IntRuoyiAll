package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO.PqcTaskOption;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesPqcProductionTimeReaderTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 23);
    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshots = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
    private final MesProcessPoolReportAllocationMapper allocations = mock(MesProcessPoolReportAllocationMapper.class);
    private final MesProcessPoolSubmissionReviewMapper reviews = mock(MesProcessPoolSubmissionReviewMapper.class);
    private final MesProProcessPoolEventMapper events = mock(MesProProcessPoolEventMapper.class);
    private final MesPqcProductionTimeReader reader = new MesPqcProductionTimeReader(snapshots, allocations, reviews, events);
    private final MesFrontlinePqcProcessRespVO process = new MesFrontlinePqcProcessRespVO();
    private final PqcTaskOption first = new PqcTaskOption();
    private final PqcTaskOption second = new PqcTaskOption();

    @BeforeEach
    void prepare() {
        when(snapshots.selectListByActiveOrderId(1L)).thenReturn(List.of(step(2L)));
        first.setDailyProductionQuantity(5000L);
        first.setBusinessDate(DAY);
        second.setDailyProductionQuantity(5000L);
        second.setBusinessDate(DAY.plusDays(1));
        process.setQaProcessName("组装I");
        process.setPqcTaskOptions(List.of(first, second));
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO step(long node) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(1L)
                .routeProcessId(node).processId(3L).processNameSnapshot("组装Ⅰ工序").build();
    }

    private MesProcessPoolReportAllocationDO allocation(long id) {
        return MesProcessPoolReportAllocationDO.builder().activeOrderId(1L).routeProcessId(2L)
                .processId(3L).eventId(id).reviewId(id + 10).build();
    }

    private MesProcessPoolSubmissionReviewDO approval(long id) {
        return MesProcessPoolSubmissionReviewDO.builder().id(id + 10).eventId(id).reviewStatus("APPROVED")
                .leaderType("PRODUCTION").reviewedAt(DAY.atTime(19, 0)).reviewSignatureId(44L)
                .reviewSignatureUserId(55L).reviewSignatureSnapshotJson("{}").build();
    }

    private MesProProcessPoolEventDO report(long id, int hour) {
        return MesProProcessPoolEventDO.builder().id(id).routeProcessId(2L).processId(3L)
                .serverSubmitTime(DAY.atTime(hour, 0)).build();
    }

    @Test void noReportAndPendingReviewWarnWithoutChangingTaskIdentity() {
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertNull(first.getRouteProcessId());
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4).setReviewStatus("PENDING")));
        reader.apply(1L, List.of(process));
        assertTrue(second.isProductionTimeWarning());
        verifyNoInteractions(events);
    }

    @Test void approvedEventsUseLastSubmissionOfThatDayNotReviewTimeOrOtherDates() {
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4), allocation(5)));
        when(reviews.selectBatchIds(List.of(14L, 15L))).thenReturn(List.of(approval(4), approval(5)));
        when(events.selectProductionSubmitsByIds(List.of(4L, 5L))).thenReturn(List.of(report(5, 15), report(4, 9)));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        assertTrue(second.isProductionTimeWarning());
        first.setSubmittedAt(DAY.atTime(14, 59));
        second.setDailyProductionQuantity(null);
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertFalse(second.isProductionTimeWarning());
        first.setSubmittedAt(DAY.atTime(16, 0));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
    }

    @Test void compareBothActualTimesWithoutChangingSignatureTimeOrBinding() {
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4)));
        when(events.selectProductionSubmitsByIds(List.of(4L))).thenReturn(List.of(report(4, 12)));
        first.setSubmittedAt(DAY.atTime(15, 0));
        first.setSubmittedEventId(6L);
        var production = new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(10, 0));
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(production,
                new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.minusDays(1).atTime(20, 0))));
        reader.apply(1L, List.of(process));
        verify(events).selectCompletionTimes(java.util.Set.of(4L, 6L));
        assertTrue(first.isProductionTimeWarning());
        assertEquals(DAY.atTime(15, 0), first.getSubmittedAt());
        assertNull(first.getRouteProcessId());
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(production,
                new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.atTime(10, 0))));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(
                new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.minusDays(1).atTime(10, 0))));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
    }

    @Test void approvalKeepsEarlyUndatedSignaturesRedEvenWhenSignedAfterProduction() {
        first.setDailyProductionQuantity(null);
        first.setTaskStatus("SUBMITTED");
        first.setSubmittedEventId(6L);
        first.setSubmittedAt(DAY.atTime(18, 35, 10));
        second.setDailyProductionQuantity(null);
        second.setTaskStatus("CONFIRMED");
        second.setSubmittedEventId(7L);
        second.setSubmittedAt(DAY.atTime(18, 35, 51));
        var early = new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.atTime(17, 55));
        var onTime = new MesProProcessPoolEventMapper.CompletionTime(7L, DAY.atTime(18, 33));
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(early, onTime));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertTrue(second.isProductionTimeWarning());

        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4)));
        when(events.selectProductionSubmitsByIds(List.of(4L))).thenReturn(List.of(report(4, 19)));
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(early, onTime,
                new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(18, 32, 1))));
        first.setProductionTimeWarning(false); // 重新加载的任务没有本地颜色状态。
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertFalse(second.isProductionTimeWarning());
        assertEquals(DAY.atTime(18, 35, 10), first.getSubmittedAt());
        assertEquals("SUBMITTED", first.getTaskStatus());
        assertEquals("CONFIRMED", second.getTaskStatus());
    }

    private String signedReports() {
        return JsonUtils.toJsonString(new MesPqcDailyProduction.Evidence("2", List.of("2"), List.of(
                new MesPqcDailyProduction.Line("4", "24", "14", "5000"),
                new MesPqcDailyProduction.Line("5", "25", "15", "2013"))));
    }

    @Test void dailySignaturesUseLatestLinkedActualTimeEvenWhenInspectionHasAnotherName() {
        process.setQaProcessName("外观首检");
        first.setDailyProductionQuantity(7013L);
        first.setTaskStatus("SUBMITTED");
        first.setSubmittedEventId(6L);
        first.setSubmittedAt(DAY.atTime(18, 38, 27));
        first.setProductionEvidence(signedReports());
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4), allocation(5), allocation(8)));
        when(reviews.selectBatchIds(List.of(14L, 15L, 18L))).thenReturn(List.of(approval(4), approval(5), approval(8)));
        when(events.selectProductionSubmitsByIds(List.of(4L, 5L, 8L))).thenReturn(List.of(report(4, 19), report(5, 19), report(8, 20)));
        var later = new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(18, 33, 9));
        var earlier = new MesProProcessPoolEventMapper.CompletionTime(5L, DAY.atTime(17, 30));
        var unrelated = new MesProProcessPoolEventMapper.CompletionTime(8L, DAY.atTime(19, 50));
        for (var time : List.of(DAY.minusDays(1).atTime(20, 15), DAY.atTime(17, 55), later.completedAt())) {
            when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(earlier, later, unrelated,
                    new MesProProcessPoolEventMapper.CompletionTime(6L, time)));
            reader.apply(1L, List.of(process));
            assertEquals(time.isBefore(later.completedAt()), first.isProductionTimeWarning());
            assertEquals(DAY.atTime(18, 38, 27), first.getSubmittedAt());
            assertEquals(signedReports(), first.getProductionEvidence());
        }
    }

    @Test void dailyInspectionWithoutBackdatingUsesSubmissionButMissingProductionTimeCannotSupplyADay() {
        first.setSubmittedEventId(6L);
        first.setSubmittedAt(DAY.atTime(17, 55));
        first.setProductionEvidence(signedReports());
        first.setProductionNotice("生产日期待核对");
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4), allocation(5)));
        when(reviews.selectBatchIds(List.of(14L, 15L))).thenReturn(List.of(approval(4), approval(5)));
        when(events.selectProductionSubmitsByIds(List.of(4L, 5L))).thenReturn(List.of(report(4, 18), report(5, 19)));
        var previous = new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(17, 0));
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(previous));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        assertEquals("生产日期待核对", first.getProductionNotice());

        first.setProductionNotice(null);
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(previous,
                new MesProProcessPoolEventMapper.CompletionTime(5L, DAY.atTime(18, 0))));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertEquals(DAY.atTime(17, 55), first.getSubmittedAt());
    }

    @Test void linkedInspectionOnlyShowsTheNoticeEvenWhenReportWasWithdrawn() {
        first.setProductionEvidence(signedReports());
        first.setProductionNotice("生产已撤回");
        first.setSubmittedAt(DAY.atTime(10, 0));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        assertEquals("生产已撤回", first.getProductionNotice());
        assertTrue(second.isProductionTimeWarning());
    }

    @Test void otherStepsCannotClearTheWarning() {
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4)));
        when(events.selectProductionSubmitsByIds(List.of(4L))).thenReturn(List.of(report(4, 9).setRouteProcessId(7L)));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
    }

    @Test void unknownAndAmbiguousNamesKeepNormalColor() {
        process.setQaProcessName("组装Ⅱ");
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        process.setQaProcessName("组装I");
        when(snapshots.selectListByActiveOrderId(1L)).thenReturn(List.of(step(2L), step(7L)));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
    }
}
