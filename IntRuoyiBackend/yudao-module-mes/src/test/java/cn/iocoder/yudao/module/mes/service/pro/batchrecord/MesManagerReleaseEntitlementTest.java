package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class MesManagerReleaseEntitlementTest {
    @Test
    void grantsAllFrozenCandidatesAndRevokesOnlyThisTask() {
        var service = new MesProEdhrWorkTaskServiceImpl();
        var permissions = mock(PermissionApi.class);
        var audit = mock(MesWorkTaskAuxiliaryAudit.class);
        ReflectionTestUtils.setField(service, "permissionApi", permissions);
        ReflectionTestUtils.setField(service, "auxiliaryAudit", audit);
        var ids = LongStream.rangeClosed(10000, 10120).boxed().toList();
        String snapshot = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        assertTrue(snapshot.length() > 500);
        var task = new MesProEdhrWorkTaskDO().setId(201L).setTaskType("RELEASE_APPROVE")
                .setResponsibilitySourceKey(MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE)
                .setCandidateSourceType("ROLE_GROUP").setCandidateUserSnapshot(snapshot);
        String policy = "MES_EDHR_RELEASE_APPROVER_MINIMAL";
        doAnswer(inv -> {
            inv.getArgument(3, Runnable.class).run();
            return null;
        }).when(audit).entitlements(same(task), eq(policy), anySet(), any(Runnable.class));
        TenantContextHolder.setTenantId(1L);
        try {
            service.syncRuntimeTaskEntitlement(task);
            service.revokeRuntimeTaskEntitlement(task);
            verify(permissions).syncEntitlementClaims(argThat(req -> req.getTenantId().equals(1L)
                    && "EDHR_WORK_TASK_ASSIGNEE".equals(req.getSourceType())
                    && "WORK_TASK|201".equals(req.getSourceKey()) && policy.equals(req.getPolicyCode())
                    && DigestUtil.sha256Hex(snapshot).equals(req.getSourceDigest())
                    && java.util.Set.copyOf(ids).equals(req.getResolvedUserIds())));
            verify(permissions).revokeEntitlementSource(argThat(req -> req.getTenantId().equals(1L)
                    && "EDHR_WORK_TASK_ASSIGNEE".equals(req.getSourceType())
                    && "WORK_TASK|201".equals(req.getSourceKey()) && policy.equals(req.getPolicyCode())));
        } finally {
            TenantContextHolder.clear();
        }
    }
}
