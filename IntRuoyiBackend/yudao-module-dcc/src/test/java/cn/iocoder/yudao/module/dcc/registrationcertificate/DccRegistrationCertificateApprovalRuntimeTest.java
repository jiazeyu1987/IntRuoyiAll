package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateBpmBindingDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateGrantDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateBpmBindingMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateGrantMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalCallbackCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.grant.DccRegistrationCertificateGrantService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalService;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_APPROVAL_REJECT_REASON_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_STATUS_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_WITHDRAW_CONFLICT;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.APPROVER_ROLE_CODE;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.APPROVAL_PERMISSION;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.REQUEST_TYPE_UPLOAD_CERTIFICATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class DccRegistrationCertificateApprovalRuntimeTest {

    private static final Long TENANT_ID = 1L;
    private static final Long ACTOR_ID = 99L;

    @Test
    void downloadTitleUsesCompanyAndCertificateNameInsteadOfNumber() {
        var values = java.util.Map.<String,Object>of("requestType", "DOWNLOAD_FILE",
                "ownerCompanyName", "测试公司", "certificateName", "球囊注册证", "certificateNo", "CE-123");
        assertEquals("注册证下载审批 测试公司 球囊注册证",
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                        DccRegistrationCertificateApprovalService.class, "buildRegistrationCertificateAccessApprovalName", values));
    }

    @Mock
    private DccRegistrationCertificateAccessRequestMapper requestMapper;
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
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService productBindings;
    private DccRegistrationCertificateApprovalService service;

    @org.mockito.Mock
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.handling.DccRegistrationHandlingTaskService registrationHandlingTasks;

    @BeforeEach
    void setUp() {
        service = new DccRegistrationCertificateApprovalService(
                requestMapper, bindingMapper, grantMapper, grantService,
                bpmProcessInstanceApi, companyScopeApi, roleApi, permissionApi,
                businessClock, renewalService, uploadService, changeService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "registrationHandlingTasks", registrationHandlingTasks);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "productBindings", productBindings);
        RoleRespDTO manager = new RoleRespDTO();
        manager.setId(8L);
        manager.setCode(APPROVER_ROLE_CODE);
        manager.setStatus(CommonStatusEnum.ENABLE.getStatus());
        lenient().when(roleApi.getRoleByCode(APPROVER_ROLE_CODE)).thenReturn(manager);
        lenient().when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(java.util.Set.of(200L));
        lenient().when(permissionApi.getRegistrationScopes()).thenReturn(java.util.Map.of(
                200L, java.util.Set.of("CE", "FDA"), 201L, java.util.Set.of("DOMESTIC")));
        lenient().when(requestMapper.currentCertificateType(TENANT_ID, 2001L)).thenReturn("CE");
        lenient().when(businessClock.now()).thenReturn(LocalDateTime.of(2026, 10, 30, 12, 0));
        lenient().when(requestMapper.updateById(any(DccRegistrationCertificateAccessRequestDO.class))).thenReturn(1);
        lenient().when(bindingMapper.updateById(any(DccRegistrationCertificateBpmBindingDO.class))).thenReturn(1);
        lenient().when(grantMapper.updateById(any(DccRegistrationCertificateGrantDO.class))).thenReturn(1);
    }

    @Test
    void ceWithoutOptionalCertificateNumberStartsNativeApproval() {
        assertUploadWithoutCertificateNumberStarts("CE");
    }

    @Test
    void approvalDetailRequiresExactBindingAndTenantEvenForRequester() {
        var request = request("BPM_BOUND");
        request.setBpmProcessInstanceId("proc-1");
        var binding = binding("RUNNING");
        when(requestMapper.selectById(1001L)).thenReturn(request);
        when(bindingMapper.selectByRequestId(TENANT_ID, 1001L)).thenReturn(binding);
        assertEquals(request, service.requireApprovalDetailRequest(TENANT_ID, ACTOR_ID, 1001L, "proc-1"));
        assertThrows(ServiceException.class,
                () -> service.requireApprovalDetailRequest(TENANT_ID, ACTOR_ID, 1001L, "proc-other"));
        request.setTenantId(2L);
        assertThrows(ServiceException.class,
                () -> service.requireApprovalDetailRequest(TENANT_ID, ACTOR_ID, 1001L, "proc-1"));
    }

    @Test
    void approvalDetailRequiresFrozenCandidateAndRegistrationManagerRole() {
        var request = request("BPM_BOUND");
        request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setBpmProcessInstanceId("proc-1");
        var binding = binding("RUNNING");
        binding.setDetailJson("{\"candidateUserIds\":[200]}");
        when(requestMapper.selectById(1001L)).thenReturn(request);
        when(bindingMapper.selectByRequestId(TENANT_ID, 1001L)).thenReturn(binding);
        var role = new RoleRespDTO();
        role.setId(8L); role.setCode(APPROVER_ROLE_CODE); role.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(roleApi.getRoleByCode(APPROVER_ROLE_CODE)).thenReturn(role);
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(java.util.Set.of(200L, 201L));
        assertEquals(request, service.requireApprovalDetailRequest(TENANT_ID, 200L, 1001L, "proc-1"));
        assertThrows(ServiceException.class,
                () -> service.requireApprovalDetailRequest(TENANT_ID, 201L, 1001L, "proc-1"));
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(java.util.Set.of(201L));
        assertThrows(ServiceException.class,
                () -> service.requireApprovalDetailRequest(TENANT_ID, 200L, 1001L, "proc-1"));
    }

    @Test
    void fdaWithoutDomesticCertificateNumberStartsNativeApproval() {
        assertUploadWithoutCertificateNumberStarts("FDA");
    }

    private void assertUploadWithoutCertificateNumberStarts(String certificateType) {
        var request = request("SUBMITTED");
        request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                "operation", "UPLOAD_CERTIFICATE", "productName", "审批产品", "classification", "II",
                "ownerCompanyName", "持证业务公司", "factsJson", "{\"certificateType\":\"" + certificateType + "\"}")));
        when(requestMapper.selectById(request.getId())).thenReturn(request);
        var role = new RoleRespDTO();
        role.setId(8L);
        role.setCode(APPROVER_ROLE_CODE);
        role.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(roleApi.getRoleByCode(APPROVER_ROLE_CODE)).thenReturn(role);
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(java.util.Set.of(200L));
        when(bindingMapper.insert(any(DccRegistrationCertificateBpmBindingDO.class))).thenReturn(1);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(TENANT_ID);
        try {
            var result = service.startNativeApproval(TENANT_ID, ACTOR_ID,
                    new cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand(request.getId()));
            assertEquals("BPM_BOUND", result.status());
            assertEquals("DCC-LOCAL:1001", result.processInstanceId());
            verify(bpmProcessInstanceApi, never()).createProcessInstance(any(), any());
            var savedBinding = org.mockito.ArgumentCaptor.forClass(DccRegistrationCertificateBpmBindingDO.class);
            verify(bindingMapper).insert(savedBinding.capture());
            assertEquals("DCC-LOCAL:1001", savedBinding.getValue().getBpmProcessInstanceId());
            org.junit.jupiter.api.Assertions.assertTrue(savedBinding.getValue().getDetailJson().contains("\"approvalMode\":\"LOCAL\""));
            assertEquals("DCC-LOCAL:1001", request.getBpmProcessInstanceId());
            assertEquals("{\"certificateType\":\"" + certificateType + "\"}",
                    cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(request.getDetailJson(), java.util.Map.class).get("factsJson"));
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
    }

    @Test
    void approveTransitionsBindingAndCreatesGrantsExactlyOnce() {
        DccRegistrationCertificateAccessRequestDO request = request("BPM_BOUND");
        DccRegistrationCertificateBpmBindingDO binding = binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        when(grantService.createGrantsForApprovedRequest(eq(TENANT_ID), eq(200L), eq(1001L),
                eq("approval-1"), any(LocalDateTime.class)))
                .thenReturn(List.of(DccRegistrationCertificateGrantDO.builder().id(7001L).build()));

        DccRegistrationCertificateApprovalResult result = service.approve(
                TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand(
                        "proc-1", "approval-1", null, LocalDateTime.of(2026, 8, 19, 10, 0)));

        assertEquals("APPROVED", result.status());
        assertEquals(List.of(7001L), result.grantIds());
        assertEquals("APPROVED", request.getStatus());
        assertEquals("APPROVED", binding.getStatus());
        verify(grantService).createGrantsForApprovedRequest(eq(TENANT_ID), eq(200L), eq(1001L),
                eq("approval-1"), any(LocalDateTime.class));
        verify(renewalService, never()).approveRenewalRequest(any(), any(), any(), any());
    }

    @Test
    void approveRenewalUploadTriggersRenewalAndDoesNotCreateAccessGrant() {
        DccRegistrationCertificateAccessRequestDO request = request("BPM_BOUND");
        request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson("{\"operation\":\"RENEWAL_CERTIFICATE\"}");
        DccRegistrationCertificateBpmBindingDO binding = binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);

        DccRegistrationCertificateApprovalResult result = service.approve(
                TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand(
                        "proc-1", "approval-renewal-1", null,
                        LocalDateTime.of(2026, 8, 19, 10, 0)));

        assertEquals("APPROVED", result.status());
        assertEquals(List.of(), result.grantIds());
        verify(renewalService).approveRenewalRequest(TENANT_ID, 200L, 1001L, "approval-renewal-1");
        verify(grantService, never()).createGrantsForApprovedRequest(any(), any(), any(), any(), any());
        verify(uploadService, never()).approveUploadRequest(any(), any(), any(), any());
    }

    @Test
    void approveInitialUploadTriggersUploadAndDoesNotCreateAccessGrant() {
        DccRegistrationCertificateAccessRequestDO request = request("BPM_BOUND");
        request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson("{\"operation\":\"UPLOAD_CERTIFICATE\"}");
        DccRegistrationCertificateBpmBindingDO binding = binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);

        DccRegistrationCertificateApprovalResult result = service.approve(
                TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand(
                        "proc-1", "approval-upload-1", null,
                        LocalDateTime.of(2026, 8, 19, 10, 0)));

        assertEquals("APPROVED", result.status());
        assertEquals(List.of(), result.grantIds());
        verify(uploadService).approveUploadRequest(TENANT_ID, 200L, 1001L, "approval-upload-1");
        verify(renewalService, never()).approveRenewalRequest(any(), any(), any(), any());
        verify(grantService, never()).createGrantsForApprovedRequest(any(), any(), any(), any(), any());
    }

    @Test
    void rejectRequiresReasonAndDoesNotCreateGrant() {
        ServiceException error = assertThrows(ServiceException.class, () -> service.reject(
                TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand("proc-1", "approval-1", "  ", null)));

        assertEquals(REGISTRATION_CERTIFICATE_ACCESS_APPROVAL_REJECT_REASON_REQUIRED.getCode(), error.getCode());
        verify(grantService, never()).createGrantsForApprovedRequest(any(), any(), any(), any(), any());
    }

    @Test
    void rejectPreservesThousandCharacterReasonInRequestAndReviewDetail() {
        var request = request("BPM_BOUND");
        var binding = binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        String reason = "验".repeat(999) + "尾";
        var result = service.reject(TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand("proc-1", "approval-1", reason, null));
        assertEquals("REJECTED", result.status());
        assertEquals(reason, request.getRejectReason());
        assertEquals(reason, cn.iocoder.yudao.framework.common.util.json.JsonUtils
                .parseTree(binding.getDetailJson()).path("reviewComment").asText());
    }

    @Test
    void rejectPersistsReasonAndWithdrawCancelsNativeProcess() {
        DccRegistrationCertificateAccessRequestDO request = request("BPM_BOUND");
        DccRegistrationCertificateBpmBindingDO binding = binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);

        DccRegistrationCertificateApprovalResult rejected = service.reject(
                TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand("proc-1", "approval-1", "缺少正式文件", null));
        assertEquals("REJECTED", rejected.status());
        assertEquals("缺少正式文件", request.getRejectReason());
        verify(renewalService, never()).rejectRenewalRequest(any(), any(), any(), any());
        verify(uploadService, never()).rejectUploadRequest(any(), any(), any(), any(), any());

        request.setStatus("BPM_BOUND");
        binding.setStatus("RUNNING");
        when(bindingMapper.selectByRequestId(TENANT_ID, 1001L)).thenReturn(binding);
        DccRegistrationCertificateApprovalResult withdrawn = service.withdraw(TENANT_ID, ACTOR_ID, 1001L, "申请人撤回");
        assertEquals("WITHDRAWN", withdrawn.status());
        verify(bpmProcessInstanceApi).cancelProcessInstance(ACTOR_ID, "proc-1", "申请人撤回");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"UPLOAD_CERTIFICATE", "CHANGE_CERTIFICATE", "RENEWAL_CERTIFICATE"})
    void requesterCanWithdrawBeforeLocalDecision(String operation) {
        var request = request("BPM_BOUND");
        request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson("{\"operation\":\"" + operation + "\"}");
        var binding = binding("RUNNING");
        binding.setBpmProcessInstanceId("DCC-LOCAL:1001");
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        when(bindingMapper.selectByRequestId(TENANT_ID, 1001L)).thenReturn(binding);
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "DCC-LOCAL:1001")).thenReturn(binding);

        assertThrows(ServiceException.class, () -> service.withdrawApplication(TENANT_ID, 200L, 1001L, "误填"));
        assertEquals("WITHDRAWN", service.withdrawApplication(TENANT_ID, ACTOR_ID, 1001L, " 误填 ").status());
        assertEquals("WITHDRAWN", binding.getStatus());
        assertEquals("误填", request.getWithdrawReason());
        verify(registrationHandlingTasks).recordWithdrawal(TENANT_ID, ACTOR_ID, 1001L, "误填");
        verify(requestMapper).withdrawRequestedFiles(TENANT_ID, 1001L);
        if ("CHANGE_CERTIFICATE".equals(operation)) {
            verify(changeService).withdrawChangeRequest(TENANT_ID, 1001L);
        }
        if (!"UPLOAD_CERTIFICATE".equals(operation)) {
            verify(productBindings, never()).releasePending(any(), any());
        }
        assertThrows(ServiceException.class, () -> service.approve(TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand("DCC-LOCAL:1001", "late", null, null)));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"APPROVED", "REJECTED", "WITHDRAWN"})
    void cannotWithdrawAfterDecision(String status) {
        var request = request(status);
        request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson("{\"operation\":\"CHANGE_CERTIFICATE\"}");
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        assertThrows(ServiceException.class, () -> service.withdrawApplication(TENANT_ID, ACTOR_ID, 1001L, "误填"));
        assertEquals(status, request.getStatus());
    }

    @Test
    void withdrawingInitialUploadReleasesOnlyItsPendingProductReservations() {
        var request=request("SUBMITTED");request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);request.setDetailJson("{\"operation\":\"UPLOAD_CERTIFICATE\"}");
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        service.withdraw(TENANT_ID,ACTOR_ID,1001L,"重新选择产品");
        verify(productBindings).releasePending(TENANT_ID,request.getCertificateId());
    }

    @Test
    void rejectInitialUploadDelegatesToUploadCleanup() {
        DccRegistrationCertificateAccessRequestDO request = request("BPM_BOUND");
        request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson("{\"operation\":\"UPLOAD_CERTIFICATE\"}");
        DccRegistrationCertificateBpmBindingDO binding = binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);

        DccRegistrationCertificateApprovalResult rejected = service.reject(
                TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand(
                        "proc-1", "approval-upload-reject-1", "缺少正式文件", null));

        assertEquals("REJECTED", rejected.status());
        verify(uploadService).rejectUploadRequest(
                TENANT_ID, 200L, 1001L, "approval-upload-reject-1", "缺少正式文件");
        verify(renewalService, never()).rejectRenewalRequest(any(), any(), any(), any());
        verify(grantService, never()).createGrantsForApprovedRequest(any(), any(), any(), any(), any());
    }

    @Test
    void withdrawIsRestrictedToRequesterAndRevokeNeedsActiveGrantReason() {
        DccRegistrationCertificateAccessRequestDO request = request("SUBMITTED");
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.withdraw(TENANT_ID, 200L, 1001L, "申请人撤回"));
        assertEquals(REGISTRATION_CERTIFICATE_ACCESS_WITHDRAW_CONFLICT.getCode(), error.getCode());

        DccRegistrationCertificateGrantDO grant = DccRegistrationCertificateGrantDO.builder()
                .id(7001L).ownerCompanyId(10L).status("ACTIVE").build();
        grant.setTenantId(TENANT_ID);
        when(grantMapper.selectById(7001L)).thenReturn(grant);
        RoleRespDTO role = new RoleRespDTO();
        role.setId(8L);
        role.setCode(APPROVER_ROLE_CODE);
        role.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(roleApi.getRoleByCode(APPROVER_ROLE_CODE)).thenReturn(role);
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(8L))).thenReturn(java.util.Set.of(200L));
        service.revokeGrant(TENANT_ID, 200L, 7001L, "范围失效");
        assertEquals("REVOKED", grant.getStatus());
        assertEquals(200L, grant.getRevokedBy());

        grant.setStatus("REVOKED");
        ServiceException grantError = assertThrows(ServiceException.class,
                () -> service.revokeGrant(TENANT_ID, 200L, 7001L, "再次撤销"));
        assertEquals(REGISTRATION_CERTIFICATE_ACCESS_GRANT_STATUS_INVALID.getCode(), grantError.getCode());
    }

    @Test
    void terminalCallbackRejectsDifferentApprovalKeyReplay() {
        DccRegistrationCertificateAccessRequestDO request = request("APPROVED");
        DccRegistrationCertificateBpmBindingDO binding = binding("APPROVED");
        binding.setDetailJson("{\"terminalApprovalKey\":\"approval-1\"}");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);

        ServiceException error = assertThrows(ServiceException.class, () -> service.approve(
                TENANT_ID, 200L,
                new DccRegistrationCertificateApprovalCallbackCommand(
                        "proc-1", "approval-2", null, LocalDateTime.of(2026, 8, 19, 10, 0))));

        assertEquals(REGISTRATION_CERTIFICATE_ACCESS_BPM_BINDING_CONFLICT.getCode(), error.getCode());
        verify(grantService, never()).createGrantsForApprovedRequest(any(), any(), any(), any(), any());
    }

    @Test
    void nativeCancellationUsesRequesterIdentityAndDoesNotCancelProcessAgain() {
        DccRegistrationCertificateAccessRequestDO request = request("BPM_BOUND");
        DccRegistrationCertificateBpmBindingDO binding = binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID, "proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);

        DccRegistrationCertificateApprovalResult result = service.cancelFromNative(
                TENANT_ID, ACTOR_ID,
                new DccRegistrationCertificateApprovalCallbackCommand(
                        "proc-1", "BPM:proc-1:4", "申请人撤回", LocalDateTime.of(2026, 8, 19, 10, 0)));

        assertEquals("WITHDRAWN", result.status());
        assertEquals("WITHDRAWN", request.getStatus());
        assertEquals("WITHDRAWN", binding.getStatus());
        verify(bpmProcessInstanceApi, never()).cancelProcessInstance(any(), any(), any());
    }

    @Test
    void originalRequesterReplaysMatchingTerminalApprovalWithoutCreatingAnotherProcess() {
        for (String status : List.of("BPM_BOUND", "APPROVED", "REJECTED")) {
            var request = request(status);
            request.setBpmProcessInstanceId("proc-1");
            var binding = binding("BPM_BOUND".equals(status) ? "RUNNING" : status);
            when(requestMapper.selectById(1001L)).thenReturn(request);
            when(bindingMapper.selectByRequestId(TENANT_ID, 1001L)).thenReturn(binding);
            var replay = service.startNativeApproval(TENANT_ID, ACTOR_ID,
                    new DccRegistrationCertificateApprovalStartCommand(1001L));
            assertEquals(status, replay.status());
            assertThrows(ServiceException.class, () -> service.startNativeApproval(TENANT_ID, ACTOR_ID + 1,
                    new DccRegistrationCertificateApprovalStartCommand(1001L)));
            binding.setStatus("WITHDRAWN");
            assertThrows(ServiceException.class, () -> service.startNativeApproval(TENANT_ID, ACTOR_ID,
                    new DccRegistrationCertificateApprovalStartCommand(1001L)));
        }
        verify(bpmProcessInstanceApi, never()).createProcessInstance(any(), any());
        verify(bindingMapper, never()).insert(any(DccRegistrationCertificateBpmBindingDO.class));
    }

    @Test
    void attributeApprovalAppliesExactlyOnceAndDoesNotCreateFileGrant() {
        var attributes=org.mockito.Mockito.mock(cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateAttributeService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"attributeService",attributes);
        var request=request("BPM_BOUND");request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson("{\"operation\":\"MODIFY_CERTIFICATE_ATTRIBUTES\"}");
        var binding=binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID,"proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        var command=new DccRegistrationCertificateApprovalCallbackCommand("proc-1","attribute-approval",null,null);
        assertEquals("APPROVED",service.approve(TENANT_ID,200L,command).status());
        assertEquals("APPROVED",service.approve(TENANT_ID,200L,command).status());
        verify(attributes).approve(TENANT_ID,200L,1001L);
        org.mockito.Mockito.verifyNoInteractions(grantService,uploadService,changeService,renewalService);
    }

    @Test
    void attributeRejectionAndWithdrawalLeaveFormalDataUntouched() {
        var attributes=org.mockito.Mockito.mock(cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateAttributeService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"attributeService",attributes);
        var request=request("BPM_BOUND");request.setRequestType(REQUEST_TYPE_UPLOAD_CERTIFICATE);
        request.setDetailJson("{\"operation\":\"MODIFY_CERTIFICATE_ATTRIBUTES\"}");
        var binding=binding("RUNNING");
        when(bindingMapper.selectByProcessInstanceId(TENANT_ID,"proc-1")).thenReturn(binding);
        when(requestMapper.selectForDecision(TENANT_ID, 1001L)).thenReturn(request);
        assertEquals("REJECTED",service.reject(TENANT_ID,200L,new DccRegistrationCertificateApprovalCallbackCommand("proc-1","attribute-reject","项目不符",null)).status());
        request.setStatus("BPM_BOUND");binding.setStatus("RUNNING");
        when(bindingMapper.selectByRequestId(TENANT_ID,1001L)).thenReturn(binding);
        assertEquals("WITHDRAWN",service.withdraw(TENANT_ID,ACTOR_ID,1001L,"重新选择").status());
        org.mockito.Mockito.verifyNoInteractions(attributes,productBindings,uploadService,changeService,renewalService);
    }

    @Test
    void localApprovalPreservesTheSignedReviewComment() {
        var binding = binding("RUNNING");
        binding.setBpmProcessInstanceId("DCC-LOCAL:1001");
        var role = new RoleRespDTO();
        role.setId(42L);
        role.setCode(APPROVER_ROLE_CODE);
        role.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(roleApi.getRoleByCode(APPROVER_ROLE_CODE)).thenReturn(role);
        when(permissionApi.getUserRoleIdListByRoleIds(List.of(42L))).thenReturn(java.util.Set.of(200L));
        when(bindingMapper.selectByRequestId(TENANT_ID, 1001L)).thenReturn(binding);
        var spy = org.mockito.Mockito.spy(service);
        org.mockito.Mockito.doReturn(null).when(spy).approve(eq(TENANT_ID), eq(200L), any());
        spy.decideLocally(TENANT_ID, 200L, 1001L, true, "已核对本次申请材料");
        var command = org.mockito.ArgumentCaptor.forClass(DccRegistrationCertificateApprovalCallbackCommand.class);
        verify(spy).approve(eq(TENANT_ID), eq(200L), command.capture());
        assertEquals("已核对本次申请材料", command.getValue().rejectReason());
    }

    private static DccRegistrationCertificateAccessRequestDO request(String status) {
        DccRegistrationCertificateAccessRequestDO request = DccRegistrationCertificateAccessRequestDO.builder()
                .id(1001L).ownerCompanyId(10L).certificateId(2001L).requesterUserId(ACTOR_ID)
                .requestType("VIEW_OLD_CERTIFICATE").requestKey("request-1001").status(status)
                .requestedAt(LocalDateTime.of(2026, 8, 19, 9, 0)).build();
        request.setTenantId(TENANT_ID);
        return request;
    }

    private static DccRegistrationCertificateBpmBindingDO binding(String status) {
        DccRegistrationCertificateBpmBindingDO binding = DccRegistrationCertificateBpmBindingDO.builder()
                .id(9001L).requestId(1001L).businessKey("DCC_REG_CERT_ACCESS:1001")
                .bpmProcessInstanceId("proc-1").detailJson("{\"candidateUserIds\":[200]}").status(status).build();
        binding.setTenantId(TENANT_ID);
        return binding;
    }
}
