package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesPqcProductionMappingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesPqcProductionMappingMapper;
import cn.iocoder.yudao.module.mes.service.pro.route.MesPqcProductionMappingService.Binding;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesPqcDailyProductionTest {
    private final MesPqcProductionMappingMapper configs = mock(MesPqcProductionMappingMapper.class);
    private final MesProcessPoolReportAllocationMapper allocations = mock(MesProcessPoolReportAllocationMapper.class);
    private final MesProcessPoolSubmissionReviewMapper reviews = mock(MesProcessPoolSubmissionReviewMapper.class);
    private final MesProProcessPoolEventMapper events = mock(MesProProcessPoolEventMapper.class);
    private final MesPqcDailyProduction reader = new MesPqcDailyProduction(configs, allocations, reviews, events);
    private final LocalDate first = LocalDate.of(2026, 12, 26);
    private final Binding binding = new Binding("9", List.of("41", "42"), "42");

    private void setupReports(boolean missingTime) {
        var rows = new ArrayList<MesProcessPoolReportAllocationDO>();
        var approvals = new ArrayList<MesProcessPoolSubmissionReviewDO>();
        var submits = new ArrayList<MesProProcessPoolEventDO>();
        var days = new ArrayList<MesProProcessPoolEventMapper.ReportDay>();
        long[] amounts = {5000, 3000, 4000, 5000, 123};
        for (int i=0; i<amounts.length; i++) {
            long step = i == 0 ? 41L : 42L;
            rows.add(MesProcessPoolReportAllocationDO.builder().activeOrderId(8L).id(10L+i).eventId(20L+i)
                    .reviewId(30L+i).processId(4L).routeProcessId(step).allocatedQuantity(BigDecimal.valueOf(amounts[i])).build());
            approvals.add(MesProcessPoolSubmissionReviewDO.builder().id(30L+i).eventId(20L+i).leaderType("PRODUCTION")
                    .reviewStatus(i==4 ? "REJECTED" : "APPROVED").reviewedAt(first.plusDays(1).atStartOfDay())
                    .reviewSignatureId(99L).reviewSignatureUserId(1L).reviewSignatureSnapshotJson("{}").build());
            if (i==4) continue;
            submits.add(MesProProcessPoolEventDO.builder().id(20L+i).routeProcessId(step).processId(4L)
                    .serverSubmitTime(first.plusDays(1).atStartOfDay()).build());
            if (!missingTime || i!=1) days.add(new MesProProcessPoolEventMapper.ReportDay(20L+i, i==3 ? first.plusDays(1) : first));
        }
        when(allocations.selectListByActiveOrderIds(List.of(8L))).thenReturn(rows);
        when(reviews.selectBatchIds(List.of(30L,31L,32L,33L,34L))).thenReturn(approvals);
        var ids = List.of(20L,21L,22L,23L);
        when(events.selectProductionSubmitsByIds(ids)).thenReturn(submits);
        when(events.selectReportDays(ids)).thenReturn(days);
    }

    @Test void approvedAssignedQuantitiesByActualDayAndSelectedStepOnly() {
        setupReports(false);
        var days = reader.reports(8L).days(binding);
        assertEquals(7000, days.get(first).quantity());
        assertEquals(5000, days.get(first.plusDays(1)).quantity());
        assertThrows(ServiceException.class, () -> MesPqcDailyProduction.require(days, first, 12000L));
        assertThrows(ServiceException.class, () -> MesPqcDailyProduction.require(days, first.plusDays(2), 1L));
    }

    @Test void missingTimeDoesNotUseServerSubmitDayOrPartialTotals() {
        setupReports(true);
        var reports = reader.reports(8L);
        assertTrue(reports.undated().contains("42"));
        assertTrue(reports.days(binding).isEmpty());
    }

    @Test void inProcessOrderOnlyUsesItsOwnVersionsForDisplayAndDailySave() {
        setupReports(false);
        var active = MesProcessPoolActiveOrderDO.builder().id(8L).routeVersionId(19L).build();
        var task = MesPqcInspectionTaskDO.builder().activeOrderId(8L).routeVersionId(19L)
                .regulationVersionId(21L).qaProcessId(9L).build();
        var mapped = new MesPqcProductionMappingDO();
        mapped.setBindingsJson(JsonUtils.toJsonString(List.of(binding)));
        when(configs.latest(22L, 21L)).thenReturn(mapped);
        var before = new MesFrontlinePqcProcessRespVO();
        before.setRegulationVersionId(21L);
        before.setQaProcessId(9L);
        before.setPqcTaskOptions(List.of());
        reader.apply(active, List.of(before));
        assertTrue(before.getProductionProblem().contains("在制工单"));
        assertTrue(before.getProductionDays().isEmpty());
        assertThrows(ServiceException.class, () -> reader.requireDays(task));

        when(configs.latest(19L, 21L)).thenReturn(mapped);
        var refreshed = new MesFrontlinePqcProcessRespVO();
        refreshed.setRegulationVersionId(21L);
        refreshed.setQaProcessId(9L);
        refreshed.setPqcTaskOptions(List.of());
        reader.apply(active, List.of(refreshed));
        assertNull(refreshed.getProductionProblem());
        assertEquals(List.of(7000L, 5000L), refreshed.getProductionDays().stream()
                .map(MesPqcDailyProduction.Day::quantity).toList());
        assertEquals(refreshed.getProductionDays(), List.copyOf(reader.requireDays(task).values()));
        verify(configs, never()).latest(22L, 21L);
    }

    @Test void signedSourceSurvivesMappingChangeWhilePendingReadsNewSource() {
        setupReports(false);
        var saved = reader.reports(8L).days(binding).get(first);
        var config = new MesPqcProductionMappingDO();
        config.setBindingsJson(JsonUtils.toJsonString(List.of(new Binding("9", List.of("41"), "41"))));
        when(configs.latest(11L, 21L)).thenReturn(config);
        var process = new MesFrontlinePqcProcessRespVO();
        process.setRegulationVersionId(21L);
        process.setQaProcessId(9L);
        var signed = new MesFrontlinePqcProcessRespVO.PqcTaskOption();
        signed.setTaskStatus("CONFIRMED");
        signed.setDailyProductionQuantity(7000L);
        signed.setBusinessDate(first);
        signed.setProductionEvidence(saved.evidence());
        var pending = new MesFrontlinePqcProcessRespVO.PqcTaskOption();
        pending.setTaskStatus("PENDING");
        pending.setDailyProductionQuantity(7000L);
        pending.setBusinessDate(first);
        process.setPqcTaskOptions(List.of(signed, pending));
        reader.apply(MesProcessPoolActiveOrderDO.builder().id(8L).routeVersionId(11L).build(), List.of(process));
        assertEquals(5000L, pending.getReportedDailyQuantity());
        assertEquals(7000L, signed.getDailyProductionQuantity());
        assertNull(signed.getProductionNotice());
        assertEquals(saved.evidence(), signed.getProductionEvidence());
    }

    @Test void changeSummaryDistinguishesReplacementAdditionAndWithdrawal() {
        var a = new MesPqcDailyProduction.Line("1", "2", "3", "5000");
        var b = new MesPqcDailyProduction.Line("2", "5", "6", "1000");
        var c = new MesPqcDailyProduction.Line("1", "7", "8", "4800");
        assertNull(reader.notice(List.of(a), List.of(a)));
        assertEquals("生产已补报", reader.notice(List.of(a), List.of(a,b)));
        assertEquals("生产已更正", reader.notice(List.of(a), List.of(c)));
        when(reviews.selectLatestByEventId(1L)).thenReturn(MesProcessPoolSubmissionReviewDO.builder()
                .leaderType("PRODUCTION").reviewStatus("REJECTED").supersededReviewId(3L).build());
        assertEquals("生产已撤回", reader.notice(List.of(a), List.of()));
    }
}
