package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFixedTestOrderModeGuard;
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
import java.util.UUID;

import static cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService.Stage.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesMarketReleaseRehearsalTest {
    @Mock ConfigApi config;
    @Mock TenantService tenants;
    @Mock MesFixedTestOrderModeGuard testMode;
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

    @BeforeEach void setup() { TenantContextHolder.setTenantId(37L); app.setTenantId(37L); }
    @AfterEach void clear() { TenantContextHolder.clear(); }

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
        when(testMode.isEnabledFor(8L)).thenReturn(true);
        when(tenants.getTenant(37L)).thenReturn(tenant);
    }

    @Test void testModeAndTenantAreIndependentGates() {
        assertFalse(service.enabled(8L));
        tenant("其他");
        assertFalse(service.enabled(8L));
        verifyNoInteractions(config, writer);
    }

    @Test void strictByDefaultAndMissingOrMalformedIsAnError() {
        tenant("测试A");
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED))
                .thenReturn("true", null, "False", "false");
        assertThrows(ServiceException.class, () -> service.sign(8L, PQC, 90L, 1, "unused"));
        assertThrows(ServiceException.class, () -> service.enabled(8L));
        assertThrows(ServiceException.class, () -> service.enabled(8L));
        assertTrue(service.enabled(8L));
        verifyNoInteractions(authentication, writer);
    }

    private void prepare() {
        tenant("测试A");
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED)).thenReturn("false");
        when(candidates.resolveRequiredCandidates(eq(37L), anyString())).thenAnswer(call ->
                new MesProductionReleaseRoleCandidates(1L, call.getArgument(1), List.of(8L), "role"));
        var signer = new AuthenticatedSigner(37L, "SYSTEM_USER", 8L, 8L, UUID.randomUUID().toString(), 1L, "test");
        when(authentication.authenticate(any())).thenReturn(new SignatureAuthenticationOutcome(signer, null));
        when(transactions.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        when(applications.selectByIdForUpdate(90L)).thenReturn(app);
    }

    @Test void switchRecheckedInsideTransaction() {
        prepare();
        when(config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED)).thenReturn("false", "true");
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, "unused"));
        verify(transactions).rollback(any()); verifyNoInteractions(writer);
    }

    @Test void marketRequiresProductionSignatureForSameRound() {
        prepare();
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, "unused"));
        verifyNoInteractions(writer);
    }

    @Test void bothSignaturesAreRehearsalOnlyAndPreserveWarnings() {
        prepare();
        when(pqc.getPqcReleasePage(eq(8L), any())).thenReturn(new PageResult<>(List.of(new MesPqcProductionReleasePageItem()
                .setApplicationId(90L).setApprovalReady(true).setUnderReview(false).setVersion(1)), 1L));
        when(exceptions.read(90L, 33L, 51L)).thenReturn(List.of(new MesOrderException("PQC_INCOMPLETE", "检验未完成")));
        var user = new AdminUserRespDTO(); user.setNickname("演练人员"); when(users.getUser(8L)).thenReturn(user);
        var prod = ElectronicSignatureRecordDO.builder().id(101L).build();
        var market = ElectronicSignatureRecordDO.builder().id(102L).build();
        when(signatures.selectOne(any())).thenReturn(null, null, prod, null, prod, null, prod, market, prod, market);
        when(writer.executeAuthenticated(any(), any())).thenReturn(receipt(101L), receipt(102L));
        assertEquals("101", service.sign(8L, PQC, 90L, 1, "unused").productionSignatureId());
        assertEquals("102", service.sign(8L, MARKET, 90L, 1, "unused").marketSignatureId());
        assertThrows(ServiceException.class, () -> service.sign(8L, MARKET, 90L, 1, "unused"));
        var signed = ArgumentCaptor.forClass(AuthenticatedSignatureRequest.class);
        verify(writer, times(2)).executeAuthenticated(signed.capture(), any());
        for (var request : signed.getAllValues()) {
            assertEquals("MES_RELEASE_REHEARSAL", request.command().subjectType());
            assertTrue(request.subject().canonicalContentJson().contains("PQC_INCOMPLETE"));
        }
        assertTrue(signed.getValue().subject().canonicalContentJson().contains("\"productionSignatureId\":\"101\""));
        verify(pqc, never()).approve(any(), any());
        verify(applications, times(3)).selectByIdForUpdate(90L); verifyNoMoreInteractions(applications);
        assertEquals("PQC_RELEASE_PENDING", app.getApplicationStatus());
    }

    private ElectronicSignatureResult receipt(Long id) {
        return new ElectronicSignatureResult(id, "VALID", null, null, "1", null, null, null, null);
    }
}
