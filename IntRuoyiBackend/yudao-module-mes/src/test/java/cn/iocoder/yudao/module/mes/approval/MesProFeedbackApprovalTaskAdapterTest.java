package cn.iocoder.yudao.module.mes.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskCapability;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskReviewResult;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskViewType;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskQueryContext;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewContext;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskSummary;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskTimelineEntry;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskTimelineQueryContext;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import cn.iocoder.yudao.module.mes.service.pro.feedback.MesProFeedbackService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProFeedbackApprovalTaskAdapterTest {

    @Test
    void ordinaryFeedbackIsNotRegisteredInApprovalCenter() {
        // Match Spring's component registration rather than merely checking the class annotation.
        var components = new org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider(true);
        assertFalse(components.findCandidateComponents("cn.iocoder.yudao.module.mes.approval").stream()
                .anyMatch(bean -> MesProFeedbackApprovalTaskAdapter.class.getName().equals(bean.getBeanClassName())));
    }

    @Mock
    private MesProFeedbackMapper feedbackMapper;
    @Mock
    private MesProFeedbackService feedbackService;
    @Mock
    private MesFeedbackFormalReviewProjection formalReviewProjection;
    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesFeedbackApprovalQueryMapper approvalQueries;
    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesFeedbackApprovalFactMapper approvalFacts;
    @InjectMocks
    private MesProFeedbackApprovalTaskAdapter adapter;

    @org.junit.jupiter.api.BeforeEach
    void injectCandidateQuery() {
        org.springframework.test.util.ReflectionTestUtils.setField(adapter, "approvalFacts", approvalFacts);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(7L);
        org.springframework.test.util.ReflectionTestUtils.setField(adapter, "approvalQueries", approvalQueries);
    }

    @Test
    void todoCountDoesNotLoadFeedbackOrFormalEvidence() {
        when(approvalQueries.query(any())).thenReturn(new cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX<>());
        when(approvalQueries.count(any())).thenReturn(1234L);
        var context = ApprovalTaskQueryContext.of(100L, ApprovalTaskViewType.TODO,
                ApprovalModuleCode.MES_FEEDBACK, null, 1, 10);
        var result = adapter.window(context,
                new cn.iocoder.yudao.module.bpm.approval.service.ApprovalQueryWindow(0, 0));
        assertEquals(1234L, result.getTotal());
        assertTrue(result.getList().isEmpty());
        org.mockito.Mockito.verify(approvalQueries, org.mockito.Mockito.never()).window(any());
        org.mockito.Mockito.verifyNoInteractions(feedbackMapper, formalReviewProjection);
    }

    @Test
    void sqlMembershipExcludesFormalSourcesAndKeepsTenantAndActor() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(42L);
        try {
            var mapper = org.mockito.Mockito.mock(
                    cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesFeedbackApprovalQueryMapper.class,
                    org.mockito.Mockito.CALLS_REAL_METHODS);
            var context = ApprovalTaskQueryContext.of(100L, ApprovalTaskViewType.TODO,
                    ApprovalModuleCode.MES_FEEDBACK, null, 1, 10);
            var query = mapper.query(context);
            String sql = query.getSqlSegment();
            assertTrue(sql.contains("NOT EXISTS"));
            assertTrue(sql.contains("e.tenant_id=f.tenant_id"));
            assertTrue(sql.contains("e.deleted=0"));
            assertTrue(sql.contains("e.event_type IN ('PRODUCTION_SUBMIT','INTERNAL_SUBMIT')"));
            assertTrue(sql.contains("e.feedback_source_type='MES_PRO_FEEDBACK'"));
            assertTrue(sql.contains("f.approve_user_id"));
            assertTrue(query.getParamNameValuePairs().containsValue(42L));
            assertTrue(query.getParamNameValuePairs().containsValue(100L));
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
    }

    @Test
    void metadataDeclaresMesFeedbackRolloutContract() {
        assertEquals(ApprovalModuleCode.MES_FEEDBACK, adapter.getModuleCode());
        assertEquals("MES 报工审批", adapter.getModuleName());
        assertEquals("mes-feedback-approval", adapter.getProviderCode());
        assertEquals("phase8", adapter.getProviderVersion());
        assertTrue(adapter.getSupportedViewTypes().containsAll(Set.of(
                ApprovalTaskViewType.TODO, ApprovalTaskViewType.DONE, ApprovalTaskViewType.MY_INITIATED)));
        assertTrue(adapter.getCapabilities().contains(ApprovalTaskCapability.TIMELINE));
        assertTrue(adapter.getCapabilities().contains(ApprovalTaskCapability.AUDIT));
        assertFalse(adapter.getCapabilities().contains(ApprovalTaskCapability.REMINDER));
        assertFalse(adapter.getCapabilities().contains(ApprovalTaskCapability.SIGNATURE_AUTHORIZATION));
    }

    @Test
    void initiatedMembershipRequiresRejectEvidenceForDraftAndKeepsOwnerScope() {
        var mapper = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesFeedbackApprovalQueryMapper.class,
                org.mockito.Mockito.CALLS_REAL_METHODS);
        var context = ApprovalTaskQueryContext.of(100L, ApprovalTaskViewType.MY_INITIATED,
                ApprovalModuleCode.MES_FEEDBACK, null, 1, 10);
        var query = mapper.query(context);
        String sql = query.getSqlSegment();
        assertTrue(sql.contains("fact.action='REJECT'"));
        assertTrue(sql.contains("fact.tenant_id=f.tenant_id AND fact.feedback_id=f.id"));
        assertTrue(sql.contains("f.feedback_user_id"));
        assertTrue(sql.contains("f.deleted"));
        assertTrue(query.getParamNameValuePairs().containsValue(MesProFeedbackStatusEnum.PREPARE.getStatus()));
        assertTrue(query.getParamNameValuePairs().containsValue(100L));
        assertTrue(query.getParamNameValuePairs().containsValue(7L));
    }

    @Test
    void pageTodoMapsApprovingFeedbackAssignedToCurrentApprover() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 6, 24, 8, 30);
        MesProFeedbackDO feedback = buildFeedback(9001L, "FB-9001",
                MesProFeedbackStatusEnum.APPROVING.getStatus(), createdAt);
        stubCandidates(List.of(feedback));

        PageResult<ApprovalTaskSummary> page = adapter.page(ApprovalTaskQueryContext.of(100L,
                ApprovalTaskViewType.TODO, ApprovalModuleCode.MES_FEEDBACK, "FB", 1, 10));

        assertEquals(1L, page.getTotal());
        ApprovalTaskSummary summary = page.getList().get(0);
        assertEquals("MES_FEEDBACK:MES_PRO_FEEDBACK:9001", summary.getId());
        assertEquals(ApprovalModuleCode.MES_FEEDBACK, summary.getModuleCode());
        assertEquals("MES_PRO_FEEDBACK", summary.getSourceTaskType());
        assertEquals("9001", summary.getSourceTaskId());
        assertEquals("9001", summary.getBusinessKey());
        assertEquals("生产报工 FB-9001", summary.getBusinessTitle());
        assertEquals("FB-9001", summary.getBusinessCode());
        assertEquals("审批中", summary.getBusinessStatus());
        assertEquals("APPROVING", summary.getCurrentNodeCode());
        assertEquals("当前审批人", summary.getCurrentNodeName());
        assertEquals(200L, summary.getInitiatorUserId());
        assertEquals(100L, summary.getAssigneeUserId());
        assertEquals(Boolean.TRUE, summary.getRequiresSignature());
        assertEquals("/mes/pro/feedback", summary.getDetailRoute());
        assertEquals("9001", summary.getDetailQuery().get("feedbackId"));
        assertTrue(summary.getAvailableActions().contains("PROCESS_IN_MODULE"));
        assertTrue(summary.getAvailableActions().contains("APPROVE"));
        assertTrue(summary.getAvailableActions().contains("REJECT"));
        assertTrue(summary.getCapabilities().contains(ApprovalTaskCapability.TIMELINE));
        assertTrue(summary.getCapabilities().contains(ApprovalTaskCapability.AUDIT));
    }

    @Test
    void listTimelineRequiresRealFeedbackAndMapsDomainAuditEvidence() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 6, 24, 8, 30);
        LocalDateTime approvedAt = LocalDateTime.of(2026, 6, 24, 9, 5);
        MesProFeedbackDO feedback = buildFeedback(9001L, "FB-9001",
                MesProFeedbackStatusEnum.FINISHED.getStatus(), createdAt);
        feedback.setUpdateTime(approvedAt);
        when(feedbackMapper.selectReportById(9001L)).thenReturn(feedback);

        List<ApprovalTaskTimelineEntry> timeline = adapter.listTimeline(ApprovalTaskTimelineQueryContext.of(
                100L, ApprovalModuleCode.MES_FEEDBACK, "MES_PRO_FEEDBACK", "9001", "9001", null));

        assertEquals(1, timeline.size());
        assertEquals("CURRENT_STATUS", timeline.get(0).getAction());
        org.junit.jupiter.api.Assertions.assertNull(timeline.get(0).getActorUserId());
        org.junit.jupiter.api.Assertions.assertNull(timeline.get(0).getActedAt());
    }

    @Test
    void listTimelineFailsFastWhenUserIsNotParticipant() {
        MesProFeedbackDO feedback = buildFeedback(9001L, "FB-9001",
                MesProFeedbackStatusEnum.APPROVING.getStatus(), LocalDateTime.of(2026, 6, 24, 8, 30));
        when(feedbackMapper.selectReportById(9001L)).thenReturn(feedback);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> adapter.listTimeline(ApprovalTaskTimelineQueryContext.of(
                        999L, ApprovalModuleCode.MES_FEEDBACK, "MES_PRO_FEEDBACK", "9001", "9001", null)));

        assertEquals("MES_FEEDBACK_TIMELINE_ACCESS_DENIED: 9001", ex.getMessage());
    }

    @Test
    void pageTodoUsesNullApproverFilterWhenGlobalViewEnabled() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 6, 24, 8, 30);
        MesProFeedbackDO feedback = buildFeedback(9002L, "FB-9002",
                MesProFeedbackStatusEnum.APPROVING.getStatus(), createdAt);
        stubCandidates(List.of(feedback));

        PageResult<ApprovalTaskSummary> page = adapter.page(ApprovalTaskQueryContext.of(100L,
                ApprovalTaskViewType.TODO, ApprovalModuleCode.MES_FEEDBACK, null, 1, 10, true));

        assertEquals(1L, page.getTotal());
        assertEquals("MES_FEEDBACK:MES_PRO_FEEDBACK:9002", page.getList().get(0).getId());
    }

    @Test
    void listTimelineAllowsGlobalViewForNonParticipant() {
        MesProFeedbackDO feedback = buildFeedback(9003L, "FB-9003",
                MesProFeedbackStatusEnum.FINISHED.getStatus(), LocalDateTime.of(2026, 6, 24, 8, 30));
        when(feedbackMapper.selectReportById(9003L)).thenReturn(feedback);

        List<ApprovalTaskTimelineEntry> timeline = adapter.listTimeline(ApprovalTaskTimelineQueryContext.of(
                999L, ApprovalModuleCode.MES_FEEDBACK, "MES_PRO_FEEDBACK", "9003", "9003", null, true));

        assertEquals(1, timeline.size());
        assertEquals("CURRENT_STATUS", timeline.get(0).getAction());
    }

    @Test
    void reviewApproveDelegatesToFormalFeedbackService() {
        MesProFeedbackDO feedback = buildFeedback(9001L, "FB-9001",
                MesProFeedbackStatusEnum.APPROVING.getStatus(), LocalDateTime.of(2026, 6, 24, 8, 30));
        when(feedbackMapper.selectReportById(9001L)).thenReturn(feedback);

        adapter.review(ApprovalTaskReviewContext.of(100L, ApprovalModuleCode.MES_FEEDBACK, "MES_PRO_FEEDBACK",
                "9001", "9001", null, ApprovalTaskReviewResult.APPROVE, null, "secret", false));

        verify(feedbackService).approveFeedback(9001L, null);
    }

    @Test
    void reviewRejectDelegatesToFormalFeedbackService() {
        MesProFeedbackDO feedback = buildFeedback(9001L, "FB-9001",
                MesProFeedbackStatusEnum.APPROVING.getStatus(), LocalDateTime.of(2026, 6, 24, 8, 30));
        when(feedbackMapper.selectReportById(9001L)).thenReturn(feedback);

        adapter.review(ApprovalTaskReviewContext.of(100L, ApprovalModuleCode.MES_FEEDBACK, "MES_PRO_FEEDBACK",
                "9001", "9001", null, ApprovalTaskReviewResult.REJECT, "数量不一致", "secret", false));

        verify(feedbackService).rejectFeedback(9001L, "数量不一致", null);
    }

    @Test
    void pageDoneMapsRejectedFeedbackReturnedToDraftWithReason() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 6, 24, 8, 30);
        LocalDateTime rejectedAt = LocalDateTime.of(2026, 6, 24, 8, 55);
        MesProFeedbackDO feedback = buildFeedback(9004L, "FB-9004",
                MesProFeedbackStatusEnum.PREPARE.getStatus(), createdAt);
        feedback.setUpdateTime(rejectedAt);
        feedback.setRemark("导入来源，与驳回原因无关");
        var fact = new cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesFeedbackApprovalFactMapper.Fact();
        fact.setAction("REJECT"); fact.setActorId(100L); fact.setActedAt(rejectedAt);
        fact.setReason("数量不一致"); fact.setEvidence("event:1");
        when(approvalFacts.selectFacts(7L, 9004L)).thenReturn(List.of(fact));
        stubCandidates(List.of(feedback));

        PageResult<ApprovalTaskSummary> page = adapter.page(ApprovalTaskQueryContext.of(100L,
                ApprovalTaskViewType.DONE, ApprovalModuleCode.MES_FEEDBACK, "FB", 1, 10));

        assertEquals(1L, page.getTotal());
        ApprovalTaskSummary summary = page.getList().get(0);
        assertEquals(ApprovalTaskReviewResult.REJECT, summary.getApprovalResult());
        assertEquals("已驳回，待修改重提", summary.getBusinessStatus());
        assertEquals("数量不一致", summary.getApprovalRemark());
        assertEquals(rejectedAt, summary.getTaskCompletedAt());
    }

    @Test
    void reviewFailsFastWhenCurrentUserIsNotApprover() {
        MesProFeedbackDO feedback = buildFeedback(9001L, "FB-9001",
                MesProFeedbackStatusEnum.APPROVING.getStatus(), LocalDateTime.of(2026, 6, 24, 8, 30));
        when(feedbackMapper.selectReportById(9001L)).thenReturn(feedback);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> adapter.review(ApprovalTaskReviewContext.of(999L, ApprovalModuleCode.MES_FEEDBACK,
                        "MES_PRO_FEEDBACK", "9001", "9001", null, ApprovalTaskReviewResult.APPROVE, null, "secret", false)));

        assertEquals("MES_FEEDBACK_REVIEW_ACCESS_DENIED: 9001", ex.getMessage());
    }

    private static MesProFeedbackDO buildFeedback(Long id, String code, Integer status, LocalDateTime createdAt) {
        MesProFeedbackDO feedback = new MesProFeedbackDO();
        feedback.setId(id);
        feedback.setCode(code);
        feedback.setStatus(status);
        feedback.setFeedbackUserId(200L);
        feedback.setApproveUserId(100L);
        feedback.setFeedbackQuantity(new BigDecimal("12.5"));
        feedback.setCreateTime(createdAt);
        feedback.setUpdateTime(createdAt.plusMinutes(5));
        return feedback;
    }
    @org.junit.jupiter.api.AfterEach
    void clearTenant() { cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear(); }

    @Test
    void importedDraftRemarkAndUpdateTimeDoNotCreateApprovalEvents() {
        var feedback = buildFeedback(350L, "FB-000156", MesProFeedbackStatusEnum.PREPARE.getStatus(), LocalDateTime.now().minusDays(1));
        feedback.setRemark("导入来源.xlsx");
        feedback.setUpdateTime(LocalDateTime.now());
        when(feedbackMapper.selectReportById(350L)).thenReturn(feedback);
        var entries = adapter.listTimeline(ApprovalTaskTimelineQueryContext.of(
                100L, ApprovalModuleCode.MES_FEEDBACK, "MES_PRO_FEEDBACK", "350", "350", null));
        assertEquals(1, entries.size());
        assertEquals("CURRENT_STATUS", entries.get(0).getAction());
        org.junit.jupiter.api.Assertions.assertNull(entries.get(0).getActedAt());
    }

    private void stubCandidates(List<MesProFeedbackDO> rows) {
        when(approvalQueries.query(any())).thenAnswer(call->new cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX<Long>());
        when(approvalQueries.count(any())).thenReturn((long)rows.size());
        when(approvalQueries.window(any())).thenReturn(rows.stream().map(MesProFeedbackDO::getId).toList());
        for(var row:rows) when(feedbackMapper.selectReportById(row.getId())).thenReturn(row);
    }

}
