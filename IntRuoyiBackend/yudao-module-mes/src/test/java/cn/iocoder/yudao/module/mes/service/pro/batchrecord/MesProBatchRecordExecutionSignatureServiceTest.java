package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_PASSWORD_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MesProBatchRecordExecutionSignatureServiceTest extends BaseMockitoUnitTest {

    @Mock
    private AdminUserService adminUserService;
    @Mock
    private DccElectronicSignatureAuthorizationService authorizationService;
    @Mock
    private MesProBatchRecordExecutionSignatureMapper signatureMapper;
    @Mock
    private MesProcessPoolTeamEmployeeProfileMapper employeeProfileMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private DeptService deptService;
    @Mock
    private PostService postService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ElectronicSignatureService electronicSignatureService;
    @Mock
    private GxpAuditService gxpAuditService;

    @Mock private cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageService signatureImages;
    @Mock private cn.iocoder.yudao.module.signature.service.ElectronicSignatureTransactionExecutor signatureWriter;
    @Mock private cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService signatureVerifier;
    @Mock private cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService systemSigners;
    @Mock private java.time.Clock clock;
    @Mock private MesSystemSignatureAuthenticator authentication;

    private void stubSigningUser(String name) {
        var user = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        user.setNickname(name);
        when(adminUserApi.getUser(99L)).thenReturn(user);
        var signer = new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(
                1L, "SYSTEM_USER", 99L, 99L, "46bcfeb1-bd42-4536-973f-51a73ce8ed80", 1L, "request-1");
        when(authentication.authenticate(eq(99L), any(), any())).thenReturn(signer);
        if (!name.isBlank()) {
            when(signatureImages.requireActiveSnapshotLocked(99L)).thenReturn(
                    cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageSnapshot.builder()
                            .imageId(71L).versionNo(3).fileId(91L).fileUrl("/file/91").sha256("a".repeat(64))
                            .contentType("image/png").fileSize(512L).imageStatus("ACTIVE").verifiedStatus("VALID").build());
        }
    }

    @org.mockito.Spy private MesBatchRecordSignatureSubjectAdapter subjectAdapter = new MesBatchRecordSignatureSubjectAdapter();
    @InjectMocks
    private MesProBatchRecordExecutionSignatureService signatureService;

    @Test
    void pqcAndFinalApprovalWritersPreserveLegalOpinionThroughActualAdapterAndCanonicalizer() throws Exception {
        when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser("正式审批人"));
        stubActorSnapshot();
        when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                .thenReturn(unifiedSignatureResult(7001L));
        stubSigningUser("正式审批人");
        when(signatureWriter.executeAuthenticated(any(), any())).thenReturn(unifiedSignatureResult(7001L));
        var opinions = java.util.Arrays.asList("普通中文", "第一行\n第二行", "第一行\r\n第二行", "第一段\t第二段",
                "意见\"引号\"\\原路径", "PQC_RELEASE", "APPROVE", null);
        try (var security = mockStatic(SecurityFrameworkUtils.class);
             var tenant = mockStatic(TenantContextHolder.class);
             var protocol = mockStatic(MesSignatureContentProtocol.class)) {
            tenant.when(TenantContextHolder::getRequiredTenantId).thenReturn(1L);
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            for (String opinion : opinions) {
                signatureService.recordPqcReleaseSignature(99L, 900L, 700L, "secret", opinion);
                signatureService.recordApprovalSignature(new MesProBatchRecordExecutionApprovalSignatureCommand()
                        .setExecutionId(900L).setPassword("secret").setComment(opinion)
                        .setProcessInstanceId("pi-900").setBpmTaskId("task-900")
                        .setApprovalResult("APPROVE"));
            }
        }
        var captor = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(electronicSignatureService, times(opinions.size())).sign(captor.capture());
        var pqcCommands = ArgumentCaptor.forClass(cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest.class);
        verify(signatureWriter, times(opinions.size())).executeAuthenticated(pqcCommands.capture(), any());
        var allCommands = new java.util.ArrayList<ElectronicSignatureCommand>();
        for (int index = 0; index < opinions.size(); index++) {
            allCommands.add(pqcCommands.getAllValues().get(index).command());
            allCommands.add(captor.getAllValues().get(index));
            assertEquals("正式审批人", pqcCommands.getAllValues().get(index).displayName());
        }
        // Invoke the actual production canonicalizer; it is intentionally package-private.
        var canonicalizer = Class.forName("cn.iocoder.yudao.module.signature.service.ElectronicSignatureJsonCanonicalizer")
                .getDeclaredMethod("canonicalize", String.class);
        canonicalizer.setAccessible(true);
        for (int index = 0; index < allCommands.size(); index++) {
            var command = allCommands.get(index);
            String input = opinions.get(index / 2);
            String reason = input == null ? command.actionCode() : input;
            assertEquals(reason, command.reason());
            var content = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(new SignatureSubjectCommand(
                    99L, command.moduleCode(), command.actionCode(), command.subjectType(), command.subjectId(),
                    command.expectedSubjectVersion(), command.reason()));
            String canonical = (String) canonicalizer.invoke(null, content.canonicalContentJson());
            assertEquals(reason, JsonUtils.parseTree(canonical).path("reason").asText());
            assertEquals(input == null ? "SYSTEM" : "USER", JsonUtils.parseTree(canonical).path("opinionSource").asText());
            assertEquals(input, MesBatchRecordSignatureSubjectAdapter.verifiedUserOpinion(command.subjectId(), command.actionCode(), reason));
            assertTrue(command.idempotencyKey().length() <= 191);
        }
    }

    @Test
    void productionSigningIdentitySeparatesSubmissionsAndIsStableForReplay() {
        when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser("生产员工"));
        stubActorSnapshot();
        when(electronicSignatureService.signAuthorized(any(ElectronicSignatureCommand.class), any(), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(unifiedSignatureResult(7001L));
        var first = new MesProductionSubmitSignatureContext(409L, 520L, 985L, "submit-1");
        var secondProcess = new MesProductionSubmitSignatureContext(409L, 521L, 986L, "submit-2");
        var nextSubmission = new MesProductionSubmitSignatureContext(409L, 520L, 985L, "submit-3");
        var nextOrder = new MesProductionSubmitSignatureContext(410L, 520L, 985L, "submit-1");
        for (var context : List.of(first, first, secondProcess, nextSubmission, nextOrder)) {
            signatureService.recordProductionSubmitSignature(99L, "secret", "一线生产报工提交", context);
        }

        var commands = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(electronicSignatureService, times(5)).signAuthorized(commands.capture(), any(), org.mockito.ArgumentMatchers.isNull());
        var values = commands.getAllValues();
        assertEquals(values.get(0).subjectId(), values.get(1).subjectId());
        assertEquals(values.get(0).expectedSubjectVersion(), values.get(1).expectedSubjectVersion());
        assertEquals(values.get(0).idempotencyKey(), values.get(1).idempotencyKey());
        for (int i = 2; i < values.size(); i++) {
            assertNotEquals(values.get(0).subjectId(), values.get(i).subjectId());
            assertNotEquals(values.get(0).idempotencyKey(), values.get(i).idempotencyKey());
            assertTrue(values.get(i).idempotencyKey().length() <= 191);
        }
        String[] identity = new String(Base64.getUrlDecoder().decode(values.get(0).subjectId()),
                StandardCharsets.UTF_8).split("\n", -1);
        assertEquals("MES_PRODUCTION_SUBMISSION", identity[9]);
        assertEquals("409", identity[10]);
        assertEquals(first.sourceName(), identity[11]);
        assertEquals("PRODUCTION_SUBMIT", values.get(0).actionCode());
        verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
    }

    @Test
    void missingProductionSigningContextFailsBeforeAuthenticationOrWrites() {
        assertServiceException(() -> signatureService.recordProductionSubmitSignature(
                99L, "secret", "submit", null), MesProductionSubmitSignatureContext.CONTEXT_INVALID);
        org.mockito.Mockito.verifyNoInteractions(adminUserService, authorizationService,
                adminUserApi, electronicSignatureService, signatureMapper, gxpAuditService);
    }

    @Test
    void recordSubmitSignature_success() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser("签名人"));
            stubActorSnapshot();
            when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                    .thenReturn(unifiedSignatureResult(7001L));

            Long signatureId = signatureService.recordSubmitSignature(900L, "secret", "提交执行");

            ArgumentCaptor<ElectronicSignatureCommand> captor =
                    ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
            verify(adminUserApi).reauthenticateForSignature(99L, "secret");
            verify(electronicSignatureService).sign(captor.capture());
            assertEquals(7001L, signatureId);
            assertEquals("MES", captor.getValue().moduleCode());
            assertEquals("SUBMIT", captor.getValue().actionCode());
            assertEquals("MES_BATCH_RECORD", captor.getValue().subjectType());
            assertEquals("secret", captor.getValue().credential());
            assertEquals("提交执行", captor.getValue().reason());
            assertTrue(captor.getValue().idempotencyKey().startsWith("MES|99|SUBMIT|"));
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    @Test
    void recordMarketReleaseSignature_usesFormalTransactionScopedAction() {
        stubSigningUser("上市放行人");
        when(signatureWriter.executeAuthenticated(any(), any())).thenReturn(unifiedSignatureResult(7301L));
        Long signatureId;
        try (var security = mockStatic(SecurityFrameworkUtils.class);
             var tenant = mockStatic(TenantContextHolder.class);
             var protocol = mockStatic(MesSignatureContentProtocol.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            tenant.when(TenantContextHolder::getRequiredTenantId).thenReturn(1L);
            signatureId = signatureService.recordMarketReleaseSignature(99L, 900L, 700L, "secret", "上市放行");
        }
        var request = ArgumentCaptor.forClass(cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest.class);
        verify(authentication).authenticate(eq(99L), eq("secret"), any());
        verify(signatureWriter).executeAuthenticated(request.capture(), any());
        assertEquals("上市放行人", request.getValue().displayName());
        var marketCommand = request.getValue().command();
        verify(electronicSignatureService, never()).sign(any());
        assertEquals(7301L, signatureId);
        assertEquals("MARKET_RELEASE", marketCommand.actionCode());
        assertEquals("MES_BATCH_RECORD", marketCommand.subjectType());
        assertEquals("上市放行", marketCommand.reason());
        assertTrue(marketCommand.idempotencyKey().startsWith("MES|99|MARKET_RELEASE|"));
        String subjectPayload = new String(
                Base64.getUrlDecoder().decode(marketCommand.subjectId()),
                StandardCharsets.UTF_8);
        assertTrue(subjectPayload.contains("\nMARKET_RELEASE\n"));
        assertTrue(subjectPayload.contains("\nEDHR_MARKET_RELEASE\n700\n上市放行\n"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PQC_RELEASE", "MARKET_RELEASE", "QA_DISPOSITION", "NONCONFORMANCE_REVIEW_CREATE", "PRODUCTION_REVIEW", "PQC_REVIEW", "RELEASE_SUBMIT", "MARKET_RELEASE_REJECT", "NONCONFORMANCE_REJECT"})
    void releaseSignaturePersistsFrozenIdentityThroughRealKernelAndQuery(String action) {
        var records = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper.class);
        var kernel = new cn.iocoder.yudao.module.signature.service.ElectronicSignatureServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(kernel, "adminUserApi", adminUserApi);
        cn.iocoder.yudao.module.mes.service.pro.processpool.team.SignatureImageFixture.install(kernel);
        org.springframework.test.util.ReflectionTestUtils.setField(kernel, "signatureRecordMapper", records);
        org.springframework.test.util.ReflectionTestUtils.setField(kernel, "gxpAuditService", gxpAuditService);
        org.springframework.test.util.ReflectionTestUtils.setField(kernel, "subjectAdapters", List.of(new MesBatchRecordSignatureSubjectAdapter()));
        var provider = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi.class);
        when(provider.identityDomain()).thenReturn("SYSTEM_USER");
        when(provider.credentialType(99L)).thenReturn("PASSWORD");
        org.springframework.test.util.ReflectionTestUtils.setField(kernel, "authenticationProviders", List.of(provider));
        boolean team = action.endsWith("_REVIEW");
        String originalName = action + "原签姓名";
        if (!team) {
            stubSigningUser(originalName);
            when(provider.lockAndRevalidate(any(), any())).thenAnswer(call -> call.getArgument(0));
            var writer = new cn.iocoder.yudao.module.signature.service.ElectronicSignatureTransactionExecutor(
                    records, gxpAuditService, List.of(provider), java.time.Clock.fixed(
                    java.time.Instant.parse("2026-12-24T01:35:00Z"), java.time.ZoneOffset.UTC));
            var creation = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.service.gxpaudit.SignatureCreationVerificationService.class);
            when(creation.verifySignatureCreation(any())).thenReturn(
                    new cn.iocoder.yudao.module.system.service.gxpaudit.SignatureCreationVerification("CONSISTENT", List.of(), 7502L));
            var verifier = new cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService(records, creation);
            org.springframework.test.util.ReflectionTestUtils.setField(signatureService, "signatureWriter", writer);
            org.springframework.test.util.ReflectionTestUtils.setField(signatureService, "signatureVerifier", verifier);
            var request = new org.springframework.mock.web.MockHttpServletRequest();
            request.addHeader("X-Signature-Business-Time", "2026-12-23T19:30:00");
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(request));
        }
        var signer = snapshotUser(originalName);
        if (team) {
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(signer);
            stubActorSnapshot();
            when(electronicSignatureService.signAuthorized(any(), any(), org.mockito.ArgumentMatchers.isNull()))
                    .thenAnswer(call -> kernel.signAuthorized(call.getArgument(0), call.getArgument(1), null));
        }
        var saved = new java.util.concurrent.atomic.AtomicReference<cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO>();
        when(records.insert(any(cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO.class))).thenAnswer(call -> {
            var record = (cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO) call.getArgument(0);
            record.setId(7501L);
            saved.set(record);
            return 1;
        });
        when(records.selectById(7501L)).thenAnswer(call -> saved.get());
        TenantContextHolder.setTenantId(1L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            Long id = "RELEASE_SUBMIT".equals(action)
                    ? signatureService.recordReleaseSubmission(99L, 900L, 700L, "unit-only-credential", "申请", "key").signatureId()
                    : action.endsWith("_REJECT")
                    ? signatureService.recordBatchActionSignature(99L, 900L, "unit-only-credential", "退回", action, "退回", "a".repeat(64))
                    : team
                    ? signatureService.recordTeamLeaderReviewSignature(99L, "unit-only-credential", "组长复核:" + action,
                        new MesTeamLeaderReviewSignatureContext(1001L, "APPROVED", "a".repeat(64), null, null, null))
                    : "NONCONFORMANCE_REVIEW_CREATE".equals(action)
                    ? signatureService.recordNonconformanceReviewCreateSignature(99L, 90L, "unit-only-credential", "软件测试发起评审", "a".repeat(64))
                    : "QA_DISPOSITION".equals(action)
                    ? signatureService.recordQaDispositionSignature(99L, 90L, "unit-only-credential", "符合要求", "a".repeat(64))
                    : "PQC_RELEASE".equals(action)
                    ? signatureService.recordPqcReleaseSignature(99L, 900L, 700L, "unit-only-credential", "符合要求")
                    : signatureService.recordMarketReleaseSignature(99L, 900L, 700L, "unit-only-credential", "符合要求");
            assertEquals(7501L, id);
            var record = saved.get();
            assertNotNull(record);
            var identity = JsonUtils.parseTree(record.getCanonicalContentJson()).path("signatureIdentity");
            assertEquals(5, identity.size());
            assertEquals("SYSTEM_USER", identity.path("domain").asText());
            assertEquals(99L, identity.path("signerId").asLong());
            assertEquals(99L, identity.path("operatorId").asLong());
            assertEquals(1L, identity.path("tenantId").asLong());
            assertEquals(originalName, identity.path("displayName").asText());
            assertEquals(team ? "SESSION_PLUS_SELECTED_USER_PASSWORD" : "SESSION_PLUS_PASSWORD", record.getAuthenticationMethod());
            if (!team) {
                assertEquals("V2", record.getEvidenceFormatVersion());
                assertEquals(LocalDateTime.of(2026, 12, 23, 19, 30), record.getBusinessOccurredAt());
                assertEquals(LocalDateTime.of(2026, 12, 24, 9, 35), record.getSignedAt());
                assertEquals("CAPTURED", JsonUtils.parseTree(record.getCanonicalContentJson()).at("/signatureImage/state").asText());
                verify(signatureImages).markReferencedLocked(99L, 71L);
                verify(authentication).authenticate(eq(99L), eq("unit-only-credential"), any());
            }
            assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex(record.getCanonicalContentJson()), record.getContentHash());
            String frozenJson = record.getCanonicalContentJson(), frozenEvidenceHash = record.getEvidenceHash();
            signer.setNickname("改名后的当前账号");
            var query = new cn.iocoder.yudao.module.signature.service.ElectronicSignatureQueryServiceImpl();
            org.springframework.test.util.ReflectionTestUtils.setField(query, "signatureRecordMapper", records);
            var evidence = query.getById(id);
            assertEquals(originalName, evidence.actorDisplayName(), "Trace reads the signed snapshot instead of current personnel names");
            assertEquals("SNAPSHOT", evidence.identitySnapshotStatus());
            assertEquals(frozenJson, evidence.canonicalContentJson());
            assertEquals(frozenEvidenceHash, evidence.evidenceHash());
            if ("PQC_RELEASE".equals(action)) {
                var factService = (cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService)
                        org.springframework.test.util.ReflectionTestUtils.getField(signatureService, "signatureVerifier");
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderSignatureEvidenceService
                        .requirePqcCanonical(evidence, factService.requireVerifiedFact(id));
            }
            verify(adminUserApi, times(team ? 2 : 0)).reauthenticateForSignature(99L, "unit-only-credential");
            verify(records, times(1)).insert(any(cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO.class));
            verify(gxpAuditService).append(any(GxpAuditCommand.class));
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
            TenantContextHolder.clear();
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PQC_RELEASE", "MARKET_RELEASE", "QA_DISPOSITION", "NONCONFORMANCE_REVIEW_CREATE", "TEAM_LEADER_REVIEW"})
    void releaseSignatureRejectsMissingNameBeforeKernelWrite(String action) {
        if ("TEAM_LEADER_REVIEW".equals(action)) {
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser(" "));
        } else {
            stubSigningUser(" ");
        }
        try (var security = mockStatic(SecurityFrameworkUtils.class); var tenant = mockStatic(TenantContextHolder.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            tenant.when(TenantContextHolder::getRequiredTenantId).thenReturn(1L);
            assertServiceException(() -> {
            if ("TEAM_LEADER_REVIEW".equals(action)) signatureService.recordTeamLeaderReviewSignature(99L, "unit-only-credential", "复核",
                    new MesTeamLeaderReviewSignatureContext(1001L, "APPROVED", "a".repeat(64), null, null, null));
            else if ("NONCONFORMANCE_REVIEW_CREATE".equals(action)) signatureService.recordNonconformanceReviewCreateSignature(99L, 90L, "unit-only-credential", "软件测试发起评审", "a".repeat(64));
            else if ("QA_DISPOSITION".equals(action)) signatureService.recordQaDispositionSignature(99L, 90L, "unit-only-credential", "符合要求", "a".repeat(64));
            else if ("PQC_RELEASE".equals(action)) signatureService.recordPqcReleaseSignature(99L, 900L, 700L, "unit-only-credential", "符合要求");
            else signatureService.recordMarketReleaseSignature(99L, 900L, 700L, "unit-only-credential", "符合要求");
            }, "TEAM_LEADER_REVIEW".equals(action) ? PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED
                    : PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        org.mockito.Mockito.verifyNoInteractions(electronicSignatureService, signatureMapper, signatureWriter);
    }

    @Test
    void reviewAuthenticationFailureDoesNotReachUnifiedWriter() {
        when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser("复核组长"));
        org.mockito.Mockito.doThrow(exception(USER_PASSWORD_FAILED))
                .when(adminUserApi).reauthenticateForSignature(99L, "wrong");
        assertServiceException(() -> signatureService.recordTeamLeaderReviewSignature(99L, "wrong", "复核",
                new MesTeamLeaderReviewSignatureContext(1001L, "APPROVED", "a".repeat(64), null, null, null)), USER_PASSWORD_FAILED);
        verify(electronicSignatureService, never()).signAuthorized(any(), any(), any());
        verify(electronicSignatureService, never()).sign(any());
        verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
    }

    @Test
    void recordDeviationInitiationSignature_bindsCanonicalDeviationToElectronicSignature() {
        var signer = new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(
                71L, "SYSTEM_USER", 99L, 99L, "46bcfeb1-bd42-4536-973f-51a73ce8ed80", 1L, "deviation-test");
        var user = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        user.setNickname("偏差发起人");
        when(adminUserApi.getUser(99L)).thenReturn(user);
        var image = cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageSnapshot.builder()
                .imageId(71L).versionNo(3).fileId(91L).fileUrl("/file/91").sha256("a".repeat(64))
                .contentType("image/png").fileSize(512L).imageStatus("ACTIVE").verifiedStatus("VALID").build();
        when(signatureImages.requireActiveSnapshotLocked(99L)).thenReturn(image);
        when(signatureWriter.executeAuthenticated(any(), eq(signer))).thenReturn(unifiedSignatureResult(7401L));
        var request = ArgumentCaptor.forClass(cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest.class);
        Long signatureId;
        try (var security = mockStatic(SecurityFrameworkUtils.class);
             var tenant = mockStatic(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.class);
             var protocol = mockStatic(MesSignatureContentProtocol.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            tenant.when(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder::getRequiredTenantId).thenReturn(71L);
            signatureId = signatureService.recordDeviationInitiationSignature(
                    99L, 900L, 501L, "PC-202609-0001", "BATCH-900", signer, "deviation-content-hash");
        }
        verify(authorizationService).validateElectronicSignatureEnabledLocked(99L);
        verify(signatureWriter).executeAuthenticated(request.capture(), eq(signer));
        verify(signatureVerifier).requireVerifiedFact(7401L);
        verify(signatureImages).markReferencedLocked(99L, 71L);
        var captured = request.getValue().signatureImage();
        assertEquals("CAPTURED", captured.path("state").asText());
        assertEquals("3", captured.at("/snapshot/versionNo").asText());
        assertEquals("91", captured.at("/snapshot/fileId").asText());
        assertEquals("a".repeat(64), captured.at("/snapshot/sha256").asText());
        assertEquals("偏差发起人", request.getValue().displayName());
        var command = request.getValue().command();
        assertNull(command.credential());
        assertEquals(7401L, signatureId);
        assertEquals("DEVIATION_INITIATION", command.actionCode());
        assertEquals("MES_BATCH_RECORD", command.subjectType());
        assertEquals("发起偏差 PC-202609-0001，批记录 BATCH-900", command.reason());
        assertTrue(command.idempotencyKey().startsWith("MES|99|DEVIATION_INITIATION|"));
        String subjectPayload = new String(
                Base64.getUrlDecoder().decode(command.subjectId()),
                StandardCharsets.UTF_8);
        assertTrue(subjectPayload.contains("\nDEVIATION_INITIATION\n"));
        assertTrue(subjectPayload.contains("\nEDHR_DEVIATION\n501\n"));
        assertTrue(subjectPayload.contains("deviation-content-hash"));
    }

    @Test
    void recordProductionSubmitSignature_usesSelectedEmployeeActorInsteadOfLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9001L);
            when(authorizationService.isElectronicSignatureEnabled(9102L)).thenReturn(true);
            when(adminUserService.getUser(9102L)).thenReturn(AdminUserDO.builder()
                    .id(9102L)
                    .username("selected_employee")
                    .nickname("实际填写员工")
                    .deptId(20L)
                    .postIds(Set.of(30L))
                    .password("selected-password-hash")
                    .build());
            stubActorSnapshotForUser(9102L);
            when(electronicSignatureService.signAuthorized(any(ElectronicSignatureCommand.class), any(), org.mockito.ArgumentMatchers.isNull()))
                    .thenReturn(unifiedSignatureResult(7102L));

            Long signatureId = signatureService.recordProductionSubmitSignature(9102L, "selected-secret", "一线生产报工提交", new MesProductionSubmitSignatureContext(409L, 520L, 985L, "production-submit-1"));

            ArgumentCaptor<ElectronicSignatureCommand> captor =
                    ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
            verify(adminUserApi).reauthenticateForSignature(9102L, "selected-secret");
            verify(electronicSignatureService).signAuthorized(captor.capture(), any(), org.mockito.ArgumentMatchers.isNull());
            assertEquals(7102L, signatureId);
            assertEquals("PRODUCTION_SUBMIT", captor.getValue().actionCode());
            assertEquals("一线生产报工提交", captor.getValue().reason());
            verify(authorizationService).isElectronicSignatureEnabled(9102L);
            verify(adminUserService, org.mockito.Mockito.times(2)).getUser(9102L);
            verify(adminUserService, never()).getUser(9001L);
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    @Test
    void processSignatureBindsBothTaskContentsInOneAuthorizedSignature() {
        when(authorizationService.isElectronicSignatureEnabled(9102L)).thenReturn(true);
        when(adminUserService.getUser(9102L)).thenReturn(AdminUserDO.builder().id(9102L).nickname("检验员").build());
        when(electronicSignatureService.signAuthorized(any(), any(), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(unifiedSignatureResult(7201L));
        var scope = new MesPqcProcessSignatureContext(101L, 102L, 103L, java.util.List.of(
                new MesPqcProcessSignatureContext.Member(10001L, "a".repeat(64)),
                new MesPqcProcessSignatureContext.Member(10002L, "b".repeat(64))));
        assertEquals(7201L, signatureService.recordPqcProcessSignature(9102L, "secret", scope).signatureId());
        var captor = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(electronicSignatureService).signAuthorized(captor.capture(), any(), org.mockito.ArgumentMatchers.isNull());
        var command = captor.getValue();
        var subject = MesBatchRecordSignatureSubjectAdapter.decodeFrozenSubject(command.subjectId());
        assertEquals("PQC_SUBMIT", command.actionCode());
        assertEquals(MesPqcProcessSignatureContext.SOURCE_TYPE, subject.reviewSourceType());
        assertEquals("103", subject.reviewSourceId());
        assertEquals(scope.digest(), subject.cellValuesHash());
        assertTrue(command.idempotencyKey().length() < 191);
    }

    @Test
    void recordPqcSubmitSignatureGivesRepeatedTaskFillingFreshEvidence() {
        when(authorizationService.isElectronicSignatureEnabled(9102L)).thenReturn(true);
        when(adminUserService.getUser(9102L)).thenReturn(AdminUserDO.builder()
                .id(9102L)
                .username("pqc-operator")
                .nickname("实际PQC员工")
                .deptId(20L)
                .postIds(Set.of(30L))
                .password("encoded-password")
                .build());
        stubActorSnapshotForUser(9102L);
        when(electronicSignatureService.signAuthorized(any(ElectronicSignatureCommand.class), any(), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(unifiedSignatureResult(7201L), unifiedSignatureResult(7202L));

        signatureService.recordPqcSubmitSignature(9102L, 10001L, "secret", "PQC任务10001正式提交");
        signatureService.recordPqcSubmitSignature(9102L, 10001L, "secret", "PQC任务10001正式提交");

        ArgumentCaptor<ElectronicSignatureCommand> captor =
                ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(electronicSignatureService, times(2)).signAuthorized(captor.capture(), any(), org.mockito.ArgumentMatchers.isNull());
        assertNotEquals(captor.getAllValues().get(0).subjectId(), captor.getAllValues().get(1).subjectId());
        assertNotEquals(captor.getAllValues().get(0).idempotencyKey(),
                captor.getAllValues().get(1).idempotencyKey());
        assertEquals("PQC_SUBMIT", captor.getAllValues().get(0).actionCode());
        assertEquals("PQC_SUBMIT", captor.getAllValues().get(1).actionCode());
        for (var command : captor.getAllValues()) {
            assertTrue(MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(
                    command.subjectId(), command.actionCode(), command.reason()).contains("\"reviewSourceId\":\"10001\""));
        }
    }

    @Test
    void temporaryProfileWritesUnifiedEvidenceEvenWhenSystemUserHasSameId() {
        var profile = MesProcessPoolTeamEmployeeProfileDO.builder()
                .id(8801L).employeeCode("TMP-8801").employeeName("临时工甲").enabled(true)
                .signatureCredentialType("PASSWORD").signaturePasswordHash("bcrypt-temp-sign").build();
        profile.setTenantId(1L);
        when(employeeProfileMapper.selectById(8801L)).thenReturn(profile);
        when(passwordEncoder.matches("tmp-secret", "bcrypt-temp-sign")).thenReturn(true);
        when(electronicSignatureService.signAuthorized(any(), any(), any())).thenAnswer(call -> {
            call.getArgument(2, Runnable.class).run();
            assertEquals("MES_EMPLOYEE_PROFILE", call.getArgument(1,
                    cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity.class).domain());
            return unifiedSignatureResult(880100L);
        });
        TenantContextHolder.setTenantId(1L);
        try {
            assertEquals(880100L, signatureService.recordProductionSubmitSignature(8801L, "MES_EMPLOYEE_PROFILE",
                    "tmp-secret", "production", new MesProductionSubmitSignatureContext(409L, 520L, 985L, "submission-1")));
        } finally { TenantContextHolder.clear(); }
        verify(adminUserService, never()).getUser(8801L);
        verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
    }

    @Test
    void recordProductionSubmitSignature_rejectsTemporaryEmployeeProfileWrongPassword() {
        when(employeeProfileMapper.selectById(8801L)).thenReturn(MesProcessPoolTeamEmployeeProfileDO.builder()
                .id(8801L)
                .leaderUserId(3001L)
                .employeeCode("TMP-8801")
                .employeeName("临时工甲")
                .displayName("临时工甲")
                .employeeType("TEMPORARY")
                .signatureCredentialType("PASSWORD").signaturePasswordHash("bcrypt-temp-sign")
                .enabled(Boolean.TRUE)
                .build());
        when(passwordEncoder.matches("bad-secret", "bcrypt-temp-sign")).thenReturn(false);

        assertServiceException(() -> signatureService.recordProductionSubmitSignature(8801L, "MES_EMPLOYEE_PROFILE", "bad-secret", "一线生产报工提交", new MesProductionSubmitSignatureContext(409L, 520L, 985L, "production-submit-1")),
                PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID);

        verify(passwordEncoder).matches("bad-secret", "bcrypt-temp-sign");
        verify(authorizationService, never()).isElectronicSignatureEnabled(8801L);
        verify(electronicSignatureService, never()).signAuthorized(any(ElectronicSignatureCommand.class), any(), org.mockito.ArgumentMatchers.isNull());
        verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
    }

    @Test
    void recordStage1SimulationSignature_persistsFormalLoginSessionSignatureRecord() {
        when(adminUserService.getUser(99L)).thenReturn(snapshotUser("签名人"));
        stubActorSnapshot();
        when(signatureMapper.insert(any(MesProBatchRecordExecutionSignatureDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProBatchRecordExecutionSignatureDO.class).setId(10001L);
            return 1;
        });

        Long signatureId = signatureService.recordStage1SimulationSignature(99L,
                MesProBatchRecordExecutionSignatureService.ACTION_PRODUCTION_SUBMIT, 8101L,
                "stage1", "run-001");

        assertEquals(10001L, signatureId);
        ArgumentCaptor<MesProBatchRecordExecutionSignatureDO> captor =
                ArgumentCaptor.forClass(MesProBatchRecordExecutionSignatureDO.class);
        verify(signatureMapper).insert(captor.capture());
        MesProBatchRecordExecutionSignatureDO signature = captor.getValue();
        assertEquals(0L, signature.getExecutionId());
        assertEquals(99L, signature.getActorId());
        assertEquals("PRODUCTION_SUBMIT", signature.getActionType());
        assertEquals("SIMULATION_SESSION", signature.getSignatureMode());
        assertTrue(Boolean.FALSE.equals(signature.getPasswordVerified()));
        assertEquals("MES_ACTIVE_ORDER_SIMULATION", signature.getReviewSourceType());
        assertEquals(8101L, signature.getReviewSourceId());
        assertEquals("签名人", signature.getActorName());
        assertEquals("operator", signature.getActorUsernameSnapshot());
        assertEquals("签名人", signature.getActorNicknameSnapshot());
        assertEquals("一线生产报工提交", signature.getSignaturePurpose());
        assertEquals("SIMULATION_SESSION", signature.getAuthenticationMethod());
        assertTrue(signature.getAuthorizationBasis().contains("Stage1模拟"));
        assertTrue(!signature.getAuthorizationBasis().contains("正式签名记录"));
        var eventMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper.class);
        var unified = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService.class);
        var event = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO()
                .setId(7001L).setEventType("PRODUCTION_SUBMIT").setTemplateType("SIMULATED_PRODUCTION_SUBMIT")
                .setActualEmployeeId(99L).setSignatureUserId(99L).setSignatureId(signatureId)
                .setRawPayload("{\"simulated\":true,\"simulationStage\":\"stage1\",\"simulationRunId\":\"run-001\"}")
                .setSignatureSnapshot("{\"simulated\":true,\"signatureId\":10001,\"actorId\":99,\"objectId\":8101,\"actionType\":\"PRODUCTION_SUBMIT\"}");
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            event.setTenantId(1L);
            org.mockito.Mockito.when(eventMapper.selectById(7001L)).thenReturn(event);
            org.mockito.Mockito.when(signatureMapper.selectById(signatureId)).thenReturn(signature);
            var display = new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionSignatureIdentityReader(
                    unified,eventMapper,signatureMapper,null).read(signatureId,7001L,8101L,"PRODUCTION_SUBMIT");
            assertEquals("签名人（模拟）",display.getSignerName());
            assertEquals("SIMULATION_SESSION",display.getRole());
            org.junit.jupiter.api.Assertions.assertNull(display.getSignatureId());
            org.mockito.Mockito.verifyNoInteractions(unified);
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }

        assertNotNull(signature.getSignedAt());
        verify(adminUserService, never()).isPasswordMatch(any(), any());
        verify(authorizationService, never()).isElectronicSignatureEnabled(any());
    }

    @Test
    void recordSubmitSignature_withSelectedTimeFailsFast() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser("签名人"));
            LocalDateTime selectedSignedAt = LocalDateTime.of(2026, 6, 15, 9, 5, 30);

            assertServiceException(() -> signatureService.recordSubmitSignature(900L, "secret", "提交执行",
                            new MesProBatchRecordExecutionSignatureTimeCommand()
                                    .setSelectedSignedAt(selectedSignedAt)
                                    .setSelectedTimeZone("Asia/Shanghai")
                                    .setSelectedTimeReason("补录纸质记录签名时间")),
                    PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);

            verify(adminUserApi, never()).reauthenticateForSignature(any(), any());
            verify(electronicSignatureService, never()).sign(any(ElectronicSignatureCommand.class));
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    @Test
    void recordSubmitSignature_dynamicFillerWithoutStaticPostOrRoleStillPersistsAuditedSignature() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(810L);
            when(authorizationService.isElectronicSignatureEnabled(810L)).thenReturn(true);
            when(adminUserService.getUser(810L)).thenReturn(AdminUserDO.builder()
                    .id(810L)
                    .username("wangxin")
                    .nickname("王歆")
                    .deptId(166L)
                    .postIds(Set.of())
                    .password("encoded-password")
                    .build());
            DeptDO dept = new DeptDO();
            dept.setId(166L);
            dept.setName("璞润医疗");
            when(deptService.getDept(166L)).thenReturn(dept);
            when(permissionService.getUserRoleIdListByUserId(810L)).thenReturn(Set.of());
            when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                    .thenReturn(unifiedSignatureResult(7003L));

            Long signatureId = signatureService.recordSubmitSignature(784L, "secret", "提交执行");

            ArgumentCaptor<ElectronicSignatureCommand> captor =
                    ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
            verify(adminUserApi).reauthenticateForSignature(810L, "secret");
            verify(electronicSignatureService).sign(captor.capture());
            assertEquals(7003L, signatureId);
            assertEquals("SUBMIT", captor.getValue().actionCode());
            assertEquals("提交执行", captor.getValue().reason());
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    @Test
    void recordSubmitSignature_rejectsWhenSignatureAuthorizationDisabled() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(false);

            assertServiceException(() -> signatureService.recordSubmitSignature(900L, "secret", "提交执行"),
                    PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
            verify(adminUserService, never()).getUser(99L);
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    @Test
    void recordSubmitSignature_rejectsWhenPasswordDoesNotMatch() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(AdminUserDO.builder()
                    .id(99L)
                    .password("encoded-password")
                    .build());
            org.mockito.Mockito.doThrow(exception(USER_PASSWORD_FAILED))
                    .when(adminUserApi).reauthenticateForSignature(99L, "wrong");

            assertServiceException(() -> signatureService.recordSubmitSignature(900L, "wrong", "提交执行"),
                    USER_PASSWORD_FAILED);
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
            verify(electronicSignatureService, never()).sign(any(ElectronicSignatureCommand.class));
        }
    }

    @Test
    void recordSubmitSignature_unifiedSignatureFailure_isExplicit() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser("签名人"));
            stubActorSnapshot();
            org.mockito.Mockito.doThrow(exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED))
                    .when(electronicSignatureService).sign(any(ElectronicSignatureCommand.class));

            assertServiceException(() -> signatureService.recordSubmitSignature(900L, "secret", "提交执行"),
                    PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
            verify(adminUserApi).reauthenticateForSignature(99L, "secret");
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    @Test
    void recordFieldChangeDraftSaveReturnsActualSessionEvidenceWithoutPasswordOrSubmitSignature() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser("QA"));
            stubActorSnapshot();
            var saved = new java.util.concurrent.atomic.AtomicReference<MesProBatchRecordExecutionSignatureDO>();
            when(signatureMapper.insert(any(MesProBatchRecordExecutionSignatureDO.class))).thenAnswer(invocation -> {
                var row = invocation.getArgument(0, MesProBatchRecordExecutionSignatureDO.class);
                row.setId(779L);
                saved.set(row);
                return 1;
            });
            when(signatureMapper.selectById(779L)).thenAnswer(invocation -> saved.get());
            var result = signatureService.recordFieldChangeDraftSave(
                    new MesProBatchRecordExecutionFieldAuditSignatureCommand().setExecutionId(900L)
                            .setReasonCategory("OTHER").setReasonText("正式数量来源")
                            .setSignatureChallengeHash("a".repeat(64)));
            assertEquals("DRAFT_SESSION", result.getSignatureMode());
            assertEquals(Boolean.FALSE, result.getPasswordVerified());
            assertEquals("DRAFT_SESSION", saved.get().getSignatureMode());
            assertEquals(Boolean.FALSE, saved.get().getPasswordVerified());
            assertEquals("FIELD_CHANGE", saved.get().getActionType());
            assertEquals("登录会话保存；未执行电子签名", saved.get().getAuthorizationBasis());
            org.mockito.Mockito.verifyNoInteractions(adminUserApi, electronicSignatureService, passwordEncoder);
            verify(gxpAuditService).acquireLedgerLock();
            verify(gxpAuditService).append(any());
        }
    }

    @Test
    void productionReturnSignsAsOriginalEmployeeAndKeepsLoginOperatorSeparate() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(964L)).thenReturn(true);
            when(adminUserService.getUser(964L)).thenReturn(snapshotUser("原员工").setId(964L));
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser("责任组长"));
            when(electronicSignatureService.signAuthorized(any(),any(),org.mockito.ArgumentMatchers.isNull())).thenReturn(unifiedSignatureResult(777L));
            var result=signatureService.recordProductionReturnCorrectionSignature(964L,
                    new MesProBatchRecordExecutionFieldAuditSignatureCommand().setExecutionId(0L)
                            .setReasonCategory("PRODUCTION_REPORT_CORRECTION").setReasonText("按退回原因核对次数")
                            .setPassword("employee-credential").setSignatureChallengeHash("a".repeat(64)));
            assertEquals(964L,result.getActorId());assertEquals("原员工",result.getActorName());
            assertEquals(99L,result.getOperatorId());assertEquals("责任组长",result.getOperatorName());
            var command=ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
            var identity=ArgumentCaptor.forClass(cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity.class);
            verify(electronicSignatureService).signAuthorized(command.capture(),identity.capture(),org.mockito.ArgumentMatchers.isNull());
            assertEquals(964L,identity.getValue().signerId());assertEquals("employee-credential",command.getValue().credential());
            verify(electronicSignatureService,never()).sign(any());
            org.mockito.Mockito.verifyNoInteractions(adminUserApi);
        }
    }

    @Test
    void recordFieldChangeSignature_success() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser("QA"));
            stubActorSnapshot();
            when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                    .thenReturn(unifiedSignatureResult(777L));

            MesProBatchRecordExecutionFieldAuditSignatureResult result =
                    signatureService.recordFieldChangeSignature(new MesProBatchRecordExecutionFieldAuditSignatureCommand()
                            .setExecutionId(900L)
                            .setPassword("secret")
                            .setReasonCategory("CORRECTION")
                            .setReasonText("operator correction")
                            .setSignatureChallengeHash("a".repeat(64)));

            assertEquals(777L, result.getSignatureId());
            assertEquals(99L, result.getActorId());
            assertEquals("QA", result.getActorName());
            assertEquals("PASSWORD", result.getSignatureMode());
            assertEquals(Boolean.TRUE, result.getPasswordVerified());
            ArgumentCaptor<ElectronicSignatureCommand> captor =
                    ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
            verify(adminUserApi).reauthenticateForSignature(99L, "secret");
            verify(electronicSignatureService).sign(captor.capture());
            assertEquals("FIELD_CHANGE", captor.getValue().actionCode());
            assertEquals("operator correction", captor.getValue().reason());
            assertEquals("SERVER_TIME", result.getSignatureTimeMode());
            assertEquals("Asia/Shanghai", result.getSelectedTimeZone());
            assertEquals("", result.getSelectedTimeReason());
            assertEquals("EDHR_SIGNATURE_TIME_V1", result.getSelectedTimePolicyVersion());
            assertNotNull(result.getSelectedTimeAuditHash());
            assertTrue(result.getSelectedTimeAuditHash().matches("[0-9a-f]{64}"));
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    @Test
    void recordFormReviewSignature_success() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(authorizationService.isElectronicSignatureEnabled(99L)).thenReturn(true);
            when(adminUserService.getUser(99L)).thenReturn(snapshotUser("复核人"));
            stubActorSnapshot();
            when(electronicSignatureService.sign(any(ElectronicSignatureCommand.class)))
                    .thenReturn(unifiedSignatureResult(778L));

            Long signatureId = signatureService.recordFormReviewSignature(900L, "review-secret", "复核无异常",
                    2L, "c".repeat(64), "d".repeat(64));

            ArgumentCaptor<ElectronicSignatureCommand> captor =
                    ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
            verify(adminUserApi).reauthenticateForSignature(99L, "review-secret");
            verify(electronicSignatureService).sign(captor.capture());
            assertEquals(778L, signatureId);
            assertEquals("FORM_REVIEW", captor.getValue().actionCode());
            assertEquals("复核无异常", captor.getValue().reason());
            verify(signatureMapper, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        }
    }

    private AdminUserDO snapshotUser(String nickname) {
        return AdminUserDO.builder()
                .id(99L)
                .username("operator")
                .nickname(nickname)
                .deptId(20L)
                .postIds(Set.of(30L))
                .password("encoded-password")
                .build();
    }

    private static ElectronicSignatureResult unifiedSignatureResult(Long signatureId) {
        LocalDateTime signedAt = LocalDateTime.of(2026, 9, 8, 11, 0, 0);
        return new ElectronicSignatureResult(signatureId, "VALID", signedAt, "SERVER_CLOCK:" + signedAt,
                "mes-subject-version", "mes-content-hash", "mes-evidence-hash", "SHA-256", "system-local-v1");
    }

    private void stubActorSnapshot() {
        stubActorSnapshotForUser(99L);
    }

    private void stubActorSnapshotForUser(Long actorId) {
        DeptDO dept = new DeptDO();
        dept.setId(20L);
        dept.setName("质量部");
        PostDO post = new PostDO();
        post.setId(30L);
        post.setName("QA岗位");
        RoleDO role = new RoleDO();
        role.setId(40L);
        role.setName("质量审核员");
        when(deptService.getDept(20L)).thenReturn(dept);
        when(postService.getPostList(Set.of(30L))).thenReturn(List.of(post));
        when(permissionService.getUserRoleIdListByUserId(actorId)).thenReturn(Set.of(40L));
        when(roleService.getRoleList(Set.of(40L))).thenReturn(List.of(role));
    }

    @Test
    void attachSubmitSignatureProcessInstance_updatesPersistedSubmitSignature() {
        when(signatureMapper.selectById(501L)).thenReturn(MesProBatchRecordExecutionSignatureDO.builder()
                .id(501L)
                .executionId(900L)
                .actionType("SUBMIT")
                .build());
        when(signatureMapper.updateById(any(MesProBatchRecordExecutionSignatureDO.class))).thenReturn(1);

        signatureService.attachSubmitSignatureProcessInstance(501L, 900L, "process-submit");

        ArgumentCaptor<MesProBatchRecordExecutionSignatureDO> captor =
                ArgumentCaptor.forClass(MesProBatchRecordExecutionSignatureDO.class);
        verify(signatureMapper).updateById(captor.capture());
        assertEquals(501L, captor.getValue().getId());
        assertEquals("process-submit", captor.getValue().getProcessInstanceId());
    }

    @Test
    void attachSubmitSignatureProcessInstance_mismatchFailsFastWithoutUpdate() {
        when(signatureMapper.selectById(501L)).thenReturn(MesProBatchRecordExecutionSignatureDO.builder()
                .id(501L)
                .executionId(901L)
                .actionType("SUBMIT")
                .build());

        assertServiceException(() -> signatureService.attachSubmitSignatureProcessInstance(501L, 900L, "process-submit"),
                PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        verify(signatureMapper, never()).updateById(any(MesProBatchRecordExecutionSignatureDO.class));
    }

    @Test
    void attachFieldChangeSignature_updatesFieldAuditBinding() {
        when(signatureMapper.selectOne(org.mockito.ArgumentMatchers.<Wrapper<MesProBatchRecordExecutionSignatureDO>>any()))
                .thenReturn(MesProBatchRecordExecutionSignatureDO.builder()
                .id(777L)
                .executionId(900L)
                .actionType("FIELD_CHANGE")
                .build());
        when(signatureMapper.updateById(any(MesProBatchRecordExecutionSignatureDO.class))).thenReturn(1);
        when(signatureMapper.selectById(777L)).thenReturn(MesProBatchRecordExecutionSignatureDO.builder()
                .id(777L).executionId(900L).actionType("FIELD_CHANGE").auditBatchId(888L)
                .signatureChallengeHash("b".repeat(64)).fieldAuditRevision(2L)
                .fieldAuditHeadHash("c".repeat(64)).cellValuesHash("d".repeat(64)).build());

        signatureService.attachFieldChangeSignature(new MesProBatchRecordExecutionFieldAuditSignatureAttachCommand()
                .setSignatureId(777L)
                .setExecutionId(900L)
                .setAuditBatchId(888L)
                .setSignatureChallengeHash("b".repeat(64))
                .setFieldAuditRevision(2L)
                .setFieldAuditHeadHash("c".repeat(64))
                .setCellValuesHash("d".repeat(64)));

        ArgumentCaptor<MesProBatchRecordExecutionSignatureDO> captor =
                ArgumentCaptor.forClass(MesProBatchRecordExecutionSignatureDO.class);
        verify(signatureMapper).updateById(captor.capture());
        assertEquals(777L, captor.getValue().getId());
        assertEquals(888L, captor.getValue().getAuditBatchId());
        assertEquals("b".repeat(64), captor.getValue().getSignatureChallengeHash());
        assertEquals(2L, captor.getValue().getFieldAuditRevision());
        assertEquals("c".repeat(64), captor.getValue().getFieldAuditHeadHash());
        assertEquals("d".repeat(64), captor.getValue().getCellValuesHash());
    }
}
