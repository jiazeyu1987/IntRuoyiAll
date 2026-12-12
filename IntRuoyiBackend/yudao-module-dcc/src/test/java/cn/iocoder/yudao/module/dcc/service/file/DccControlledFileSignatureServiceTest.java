package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSignatureDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.MockedStatic;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_DISABLED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_APPROVER_POST_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_LOCKED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_NOT_AUTHORIZED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_REASON_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_TASK_PASSWORD_INVALID;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_PASSWORD_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DccControlledFileSignatureServiceTest extends BaseMockitoUnitTest {

    @Test
    void missingOrInvalidUnifiedSignatureFactNeverCreatesADccSuccessProjection() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L,"审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        var timestamp=LocalDateTime.now();
        for (ElectronicSignatureResult invalid:java.util.Arrays.asList(null,
                new ElectronicSignatureResult(null,"VALID",timestamp,"clock","version","content","hash","SHA-256","key"),
                new ElectronicSignatureResult(1L,"INVALID",timestamp,"clock","version","content","hash","SHA-256","key"))) {
            when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class))).thenReturn(invalid);
            assertServiceException(()->signatureVerificationService.verifyPasswordAndCreateSignature(99L,900L,"task-1",
                    "MATRIX_REVIEW","APPROVE","secret","同意"),CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
        }
        verify(signatureMapper,never()).insert(any(DccControlledFileSignatureDO.class));
        verify(signatureImageService,never()).markReferenced(any());
    }

    @Test
    void assignmentSignsItsOwnMeaningAndDoesNotCreateAnApprovalSignature() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L,"审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7001L,LocalDateTime.now().withNano(0)));
        var result=signatureVerificationService.verifyPasswordAndCreateSignature(99L,900L,"task-assign",
                "MATRIX_REVIEW","ASSIGN","secret","指派本人");
        assertEquals("MATRIX_REVIEW_ASSIGN",result.getMeaningCode());
        var evidence=ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService).createEvidence(evidence.capture());
        assertEquals("ASSIGNED",evidence.getValue().getTaskActionResult());
        var record=ArgumentCaptor.forClass(DccControlledFileSignatureDO.class);
        verify(signatureMapper).insert(record.capture());
        assertEquals("ASSIGN",record.getValue().getActionType());
    }

    @Mock
    private AdminUserService adminUserService;
    @Mock
    private DccControlledFileSignatureMapper signatureMapper;
    @Mock
    private DccElectronicSignatureAuthorizationService electronicSignatureAuthorizationService;
    @Mock
    private DccElectronicSignatureFailureAuditService electronicSignatureFailureAuditService;
    @Mock
    private DccControlledFileSignatureEvidenceService signatureEvidenceService;
    @Mock
    private DccElectronicSignatureImageService signatureImageService;
    @Mock
    private DeptService deptService;
    @Mock
    private PostService postService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;
    @Mock
    private ElectronicSignatureService electronicSignatureService;

    @InjectMocks
    private DccSignatureVerificationServiceImpl signatureVerificationService;

    @BeforeEach
    void stubSignatureProjectionInsert() {
        lenient().when(signatureMapper.insert(any(DccControlledFileSignatureDO.class))).thenAnswer(invocation -> {
            DccControlledFileSignatureDO record = invocation.getArgument(0);
            record.setId(8801L);
            return 1;
        });
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void verifyPasswordAndCreateSignature_success() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        LocalDateTime unifiedSignedAt = LocalDateTime.of(2026, 9, 8, 10, 30, 0);
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7001L, unifiedSignedAt));

        DccUnifiedSignatureResult result = signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "task-1",
                "MATRIX_REVIEW", "APPROVE", "secret", "looks good");

        ArgumentCaptor<DccControlledFileSignatureEvidenceCreateReq> evidenceCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService).createEvidence(evidenceCaptor.capture());
        assertEquals(1L, evidenceCaptor.getValue().getTenantId());
        assertEquals(900L, evidenceCaptor.getValue().getControlledFileId());
        assertEquals("task-1", evidenceCaptor.getValue().getTaskId());
        assertEquals("APPROVED", evidenceCaptor.getValue().getTaskActionResult());
        assertEquals("MATRIX_REVIEW_APPROVE", evidenceCaptor.getValue().getMeaningCode());
        assertEquals(99L, evidenceCaptor.getValue().getSignerUserId());
        assertEquals("auditor", evidenceCaptor.getValue().getSignerUsername());
        assertEquals("审核员", evidenceCaptor.getValue().getSignerNickname());
        assertEquals(20L, evidenceCaptor.getValue().getSignerDeptId());
        assertEquals("质量部", evidenceCaptor.getValue().getSignerDeptName());
        assertEquals("QA岗位", evidenceCaptor.getValue().getSignerPostNames());
        assertEquals("质量审核员", evidenceCaptor.getValue().getSignerRoleNames());
        assertEquals("MATRIX_REVIEW_APPROVE", evidenceCaptor.getValue().getSignaturePurpose());
        assertEquals("DCC电子签名授权启用；系统角色/岗位快照已记录", evidenceCaptor.getValue().getAuthorizationBasis());
        assertEquals("PASSWORD", evidenceCaptor.getValue().getAuthenticationMethod());
        assertEquals("looks good", evidenceCaptor.getValue().getReasonText());
        assertEquals(501L, evidenceCaptor.getValue().getSignatureImageId());
        assertEquals(3, evidenceCaptor.getValue().getSignatureImageVersionNo());
        assertEquals(1501L, evidenceCaptor.getValue().getSignatureImageFileId());
        assertEquals("image-sha256", evidenceCaptor.getValue().getSignatureImageSha256());

        ArgumentCaptor<ElectronicSignatureCommand> commandCaptor = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(electronicSignatureService).sign(commandCaptor.capture());
        assertEquals("DCC", commandCaptor.getValue().moduleCode());
        assertEquals("APPROVE", commandCaptor.getValue().actionCode());
        assertEquals("DCC_CONTROLLED_FILE", commandCaptor.getValue().subjectType());
        assertEquals("secret", commandCaptor.getValue().credential());
        assertEquals("looks good", commandCaptor.getValue().reason());
        assertTrue(commandCaptor.getValue().idempotencyKey().startsWith("DCC|99|900|task-1|MATRIX_REVIEW|APPROVE|MATRIX_REVIEW_APPROVE|901|A.1|"));
        assertEquals(8801L, result.getSignatureId());
        assertEquals(900L, result.getControlledFileId());
        assertEquals(901L, result.getRevisionId());
        assertEquals("A.1", result.getVersionNo());
        assertEquals("MATRIX_REVIEW_APPROVE", result.getMeaningCode());
        assertEquals("NOT_APPLICABLE", result.getControlledCopyHashStatus());
        assertEquals("VALID", result.getEvidenceStatus());
        assertEquals("6f2c91ab03d4aabb", result.getEvidenceHash());
        verify(signatureImageService).markReferenced(501L);
        ArgumentCaptor<DccControlledFileSignatureDO> signatureCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureDO.class);
        verify(signatureMapper).insert(signatureCaptor.capture());
        assertEquals(signatureCaptor.getValue().getSignedAt(), result.getSignedAt());
        assertEquals(900L, signatureCaptor.getValue().getControlledFileId());
        assertEquals(901L, signatureCaptor.getValue().getRevisionId());
        assertEquals("task-1", signatureCaptor.getValue().getTaskId());
        assertEquals(99L, signatureCaptor.getValue().getActorId());
        assertEquals("APPROVE", signatureCaptor.getValue().getActionType());
        assertEquals("MATRIX_REVIEW_APPROVE", signatureCaptor.getValue().getMeaningCode());
        assertEquals("VALID", signatureCaptor.getValue().getEvidenceStatus());
        assertEquals("6f2c91ab03d4aabb", signatureCaptor.getValue().getEvidenceHash());
        assertEquals("HMAC_SHA256", signatureCaptor.getValue().getEvidenceHashAlgorithm());
        assertEquals("dcc-signature-2026-05", signatureCaptor.getValue().getEvidenceKeyVersion());
    }

    @Test
    void verifyPasswordAndCreateSignature_withoutPermanentRoles() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        org.mockito.Mockito.reset(roleService);
        when(permissionService.getUserRoleIdListByUserId(99L)).thenReturn(Set.of());
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        LocalDateTime unifiedSignedAt = LocalDateTime.of(2026, 9, 8, 10, 30, 0);
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7001L, unifiedSignedAt));

        DccUnifiedSignatureResult result = signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "task-1",
                "MATRIX_REVIEW", "APPROVE", "secret", "looks good");

        ArgumentCaptor<DccControlledFileSignatureEvidenceCreateReq> evidenceCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService).createEvidence(evidenceCaptor.capture());
        assertEquals(1L, evidenceCaptor.getValue().getTenantId());
        assertEquals(900L, evidenceCaptor.getValue().getControlledFileId());
        assertEquals("task-1", evidenceCaptor.getValue().getTaskId());
        assertEquals("APPROVED", evidenceCaptor.getValue().getTaskActionResult());
        assertEquals("MATRIX_REVIEW_APPROVE", evidenceCaptor.getValue().getMeaningCode());
        assertEquals(99L, evidenceCaptor.getValue().getSignerUserId());
        assertEquals("auditor", evidenceCaptor.getValue().getSignerUsername());
        assertEquals("审核员", evidenceCaptor.getValue().getSignerNickname());
        assertEquals(20L, evidenceCaptor.getValue().getSignerDeptId());
        assertEquals("质量部", evidenceCaptor.getValue().getSignerDeptName());
        assertEquals("QA岗位", evidenceCaptor.getValue().getSignerPostNames());
        org.junit.jupiter.api.Assertions.assertNull(evidenceCaptor.getValue().getSignerRoleNames());
        assertEquals("MATRIX_REVIEW_APPROVE", evidenceCaptor.getValue().getSignaturePurpose());
        assertEquals("DCC电子签名授权启用；系统角色/岗位快照已记录", evidenceCaptor.getValue().getAuthorizationBasis());
        assertEquals("PASSWORD", evidenceCaptor.getValue().getAuthenticationMethod());
        assertEquals("looks good", evidenceCaptor.getValue().getReasonText());
        assertEquals(501L, evidenceCaptor.getValue().getSignatureImageId());
        assertEquals(3, evidenceCaptor.getValue().getSignatureImageVersionNo());
        assertEquals(1501L, evidenceCaptor.getValue().getSignatureImageFileId());
        assertEquals("image-sha256", evidenceCaptor.getValue().getSignatureImageSha256());

        ArgumentCaptor<ElectronicSignatureCommand> commandCaptor = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(electronicSignatureService).sign(commandCaptor.capture());
        assertEquals("DCC", commandCaptor.getValue().moduleCode());
        assertEquals("APPROVE", commandCaptor.getValue().actionCode());
        assertEquals("DCC_CONTROLLED_FILE", commandCaptor.getValue().subjectType());
        assertEquals("secret", commandCaptor.getValue().credential());
        assertEquals("looks good", commandCaptor.getValue().reason());
        assertTrue(commandCaptor.getValue().idempotencyKey().startsWith("DCC|99|900|task-1|MATRIX_REVIEW|APPROVE|MATRIX_REVIEW_APPROVE|901|A.1|"));
        assertEquals(8801L, result.getSignatureId());
        assertEquals(900L, result.getControlledFileId());
        assertEquals(901L, result.getRevisionId());
        assertEquals("A.1", result.getVersionNo());
        assertEquals("MATRIX_REVIEW_APPROVE", result.getMeaningCode());
        assertEquals("NOT_APPLICABLE", result.getControlledCopyHashStatus());
        assertEquals("VALID", result.getEvidenceStatus());
        assertEquals("6f2c91ab03d4aabb", result.getEvidenceHash());
        verify(signatureImageService).markReferenced(501L);
        ArgumentCaptor<DccControlledFileSignatureDO> signatureCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureDO.class);
        verify(signatureMapper).insert(signatureCaptor.capture());
        assertEquals(signatureCaptor.getValue().getSignedAt(), result.getSignedAt());
        assertEquals(900L, signatureCaptor.getValue().getControlledFileId());
        assertEquals(901L, signatureCaptor.getValue().getRevisionId());
        assertEquals("task-1", signatureCaptor.getValue().getTaskId());
        assertEquals(99L, signatureCaptor.getValue().getActorId());
        assertEquals("APPROVE", signatureCaptor.getValue().getActionType());
        assertEquals("MATRIX_REVIEW_APPROVE", signatureCaptor.getValue().getMeaningCode());
        assertEquals("VALID", signatureCaptor.getValue().getEvidenceStatus());
        assertEquals("6f2c91ab03d4aabb", signatureCaptor.getValue().getEvidenceHash());
        assertEquals("HMAC_SHA256", signatureCaptor.getValue().getEvidenceHashAlgorithm());
        assertEquals("dcc-signature-2026-05", signatureCaptor.getValue().getEvidenceKeyVersion());
    }

    @Test
    void distributionAckAcceptsOptionalCommentWithoutInventedOpinion() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L,"审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7001L,LocalDateTime.now().withNano(0)));
        for(String comment:new String[]{null,"","   "}) {
            var result=signatureVerificationService.verifyPasswordAndCreateSignature(99L,900L,
                    "DISTRIBUTION:301:501","DISTRIBUTION","DISTRIBUTION_ACK","secret",comment);
            assertEquals("DISTRIBUTION_ACK",result.getMeaningCode());
        }
        var command=ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        org.mockito.Mockito.verify(electronicSignatureService,org.mockito.Mockito.times(3)).sign(command.capture());
        assertTrue(command.getAllValues().stream().allMatch(value->"".equals(value.reason())));
        var projection=ArgumentCaptor.forClass(DccControlledFileSignatureDO.class);
        org.mockito.Mockito.verify(signatureMapper,org.mockito.Mockito.times(3)).insert(projection.capture());
        assertTrue(projection.getAllValues().stream().allMatch(value->"".equals(value.getComment())));
        assertTrue(projection.getAllValues().stream().allMatch(value->"分发确认".equals(value.getMeaningLabel())));
    }

    @Test
    void rejectAndAssignmentEmptyCommentsStillFailWithoutEvidenceWrite() {
        for(String action:List.of("REJECT","ASSIGN"))
            for(String comment:new String[]{null,"","   ","\u00A0\uFEFF\u3000"})
                assertServiceException(()->signatureVerificationService.verifyPasswordAndCreateSignature(99L,900L,
                        "task-required","MATRIX_REVIEW",action,"secret",comment),CONTROLLED_FILE_SIGNATURE_REASON_REQUIRED);
        verify(signatureEvidenceService,never()).createEvidence(any());
        verify(electronicSignatureService,never()).sign(any());
        verify(signatureMapper,never()).insert(any(DccControlledFileSignatureDO.class));
    }

    @Test
    void verifyPasswordAndCreateSignature_normalizesSignedAtToDatabaseSecondPrecision() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(
                org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        LocalDateTime clockValue = LocalDateTime.of(2026, 9, 7, 8, 15, 30, 987_654_321);
        LocalDateTime unifiedSignedAt = LocalDateTime.of(2026, 9, 7, 8, 15, 31);
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7002L, unifiedSignedAt));

        DccUnifiedSignatureResult result;
        try (MockedStatic<LocalDateTime> clock = mockStatic(LocalDateTime.class)) {
            clock.when(LocalDateTime::now).thenReturn(clockValue);
            result = signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "task-db-precision",
                    "MATRIX_REVIEW", "APPROVE", "secret", "looks good");
        }

        ArgumentCaptor<DccControlledFileSignatureEvidenceCreateReq> evidenceCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService).createEvidence(evidenceCaptor.capture());
        LocalDateTime expectedDatabaseValue = clockValue.withNano(0);
        assertEquals(expectedDatabaseValue, evidenceCaptor.getValue().getSignedAt());
        assertEquals(expectedDatabaseValue, result.getSignedAt());
    }

    @Test
    void approveAcceptsOptionalCommentAndRetainsPasswordSignatureAndEvidence() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L,"审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(any(DccControlledFileSignatureEvidenceCreateReq.class))).thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7001L,LocalDateTime.now().withNano(0)));
        for(String comment:new String[]{null,"","   ","\u00A0\uFEFF\u3000"})
            assertEquals("MATRIX_REVIEW_APPROVE",signatureVerificationService.verifyPasswordAndCreateSignature(
                    99L,900L,"task-blank-approve","MATRIX_REVIEW","APPROVE","secret",comment).getMeaningCode());
        var commands=ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        org.mockito.Mockito.verify(electronicSignatureService,org.mockito.Mockito.times(4)).sign(commands.capture());
        assertTrue(commands.getAllValues().stream().allMatch(command->"".equals(command.reason()) && "secret".equals(command.credential())));
        var records=ArgumentCaptor.forClass(DccControlledFileSignatureDO.class);
        org.mockito.Mockito.verify(signatureMapper,org.mockito.Mockito.times(4)).insert(records.capture());
        assertTrue(records.getAllValues().stream().allMatch(record->"".equals(record.getComment()) && "VALID".equals(record.getEvidenceStatus())));
    }

    @Test
    void verifyPasswordAndCreateSignature_derivesDistinctMeaningCodeFromStageAndAction() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7003L, LocalDateTime.of(2026, 9, 8, 10, 31, 0)));

        signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "task-review",
                "MATRIX_REVIEW", "APPROVE", "secret", "review approved");
        signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "task-approve",
                "MATRIX_APPROVAL", "APPROVE", "secret", "approval approved");

        ArgumentCaptor<DccControlledFileSignatureEvidenceCreateReq> evidenceCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService, org.mockito.Mockito.times(2)).createEvidence(evidenceCaptor.capture());
        assertEquals("MATRIX_REVIEW_APPROVE", evidenceCaptor.getAllValues().get(0).getMeaningCode());
        assertEquals("MATRIX_APPROVAL_APPROVE", evidenceCaptor.getAllValues().get(1).getMeaningCode());
        assertNotEquals(evidenceCaptor.getAllValues().get(0).getMeaningCode(),
                evidenceCaptor.getAllValues().get(1).getMeaningCode());
    }

    @Test
    void verifyPasswordAndCreateSignature_applicantReworkApproveUsesApplicantReworkMeaningCode() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "申请人"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7004L, LocalDateTime.of(2026, 9, 8, 10, 32, 0)));

        signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "task-applicant",
                "APPLICANT_REWORK", "APPROVE", "secret", "已修改，继续原流程");

        ArgumentCaptor<DccControlledFileSignatureEvidenceCreateReq> evidenceCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService).createEvidence(evidenceCaptor.capture());
        assertEquals("APPROVED", evidenceCaptor.getValue().getTaskActionResult());
        assertEquals("APPLICANT_REWORK_APPROVE", evidenceCaptor.getValue().getMeaningCode());

        ArgumentCaptor<ElectronicSignatureCommand> commandCaptor =
                ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(electronicSignatureService).sign(commandCaptor.capture());
        assertEquals("APPROVE", commandCaptor.getValue().actionCode());
        assertTrue(commandCaptor.getValue().idempotencyKey().contains("|APPLICANT_REWORK_APPROVE|"));
    }

    @Test
    void verifyPasswordAndCreateSignature_derivesDistributionReceiptMeaningCodeStrictly() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7005L, LocalDateTime.of(2026, 9, 8, 10, 33, 0)));

        signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "DISTRIBUTION:301:501",
                "DISTRIBUTION", "DISTRIBUTION_ACK", "secret", "ack");
        signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "DISTRIBUTION_SIGN:301:501",
                "DISTRIBUTION", "DISTRIBUTION_SIGN", "secret", "sign");

        ArgumentCaptor<DccControlledFileSignatureEvidenceCreateReq> evidenceCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService, org.mockito.Mockito.times(2)).createEvidence(evidenceCaptor.capture());
        assertEquals("DISTRIBUTION_ACK", evidenceCaptor.getAllValues().get(0).getTaskActionResult());
        assertEquals("DISTRIBUTION_ACK", evidenceCaptor.getAllValues().get(0).getMeaningCode());
        assertEquals("DISTRIBUTION_SIGN", evidenceCaptor.getAllValues().get(1).getTaskActionResult());
        assertEquals("DISTRIBUTION_SIGN", evidenceCaptor.getAllValues().get(1).getMeaningCode());
    }

    @Test
    void verifyPasswordAndCreateSignature_allowsNullDeptSnapshot() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(AdminUserDO.builder()
                .id(99L)
                .username("auditor")
                .nickname("Auditor")
                .deptId(null)
                .postIds(Set.of(30L))
                .password("encoded-password")
                .build());
        stubActorSnapshot(false);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7006L, LocalDateTime.of(2026, 9, 8, 10, 34, 0)));

        signatureVerificationService.verifyPasswordAndCreateSignature(99L, 900L, "task-1",
                "MATRIX_REVIEW", "APPROVE", "secret", "looks good");

        ArgumentCaptor<DccControlledFileSignatureEvidenceCreateReq> evidenceCaptor =
                ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService).createEvidence(evidenceCaptor.capture());
        assertEquals(99L, evidenceCaptor.getValue().getSignerUserId());
        assertNull(evidenceCaptor.getValue().getSignerDeptId());
        assertNull(evidenceCaptor.getValue().getSignerDeptName());
        assertEquals("QA岗位", evidenceCaptor.getValue().getSignerPostNames());
        assertEquals("质量审核员", evidenceCaptor.getValue().getSignerRoleNames());

        verify(electronicSignatureService).sign(any(ElectronicSignatureCommand.class));
    }

    @Test
    void verifyPasswordAndCreateSignature_wrongPassword_rejects() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        doThrow(exception(USER_PASSWORD_FAILED))
                .when(electronicSignatureService).sign(any(ElectronicSignatureCommand.class));

        assertServiceException(() -> signatureVerificationService.verifyPasswordAndCreateSignature(
                99L, 900L, "task-1", "MATRIX_REVIEW", "APPROVE", "wrong", "no"),
                USER_PASSWORD_FAILED);

        verify(electronicSignatureService).sign(any(ElectronicSignatureCommand.class));
        verify(electronicSignatureFailureAuditService, never()).recordPasswordFailure(
                org.mockito.ArgumentMatchers.any(DccElectronicSignatureFailureAuditCommand.class));
        verify(signatureMapper, never()).insert(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureDO.class));
        verify(signatureImageService, never()).markReferenced(501L);
    }

    @Test
    void verifyPasswordAndCreateSignature_withoutPostsRecordsActualAbsence() {
        TenantContextHolder.setTenantId(1L);
        var user = snapshotUser(20L, "auditor");
        user.setPostIds(Set.of());
        when(adminUserService.getUser(99L)).thenReturn(user);
        stubActorSnapshot(true);
        org.mockito.Mockito.reset(postService);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7001L, LocalDateTime.of(2026,9,8,10,30)));
        signatureVerificationService.verifyPasswordAndCreateSignature(99L,900L,"task-1","MATRIX_REVIEW","APPROVE","secret","looks good");
        var captor = ArgumentCaptor.forClass(DccControlledFileSignatureEvidenceCreateReq.class);
        verify(signatureEvidenceService).createEvidence(captor.capture());
        org.junit.jupiter.api.Assertions.assertNull(captor.getValue().getSignerPostNames());
    }

    @Test
    void verifyPasswordAndCreateSignature_wrongPasswordThatReachesLockThreshold_usesLockedErrorCode() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        doThrow(exception(CONTROLLED_FILE_SIGNATURE_LOCKED))
                .when(electronicSignatureService).sign(any(ElectronicSignatureCommand.class));

        assertServiceException(() -> signatureVerificationService.verifyPasswordAndCreateSignature(
                99L, 900L, "task-1", "MATRIX_REVIEW", "APPROVE", "wrong", "no"),
                CONTROLLED_FILE_SIGNATURE_LOCKED);

        verify(electronicSignatureService).sign(any(ElectronicSignatureCommand.class));
        verify(electronicSignatureFailureAuditService, never()).recordPasswordFailure(
                org.mockito.ArgumentMatchers.any(DccElectronicSignatureFailureAuditCommand.class));
        verify(signatureMapper, never()).insert(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureDO.class));
        verify(signatureImageService, never()).markReferenced(501L);
    }

    @Test
    void verifyPasswordAndCreateSignature_unifiedSignatureFailure_isExplicit() {
        TenantContextHolder.setTenantId(1L);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser(20L, "审核员"));
        stubActorSnapshot(true);
        when(signatureEvidenceService.createEvidence(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class)))
                .thenReturn(signatureEvidence());
        doThrow(exception(CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED))
                .when(electronicSignatureService).sign(any(ElectronicSignatureCommand.class));

        assertServiceException(() -> signatureVerificationService.verifyPasswordAndCreateSignature(
                99L, 900L, "task-1", "DOC_CONTROL_APPROVAL", "REJECT", "secret", "fail"),
                CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
        verify(signatureMapper, never()).insert(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureDO.class));
        verify(signatureImageService, never()).markReferenced(501L);
    }

    @Test
    void verifyPasswordAndCreateSignature_signatureAuthorizationDisabled_rejects() {
        doThrow(exception(CONTROLLED_FILE_SIGNATURE_DISABLED))
                .when(electronicSignatureAuthorizationService).validateElectronicSignatureEnabled(99L);

        assertServiceException(() -> signatureVerificationService.verifyPasswordAndCreateSignature(
                99L, 900L, "task-1", "MATRIX_REVIEW", "APPROVE", "secret", "no auth"),
                CONTROLLED_FILE_SIGNATURE_DISABLED);
        verify(adminUserService, never()).getUser(99L);
        verify(signatureMapper, never()).insert(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureDO.class));
        verify(electronicSignatureFailureAuditService, never()).recordPasswordFailure(
                org.mockito.ArgumentMatchers.any(DccElectronicSignatureFailureAuditCommand.class));
        verify(signatureEvidenceService, never()).createEvidence(
                org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class));
    }

    @Test
    void verifyPasswordAndCreateSignature_lockedAuthorization_usesLockedErrorCode() {
        doThrow(exception(CONTROLLED_FILE_SIGNATURE_LOCKED))
                .when(electronicSignatureAuthorizationService).validateElectronicSignatureEnabled(99L);

        assertServiceException(() -> signatureVerificationService.verifyPasswordAndCreateSignature(
                99L, 900L, "task-1", "MATRIX_REVIEW", "APPROVE", "secret", "locked"),
                CONTROLLED_FILE_SIGNATURE_LOCKED);
        verify(adminUserService, never()).getUser(99L);
        verify(signatureMapper, never()).insert(org.mockito.ArgumentMatchers.any(DccControlledFileSignatureDO.class));
        verify(electronicSignatureFailureAuditService, never()).recordPasswordFailure(
                org.mockito.ArgumentMatchers.any(DccElectronicSignatureFailureAuditCommand.class));
        verify(signatureEvidenceService, never()).createEvidence(
                org.mockito.ArgumentMatchers.any(DccControlledFileSignatureEvidenceCreateReq.class));
    }

    private static ElectronicSignatureResult unifiedSignatureResult(Long signatureId, LocalDateTime signedAt) {
        return new ElectronicSignatureResult(signatureId, "VALID", signedAt, "SERVER_CLOCK:" + signedAt,
                "dcc-subject-version", "dcc-content-hash", "unified-evidence-hash", "SHA-256", "system-local-v1");
    }

    private static DccControlledFileSignatureEvidence signatureEvidence() {
        return DccControlledFileSignatureEvidence.builder()
                .revisionId(901L)
                .versionNo("A.1")
                .sourceFileId(1001L)
                .sourceFileHash("0e7b12ca44fe")
                .sourceFileHashAlgorithm("SHA-256")
                .sourceFileHashStatus("BOUND")
                .controlledCopyHashStatus("NOT_APPLICABLE")
                .signatureImageId(501L)
                .signatureImageVersionNo(3)
                .signatureImageFileId(1501L)
                .signatureImageFileUrl("https://example.com/signature.png")
                .signatureImageSha256("image-sha256")
                .signatureImageContentType("image/png")
                .signatureImageFileSize(2048L)
                .signatureImageStatusSnapshot("ACTIVE")
                .signatureImageVerifiedStatus("VALID")
                .evidencePayloadVersion("v3-image")
                .evidenceKeyVersion("dcc-signature-2026-05")
                .evidenceHash("6f2c91ab03d4aabb")
                .evidenceHashAlgorithm("HMAC_SHA256")
                .evidenceStatus("VALID")
                .recordVersionSnapshot("A.1")
                .recordHashSnapshot("0e7b12ca44fe")
                .build();
    }

    private AdminUserDO snapshotUser(Long deptId, String nickname) {
        return AdminUserDO.builder()
                .id(99L)
                .username("auditor")
                .nickname(nickname)
                .deptId(deptId)
                .postIds(Set.of(30L))
                .password("encoded-password")
                .build();
    }

    private void stubActorSnapshot(boolean withDept) {
        if (withDept) {
            DeptDO dept = new DeptDO();
            dept.setId(20L);
            dept.setName("质量部");
            when(deptService.getDept(20L)).thenReturn(dept);
        }
        PostDO post = new PostDO();
        post.setId(30L);
        post.setName("QA岗位");
        RoleDO role = new RoleDO();
        role.setId(40L);
        role.setName("质量审核员");
        when(postService.getPostList(Set.of(30L))).thenReturn(List.of(post));
        when(permissionService.getUserRoleIdListByUserId(99L)).thenReturn(Set.of(40L));
        when(roleService.getRoleList(Set.of(40L))).thenReturn(List.of(role));
        when(signatureImageService.requireSigningSnapshot(99L)).thenReturn(signatureImageSnapshot());
    }

    private static DccElectronicSignatureImageSnapshot signatureImageSnapshot() {
        return DccElectronicSignatureImageSnapshot.builder()
                .imageId(501L)
                .versionNo(3)
                .fileId(1501L)
                .fileUrl("https://example.com/signature.png")
                .fileName("signature.png")
                .contentType("image/png")
                .fileSize(2048L)
                .sha256("image-sha256")
                .imageStatus("ACTIVE")
                .verifiedStatus("VALID")
                .build();
    }
}
