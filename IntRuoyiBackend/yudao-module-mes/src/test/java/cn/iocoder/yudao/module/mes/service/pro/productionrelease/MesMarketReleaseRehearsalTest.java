package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrRecordChangeEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesMarketReleaseAccess;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleasePageItem;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCandidates;
import cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureTransactionExecutor;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationOutcome;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService.Stage.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesMarketReleaseRehearsalTest {
    @Mock ConfigApi config;
    @Mock TenantService tenants;
    @Mock MesProEdhrBatchExecutionMapper batches;
    @Mock MesProEdhrRecordChangeEventMapper changes;
    @Mock MesMarketReleaseAccess marketAccess;
    @Mock MesProEdhrNonconformanceReviewService reviews;
    private final LoginUser login = new LoginUser();
    private final MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
            .setId(90L).setTenantId(37L).setWorkOrderId(51L).setStatus(10)
            .setWorkOrderCode("881MO008486").setBatchCode("20191211");
    @Mock MesProcessPoolActiveOrderReleaseApplicationMapper applications;
    @Mock MesPqcProductionReleaseService pqc;
    @Mock MesProductionReleaseRequiredCandidateResolver candidates;
    @Mock MesReleaseOrderExceptionReader exceptions;
    @Mock SystemSignatureAuthenticationService authentication;
    @Mock ApprovalAuthorityApi authority;
    @Mock GxpAuditService audit;
    @Mock AdminUserApi users;
    @Mock DccElectronicSignatureAuthorizationService authorization;
    @Mock ElectronicSignatureRecordMapper signatures;
    @Mock ElectronicSignatureTransactionExecutor writer;
    @Mock ElectronicSignatureVerifiedFactService verifier;
    @Mock PlatformTransactionManager transactions;
    @InjectMocks MesReleaseRehearsalService service;
    private final MesProcessPoolActiveOrderReleaseApplicationDO app = new MesProcessPoolActiveOrderReleaseApplicationDO()
            .setId(90L).setBatchExecutionId(90L).setWorkOrderId(51L).setActiveOrderId(33L).setVersion(1)
            .setWorkOrderCode("881MO008486").setBatchCode("20191211").setPqcReleaseWorkTaskId(854L)
            .setApplicationStatus("PQC_RELEASE_PENDING");

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(37L);
        app.setTenantId(37L);
        login.setId(8L);
        login.setTenantId(37L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null, List.of()));
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void scopeIsBoundToApplicationTenantOrderBatchAndPendingState() {
        assertTrue(MesReleaseRehearsalService.eligible(app));
        assertFalse(MesReleaseRehearsalService.eligible(app.setBatchCode("other")));
        assertFalse(MesReleaseRehearsalService.eligible(app.setBatchCode("20191211").setId(91L)));
        assertFalse(MesReleaseRehearsalService.eligible(app.setId(90L).setApplicationStatus("RELEASED")));
        TenantContextHolder.setTenantId(38L);
        assertFalse(MesReleaseRehearsalService.eligible(app.setApplicationStatus("PQC_RELEASE_PENDING")));
    }

    private void tenant(String name) {
        var tenant = new TenantDO(); tenant.setName(name);
        when(tenants.getTenant(37L)).thenReturn(tenant);
    }

    @Test void identityAndTenantAreRequired() {
        assertThrows(ServiceException.class, () -> service.enabled(7L));
        login.setVisitTenantId(38L);
        assertThrows(ServiceException.class, () -> service.enabled(8L));
        login.setVisitTenantId(null);
        tenant("其他");
        assertFalse(service.enabled(8L));
        verifyNoInteractions(config, writer);
    }

    @Test void strictByDefaultAndMissingOrMalformedIsAnError() {
        tenant("测试A");
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED))
                .thenReturn("true", null, "False", "false");
        assertThrows(ServiceException.class, () -> service.sign(8L, PQC, 90L, 1, 854L, 90L, "unused", "已核对"));
        assertThrows(ServiceException.class, () -> service.enabled(8L));
        assertThrows(ServiceException.class, () -> service.enabled(8L));
        assertTrue(service.enabled(8L));
        verifyNoInteractions(authentication, writer);
    }

    @Test void strictListDoesNotRequireTestModeOrLoadApplications() {
        tenant("测试A");
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED)).thenReturn("true");
        assertTrue(service.list(8L, PQC).isEmpty());
        assertTrue(service.list(8L, MARKET).isEmpty());
        verifyNoInteractions(candidates, applications, writer);
    }

    private void openSetting() {
        tenant("测试A");
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED)).thenReturn("false");
        when(candidates.resolveRequiredCandidates(eq(37L), anyString())).thenAnswer(call ->
                new MesProductionReleaseRoleCandidates(1L, call.getArgument(1), List.of(8L), "role"));
    }

    private void prepare() {
        openSetting();
        var signer = new AuthenticatedSigner(37L, "SYSTEM_USER", 8L, 8L, UUID.randomUUID().toString(), 1L, "test");
        when(authentication.authenticate(any())).thenReturn(new SignatureAuthenticationOutcome(signer, null));
        when(transactions.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        when(applications.selectByIdForUpdate(90L)).thenReturn(app);
    }

    @Test void switchRecheckedInsideTransaction() {
        prepare();
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED)).thenReturn("false", "true");
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, 854L, 90L, "unused", "已核对"));
        verify(transactions).rollback(any()); verifyNoInteractions(writer);
    }

    @Test void marketListRequiresProductionAndWritableAccess() {
        openSetting();
        when(applications.selectList(any())).thenReturn(List.of(app));
        when(marketAccess.get(90L, 8L)).thenReturn(
                new MesMarketReleaseAccess.Access(true, false, true, true, 1L, 8L, 9L, "other"),
                new MesMarketReleaseAccess.Access(true, true, false, false, null, null, null, null));
        assertTrue(service.list(8L, MARKET).isEmpty());
        when(batches.selectByTenantIdAndId(37L, 90L)).thenReturn(batch);
        when(signatures.selectOne(any())).thenReturn(null, null, signed(101L, "PQC", null), null);
        assertTrue(service.list(8L, MARKET).isEmpty());
        var row = service.list(8L, MARKET).get(0);
        assertEquals("854", row.pqcReleaseWorkTaskId());
        assertEquals("90", row.batchExecutionId());
        assertEquals("101", row.productionSignatureId());
        verify(verifier).requireVerifiedFact(101L);
        verifyNoInteractions(writer);
    }

    @Test void changedTaskFrozenBatchAndPendingVoidRejectBeforeSigning() {
        prepare();
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, 999L, 90L, "unused", null));
        when(batches.selectByTenantIdAndIdForUpdate(37L, 90L)).thenReturn(batch.setStatus(15));
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, 854L, 90L, "unused", null));
        batch.setStatus(10);
        when(reviews.isBatchFrozen(90L)).thenReturn(true, false);
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, 854L, 90L, "unused", null));
        when(changes.exists(any())).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, 854L, 90L, "unused", null));
        verifyNoInteractions(writer, signatures);
    }

    @Test void marketRequiresProductionSignatureForSameRound() {
        prepare();
        when(batches.selectByTenantIdAndIdForUpdate(37L, 90L)).thenReturn(batch);
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, 854L, 90L, "unused", "已核对"));
        verifyNoInteractions(writer);
    }

    @Test void bothSignaturesAreRehearsalOnlyAndPreserveWarnings() {
        prepare();
        when(batches.selectByTenantIdAndIdForUpdate(37L, 90L)).thenReturn(batch);
        when(pqc.getPqcReleasePage(eq(8L), any())).thenReturn(new PageResult<>(List.of(new MesPqcProductionReleasePageItem()
                .setApplicationId(90L).setPqcReleaseWorkTaskId(854L).setBatchExecutionId(90L).setApprovalReady(true).setUnderReview(false).setVersion(1)), 1L));
        when(exceptions.read(90L, 33L, 51L)).thenReturn(List.of(new MesOrderException("PQC_INCOMPLETE", "检验未完成")));
        var user = new AdminUserRespDTO(); user.setNickname("演练人员"); when(users.getUser(8L)).thenReturn(user);
        var prod = signed(101L, "PQC", null);
        var market = signed(102L, "MARKET", 101L);
        when(signatures.selectOne(any())).thenReturn(null, null, prod, null, prod, null, prod, market, prod, market);
        when(writer.executeAuthenticated(any(), any())).thenReturn(receipt(101L), receipt(102L));
        assertEquals("101", service.sign(8L, PQC, 90L, 1, 854L, 90L, "unused", "已核对").productionSignatureId());
        assertEquals("102", service.sign(8L, MARKET, 90L, 1, 854L, 90L, "unused", "已核对").marketSignatureId());
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, 854L, 90L, "unused", "已核对"));
        var signed = ArgumentCaptor.forClass(AuthenticatedSignatureRequest.class);
        verify(writer, times(2)).executeAuthenticated(signed.capture(), any());
        for (var request : signed.getAllValues()) {
            assertEquals("MES_RELEASE_REHEARSAL", request.command().subjectType());
            String content = request.subject().canonicalContentJson();
            assertTrue(content.contains("PQC_INCOMPLETE"));
            assertTrue(content.contains("已核对"));
            assertTrue(content.contains(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED));
            assertTrue(content.contains("\"inspectionRequired\":false"));
            assertFalse(content.contains("unused"));
        }
        assertTrue(signed.getValue().subject().canonicalContentJson().contains("\"productionSignatureId\":\"101\""));
        verify(marketAccess, times(2)).requireWritable(90L);
        verify(pqc, never()).approve(any(), any());
        verify(applications, times(3)).selectByIdForUpdate(90L); verifyNoMoreInteractions(applications);
        assertEquals("PQC_RELEASE_PENDING", app.getApplicationStatus());
    }

    private ElectronicSignatureRecordDO signed(long id, String stage, Long previous) {
        var content = """
                {"stage":"%s","rehearsalOnly":true,"application":{"applicationId":90,"version":1,
                "workOrderCode":"881MO008486","batchCode":"20191211","batchExecutionId":"90",
                "pqcReleaseWorkTaskId":"854","productionSignatureId":"%s"}}
                """.formatted(stage, previous);
        return ElectronicSignatureRecordDO.builder().id(id).actorId(8L).canonicalContentJson(content)
                .signedAt(java.time.LocalDateTime.of(2026,12,21,10,0).plusMinutes(id)).build();
    }

    @Test void onlyVerifiedLinkedSignaturesAppearInHistoryIndependentOfCurrentSwitch() {
        tenant("测试A");
        when(applications.selectList(any())).thenReturn(List.of(app));
        var prod = signed(101L, "PQC", null);
        var market = signed(102L, "MARKET", 101L);
        when(signatures.selectOne(any())).thenReturn(null, market, prod, signed(103L, "MARKET", 99L), prod);
        assertTrue(service.completedFlows().isEmpty());
        var flow = service.completedFlows().get(90L);
        assertEquals(prod.getSignedAt(), flow.productionAt());
        assertEquals(market.getSignedAt(), flow.marketAt());
        assertThrows(IllegalStateException.class, service::completedFlows);
        verifyNoInteractions(config, writer, pqc);
        assertNull(app.getReleaseTransactionId());
    }

    @Test void historyRejectsAnotherTaskAndExcludesOtherTenants() {
        tenant("其他");
        assertTrue(service.completedFlows().isEmpty());
        assertNoCompletedTasks();
        verifyNoInteractions(applications, signatures);
        tenant("测试A");
        when(applications.selectList(any())).thenReturn(List.of(app.setPqcReleaseWorkTaskId(855L)));
        when(signatures.selectOne(any())).thenReturn(signed(102L, "MARKET", 101L));
        assertThrows(IllegalStateException.class, service::completedFlows);
        when(applications.selectLatestByActiveOrderIds(List.of(33L))).thenReturn(List.of(app));
        assertThrows(IllegalStateException.class, service::completedPqcTaskIds);
    }

    private void assertNoCompletedTasks() {
        assertTrue(service.completedActiveOrderIds().isEmpty());
        assertTrue(service.completedPqcTaskIds().isEmpty());
        assertTrue(service.completedBatchExecutionIds().isEmpty());
        assertTrue(service.completedApplicationIds().isEmpty());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "84,848,881MO105765,20261218,false", "86,850,881MO083624,K202508070,false",
        "87,851,881MO023031,K20211028（新证）,false", "88,852,881MO104677,K202611041,false",
        "89,853,881MO105394,2611076,true", "90,854,881MO008486,20191211,true"
    })
    void pendingOrPreviouslySignedApplicationFinishesOnlyInSignatureHistory(
            Long id, Long taskId, String code, String lot, boolean previouslySigned) {
        openSetting();
        app.setId(id).setBatchExecutionId(id).setPqcReleaseWorkTaskId(taskId).setVersion(2)
                .setWorkOrderCode(code).setBatchCode(lot);
        batch.setId(id).setWorkOrderCode(code).setBatchCode(lot).setStatus(0);
        when(applications.selectByIdForUpdate(id)).thenReturn(app);
        when(applications.selectList(any())).thenReturn(List.of(app));
        when(batches.selectByTenantIdAndId(37L, id)).thenReturn(batch);
        when(batches.selectByTenantIdAndIdForUpdate(37L, id)).thenReturn(batch);
        when(marketAccess.get(id, 8L)).thenReturn(new MesMarketReleaseAccess.Access(
                true, true, false, false, null, null, null, null));
        when(pqc.getPqcReleasePage(eq(8L), any())).thenReturn(new PageResult<>(List.of(
                new MesPqcProductionReleasePageItem().setApplicationId(id).setPqcReleaseWorkTaskId(taskId)
                        .setBatchExecutionId(id).setVersion(2).setUnderReview(false).setApprovalReady(true)), 1L));
        when(exceptions.read(id, 33L, 51L)).thenReturn(List.of(new MesOrderException("PQC_INCOMPLETE", "未完成")));
        when(transactions.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        var signer = new AuthenticatedSigner(37L, "SYSTEM_USER", 8L, 8L, UUID.randomUUID().toString(), 1L, "unit");
        when(authentication.authenticate(any())).thenReturn(new SignatureAuthenticationOutcome(signer, null));
        var user = new AdminUserRespDTO(); user.setNickname("签署人"); when(users.getUser(8L)).thenReturn(user);
        var records = new java.util.HashMap<String, ElectronicSignatureRecordDO>();
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), "signature-flow"),
                ElectronicSignatureRecordDO.class);
        var now = java.time.LocalDateTime.of(2026,12,21,10,0);
        if (previouslySigned) {
            var previous = new MesReleaseRehearsalService.Item(id, taskId.toString(), id.toString(), code, lot, 2,
                    List.of(), null, null);
            records.put(PQC.action(), ElectronicSignatureRecordDO.builder().id(101L).actorId(8L).signedAt(now)
                    .canonicalContentJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                            java.util.Map.of("rehearsalOnly", true, "stage", "PQC", "application", previous))).build());
        }
        when(signatures.selectOne(any())).thenAnswer(call -> {
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ElectronicSignatureRecordDO> query =
                    call.getArgument(0);
            query.getSqlSegment();
            var params = query.getParamNameValuePairs().values();
            assertTrue(params.contains("MES_RELEASE_REHEARSAL"));
            String action = params.contains(PQC.action()) ? PQC.action() : MARKET.action();
            assertTrue(params.contains(action + ":37:" + id + ":2"));
            return records.get(action);
        });
        when(writer.executeAuthenticated(any(), any())).thenAnswer(call -> {
            AuthenticatedSignatureRequest req = call.getArgument(0);
            Long signatureId = 101L + records.size();
            var record = ElectronicSignatureRecordDO.builder().id(signatureId).actorId(8L)
                    .signedAt(now.plusMinutes(records.size())).canonicalContentJson(req.subject().canonicalContentJson()).build();
            assertNull(records.putIfAbsent(req.command().actionCode(), record));
            return receipt(signatureId);
        });
        assertEquals(previouslySigned, service.list(8L, PQC).get(0).productionSignatureId() != null);
        if (!previouslySigned) {
            assertTrue(service.list(8L, MARKET).isEmpty());
            service.sign(8L, PQC, id, 2, taskId, id, "unit-only", "核对");
        }
        assertTrue(service.completedFlows().isEmpty());
        when(applications.selectLatestByActiveOrderIds(List.of(33L))).thenReturn(List.of(app));
        assertNoCompletedTasks();
        assertEquals("101", service.list(8L, MARKET).get(0).productionSignatureId());
        service.sign(8L, MARKET, id, 2, taskId, id, "unit-only", "核对");
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED)).thenReturn("true");
        assertFalse(service.enabled(8L));
        assertEquals(code, service.completedFlows().get(id).workOrderCode());
        assertEquals(Set.of(33L), service.completedActiveOrderIds());
        assertEquals(Set.of(taskId), service.completedPqcTaskIds());
        assertEquals(Set.of(id), service.completedBatchExecutionIds());
        assertEquals(Set.of(id), service.completedApplicationIds());
        var newRound = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(91L).setActiveOrderId(33L);
        when(applications.selectLatestByActiveOrderIds(List.of(33L))).thenReturn(List.of(newRound, app));
        assertNoCompletedTasks();
        assertEquals(code, service.completedFlows().get(id).workOrderCode());
        assertEquals("PQC_RELEASE_PENDING", app.getApplicationStatus());
        assertNull(app.getReleaseTransactionId());
        verify(writer, times(previouslySigned ? 1 : 2)).executeAuthenticated(any(), any());
        verify(pqc, never()).approve(any(), any());
    }

    private ElectronicSignatureResult receipt(Long id) {
        return new ElectronicSignatureResult(id, "VALID", null, null, "1", null, null, null, null);
    }
}
