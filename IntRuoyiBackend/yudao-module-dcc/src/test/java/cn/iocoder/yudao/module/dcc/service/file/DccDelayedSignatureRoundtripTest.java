package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.signature.core.SignatureGovernanceModuleCode;
import cn.iocoder.yudao.module.dcc.signature.service.adapter.DccSignatureGovernanceAdapter;
import cn.iocoder.yudao.module.dcc.signature.service.policy.SignatureGovernanceOperationMode;
import cn.iocoder.yudao.module.dcc.signature.service.policy.SignatureGovernancePolicyEvaluationCommand;
import cn.iocoder.yudao.module.dcc.signature.service.policy.SignatureGovernancePolicySourceStatus;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCreateSignTaskReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileReturnTaskReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileTransferTaskReqVO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.flowable.task.api.Task;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureServiceImpl;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureQueryServiceImpl;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApiImpl;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.UserPostDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.UserPostMapper;
import cn.iocoder.yudao.module.system.dal.mysql.signature.SignatureAuthenticationEventMapper;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import cn.iocoder.yudao.module.system.service.user.AdminUserServiceImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.system.service.dept.*;
import cn.iocoder.yudao.module.system.service.permission.*;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.*;
import cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.*;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.*;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.junit.jupiter.api.*;
import java.lang.reflect.*;
import java.time.*;
import java.util.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.ESIGN_IDENTITY_BAD_CREDENTIALS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Real unified + DCC producer, actual Mapper transactions/TIMESTAMP6 and both real verifiers.
 * Account reauthentication/image/file-byte directories are explicit external ports. */
public class DccDelayedSignatureRoundtripTest {
    static void configureSigner(ElectronicSignatureServiceImpl service, AdminUserApi accounts) {
        configureSigner(service, accounts, 50, "a".repeat(64));
    }

