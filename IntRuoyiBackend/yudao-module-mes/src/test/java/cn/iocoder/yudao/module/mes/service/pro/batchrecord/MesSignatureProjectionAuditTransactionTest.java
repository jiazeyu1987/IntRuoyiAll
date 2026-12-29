package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureV2Protocol;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesBatchRecordActivityMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesEmployeeSignatureAuthenticationService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureServiceImpl;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.dal.mysql.signature.SignatureAuthenticationEventMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.*;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.*;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.api.Trigger;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real MES service, unified signature executor, audit writer, mappers and H2 transactions.
 * The production MES view and activity/link DDL are loaded with H2-only SQL syntax adjustments.
 * Organization service ports are directory fixtures. Account and employee identities are persisted. */
class MesSignatureProjectionAuditTransactionTest {
    private static final String ACTIVITY = "mes_batch_record_activity";
    private static final String FORMAL = "mes_batch_signature_fact";
    private static final String RECORDS = "system_electronic_signature";
    private static final String EMPLOYEE_CREATE = "signature.record.create";
    private static final String DRAFT_CREATE = "edhr.field-save-evidence.create";
    private static final String BIND = "edhr.field-save-evidence.bind";
    private static final AtomicBoolean FAILURE_SAW_WRITES = new AtomicBoolean();
    private JdbcTemplate jdbc;
    private MesProBatchRecordExecutionSignatureService service;
    private MesProBatchRecordExecutionSignatureMapper signatures;
    private MesBatchRecordActivityMapper activities;
    private ElectronicSignatureRecordMapper records;
    private ElectronicSignatureVerifiedFactService verifiedFacts;
    private DataSourceTransactionManager transactionManager;

