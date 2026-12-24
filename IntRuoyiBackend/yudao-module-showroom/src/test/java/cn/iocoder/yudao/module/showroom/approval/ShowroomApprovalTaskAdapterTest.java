package cn.iocoder.yudao.module.showroom.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskCapability;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskViewType;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskQueryContext;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskSummary;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskTimelineEntry;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskTimelineQueryContext;
import cn.iocoder.yudao.module.showroom.workflow.model.ShowroomApprovalSignatureRecord;
import cn.iocoder.yudao.module.showroom.workflow.model.ShowroomChangeRequest;
import cn.iocoder.yudao.module.showroom.workflow.model.ShowroomChangeRequestItem;
import cn.iocoder.yudao.module.showroom.workflow.service.ShowroomPersistentWorkflowService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShowroomApprovalTaskAdapterTest {

    @Mock
    private ShowroomPersistentWorkflowService workflowService;
    @Mock
    private cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomApprovalQueryMapper approvalQueries;
    @InjectMocks
    private ShowroomApprovalTaskAdapter adapter;

    @org.junit.jupiter.api.BeforeEach
    void injectCandidateQuery() {
        org.springframework.test.util.ReflectionTestUtils.setField(adapter, "approvalQueries", approvalQueries);
    }

    @Test
    void pageTodoMapsPendingReviewerChangeRequestsToUnifiedSummary() {
        ShowroomChangeRequest request = new ShowroomChangeRequest(9001L, "PRODUCT", 7001L,
                8001L, "showroom", "MANUAL", "PENDING_SUPERVISOR_REVIEW",
                501L, 60L, 100L, 200L, null,
                List.of(new ShowroomChangeRequestItem("name_cn", "{\"value\":\"旧名称\"}",
                        "{\"value\":\"新名称\"}")));
        stubPaged(request);

        PageResult<ApprovalTaskSummary> page = adapter.page(ApprovalTaskQueryContext.of(100L,
                ApprovalTaskViewType.TODO, ApprovalModuleCode.SHOWROOM, null, 1, 10));

        assertEquals(1L, page.getTotal());
        ApprovalTaskSummary summary = page.getList().get(0);
        assertEquals("SHOWROOM:SHOWROOM_CHANGE_REQUEST:9001", summary.getId());
        assertEquals(ApprovalModuleCode.SHOWROOM, summary.getModuleCode());
        assertEquals("SHOWROOM_CHANGE_REQUEST", summary.getSourceTaskType());
        assertEquals("9001", summary.getSourceTaskId());
        assertEquals("展厅内容变更 #9001", summary.getBusinessTitle());
        assertEquals("PENDING_SUPERVISOR_REVIEW", summary.getBusinessStatus());
        assertEquals("主管审核", summary.getCurrentNodeName());
        assertEquals(Boolean.TRUE, summary.getRequiresSignature());
        assertEquals("/showroom/approval", summary.getDetailRoute());
        assertEquals("9001", summary.getDetailQuery().get("changeRequestId"));
        assertTrue(summary.getAvailableActions().contains("PROCESS_IN_MODULE"));
        assertTrue(summary.getCapabilities().contains(ApprovalTaskCapability.SIGNATURE_AUTHORIZATION));
        assertTrue(summary.getCapabilities().contains(ApprovalTaskCapability.EVIDENCE_LEDGER));

        verify(workflowService, org.mockito.Mockito.never()).getApprovalDetail(org.mockito.ArgumentMatchers.any());
        verify(approvalQueries).window(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void pageTodoUsesGlobalPendingApprovalsWhenGlobalViewEnabled() {
        ShowroomChangeRequest request = new ShowroomChangeRequest(9002L, "PRODUCT", 7002L,
                8002L, "showroom", "MANUAL", "PENDING_GAOXIN_APPROVAL",
                501L, 60L, 100L, 200L, null, List.of());
        stubPaged(request);

        PageResult<ApprovalTaskSummary> page = adapter.page(ApprovalTaskQueryContext.of(100L,
                ApprovalTaskViewType.TODO, ApprovalModuleCode.SHOWROOM, null, 1, 10, true));

        assertEquals(1L, page.getTotal());
        assertEquals("SHOWROOM:SHOWROOM_CHANGE_REQUEST:9002", page.getList().get(0).getId());
    }

    @Test
    void missingProductDoesNotPreventReadingApprovalSummaryAndTimeline() {
        var requests = org.mockito.Mockito.mock(cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomChangeRequestMapper.class);
        var items = org.mockito.Mockito.mock(cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomChangeRequestItemMapper.class);
        var signatures = org.mockito.Mockito.mock(cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomChangeRequestSignatureMapper.class);
        var audits = org.mockito.Mockito.mock(cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomVersionAuditMapper.class);
        var content = org.mockito.Mockito.mock(cn.iocoder.yudao.module.showroom.content.service.ShowroomPersistentContentService.class);
        var row = cn.iocoder.yudao.module.showroom.dal.dataobject.workflow.ShowroomChangeRequestDO.builder()
                .targetType("PRODUCT").targetId(7001L).targetRevisionId(8001L)
                .status("PENDING_SUPERVISOR_REVIEW").submittedBy(501L).supervisorUserId(100L).build();
        row.setId(9001L);
        when(requests.selectById(9001L)).thenReturn(row);
        when(content.getProduct(7001L)).thenThrow(new IllegalStateException("SHOWROOM_TARGET_NOT_FOUND: product not found"));
        var service = new ShowroomPersistentWorkflowService(requests, items, signatures, audits, content);
        var failure = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> service.getApprovalDetail(9001L));
        assertEquals("SHOWROOM_TARGET_NOT_FOUND: product not found", failure.getMessage());
        var realAdapter = new ShowroomApprovalTaskAdapter(service);
        org.springframework.test.util.ReflectionTestUtils.setField(realAdapter, "approvalQueries", approvalQueries);
        when(approvalQueries.query(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX<>());
        when(approvalQueries.count(org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        when(approvalQueries.window(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(9001L));

        var page = realAdapter.page(ApprovalTaskQueryContext.of(100L,
                ApprovalTaskViewType.TODO, ApprovalModuleCode.SHOWROOM, null, 1, 20));
        assertEquals(1L, page.getTotal());
        assertEquals("9001", page.getList().get(0).getSourceTaskId());
        var timeline = realAdapter.listTimeline(ApprovalTaskTimelineQueryContext.of(100L,
                ApprovalModuleCode.SHOWROOM, "SHOWROOM_CHANGE_REQUEST", "9001", "9001", null));
        assertEquals("SUBMITTED", timeline.get(0).getAction());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> realAdapter.listTimeline(ApprovalTaskTimelineQueryContext.of(999L,
                        ApprovalModuleCode.SHOWROOM, "SHOWROOM_CHANGE_REQUEST", "9001", "9001", null)));
        verify(content, org.mockito.Mockito.times(1)).getProduct(7001L);
    }

    @Test
    void getCapabilitiesAdvertiseTimelineAfterShowroomUnifiedPlatformAdapterLands() {
        assertTrue(adapter.getCapabilities().contains(ApprovalTaskCapability.TIMELINE));
    }

    @Test
    void listTimelineMapsRealShowroomWorkflowAndSignatureRecordsToUnifiedTimeline() {
        Instant submittedAt = Instant.parse("2026-06-23T10:00:00Z");
        Instant supervisorSignedAt = Instant.parse("2026-06-23T10:30:00Z");
        ShowroomChangeRequest request = new ShowroomChangeRequest(9001L, "PRODUCT", 7001L,
                8001L, "showroom", "CONTENT_UPDATE", "MANUAL", "PENDING_GAOXIN_APPROVAL",
                "pi-showroom-9001", 501L, 60L, submittedAt, 100L, 60L, supervisorSignedAt,
                200L, null, null, null,
                List.of(new ShowroomChangeRequestItem("name_cn", "{\"value\":\"旧名称\"}",
                        "{\"value\":\"新名称\"}")));
        ShowroomApprovalSignatureRecord supervisorSignature = new ShowroomApprovalSignatureRecord(
                3001L, 9001L, "SUPERVISOR", "APPROVE", 100L, "PASSWORD",
                Boolean.TRUE, "主管确认通过", supervisorSignedAt, null);
        when(workflowService.getChangeRequest(9001L)).thenReturn(request);
        when(workflowService.getSignatureRecords(9001L)).thenReturn(List.of(supervisorSignature));

        List<ApprovalTaskTimelineEntry> timeline = adapter.listTimeline(ApprovalTaskTimelineQueryContext.of(
                200L, ApprovalModuleCode.SHOWROOM, "SHOWROOM_CHANGE_REQUEST", "9001", "9001",
                "pi-showroom-9001"));

        assertEquals(3, timeline.size());
        ApprovalTaskTimelineEntry submitted = timeline.get(0);
        assertEquals(ApprovalModuleCode.SHOWROOM, submitted.getModuleCode());
        assertEquals("SHOWROOM_CHANGE_REQUEST", submitted.getSourceTaskType());
        assertEquals("9001", submitted.getSourceTaskId());
        assertEquals("SUBMITTED", submitted.getAction());
        assertEquals("提交审批", submitted.getActionLabel());
        assertEquals(501L, submitted.getActorUserId());
        assertEquals("SHOWROOM_CHANGE_REQUEST", submitted.getEvidenceType());
        assertEquals("showroom_change_request:9001", submitted.getDomainReferenceId());

        ApprovalTaskTimelineEntry supervisor = timeline.get(1);
        assertEquals("SUPERVISOR", supervisor.getNodeCode());
        assertEquals("主管通过", supervisor.getActionLabel());
        assertEquals(100L, supervisor.getActorUserId());
        assertEquals("主管确认通过", supervisor.getComment());
        assertEquals("SHOWROOM_SIGNATURE", supervisor.getEvidenceType());
        assertEquals("showroom_change_request_signature:3001", supervisor.getDomainReferenceId());

        ApprovalTaskTimelineEntry publicityPending = timeline.get(2);
        assertEquals("PUBLICITY", publicityPending.getNodeCode());
        assertEquals("企宣审批", publicityPending.getNodeName());
        assertEquals("PENDING", publicityPending.getStatus());
        assertEquals(200L, publicityPending.getActorUserId());

        verify(workflowService).getChangeRequest(9001L);
    }

    @Test
    void listTimelineAllowsGlobalViewForNonParticipant() {
        Instant submittedAt = Instant.parse("2026-06-23T10:00:00Z");
        ShowroomChangeRequest request = new ShowroomChangeRequest(9003L, "PRODUCT", 7003L,
                8003L, "showroom", "CONTENT_UPDATE", "MANUAL", "PENDING_SUPERVISOR_REVIEW",
                "pi-showroom-9003", 501L, 60L, submittedAt, 100L, 60L, null,
                200L, null, null, null, List.of());
        when(workflowService.getChangeRequest(9003L)).thenReturn(request);
        when(workflowService.getSignatureRecords(9003L)).thenReturn(List.of());

        List<ApprovalTaskTimelineEntry> timeline = adapter.listTimeline(ApprovalTaskTimelineQueryContext.of(
                999L, ApprovalModuleCode.SHOWROOM, "SHOWROOM_CHANGE_REQUEST", "9003", "9003",
                "pi-showroom-9003", true));

        assertEquals(3, timeline.size());
        assertEquals("SUBMITTED", timeline.get(0).getNodeCode());
        assertEquals("SUPERVISOR", timeline.get(1).getNodeCode());
        assertEquals("PUBLICITY", timeline.get(2).getNodeCode());
        assertEquals("APPROVED", timeline.get(2).getStatus());
    }
    private void stubPaged(ShowroomChangeRequest request) {
        when(approvalQueries.query(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX<>());
        when(approvalQueries.count(org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        when(approvalQueries.window(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(request.changeRequestId()));
        when(workflowService.getChangeRequest(request.changeRequestId())).thenReturn(request);
    }
}
