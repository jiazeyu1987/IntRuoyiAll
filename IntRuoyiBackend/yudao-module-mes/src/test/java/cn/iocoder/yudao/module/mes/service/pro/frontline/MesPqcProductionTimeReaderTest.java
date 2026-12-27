package cn.iocoder.yudao.module.mes.service.pro.frontline;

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

    @Test void linkedInspectionOnlyShowsTheNoticeEvenWhenReportWasWithdrawn() {
        first.setProductionEvidence("signed");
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