    private static void configureSigner(ElectronicSignatureServiceImpl service, AdminUserApi accounts,
                                        int imageSize, String imageHash) {
        var authentication = mock(cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi.class);
        lenient().when(authentication.identityDomain()).thenReturn("SYSTEM_USER");
        lenient().when(authentication.credentialType(99L)).thenReturn("PASSWORD");
        lenient().when(accounts.getUser(99L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO()
                .setId(99L).setNickname("真实编制人"));
        var images = mock(cn.iocoder.yudao.module.signature.api.SignatureImageProvider.class);
        lenient().when(images.capture(99L)).thenReturn(cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree("""
                {"state":"CAPTURED","snapshot":{"imageId":"501","versionNo":"1","fileId":"1501","fileUrl":"g01-sign.png",
                "contentType":"image/png","fileSize":"%d","imageStatus":"ACTIVE","verifiedStatus":"VALID","sha256":"%s"}}
                """.formatted(imageSize, imageHash)));
        ReflectionTestUtils.setField(service, "signatureImages", images);
        ReflectionTestUtils.setField(service, "authenticationProviders", List.of(authentication));
    }

    // Use the actual migration projection with scalar JSON extraction supplied by H2 aliases.
    static void installSignatureView(JdbcTemplate jdbc) throws java.io.IOException {
        var migration = java.nio.file.Files.readString(java.nio.file.Path.of("../sql/mysql/20261225_unified_signature_projections.sql"));
        int start = migration.indexOf("VIEW dcc_file_signature_fact AS");
        String view = migration.substring(start, migration.indexOf(';', start));
        jdbc.execute("CREATE ALIAS IF NOT EXISTS DCC_SIG_JSON_EXTRACT FOR '" + DccDelayedSignatureRoundtripTest.class.getName() + ".extract'");
        jdbc.execute("CREATE ALIAS IF NOT EXISTS DCC_SIG_JSON_UNQUOTE FOR '" + DccDelayedSignatureRoundtripTest.class.getName() + ".unquote'");
        jdbc.execute("CREATE OR REPLACE " + view.replace("JSON_EXTRACT(", "DCC_SIG_JSON_EXTRACT(")
                .replace("JSON_UNQUOTE(", "DCC_SIG_JSON_UNQUOTE(")
                .replace("AS UNSIGNED", "AS BIGINT").replace("AS DATETIME", "AS TIMESTAMP")
                .replace("s.deleted = 0", "s.deleted = FALSE"));
    }
    public static String extract(String json, String path) {
        var value = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(json);
        for (String key : path.substring(2).split("\\.")) value = value.path(key);
        return value.isMissingNode() ? null : value.toString();
    }
    public static String unquote(String value) {
        return value == null ? null : cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(value).asText();
    }

    private ElectronicSignatureServiceImpl signatureService;
    private DccSignedPdfAssertions pdf;
    private byte[] storedImage;
    private JdbcTemplate jdbc;private TransactionTemplate tx;
    private DccControlledFileMapper files;private DccControlledFileSignatureMapper dccSignatures;private ElectronicSignatureRecordMapper unified;
    private DccSignatureVerificationServiceImpl producer;private DccElectronicSignatureManagementServiceImpl dccVerifier;private ElectronicSignatureQueryServiceImpl unifiedVerifier;
    @BeforeEach void setup() throws Exception {
        TenantContextHolder.setTenantId(1L);
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(99L).setTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue()),new org.springframework.mock.web.MockHttpServletRequest());
        var ds=new DriverManagerDataSource("jdbc:h2:mem:g01_roundtrip_"+UUID.randomUUID()+";MODE=MYSQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1","sa","");
        jdbc=new JdbcTemplate(ds);table(DccControlledFileDO.class,"dcc_controlled_file");table(ElectronicSignatureRecordDO.class,"system_electronic_signature");
        jdbc.execute("ALTER TABLE system_electronic_signature ALTER COLUMN subject_id VARCHAR(2048)");jdbc.execute("ALTER TABLE system_electronic_signature ALTER COLUMN reason VARCHAR(4000)");
        installSignatureView(jdbc);
        try(var schema=getClass().getResourceAsStream("/sql/dcc_b_gxp_audit_tables.sql")){
            assertNotNull(schema);
            for(String sql:new String(schema.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).split(";"))if(!sql.isBlank())jdbc.execute(sql);
        }
        jdbc.execute("ALTER TABLE gxp_audit_event ALTER COLUMN reason VARCHAR(4000)");
        jdbc.execute("ALTER TABLE gxp_audit_event ALTER COLUMN subject_id VARCHAR(2048)");jdbc.execute("ALTER TABLE gxp_audit_event ALTER COLUMN idempotency_key VARCHAR(512)");
        jdbc.execute("CREATE TABLE system_users(id BIGINT PRIMARY KEY,tenant_id BIGINT,username VARCHAR(64),nickname VARCHAR(64),status INT,deleted BIT DEFAULT FALSE)");
        jdbc.update("INSERT INTO system_users(id,tenant_id,username,nickname,status,deleted) VALUES(99,1,'compiler','真实编制人',0,FALSE)");
        var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);var config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);factory.setConfiguration(config);
        factory.setGlobalConfig(new GlobalConfig().setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO)));var session=factory.getObject();
        for(var mapper:List.of(DccControlledFileMapper.class,DccControlledFileSignatureMapper.class,ElectronicSignatureRecordMapper.class,
                GxpAuditEventMapper.class,GxpAuditLedgerSequenceMapper.class,GxpAuditPolicyOperationMapper.class,GxpAuditPolicyActivationMapper.class,GxpAuditEventRelationMapper.class,AdminUserMapper.class))session.getConfiguration().addMapper(mapper);
        var template=new SqlSessionTemplate(session);files=template.getMapper(DccControlledFileMapper.class);dccSignatures=template.getMapper(DccControlledFileSignatureMapper.class);unified=template.getMapper(ElectronicSignatureRecordMapper.class);
        tx=new TransactionTemplate(new DataSourceTransactionManager(ds));files.insert(DccControlledFileDO.builder().id(20L).tenantId(1L).requesterId(99L).versionNo("B/1").fileNumber("SOP-01")
                .title("原审批文件").fileName("signed-source.pdf")
                .sourceFileId(110L).processInstanceId("R").effectiveMode("DELAYED").build());
        var properties=new DccSignatureEvidenceProperties();properties.setKeyVersion("G01-unit");properties.setHmacSecret("task-owned-isolated-hmac-key");
        var bytePort=mock(FileService.class);when(bytePort.getFile(110L)).thenReturn(FileDO.builder().id(110L).configId(7L).path("g01-source.pdf").build());when(bytePort.getFileContent(7L,"g01-source.pdf")).thenReturn(new byte[]{1,2,3});
        var evidence=new DccControlledFileSignatureEvidenceServiceImpl();wire(evidence,"controlledFileMapper",files,"fileService",bytePort,"signatureEvidenceProperties",properties);
        storedImage = DccSignedPdfAssertions.png();
        String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(storedImage));
        when(bytePort.getFile(1501L)).thenReturn(FileDO.builder().id(1501L).configId(7L).path("g01-sign.png").build());
        when(bytePort.getFileContent(7L, "g01-sign.png")).thenAnswer(call -> storedImage);
        var imageMapper = mock(DccElectronicSignatureImageMapper.class);
        when(imageMapper.selectById(501L)).thenReturn(DccElectronicSignatureImageDO.builder()
                .id(501L).fileId(1501L).sha256(hash).fileName("g01-sign.png").build());
        var imageVerifier = new DccElectronicSignatureImageServiceImpl();
        wire(imageVerifier, "signatureImageMapper", imageMapper, "fileService", bytePort);
        var images=mock(DccElectronicSignatureImageService.class);var image=DccElectronicSignatureImageSnapshot.builder().imageId(501L).versionNo(1).fileId(1501L).fileUrl("g01-sign.png")
                .sha256(hash).contentType("image/png").fileSize((long) storedImage.length).imageStatus("ACTIVE")
                .verifiedStatus("VALID").content(storedImage.clone()).build();
        when(images.requireSigningSnapshot(99L)).thenReturn(image);
        var adapter=new DccControlledFileSignatureSubjectAdapter();wire(adapter,"signatureEvidenceService",evidence);
        signatureService = new ElectronicSignatureServiceImpl(java.time.Clock.systemUTC());
        var accounts=mock(AdminUserApi.class);var ledger=new GxpAuditServiceImpl();
        configureSigner(signatureService, accounts, storedImage.length, hash);
        wire(ledger,"auditEventMapper",template.getMapper(GxpAuditEventMapper.class),"ledgerSequenceMapper",template.getMapper(GxpAuditLedgerSequenceMapper.class),
                "policyOperationMapper",template.getMapper(GxpAuditPolicyOperationMapper.class),"policyActivationMapper",template.getMapper(GxpAuditPolicyActivationMapper.class),
                "eventRelationMapper",template.getMapper(GxpAuditEventRelationMapper.class),"adminUserMapper",template.getMapper(AdminUserMapper.class));
        var watermark=new GxpAuditLedgerSequenceDO();watermark.setTenantId(1L);watermark.setNextLedgerSequence(1L);template.getMapper(GxpAuditLedgerSequenceMapper.class).insert(watermark);
        var activation=new GxpAuditPolicyActivationDO();activation.setTenantId(1L);activation.setPolicyVersion("G01-ROUNDTRIP");activation.setPolicyHash("a".repeat(64));activation.setPreviousActivationHash("0".repeat(64));activation.setRequestId("g01-isolated-policy");activation.setActorId(99L);activation.setApprovalReference("isolated-test");activation.setActivatedAtUtc(LocalDateTime.now());activation.setEffectiveAfterSequence(0L);activation.setCanonicalActivationJson("{}");activation.setActivationHash("b".repeat(64));template.getMapper(GxpAuditPolicyActivationMapper.class).insert(activation);
        installSigningPolicy("signature.record.create", "APPROVAL_DECISION");
        installSigningPolicy("signature.dcc.distribution-receipt.create", "OPTIONAL_TEXT");
        wire(signatureService,"signatureRecordMapper",unified,"adminUserApi",accounts,"gxpAuditService",ledger,"subjectAdapters",List.of(adapter));
        producer=new DccSignatureVerificationServiceImpl();var users=mock(AdminUserService.class);when(users.getUser(99L)).thenReturn(new AdminUserDO().setId(99L).setUsername("compiler").setNickname("真实编制人").setSignatureCredentialType("PASSWORD").setDeptId(7L).setPostIds(Set.of(9L)));
        var depts=mock(DeptService.class);when(depts.getDept(7L)).thenReturn(new DeptDO().setId(7L).setName("研发"));var posts=mock(PostService.class);when(posts.getPostList(Set.of(9L))).thenReturn(List.of(new PostDO().setId(9L).setName("普通编制岗位")));
        var permissions=mock(PermissionService.class);when(permissions.getUserRoleIdListByUserId(99L)).thenReturn(Set.of(10L));var roles=mock(RoleService.class);when(roles.getRoleList(Set.of(10L))).thenReturn(List.of(new RoleDO().setId(10L).setName("普通上传用户")));
        wire(producer,"adminUserService",users,"deptService",depts,"postService",posts,"permissionService",permissions,"roleService",roles,
                "electronicSignatureAuthorizationService",mock(DccElectronicSignatureAuthorizationService.class),"signatureEvidenceService",evidence,"signatureImageService",images,
                "electronicSignatureService",signatureService);
        dccVerifier=new DccElectronicSignatureManagementServiceImpl();wire(dccVerifier,"signatureMapper",dccSignatures,"controlledFileMapper",files,"signatureEvidenceProperties",properties,"fileService",bytePort,"signatureImageService",imageVerifier,
                "signatureBindingService",mock(DccControlledFileSignatureBindingService.class));
        unifiedVerifier=new ElectronicSignatureQueryServiceImpl();wire(unifiedVerifier,"signatureRecordMapper",unified);
        var creationVerification=new SignatureCreationVerificationService();wire(creationVerification,"auditEventMapper",template.getMapper(GxpAuditEventMapper.class));
        wire(unifiedVerifier,"signatureCreationVerificationService",creationVerification);
        wire(producer, "signatureQueryService", unifiedVerifier);
        pdf = new DccSignedPdfAssertions(jdbc, template, imageVerifier, unifiedVerifier);
        wire(dccVerifier, "signatureQueryService", unifiedVerifier, "signatureRecords", pdf.service);
    }
    private void installSigningPolicy(String operationId, String reasonPolicy) {
        jdbc.update("INSERT INTO gxp_audit_policy_operation(tenant_id,policy_version,operation_id,source_type,source_locator,domain,subject_type,action_type,reason_policy,signature_policy,state_policy,retention_class,test_ids,owner,applicability,active) VALUES(1,'G01-ROUNDTRIP',?,'SERVICE_METHOD','ElectronicSignatureTransactionExecutor.executeAuthenticated','SIGNATURE','SIGNATURE_RECORD','CREATE',?,'REQUIRED','PRESENT_TO_PRESENT','GXP_ELECTRONIC_SIGNATURE','G01-roundtrip','G01','GXP',TRUE)", operationId, reasonPolicy);
    }

    @AfterEach void clear(){
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
        if (jdbc != null) jdbc.execute("SHUTDOWN");
    }

    private static final List<String> EXTERNAL_STAGES = List.of(
            "DOC_CONTROL_REVIEW", "MATRIX_REVIEW", "MATRIX_APPROVAL", "DOC_CONTROL_APPROVAL");
    private static final LocalDateTime COMPLETED = LocalDateTime.of(2025, 1, 1, 23, 59, 59);

    private static java.util.stream.Stream<Arguments> routingCases() {
        return EXTERNAL_STAGES.stream().flatMap(stage -> java.util.stream.Stream.of(
                Arguments.of(stage, "RETURN", null), Arguments.of(stage, "TRANSFER", null),
                Arguments.of(stage, "ADD_SIGN", "before"), Arguments.of(stage, "ADD_SIGN", "after")));
    }

    private void withCompletion(Runnable action) {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("X-Signature-Business-Time", COMPLETED.toString());
        var previous = RequestContextHolder.getRequestAttributes();
        try {
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            action.run();
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    // The file, signing service, signature views, creation audit and both verifiers use the H2 fixture.
    // Task execution, directory checks and route membership use isolated ports.
    @ParameterizedTest
    @MethodSource("routingCases")
    void externalRoutingBindsRoundAndTargetAndRollsBackWithWorkflow(String stage, String action, String direction) {
        String key = DccExternalFileReviewServiceImpl.BPM_PROCESS_DEFINITION_KEY;
        jdbc.update("UPDATE dcc_controlled_file SET process_type='EXTERNAL_REVIEW',process_definition_key=?,status=? WHERE id=20",
                key, "PENDING_" + stage);
        var flow = new DccControlledFileWorkflowServiceImpl();
        var external = new DccExternalFileReviewServiceImpl();
        var routes = mock(DccControlledFileRouteSnapshotMapper.class);
        when(routes.selectListByControlledFileId(20L)).thenReturn(List.of(DccControlledFileRouteSnapshotDO.builder()
                .id(5L).controlledFileId(20L).stageCode(stage).resolvedUserIds("99").build()));
        var permissions = mock(PermissionApi.class);
        when(permissions.hasAnyPermissions(eq(99L), any(String[].class))).thenReturn(true);
        var bpm = mock(BpmTaskService.class);
        var task = mock(Task.class);
        when(task.getId()).thenReturn("T");
        when(task.getTaskDefinitionKey()).thenReturn(stage);
        when(task.getProcessInstanceId()).thenReturn("R");
        when(bpm.validateTask(99L, "T")).thenReturn(task);
        wire(flow, "controlledFileMapper", files, "routeSnapshotMapper", routes, "permissionApi", permissions,
                "bpmTaskService", bpm, "signatureVerificationService", producer, "adminUserApi", mock(AdminUserApi.class),
                "approvalParticipantPostValidator", mock(DccApprovalParticipantPostValidator.class),
                "routeReadinessService", mock(DccControlledFileRouteReadinessService.class));
        wire(external, "workflowService", flow);
        String reason = "签署意见\n保留原文";
        var failure = new IllegalStateException("downstream task refused");
        Runnable submit;
        switch (action) {
            case "RETURN" -> {
                var req = new DccControlledFileReturnTaskReqVO();
                req.setTaskId("T");
                req.setPassword("credential");
                req.setReason(reason);
                req.setTargetTaskDefinitionKey("APPLICANT_REWORK");
                doThrow(failure).doNothing().when(bpm).returnTask(eq(99L), any());
                submit = () -> external.returnTask(99L, 20L, req);
            }
            case "TRANSFER" -> {
                var req = new DccControlledFileTransferTaskReqVO();
                req.setTaskId("T");
                req.setPassword("credential");
                req.setReason(reason);
                req.setAssigneeUserId(115L);
                doThrow(failure).doNothing().when(bpm).transferTask(eq(99L), any());
                submit = () -> external.transferTask(99L, 20L, req);
            }
            case "ADD_SIGN" -> {
                var req = new DccControlledFileCreateSignTaskReqVO();
                req.setTaskId("T");
                req.setPassword("credential");
                req.setReason(reason);
                req.setType(direction);
                req.setUserIds(Set.of(115L, 101L));
                doThrow(failure).doNothing().when(bpm).createSignTask(eq(99L), any());
                submit = () -> external.createSignTask(99L, 20L, req);
            }
            default -> throw new IllegalArgumentException(action);
        }
        withCompletion(() -> {
            assertSame(failure, assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> submit.run())));
            assertTrue(unified.selectList().isEmpty());
            assertTrue(dccSignatures.selectList().isEmpty());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM gxp_audit_event", Integer.class));
            assertEquals("PENDING_" + stage, files.selectById(20L).getStatus());
            verify(routes, never()).updateById(any(DccControlledFileRouteSnapshotDO.class));
            if (!"RETURN".equals(action)) {
                when(routes.updateById(any(DccControlledFileRouteSnapshotDO.class))).thenReturn(0, 1);
                var mismatch = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                        () -> tx.executeWithoutResult(s -> submit.run()));
                assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ROUTE_RUNTIME_MISMATCH
                        .getCode(), mismatch.getCode());
                assertTrue(unified.selectList().isEmpty());
                assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM gxp_audit_event", Integer.class));
            }
            tx.executeWithoutResult(s -> submit.run());
        });
        var signed = checkWorkflowRecord(stage, action, "R", reason);
        var routing = JsonUtils.parseTree(signed.getCanonicalContentJson()).path("routing");
        assertEquals(action, routing.path("actionType").asText());
        switch (action) {
            case "RETURN" -> {
                assertEquals("APPLICANT_REWORK", routing.path("returnTarget").asText());
                assertEquals("PENDING_APPLICANT_REWORK", files.selectById(20L).getStatus());
            }
            case "TRANSFER" -> assertEquals("[115]", routing.path("participantIds").toString());
            case "ADD_SIGN" -> {
                assertEquals(direction, routing.path("signType").asText());
                assertEquals("[101,115]", routing.path("participantIds").toString());
            }
        }
    }

    private static java.util.stream.Stream<Arguments> workflowCases() {
        var cases = new ArrayList<Arguments>();
        for (String key : List.of(DccControlledFileProcessDefinitionKeys.UPLOAD,
                DccControlledFileProcessDefinitionKeys.REVISION, DccControlledFileProcessDefinitionKeys.OBSOLETE,
                DccExternalFileReviewServiceImpl.BPM_PROCESS_DEFINITION_KEY)) {
            boolean obsolete = DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(key);
            boolean external = DccExternalFileReviewServiceImpl.BPM_PROCESS_DEFINITION_KEY.equals(key);
            if (external) cases.add(Arguments.of(key, "APPLICANT_REWORK", "APPROVE"));
            List<String> stages = external ? EXTERNAL_STAGES
                    : List.of("SUPERVISOR_REVIEW", "MATRIX_REVIEW", "MATRIX_APPROVAL", "DOC_CONTROL_REVIEW");
            for (var stage : stages) {
                if (obsolete && "DOC_CONTROL_REVIEW".equals(stage)) continue;
                cases.add(Arguments.of(key, stage, "APPROVE"));
                cases.add(Arguments.of(key, stage, "REJECT"));
                if (!obsolete) cases.add(Arguments.of(key, stage, "TRANSFER"));
            }
        }
        return cases.stream().flatMap(entry -> {
            var values = entry.get();
            return java.util.stream.Stream.of("PASSWORD", "PIN")
                    .map(type -> Arguments.of(values[0], values[1], values[2], type));
        });
    }

    // Only the user directory and password age configuration are isolated here. Use the real
    // credential policy and account reauthentication, including verification of the original input.
    private void installWorkflowAccount(String type, String password, String pin) {
        var encoder = new BCryptPasswordEncoder(4);
        var user = new AdminUserDO().setId(99L).setUsername("compiler").setNickname("真实编制人")
                .setDeptId(7L).setPostIds(Set.of(9L)).setStatus(0)
                .setSignatureCredentialGeneration(UUID.randomUUID().toString()).setSignatureCredentialVersion(1L)
                .setSignatureCredentialType(type).setSignaturePinHash(encoder.encode(pin))
                .setPassword(encoder.encode(password)).setPasswordUpdateTime(LocalDateTime.now());
        user.setTenantId(1L);
        var directory = mock(AdminUserMapper.class);
        when(directory.selectById(99L)).thenReturn(user);
        when(directory.selectByIdForUpdate(99L)).thenReturn(user);
        when(directory.selectPermissionSubjectForUpdate(1L, 99L)).thenReturn(user);
        var config = mock(ConfigApi.class);
        when(config.getConfigValueByKey(cn.iocoder.yudao.module.infra.enums.config.PasswordMaxAgeConfig.KEY))
                .thenReturn("90");
        var users = new AdminUserServiceImpl();
        wire(users, "userMapper", directory, "passwordEncoder", encoder, "configApi", config);
        var accounts = new AdminUserApiImpl();
        var posts = mock(UserPostMapper.class);
        when(posts.selectListByUserId(99L)).thenReturn(List.of(new UserPostDO().setUserId(99L).setPostId(9L)));
        wire(accounts, "userService", users, "userPostMapper", posts);
        var authentication = new SystemSignatureAuthenticationService(directory,
                mock(SignatureAuthenticationEventMapper.class), encoder, java.time.Clock.systemUTC(), config);
        wire(signatureService, "authenticationProviders", List.of(authentication), "adminUserApi", accounts);
        wire(producer, "adminUserService", users);
    }

    // Producer contract only. The actor's eligibility and the transition belong to each calling workflow.
    @ParameterizedTest
    @MethodSource("workflowCases")
    void workflowProducerPersistsTimesAndVerifiesOriginalRound(String key, String stage, String action, String type) {
        boolean external = DccExternalFileReviewServiceImpl.BPM_PROCESS_DEFINITION_KEY.equals(key);
        String round = key + "-round-1";
        boolean obsolete = DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(key);
        jdbc.update("UPDATE dcc_controlled_file SET process_type=?,process_definition_key=?,process_instance_id=? WHERE id=20",
                external ? "EXTERNAL_REVIEW" : "CONTROLLED_FILE", key, obsolete ? "original-file-process" : round);
        String reason = "TRANSFER".equals(action) ? "人员交接，原人员 101，接收人 115" : "审批意见";
        String password = " " + UUID.randomUUID() + " ";
        String pin = "517204";
        installWorkflowAccount(type, password, pin);
        boolean usePin = "PIN".equals(type);
        var rejected = assertThrows(ServiceException.class, () -> withCompletion(() ->
                tx.executeWithoutResult(status -> producer.verifyPasswordAndCreateWorkflowSignature(
                        99L, 20L, "T", round, stage, action, usePin ? password : pin, reason))));
        assertEquals(ESIGN_IDENTITY_BAD_CREDENTIALS.getCode(), rejected.getCode());
        assertTrue(unified.selectList().isEmpty());
        assertTrue(dccSignatures.selectList().isEmpty());
        withCompletion(() -> tx.executeWithoutResult(status -> producer.verifyPasswordAndCreateWorkflowSignature(
                99L, 20L, "T", round, stage, action, usePin ? pin : password, reason)));
        var row = checkWorkflowRecord(stage, action, round, reason);
        assertEquals("SESSION_PLUS_" + type, row.getAuthenticationMethod());
        assertEquals("DCC", row.getModuleCode());
        assertEquals("DCC_CONTROLLED_FILE", row.getSubjectType());
        assertEquals(DccControlledFileSignatureSubjectAdapter.subjectVersion(row.getSubjectId()), row.getSubjectVersion());
        if ("TRANSFER".equals(action)) assertEquals("任务转办", dccSignatures.selectById(row.getId()).getMeaningLabel());
    }

    private ElectronicSignatureRecordDO checkWorkflowRecord(String stage, String action, String round, String reason) {
        var records = unified.selectList();
        assertEquals(1, records.size());
        var row = records.get(0);
        assertEquals(99L, row.getActorId());
        assertEquals("T", row.getTaskId());
        assertEquals(stage, row.getNodeCode());
        assertEquals(action, row.getActionCode());
        assertEquals(round, row.getProcessInstanceId());
        assertEquals(reason, row.getReason());
        assertEquals(COMPLETED, row.getBusinessOccurredAt());
        assertTrue(row.getSignedAt().isAfter(COMPLETED));
        var fileFact = dccSignatures.selectById(row.getId());
        assertEquals("v4-workflow", fileFact.getEvidencePayloadVersion());
        assertEquals(stage + "_" + action, fileFact.getMeaningCode());
        assertEquals(round, fileFact.getProcessInstanceId());
        assertEquals(reason, fileFact.getComment());
        assertEquals(COMPLETED, fileFact.getBusinessOccurredAt());
        assertEquals(row.getSignedAt(), fileFact.getSignedAt());
        assertEquals("VALID", unifiedVerifier.verifyEvidence(row.getId()).verificationStatus());
        assertEquals("VALID", dccVerifier.verifySignatureEvidence(row.getId()).getVerificationStatus());
        jdbc.update("UPDATE dcc_controlled_file SET process_instance_id='next-round', file_number='CHANGED', "
                + "title='改名后文件', file_name='CHANGED.pdf' WHERE id=20");
        assertEquals(round, dccSignatures.selectById(row.getId()).getProcessInstanceId());
        assertEquals("VALID", dccVerifier.verifySignatureEvidence(row.getId()).getVerificationStatus());
        pdf.verify(row, dccVerifier);
        return row;
    }


    private static java.util.stream.Stream<String> assignmentDefinitions() {
        return java.util.stream.Stream.of(DccControlledFileProcessDefinitionKeys.UPLOAD,
                DccControlledFileProcessDefinitionKeys.REVISION, DccControlledFileProcessDefinitionKeys.OBSOLETE);
    }

    @ParameterizedTest
    @MethodSource("assignmentDefinitions")
    void assignmentRoundTripBindsLongMultilineOpinionAndCompletionTimeSeparately(String key) {
        String round = key + "-assignment";
        jdbc.update("UPDATE dcc_controlled_file SET process_definition_key=?, process_instance_id=? WHERE id=20",
                key, DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(key) ? "original-upload" : round);
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("X-Signature-Business-Time", "2025-01-01T23:59:59");
        var before = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        try {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(request));
            var facts = new DccSignoffAssignmentFacts(7L,
                    List.of(new DccSignoffAssignmentFacts.Assignee(99L, 7L), new DccSignoffAssignmentFacts.Assignee(100L, 8L)),
                    "a".repeat(64), "b".repeat(64));
            String opinion = "第一行\n第二行\t\"附件\"\\回执" + "好".repeat(980);
            var signed = tx.execute(status -> producer.signAssignment(99L, 20L, "T", round, "credential", opinion, facts));
            var record = dccSignatures.selectById(signed.getSignatureId());
            assertEquals(round, record.getProcessInstanceId());
            assertEquals(opinion, record.getComment());
            assertEquals(facts.relationPayloadHash(), record.getRelationPayloadHash());
            assertEquals(facts.assignmentPayloadHash(), record.getAssignmentPayloadHash());
            assertEquals(LocalDateTime.of(2025,1,1,23,59,59), record.getBusinessOccurredAt());
            assertEquals(signed.getSignedAt(), record.getSignedAt());
            assertEquals("VALID", unifiedVerifier.verifyEvidence(record.getId()).verificationStatus());
            assertEquals("VALID", dccVerifier.verifySignatureEvidence(record.getId()).getVerificationStatus());
            assertEquals(COMPLETED, signed.getBusinessOccurredAt());
            pdf.verify(unified.selectById(record.getId()), dccVerifier);
        } finally {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(before);
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings={"   ","\t\n","\u00A0\uFEFF\u3000"})
    void optionalApproveOpinionSurvivesRealUnifiedAndDccSigningAndBothVerifiers(String reason){
        var signed=tx.execute(status->producer.verifyPasswordAndCreateWorkflowSignature(99L,20L,"T","R","MATRIX_REVIEW","APPROVE","credential",reason));
        var u=unified.selectList().get(0);var d=dccSignatures.selectById(signed.getSignatureId());
        assertEquals("",u.getReason());assertEquals("",d.getComment());
        assertEquals("VALID",unifiedVerifier.verifyEvidence(u.getId()).verificationStatus());
        assertEquals("VALID",dccVerifier.verifySignatureEvidence(d.getId()).getVerificationStatus());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings={"   ","\u00A0\uFEFF\u3000"})
    void optionalDelayedConfirmationOpinionRetainsTimeAndEvidenceBinding(String reason){
        var time=LocalDateTime.of(2099,1,1,12,0);
        var signed=tx.execute(status->producer.verifyPasswordAndCreateDelayedConfirmationSignature(99L,20L,"T","R",2,time,"credential",reason));
        var u=unified.selectList().get(0);var d=dccSignatures.selectById(signed.getSignatureId());
        assertEquals("",u.getReason());assertEquals("",d.getComment());assertEquals(time,d.getSelectedEffectiveTime());
        pdf.verify(u, dccVerifier);
        assertEquals("VALID",unifiedVerifier.verifyEvidence(u.getId()).verificationStatus());
        assertEquals("VALID",dccVerifier.verifySignatureEvidence(d.getId()).getVerificationStatus());
    }
    private static java.util.stream.Stream<String> delayedDefinitions() {
        return java.util.stream.Stream.of(DccControlledFileProcessDefinitionKeys.UPLOAD,
                DccControlledFileProcessDefinitionKeys.REVISION);
    }

    @ParameterizedTest
    @MethodSource("delayedDefinitions")
    void delayedProofKeepsEffectiveTimeIndependentOfCompletionAndSigning(String key) {
        String round = key + "-delay";
        jdbc.update("UPDATE dcc_controlled_file SET process_definition_key=?, process_instance_id=? WHERE id=20",
                key, round);
        var selected = LocalDateTime.of(2099, 1, 1, 12, 0);
        withCompletion(() -> tx.executeWithoutResult(status -> producer.verifyPasswordAndCreateDelayedConfirmationSignature(
                99L, 20L, "T", round, 2, selected, "credential", "延迟确认")));
        var row = unified.selectList().get(0);
        var fileFact = dccSignatures.selectById(row.getId());
        assertEquals(round, row.getProcessInstanceId());
        assertEquals(selected, fileFact.getSelectedEffectiveTime());
        assertEquals(COMPLETED, fileFact.getBusinessOccurredAt());
        assertTrue(row.getSignedAt().isAfter(COMPLETED) && row.getSignedAt().isBefore(selected));
        pdf.verify(row, dccVerifier);
    }

    @Test void fileBundleKeepsEachSignaturesOwnNameAndOptionalCompletionTime() throws java.io.IOException {
        withCompletion(() -> tx.executeWithoutResult(status -> producer.verifyPasswordAndCreateWorkflowSignature(
                99L, 20L, "first", "R", "MATRIX_REVIEW", "APPROVE", "credential", "审核")));
        jdbc.update("UPDATE dcc_controlled_file SET file_number='SOP-02', title='第二版文件', file_name='second.pdf' WHERE id=20");
        tx.executeWithoutResult(status -> producer.verifyPasswordAndCreateWorkflowSignature(
                99L, 20L, "next", "R", "MATRIX_APPROVAL", "APPROVE", "credential", "批准"));
        var artifact = dccVerifier.exportSignatureEvidence(20L);
        assertTrue(artifact.fileName().contains("SOP-02"));
        try (var pdf = org.apache.pdfbox.pdmodel.PDDocument.load(artifact.bytes())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf).replaceAll("\\s+", "");
            var parts = text.split("签名审计信息");
            assertEquals(3, parts.length);
            assertTrue(parts[1].contains("原审批文件") && parts[1].contains("signed-source.pdf"));
            assertTrue(parts[1].contains("SOP-01") && !parts[1].contains("SOP-02"));
            assertTrue(parts[1].contains("实际完成时间") && !parts[1].contains("按电子签名时间"));
            assertTrue(parts[2].contains("实际完成时间") && parts[2].contains("按电子签名时间"));
            assertTrue(parts[2].contains("第二版文件") && parts[2].contains("second.pdf"));
            assertTrue(parts[2].contains("SOP-02") && !parts[2].contains("SOP-01"));
        }
    }

    @Test void policyAdapterProducesTheSameVerifiableFileProof() {
        var adapter = new DccSignatureGovernanceAdapter(producer);
        var command = SignatureGovernancePolicyEvaluationCommand.signature(SignatureGovernanceModuleCode.DCC,
                DccSignatureGovernanceAdapter.ACTION_DOC_CONTROL_REVIEW_APPROVE,
                SignatureGovernanceOperationMode.PRODUCTION_SIGNING, 99L, 20L, "T", "credential", "文控审核通过");
        var source = SignatureGovernancePolicySourceStatus.confirmed(SignatureGovernanceModuleCode.DCC,
                "dcc-current-chain", "policy-v1", "qa-owner", "approved-source-ref");
        withCompletion(() -> tx.executeWithoutResult(status -> adapter.execute(command, source)));
        var row = unified.selectList().get(0);
        assertEquals("APPROVE", row.getActionCode());
        assertEquals("DOC_CONTROL_REVIEW_APPROVE", dccSignatures.selectById(row.getId()).getMeaningCode());
        assertEquals(COMPLETED, row.getBusinessOccurredAt());
        pdf.verify(row, dccVerifier);
    }

    @Test void distributionProofKeepsOriginalFileAndProcessWhenTheFileAdvances() {
        withCompletion(() -> tx.executeWithoutResult(status -> producer.verifyPasswordAndCreateSignature(
                99L, 20L, "DISTRIBUTION:51:71", "DISTRIBUTION", "DISTRIBUTION_ACK", "credential", "")));
        var row = unified.selectList().get(0);
        assertEquals(COMPLETED, row.getBusinessOccurredAt());
        assertEquals("DISTRIBUTION_ACK", row.getActionCode());
        var query = new cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignaturePageReqVO();
        query.setFileNumber(" SOP-01 ");
        jdbc.update("UPDATE dcc_controlled_file SET process_instance_id='later', file_number='CHANGED', "
                + "title='改名后文件', file_name='CHANGED.pdf' WHERE id=20");
        assertEquals("VALID", dccVerifier.verifySignatureEvidence(row.getId()).getVerificationStatus());
        assertEquals(row.getId(), dccSignatures.selectOne(dccSignatures.createPageQuery(query)).getId());
        query.setFileNumber("CHANGED");
        assertNull(dccSignatures.selectOne(dccSignatures.createPageQuery(query)));
        pdf.verify(row, dccVerifier);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void bothPdfExportsRejectMissingOrChangedImage(boolean missing) {
        var signed = tx.execute(status -> producer.verifyPasswordAndCreateWorkflowSignature(
                99L, 20L, "T", "R", "MATRIX_REVIEW", "APPROVE", "credential", ""));
        var row = unified.selectById(signed.getSignatureId());
        assertNull(row.getBusinessOccurredAt());
        pdf.verify(row, dccVerifier);
        storedImage = missing ? null : new byte[] {9, 9, 9};
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> dccVerifier.exportSignatureEvidence(20L));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> pdf.service.exportRecordPdf("UNIFIED-" + row.getId()));
    }

    @Test void unifiedDccAndFileReadbackPreserveSameActualMicrosecondSAndBothVerify(){
        var signed=tx.execute(status->producer.verifyPasswordAndCreateDelayedConfirmationSignature(99L,20L,"T","R",2,LocalDateTime.of(2099,1,1,12,0),"credential","真实衔接关系确认"));
        var u=unified.selectList().get(0);var d=dccSignatures.selectById(signed.getSignatureId());assertEquals(0,u.getSignedAt().getNano()%1000);assertEquals(u.getSignedAt(),signed.getSignedAt());assertEquals(u.getSignedAt(),d.getSignedAt());
        jdbc.update("UPDATE dcc_controlled_file SET delayed_effective_time=?,delayed_effective_confirmed_at=?,delayed_effective_signature_id=?,delayed_effective_process_instance_id='R',controlled_time=? WHERE id=20",d.getSelectedEffectiveTime(),d.getSignedAt(),d.getId(),d.getSignedAt());
        var file=files.selectById(20L);assertEquals(u.getSignedAt(),file.getDelayedEffectiveConfirmedAt());assertEquals(u.getSignedAt(),file.getControlledTime());
        assertEquals("VALID",unifiedVerifier.verifyEvidence(u.getId()).verificationStatus());assertEquals("VALID",dccVerifier.verifySignatureEvidence(d.getId()).getVerificationStatus());
        var altered = u.getCanonicalContentJson().replace("2099-01-01T12:00:00", "2099-01-01T12:00:01");
        assertNotEquals(u.getCanonicalContentJson(), altered);
        jdbc.update("UPDATE system_electronic_signature SET canonical_content_json=? WHERE id=?", altered, u.getId());
        assertEquals("INVALID",dccVerifier.verifySignatureEvidence(d.getId()).getVerificationStatus());
        jdbc.update("UPDATE system_electronic_signature SET canonical_content_json=? WHERE id=?", u.getCanonicalContentJson(), u.getId());
        jdbc.update("UPDATE system_electronic_signature SET signed_at=? WHERE id=?",u.getSignedAt().plusNanos(1000),u.getId());assertEquals("MISMATCH",unifiedVerifier.verifyEvidence(u.getId()).verificationStatus());
    }
    @Test void lateFailureRollsBackRealUnifiedAndDccSignaturesAndRetrySucceeds(){
        assertThrows(IllegalStateException.class,()->tx.executeWithoutResult(s->{producer.verifyPasswordAndCreateDelayedConfirmationSignature(99L,20L,"T","R",2,LocalDateTime.of(2099,1,1,12,0),"credential","真实衔接确认");throw new IllegalStateException("task-owned late workflow failure");}));
        assertEquals(0,unified.selectList().size());assertEquals(0,dccSignatures.selectList().size());
        assertNotNull(tx.execute(s->producer.verifyPasswordAndCreateDelayedConfirmationSignature(99L,20L,"T","R",2,LocalDateTime.of(2099,1,1,12,0),"credential","真实衔接确认")));
    }
    private void table(Class<?> type,String name){var columns=new LinkedHashMap<String,String>();for(Class<?> c=type;c!=null;c=c.getSuperclass())for(var field:c.getDeclaredFields()){
        if(Modifier.isStatic(field.getModifiers()) || java.util.Collection.class.isAssignableFrom(field.getType()))continue;
        String column=field.getName().replaceAll("([a-z0-9])([A-Z])","$1_$2").toLowerCase();String sql=field.getType()==LocalDateTime.class?"TIMESTAMP(6)":field.getType()==LocalDate.class?"DATE":field.getType()==Long.class?"BIGINT":field.getType()==Integer.class?"INT":field.getType()==Boolean.class?"BOOLEAN":"VARCHAR(20000)";
        columns.putIfAbsent(column,column.equals("id")?"BIGINT AUTO_INCREMENT PRIMARY KEY":column.equals("deleted")?"BOOLEAN DEFAULT FALSE":sql);
    }jdbc.execute("CREATE TABLE "+name+"("+columns.entrySet().stream().map(e->e.getKey()+" "+e.getValue()).collect(java.util.stream.Collectors.joining(","))+")");}
    private void wire(Object bean,Object... pairs){for(int i=0;i<pairs.length;i+=2)ReflectionTestUtils.setField(bean,(String)pairs[i],pairs[i+1]);}
}
