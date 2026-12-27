package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageService;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageSnapshot;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesDeviationAdministratorRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationCreateRequestMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationSequenceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationHandlingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationHandlingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureServiceImpl;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureQueryServiceImpl;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.SignatureCreationVerification;
import cn.iocoder.yudao.module.system.service.gxpaudit.SignatureCreationVerificationService;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

/** Real handling service, signature kernel, task receipt, mappers and transaction.
 * The locked investigation, identity, image and audit services are fixture boundaries. */
class MesDeviationNodeSignatureTransactionTest {
    private static final String HASH = "b".repeat(64);
    private final DccElectronicSignatureImageService images = mock(DccElectronicSignatureImageService.class);
    private final MesSystemSignatureAuthenticator authentication = mock(MesSystemSignatureAuthenticator.class);
    private final SecurityFrameworkService permissions = mock(SecurityFrameworkService.class);
    private java.sql.Connection databaseLifetime;
    private JdbcTemplate db;
    private ElectronicSignatureRecordMapper records;
    private MesProEdhrWorkTaskMapper tasks;
    private MesProEdhrDeviationHandlingService handling;
    private MesProBatchRecordExecutionSignatureService writer;
    private SqlSessionTemplate session;
    private DataSourceTransactionManager transactions;

    private void createTestTable(Path schema, String name) throws Exception {
        String sql = Files.readString(schema);
        int start = sql.indexOf("CREATE TABLE IF NOT EXISTS \"" + name + "\"");
        assertTrue(start >= 0, name);
        db.execute(sql.substring(start, sql.indexOf(");", start) + 1));
    }

