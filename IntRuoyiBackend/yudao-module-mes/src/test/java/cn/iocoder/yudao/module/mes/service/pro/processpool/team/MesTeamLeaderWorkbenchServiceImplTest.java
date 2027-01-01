package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageReqVO.View;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageRespVO.Summary;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper.InternalSubmissionRow;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineService;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderWorkbenchServiceImplTest {

    @Mock
    private MesTeamLeaderScopeService scopeService;
    @Mock
    private MesRouteStartProductionLeaderAuthorizationService routeStartAuthorizationService;
    @Mock
    private ProcessPoolTimelineService timelineService;
    @Mock
    private MesActiveOrderHandoffService handoffService;
    @Mock
    private MesProProcessPoolTimelineReadMapper timelineReadMapper;
    @Mock
    private MesSubmissionSignatureIdentityReader signatures;

    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper eventMapper;

    @Test
    void deletesOrphanButRejectsLinkedSubmission() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "eventMapper", eventMapper);
        MesProProcessPoolEventDO event = new MesProProcessPoolEventDO();
        event.setId(91L);
        event.setTenantId(1L);
        event.setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT);
        event.setProcessId(3L);
        ProcessPoolTimelineDetailRespVO detail = new ProcessPoolTimelineDetailRespVO();
        detail.setActualEmployeeUserId(8001L);
        when(timelineService.getTimelineDetail(91L)).thenReturn(detail);
        when(eventMapper.selectByIdForUpdate(91L)).thenReturn(event);
        MesProRouteProcessDO process = new MesProRouteProcessDO();
        process.setProcessId(3L);
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(java.util.List.of(process));
        when(eventMapper.deleteOrphanSubmission(91L, 1L, 7001L)).thenReturn(1, 0);
        service.deleteOrphanSubmission(7001L, 91L);
        assertThrows(ServiceException.class, () -> service.deleteOrphanSubmission(7001L, 91L));
        verify(scopeService, org.mockito.Mockito.times(2)).assertCanAccessEmployee(7001L, "PRODUCTION", 8001L);
    }

    @Test
    void rejectsMissingSubmissionWithoutDeleting() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "eventMapper", eventMapper);
        assertThrows(ServiceException.class, () -> service.deleteOrphanSubmission(7001L, 91L));
        verify(eventMapper, never()).deleteOrphanSubmission(any(), any(), any());
    }

    private MesTeamLeaderWorkbenchServiceImpl service;

    private final cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService internalReporting =
            org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService.class);

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(scopeService.listResponsibleEmployeeIds(7001L,"PRODUCTION")).thenReturn(Set.of(8001L));
        service = new MesTeamLeaderWorkbenchServiceImpl(scopeService, routeStartAuthorizationService, timelineService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", handoffService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "timelineReadMapper", timelineReadMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "submissionSignatureIdentityReader", signatures);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "internalReporting", internalReporting);
        org.mockito.Mockito.lenient().when(internalReporting.isEnabled()).thenReturn(true);
    }

    @Test
    void internalReportsShareHistoryProcessScopeAndIncludeOtherEmployeesAndFinalSteps() {
        var process = new MesProRouteProcessDO();
        process.setProcessId(3L);
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(java.util.List.of(process));
        var page = new Page<InternalSubmissionRow>(2, 2, 4);
        var first = internalRow(101L, 8001L, 1, "压活塞", 1000);
        var last = internalRow(102L, 8002L, 2, "点胶", 970);
        page.setRecords(java.util.List.of(first, last));
        var params = new MesTeamLeaderInternalSubmissionPageReqVO();
        params.setPageSize(2);
        params.setPageNo(2);
        params.setStartDate(LocalDate.of(2026, 7, 1));
        params.setEndDate(LocalDate.of(2026, 7, 31));
        params.setEmployees(List.of("MES_EMPLOYEE_PROFILE:8001", "MES_EMPLOYEE_PROFILE:8002"));
        when(timelineReadMapper.selectInternalSubmissionStats(null, Set.of(3L), params, View.DETAIL))
                .thenReturn(List.of(summary(4, 3960)));
        when(timelineReadMapper.selectInternalSubmissionPage(any(), eq(Set.of(3L)), eq(params))).thenAnswer(call -> {
            Page<?> request = call.getArgument(0);
            assertEquals(2L, request.getCurrent());
            assertEquals(2L, request.getSize());
            return page;
        });
        var result = service.getInternalSubmissionPage(7001L, params);
        assertEquals(4L, result.getTotal());
        assertEquals(BigDecimal.valueOf(3960), result.getSummary().getOutputQuantity());
        var rows = result.getList();
        assertEquals(2, rows.size());
        assertEquals("压活塞", rows.get(0).submission().name());
        assertEquals(false, rows.get(0).submission().lastStep());
        assertEquals("报工人8002", rows.get(1).submission().signerName());
        assertEquals(970, rows.get(1).submission().outputQuantity().intValueExact());
        assertEquals(true, rows.get(1).submission().lastStep());
        assertEquals("B102", rows.get(1).batchCode());
        verify(scopeService, never()).listResponsibleEmployeeIds(7001L, "PRODUCTION");
    }

    private InternalSubmissionRow internalRow(Long id, Long employee, int sequence, String name, int output) {
        var row = new InternalSubmissionRow();
        row.setActiveOrderId(id + 100L);
        row.setWorkOrderCode("WO" + id);
        row.setBatchCode("B" + id);
        row.setProcessName("组装Ⅲ");
        row.setId(id).setProcessId(3L).setActualEmployeeId(employee)
                .setEventType(sequence == 2 ? "PRODUCTION_SUBMIT" : "INTERNAL_SUBMIT")
                .setRawPayload(com.alibaba.fastjson.JSON.toJSONString(java.util.Map.of(
                        "internalProcess", java.util.Map.of("sequence", sequence, "count", 2, "name", name),
                        "outputQuantity", output, "lossQuantity", 0, "inputLosses", java.util.List.of(),
                        "inputLossReasons", java.util.List.of())));
        when(signatures.readInternalSource(row, row.getActiveOrderId())).thenReturn(
                new MesTeamLeaderActiveOrderDetail.SignatureDetail().setSignerName("报工人" + employee).setSignatureId(id));
        return row;
    }

    private Summary summary(long count, int quantity) {
        var summary = new Summary();
        summary.setReportCount(count);
        summary.setOutputQuantity(BigDecimal.valueOf(quantity));
        summary.setLossQuantity(BigDecimal.ZERO);
        return summary;
    }

    @Test
    void internalStepFilterGroupsByEmployeeWithIndependentReportAndGroupCounts() {
        var process = new MesProRouteProcessDO();
        process.setProcessId(3L);
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(List.of(process));
        var query = new MesTeamLeaderInternalSubmissionPageReqVO();
        query.setView(View.EMPLOYEE);
        query.setSteps(List.of("压活塞"));
        query.setStartDate(LocalDate.of(2026, 8, 1));
        query.setEndDate(LocalDate.of(2026, 8, 31));
        query.setPageNo(2);
        query.setPageSize(1);
        when(timelineReadMapper.selectInternalSubmissionStats(null, Set.of(3L), query, View.DETAIL))
                .thenReturn(List.of(summary(6, 1100)));
        var employee = summary(1, 100);
        employee.setEmployeeKey("MES_EMPLOYEE_PROFILE:8002");
        when(timelineReadMapper.selectInternalSubmissionStats(any(Page.class), eq(Set.of(3L)), eq(query), eq(View.EMPLOYEE)))
                .thenAnswer(call -> {
                    Page<?> page = call.getArgument(0);
                    assertEquals(2L, page.getCurrent());
                    assertEquals(1L, page.getSize());
                    page.setTotal(2);
                    return List.of(employee);
                });
        var result = service.getInternalSubmissionPage(7001L, query);
        assertEquals(2L, result.getTotal());
        assertEquals(6L, result.getSummary().getReportCount());
        assertEquals(BigDecimal.valueOf(1100), result.getSummary().getOutputQuantity());
        assertEquals(List.of(employee), result.getGroups());
        verify(timelineReadMapper, never()).selectInternalSubmissionPage(any(), any(), any());
    }

    @Test
    void disabledSettingBlocksInternalReportReads() {
        when(internalReporting.isEnabled()).thenReturn(false);
        assertThrows(ServiceException.class, () -> service.getInternalSubmissionPage(7001L,
                new MesTeamLeaderInternalSubmissionPageReqVO()));
        org.mockito.Mockito.verifyNoInteractions(timelineReadMapper);
    }

    @Test
    void reversedDatesCannotQueryInternalReports() {
        var query = new MesTeamLeaderInternalSubmissionPageReqVO();
        query.setStartDate(LocalDate.of(2026, 8, 1));
        query.setEndDate(LocalDate.of(2026, 7, 31));
        assertThrows(ServiceException.class, () -> service.getInternalSubmissionPage(7001L, query));
        org.mockito.Mockito.verifyNoInteractions(timelineReadMapper);
    }

    @Test
    void noAuthorizedProcessesCannotReadInternalReports() {
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(java.util.List.of());
        var query = new MesTeamLeaderInternalSubmissionPageReqVO();
        query.setIncludeOptions(true);
        var result = service.getInternalSubmissionPage(7001L, query);
        assertEquals(0L, result.getTotal());
        assertEquals(BigDecimal.ZERO, result.getSummary().getOutputQuantity());
        assertEquals(List.of(), result.getOptions());
        org.mockito.Mockito.verifyNoInteractions(timelineReadMapper);
    }

    @Test
    void processDetailRequiresTheSelectedEventInBothResponsibilityAndVisibleRows() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "timelineReadMapper", timelineReadMapper);
        var orders = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderDetailService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "orderDetailService", orders);
        var detail = new ProcessPoolTimelineDetailRespVO();
        detail.setWorkOrderId(81L).setActiveOrderId(11L);
        when(handoffService.listOwnPqcReviewEventIds(7L, 101L, null)).thenReturn(Set.of(101L));
        when(timelineService.getTimelineDetail(101L)).thenReturn(detail);
        var allowed = Set.of(101L, 102L);
        when(handoffService.listOwnPqcReviewEventIds(7L, null, 81L, null, false))
                .thenReturn(Set.of(102L)).thenReturn(allowed);
        assertThrows(ServiceException.class, () -> service.getPqcProcessDetail(7L, 101L, false));
        org.mockito.Mockito.verifyNoInteractions(timelineReadMapper);
        var selected = new ProcessPoolTimelineDetailRespVO.PqcProcessSubmission().setId(101L);
        var other = new ProcessPoolTimelineDetailRespVO.PqcProcessSubmission().setId(102L);
        when(timelineReadMapper.selectPqcProcessSubmissions(101L, 11L, allowed, false))
                .thenReturn(java.util.List.of(other)).thenReturn(java.util.List.of(selected, other));
        assertThrows(ServiceException.class, () -> service.getPqcProcessDetail(7L, 101L, false));
        org.mockito.Mockito.verifyNoInteractions(orders);
        var context = new MesTeamLeaderActiveOrderDetail.PqcOrderContext(java.math.BigDecimal.TEN,
                "B-11", "S", java.util.List.of());
        when(orders.getPqcOrderContext(11L, 81L)).thenReturn(context);
        var result = service.getPqcProcessDetail(7L, 101L, false);
        assertEquals(java.util.List.of(selected, other), result.getPqcProcessSubmissions());
        assertEquals(context, result.getPqcOrderContext());

        detail.setPqcSubmissionGroupId("group-A");
        selected.setOriginalPayloadJson("a");
        other.setOriginalPayloadJson("b");
        var a = new cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineEventReadDO()
                .setId(101L).setOriginalPayloadJson("a").setDisplayedReviewId(0L).setDisplayedRevisionId(0L)
                .setDisplayedReviewRound(0).setDisplayedReviewStatus("PENDING");
        var b = new cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineEventReadDO()
                .setId(102L).setOriginalPayloadJson("b").setDisplayedReviewId(0L).setDisplayedRevisionId(0L)
                .setDisplayedReviewRound(0).setDisplayedReviewStatus("PENDING");
        when(timelineReadMapper.selectPqcSubmissionGroupPayloadsByGroupIds(java.util.List.of("group-A"), true))
                .thenReturn(java.util.List.of(a, b));
        assertEquals(java.util.List.of(101L, 102L), service.getPqcProcessDetail(7L, 101L, false)
                .getExpectedReviews().stream().map(MesSubmissionReviewExpectedContext::getEventId).toList());
        other.setOriginalPayloadJson("changed");
        assertThrows(ServiceException.class, () -> service.getPqcProcessDetail(7L, 101L, false));
        b.setId(103L);
        assertThrows(ServiceException.class, () -> service.getPqcProcessDetail(7L, 101L, false));
    }

    @Test
    void reviewOrderPageUsesCurrentResponsibilityAndAllSubmissionDates() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "timelineReadMapper", timelineReadMapper);
        var req = new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderPageReqVO();
        req.setPageNo(2);
        req.setPageSize(10);
        req.setWorkOrderCode(" WO-81 ");
        when(handoffService.listOwnPqcReviewEventIds(7L, null, null, "WO-81", false)).thenReturn(Set.of(101L, 102L));
        when(timelineReadMapper.selectPqcReviewOrderCount(any(), eq(null))).thenReturn(12L);
        var order = new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderRespVO();
        order.setActiveOrderId(11L);
        when(timelineReadMapper.selectPqcReviewOrderPage(any(), eq(null))).thenReturn(java.util.List.of(order));

        var result = service.getPqcReviewOrderPage(7L, req);

        assertEquals(12L, result.getTotal());
        assertSame(order, result.getList().get(0));
        var captor = ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelinePageReqVO.class);
        verify(timelineReadMapper).selectPqcReviewOrderPage(captor.capture(), eq(null));
        var query = captor.getValue();
        assertEquals(Set.of(101L, 102L), query.getEventIds());
        assertEquals("CURRENT", query.getPqcFormView());
        assertEquals("PENDING", query.getSubmissionReviewStatus());
        assertEquals("WO-81", query.getWorkOrderCode());
        assertEquals(2, query.getPageNo());
        assertEquals(10, query.getPageSize());
        assertNull(query.getSubmitDate());
        assertNull(query.getSubmittedAtStart());
        assertNull(query.getSubmittedAtEnd());
        org.mockito.Mockito.verifyNoInteractions(timelineService);
    }

    @Test
    void reviewOrderPageDoesNotQueryOutsideCurrentResponsibility() {
        var req = new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderPageReqVO();
        when(handoffService.listOwnPqcReviewEventIds(7L, null, null, null, false)).thenReturn(Set.of());
        assertEquals(0L, service.getPqcReviewOrderPage(7L, req).getTotal());
        org.mockito.Mockito.verifyNoInteractions(timelineReadMapper);
    }

    @Test
    void selectedActiveOrderRemainsAnExactFilterWithinAuthorizedEvents() {
        var req = new MesTeamLeaderSubmissionPageReqVO();
        req.setWorkOrderId(81L);
        req.setActiveOrderId(11L);
        when(handoffService.listOwnPqcReviewEventIds(7L, null, 81L, null, false)).thenReturn(Set.of(101L));
        when(timelineService.getTimelinePage(req)).thenReturn(PageResult.empty());
        service.getSubmissionPage(7L, "PQC", req);
        assertEquals(11L, req.getActiveOrderId());
        assertEquals(Set.of(101L), req.getEventIds());
        verify(timelineService).getTimelinePage(req);
    }

    @Test
    void shouldRestrictPqcLeaderManagementPageToPqcInspectionEvents() {
        when(handoffService.listOwnPqcReviewEventIds(7001L, null, 8101L, "WO-8101", false)).thenReturn(Set.of(9001L, 9002L));
        when(timelineService.getTimelinePage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageResult<ProcessPoolTimelineEventRespVO>(java.util.List.of(), 0L));
        MesTeamLeaderSubmissionPageReqVO reqVO = new MesTeamLeaderSubmissionPageReqVO()
                .setLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC);
        reqVO.setWorkOrderId(8101L);
        reqVO.setWorkOrderCode("WO-8101");

        service.getSubmissionPage(7001L, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC, reqVO);

        ArgumentCaptor<MesTeamLeaderSubmissionPageReqVO> captor =
                ArgumentCaptor.forClass(MesTeamLeaderSubmissionPageReqVO.class);
        verify(timelineService).getTimelinePage(captor.capture());
        assertEquals(Set.of(9001L, 9002L), captor.getValue().getEventIds());
        assertEquals("CURRENT", captor.getValue().getPqcFormView());
        verify(handoffService).listOwnPqcReviewEventIds(7001L, null, 8101L, "WO-8101", false);
        assertNull(captor.getValue().getEmployeeUserIds());
        assertEquals(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION, captor.getValue().getEventType());
        org.mockito.Mockito.verifyNoInteractions(scopeService);
    }

    @Test
    void shouldKeepHistoricalPqcResponsibilitiesForExplicitReadOnlyHistory() {
        var req = new MesTeamLeaderSubmissionPageReqVO();
        req.setPqcFormView("HISTORY");
        req.setSubmissionReviewStatus("APPROVED");
        when(handoffService.listOwnPqcReviewEventIds(7001L, null, null, null, true)).thenReturn(Set.of(101L));
        when(timelineService.getTimelinePage(req)).thenReturn(PageResult.empty());

        service.getSubmissionPage(7001L, "PQC", req);

        verify(timelineService).getTimelinePage(req);
        assertEquals(Set.of(101L), req.getEventIds());
        assertEquals("HISTORY", req.getPqcFormView());
        assertEquals("APPROVED", req.getSubmissionReviewStatus());
    }

    @Test
    void shouldRestrictProductionWorkbenchToProductionReportsAndKeepAllocationView() {
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L))
                .thenReturn(java.util.List.of(
                        MesProRouteProcessDO.builder().id(9101L).processId(8101L).build(),
                        MesProRouteProcessDO.builder().id(9102L).processId(8102L).build()));
        when(timelineService.getTimelinePage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageResult<ProcessPoolTimelineEventRespVO>(java.util.List.of(), 0L));
        MesTeamLeaderSubmissionPageReqVO reqVO = new MesTeamLeaderSubmissionPageReqVO()
                .setLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION);
        reqVO.setAllocationView("WORKBENCH");

        service.getSubmissionPage(7001L, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION, reqVO);

        ArgumentCaptor<MesTeamLeaderSubmissionPageReqVO> captor =
                ArgumentCaptor.forClass(MesTeamLeaderSubmissionPageReqVO.class);
        verify(timelineService).getTimelinePage(captor.capture());
        assertEquals(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT, captor.getValue().getEventType());
        assertEquals(Boolean.TRUE, captor.getValue().getRequirePositiveOutputQuantity());
        assertEquals("WORKBENCH", captor.getValue().getAllocationView());
        assertEquals(Set.of(8101L, 8102L), captor.getValue().getProcessIds());
        assertNull(captor.getValue().getRouteProcessIds());
        assertEquals(Set.of(8001L), captor.getValue().getEmployeeUserIds());
    }

    @Test
    void shouldKeepHistoricalProductionReportVisibleAfterEmployeeBindingIsRemoved() {
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L))
                .thenReturn(java.util.List.of(MesProRouteProcessDO.builder().id(928611L).processId(922987L).build()));
        when(timelineService.getTimelinePage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageResult<ProcessPoolTimelineEventRespVO>(java.util.List.of(), 0L));
        MesTeamLeaderSubmissionPageReqVO reqVO = new MesTeamLeaderSubmissionPageReqVO()
                .setLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION);
        reqVO.setAllocationView("HISTORY");

        service.getSubmissionPage(7001L, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION, reqVO);

        ArgumentCaptor<MesTeamLeaderSubmissionPageReqVO> captor =
                ArgumentCaptor.forClass(MesTeamLeaderSubmissionPageReqVO.class);
        verify(timelineService).getTimelinePage(captor.capture());
        assertEquals(Set.of(922987L), captor.getValue().getProcessIds());
        assertNull(captor.getValue().getRouteProcessIds());
        assertEquals(Boolean.TRUE, captor.getValue().getRequirePositiveOutputQuantity());
        assertEquals(null, captor.getValue().getEmployeeUserIds());
    }

    @Test
    void shouldKeepOldRouteProcessReportReadableAfterPublishedProcessIdsChange() {
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(java.util.List.of(
                MesProRouteProcessDO.builder().id(9902L).processId(8101L).build()));
        ProcessPoolTimelineDetailRespVO oldReport = new ProcessPoolTimelineDetailRespVO();
        oldReport.setId(282240L).setRouteProcessId(9101L).setProcessId(8101L);
        when(timelineService.getTimelineDetail(282240L)).thenReturn(oldReport);

        assertSame(oldReport, service.getSubmissionDetail(7001L,
                MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION, 282240L));
        assertEquals(9101L, oldReport.getRouteProcessId());
        verify(scopeService, never()).assertCanAccessEmployee(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldRejectDifferentProcessEvenWhenRouteProcessIdMatchesCurrentAuthorization() {
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(java.util.List.of(
                MesProRouteProcessDO.builder().id(9101L).processId(8101L).build()));
        ProcessPoolTimelineDetailRespVO outsideReport = new ProcessPoolTimelineDetailRespVO();
        outsideReport.setId(282241L).setRouteProcessId(9101L).setProcessId(8102L);
        when(timelineService.getTimelineDetail(282241L)).thenReturn(outsideReport);

        assertThrows(ServiceException.class, () -> service.getSubmissionDetail(7001L,
                MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION, 282241L));
    }

    @Test
    void shouldNotReadUnrestrictedTimelineWhenStartScopeIsEmpty() {
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(java.util.List.of());
        MesTeamLeaderSubmissionPageReqVO reqVO = new MesTeamLeaderSubmissionPageReqVO()
                .setLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION);

        assertEquals(0L, service.getSubmissionPage(7001L,
                MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION, reqVO).getTotal());
        verify(timelineService, never()).getTimelinePage(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldReplaceCallerSuppliedScopesWithAuthorizedSharedProcessScope() {
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(7001L)).thenReturn(java.util.List.of(
                MesProRouteProcessDO.builder().id(9902L).processId(8101L).build()));
        when(timelineService.getTimelinePage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(PageResult.empty());
        MesTeamLeaderSubmissionPageReqVO reqVO = new MesTeamLeaderSubmissionPageReqVO()
                .setLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION);
        reqVO.setProcessIds(Set.of(9999L));
        reqVO.setRouteProcessIds(Set.of(9101L));
        reqVO.setEventIds(Set.of(9999L));

        service.getSubmissionPage(7001L, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION, reqVO);

        assertEquals(Set.of(8101L), reqVO.getProcessIds());
        assertNull(reqVO.getRouteProcessIds());
        assertNull(reqVO.getEventIds());
    }

    @Test
    void shouldReadPqcDetailFromFrozenResponsibilityWithoutCurrentEmployeeScope() {
        ProcessPoolTimelineDetailRespVO detail = new ProcessPoolTimelineDetailRespVO();
        detail.setId(282242L).setActualEmployeeUserId(8001L);
        when(timelineService.getTimelineDetail(282242L)).thenReturn(detail);
        when(handoffService.listOwnPqcReviewEventIds(eq(7001L), any(), any())).thenReturn(Set.of(282242L));

        assertSame(detail, service.getSubmissionDetail(7001L,
                MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC, 282242L));
        org.mockito.Mockito.verifyNoInteractions(scopeService);
        verify(routeStartAuthorizationService, never()).listAuthorizedRouteProcesses(
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldOverrideClientEventScopeAndRetainOnlyOptionalEmployeeFilter() {
        when(handoffService.listOwnPqcReviewEventIds(eq(7001L), any(), any(), any(), eq(false))).thenReturn(Set.of(282242L));
        when(timelineService.getTimelinePage(org.mockito.ArgumentMatchers.any())).thenReturn(PageResult.empty());
        var req = new MesTeamLeaderSubmissionPageReqVO().setLeaderType("PQC");
        req.setEventIds(Set.of(999L)); req.setEmployeeUserIds(Set.of(888L)); req.setEmployeeUserId(8001L);
        service.getSubmissionPage(7001L, "PQC", req);
        assertEquals(Set.of(282242L), req.getEventIds());
        assertNull(req.getEmployeeUserIds()); assertEquals(8001L, req.getEmployeeUserId());
        org.mockito.Mockito.verifyNoInteractions(scopeService);
    }

    @Test
    void shouldNotQueryTimelineOrDetailWithoutFrozenPqcResponsibility() {
        when(handoffService.listOwnPqcReviewEventIds(eq(7001L), any(), any(), any(), eq(false))).thenReturn(Set.of());
        assertEquals(0L, service.getSubmissionPage(7001L, "PQC", new MesTeamLeaderSubmissionPageReqVO()).getTotal());
        assertThrows(ServiceException.class, () -> service.getSubmissionDetail(7001L, "PQC", 282242L));
        org.mockito.Mockito.verifyNoInteractions(timelineService, scopeService);
    }
}
