package cn.iocoder.yudao.module.showroom.workflow;

import cn.iocoder.yudao.module.showroom.content.service.ShowroomPersistentContentService;
import cn.iocoder.yudao.module.showroom.release.ShowroomVersionBundleService;
import cn.iocoder.yudao.module.showroom.workflow.model.ShowroomChangeRequest;
import cn.iocoder.yudao.module.showroom.workflow.service.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShowroomApprovalRetryTest {
    @Mock private ShowroomPersistentContentService contentService;
    @Mock private ShowroomPersistentWorkflowService workflowService;
    @Mock private ShowroomAssignmentService assignmentService;
    @Mock private ShowroomApprovalSignatureService approvalSignatureService;
    @Mock private ShowroomWorkflowNotifyService workflowNotifyService;
    @Mock private ShowroomVersionBundleService versionBundleService;
    @InjectMocks private ShowroomWorkflowFacade facade;

    @ParameterizedTest
    @CsvSource({"SUPERVISOR,APPROVE,PRODUCT", "SUPERVISOR,REJECT,PRODUCT",
            "PUBLICITY,APPROVE,PRODUCT", "PUBLICITY,APPROVE,COMPANY", "PUBLICITY,REJECT,PRODUCT"})
    void lostResponseRetryDoesNotRepeatDecisionsPublishingOrNotifications(String stage, String action, String target) {
        var result = request(target);
        when(approvalSignatureService.recordSignedDecision(902L, stage, action, 300L, " password ", "意见"))
                .thenReturn(false, true);
        when(workflowService.getChangeRequest(902L)).thenReturn(result);
        if ("REJECT".equals(action)) {
            if ("SUPERVISOR".equals(stage)) when(workflowService.supervisorReject(902L, 300L, "意见")).thenReturn(result);
            else when(workflowService.gaoxinReject(902L, 300L, "意见")).thenReturn(result);
        } else if ("SUPERVISOR".equals(stage)) {
            when(workflowService.supervisorApprove(902L, 300L)).thenReturn(result);
        } else {
            when(workflowService.gaoxinApprove(902L, 300L)).thenReturn(result);
            when(workflowService.markPublished(902L, 300L)).thenReturn(result);
        }

        assertSame(result, decide(stage, action));
        clearInvocations(workflowService, contentService, assignmentService, workflowNotifyService, versionBundleService);
        assertSame(result, decide(stage, action));
        verify(workflowService).getChangeRequest(902L);
        verifyNoMoreInteractions(workflowService);
        verifyNoInteractions(contentService, assignmentService, workflowNotifyService, versionBundleService);
        verify(approvalSignatureService, times(2))
                .recordSignedDecision(902L, stage, action, 300L, " password ", "意见");
    }

    @ParameterizedTest
    @CsvSource({"SUPERVISOR,APPROVE", "SUPERVISOR,REJECT", "PUBLICITY,APPROVE", "PUBLICITY,REJECT"})
    void conflictingReceiptNeverReturnsSuccessOrRunsBusinessActions(String stage, String action) {
        when(approvalSignatureService.recordSignedDecision(902L, stage, action, 300L, " password ", "意见"))
                .thenThrow(new IllegalArgumentException("request content differs"));
        assertThrows(IllegalArgumentException.class, () -> decide(stage, action));
        verifyNoInteractions(workflowService, contentService, assignmentService, workflowNotifyService, versionBundleService);
    }

    private ShowroomChangeRequest decide(String stage, String action) {
        if ("SUPERVISOR".equals(stage)) return "APPROVE".equals(action)
                ? facade.supervisorApprove(902L, 300L, " password ", "意见")
                : facade.supervisorReject(902L, 300L, " password ", "意见");
        return "APPROVE".equals(action)
                ? facade.gaoxinApproveAndPublish(902L, 300L, " password ", "意见")
                : facade.gaoxinReject(902L, 300L, " password ", "意见");
    }

    private ShowroomChangeRequest request(String target) {
        return new ShowroomChangeRequest(902L, target, 11L, 12L, "product", "MANUAL", "PUBLISHED",
                100L, 8L, 200L, 300L, null, List.of());
    }
}
