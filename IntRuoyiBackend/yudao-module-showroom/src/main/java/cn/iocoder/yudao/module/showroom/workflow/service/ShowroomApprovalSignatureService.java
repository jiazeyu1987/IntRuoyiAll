package cn.iocoder.yudao.module.showroom.workflow.service;

import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomChangeRequestSignatureMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class ShowroomApprovalSignatureService {

    public static final String APPROVAL_STAGE_SUPERVISOR = "SUPERVISOR";
    public static final String APPROVAL_STAGE_PUBLICITY = "PUBLICITY";
    public static final String ACTION_APPROVE = "APPROVE";
    public static final String ACTION_REJECT = "REJECT";

    private final DccElectronicSignatureAuthorizationService authorizationService;
    private final ElectronicSignatureService signatures;
    @Resource private GxpAuditService audit;
    @Resource private ShowroomChangeRequestSignatureMapper signatureRecords;

    public ShowroomApprovalSignatureService(DccElectronicSignatureAuthorizationService authorizationService,
                                             ElectronicSignatureService signatures) {
        this.authorizationService = authorizationService;
        this.signatures = signatures;
    }

    /** Returns true only after the unified service accepts an already committed decision as the same request. */
    @Transactional(rollbackFor = Exception.class)
    public boolean recordSignedDecision(Long changeRequestId, String approvalStage, String actionType,
                                     Long actorId, String password, String comment) {
        requireNonNull(changeRequestId, "SHOWROOM_APPROVAL_SIGNATURE_MISSING: change request id is required");
        requireText(approvalStage, "SHOWROOM_APPROVAL_SIGNATURE_MISSING: approval stage is required");
        requireText(actionType, "SHOWROOM_APPROVAL_SIGNATURE_MISSING: action type is required");
        requireNonNull(actorId, "SHOWROOM_APPROVAL_SIGNATURE_MISSING: actor is required");
        requireText(password, "SHOWROOM_APPROVAL_SIGNATURE_PASSWORD_REQUIRED: password is required");
        // Serialize the receipt lookup and signing with the surrounding workflow transaction.
        audit.acquireLedgerLock();
        if (!authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw new IllegalStateException(
                    "SHOWROOM_APPROVAL_SIGNATURE_NOT_AUTHORIZED: current user is not authorized for electronic signature");
        }
        if (!actorId.equals(SecurityFrameworkUtils.getLoginUserId())) {
            throw new IllegalStateException("SHOWROOM_APPROVAL_SIGNATURE_ACTOR_MISMATCH");
        }
        String key = "SHOWROOM|" + changeRequestId + "|" + approvalStage + "|" + actorId;
        Long existingId = signatureRecords.selectDecisionForUpdate(TenantContextHolder.getRequiredTenantId(), key);
        var signed = signatures.sign(new ElectronicSignatureCommand(ShowroomSignatureSubjectAdapter.MODULE,
                actionType, ShowroomSignatureSubjectAdapter.TYPE, changeRequestId.toString(), approvalStage,
                password, comment == null ? "" : comment.trim(), key, null, null));
        if (signed == null || signed.signatureId() == null || !"VALID".equals(signed.verificationStatus())) {
            throw new IllegalStateException("SHOWROOM_APPROVAL_SIGNATURE_PERSIST_FAILED");
        }
        if (existingId != null && !existingId.equals(signed.signatureId())) {
            throw new IllegalStateException("SHOWROOM_APPROVAL_SIGNATURE_RECEIPT_MISMATCH");
        }
        // The unified service checks action, opinion and actual completion time before reuse.
        return existingId != null;
    }

    private static void requireNonNull(Object value, String message) {
        if (value == null) {
            throw new IllegalStateException(message);
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(message);
        }
        return value;
    }
}
