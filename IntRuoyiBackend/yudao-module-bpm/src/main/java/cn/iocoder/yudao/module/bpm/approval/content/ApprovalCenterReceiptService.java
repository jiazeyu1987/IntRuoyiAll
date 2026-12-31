package cn.iocoder.yudao.module.bpm.approval.content;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.dal.dataobject.approval.BpmApprovalReviewReceiptDO;
import cn.iocoder.yudao.module.bpm.dal.mysql.approval.BpmApprovalReviewReceiptMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpCreationAuditVerificationService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class ApprovalCenterReceiptService {
    private final BpmApprovalReviewReceiptMapper mapper;
    private final ElectronicSignatureVerifiedFactService signatures;
    private final GxpCreationAuditVerificationService audits;
    private final GxpAuditService ledger;
    private final ApprovalReviewPrepareService prepares;
    public ApprovalCenterReceiptService(BpmApprovalReviewReceiptMapper mapper,
            ElectronicSignatureVerifiedFactService signatures, GxpCreationAuditVerificationService audits,
            GxpAuditService ledger, ApprovalReviewPrepareService prepares) {
        this.mapper = mapper;
        this.signatures = signatures;
        this.audits = audits;
        this.ledger = ledger;
        this.prepares = prepares;
    }
    public BpmApprovalReviewReceiptDO findVerified(Long actor, String key) {
        return verify(actor,mapper.selectExact(TenantContextHolder.getRequiredTenantId(),key));
    }
    public BpmApprovalReviewReceiptDO findVerifiedCurrent(Long actor,String key) {
        return verify(actor,mapper.selectExactCurrent(TenantContextHolder.getRequiredTenantId(),key));
    }
    public record Recovery(String idempotencyKey, String prepareId, ApprovalDecisionReceipt receipt, boolean retired) {}

    @Transactional(rollbackFor = Exception.class)
    public Recovery recoverMarketRelease(Long actor, String key, String moduleCode,
            String sourceTaskType, String sourceTaskId, String prepareId) {
        if (!"EDHR".equals(moduleCode) || !"EDHR_WORK_TASK".equals(sourceTaskType)
                || prepareId == null || key == null || !key.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("APPROVAL_REQUEST_IDENTITY_MISMATCH");
        }
        ledger.acquireLedgerLock();
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (mapper.lockEdhrPreview(tenant, actor, prepareId, sourceTaskId) == null) {
            throw new IllegalArgumentException("APPROVAL_PREPARE_NOT_FOUND");
        }
        var committed = findVerifiedCurrent(actor, key);
        if (committed != null) {
            requireIdentity(committed, moduleCode, sourceTaskType, sourceTaskId, prepareId);
            return new Recovery(key, prepareId, response(committed), false);
        }
        // Absence alone is insufficient: a request may still be authenticating outside the transaction.
        var preview = prepares.require(actor, prepareId, false);
        if (!moduleCode.equals(preview.getOwnerCode()) || !"EDHR_RELEASE".equals(preview.getSubjectType())
                || !sourceTaskType.equals(preview.getSourceTaskType()) || !Objects.equals(sourceTaskId, preview.getSourceTaskId())
                || !prepareId.equals(preview.getPrepareId())) {
            throw new IllegalArgumentException("APPROVAL_REQUEST_IDENTITY_MISMATCH");
        }
        String retired = mapper.retiredRequest(tenant, prepareId);
        if (retired == null) {
            if (mapper.retirePreview(tenant, prepareId, actor, sourceTaskId, key) != 1) {
                throw new IllegalStateException("APPROVAL_PREVIEW_RETIREMENT_FAILED");
            }
        } else if (!retired.equals(key)) {
            throw new IllegalArgumentException("APPROVAL_IDEMPOTENCY_CONFLICT");
        }
        return new Recovery(key, prepareId, null, true);
    }

    public ApprovalDecisionReceipt findDecisionReceipt(Long actor, String key, String moduleCode,
            String sourceTaskType, String sourceTaskId, String prepareId) {
        return ApprovalReviewDiagnostics.observe("RECEIPT_QUERY", actor, key, prepareId, sourceTaskId, diagnostic -> {
        diagnostic.stage("READ_RECEIPT");
        var stored = mapper.selectExactForActor(TenantContextHolder.getRequiredTenantId(), key, actor);
        diagnostic.stage("VERIFY_RECEIPT");
        var row = verify(actor, stored);
        // Absence is an unconfirmed result, never a failed decision or permission to repeat the write.
        if (row == null) { diagnostic.outcome("NOT_FOUND_UNCONFIRMED"); return null; }
        diagnostic.references(null, null, row.getCenterSignatureId(), row.getId());
        diagnostic.stage("RECEIPT_TASK_IDENTITY");
        requireIdentity(row, moduleCode, sourceTaskType, sourceTaskId, prepareId);
        diagnostic.outcome("VERIFIED_RECEIPT_FOUND");
        return response(row);
        });
    }
    private static void requireIdentity(BpmApprovalReviewReceiptDO row, String moduleCode,
            String sourceTaskType, String sourceTaskId, String prepareId) {
        var identity = ApprovalContentJson.parse(row.getIdentityJson());
        if (!Objects.equals(moduleCode, identity.path("ownerCode").asText())
                || !Objects.equals(sourceTaskType, identity.path("sourceTaskType").asText())
                || !Objects.equals(sourceTaskId, identity.path("sourceTaskId").asText())
                || (prepareId != null && !Objects.equals(prepareId, row.getPrepareId()))) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400, "签署回执与本次任务或预览不一致。");
        }
    }
    private BpmApprovalReviewReceiptDO verify(Long actor,BpmApprovalReviewReceiptDO row) {
        if (row == null) return null;
        if (!Objects.equals(row.getActorId(), actor) || !Objects.equals(row.getOperatorId(), actor) || !Objects.equals(row.getTenantId(),TenantContextHolder.getRequiredTenantId()) || !"AC_REVIEW_V1".equals(row.getRequestHashVersion()) || !Objects.equals(row.getReceiptRecordHash(), recordHash(row)) || !Objects.equals(row.getPreviewContentHash(),ApprovalContentJson.hash(row.getCanonicalBusinessContentJson()))) throw new IllegalStateException("APPROVAL_RECEIPT_INTEGRITY_FAILED");
        var signature = signatures.requireVerifiedFact(row.getCenterSignatureId());
        if ((!cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled() && !Objects.equals(signature.auditEventId(),row.getSignatureCreationAuditId())) || !Objects.equals(signature.actorId(),actor) || !Objects.equals(signature.evidenceHash(),row.getCenterEvidenceHash()) || !Objects.equals(signature.subjectVersion(),row.getSubjectVersion())) throw new IllegalStateException("APPROVAL_RECEIPT_SIGNATURE_MISMATCH");
        var content = ApprovalContentJson.parse(signature.canonicalContentJson());
        requireCenterSignatureBinding(row,signature,content);
        if (!Objects.equals(content.get("approvalContent"),ApprovalContentJson.parse(row.getCanonicalBusinessContentJson()))) throw new IllegalStateException("APPROVAL_RECEIPT_CONTENT_MISMATCH");
        if(!Objects.equals(content.path("action").asText(),row.getActionCode()) || !Objects.equals(content.path("reason").asText(),row.getReason())) throw new IllegalStateException("APPROVAL_RECEIPT_DECISION_MISMATCH");
        var links=ApprovalContentJson.parse(row.getDomainLinksJson());
        if (!cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled()) {
        var domain=audits.requireVerifiedEvent(row.getTenantId(),Long.valueOf(links.path("businessAuditEventId").textValue()));
        var domainEnvelope=ApprovalContentJson.parse(domain.canonicalEventJson());
        if(!Objects.equals(domain.eventHash(),links.path("businessAuditEventHash").textValue()) || !"mes.market-release.approve".equals(domainEnvelope.path("operationId").asText()) || !row.getCenterSignatureId().toString().equals(domainEnvelope.path("signatureRecordId").asText())) throw new IllegalStateException("APPROVAL_RECEIPT_DOMAIN_CREATION_MISMATCH");
        }
        var response=JsonUtils.parseObject(row.getResponseJson(), ApprovalDecisionReceipt.class);
        if(response==null || !row.getId().toString().equals(response.receiptId()) || !row.getCenterSignatureId().toString().equals(response.signatureId()) || !Objects.equals(row.getIdempotencyKey(),response.idempotencyKey()) || !Objects.equals(row.getPrepareId(),response.prepareId()) || !Objects.equals(row.getCenterEvidenceHash(),response.evidenceHash()) || !Objects.equals(row.getResultCode(),response.resultCode()) || !Objects.equals(row.getResultingStatus(),response.resultingStatus()) || !Objects.equals(row.getCommittedAt().toString()+"+08:00",response.committedAt())) throw new IllegalStateException("APPROVAL_RECEIPT_RESPONSE_MISMATCH");
        if (!cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled()) {
            var event = audits.requireVerifiedEvent(row.getTenantId(),row.getReceiptAuditId()); var source = ApprovalContentJson.parse(event.canonicalEventJson());
            if (!"APPROVAL_CENTER_REVIEW_COMMIT".equals(source.path("operationId").asText()) || !sourceLocator(row.getId()).equals(source.path("sourceLocator").asText()) || !Objects.equals(source.path("subjectId").asText(),row.getId().toString()) || !Objects.equals(ApprovalContentJson.parse(source.path("afterStateJson").asText()),ApprovalContentJson.parse(JsonUtils.toJsonString(protectedState(row))))) throw new IllegalStateException("APPROVAL_RECEIPT_CREATION_MISMATCH");
        }
        row.setVerifiedCompletedAt(signature.completedAt());
        row.setVerifiedSignerName(content.path("signatureIdentity").path("displayName").asText());
        row.setVerifiedSignedAt(signature.signedAt());
        return row;
    }
    public ApprovalDecisionReceipt response(BpmApprovalReviewReceiptDO row) {
        return JsonUtils.parseObject(row.getResponseJson(), ApprovalDecisionReceipt.class)
                .withCompletion(row.getVerifiedCompletedAt())
                .withSigner(row.getVerifiedSignerName(), row.getVerifiedSignedAt());
    }
    static void requireCenterSignatureBinding(BpmApprovalReviewReceiptDO row,
            ElectronicSignatureVerifiedFactService.VerifiedSignatureFact fact,com.fasterxml.jackson.databind.JsonNode content) {
        var identity=ApprovalContentJson.parse(row.getIdentityJson());
        var signer=content.path("signatureIdentity");
        if(!"SYSTEM_USER".equals(row.getIdentityDomain()) || !"SYSTEM_USER".equals(signer.path("domain").asText())
                || !row.getActorId().toString().equals(signer.path("signerId").asText())
                || !row.getOperatorId().toString().equals(signer.path("operatorId").asText())
                || !row.getTenantId().toString().equals(signer.path("tenantId").asText())
                || !Objects.equals(row.getTenantId(),fact.tenantId())
                || !"V2".equals(content.path("evidenceFormatVersion").asText())
                || !"V2".equals(content.path("commandHashVersion").asText())
                || !"BPM".equals(fact.moduleCode()) || !"BPM_APPROVAL_TASK".equals(fact.subjectType())
                || !Objects.equals(fact.subjectId(),identity.path("domainSubjectType").asText()+":"+identity.path("domainSubjectId").asText())
                || !Objects.equals(fact.actionCode(),row.getActionCode()) || !Objects.equals(fact.reason(),row.getReason())
                || !Objects.equals(fact.idempotencyKey(),"AC:"+row.getIdempotencyKey()+":CENTER")
                || !Objects.equals(fact.taskId(),identity.path("sourceTaskId").textValue())
                || !Objects.equals(fact.processInstanceId(),identity.path("processInstanceId").isNull()?null:identity.path("processInstanceId").textValue()))
            throw new IllegalStateException("APPROVAL_RECEIPT_SIGNATURE_CONTEXT_MISMATCH");
        var stable=new LinkedHashMap<String,Object>();stable.put("itemCode","CENTER");stable.put("centerRequestHash",row.getRequestHash());stable.put("prepareId",row.getPrepareId());stable.put("contentPolicyVersion",row.getContentPolicyVersion());stable.put("previewContentHash",row.getPreviewContentHash());stable.put("identity",identity);
        var request=new LinkedHashMap<String,Object>();request.put("commandHashVersion","V2");request.put("tenantId",row.getTenantId().toString());request.put("operatorId",row.getOperatorId().toString());request.put("identityDomain",row.getIdentityDomain());request.put("actorId",row.getActorId().toString());request.put("moduleCode","BPM");request.put("actionCode",row.getActionCode());request.put("subjectType","BPM_APPROVAL_TASK");request.put("stableSubjectKey",stable);request.put("expectedSubjectVersion",row.getSubjectVersion());request.put("reason",row.getReason());request.put("idempotencyKey","AC:"+row.getIdempotencyKey()+":CENTER");
        // Receipt reads use the verified original declaration, independently of the current HTTP request.
        var signedCommand = SignatureBusinessTime.withRecordedTime(new ElectronicSignatureCommand(
                "BPM", row.getActionCode(), "BPM_APPROVAL_TASK", fact.subjectId(), row.getSubjectVersion(),
                null, row.getReason(), "AC:" + row.getIdempotencyKey() + ":CENTER", null, null), fact.businessOccurredAt());
        request.put("businessOccurredAt", signedCommand.businessOccurredAt());
        request.put("businessTimeZone", signedCommand.businessTimeZone());
        if(!Objects.equals(fact.commandHash(),cn.iocoder.yudao.module.signature.service.ElectronicSignatureV2Protocol.hash(request)))
            throw new IllegalStateException("APPROVAL_RECEIPT_SIGNATURE_COMMAND_MISMATCH");
    }
    public static Map<String,Object> protectedState(BpmApprovalReviewReceiptDO row) {
        var values = new LinkedHashMap<String,Object>(); values.put("receiptId",row.getId().toString()); values.put("receiptAuditId",row.getReceiptAuditId().toString()); values.put("tenantId",row.getTenantId().toString()); values.put("actorId",row.getActorId().toString()); values.put("operatorId",row.getOperatorId().toString()); values.put("identityDomain",row.getIdentityDomain()); values.put("idempotencyKey",row.getIdempotencyKey()); values.put("requestHash",row.getRequestHash()); values.put("requestHashVersion",row.getRequestHashVersion()); values.put("prepareId",row.getPrepareId()); values.put("identity",ApprovalContentJson.parse(row.getIdentityJson())); values.put("contentPolicyVersion",row.getContentPolicyVersion()); values.put("subjectVersion",row.getSubjectVersion()); values.put("previewContentHash",row.getPreviewContentHash()); values.put("canonicalBusinessContentJson",row.getCanonicalBusinessContentJson()); values.put("action",row.getActionCode()); values.put("reason",row.getReason()); values.put("centerSignatureId",row.getCenterSignatureId().toString()); values.put("centerEvidenceHash",row.getCenterEvidenceHash()); values.put("signatureCreationAuditId",row.getSignatureCreationAuditId().toString()); values.put("resultCode",row.getResultCode()); values.put("resultingStatus",row.getResultingStatus()); values.put("domainLinks",ApprovalContentJson.parse(row.getDomainLinksJson())); values.put("response",ApprovalContentJson.parse(row.getResponseJson())); values.put("committedAt",row.getCommittedAt().toString()); return values;
    }
    public static String sourceLocator(Long receiptId) { if(receiptId==null || receiptId<=0) throw new IllegalArgumentException("APPROVAL_RECEIPT_ID_INVALID"); return "ApprovalCenterReviewExecutor.execute#receiptId="+receiptId; }
    public static String recordHash(BpmApprovalReviewReceiptDO row) { return ApprovalContentJson.hash(ApprovalContentJson.canonical(ApprovalContentJson.parse(JsonUtils.toJsonString(protectedState(row))))); }
}
