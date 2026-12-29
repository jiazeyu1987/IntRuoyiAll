package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.approval.adapter.DccRegistrationCertificateApprovalStatusListener;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateBpmBindingDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateBpmBindingMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateGrantMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.grant.DccRegistrationCertificateGrantService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadService;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_BPM_CANDIDATE_EMPTY;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.APPROVER_ROLE_CODE;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.PROCESS_DEFINITION_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.util.ReflectionTestUtils.invokeMethod;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DccRegistrationCertificateBpmIntegrationTest {

    private static final Long TENANT_ID = 1L;
    private static final Long ACTOR_ID = 99L;
    private static final Long REQUEST_ID = 1001L;

    @Mock
    private DccRegistrationCertificateAccessRequestMapper requestMapper;
    @Mock
    private DccRegistrationCertificateAccessRequestFileMapper requestFileMapper;
    @Mock
    private DccRegistrationCertificateBpmBindingMapper bindingMapper;
    @Mock
    private DccRegistrationCertificateGrantMapper grantMapper;
    @Mock
    private DccRegistrationCertificateGrantService grantService;
    @Mock
    private BpmProcessInstanceApi bpmProcessInstanceApi;
    @Mock
    private MdmCompanyScopeApi companyScopeApi;
    @Mock
    private RoleApi roleApi;
    @Mock
    private PermissionApi permissionApi;
    @Mock
    private DccRegistrationCertificateBusinessClock businessClock;
    @Mock
    private DccRegistrationCertificateRenewalService renewalService;
    @Mock
    private DccRegistrationCertificateUploadService uploadService;
    @Mock
    private DccRegistrationCertificateChangeService changeService;
    @Mock
    private DccRegistrationCertificateApprovalService listenerApprovalService;

    private DccRegistrationCertificateApprovalService service;
    private DccRegistrationCertificateApprovalStatusListener listener;

    @org.mockito.Mock
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.handling.DccRegistrationHandlingTaskService registrationHandlingTasks;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        lenient().when(requestMapper.currentCertificateType(TENANT_ID, 2001L)).thenReturn("DOMESTIC");
        lenient().when(permissionApi.getRegistrationScopes()).thenReturn(java.util.Map.of(
                1L, Set.of("DOMESTIC"), 110L, Set.of("DOMESTIC"), 120L, Set.of("DOMESTIC", "FDA"),
                121L, Set.of("DOMESTIC"), 1490L, Set.of("DOMESTIC"), 130L, Set.of("CE")));
        lenient().when(businessClock.now()).thenReturn(java.time.LocalDateTime.of(2026,10,30,10,0));
        service = new DccRegistrationCertificateApprovalService(
                requestMapper, bindingMapper, grantMapper, grantService,
                bpmProcessInstanceApi, companyScopeApi, roleApi, permissionApi,
                businessClock, renewalService, uploadService, changeService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "registrationHandlingTasks", registrationHandlingTasks);
        lenient().when(roleApi.getRoleByCode(APPROVER_ROLE_CODE)).thenReturn(approverRole());
        listener = new DccRegistrationCertificateApprovalStatusListener(listenerApprovalService);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void localStartPersistsStableBusinessKeyAndExcludesSelfAndSuperAdmin() {
        when(permissionApi.hasAnyRoles(1L, "super_admin")).thenReturn(true);
        var saved = startAndRead(submittedRequest(), List.of(1L, ACTOR_ID, 120L, 110L), List.of(110L, 120L));
        assertEquals("VIEW_OLD_CERTIFICATE", saved.getRequestType());
        verify(permissionApi, atLeastOnce()).hasAnyRoles(1L, "super_admin");
        var denied = assertThrows(ServiceException.class, () ->
                service.requireApprovalDetailRequest(TENANT_ID, 1L, REQUEST_ID, "DCC-LOCAL:1001"));
        assertEquals(REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT.getCode(), denied.getCode());
    }

    @Test
    void onlyManagersOfThisTypeAreFrozenAndRevocationBlocksReview() {
        startAndRead(submittedDownloadRequest(), List.of(110L, 120L, 130L, 140L), List.of(110L, 120L));
        when(permissionApi.getRegistrationScopes()).thenReturn(java.util.Map.of(110L, Set.of("CE")));
        assertThrows(ServiceException.class, () ->
                service.requireApprovalDetailRequest(TENANT_ID, 110L, REQUEST_ID, "DCC-LOCAL:1001"));
    }

    @Test
    void downloadUsesAllEligibleRoleMembersWithoutCompanyScopeExpansion() {
        var saved = startAndRead(submittedDownloadRequest(), List.of(ACTOR_ID, 1490L, 1L), List.of(1L, 1490L));
        assertEquals("DOWNLOAD_FILE", saved.getRequestType());
        assertEquals(10L, saved.getOwnerCompanyId());
        verifyNoInteractions(companyScopeApi);
    }

    @Test
    void uploadPreservesCertificateSummaryForTheAssignedReviewer() {
        var saved = startAndRead(submittedUploadRequest(), List.of(ACTOR_ID, 120L), List.of(120L));
        assertCertificateSummary(saved, "UPLOAD_CERTIFICATE", "注册证上传审批 国械注准20263000001");
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(Set.of(121L));
        // 已离开审批角色和后来才加入角色的用户，都不能凭这条绑定查看审批详情。
        for (long id : List.of(120L, 121L)) {
            var denied = assertThrows(ServiceException.class, () ->
                    service.requireApprovalDetailRequest(TENANT_ID, id, REQUEST_ID, "DCC-LOCAL:1001"));
            assertEquals(REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT.getCode(), denied.getCode());
        }
    }

    @Test
    void downloadPreservesCertificateNumberAndLegacyTitleFields() {
        var saved = startAndRead(submittedDownloadRequest(), List.of(ACTOR_ID, 120L), List.of(120L));
        assertEquals("DOWNLOAD_FILE", saved.getRequestType());
        assertEquals("request-1001", saved.getRequestKey());
        var detail = JsonUtils.parseObject(saved.getDetailJson(), Map.class);
        assertEquals("国械注准20263000001", detail.get("certificateNo"));
        assertEquals(List.of(990819182), detail.get("businessFileIds"));
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("requestType", saved.getRequestType());
        variables.put("requestKey", saved.getRequestKey());
        invokeMethod(DccRegistrationCertificateApprovalService.class,
                "addRegistrationCertificateAccessSummaryVariables", variables, saved);
        String name = invokeMethod(DccRegistrationCertificateApprovalService.class,
                "buildRegistrationCertificateAccessApprovalName", variables);
        assertEquals("注册证下载审批 示例医疗器械有限公司 一次性使用无菌导管", name);
        assertEquals("国械注准20263000001", variables.get("certificateNo"));
        assertEquals("DOWNLOAD_FILE", variables.get("requestType"));
        assertEquals("request-1001", variables.get("requestKey"));
    }

    @Test
    void renewalRetainsOperationAndCertificateSummaryAfterLocalBinding() {
        var request = submittedUploadRequest();
        request.setDetailJson(registrationCertificateDetail("RENEWAL_CERTIFICATE"));
        var saved = startAndRead(request, List.of(ACTOR_ID, 120L), List.of(120L));
        assertCertificateSummary(saved, "RENEWAL_CERTIFICATE", "注册证延续审批 国械注准20263000001");
    }

    @Test
    void changeRetainsOperationAndCertificateSummaryAfterLocalBinding() {
        var request = submittedUploadRequest();
        request.setDetailJson(registrationCertificateDetail("CHANGE_CERTIFICATE"));
        var saved = startAndRead(request, List.of(ACTOR_ID, 120L), List.of(120L));
        assertCertificateSummary(saved, "CHANGE_CERTIFICATE", "注册证变更审批 国械注准20263000001");
    }

    @Test
    void callerCannotOverrideLocalModeApproverRoleOrCandidateList() {
        assertEquals(List.of("requestId"), Arrays.stream(DccRegistrationCertificateApprovalStartCommand.class
                .getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList());
        var request = submittedRequest();
        request.setDetailJson("""
                {"approvalMode":"BPM","candidateUserIds":[99,130],"approverRoleCode":"super_admin",
                 "processDefinitionKey":"other-process","permission":"other-permission"}
                """);
        startAndRead(request, List.of(120L), List.of(120L));
        verify(roleApi, atLeastOnce()).getRoleByCode("dcc_registration_certificate_approver");
        verify(permissionApi, atLeastOnce()).getUserRoleIdListByRoleIds(List.of(8L));
        assertThrows(ServiceException.class, () ->
                service.requireApprovalDetailRequest(TENANT_ID, 130L, REQUEST_ID, "DCC-LOCAL:1001"));
    }

    private DccRegistrationCertificateAccessRequestDO startAndRead(
            DccRegistrationCertificateAccessRequestDO request, List<Long> members, List<Long> expected) {
        String originalDetail = request.getDetailJson();
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(request);
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(new LinkedHashSet<>(members));
        when(bindingMapper.insert(any(DccRegistrationCertificateBpmBindingDO.class))).thenReturn(1);
        when(requestMapper.updateById(any(DccRegistrationCertificateAccessRequestDO.class))).thenReturn(1);
        var result = service.startNativeApproval(TENANT_ID, ACTOR_ID,
                new DccRegistrationCertificateApprovalStartCommand(REQUEST_ID));

        assertEquals(REQUEST_ID, result.requestId());
        assertEquals("DCC_REG_CERT_ACCESS:1001", result.businessKey());
        assertEquals("DCC-LOCAL:1001", result.processInstanceId());
        assertEquals("BPM_BOUND", result.status());
        assertEquals(List.of(), result.grantIds());
        var bindingCaptor = ArgumentCaptor.forClass(DccRegistrationCertificateBpmBindingDO.class);
        verify(bindingMapper).insert(bindingCaptor.capture());
        var binding = bindingCaptor.getValue();
        assertEquals(REQUEST_ID, binding.getRequestId());
        assertEquals(TENANT_ID, binding.getTenantId());
        assertEquals(result.businessKey(), binding.getBusinessKey());
        assertEquals(result.processInstanceId(), binding.getBpmProcessInstanceId());
        assertEquals("RUNNING", binding.getStatus());
        assertEquals(java.time.LocalDateTime.of(2026, 10, 30, 10, 0), binding.getCreatedAt());
        Map<?, ?> snapshot = JsonUtils.parseObject(binding.getDetailJson(), Map.class);
        assertEquals("LOCAL", snapshot.get("approvalMode"));
        List<?> ids = (List<?>) snapshot.get("candidateUserIds");
        assertEquals(expected, ids.stream().map(id -> Long.valueOf(id.toString())).toList());
        var requestCaptor = ArgumentCaptor.forClass(DccRegistrationCertificateAccessRequestDO.class);
        verify(requestMapper).updateById(requestCaptor.capture());
        var saved = requestCaptor.getValue();
        assertEquals(REQUEST_ID, saved.getId());
        assertEquals(ACTOR_ID, saved.getRequesterUserId());
        assertEquals("BPM_BOUND", saved.getStatus());
        assertEquals(result.processInstanceId(), saved.getBpmProcessInstanceId());
        assertEquals(originalDetail, saved.getDetailJson());
        when(bindingMapper.selectByRequestId(TENANT_ID, REQUEST_ID)).thenReturn(binding);
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(saved);
        for (Long id : expected) {
            assertSame(saved, service.requireApprovalDetailRequest(TENANT_ID, id, REQUEST_ID, result.processInstanceId()));
        }
        assertSame(saved, service.requireApprovalDetailRequest(TENANT_ID, ACTOR_ID, REQUEST_ID, result.processInstanceId()));
        verifyNoInteractions(bpmProcessInstanceApi, companyScopeApi);
        return saved;
    }

    private static void assertCertificateSummary(DccRegistrationCertificateAccessRequestDO saved,
                                                  String operation, String expectedTitle) {
        assertEquals("UPLOAD_CERTIFICATE", saved.getRequestType());
        var detail = JsonUtils.parseObject(saved.getDetailJson(), Map.class);
        assertEquals(operation, detail.get("operation"));
        assertEquals("国械注准20263000001", detail.get("certificateNo"));
        assertEquals("III类", detail.get("classification"));
        assertEquals("一次性使用无菌导管", detail.get("productName"));
        assertEquals("示例医疗器械有限公司", detail.get("ownerCompanyName"));
        // 历史流程标题工具独立验证，本地绑定不创建外部流程。
        Map<String, Object> variables = new LinkedHashMap<>();
        invokeMethod(DccRegistrationCertificateApprovalService.class,
                "addRegistrationCertificateSummaryVariables", variables, saved);
        String title = invokeMethod(DccRegistrationCertificateApprovalService.class,
                "buildRegistrationCertificateApprovalName", variables);
        assertEquals(expectedTitle, title);
        assertEquals(operation, variables.get("requestOperation"));
        assertEquals("国械注准20263000001", variables.get("certificateNo"));
        assertEquals("III类", variables.get("classification"));
        assertEquals("一次性使用无菌导管", variables.get("productName"));
        assertEquals("示例医疗器械有限公司", variables.get("ownerCompanyName"));
    }

    @Test
    void accessRequestControllerMustWireSubmittedRequestIntoNativeApproval() {
        assertTrue(Arrays.stream(cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.accessrequest
                        .DccRegistrationCertificateAccessRequestController.class.getDeclaredConstructors())
                .anyMatch(constructor -> Arrays.asList(constructor.getParameterTypes())
                        .contains(DccRegistrationCertificateApprovalService.class)),
                "access request submission must use the registration approval service after durable request persistence");
        try {
            var submit = cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.accessrequest
                    .DccRegistrationCertificateAccessRequestController.class.getDeclaredMethod(
                            "submit", String.class,
                            cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.accessrequest.vo
                                    .DccRegistrationCertificateAccessRequestSubmitReqVO.class);
            assertTrue(submit.isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class),
                    "access request persistence and approval binding must share one rollback boundary");
        } catch (NoSuchMethodException ex) {
            throw new AssertionError(ex);
        }
    }

    @Test
    void duplicateStartReplaysBindingWithoutCreatingAnotherNativeProcess() {
        DccRegistrationCertificateAccessRequestDO request = submittedRequest();
        request.setStatus("BPM_BOUND");
        request.setBpmProcessInstanceId("proc-1001");
        DccRegistrationCertificateBpmBindingDO binding = runningBinding();
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(request);
        when(bindingMapper.selectByRequestId(TENANT_ID, REQUEST_ID)).thenReturn(binding);

        DccRegistrationCertificateApprovalResult result = service.startNativeApproval(
                TENANT_ID, ACTOR_ID,
                new DccRegistrationCertificateApprovalStartCommand(REQUEST_ID));

        assertEquals("proc-1001", result.processInstanceId());
        assertEquals("BPM_BOUND", result.status());
        verify(bpmProcessInstanceApi, never()).createProcessInstance(any(), any());
        verify(companyScopeApi, never()).resolveRecipientUserIds(any(), any(), any());
    }

    @Test
    void emptyCandidatesFailClosedBeforeBpmCreate() {
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(submittedRequest());
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(Set.of(ACTOR_ID));
        assertStartRejected(REGISTRATION_CERTIFICATE_ACCESS_BPM_CANDIDATE_EMPTY.getCode());
        verify(bindingMapper, never()).insert(any(DccRegistrationCertificateBpmBindingDO.class));
    }

    @Test
    void disabledOrMismatchedApproverRolePreventsBinding() {
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(submittedRequest());
        var disabled = approverRole();
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        var other = approverRole();
        other.setCode("super_admin");
        when(roleApi.getRoleByCode(APPROVER_ROLE_CODE)).thenReturn(disabled, other, null);
        for (int i = 0; i < 3; i++) {
            assertStartRejected(REGISTRATION_CERTIFICATE_ACCESS_BPM_CANDIDATE_EMPTY.getCode());
        }
        verifyNoInteractions(permissionApi);
        verify(bindingMapper, never()).insert(any(DccRegistrationCertificateBpmBindingDO.class));
    }

    @Test
    void localBindingInsertMustAffectExactlyOneRow() {
        var request = submittedRequest();
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(request);
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(Set.of(120L));
        when(bindingMapper.insert(any(DccRegistrationCertificateBpmBindingDO.class))).thenReturn(0, 2);
        assertStartRejected(REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT.getCode());
        assertStartRejected(REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT.getCode());
        assertEquals("SUBMITTED", request.getStatus());
        org.junit.jupiter.api.Assertions.assertNull(request.getBpmProcessInstanceId());
    }

    @Test
    void localBindingFailurePropagatesOriginalFailureAndDoesNotUpdateRequest() {
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(submittedRequest());
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(Set.of(120L));
        var failure = new IllegalStateException("binding storage unavailable");
        doThrow(failure).when(bindingMapper).insert(any(DccRegistrationCertificateBpmBindingDO.class));
        var thrown = assertThrows(IllegalStateException.class, () -> service.startNativeApproval(
                TENANT_ID, ACTOR_ID, new DccRegistrationCertificateApprovalStartCommand(REQUEST_ID)));
        assertSame(failure, thrown);
        verify(requestMapper, never()).updateById(any(DccRegistrationCertificateAccessRequestDO.class));
        verifyNoInteractions(bpmProcessInstanceApi, companyScopeApi);
    }

    private void assertStartRejected(Integer expectedCode) {
        var thrown = assertThrows(ServiceException.class, () -> service.startNativeApproval(
                TENANT_ID, ACTOR_ID, new DccRegistrationCertificateApprovalStartCommand(REQUEST_ID)));
        assertEquals(expectedCode, thrown.getCode());
        verify(requestMapper, never()).updateById(any(DccRegistrationCertificateAccessRequestDO.class));
        verifyNoInteractions(bpmProcessInstanceApi, companyScopeApi);
    }

    @Test
    void concurrentDuplicateReplaysCommittedWinnerWithoutCreatingOrCancellingAnExternalProcess() {
        var request = submittedRequest();
        var winnerRequest = submittedRequest();
        winnerRequest.setStatus("BPM_BOUND");
        winnerRequest.setBpmProcessInstanceId("proc-winner");
        var winner = runningBinding();
        winner.setBpmProcessInstanceId("proc-winner");
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(request, winnerRequest);
        when(bindingMapper.selectByRequestId(TENANT_ID, REQUEST_ID)).thenReturn(null, winner);
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(Set.of(120L));
        doThrow(new DuplicateKeyException("winner committed"))
                .when(bindingMapper).insert(any(DccRegistrationCertificateBpmBindingDO.class));

        var result = service.startNativeApproval(TENANT_ID, ACTOR_ID,
                new DccRegistrationCertificateApprovalStartCommand(REQUEST_ID));

        assertEquals("proc-winner", result.processInstanceId());
        assertEquals("DCC_REG_CERT_ACCESS:1001", result.businessKey());
        assertEquals("BPM_BOUND", result.status());
        assertEquals("SUBMITTED", request.getStatus());
        verify(requestMapper, never()).updateById(any(DccRegistrationCertificateAccessRequestDO.class));
        verifyNoInteractions(bpmProcessInstanceApi, companyScopeApi);
    }

    @Test
    void updateFailurePropagatesOriginalFailureWithinLocalTransaction() throws NoSuchMethodException {
        when(requestMapper.selectById(REQUEST_ID)).thenReturn(submittedRequest());
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(Set.of(120L));
        when(bindingMapper.insert(any(DccRegistrationCertificateBpmBindingDO.class))).thenReturn(1);
        var databaseFailure = new IllegalStateException("request update failed");
        doThrow(databaseFailure).when(requestMapper).updateById(any(DccRegistrationCertificateAccessRequestDO.class));
        var thrown = assertThrows(IllegalStateException.class, () -> service.startNativeApproval(
                TENANT_ID, ACTOR_ID, new DccRegistrationCertificateApprovalStartCommand(REQUEST_ID)));
        assertSame(databaseFailure, thrown);
        var transaction = DccRegistrationCertificateApprovalService.class.getMethod("startNativeApproval",
                Long.class, Long.class, DccRegistrationCertificateApprovalStartCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertTrue(Arrays.asList(transaction.rollbackFor()).contains(Exception.class));
        verify(bindingMapper).insert(any(DccRegistrationCertificateBpmBindingDO.class));
        verifyNoInteractions(bpmProcessInstanceApi, companyScopeApi);
    }

    @Test
    void nativeTerminalEventsDelegateToApprovalServiceWithStableCallbackKey() {
        TenantContextHolder.setTenantId(TENANT_ID);
        BpmProcessInstanceStatusEvent approve = new BpmProcessInstanceStatusEvent("test")
                .setId("proc-approve")
                .setProcessDefinitionKey(PROCESS_DEFINITION_KEY)
                .setBusinessKey("DCC_REG_CERT_ACCESS:1001")
                .setStatus(BpmProcessInstanceStatusEnum.APPROVE.getStatus())
                .setActorUserId(200L);

        listener.onApplicationEvent(approve);

        ArgumentCaptor<cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalCallbackCommand>
                approveCaptor = ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalCallbackCommand.class);
        verify(listenerApprovalService).approve(eq(TENANT_ID), eq(200L), approveCaptor.capture());
        assertEquals("proc-approve", approveCaptor.getValue().bpmProcessInstanceId());
        assertEquals("BPM:proc-approve:2", approveCaptor.getValue().approvalKey());

        BpmProcessInstanceStatusEvent reject = new BpmProcessInstanceStatusEvent("test")
                .setId("proc-reject")
                .setProcessDefinitionKey(PROCESS_DEFINITION_KEY)
                .setBusinessKey("DCC_REG_CERT_ACCESS:1002")
                .setStatus(BpmProcessInstanceStatusEnum.REJECT.getStatus())
                .setReason("材料不完整")
                .setActorUserId(201L);
        listener.onApplicationEvent(reject);
        verify(listenerApprovalService).reject(eq(TENANT_ID), eq(201L), any());

        BpmProcessInstanceStatusEvent cancel = new BpmProcessInstanceStatusEvent("test")
                .setId("proc-cancel")
                .setProcessDefinitionKey(PROCESS_DEFINITION_KEY)
                .setBusinessKey("DCC_REG_CERT_ACCESS:1003")
                .setStatus(BpmProcessInstanceStatusEnum.CANCEL.getStatus())
                .setReason("申请人撤回")
                .setActorUserId(ACTOR_ID);
        listener.onApplicationEvent(cancel);
        verify(listenerApprovalService).cancelFromNative(eq(TENANT_ID), eq(ACTOR_ID), any());
    }

    @Test
    void unrelatedNativeProcessDoesNotInvokeRegistrationApproval() {
        TenantContextHolder.setTenantId(TENANT_ID);
        BpmProcessInstanceStatusEvent event = new BpmProcessInstanceStatusEvent("test")
                .setId("proc-other").setProcessDefinitionKey("other-process")
                .setStatus(BpmProcessInstanceStatusEnum.APPROVE.getStatus()).setActorUserId(200L);

        listener.onApplicationEvent(event);

        verify(listenerApprovalService, never()).approve(any(), any(), any());
        verify(listenerApprovalService, never()).reject(any(), any(), any());
        verify(listenerApprovalService, never()).cancelFromNative(any(), any(), any());
    }

    @Test
    void registrationNativeProcessUnknownTerminalStatusFailsFast() {
        TenantContextHolder.setTenantId(TENANT_ID);
        BpmProcessInstanceStatusEvent event = new BpmProcessInstanceStatusEvent("test")
                .setId("proc-unknown")
                .setProcessDefinitionKey(PROCESS_DEFINITION_KEY)
                .setBusinessKey("DCC_REG_CERT_ACCESS:1004")
                .setStatus(999)
                .setActorUserId(200L);

        ServiceException error = assertThrows(ServiceException.class, () -> listener.onApplicationEvent(event));

        assertEquals(REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT.getCode(), error.getCode());
        verify(listenerApprovalService, never()).approve(any(), any(), any());
        verify(listenerApprovalService, never()).reject(any(), any(), any());
        verify(listenerApprovalService, never()).cancelFromNative(any(), any(), any());
    }

    private static DccRegistrationCertificateAccessRequestDO submittedRequest() {
        DccRegistrationCertificateAccessRequestDO request = DccRegistrationCertificateAccessRequestDO.builder()
                .id(REQUEST_ID).ownerCompanyId(10L).certificateId(2001L).requesterUserId(ACTOR_ID)
                .requestType("VIEW_OLD_CERTIFICATE").requestKey("request-1001").purpose("legacy review")
                .status("SUBMITTED").build();
        request.setTenantId(TENANT_ID);
        return request;
    }

    private static DccRegistrationCertificateAccessRequestDO submittedUploadRequest() {
        DccRegistrationCertificateAccessRequestDO request = submittedRequest();
        request.setRequestType("UPLOAD_CERTIFICATE");
        request.setDetailJson(registrationCertificateDetail("UPLOAD_CERTIFICATE"));
        return request;
    }

    private static DccRegistrationCertificateAccessRequestDO submittedDownloadRequest() {
        DccRegistrationCertificateAccessRequestDO request = submittedRequest();
        request.setRequestType("DOWNLOAD_FILE");
        request.setDetailJson("""
                {
                  "requestType": "DOWNLOAD_FILE",
                  "ownerCompanyName": "示例医疗器械有限公司",
                  "certificateName": "一次性使用无菌导管",
                  "certificateNo": "国械注准20263000001",
                  "businessFileIds": [990819182]
                }
                """);
        return request;
    }

    private static String registrationCertificateDetail(String operation) {
        return """
                {
                  "operation": "%s",
                  "certificateNo": "国械注准20263000001",
                  "classification": "III类",
                  "productName": "一次性使用无菌导管",
                  "ownerCompanyName": "示例医疗器械有限公司"
                }
                """.formatted(operation);
    }

    private static DccRegistrationCertificateBpmBindingDO runningBinding() {
        DccRegistrationCertificateBpmBindingDO binding = DccRegistrationCertificateBpmBindingDO.builder()
                .id(9001L).requestId(REQUEST_ID).businessKey("DCC_REG_CERT_ACCESS:1001")
                .bpmProcessInstanceId("proc-1001").status("RUNNING").build();
        binding.setTenantId(TENANT_ID);
        return binding;
    }

    private static RoleRespDTO approverRole() {
        RoleRespDTO role = new RoleRespDTO();
        role.setId(8L);
        role.setCode(APPROVER_ROLE_CODE);
        role.setName("注册证文控审批");
        role.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return role;
    }
}
