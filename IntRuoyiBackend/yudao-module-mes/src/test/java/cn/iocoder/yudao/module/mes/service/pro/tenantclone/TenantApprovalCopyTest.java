package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalPolicyTransferService;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalProcessTransferService.NewTenant;
import cn.iocoder.yudao.module.bpm.controller.admin.businessapproval.vo.BusinessApprovalPolicyTransferVO;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner;
import cn.iocoder.yudao.module.infra.enums.config.PasswordMaxAgeConfig;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.BusinessCopyCatalog.Scope;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.BusinessTenantCopyService.Request;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantApprovalCopyTest {
    private final BusinessTenantProvisioner provisioner = mock(BusinessTenantProvisioner.class);
    private final BusinessApprovalPolicyTransferService approvals = mock(BusinessApprovalPolicyTransferService.class);
    private final BusinessApprovalPolicyTransferVO pack = new BusinessApprovalPolicyTransferVO();
    private final NewTenant target = new NewTenant(987L, Map.of());
    private final List<Scope> scopes = List.of(Scope.ACCOUNTS, Scope.APPROVAL_POLICIES);
    private BusinessTenantCopyService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        TenantContextHolder.setTenantId(1L);
        var db = mock(JdbcTemplate.class);
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String,String> operations = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(operations);
        var digest = new AtomicReference<String>();
        doAnswer(call -> { digest.set(call.getArgument(1)); return null; })
                .when(operations).set(anyString(), anyString(), any(Duration.class));
        when(operations.getAndDelete(anyString())).thenAnswer(call -> digest.getAndSet(null));
        var plan = new BusinessTenantProvisioner.Plan(7L, "来源", 3L, "副本", 22L, 1L, 1, "org");
        when(provisioner.inspect(eq(7L), eq("副本"), anyBoolean())).thenReturn(plan);
        when(provisioner.create(plan)).thenReturn(new BusinessTenantProvisioner.Destination(8L, Map.of()));
        when(db.queryForList(contains("FROM dcc_electronic_signature_authorization"), eq(7L)))
                .thenReturn(List.of(Map.of("user_id", 12L)));
        when(db.queryForList(contains("infra_tenant_config"), eq(String.class), eq(7L), eq(PasswordMaxAgeConfig.KEY)))
                .thenReturn(List.of("90"));
        when(db.queryForObject(startsWith("SELECT COUNT(*)"), eq(Integer.class), eq(8L), eq(7L))).thenReturn(1);
        when(db.queryForObject(contains("contact_user_id"), eq(Long.class), eq(8L))).thenReturn(987L);
        var process = new BusinessApprovalPolicyTransferVO.Process();
        process.setBpmnXml("original");
        pack.setProcesses(List.of(process));
        pack.setPolicies(List.of(new BusinessApprovalPolicyTransferVO.Item(), new BusinessApprovalPolicyTransferVO.Item()));
        when(approvals.exportForTenantCopy()).thenAnswer(call -> {
            assertEquals(7L, TenantContextHolder.getRequiredTenantId());
            return pack;
        });
        service = new BusinessTenantCopyService(provisioner, db, null, redis, null, null, null, approvals);
    }

    @AfterEach void resetContext() { TenantContextHolder.clear(); }

    private BusinessTenantCopyService.Result run(List<Scope> selected, String ticket) {
        return service.run(new Request(7L, "副本", selected, null, null, false, ticket), ticket != null);
    }

    @Test void previewAndConfirmationRespectSelectionAndTenantBoundaries() {
        var result = run(scopes, null);
        assertEquals(2, result.approvalPolicies());
        assertEquals(1, result.approvalProcesses());
        verify(provisioner, never()).create(any());
        verify(approvals, never()).importForNewTenant(any(), any());
        when(approvals.importForNewTenant(pack, target)).thenAnswer(call -> {
            assertEquals(8L, TenantContextHolder.getRequiredTenantId());
            return 2;
        });
        assertEquals(8L, run(scopes, result.previewId()).tenantId());
        verify(approvals).importForNewTenant(pack, target);
        assertEquals(1L, TenantContextHolder.getRequiredTenantId());
    }

    @Test void omittedScopeDoesNotReadOrWriteGeneralPolicies() {
        var accounts = List.of(Scope.ACCOUNTS);
        var result = run(accounts, null);
        assertEquals(0, result.approvalPolicies());
        assertEquals(8L, run(accounts, result.previewId()).tenantId());
        verifyNoInteractions(approvals);
    }

    @Test void changingProcessOrScopeInvalidatesPreviewBeforeTenantCreation() {
        var ticket = run(scopes, null).previewId();
        pack.getProcesses().get(0).setBpmnXml("changed");
        assertThrows(ErpOperationRejectedException.class, () -> run(scopes, ticket));
        var next = run(scopes, null).previewId();
        assertThrows(ErpOperationRejectedException.class, () -> run(List.of(Scope.ACCOUNTS), next));
        verify(provisioner, never()).create(any());
    }

    @Test void partialImportFailsAndRestoresPlatformContext() {
        var ticket = run(scopes, null).previewId();
        when(approvals.importForNewTenant(pack, target)).thenReturn(1);
        var error = assertThrows(ErpOperationRejectedException.class, () -> run(scopes, ticket));
        assertTrue(error.getMessage().contains("审批策略复制数量"));
        assertEquals(1L, TenantContextHolder.getRequiredTenantId());
    }
}
