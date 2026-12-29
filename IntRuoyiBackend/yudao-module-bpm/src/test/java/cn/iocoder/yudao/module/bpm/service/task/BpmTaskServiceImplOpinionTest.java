package cn.iocoder.yudao.module.bpm.service.task;

import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.bpm.enums.task.BpmCommentTypeEnum;
import cn.iocoder.yudao.module.bpm.enums.task.BpmTaskStatusEnum;
import cn.iocoder.yudao.module.bpm.enums.task.BpmTaskSignTypeEnum;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskReviewResult;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalCenterServiceImpl;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalFlowableTaskQueryService;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewCommand;
import cn.iocoder.yudao.module.bpm.approval.service.BpmNativeApprovalTaskProvider;
import cn.iocoder.yudao.module.bpm.approval.service.ownership.NativeApprovalOwnershipPolicy;
import cn.iocoder.yudao.module.bpm.approval.service.provider.ApprovalTaskProviderRegistry;
import cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordResult;
import cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordService;
import cn.iocoder.yudao.module.bpm.approval.service.signature.BpmHandwrittenSignatureService;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.yudao.module.bpm.service.definition.BpmModelService;
import jakarta.validation.Validation;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.ManagementService;
import org.flowable.task.api.NativeTaskQuery;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.flowable.task.service.impl.persistence.entity.TaskEntityImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.bpm.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BpmTaskServiceImplOpinionTest {

    @ParameterizedTest
    @MethodSource("approvalOpinions")
    void oldRequiredOpinionModelCompletesApprovalAndPersistsNormalizedOpinion(String reason, String expected) {
        Fixture f = new Fixture(false);
        assertTrue(BpmnModelUtils.parseReasonRequire(f.model, "CURRENT"));
        BpmTaskApproveReqVO request = approval(reason);
        request.setVariables(Map.of(PROCESS_INSTANCE_VARIABLE_REASON, "forged"));

        f.service.approveTask(1L, request);

        assertEquals(expected, request.getReason());
        verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_STATUS, BpmTaskStatusEnum.APPROVE.getStatus());
        verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_REASON, expected);
        verify(f.tasks).addComment("task", "instance", BpmCommentTypeEnum.APPROVE.getType(),
                BpmCommentTypeEnum.APPROVE.formatComment(expected));
        verify(f.tasks).complete(eq("task"), argThat(variables ->
                expected.equals(variables.get(PROCESS_INSTANCE_VARIABLE_REASON))
                        && Long.valueOf(1L).equals(variables.get(PROCESS_INSTANCE_VARIABLE_LAST_APPROVER_USER_ID))
                        && Map.of("NEXT", List.of(2L)).equals(variables.get(
                        PROCESS_INSTANCE_VARIABLE_APPROVE_USER_SELECT_ASSIGNEES))), eq(true));
    }

    @Test
    void optionalOpinionDoesNotBypassRequiredSignatureImage() {
        Fixture f = new Fixture(true);
        assertServiceException(() -> f.service.approveTask(1L, approval(null)), TASK_SIGNATURE_NOT_EXISTS);
        verify(f.tasks, never()).setVariableLocal(anyString(), anyString(), any());
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
        verifyNoInteractions(f.runtime);
    }

    @Test
    void optionalOpinionWithSignaturePersistsSignatureAndCompletes() {
        Fixture f = new Fixture(true);
        BpmTaskApproveReqVO request = approval(null);
        request.setSignPicUrl("https://example.test/signature.png");
        f.service.approveTask(1L, request);
        verify(f.tasks).setVariableLocal("task", TASK_SIGN_PIC_URL, request.getSignPicUrl());
        verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_REASON, "");
        verify(f.tasks).complete(eq("task"), anyMap(), eq(true));
    }

    @Test
    void optionalOpinionDoesNotBypassRequiredNextAssignee() {
        Fixture f = new Fixture(false);
        BpmTaskApproveReqVO request = approval("");
        request.setNextAssignees(Map.of());
        assertServiceException(() -> f.service.approveTask(1L, request),
                PROCESS_INSTANCE_APPROVE_USER_SELECT_ASSIGNEES_NOT_CONFIG, "Next approver");
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
        verify(f.runtime, never()).setVariables(anyString(), anyMap());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t\n", "\u3000", "\u00a0", "\u2007\u202f", "\uFEFF", "\u0000\u001f"})
    void blankRejectReasonFailsBeforeTaskLookupOrAnyWrite(String reason) {
        Fixture f = new Fixture(false);
        BpmTaskRejectReqVO request = rejection(reason);
        assertServiceException(() -> f.service.rejectTask(1L, request), TASK_REASON_REQUIRE);
        verifyNoInteractions(f.tasks, f.runtime, f.instances, f.models);
    }

    @Test
    void nonemptyRejectReasonPersistsAndContinuesRejection() {
        Fixture f = new Fixture(false);
        when(f.query.list()).thenReturn(List.of());
        f.service.rejectTask(1L, rejection("需要修订"));
        verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_STATUS, BpmTaskStatusEnum.REJECT.getStatus());
        verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_REASON, "需要修订");
        verify(f.tasks).addComment("task", "instance", BpmCommentTypeEnum.REJECT.getType(),
                BpmCommentTypeEnum.REJECT.formatComment("需要修订"));
        verify(f.instances).updateProcessInstanceReject(f.instance, "需要修订");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t\n", "\u3000", "\u00a0", "\u2007\u202f", "\uFEFF", "\u0000\u001f"})
    void requestValidationAllowsBlankApproveButRejectsBlankReject(String reason) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(approval(reason)).isEmpty());
            assertTrue(validator.validate(rejection(reason)).stream().anyMatch(
                    violation -> violation.getPropertyPath().toString().equals("reason")));
            assertTrue(validator.validate(rejection("需要修订")).isEmpty());
        }
    }

    private static Stream<Arguments> approvalOpinions() {
        return Stream.of(Arguments.of(null, ""), Arguments.of("", ""),
                Arguments.of(" \t\n\u3000\u00a0\uFEFF", ""),
                Arguments.of("\u3000 同意 \u00a0", "同意"));
    }

    private static BpmTaskApproveReqVO approval(String reason) {
        BpmTaskApproveReqVO request = new BpmTaskApproveReqVO();
        request.setId("task");
        request.setReason(reason);
        request.setNextAssignees(Map.of("NEXT", List.of(2L)));
        return request;
    }

    private static BpmTaskRejectReqVO rejection(String reason) {
        BpmTaskRejectReqVO request = new BpmTaskRejectReqVO();
        request.setId("task");
        request.setReason(reason);
        return request;
    }

    @Test
    void detailRequiresCredentialAndSignsBeforeCompletingTheSameTask() {
        Fixture f = new Fixture(true);
        var request = approval(" 同意 ").setSignPicUrl("/admin-api/infra/file/1/get/hand.png");
        var attachments = mock(cn.iocoder.yudao.module.bpm.approval.service.signature.BpmHandwrittenSignatureService.class);
        var signatures = mock(cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordService.class);
        ReflectionTestUtils.setField(f.service, "approvalSignatureRecordService", signatures);
        ReflectionTestUtils.setField(f.service, "handwrittenSignatureService", attachments);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> f.service.approveTaskFromDetail(1L, request));
        verifyNoInteractions(attachments, signatures);
        request.setSignaturePassword("credential");
        var image = new cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewContext.Handwriting(9L, "a".repeat(64));
        when(attachments.capture(1L, request.getSignPicUrl())).thenReturn(image);
        when(signatures.recordReviewSignature(any())).thenThrow(new IllegalStateException("签署未完成"))
                .thenReturn(cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordResult.builder()
                        .unifiedSignatureId(5L).evidenceHash("hash").build());
        assertThrows(IllegalStateException.class, () -> f.service.approveTaskFromDetail(1L, request));
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
        f.service.approveTaskFromDetail(1L, request);
        verify(signatures, times(2)).recordReviewSignature(argThat(ctx -> image.equals(ctx.getHandwriting())
                && "同意".equals(ctx.getReason()) && "instance".equals(ctx.getProcessInstanceId())
                && "task".equals(ctx.getSourceTaskId())));
        verify(f.tasks).setVariableLocal("task", TASK_SIGN_PIC_URL, request.getSignPicUrl());
        verify(f.tasks).complete(eq("task"), anyMap(), eq(true));
    }

    @Test
    void afterSignParentSavesConfirmedFormNextApproversAndTaskImageBeforeActivatingChildren() {
        Fixture f = new Fixture(true);
        when(f.task.getScopeType()).thenReturn(cn.iocoder.yudao.module.bpm.enums.task.BpmTaskSignTypeEnum.AFTER.getType());
        Task child = mock(Task.class);
        when(child.getId()).thenReturn("child");
        var management = mock(ManagementService.class);
        ReflectionTestUtils.setField(f.service, "managementService", management);
        when(management.getTableName(any())).thenReturn("ACT_RU_TASK");
        var children = mock(NativeTaskQuery.class, RETURNS_SELF);
        when(f.tasks.createNativeTaskQuery()).thenReturn(children);
        when(children.list()).thenReturn(List.of(child));
        var signatures = mock(cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordService.class);
        var attachments = mock(cn.iocoder.yudao.module.bpm.approval.service.signature.BpmHandwrittenSignatureService.class);
        ReflectionTestUtils.setField(f.service, "approvalSignatureRecordService", signatures);
        ReflectionTestUtils.setField(f.service, "handwrittenSignatureService", attachments);
        when(signatures.recordReviewSignature(any())).thenReturn(
                cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordResult.builder()
                        .unifiedSignatureId(5L).evidenceHash("hash").build());
        var request = approval("父审批意见").setVariables(Map.of("inspectionResult", "accepted"))
                .setSignPicUrl("/admin-api/infra/file/1/get/hand.png").setSignaturePassword(" unit-only ");

        f.service.approveTaskFromDetail(1L, request);

        verify(signatures).recordReviewSignature(argThat(ctx -> " unit-only ".equals(ctx.getSignaturePassword())));
        var order = inOrder(f.tasks, f.runtime);
        order.verify(f.tasks).setVariableLocal("task", TASK_SIGN_PIC_URL, request.getSignPicUrl());
        order.verify(f.runtime).setVariables(eq("instance"), argThat(values ->
                "accepted".equals(values.get("inspectionResult"))
                        && "父审批意见".equals(values.get(PROCESS_INSTANCE_VARIABLE_REASON))
                        && Map.of("NEXT", List.of(2L)).equals(values.get(PROCESS_INSTANCE_VARIABLE_APPROVE_USER_SELECT_ASSIGNEES))));
        verify(children).parameter("parentTaskId", "task");
        order.verify(f.tasks).resolveTask("child");
        verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_STATUS, BpmTaskStatusEnum.APPROVING.getStatus());
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
    }

    @Test
    void afterSignParentStillRequiresNextApproverBeforeActivatingChildren() {
        Fixture f = new Fixture(false);
        when(f.task.getScopeType()).thenReturn(cn.iocoder.yudao.module.bpm.enums.task.BpmTaskSignTypeEnum.AFTER.getType());
        assertServiceException(() -> f.service.approveTask(1L, approval("同意").setNextAssignees(Map.of())),
                PROCESS_INSTANCE_APPROVE_USER_SELECT_ASSIGNEES_NOT_CONFIG, "Next approver");
        verify(f.tasks, never()).resolveTask(anyString());
        verify(f.runtime, never()).setVariables(anyString(), anyMap());
    }

    @ParameterizedTest
    @MethodSource("signedChildParentStates")
    void signedChildApprovalCompletesItsOwnTaskBeforeAdvancingEligibleParent(
            BpmTaskSignTypeEnum type, long remainingChildren, BpmTaskStatusEnum parentStatus) {
        Fixture f = new Fixture(true);
        when(f.task.getParentTaskId()).thenReturn("parent");
        var parent = mock(TaskEntityImpl.class);
        when(parent.getId()).thenReturn("parent");
        when(parent.getScopeType()).thenReturn(type.getType());
        when(parent.getTaskLocalVariables()).thenReturn(Map.of(TASK_VARIABLE_STATUS, parentStatus.getStatus()));
        var parentQuery = mock(TaskQuery.class, RETURNS_SELF);
        when(f.query.taskId("parent")).thenReturn(parentQuery);
        when(parentQuery.singleResult()).thenReturn(parent);
        var management = mock(ManagementService.class);
        when(management.getTableName(any())).thenReturn("ACT_RU_TASK");
        ReflectionTestUtils.setField(f.service, "managementService", management);
        var children = mock(NativeTaskQuery.class, RETURNS_SELF);
        when(f.tasks.createNativeTaskQuery()).thenReturn(children);
        when(children.count()).thenReturn(remainingChildren);
        var signatures = mock(ApprovalSignatureRecordService.class);
        var attachments = mock(BpmHandwrittenSignatureService.class);
        ReflectionTestUtils.setField(f.service, "approvalSignatureRecordService", signatures);
        ReflectionTestUtils.setField(f.service, "handwrittenSignatureService", attachments);
        when(signatures.recordReviewSignature(any())).thenReturn(ApprovalSignatureRecordResult.builder()
                .unifiedSignatureId(5L).evidenceHash("child-evidence").build());
        var request = approval("加签人已核对").setSignPicUrl("/admin-api/infra/file/1/get/child.png")
                .setSignaturePassword("credential");

        f.service.approveTaskFromDetail(1L, request);

        var order = inOrder(signatures, f.tasks, children, parent);
        order.verify(signatures).recordReviewSignature(argThat(context ->
                "task".equals(context.getSourceTaskId()) && "instance".equals(context.getProcessInstanceId())
                        && context.getResult() == ApprovalTaskReviewResult.APPROVE));
        order.verify(f.tasks).setVariableLocal("task", TASK_SIGN_PIC_URL, request.getSignPicUrl());
        order.verify(f.tasks).complete(eq("task"), argThat(variables ->
                "加签人已核对".equals(variables.get(PROCESS_INSTANCE_VARIABLE_REASON))), eq(true));
        order.verify(children).count();
        verify(children).parameter("parentTaskId", "parent");
        if (remainingChildren > 0) {
            verifyNoInteractions(parent);
            verify(f.tasks, never()).saveTask(any());
            verify(f.tasks, never()).resolveTask("parent");
            verify(f.tasks, never()).complete("parent");
            return;
        }
        order.verify(parent).setScopeType(null);
        order.verify(f.tasks).saveTask(parent);
        if (type == BpmTaskSignTypeEnum.BEFORE) {
            order.verify(f.tasks).resolveTask("parent");
            order.verify(f.tasks).setVariableLocal("parent", TASK_VARIABLE_STATUS, BpmTaskStatusEnum.RUNNING.getStatus());
            verify(f.tasks, never()).complete("parent");
        } else if (parentStatus == BpmTaskStatusEnum.APPROVING) {
            order.verify(f.tasks).setVariableLocal("parent", TASK_VARIABLE_STATUS, BpmTaskStatusEnum.APPROVE.getStatus());
            order.verify(f.tasks).complete("parent");
            verify(f.tasks, never()).resolveTask("parent");
        } else {
            verify(f.tasks, never()).complete("parent");
            verify(f.tasks, never()).resolveTask("parent");
            verify(f.tasks, never()).setVariableLocal(eq("parent"), eq(TASK_VARIABLE_STATUS), any());
        }
        verify(f.tasks, never()).setVariableLocal("parent", TASK_SIGN_PIC_URL, request.getSignPicUrl());
    }

    private static Stream<Arguments> signedChildParentStates() {
        return Stream.of(
                Arguments.of(BpmTaskSignTypeEnum.BEFORE, 1L, BpmTaskStatusEnum.RUNNING),
                Arguments.of(BpmTaskSignTypeEnum.BEFORE, 0L, BpmTaskStatusEnum.RUNNING),
                Arguments.of(BpmTaskSignTypeEnum.AFTER, 1L, BpmTaskStatusEnum.APPROVING),
                Arguments.of(BpmTaskSignTypeEnum.AFTER, 0L, BpmTaskStatusEnum.APPROVING),
                Arguments.of(BpmTaskSignTypeEnum.AFTER, 0L, BpmTaskStatusEnum.RUNNING));
    }

    @ParameterizedTest
    @EnumSource(value = BpmTaskSignTypeEnum.class, names = {"BEFORE", "AFTER"})
    void childSignatureFailurePreventsChildAndParentAdvancement(BpmTaskSignTypeEnum type) {
        Fixture f = new Fixture(true);
        when(f.task.getParentTaskId()).thenReturn("parent-" + type.name());
        var signatures = mock(ApprovalSignatureRecordService.class);
        ReflectionTestUtils.setField(f.service, "approvalSignatureRecordService", signatures);
        ReflectionTestUtils.setField(f.service, "handwrittenSignatureService", mock(BpmHandwrittenSignatureService.class));
        when(signatures.recordReviewSignature(any())).thenThrow(new IllegalStateException("签名失败"));
        var request = approval("加签人已核对").setSignPicUrl("/admin-api/infra/file/1/get/child.png")
                .setSignaturePassword("credential");

        assertThrows(IllegalStateException.class, () -> f.service.approveTaskFromDetail(1L, request));

        verify(f.tasks, never()).setVariableLocal(anyString(), anyString(), any());
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
        verify(f.tasks, never()).complete(anyString());
        verify(f.tasks, never()).resolveTask(anyString());
        verify(f.tasks, never()).createNativeTaskQuery();
        verifyNoInteractions(f.runtime);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void centerDelegatedRejectBindsCurrentRoundAndStopsIfRoundChangesAfterSigning(boolean changeRound) {
        Fixture f = new Fixture(true);
        prepareDelegate(f);
        var locals = new java.util.HashMap<String, Object>(Map.of(TASK_DELEGATION_ROUND, "delegation-round",
                TASK_VARIABLE_STATUS, BpmTaskStatusEnum.RUNNING.getStatus()));
        when(f.task.getTaskLocalVariables()).thenReturn(locals);
        doAnswer(call -> { locals.put(call.getArgument(1), call.getArgument(2)); return null; })
                .when(f.tasks).setVariableLocal(eq("task"), anyString(), any());
        when(f.query.list()).thenReturn(List.of(f.task));
        var end = new org.flowable.bpmn.model.EndEvent();
        end.setId("END");
        f.model.getMainProcess().addFlowElement(end);
        var changes = mock(org.flowable.engine.runtime.ChangeActivityStateBuilder.class, RETURNS_SELF);
        var executions = mock(org.flowable.engine.runtime.ExecutionQuery.class, RETURNS_SELF);
        when(f.runtime.createChangeActivityStateBuilder()).thenReturn(changes);
        when(f.runtime.createExecutionQuery()).thenReturn(executions);
        when(executions.list()).thenReturn(List.of());
        var signatures = mock(ApprovalSignatureRecordService.class);
        when(signatures.recordReviewSignature(any())).thenAnswer(call -> {
            cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewContext context = call.getArgument(0);
            assertEquals(ApprovalTaskReviewResult.REJECT, context.getResult());
            assertEquals("task", context.getSourceTaskId());
            assertEquals("delegation-round", context.getDelegationRound());
            if (changeRound) {
                locals.put(TASK_DELEGATION_ROUND, "new-delegation-round");
            }
            return ApprovalSignatureRecordResult.builder().unifiedSignatureId(5L).subjectId("signed-reject-subject")
                    .evidenceHash("reject-evidence").signatureImageFileUrl("/admin-api/infra/file/1/get/signed.png").build();
        });
        var permissions = mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);
        var provider = new BpmNativeApprovalTaskProvider(f.instances, mock(BpmProcessInstanceCopyService.class),
                f.service, f.tasks, permissions, mock(cn.iocoder.yudao.module.system.api.permission.RoleApi.class));
        var authority = mock(ApprovalFlowableTaskQueryService.class);
        ReflectionTestUtils.setField(provider, "centerQuery", authority);
        ReflectionTestUtils.setField(provider, "ownershipPolicy", mock(NativeApprovalOwnershipPolicy.class));
        var center = new ApprovalCenterServiceImpl(new ApprovalTaskProviderRegistry(List.of(provider)),
                permissions,
                mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class), signatures);
        var command = new ApprovalTaskReviewCommand().setModuleCode(ApprovalModuleCode.BPM)
                .setSourceTaskType("BPM_TASK_TODO").setSourceTaskId("task")
                .setBusinessKey("instance").setProcessInstanceId("instance")
                .setResult(ApprovalTaskReviewResult.REJECT).setReason("委派核查不通过").setSignaturePassword("credential");

        if (changeRound) {
            assertThrows(IllegalStateException.class, () -> center.reviewTask(1L, command));
            verify(f.tasks, never()).setVariableLocal(anyString(), anyString(), any());
            verify(f.instances, never()).updateProcessInstanceReject(any(), any());
            verify(changes, never()).changeState();
        } else {
            center.reviewTask(1L, command);
            var order = inOrder(signatures, f.tasks, f.instances, changes);
            order.verify(signatures).recordReviewSignature(any());
            order.verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_STATUS, BpmTaskStatusEnum.REJECT.getStatus());
            order.verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_REASON, "委派核查不通过");
            order.verify(f.instances).updateProcessInstanceReject(f.instance, "委派核查不通过");
            order.verify(changes).moveActivityIdsToSingleActivityId(List.of("CURRENT"), "END");
            order.verify(changes).changeState();
            assertEquals(BpmTaskStatusEnum.REJECT.getStatus(), locals.get(TASK_VARIABLE_STATUS));
        }
        verify(authority, times(2)).requireNativeTaskAuthority("task", 1L);
        verify(f.tasks, never()).resolveTask(anyString());
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
        verify(f.tasks, never()).complete(anyString());
    }

    @Test
    void signedDelegatePersistsSubmittedFieldsBeforeReturningTaskWithoutFinalApproval() {
        Fixture f = new Fixture(true);
        prepareDelegate(f);
        var stored = new java.util.HashMap<String, Object>(Map.of("inspectionResult", "pending", "lot", "L1",
                PROCESS_INSTANCE_VARIABLE_LAST_APPROVER_USER_ID, 2L, PROCESS_INSTANCE_VARIABLE_REASON, "原审批意见"));
        when(f.instance.getProcessVariables()).thenReturn(stored);
        doAnswer(call -> { stored.putAll(call.getArgument(1)); return null; })
                .when(f.runtime).setVariables(eq("instance"), anyMap());
        var signatures = mock(cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordService.class);
        var attachments = mock(cn.iocoder.yudao.module.bpm.approval.service.signature.BpmHandwrittenSignatureService.class);
        ReflectionTestUtils.setField(f.service, "approvalSignatureRecordService", signatures);
        ReflectionTestUtils.setField(f.service, "handwrittenSignatureService", attachments);
        when(signatures.recordReviewSignature(any())).thenReturn(
                cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordResult.builder()
                        .unifiedSignatureId(5L).evidenceHash("hash").build());
        var request = approval("委派核查完成").setVariables(Map.of("inspectionResult", "accepted"))
                .setSignPicUrl("/admin-api/infra/file/1/get/hand.png").setSignaturePassword("credential");

        try (var web = mockStatic(cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils.class)) {
            web.when(cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils::getLoginUserId).thenReturn(1L);
            f.service.approveTaskFromDetail(1L, request);
        }

        var order = inOrder(signatures, f.runtime, f.tasks);
        order.verify(signatures).recordReviewSignature(argThat(context -> "delegation-round".equals(context.getDelegationRound())));
        order.verify(f.runtime).setVariables("instance", Map.of("inspectionResult", "accepted"));
        order.verify(f.tasks).resolveTask("task");
        assertEquals("accepted", stored.get("inspectionResult"));
        assertEquals("L1", stored.get("lot"));
        assertEquals(2L, stored.get(PROCESS_INSTANCE_VARIABLE_LAST_APPROVER_USER_ID));
        assertEquals("原审批意见", stored.get(PROCESS_INSTANCE_VARIABLE_REASON));
        assertFalse(stored.containsKey(PROCESS_INSTANCE_VARIABLE_APPROVE_USER_SELECT_ASSIGNEES));
        verify(f.tasks).setVariableLocal("task", TASK_VARIABLE_STATUS, BpmTaskStatusEnum.RUNNING.getStatus());
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
        verify(f.tasks, never()).complete(anyString());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void delegateWithoutSubmittedFieldsStillReturnsTaskWithoutChangingProcessVariables(Map<String, Object> variables) {
        Fixture f = new Fixture(false);
        prepareDelegate(f);
        try (var web = mockStatic(cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils.class)) {
            web.when(cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils::getLoginUserId).thenReturn(1L);
            f.service.approveTask(1L, approval("核查完成").setVariables(variables));
        }
        verify(f.tasks).resolveTask("task");
        verifyNoInteractions(f.runtime);
        verify(f.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
    }

    private static void prepareDelegate(Fixture f) {
        when(f.task.getDelegationState()).thenReturn(org.flowable.task.api.DelegationState.PENDING);
        when(f.task.getOwner()).thenReturn("2");
        when(f.task.getTaskLocalVariables()).thenReturn(Map.of(TASK_DELEGATION_ROUND, "delegation-round"));
        var users = mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
        when(users.getUser(1L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO()
                .setId(1L).setNickname("被委派人"));
        when(users.getUser(2L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO()
                .setId(2L).setNickname("原审批人"));
        ReflectionTestUtils.setField(f.service, "adminUserApi", users);
    }

    @Test
    void completePageIsRequiredForEditableFormsNodeFormsAndUnselectedApprovers() {
        Fixture selecting = new Fixture(false);
        assertTrue(selecting.service.requiresDetailApproval(selecting.task, selecting.instance));
        Fixture fixed = new Fixture(false, 10);
        assertFalse(fixed.service.requiresDetailApproval(fixed.task, fixed.instance));
        when(fixed.task.getFormKey()).thenReturn("77");
        assertTrue(fixed.service.requiresDetailApproval(fixed.task, fixed.instance));
        when(fixed.task.getFormKey()).thenReturn(null);
        var field = new org.flowable.bpmn.model.ExtensionElement();
        field.setName("fieldsPermission");
        for (var pair : Map.of("field", "inspectionResult", "permission", "2").entrySet()) {
            var attribute = new org.flowable.bpmn.model.ExtensionAttribute();
            attribute.setName(pair.getKey()); attribute.setValue(pair.getValue()); field.addAttribute(attribute);
        }
        fixed.model.getFlowElement("CURRENT").addExtensionElement(field);
        assertTrue(fixed.service.requiresDetailApproval(fixed.task, fixed.instance));

        Fixture starter = new Fixture(false, 35);
        assertTrue(starter.service.requiresDetailApproval(starter.task, starter.instance));
        when(starter.instance.getProcessVariables()).thenReturn(Map.of(
                PROCESS_INSTANCE_VARIABLE_START_USER_SELECT_ASSIGNEES, Map.of("NEXT", List.of(2L))));
        assertFalse(starter.service.requiresDetailApproval(starter.task, starter.instance));
    }

    @Test
    void bpmOpinionBoundaryMatchesSigningAndRejectRemainsUnsigned() {
        Fixture valid = new Fixture(false);
        valid.service.approveTask(1L, approval("字".repeat(1000)));
        verify(valid.tasks).complete(eq("task"), anyMap(), eq(true));
        Fixture tooLong = new Fixture(false);
        assertThrows(IllegalArgumentException.class, () -> tooLong.service.approveTask(1L, approval("字".repeat(1001))));
        assertThrows(IllegalArgumentException.class, () -> tooLong.service.rejectTask(1L, rejection("字".repeat(1001))));
        verify(tooLong.tasks, never()).complete(anyString(), anyMap(), anyBoolean());
        verifyNoInteractions(tooLong.runtime);
        Fixture rejected = new Fixture(true);
        when(rejected.query.list()).thenReturn(List.of());
        var signatures = mock(cn.iocoder.yudao.module.bpm.approval.service.signature.ApprovalSignatureRecordService.class);
        ReflectionTestUtils.setField(rejected.service, "approvalSignatureRecordService", signatures);
        rejected.service.rejectTask(1L, rejection("字".repeat(1000)));
        verify(rejected.instances).updateProcessInstanceReject(rejected.instance, "字".repeat(1000));
        verifyNoInteractions(signatures);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(approval("字".repeat(1000))).isEmpty());
            assertFalse(validator.validate(approval("字".repeat(1001))).isEmpty());
            assertTrue(validator.validate(rejection("字".repeat(1000))).isEmpty());
            assertFalse(validator.validate(rejection("字".repeat(1001))).isEmpty());
        }
    }

    private static class Fixture {
        final BpmTaskServiceImpl service = new BpmTaskServiceImpl();
        final TaskService tasks = mock(TaskService.class);
        final TaskQuery query = mock(TaskQuery.class, RETURNS_SELF);
        final RuntimeService runtime = mock(RuntimeService.class);
        final BpmProcessInstanceService instances = mock(BpmProcessInstanceService.class);
        final BpmModelService models = mock(BpmModelService.class);
        final ProcessInstance instance = mock(ProcessInstance.class);
        final BpmnModel model;
        final Task task = mock(Task.class);

        Fixture(boolean signatureRequired) {
            this(signatureRequired, 34);
        }

        Fixture(boolean signatureRequired, int nextCandidateStrategy) {
            when(task.getId()).thenReturn("task");
            when(task.getAssignee()).thenReturn("1");
            when(task.getProcessInstanceId()).thenReturn("instance");
            when(task.getProcessDefinitionId()).thenReturn("ordinary-process:1:definition");
            when(task.getTaskDefinitionKey()).thenReturn("CURRENT");
            when(tasks.createTaskQuery()).thenReturn(query);
            when(query.singleResult()).thenReturn(task);
            when(instances.getProcessInstance("instance")).thenReturn(instance);
            when(instance.getProcessVariables()).thenReturn(Map.of());
            String xml = """
                    <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                        xmlns:flowable="http://flowable.org/bpmn" targetNamespace="test">
                      <process id="ordinary-process" isExecutable="true">
                        <userTask id="CURRENT"><extensionElements>
                          <flowable:reasonRequire>true</flowable:reasonRequire>
                          <flowable:signEnable>%s</flowable:signEnable>
                        </extensionElements></userTask>
                        <userTask id="NEXT" name="Next approver"><extensionElements>
                          <flowable:candidateStrategy>%s</flowable:candidateStrategy>
                        </extensionElements></userTask>
                        <sequenceFlow id="toNext" sourceRef="CURRENT" targetRef="NEXT"/>
                      </process>
                    </definitions>
                    """.formatted(signatureRequired, nextCandidateStrategy);
            model = BpmnModelUtils.getBpmnModel(xml.getBytes(StandardCharsets.UTF_8));
            when(models.getBpmnModelByDefinitionId("ordinary-process:1:definition")).thenReturn(model);
            ReflectionTestUtils.setField(service, "taskService", tasks);
            ReflectionTestUtils.setField(service, "runtimeService", runtime);
            ReflectionTestUtils.setField(service, "processInstanceService", instances);
            ReflectionTestUtils.setField(service, "modelService", models);
            clearInvocations(tasks, query, runtime, instances, models);
        }
    }
}