    @BeforeEach
    void setUp() throws Exception {
        TenantContextHolder.setTenantId(1L);
        var ds = new DriverManagerDataSource("jdbc:h2:mem:deviation_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_UPPER=false", "sa", "");
        // The private in-memory database lives until the last connection closes.
        databaseLifetime = ds.getConnection();
        db = new JdbcTemplate(ds);
        createTestTable(Path.of("../yudao-module-signature/src/test/resources/sql/create_tables.sql"),
                "system_electronic_signature");
        createTestTable(Path.of("src/test/resources/sql/create_tables.sql"), "mes_pro_edhr_work_task");
        var config = new MybatisConfiguration();
        config.setMapUnderscoreToCamelCase(true);
        var global = new GlobalConfig().setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO))
                .setMetaObjectHandler(new DefaultDBFieldHandler());
        GlobalConfigUtils.setGlobalConfig(config, global);
        config.addMapper(ElectronicSignatureRecordMapper.class);
        config.addMapper(MesProEdhrWorkTaskMapper.class);
        config.addMapper(MesProEdhrDeviationMapper.class);
        config.addMapper(MesProEdhrDeviationCreateRequestMapper.class);
        config.addMapper(MesProEdhrDeviationSequenceMapper.class);
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setConfiguration(config);
        factory.setGlobalConfig(global);
        transactions = new DataSourceTransactionManager(ds);
        session = new SqlSessionTemplate(Objects.requireNonNull(factory.getObject()));
        records = session.getMapper(ElectronicSignatureRecordMapper.class);
        tasks = session.getMapper(MesProEdhrWorkTaskMapper.class);

        var users = mock(AdminUserApi.class);
        var person = new AdminUserRespDTO();
        person.setId(99L);
        person.setTenantId(1L);
        person.setStatus(0);
        person.setNickname("测试审核人");
        when(users.getUser(99L)).thenReturn(person);
        var permissionApi = mock(PermissionApi.class);
        when(permissionApi.hasAnyPermissions(eq(99L), any(String[].class))).thenReturn(true);
        var taskService = new MesProEdhrDeviationReviewTaskService();
        setField(taskService, "taskMapper", tasks);
        setField(taskService, "adminUserApi", users);
        setField(taskService, "permissionApi", permissionApi);

        var deviations = mock(MesProEdhrDeviationMapper.class);
        var investigations = mock(MesProEdhrDeviationHandlingMapper.class);
        when(deviations.selectByTenantAndIdForUpdate(1L, 901L)).thenReturn(new MesProEdhrDeviationDO()
                .setId(901L).setTenantId(1L).setDeviationCode("PC-TEST-0901").setLevel("CRITICAL").setStatus("OPEN"));
        when(investigations.selectByTenantAndDeviationIdForUpdate(1L, 901L)).thenReturn(
                new MesProEdhrDeviationHandlingDO().setId(701L).setTenantId(1L).setDeviationId(901L)
                        .setContentVersion(2).setContentHash(HASH).setInvestigationSubmitted(true)
                        .setCorrectiveStatus("VERIFIED").setRootCauseAnalysis("根因").setImpactScope("范围")
                        .setRiskAssessment("风险").setProductDisposition("处置")
                        .setHandlingConclusion(MesProEdhrDeviationHandlingServiceImpl.HANDLING_CONCLUSION_CLOSED_LOOP)
                        .setVerificationResult(MesProEdhrDeviationHandlingServiceImpl.VERIFICATION_RESULT_PASS)
                        .setVerificationContent("验证完成")
                        .setReviewerAssignmentsJson(JSON.toJSONString(Map.of("PREPARER", 99L, "VERIFIER", 99L,
                                "DEPARTMENT_OWNER", 99L, "QA", 99L, "QUALITY_OWNER", 99L, "MANAGEMENT_REP", 99L))));
        var audit = mock(GxpAuditService.class);
        writer = signatureWriter(users, audit);
        var target = new MesProEdhrDeviationHandlingServiceImpl(deviations, investigations, records,
                writer, mock(MesProEdhrOperationAuditService.class));
        setField(target, "securityFrameworkService", permissions);
        setField(target, "gxpAuditService", audit);
        setField(target, "reviewTaskService", taskService);
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(transactions,
                new AnnotationTransactionAttributeSource()));
        handling = (MesProEdhrDeviationHandlingService) proxy.getProxy();
    }

    private MesProBatchRecordExecutionSignatureService signatureWriter(AdminUserApi users, GxpAuditService audit) {
        var signer = new AuthenticatedSigner(1L, "SYSTEM_USER", 99L, 99L,
                "46bcfeb1-bd42-4536-973f-51a73ce8ed80", 1L, "test-request");
        when(authentication.authenticate(eq(99L), eq("test-input"), anyString())).thenReturn(signer);
        var provider = mock(SignatureAuthenticationApi.class);
        when(provider.identityDomain()).thenReturn("SYSTEM_USER");
        when(provider.credentialType(99L)).thenReturn("PIN");
        when(provider.lockAndRevalidate(any(), any())).thenReturn(signer);
        when(images.requireActiveSnapshotLocked(99L)).thenReturn(DccElectronicSignatureImageSnapshot.builder()
                .imageId(71L).versionNo(3).fileId(91L).fileUrl("/file/91").sha256("a".repeat(64))
                .contentType("image/png").fileSize(512L).imageStatus("ACTIVE").verifiedStatus("VALID").build());
        var creation = mock(SignatureCreationVerificationService.class);
        when(creation.verifySignatureCreation(any())).thenReturn(
                new SignatureCreationVerification("CONSISTENT", List.of(), 7502L));
        var adapter = new MesBatchRecordSignatureSubjectAdapter();
        var clock = Clock.fixed(Instant.parse("2026-12-24T01:35:00Z"), ZoneOffset.UTC);
        var kernel = new ElectronicSignatureServiceImpl(clock);
        setField(kernel, "signatureRecordMapper", records);
        setField(kernel, "subjectAdapters", List.of(adapter));
        setField(kernel, "authenticationProviders", List.of(provider));
        setField(kernel, "gxpAuditService", audit);
        var writer = new MesProBatchRecordExecutionSignatureService();
        setField(writer, "authentication", authentication);
        setField(writer, "clock", clock);
        setField(writer, "adminUserApi", users);
        setField(writer, "systemSigners", mock(SystemSignatureAuthenticationService.class));
        setField(writer, "signatureImages", images);
        setField(writer, "authorizationService", mock(DccElectronicSignatureAuthorizationService.class));
        setField(writer, "electronicSignatureService", kernel);
        setField(writer, "signatureVerifier", new ElectronicSignatureVerifiedFactService(records, creation));
        setField(writer, "subjectAdapter", adapter);
        setField(writer, "gxpAuditService", audit);
        return writer;
    }

    @AfterEach
    void tearDown() throws java.sql.SQLException {
        RequestContextHolder.resetRequestAttributes();
        TenantContextHolder.clear();
        if (databaseLifetime != null) databaseLifetime.close();
    }

    @Test
    void administratorInitiationVerifiesOriginalReceiptAndRollsBackWithDispatch() throws Exception {
        exerciseInitiation(true);
    }

    @Test
    void leaderInitiationVerifiesOriginalReceiptAndRollsBackWithDispatch() throws Exception {
        exerciseInitiation(false);
    }

    private void exerciseInitiation(boolean byWorkOrder) throws Exception {
        for (String table : List.of("mes_pro_edhr_deviation", "mes_pro_edhr_deviation_sequence",
                "mes_pro_edhr_deviation_create_request")) {
            createTestTable(Path.of("src/test/resources/sql/create_tables.sql"), table);
        }
        var deviations = session.getMapper(MesProEdhrDeviationMapper.class);
        var audit = mock(GxpAuditService.class);
        when(audit.append(any())).thenReturn(new GxpAuditAppendResult(99003L, 1L, "audit-hash", false));
        var service = new MesProEdhrDeviationServiceImpl(deviations,
                session.getMapper(MesProEdhrDeviationCreateRequestMapper.class),
                mock(MesProEdhrBatchExecutionMapper.class), mock(MesProEdhrReleaseTransactionMapper.class),
                new MesProEdhrDeviationNumberGenerator(session.getMapper(MesProEdhrDeviationSequenceMapper.class)),
                writer, audit);
        var order = new MesProcessPoolActiveOrderDO().setId(901L).setWorkOrderId(301L)
                .setLeaderUserId(byWorkOrder ? 55L : 99L).setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE");
        order.setTenantId(1L);
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        when(orders.selectById(901L)).thenReturn(order);
        when(orders.selectByIdForUpdate(901L)).thenReturn(order);
        when(orders.selectDeviationSourcesForUpdate(1L, 301L)).thenReturn(List.of(order));
        var workOrders = mock(MesProWorkOrderMapper.class);
        var work = new MesProWorkOrderDO().setId(301L).setCode("WO-301").setBatchCode("LOT-301");
        work.setTenantId(1L);
        when(workOrders.selectById(301L)).thenReturn(work);
        var people = mock(MesDeviationAdministratorService.class);
        Long receiver = byWorkOrder ? 99L : 88L;
        when(people.requireReceiver(receiver)).thenReturn(
                new MesDeviationAdministratorRespVO().setId(receiver).setNickname("接收人"));
        var dispatch = mock(MesProEdhrWorkTaskService.class);
        setField(service, "workTaskService", dispatch);
        setField(service, "administratorService", people);
        setField(service, "activeOrderMapper", orders);
        setField(service, "workOrderMapper", workOrders);
        setField(service, "batchExecutionOriginMapper", mock(MesProEdhrBatchExecutionOriginMapper.class));
        var proxy = new ProxyFactory(service);
        proxy.addAdvice(new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
        var api = (MesProEdhrDeviationService) proxy.getProxy();
        var http = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(http));
        String header = "X-Signature-Business-Time";
        http.addHeader(header, "2026-12-23T19:30:00");
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("测试审核人");
            doAnswer(call -> {
                assertEquals(1L, records.selectCount(null));
                assertEquals(1L, deviations.selectCount(null));
                throw new IllegalStateException("派发失败");
            }).doReturn(null).when(dispatch).assignDeviationTask(any(MesProEdhrDeviationDO.class),
                    eq(MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_RECEIVE), eq(receiver), anyString());
            var failure = assertThrows(IllegalStateException.class, () -> initiate(api, byWorkOrder, "one"));
            assertEquals("派发失败", failure.getMessage());
            assertEquals(0L, records.selectCount(null));
            assertEquals(0L, deviations.selectCount(null));
            assertEquals(0L, db.queryForObject("SELECT COUNT(*) FROM mes_pro_edhr_deviation_create_request", Long.class));
            assertEquals(0L, db.queryForObject("SELECT COUNT(*) FROM mes_pro_edhr_deviation_sequence", Long.class));

            var created = initiate(api, byWorkOrder, "one");
            var saved = deviations.selectById(created.getId());
            assertEquals(receiver, saved.getReceiverId());
            assertEquals(901L, saved.getActiveOrderId());
            assertEquals(301L, saved.getWorkOrderId());
            assertNull(saved.getBatchExecutionId());
            var signed = records.selectById(saved.getInitiatorSignatureId());
            assertEquals("DEVIATION_INITIATION", signed.getActionCode());
            assertEquals(99L, signed.getActorId());
            assertEquals(LocalDateTime.of(2026, 12, 23, 19, 30), signed.getBusinessOccurredAt());
            assertEquals(LocalDateTime.of(2026, 12, 24, 9, 35), signed.getSignedAt());
            var replay = initiate(api, byWorkOrder, "one");
            assertEquals(created.getId(), replay.getId());
            assertEquals(signed.getId(), replay.getInitiatorSignatureId());
            http.removeHeader(header);
            assertThrows(ServiceException.class, () -> initiate(api, byWorkOrder, "one"));
            http.addHeader(header, "2026-12-23T19:30:01");
            assertThrows(ServiceException.class, () -> initiate(api, byWorkOrder, "one"));
            assertEquals(1L, records.selectCount(null));

            // A separate initiation with the same text has its own receipt. Do not accept a crossed link.
            http.removeHeader(header);
            var next = initiate(api, byWorkOrder, "two");
            assertNotEquals(created.getId(), next.getId());
            assertNotEquals(signed.getId(), next.getInitiatorSignatureId());
            assertNull(records.selectById(next.getInitiatorSignatureId()).getBusinessOccurredAt());
            assertEquals(next.getId(), initiate(api, byWorkOrder, "two").getId());
            http.addHeader(header, "2026-12-23T19:30:00");
            assertThrows(ServiceException.class, () -> initiate(api, byWorkOrder, "two"));
            db.update("UPDATE mes_pro_edhr_deviation SET initiator_signature_id=? WHERE id=?",
                    next.getInitiatorSignatureId(), created.getId());
            assertThrows(ServiceException.class, () -> initiate(api, byWorkOrder, "one"));
            db.update("UPDATE mes_pro_edhr_deviation SET initiator_signature_id=?, initiator_user_id=77 WHERE id=?",
                    signed.getId(), created.getId());
            assertThrows(ServiceException.class, () -> initiate(api, byWorkOrder, "one"));
            assertEquals(2L, records.selectCount(null));
            assertEquals(2L, deviations.selectCount(null));
            verify(dispatch, times(3)).assignDeviationTask(any(MesProEdhrDeviationDO.class), any(), eq(receiver), any());
        }
    }

    private MesProEdhrDeviationRespVO initiate(MesProEdhrDeviationService api, boolean byWorkOrder, String key) {
        var request = new MesProEdhrDeviationCreateReqVO()
                .setLevel("NORMAL").setReceiverId(88L).setCategoryCodes(List.of("PRODUCTION_PROCESS"))
                .setDiscoveryLocation("生产").setDescription("同一工单的独立偏差").setLevelBasis("普通偏差")
                .setIdempotencyKey(key).setSignaturePassword("test-input");
        return byWorkOrder ? api.createByWorkOrder(99L, request.setWorkOrderId(301L))
                : api.create(99L, request.setActiveOrderId(901L));
    }

    @Test
    void preparerSignsCurrentRevisionOnlyAndRollsBackWithTask() {
        exerciseNode("PREPARER", "SIGN", "handle", "PREPARE");
    }

    @Test
    void verifierSignsCurrentRevisionOnlyAndRollsBackWithTask() {
        exerciseNode("VERIFIER", "SIGN", "verify", "VERIFY");
    }

    @Test
    void departmentOwnerSignsCurrentRevisionOnlyAndRollsBackWithTask() {
        exerciseNode("DEPARTMENT_OWNER", "SIGN", "department-confirm", "DEPARTMENT");
    }

    @Test
    void qaSignsCurrentRevisionOnlyAndRollsBackWithTask() {
        exerciseNode("QA", "APPROVE", "qa-close", "QA");
    }

    @Test
    void qualityOwnerSignsCurrentRevisionOnlyAndRollsBackWithTask() {
        exerciseNode("QUALITY_OWNER", "APPROVE", "quality-approve", "QUALITY");
    }

    @Test
    void managementRepresentativeSignsCurrentRevisionOnlyAndRollsBackWithTask() {
        exerciseNode("MANAGEMENT_REP", "APPROVE", "critical-management-approve", "MANAGEMENT");
    }

    private void exerciseNode(
            String node, String taskType, String permission, String action) {
        db.update("""
                INSERT INTO mes_pro_edhr_work_task (id, tenant_id, task_code, task_type, status, action_url,
                    business_scope_type, business_scope_id, signature_cell_key, review_source_type, review_source_id,
                    assignee_user_id, responsibility_source_version, responsibility_source_digest)
                VALUES (501, 1, 'TASK-501', ?, 'TODO', '/test', 'EDHR_DEVIATION', 901, ?,
                    'EDHR_DEVIATION_HANDLING', 701, 99, '2', ?)
                """, "DEVIATION_" + taskType, node, HASH);
        var request = new MockHttpServletRequest();
        request.addHeader("X-Signature-Business-Time", "2026-12-23T19:30:00");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            assertThrows(ServiceException.class, () -> sign(node, 2, "确认"));
            when(permissions.hasPermission("mes:pro-edhr-deviation:" + permission)).thenReturn(true);
            assertThrows(ServiceException.class, () -> sign(node, 1, "确认"));
            assertThrows(ServiceException.class, () -> handling.sign(98L, 901L, node, "test-input", "确认", 2, HASH));
            verifyNoInteractions(authentication);
            // Change task status between the real signature insert and the conditional task update.
            doAnswer(invocation -> {
                assertEquals(1L, records.selectCount(null));
                db.update("UPDATE mes_pro_edhr_work_task SET status = 'CANCELED' WHERE id = 501");
                return null;
            }).doNothing().when(images).markReferencedLocked(99L, 71L);
            var error = assertThrows(IllegalStateException.class, () -> sign(node, 2, "确认"));
            assertTrue(error.getMessage().contains("任务状态已变更"));
            assertEquals(0L, records.selectCount(null));
            assertEquals("TODO", tasks.selectById(501L).getStatus());

            Long id = sign(node, 2, "确认");
            var row = records.selectById(id);
            assertEquals("DEVIATION_HANDLING_" + action, row.getActionCode());
            assertEquals("MES_BATCH_RECORD", row.getSubjectType());
            assertEquals(99L, row.getActorId());
            assertEquals("确认", row.getReason());
            assertEquals("确认", JSON.parseObject(row.getCanonicalContentJson()).getString("reason"));
            var query = new ElectronicSignatureQueryServiceImpl();
            setField(query, "signatureRecordMapper", records);
            var evidence = query.listBySubject(row.getModuleCode(), row.getSubjectType(), row.getSubjectId());
            assertEquals(1, evidence.size());
            assertEquals(id, evidence.get(0).id());
            assertEquals("确认", evidence.get(0).reason());
            assertEquals(LocalDateTime.of(2026, 12, 23, 19, 30), row.getBusinessOccurredAt());
            assertEquals(LocalDateTime.of(2026, 12, 24, 9, 35), row.getSignedAt());
            var task = tasks.selectById(501L);
            assertEquals("DONE", task.getStatus());
            var receipt = JSON.parseObject(task.getResponsibilityScopeJson());
            assertEquals(id, receipt.getLong("signatureId"));
            assertEquals(node, receipt.getString("node"));
            assertEquals("2", receipt.getString("contentVersion"));
            assertEquals(HASH, receipt.getString("contentHash"));
            assertEquals(id, sign(node, 2, "确认"));
            assertThrows(ServiceException.class, () -> sign(node, 2, "修改意见"));
            request.removeHeader("X-Signature-Business-Time");
            assertThrows(ServiceException.class, () -> sign(node, 2, "确认"));
            assertEquals(1L, records.selectCount(null));
            verify(authentication, times(2)).authenticate(eq(99L), eq("test-input"), anyString());
        }
    }

    private Long sign(String node, int revision, String comment) {
        return handling.sign(99L, 901L, node, "test-input", comment, revision, HASH);
    }
}
