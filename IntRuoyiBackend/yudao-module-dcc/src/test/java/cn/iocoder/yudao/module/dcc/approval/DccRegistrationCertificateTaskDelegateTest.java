package cn.iocoder.yudao.module.dcc.approval;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskViewType;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskQueryContext;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateBpmBindingDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateBpmBindingMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskCapability;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskTimelineQueryContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class DccRegistrationCertificateTaskDelegateTest {
    private final DccRegistrationCertificateAccessRequestMapper requests = mock(DccRegistrationCertificateAccessRequestMapper.class);
    private final DccRegistrationCertificateBpmBindingMapper bindings = mock(DccRegistrationCertificateBpmBindingMapper.class);
    private final DccRegistrationCertificateApprovalService approvals = mock(DccRegistrationCertificateApprovalService.class);
    private final DccRegistrationCertificateTaskDelegate delegate = new DccRegistrationCertificateTaskDelegate(requests, bindings, approvals);

    @BeforeEach void tenant() { TenantContextHolder.setTenantId(1L); }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void todoIncludesOnlyPendingLocalRequestsAndRequiresSignature() {
        var local = row(10L, "DCC-LOCAL:10", "BPM_BOUND", 99L);
        var flowable = row(11L, "flowable-11", "BPM_BOUND", 99L);
        when(approvals.listPendingApprovals(1L, 200L)).thenReturn(List.of(local, flowable));
        when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(local, flowable));
        var page = delegate.page(query(200L, ApprovalTaskViewType.TODO));
        assertEquals(1L, page.getTotal());
        assertEquals("10", page.getList().get(0).getSourceTaskId());
        assertTrue(page.getList().get(0).getRequiresSignature());
        verify(approvals, times(1)).listPendingApprovals(1L, 200L);
    }

    @Test void onlyPendingOwnApplicationsOfferWithdrawal() {
        var rows = List.of(row(10L, "DCC-LOCAL:10", "BPM_BOUND", 99L),
                row(11L, "DCC-LOCAL:11", "BPM_BOUND", 98L),
                row(12L, "DCC-LOCAL:12", "APPROVED", 99L),
                row(13L, "DCC-LOCAL:13", "REJECTED", 99L),
                row(14L, "DCC-LOCAL:14", "WITHDRAWN", 99L));
        when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(rows);
        assertEquals(List.of("10"), delegate.page(query(99L, ApprovalTaskViewType.MY_INITIATED)).getList().stream()
                .filter(task -> task.getAvailableActions().contains("WITHDRAW")).map(task -> task.getSourceTaskId()).toList());
    }

    @Test void initiatedAndDoneRemainScopedToTheirActor() {
        var own = row(10L, "DCC-LOCAL:10", "APPROVED", 99L);
        var other = row(11L, "DCC-LOCAL:11", "APPROVED", 98L);
        when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(own, other));
        assertEquals(List.of("10"), delegate.page(query(99L, ApprovalTaskViewType.MY_INITIATED)).getList().stream()
                .map(task -> task.getSourceTaskId()).toList());
        when(bindings.selectByRequestId(1L, 10L)).thenReturn(DccRegistrationCertificateBpmBindingDO.builder()
                .detailJson("{\"reviewerUserId\":200}").build());
        when(bindings.selectByRequestId(1L, 11L)).thenReturn(DccRegistrationCertificateBpmBindingDO.builder()
                .detailJson("{\"reviewerUserId\":201}").build());
        assertEquals(List.of("10"), delegate.page(query(200L, ApprovalTaskViewType.DONE)).getList().stream()
                .map(task -> task.getSourceTaskId()).toList());
    }

    @Test void permissionServiceFailureIsNotHiddenAsAnEmptyTodoList() {
        var failure = new IllegalStateException("permission service unavailable");
        when(approvals.listPendingApprovals(1L, 200L)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> delegate.page(query(200L, ApprovalTaskViewType.TODO))));
    }

    @Test void filingSummariesAndSearchUseOnlyTheFrozenDomesticClassification() {
        var row = row(10L, "DCC-LOCAL:10", "BPM_BOUND", 99L);
        row.setRequestType("UPLOAD_CERTIFICATE");
        when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(row));
        for (String type : List.of("DOMESTIC", "CE", "FDA")) {
            String json = JsonUtils.toJsonString(Map.of("certificateType", type, "classification", "I"));
            row.setDetailJson(JsonUtils.toJsonString(Map.of("operation", "CHANGE_CERTIFICATE",
                    "certificateNo", "ABC001", "classification", "I", "factsJson", json)));
            var matches = delegate.page(ApprovalTaskQueryContext.of(99L, ApprovalTaskViewType.MY_INITIATED,
                    ApprovalModuleCode.DCC, "备案编号", 1, 20)).getList();
            if ("DOMESTIC".equals(type)) {
                assertEquals("备案凭证变更审批", matches.get(0).getBusinessTitle());
                assertTrue(matches.get(0).getBusinessContextTags().contains("备案编号：ABC001"));
            } else {
                assertTrue(matches.isEmpty());
            }
        }
    }

    @Test void overseasSummaryUsesFrozenEnglishNameAndTheCorrectFdaIdentifier() {
        var row = row(10L, "DCC-LOCAL:10", "BPM_BOUND", 99L);
        when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(row));
        for (var type : List.of("EXEMPT", "TRADITIONAL_510K", "PMA", "CE")) {
            boolean ce = type.equals("CE");
            var facts = Map.of("certificateType", ce ? "CE" : "FDA", "submissionType", type,
                    "productNameEn", "Guide Wire", "listingNumber", "D0042", "kpNumber", "K0021");
            for (var note : List.of("", "Guide Wire", "导丝")) {
                String frozen = JsonUtils.toJsonString(Map.of("operation", "UPLOAD_CERTIFICATE", "productName", note,
                        "factsJson", JsonUtils.toJsonString(facts), "certificateNo", "CE-22"));
                row.setDetailJson(frozen);
                var tasks = delegate.page(ApprovalTaskQueryContext.of(99L, ApprovalTaskViewType.MY_INITIATED,
                        ApprovalModuleCode.DCC, "guide wire", 1, 20)).getList();
                assertEquals(1, tasks.size());
                var tags = tasks.get(0).getBusinessContextTags();
                assertTrue(tags.contains("产品：Guide Wire" + (note.equals("导丝") ? " / 导丝" : "")));
                assertEquals(ce, tags.contains("注册证编号：CE-22"));
                assertEquals("EXEMPT".equals(type), tags.contains("列名编号：D0042"));
                assertEquals(!ce && !"EXEMPT".equals(type), tags.contains("K/P号：K0021"));
                assertEquals(frozen, row.getDetailJson());
            }
        }
    }

    @Test void summariesDescribeEveryOperationUsingTheFrozenSubmission() {
        var cases = Map.of("UPLOAD_CERTIFICATE", "注册证上传审批", "RENEWAL_CERTIFICATE", "注册证延续审批",
                "CHANGE_CERTIFICATE", "注册证变更审批", "MODIFY_CERTIFICATE_ATTRIBUTES", "注册证属性修改审批",
                "DOWNLOAD_FILE", "注册证下载审批", "VIEW_OLD_CERTIFICATE", "旧注册证查看审批");
        for (var operation : cases.entrySet()) {
            var row = row(10L, "DCC-LOCAL:10", "BPM_BOUND", 99L);
            row.setRequestType(ACCESS_TYPES.contains(operation.getKey()) ? operation.getKey() : "UPLOAD_CERTIFICATE");
            row.setDetailJson(JsonUtils.toJsonString(Map.of("operation", operation.getKey(),
                    "certificateNo", "国械注准123", "classification", "III", "productName", "Catheter",
                    "certificateName", "导管注册证", "ownerCompanyName", "Test Medical Ltd")));
            row.setPurpose("用于产品注册");
            when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(row));
            var task = delegate.page(ApprovalTaskQueryContext.of(99L, ApprovalTaskViewType.MY_INITIATED,
                    ApprovalModuleCode.DCC, "Test Medical", 1, 20)).getList().get(0);
            assertEquals(operation.getValue(), task.getBusinessTitle());
            boolean withdrawable = List.of("UPLOAD_CERTIFICATE", "CHANGE_CERTIFICATE", "RENEWAL_CERTIFICATE").contains(operation.getKey());
            assertEquals(withdrawable ? java.util.Set.of("WITHDRAW") : java.util.Set.of(), task.getAvailableActions());
            assertEquals("注册部经理审批", task.getCurrentNodeName());
            assertEquals("注册部经理", task.getAssigneeRoleName());
            assertNull(task.getBusinessCode());
            assertTrue(task.getBusinessIdentifierHidden());
            assertTrue(task.getBusinessContextTags().containsAll(List.of("产品：Catheter", "所属公司名称：Test Medical Ltd",
                    "注册证编号：国械注准123", "申请说明：用于产品注册", "申请编号：10")));
            assertEquals("/mdm/registration-certificate/detail/100", task.getDetailRoute());
            assertEquals("10", task.getDetailQuery().get("requestId"));
            assertTrue(task.getCapabilities().contains(ApprovalTaskCapability.TIMELINE));
            assertTrue(task.getRequiresSignature());
        }
    }

    private static final java.util.Set<String> ACCESS_TYPES = java.util.Set.of("DOWNLOAD_FILE", "VIEW_OLD_CERTIFICATE");

    @Test void historicalDateSupplementIsNotLabeledAsAnOrdinaryChange() {
        var row = row(10L, "DCC-LOCAL:10", "BPM_BOUND", 99L);
        row.setDetailJson("{\"operation\":\"CHANGE_CERTIFICATE\",\"historicalApprovalDateSupplement\":true}");
        when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(row));
        var task = delegate.page(query(99L, ApprovalTaskViewType.MY_INITIATED)).getList().get(0);
        assertEquals("注册证批准日期补录审批", task.getBusinessTitle());
        assertTrue(task.getAvailableActions().isEmpty());
    }

    @Test void missingSnapshotFailsInsteadOfShowingAnUnrelatedGenericSummary() {
        var row = row(10L, "DCC-LOCAL:10", "BPM_BOUND", 99L);
        row.setDetailJson(null);
        when(requests.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(row));
        assertThrows(IllegalStateException.class, () -> delegate.page(query(99L, ApprovalTaskViewType.MY_INITIATED)));
    }

    @Test void timelineUsesPersistedSubmissionDecisionAndWithdrawal() {
        var time = LocalDateTime.of(2026, 12, 17, 10, 0);
        for (String status : List.of("BPM_BOUND", "APPROVED", "REJECTED", "WITHDRAWN")) {
            var row = row(10L, "DCC-LOCAL:10", status, 99L);
            row.setRequestedAt(time);
            row.setWithdrawnAt(time.plusHours(2));
            row.setWithdrawReason("材料需补充");
            when(approvals.requireApprovalDetailRequest(1L, 99L, 10L, "DCC-LOCAL:10")).thenReturn(row);
            when(bindings.selectByRequestId(1L, 10L)).thenReturn(DccRegistrationCertificateBpmBindingDO.builder()
                    .detailJson("BPM_BOUND".equals(status) ? "{}" : JsonUtils.toJsonString(Map.of(
                            "reviewerUserId", 200, "reviewedAt", time.plusHours(1).toString(), "reviewComment", "已核对原件"))).build());
            var entries = delegate.timeline(ApprovalTaskTimelineQueryContext.of(99L, ApprovalModuleCode.DCC,
                    DccRegistrationCertificateTaskDelegate.SOURCE_TYPE, "10", "10", "DCC-LOCAL:10"));
            assertEquals(2, entries.size());
            assertEquals(time, entries.get(0).getActedAt());
            assertEquals(99L, entries.get(0).getActorUserId());
            var terminal = entries.get(1);
            if ("BPM_BOUND".equals(status)) {
                assertEquals("PENDING", terminal.getStatus());
                assertNull(terminal.getActedAt());
                assertNull(terminal.getActorUserId());
            } else if ("WITHDRAWN".equals(status)) {
                assertEquals("WITHDRAWN", terminal.getAction());
                assertEquals("材料需补充", terminal.getComment());
                assertEquals(row.getWithdrawnAt(), terminal.getActedAt());
            } else {
                assertEquals(status, terminal.getAction());
                assertEquals(200L, terminal.getActorUserId());
                assertEquals(time.plusHours(1), terminal.getActedAt());
                assertEquals("已核对原件", terminal.getComment());
            }
        }
    }

    @Test void timelineDenialAndMissingEvidenceAreNotHidden() {
        var context = ApprovalTaskTimelineQueryContext.of(99L, ApprovalModuleCode.DCC,
                DccRegistrationCertificateTaskDelegate.SOURCE_TYPE, "10", "10", "DCC-LOCAL:10");
        var denied = new IllegalStateException("access denied");
        when(approvals.requireApprovalDetailRequest(1L, 99L, 10L, "DCC-LOCAL:10")).thenThrow(denied);
        assertSame(denied, assertThrows(IllegalStateException.class, () -> delegate.timeline(context)));
        verifyNoInteractions(bindings);
        doReturn(row(10L, "DCC-LOCAL:10", "APPROVED", 99L)).when(approvals)
                .requireApprovalDetailRequest(1L, 99L, 10L, "DCC-LOCAL:10");
        when(bindings.selectByRequestId(1L, 10L)).thenReturn(DccRegistrationCertificateBpmBindingDO.builder().detailJson("{}").build());
        assertThrows(IllegalStateException.class, () -> delegate.timeline(context));
        context.setSourceTaskId("11");
        assertThrows(IllegalArgumentException.class, () -> delegate.timeline(context));
    }

    private static ApprovalTaskQueryContext query(Long actor, ApprovalTaskViewType view) {
        return ApprovalTaskQueryContext.of(actor, view, ApprovalModuleCode.DCC, null, 1, 20);
    }
    private static DccRegistrationCertificateAccessRequestDO row(Long id, String reference, String status, Long requester) {
        var row = DccRegistrationCertificateAccessRequestDO.builder().id(id).requesterUserId(requester)
                .requestType("UPLOAD_CERTIFICATE").certificateId(100L).status(status).bpmProcessInstanceId(reference)
                .detailJson("{\"operation\":\"UPLOAD_CERTIFICATE\",\"productName\":\"导管\",\"ownerCompanyName\":\"测试公司\"}").build();
        row.setTenantId(1L);
        return row;
    }
}
