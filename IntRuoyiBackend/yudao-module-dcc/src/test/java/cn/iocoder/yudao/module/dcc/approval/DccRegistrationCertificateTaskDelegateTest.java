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

    private static ApprovalTaskQueryContext query(Long actor, ApprovalTaskViewType view) {
        return ApprovalTaskQueryContext.of(actor, view, ApprovalModuleCode.DCC, null, 1, 20);
    }
    private static DccRegistrationCertificateAccessRequestDO row(Long id, String reference, String status, Long requester) {
        var row = DccRegistrationCertificateAccessRequestDO.builder().id(id).requesterUserId(requester)
                .requestType("UPLOAD_CERTIFICATE").status(status).bpmProcessInstanceId(reference).build();
        row.setTenantId(1L);
        return row;
    }
}
