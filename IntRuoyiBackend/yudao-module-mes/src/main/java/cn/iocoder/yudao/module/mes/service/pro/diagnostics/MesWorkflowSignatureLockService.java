package cn.iocoder.yudao.module.mes.service.pro.diagnostics;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Shared signing locks must precede event, order, review and task row locks. */
@Service
public class MesWorkflowSignatureLockService {
    private final GxpAuditService auditService;
    private final AdminUserApi users;
    private final ApprovalAuthorityApi authority;

    public MesWorkflowSignatureLockService(GxpAuditService auditService, AdminUserApi users,
                                           ApprovalAuthorityApi authority) {
        this.auditService = auditService;
        this.users = users;
        this.authority = authority;
    }

    /** Independent credential authentication, when used, must finish before acquiring these locks. */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void acquire(Long signerUserId) {
        if (signerUserId == null || signerUserId <= 0) {
            throw new IllegalArgumentException("SIGNATURE_IDENTITY_ID_REQUIRED");
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        auditService.acquireLedgerLock();
        MesWorkflowDiagnostics.stage("SIGNER_IDENTITY_LOCK");
        users.lockSignatureIdentity(signerUserId);
        // Signature-image capture uses identity -> authority. Acquire both before business rows,
        // including when the development audit ledger is disabled.
        MesWorkflowDiagnostics.stage("APPROVAL_AUTHORITY_LOCK");
        authority.lockTenantApprovalAuthority(tenantId);
    }
}