    @BeforeEach
    void fixture() throws Exception {
        TenantContextHolder.setTenantId(1L);
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:signature_audit_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        for (Class<?> row : List.of(AdminUserDO.class, MesProcessPoolTeamEmployeeProfileDO.class,
                GxpAuditEventDO.class, GxpAuditEventRelationDO.class, GxpAuditLedgerSequenceDO.class,
                GxpAuditPolicyActivationDO.class, GxpAuditPolicyOperationDO.class)) createTable(row);
        createSignatureTablesAndView();
        var config = new MybatisConfiguration();
        config.setMapUnderscoreToCamelCase(true);
        var global = new GlobalConfig().setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO))
                .setMetaObjectHandler(new DefaultDBFieldHandler());
        GlobalConfigUtils.setGlobalConfig(config, global);
        List.of(MesProBatchRecordExecutionSignatureMapper.class, MesBatchRecordActivityMapper.class,
                ElectronicSignatureRecordMapper.class, AdminUserMapper.class,
                MesProcessPoolTeamEmployeeProfileMapper.class, SignatureAuthenticationEventMapper.class,
                GxpAuditEventMapper.class, GxpAuditEventRelationMapper.class, GxpAuditLedgerSequenceMapper.class,
                GxpAuditPolicyActivationMapper.class, GxpAuditPolicyOperationMapper.class).forEach(config::addMapper);
        var plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(config);
        factory.setGlobalConfig(global);
        factory.setPlugins(plugins);
        var session = new SqlSessionTemplate(Objects.requireNonNull(factory.getObject()));
        transactionManager = new DataSourceTransactionManager(dataSource);
        signatures = session.getMapper(MesProBatchRecordExecutionSignatureMapper.class);
        activities = session.getMapper(MesBatchRecordActivityMapper.class);
        records = session.getMapper(ElectronicSignatureRecordMapper.class);
        var accounts = session.getMapper(AdminUserMapper.class);
        var profiles = session.getMapper(MesProcessPoolTeamEmployeeProfileMapper.class);
        var encoder = new BCryptPasswordEncoder(4);
        var clock = Clock.fixed(Instant.parse("2026-12-26T01:00:00Z"), ZoneOffset.UTC);
        var user = AdminUserDO.builder().id(99L).username("device-user").nickname("Device operator").status(0).build();
        user.setTenantId(1L);
        accounts.insert(user);
        var profile = MesProcessPoolTeamEmployeeProfileDO.builder().id(8801L).employeeCode("TMP-8801")
                .employeeName("Employee A").displayName("Employee A").enabled(true)
                .signatureCredentialType("PASSWORD").signatureCredentialStatus("ACTIVE")
                .signatureCredentialGeneration("46bcfeb1-bd42-4536-973f-51a73ce8ed80")
                .signatureCredentialVersion(1L).signatureFailureCount(0)
                .signaturePasswordUpdatedAt(LocalDateTime.of(2026, 12, 25, 9, 0))
                .signaturePasswordHash(encoder.encode("fixture-signature-password")).build();
        profile.setTenantId(1L);
        profiles.insert(profile);
        var writer = new GxpAuditServiceImpl();
        ReflectionTestUtils.setField(writer, "adminUserMapper", accounts);
        ReflectionTestUtils.setField(writer, "auditEventMapper", session.getMapper(GxpAuditEventMapper.class));
        ReflectionTestUtils.setField(writer, "eventRelationMapper", session.getMapper(GxpAuditEventRelationMapper.class));
        ReflectionTestUtils.setField(writer, "ledgerSequenceMapper", session.getMapper(GxpAuditLedgerSequenceMapper.class));
        ReflectionTestUtils.setField(writer, "policyActivationMapper", session.getMapper(GxpAuditPolicyActivationMapper.class));
        ReflectionTestUtils.setField(writer, "policyOperationMapper", session.getMapper(GxpAuditPolicyOperationMapper.class));
        var audit = (GxpAuditService) transactional(writer);
        var adapter = new MesBatchRecordSignatureSubjectAdapter();
        var kernel = new ElectronicSignatureServiceImpl(clock);
        ReflectionTestUtils.setField(kernel, "signatureRecordMapper", records);
        ReflectionTestUtils.setField(kernel, "gxpAuditService", audit);
        ReflectionTestUtils.setField(kernel, "subjectAdapters", List.of(adapter));
        ReflectionTestUtils.setField(kernel, "authenticationProviders", List.of(
                new MesEmployeeSignatureAuthenticationService(profiles,
                        session.getMapper(SignatureAuthenticationEventMapper.class), encoder, clock)));
        var creation = new SignatureCreationVerificationService();
        ReflectionTestUtils.setField(creation, "auditEventMapper", session.getMapper(GxpAuditEventMapper.class));
        verifiedFacts = new ElectronicSignatureVerifiedFactService(records, creation);
        var target = new MesProBatchRecordExecutionSignatureService();
        ReflectionTestUtils.setField(target, "signatureMapper", signatures);
        ReflectionTestUtils.setField(target, "activityMapper", activities);
        var directory = mock(AdminUserService.class);
        when(directory.getUser(99L)).thenAnswer(call -> accounts.selectById(99L));
        ReflectionTestUtils.setField(target, "adminUserService", directory);
        ReflectionTestUtils.setField(target, "deptService", mock(DeptService.class));
        ReflectionTestUtils.setField(target, "postService", mock(PostService.class));
        var roles = mock(RoleService.class);
        var permissions = mock(PermissionService.class);
        when(permissions.getUserRoleIdListByUserId(99L)).thenReturn(Set.of(31L));
        when(roles.getRoleList(Set.of(31L))).thenReturn(List.of(new RoleDO().setId(31L).setName("Production operator")));
        ReflectionTestUtils.setField(target, "roleService", roles);
        ReflectionTestUtils.setField(target, "permissionService", permissions);
        ReflectionTestUtils.setField(target, "employeeProfileMapper", profiles);
        ReflectionTestUtils.setField(target, "passwordEncoder", encoder);
        ReflectionTestUtils.setField(target, "electronicSignatureService", (ElectronicSignatureService) transactional(kernel));
        ReflectionTestUtils.setField(target, "gxpAuditService", audit);
        service = (MesProBatchRecordExecutionSignatureService) transactional(target);
        LoginUser actor = new LoginUser();
        actor.setId(99L);
        actor.setTenantId(1L);
        actor.setUserType(2);
        actor.setInfo(Map.of("username", "device-user", LoginUser.INFO_KEY_NICKNAME, "Device operator"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor, null));
        jdbc.update("INSERT INTO gxp_audit_ledger_sequence(tenant_id,next_ledger_sequence) VALUES(1,1)");
        jdbc.update("INSERT INTO gxp_audit_policy_activation(id,tenant_id,policy_version) VALUES(1,1,'signature-fixture')");
        for (String operation : List.of(DRAFT_CREATE, BIND)) {
            jdbc.update("INSERT INTO gxp_audit_policy_operation(tenant_id,policy_version,operation_id,domain,"
                    + "subject_type,action_type,reason_policy,signature_policy,state_policy,applicability,active)"
                    + " VALUES(1,'signature-fixture',?,'MES','MES_SIGNATURE_PROJECTION',?,"
                    + "'SYSTEM_WITH_OPTIONAL_TEXT','NONE',?,'GXP',1)", operation,
                    BIND.equals(operation) ? "UPDATE" : "CREATE",
                    BIND.equals(operation) ? "PRESENT_TO_PRESENT" : "ABSENT_TO_PRESENT");
        }
        jdbc.update("INSERT INTO gxp_audit_policy_operation(tenant_id,policy_version,operation_id,domain,"
                + "subject_type,action_type,reason_policy,signature_policy,state_policy,applicability,active)"
                + " VALUES(1,'signature-fixture',?,'SIGNATURE','SIGNATURE_RECORD','CREATE',"
                + "'USER_REQUIRED','REQUIRED','NO_SIGNATURE_RECORD_TO_ELECTRONIC_SIGNATURE_RECORDED','GXP',1)", EMPLOYEE_CREATE);
        FAILURE_SAW_WRITES.set(false);
    }

    @AfterEach
    void close() throws SQLException {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
        if (jdbc != null) {
            // SHUTDOWN closes H2 before JdbcTemplate can inspect statement warnings.
            try (Connection connection = Objects.requireNonNull(jdbc.getDataSource()).getConnection();
                 var statement = connection.createStatement()) {
                statement.execute("SHUTDOWN");
            }
        }
    }

    @Test
    void employeeCreateCapturesPersistedProjectionWithoutInventingSystemSigner() {
        Long id = employeeSubmit("fixture-signature-password");
        assertEquals(1, count(RECORDS));
        assertEquals(1, count(FORMAL));
        assertEquals(0, count(ACTIVITY));
        assertEquals(1, count("gxp_audit_event"));
        var record = records.selectById(id);
        JSONObject event = event(EMPLOYEE_CREATE);
        assertEquals("NO_SIGNATURE_RECORD", event.getString("before_state"));
        assertEquals(new JSONObject(), JSON.parseObject(event.getString("before_state_json")));
        assertEquals("ELECTRONIC_SIGNATURE_RECORDED", event.getString("after_state"));
        JSONObject after = JSON.parseObject(event.getString("after_state_json"));
        assertEquals(id, after.getLong("signatureId"));
        assertEquals(record.getSubjectId(), after.getString("subjectId"));
        assertEquals(record.getSubjectVersion(), after.getString("subjectVersion"));
        assertEquals(record.getContentHash(), after.getString("contentHash"));
        assertEquals(record.getEvidenceHash(), after.getString("evidenceHash"));
        assertEquals(record.getReason(), after.getString("reason"));
        assertEquals(8801L, after.getLong("actorId"));
        assertEquals(99L, event.getLong("actor_id"));
        JSONObject authenticated = JSON.parseObject(event.getString("authenticated_actor_json"));
        JSONObject performer = JSON.parseObject(event.getString("performed_by_json"));
        assertEquals(99L, authenticated.getLong("actorId"));
        assertEquals("device-user", authenticated.getString("username"));
        assertEquals(authenticated, performer);
        var content = JsonUtils.parseTree(record.getCanonicalContentJson());
        var identity = content.path("signatureIdentity");
        assertEquals("MES_EMPLOYEE_PROFILE", identity.path("domain").asText());
        assertEquals("8801", identity.path("signerId").asText());
        assertEquals("99", identity.path("operatorId").asText());
        assertEquals("Employee A", identity.path("displayName").asText());
        assertEquals("NOT_REQUIRED", content.path("signatureImage").path("state").asText());
        assertEquals(id.toString(), event.getString("signature_record_id"));
        assertEquals("SESSION_PLUS_EMPLOYEE_PROFILE_PASSWORD", record.getAuthenticationMethod());
        var projected = signatures.selectById(id);
        assertEquals("PASSWORD", projected.getSignatureMode());
        assertTrue(projected.getPasswordVerified());
        assertEquals(8801L, projected.getActorId());
        assertEquals("Employee A", projected.getActorName());
        assertNull(projected.getActorUsernameSnapshot(), "Employee code must never be borrowed from the device account");
        assertEquals("VALID", verifiedFacts.requireVerifiedFact(id).verification().verificationStatus());
        assertFalse(event.toJSONString().contains("fixture-signature-password"));
        assertFalse(event.toJSONString().contains("signaturePasswordHash"));
        assertFalse(record.getCanonicalContentJson().contains("fixture-signature-password"));
    }

    @Test
    void personnelSnapshotProjectionRetainsCapturedValuesAfterDirectoryChanges() {
        var directory = mock(AdminUserService.class);
        var departments = mock(DeptService.class);
        var posts = mock(PostService.class);
        var permissions = mock(PermissionService.class);
        var roles = mock(RoleService.class);
        var user = AdminUserDO.builder().id(99L).username("device-before-transfer").nickname("Device operator")
                .deptId(8L).postIds(Set.of(9L)).build();
        var department = new DeptDO().setId(8L).setName("Captured department");
        var post = new PostDO().setId(9L).setName("Captured post");
        var role = new RoleDO().setId(31L).setName("Captured role");
        when(directory.getUser(99L)).thenReturn(user);
        when(departments.getDept(8L)).thenReturn(department);
        when(posts.getPostList(Set.of(9L))).thenReturn(List.of(post));
        when(permissions.getUserRoleIdListByUserId(99L)).thenReturn(Set.of(31L));
        when(roles.getRoleList(Set.of(31L))).thenReturn(List.of(role));
        var adapter = new MesBatchRecordSignatureSubjectAdapter(directory,
                new MesBatchRecordSignatureActorSnapshot(departments, posts, permissions, roles));
        String subjectId = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(101L, "SUBMIT",
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        var command = new SignatureSubjectCommand(99L, "MES", "SUBMIT", "MES_BATCH_RECORD", subjectId,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId), "Personnel projection fixture");
        var captured = adapter.loadAndAuthorize(command);
        // Use both JSON bodies from the signing adapter to test the view independently of authentication.
        var row = ElectronicSignatureRecordDO.builder().moduleCode("MES").actionCode("SUBMIT")
                .subjectType(captured.subjectType()).subjectId(captured.subjectId()).subjectVersion(captured.subjectVersion())
                .actorId(99L).meaningCode("SUBMIT").meaningLabel("Batch record submit").reason(command.reason())
                .signedAt(LocalDateTime.of(2026, 12, 26, 9, 0)).timeEvidenceId("projection-fixture")
                .authenticationMethod("SESSION_PLUS_PASSWORD").canonicalContentJson(captured.canonicalContentJson())
                .afterContentJson(captured.afterContentJson()).contentHash(DigestUtil.sha256Hex(captured.canonicalContentJson()))
                .afterContentHash(DigestUtil.sha256Hex(captured.afterContentJson())).algorithm("SHA-256")
                .keyVersion("digest-format-v2").policyVersion(MesBatchRecordSignatureSubjectAdapter.POLICY_VERSION)
                .verificationStatus("VALID").idempotencyKey("personnel-projection-fixture")
                .commandHash(DigestUtil.sha256Hex(subjectId)).evidenceFormatVersion("V2").commandHashVersion("V2").build();
        row.setTenantId(1L);
        row.setEvidenceHash(ElectronicSignatureV2Protocol.hash(
                ElectronicSignatureV2Protocol.evidence(row, JsonUtils.parseTree(row.getCanonicalContentJson()))));
        jdbc.update("INSERT INTO mes_pro_batch_record_execution(id,tenant_id,deleted) VALUES(101,1,0)");
        assertEquals(1, records.insert(row));
        java.util.function.Consumer<MesProBatchRecordExecutionSignatureDO> assertCaptured = projected -> {
            assertNotNull(projected);
            assertEquals(101L, projected.getExecutionId());
            assertEquals("SUBMIT", projected.getActionType());
            assertEquals("device-before-transfer", projected.getActorUsernameSnapshot());
            assertEquals(8L, projected.getActorDeptIdSnapshot());
            assertEquals("Captured department", projected.getActorDeptNameSnapshot());
            assertEquals("Captured post", projected.getActorPostNamesSnapshot());
            assertEquals("Captured role", projected.getActorRoleNamesSnapshot());
            assertEquals("CAPTURED", projected.getSnapshotStatus());
        };
        assertCaptured.accept(signatures.selectById(row.getId()));
        user.setUsername("device-after-transfer");
        department.setName("Current department");
        post.setName("Current post");
        role.setName("Current role");
        var current = JsonUtils.parseTree(adapter.loadAndAuthorize(command).afterContentJson()).path("personnelSnapshot");
        assertEquals("device-after-transfer", current.path("actorUsernameSnapshot").asText());
        assertEquals("Current department", current.path("actorDeptNameSnapshot").asText());
        assertEquals("Current post", current.path("actorPostNamesSnapshot").asText());
        assertEquals("Current role", current.path("actorRoleNamesSnapshot").asText());
        clearInvocations(directory, departments, posts, permissions, roles);
        assertCaptured.accept(signatures.selectById(row.getId()));
        assertEquals(captured.afterContentJson(), records.selectById(row.getId()).getAfterContentJson());
        verifyNoInteractions(directory, departments, posts, permissions, roles);
        assertEquals(0, count("gxp_audit_event"), "This case covers persisted projection only");
    }

    @Test
    void draftCreateCapturesActualUnverifiedSessionEvidence() {
        Long id = service.recordFieldChangeDraftSave(draft()).getSignatureId();
        assertEquals(1, count("gxp_audit_event"));
        JSONObject event = event(DRAFT_CREATE);
        assertEquals("ABSENT", event.getString("before_state"));
        assertEquals(snapshot(id), JSON.parseObject(event.getString("after_state_json")));
        assertFalse(signatures.selectFieldEvidence(id).getPasswordVerified());
        assertEquals("DRAFT_SESSION", signatures.selectFieldEvidence(id).getSignatureMode());
        assertEquals("Production operator", signatures.selectFieldEvidence(id).getActorRoleNamesSnapshot());
        assertEquals(1, count(ACTIVITY));
        assertEquals(0, count(FORMAL));
        assertEquals(0, count(RECORDS));
        assertNull(signatures.selectById(id), "Draft activity must stay outside the formal view");
        assertNull(event.getString("signature_record_id"));
    }

    @Test
    void bindingCapturesExactPersistedBeforeAndAfter() {
        Long id = seedDraft();
        JSONObject before = snapshot(id);
        service.attachFieldChangeSignature(binding(id));
        assertEquals(1, count("gxp_audit_event"));
        JSONObject event = event(BIND);
        assertEquals(before, JSON.parseObject(event.getString("before_state_json")));
        assertEquals(snapshot(id), JSON.parseObject(event.getString("after_state_json")));
        assertEquals(7001L, signatures.selectFieldEvidence(id).getAuditBatchId());
        assertEquals("head-after", signatures.selectFieldEvidence(id).getFieldAuditHeadHash());
        assertEquals("challenge-before", signatures.selectFieldEvidence(id).getSignatureChallengeHash());
        assertFalse(signatures.selectFieldEvidence(id).getPasswordVerified());
    }

    @Test
    void employeeAuditFailureRollsBackProjectionAndLedger() {
        installEmployeeFailureTrigger();
        RuntimeException failure = assertThrows(RuntimeException.class, () -> employeeSubmit("fixture-signature-password"));
        assertInjectedFailure(failure);
        assertTrue(FAILURE_SAW_WRITES.get(), "Audit failure must see the real signature, view and event");
        assertNoEvidence();
        assertAuditRollback();
    }

    @Test
    void draftAuditFailureRollsBackProjectionAndLedger() {
        installFailureTrigger();
        assertThrows(RuntimeException.class, () -> service.recordFieldChangeDraftSave(draft()));
        assertTrue(FAILURE_SAW_WRITES.get());
        assertNoEvidence();
        assertAuditRollback();
    }

    @Test
    void bindingAuditFailureRestoresPriorPersistedBindings() {
        Long id = seedDraft();
        JSONObject before = snapshot(id);
        installFailureTrigger();
        assertThrows(RuntimeException.class, () -> service.attachFieldChangeSignature(binding(id)));
        assertTrue(FAILURE_SAW_WRITES.get());
        assertEquals(before, snapshot(id));
        assertAuditRollback();
    }

    @Test
    void missingActivatedOperationRejectsProjectionCommit() {
        jdbc.update("DELETE FROM gxp_audit_policy_operation WHERE operation_id=?", EMPLOYEE_CREATE);
        assertThrows(RuntimeException.class, () -> employeeSubmit("fixture-signature-password"));
        assertNoEvidence();
        assertAuditRollback();
    }

    @Test
    void parentFailureRollsBackBothProjectionEventsAndBinding() {
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    Long id = service.recordFieldChangeDraftSave(draft()).getSignatureId();
                    service.attachFieldChangeSignature(binding(id));
                    assertEquals(2, count("gxp_audit_event"));
                    assertEquals(7001L, signatures.selectFieldEvidence(id).getAuditBatchId());
                    throw new IllegalStateException("parent field-save failure");
                }));
        assertNoEvidence();
        assertAuditRollback();
    }

    @Test
    void invalidPasswordCannotWriteProjectionOrAudit() {
        assertThrows(RuntimeException.class, () -> employeeSubmit("wrong"));
        assertNoEvidence();
        assertAuditRollback();
    }

    @Test
    void mismatchingExecutionCannotRebindProjection() {
        Long id = seedDraft();
        JSONObject before = snapshot(id);
        assertThrows(RuntimeException.class, () -> service.attachFieldChangeSignature(binding(id).setExecutionId(222L)));
        assertEquals(before, snapshot(id));
        assertAuditRollback();
    }

    private MesProductionSubmitSignatureContext productionContext() {
        return new MesProductionSubmitSignatureContext(409L, 520L, 985L, "production-submit-1");
    }

    private Long employeeSubmit(String password) {
        return service.recordProductionSubmitSignature(8801L, AuthorizedSignatureIdentity.EMPLOYEE_PROFILE,
                password, "Production submit", productionContext());
    }

    private Long seedDraft() {
        // Persist through the real activity mapper. The fixture itself is outside the audited action under test.
        var row = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesBatchRecordActivityDO();
        row.setId(com.baomidou.mybatisplus.core.toolkit.IdWorker.getId()).setExecutionId(101L).setActorId(99L)
                .setActorName("Device operator").setActionType("FIELD_CHANGE").setSignatureMode("DRAFT_SESSION")
                .setPasswordVerified(false).setSignatureChallengeHash("challenge-before")
                .setSignedAt(LocalDateTime.of(2026, 9, 29, 1, 2, 3)).setComment("existing reason");
        activities.insert(row);
        assertNotNull(signatures.selectFieldEvidence(row.getId()));
        assertNull(signatures.selectById(row.getId()));
        return row.getId();
    }

    private MesProBatchRecordExecutionFieldAuditSignatureCommand draft() {
        return new MesProBatchRecordExecutionFieldAuditSignatureCommand().setExecutionId(101L)
                .setReasonCategory("CORRECTION").setReasonText("Observed correction")
                .setSignatureChallengeHash("challenge-before");
    }

    private MesProBatchRecordExecutionFieldAuditSignatureAttachCommand binding(Long id) {
        return new MesProBatchRecordExecutionFieldAuditSignatureAttachCommand().setSignatureId(id)
                .setExecutionId(101L).setAuditBatchId(7001L).setSignatureChallengeHash("challenge-before")
                .setFieldAuditRevision(2L).setFieldAuditHeadHash("head-after").setCellValuesHash("cells-after");
    }

    private JSONObject snapshot(Long id) { return JSON.parseObject(JsonUtils.toJsonString(signatures.selectFieldEvidence(id))); }
    private int count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class); }
    private JSONObject event(String operation) {
        return new JSONObject(jdbc.queryForMap("SELECT * FROM gxp_audit_event WHERE operation_id=?", operation));
    }
    private void assertAuditRollback() {
        assertEquals(0, count("gxp_audit_event"));
        assertEquals(0, count("gxp_audit_event_relation"));
        assertEquals(1L, jdbc.queryForObject("SELECT next_ledger_sequence FROM gxp_audit_ledger_sequence", Long.class));
    }
    private void assertNoEvidence() {
        assertEquals(0, count(ACTIVITY));
        assertEquals(0, count(RECORDS));
        assertEquals(0, count(FORMAL));
        assertEquals(0, count("mes_signature_link"));
    }
    private void assertInjectedFailure(Throwable failure) {
        Throwable cause = failure;
        while (cause != null && (cause.getMessage() == null || !cause.getMessage().contains("Injected projection audit"))) {
            cause = cause.getCause();
        }
        assertNotNull(cause, "Failure must come from the installed database trigger");
    }
    private void installFailureTrigger() {
        jdbc.execute("CREATE TRIGGER fail_signature_relation BEFORE INSERT ON gxp_audit_event_relation FOR EACH ROW CALL '"
                + FailRelation.class.getName() + "'");
    }
    private void installEmployeeFailureTrigger() {
        // Unified signature creation deliberately has no relation rows. Fail its real audit INSERT instead.
        jdbc.execute("CREATE TRIGGER fail_signature_event AFTER INSERT ON gxp_audit_event FOR EACH ROW CALL '"
                + FailEmployeeEvent.class.getName() + "'");
    }
    public static class FailEmployeeEvent implements Trigger {
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            try (var statement = connection.createStatement(); var rows = statement.executeQuery(
                    "SELECT (SELECT COUNT(*) FROM " + RECORDS + "),(SELECT COUNT(*) FROM " + FORMAL + "),"
                            + "(SELECT COUNT(*) FROM gxp_audit_event WHERE operation_id='" + EMPLOYEE_CREATE + "')")) {
                rows.next();
                FAILURE_SAW_WRITES.set(rows.getInt(1) == 1 && rows.getInt(2) == 1 && rows.getInt(3) == 1);
            }
            throw new SQLException("Injected projection audit event failure");
        }
    }
    public static class FailRelation implements Trigger {
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            try (var statement = connection.createStatement(); var rows = statement.executeQuery(
                    "SELECT (SELECT COUNT(*) FROM " + ACTIVITY + "),(SELECT COUNT(*) FROM gxp_audit_event),"
                            + "(SELECT COUNT(*) FROM gxp_audit_event WHERE operation_id='" + BIND + "'),"
                            + "(SELECT COUNT(*) FROM " + ACTIVITY + " WHERE audit_batch_id=7001"
                            + " AND signature_challenge_hash='challenge-before' AND field_audit_revision=2"
                            + " AND field_audit_head_hash='head-after' AND cell_values_hash='cells-after')")) {
                rows.next();
                FAILURE_SAW_WRITES.set(rows.getInt(1) > 0 && rows.getInt(2) > 0
                        && (rows.getInt(3) == 0 || rows.getInt(4) == 1));
            }
            throw new SQLException("Injected projection audit relation failure");
        }
    }

    private void createSignatureTablesAndView() throws Exception {
        String signatureSchema = Files.readString(Path.of("../yudao-module-signature/src/test/resources/sql/create_tables.sql"));
        int end = signatureSchema.indexOf(");");
        jdbc.execute(signatureSchema.substring(0, end + 1));
        String projections = Files.readString(Path.of("../sql/mysql/20261225_unified_signature_projections.sql"));
        for (String name : List.of("mes_signature_link", ACTIVITY)) {
            int start = projections.indexOf("CREATE TABLE IF NOT EXISTS " + name);
            int stop = projections.indexOf(";", start);
            String table = projections.substring(start, stop).replaceAll("(?s) ENGINE=InnoDB.*$", "")
                    .replaceAll("(?m)^    KEY idx_activity_execution[^\n]*\n", "")
                    .replace("DEFAULT b'0'", "DEFAULT 0");
            jdbc.execute(table);
        }
        jdbc.execute("CREATE TABLE mes_pro_batch_record_execution(id BIGINT PRIMARY KEY, tenant_id BIGINT, deleted INT DEFAULT 0)");
        jdbc.execute("CREATE TABLE mes_pro_batch_record_execution_field_audit_batch(id BIGINT PRIMARY KEY, tenant_id BIGINT,"
                + " execution_id BIGINT, signature_id BIGINT, reason_category VARCHAR(64), deleted INT DEFAULT 0)");
        jdbc.execute("CREATE ALIAS JSON_EXTRACT FOR '" + JsonFunctions.class.getName() + ".extract'");
        jdbc.execute("CREATE ALIAS JSON_UNQUOTE FOR '" + JsonFunctions.class.getName() + ".unquote'");
        String view = Files.readString(Path.of("../sql/mysql/20261226_mes_signature_personnel_snapshot.sql"));
        view = view.substring(view.indexOf("CREATE OR REPLACE"))
                .replace("ALGORITHM=TEMPTABLE SQL SECURITY INVOKER ", "")
                .replace(" COLLATE utf8mb4_unicode_ci", "").replace("AS UNSIGNED", "AS BIGINT")
                // H2 CHAR without a length truncates 101 to 1. MySQL's cast keeps the complete identifier.
                .replace("CAST(e.id AS CHAR)", "CAST(e.id AS VARCHAR)");
        jdbc.execute(view);
    }

    /** H2 adapters for the two MySQL JSON scalar functions used by the unchanged view expressions. */
    public static class JsonFunctions {
        public static String extract(String json, String path) {
            if (json == null) return null;
            var value = JsonUtils.parseTree(json);
            for (String part : path.substring(2).split("\\.")) value = value.path(part);
            return value.isMissingNode() ? null : value.toString();
        }
        public static String unquote(String json) {
            if (json == null) return null;
            return JsonUtils.parseTree(json).asText();
        }
    }
    private Object transactional(Object target) {
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(transactionManager, new AnnotationTransactionAttributeSource()));
        return proxy.getProxy();
    }
    private void createTable(Class<?> row) {
        List<String> columns = new ArrayList<>();
        for (Class<?> type = row; type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                var mapping = field.getAnnotation(TableField.class);
                if (Modifier.isStatic(field.getModifiers()) || (mapping != null && !mapping.exist())) continue;
                String name = mapping != null && !mapping.value().isBlank() ? mapping.value()
                        : field.getName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
                String sqlType = field.getType() == Long.class ? "BIGINT" : field.getType() == Integer.class ? "INT"
                        : field.getType() == Boolean.class ? "INT DEFAULT 0"
                        : field.getType() == LocalDateTime.class ? "TIMESTAMP" : "VARCHAR(1000000)";
                columns.add("`" + name + "` " + (name.equals("id") ? "BIGINT AUTO_INCREMENT PRIMARY KEY" : sqlType));
            }
        }
        jdbc.execute("CREATE TABLE " + row.getAnnotation(TableName.class).value() + "(" + String.join(",", columns) + ")");
    }
}
