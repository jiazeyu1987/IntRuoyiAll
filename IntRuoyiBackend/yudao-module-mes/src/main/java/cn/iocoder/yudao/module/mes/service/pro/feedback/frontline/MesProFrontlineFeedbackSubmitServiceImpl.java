package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProductionReceiptQuery;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRanges;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackPayloadReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackMaterialReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineProcessPoolContextReqVO;
import cn.iocoder.yudao.module.mes.enums.md.autocode.MesMdAutoCodeRuleCodeEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.MesProFeedbackService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitAuthorizationService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.ActiveOrderSnapshotResolver;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineTeamDeviceOption;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitIdentityCommand;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitIdentityTrace;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineAuditIdentity;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventCreateReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotCodec;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackErrorCodeConstants.PRO_FRONTLINE_FEEDBACK_DEVICE_ACCOUNT_MISMATCH;
import static cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackErrorCodeConstants.PRO_FRONTLINE_FEEDBACK_LOGIN_USER_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackErrorCodeConstants.PRO_FRONTLINE_FEEDBACK_MATERIAL_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackErrorCodeConstants.PRO_FRONTLINE_FEEDBACK_SIGNATURE_EMPLOYEE_MISMATCH;
import static cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackErrorCodeConstants.PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED;

@Service
@Validated
public class MesProFrontlineFeedbackSubmitServiceImpl {
    @jakarta.annotation.Resource private MesInternalReportingSettingService internalReporting;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityCapacityService quantityCapacityService;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityDraftService quantityDrafts;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;

    private static final String GXP_PRODUCTION_SUBMIT_OPERATION = "mes.production.submit";
    private static final String GXP_SOURCE_LOCATOR =
            "cn.iocoder.yudao.module.mes.service.pro.feedback.frontline."
                    + "MesProFrontlineFeedbackSubmitServiceImpl#submitAuthenticated";

    @jakarta.annotation.Resource
    private org.mybatis.spring.SqlSessionTemplate sqlSessionTemplate;
    private final MesProFeedbackService feedbackService;
    private final MesProFeedbackMaterialService feedbackMaterialService;
    private final MesProcessPoolSubmitEventService processPoolSubmitEventService;
    private final MesFrontlineSubmitAuthorizationService submitAuthorizationService;
    private final MesFrontlineParameterAuditService parameterAuditService;
    private final MesProFrontlineFeedbackMaterialSubmissionValidator materialSubmissionValidator;
    private final MesProFrontlineFeedbackPayloadSplitter payloadSplitter;
    private final MesMdAutoCodeRecordService autoCodeRecordService;
    private final MesProBatchRecordExecutionSignatureService signatureService;
    private final ActiveOrderSnapshotResolver activeOrderSnapshotResolver;
    private final GxpAuditService gxpAuditService;
    @jakarta.annotation.Resource
    private MesFrontlineAuditIdentity auditIdentity;
    @jakarta.annotation.Resource private java.util.List<cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi> signatureIdentities;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi signatureAuthority;
    @jakarta.annotation.Resource private java.time.Clock signatureClock;
    @jakarta.annotation.Resource private MesProductionAuthenticatedSignatureService productionSignatures;

    public MesProFrontlineFeedbackSubmitServiceImpl(MesProFeedbackService feedbackService,
                                                    MesProFeedbackMaterialService feedbackMaterialService,
                                                    MesProcessPoolSubmitEventService processPoolSubmitEventService,
                                                    MesFrontlineSubmitAuthorizationService submitAuthorizationService,
                                                    MesFrontlineParameterAuditService parameterAuditService,
                                                    MesProFrontlineFeedbackMaterialSubmissionValidator materialSubmissionValidator,
                                                    MesProFrontlineFeedbackPayloadSplitter payloadSplitter,
                                                    MesMdAutoCodeRecordService autoCodeRecordService,
                                                     MesProBatchRecordExecutionSignatureService signatureService,
                                                     ActiveOrderSnapshotResolver activeOrderSnapshotResolver,
                                                     GxpAuditService gxpAuditService) {
        this.feedbackService = feedbackService;
        this.feedbackMaterialService = feedbackMaterialService;
        this.processPoolSubmitEventService = processPoolSubmitEventService;
        this.submitAuthorizationService = submitAuthorizationService;
        this.parameterAuditService = parameterAuditService;
        this.materialSubmissionValidator = materialSubmissionValidator;
        this.payloadSplitter = payloadSplitter;
        this.autoCodeRecordService = autoCodeRecordService;
        this.signatureService = signatureService;
        this.activeOrderSnapshotResolver = activeOrderSnapshotResolver;
        this.gxpAuditService = gxpAuditService;
    }

    // 回执查询先于订单锁。锁等待期间检验可能已签署，后续校验和汇总必须读取其已提交版本。
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @MesWorkflowOperation("PRODUCTION_SUBMIT")
    public MesProFrontlineFeedbackSubmitRespVO submitAuthenticated(MesProFrontlineFeedbackSubmitReqVO reqVO,cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner signer) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actualEmployeeId", reqVO == null ? null : reqVO.getActualEmployeeId());
        MesWorkflowDiagnostics.reference("signatureEmployeeId", reqVO == null ? null : reqVO.getSignatureEmployeeId());

        MesWorkflowDiagnostics.stage("VALIDATE_SUBMISSION");
        validateSubmitContext(reqVO);
        MesWorkflowDiagnostics.reference("activeOrderId", reqVO.getProcessPoolContext().getActiveOrderId());
        String originalRequestHash = MesProductionSubmitRequestIdentity.hash(reqVO);
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (loginUserId == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_LOGIN_USER_REQUIRED);
        }
        Long deviceAccountUserId = reqVO.getProcessPoolContext().getDeviceAccountUserId();
        if (!Objects.equals(deviceAccountUserId, loginUserId)) {
            throw exception(PRO_FRONTLINE_FEEDBACK_DEVICE_ACCOUNT_MISMATCH, deviceAccountUserId);
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        var committedReplay = findVerifiedReplay(reqVO);
        if (committedReplay != null) return committedReplay;
        if(!Objects.equals(signer.actorId(),reqVO.getSignatureEmployeeId()) || !Objects.equals(signer.operatorId(),loginUserId) || !Objects.equals(signer.domain(),reqVO.getSignatureIdentityDomain()) || !Objects.equals(signer.requestIdentity(),cn.hutool.crypto.digest.DigestUtil.sha256Hex(reqVO.getProcessPoolSubmissionIdempotencyKey()))) throw new IllegalArgumentException("PRODUCTION_SIGNER_REQUEST_MISMATCH");
        signatureIdentities.stream().filter(p->p.identityDomain().equals(signer.domain())).findFirst().orElseThrow().lockAndRevalidate(signer,signatureClock.instant());
        signatureAuthority.lockTenantApprovalAuthority(signer.tenantId());
        MesFrontlineSubmitIdentityTrace identityTrace = submitAuthorizationService.authorize(
                buildSubmitIdentityCommand(reqVO, loginUserId));
        validateSelectedActiveOrderContext(reqVO);
        List<MesFrontlineProcessMaterial> frozenMaterials = identityTrace.sessionSnapshot().content().materials();
        List<MesFrontlineProcessMaterial> inputMaterials = frozenMaterials.stream()
                .filter(material -> MesFrontlineProcessMaterial.ROLE_INPUT.equals(material.materialRole())).toList();
        List<MesFrontlineProcessMaterial> outputMaterials = frozenMaterials.stream()
                .filter(material -> MesFrontlineProcessMaterial.ROLE_OUTPUT.equals(material.materialRole())).toList();
        if (outputMaterials.isEmpty()) {
            validateDeviceSelections(reqVO.getFeedbackPayload(),
                    identityTrace.sessionSnapshot().content().devices());
        }
        for (var material : reqVO.getMaterialDetails()) {
            if (material == null) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "materialDetails[]");
            }
            validateDeviceSelections(material.getSelectedDevice(), material.getSelectedDevices(),
                    material.getDeviceParameterReadings(), identityTrace.sessionSnapshot().content().devices());
        }
        validateConsistentDeviceMeteringValidity(reqVO.getMaterialDetails());
        var selectedPick = activeOrderSnapshotResolver.lockPickSelection(reqVO.getProcessPoolContext().getActiveOrderId());
        attachInputMaterialEvidence(reqVO, inputMaterials, selectedPick);
        var raw = reqVO.getRawPayload();
        var inputLosses = InputMaterialLoss.validate(raw.get("inputLosses"), inputMaterials);
        var inputLossReasons = InputMaterialLoss.validateReasons(raw.remove("inputLossReasonIds"),
                !inputLosses.isEmpty(), identityTrace.sessionSnapshot().content().defectReasons());
        raw.put("inputLosses", inputLosses);
        raw.put("inputLossReasons", inputLossReasons);
        MesProFrontlineFeedbackMaterialSubmission materialSubmission = outputMaterials.isEmpty() ? null
                : materialSubmissionValidator.validate(outputMaterials,
                        identityTrace.sessionSnapshot().content().defectReasons(), reqVO.getMaterialDetails());
        MesFrontlineLossReasonSnapshot lossReasonSnapshot;
        if (materialSubmission == null) {
            lossReasonSnapshot = validateEmptyMaterialSubmission(reqVO, identityTrace);
        } else {
            applyMaterialAggregate(reqVO, materialSubmission);
            lossReasonSnapshot = firstLossReason(materialSubmission);
        }
        normalizeProcessDeviceAuditPayload(reqVO);

        LocalDateTime submittedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        MesProFrontlineFeedbackSplitPayload splitPayload = payloadSplitter.split(reqVO, loginUserId,
                submittedAt, lossReasonSnapshot);
        if (materialSubmission != null) {
            applyFormalFeedbackAggregate(splitPayload, materialSubmission);
        }
        // 订单锁前的同键空结果可能仍在当前 MyBatis 会话中。锁后须重新查询已提交回执。
        sqlSessionTemplate.clearCache();
        Optional<cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventResult> existing =
                processPoolSubmitEventService.findExistingSubmitEvent(splitPayload.getProcessPoolEventPayload());
        if (existing.isPresent()) {
            if (!Objects.equals(reqVO.getSignatureIdentityDomain(), existing.get().getSignatureIdentityDomain())) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "signatureIdentityDomain replay mismatch");
            }
            // 另一笔同键提交可能在等待订单锁时完成。使用补齐物料快照前的原始摘要核验。
            return verifiedReceipt(existing.get(), reqVO.getSignatureIdentityDomain(),
                    evidence -> MesProductionSubmitRequestIdentity.requireMatches(originalRequestHash,
                            evidence.get(MesProductionSubmitRequestIdentity.RAW_KEY)));
        }

        submitAuthorizationService.authorizeNewSubmission(reqVO.getSignatureEmployeeId(), reqVO.getSignatureIdentityDomain());
        if (inputMaterials.stream().anyMatch(m -> m.sourceSnapshotHash() != null)) {
            activeOrderSnapshotResolver.markPickReferenced(reqVO.getProcessPoolContext().getActiveOrderId());
        }
        authorizeSelectedActiveOrder(reqVO, loginUserId, identityTrace);
        ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrderSnapshot =
                requireActiveOrderSnapshot(reqVO);
        handoffService.requireNoPendingProductionReturn(reqVO.getProcessPoolContext().getActiveOrderId(),
                reqVO.getProcessPoolContext().getRouteProcessId(), reqVO.getSignatureEmployeeId(), reqVO.getSignatureIdentityDomain());
        var contextSnapshot = identityTrace.sessionSnapshot().content().productionSubmitContext();
        var internalProcess = MesInternalProcessSelection.resolveForSubmission(
                contextSnapshot, reqVO.getInternalProcessSequence(), internalReporting);
        boolean internalOnly = internalProcess != null && !internalProcess.contributesOutput();
        var quantityDraft = quantityDrafts.requireRetry(reqVO);
        var quantityCapacity = quantityCapacityService.evaluate(reqVO);
        // Production quantity limits are advisory; retain the actual signed submission.
        String quantityWarningMessage = !internalOnly && quantityCapacity.exceeded()
                ? "累计生产数量" + quantityCapacity.projected().stripTrailingZeros().toPlainString()
                    + "超过参考上限" + quantityCapacity.upper().stripTrailingZeros().toPlainString()
                    + "，已保存正式报工，待组长处理；数量超限不影响进度和放行。"
                : null;
        MesFrontlineParameterAuditResult parameterAuditResult = resolveParameterAudit(reqVO, materialSubmission);
        attachParameterAudit(reqVO, parameterAuditResult);
        applyServerResolvedFeedbackIdentity(reqVO);
        String performedBy = auditIdentity.production(identityTrace, reqVO.getSignatureIdentityDomain());
        Long signatureId = productionSignatures.record(signer,
                new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext(
                        reqVO.getProcessPoolContext().getActiveOrderId(),
                        reqVO.getProcessPoolContext().getRouteProcessId(),
                        reqVO.getProcessPoolContext().getProcessId(),
                        reqVO.getProcessPoolSubmissionIdempotencyKey()));
        reqVO.setSignatureId(signatureId);
        submittedAt=LocalDateTime.ofInstant(signatureClock.instant(),java.time.ZoneId.of("Asia/Shanghai")).truncatedTo(ChronoUnit.SECONDS);
        splitPayload = payloadSplitter.split(reqVO, loginUserId, submittedAt, lossReasonSnapshot);
        if (materialSubmission != null) {
            applyFormalFeedbackAggregate(splitPayload, materialSubmission);
        }

        // 中间工序保留原始数量和工单关联，不作为排产工序的完成量。
        if (internalOnly) {
            splitPayload.getFeedbackPayload().setScheduleOrderId(null);
            splitPayload.getFeedbackPayload().setScheduleOrderProcessId(null);
        }
        MesWorkflowDiagnostics.stage("PERSIST_PRODUCTION_FEEDBACK");
        Long feedbackId = feedbackService.createFrontlineFeedback(splitPayload.getFeedbackPayload());
        feedbackService.submitFeedback(feedbackId);
        if (materialSubmission != null) {
            feedbackMaterialService.createMaterials(buildMaterialCreateCommand(
                    feedbackId, activeOrderSnapshot, reqVO, materialSubmission));
        }

        // The submit stage stores the recordbook payload only as a source snapshot.
        // Flow 4 owns creation of the formal batch record at the explicit completion command.
        MesProcessPoolSubmitEventCreateReqBO eventPayload = splitPayload.getProcessPoolEventPayload()
                .setFeedbackId(feedbackId)
                .setRecordbookEntryId(null)
                .setRecordbookEventId(null);
        // 不从客户端原始字段或设备参数接受工序身份。
        eventPayload.setInternalOnly(internalOnly);
        eventPayload.getRawPayload().remove("internalProcess");
        if (internalProcess != null) {
            eventPayload.getRawPayload().put("internalProcess", internalProcess);
        }
        eventPayload.getRawPayload().put(MesProductionSubmitRequestIdentity.RAW_KEY,
                Map.of("version", MesProductionSubmitRequestIdentity.VERSION, "hash", originalRequestHash));
        if (quantityWarningMessage != null) {
            eventPayload.getRawPayload().put("productionQuantityWarning", Map.of(
                    "previousQuantity", quantityCapacity.previous(),
                    "requestedQuantity", quantityCapacity.requested(),
                    "projectedQuantity", quantityCapacity.projected(),
                    "upperQuantity", quantityCapacity.upper(),
                    "message", quantityWarningMessage));
        }
        MesWorkflowDiagnostics.stage("PERSIST_PRODUCTION_EVENT");
        Long processPoolEventId = processPoolSubmitEventService.createSubmitEvent(eventPayload);
        MesWorkflowDiagnostics.reference("eventId", processPoolEventId);
        MesProFrontlineProcessPoolContextReqVO context = reqVO.getProcessPoolContext();
        BigDecimal allocationQuantity = materialSubmission == null
                ? reqVO.getFeedbackPayload().getOutputQuantity() : materialSubmission.productionQuantity();
        if (!internalOnly && (allocationQuantity.signum() > 0 ||
                (materialSubmission != null && materialSubmission.totalLossQuantity().signum() > 0))) {
            processPoolSubmitEventService.createInitialAllocation(processPoolEventId,
                    context.getActiveOrderId(), allocationQuantity);
        }

        appendProductionSubmitGxpAudit(eventPayload, processPoolEventId, identityTrace, parameterAuditResult, performedBy);
        quantityDrafts.submitted(quantityDraft, processPoolEventId, originalRequestHash);
        if (!internalOnly) {
            handoffService.productionSubmitted(context.getActiveOrderId(), processPoolEventId, reqVO.getSignatureEmployeeId());
        }

        MesProFrontlineFeedbackSubmitRespVO response = new MesProFrontlineFeedbackSubmitRespVO()
                .setFeedbackId(feedbackId)
                .setRecordbookEntryId(null)
                .setRecordbookEventId(null)
                .setProcessPoolEventId(processPoolEventId)
                .setQuantityWarningMessage(quantityWarningMessage);
        return applyParameterAudit(response, parameterAuditResult);
    }
    @org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED,readOnly=true)
    public MesProFrontlineFeedbackSubmitRespVO findVerifiedReplay(MesProFrontlineFeedbackSubmitReqVO request) {
        validateSubmitContext(request);Long login=SecurityFrameworkUtils.getLoginUserId();
        if(login==null || !Objects.equals(login,request.getProcessPoolContext().getDeviceAccountUserId())) throw new IllegalArgumentException("PRODUCTION_REPLAY_OPERATOR_MISMATCH");
        var lookup=payloadSplitter.split(request,login,null).getProcessPoolEventPayload();
        var found=processPoolSubmitEventService.findExistingSubmitEvent(lookup);
        if (found.isEmpty()) return null;
        return verifiedReceipt(found.get(), request.getSignatureIdentityDomain(),
                raw -> MesProductionSubmitRequestIdentity.requireMatches(MesProductionSubmitRequestIdentity.hash(request),
                        raw.get(MesProductionSubmitRequestIdentity.RAW_KEY)));
    }

    public MesProFrontlineFeedbackSubmitRespVO findReceipt(MesProductionReceiptQuery query) {
        var context = query.processPoolContext();
        Long login = SecurityFrameworkUtils.getLoginUserId();
        if (login == null || !login.equals(context.getDeviceAccountUserId())) {
            throw new IllegalArgumentException("PRODUCTION_REPLAY_OPERATOR_MISMATCH");
        }
        var lookup = new MesProcessPoolSubmitEventCreateReqBO()
                .setProcessPoolSubmissionIdempotencyKey(query.processPoolSubmissionIdempotencyKey())
                .setWorkOrderId(context.getWorkOrderId()).setRouteId(context.getRouteId())
                .setRouteProcessId(context.getRouteProcessId()).setProcessId(context.getProcessId())
                .setWorkstationId(context.getWorkstationId()).setDeviceId(context.getDeviceId())
                .setDeviceAccountUserId(login).setActualEmployeeId(query.actualEmployeeId())
                .setTemplateType(context.getTemplateType());
        return processPoolSubmitEventService.findExistingSubmitEvent(lookup)
                .map(result -> verifiedReceipt(result, query.signatureIdentityDomain(), raw -> {
                    if (!String.valueOf(context.getActiveOrderId()).equals(raw.path("activeOrderId").asText())) {
                        throw new IllegalArgumentException("PRODUCTION_REPLAY_ORDER_MISMATCH");
                    }
                }))
                .orElse(null);
    }

    private MesProFrontlineFeedbackSubmitRespVO verifiedReceipt(
            cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventResult result,
            String domain, java.util.function.Consumer<com.fasterxml.jackson.databind.JsonNode> verifyIdentity) {
        if (!Objects.equals(domain, result.getSignatureIdentityDomain())) {
            throw new IllegalArgumentException("PRODUCTION_REPLAY_IDENTITY_MISMATCH");
        }
        var event = productionReplayEvents.selectById(result.getProcessPoolEventId());
        if (event == null || !(MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT.equals(event.getEventType())
                ? productionReplayEvidence.isValidForInternalReceipt(event) : productionReplayEvidence.isValidForEvent(event))) {
            throw new IllegalStateException("PRODUCTION_REPLAY_EVIDENCE_INVALID");
        }
        var raw = JsonUtils.parseTree(event.getRawPayload());
        verifyIdentity.accept(raw);
        var response = toSubmitResp(result);
        var warning = raw.path("productionQuantityWarning").path("message");
        if (warning.isTextual()) response.setQuantityWarningMessage(warning.asText());
        return response;
    }
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper productionReplayEvents;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService productionReplayEvidence;

    private void appendProductionSubmitGxpAudit(MesProcessPoolSubmitEventCreateReqBO eventPayload,
                                                Long processPoolEventId,
                                                MesFrontlineSubmitIdentityTrace identityTrace,
                                                MesFrontlineParameterAuditResult parameterAuditResult,
                                                String performedBy) {
        String afterJson = buildProductionSubmitAfterStateJson(eventPayload, processPoolEventId,
                identityTrace, parameterAuditResult);
        gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId(GXP_PRODUCTION_SUBMIT_OPERATION)
                .performedBy(performedBy)
                .subjectId("MES_PROCESS_POOL_EVENT:" + processPoolEventId)
                .subjectVersion(String.valueOf(processPoolEventId))
                .reason("生产提交已通过正式校验并完成持久化")
                .reasonCode("MES_PRODUCTION_SUBMIT")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state("ABSENT")
                        .canonicalJson("{\"state\":\"ABSENT\"}")
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state("PRESENT")
                        .objectVersion(String.valueOf(processPoolEventId))
                        .canonicalJson(afterJson)
                        .build())
                .idempotencyKey("PRODUCTION_SUBMIT_EVENT:" + processPoolEventId)
                .requestId("MES-PRODUCTION-SUBMIT:" + processPoolEventId)
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator(GXP_SOURCE_LOCATOR)
                .signatureRecordId(String.valueOf(Objects.requireNonNull(
                        eventPayload.getSignatureId(), "formal production signature id")))
                .links(List.of(
                        new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                                String.valueOf(eventPayload.getActiveOrderId()), null, null),
                        new GxpAuditRelation("SOURCE", "FEEDBACK",
                                String.valueOf(eventPayload.getFeedbackId()), null, null),
                        new GxpAuditRelation("SOURCE", "PROCESS_POOL_EVENT",
                                String.valueOf(processPoolEventId), String.valueOf(processPoolEventId), null),
                        new GxpAuditRelation("SIGNATURE", "SIGNATURE",
                                String.valueOf(eventPayload.getSignatureId()), null, null)))
                .evidences(List.of(new GxpAuditEvidence("FORMAL_SOURCE_SNAPSHOT",
                        identityTrace.frontlineSessionSnapshotId(), null,
                        identityTrace.frontlineSessionSnapshotHash(), "PRODUCTION")))
                .build());
    }

    private String buildProductionSubmitAfterStateJson(MesProcessPoolSubmitEventCreateReqBO eventPayload,
                                                        Long processPoolEventId,
                                                        MesFrontlineSubmitIdentityTrace identityTrace,
                                                        MesFrontlineParameterAuditResult parameterAuditResult) {
        Map<String, Object> rawPayload = Objects.requireNonNull(eventPayload.getRawPayload(),
                "formal production submit raw payload");
        Map<String, Object> formalSourceSnapshot = new LinkedHashMap<>();
        formalSourceSnapshot.put("snapshotId", identityTrace.frontlineSessionSnapshotId());
        formalSourceSnapshot.put("snapshotHash", identityTrace.frontlineSessionSnapshotHash());
        formalSourceSnapshot.put("content", identityTrace.sessionSnapshot().content());
        Map<String, Object> clearanceFacts = new LinkedHashMap<>();
        clearanceFacts.put("sourceField", "clearanceConfirmations");
        clearanceFacts.put("captured", rawPayload.containsKey("clearanceConfirmations"));
        clearanceFacts.put("value", rawPayload.get("clearanceConfirmations"));

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("profile", "PRODUCTION");
        after.put("feedbackId", eventPayload.getFeedbackId());
        after.put("eventId", processPoolEventId);
        after.put("activeOrderId", eventPayload.getActiveOrderId());
        after.put("routeProcessId", eventPayload.getRouteProcessId());
        after.put("processId", eventPayload.getProcessId());
        after.put("actualEmployeeId", eventPayload.getActualEmployeeId());
        after.put("signatureEmployeeId", eventPayload.getSignatureEmployeeId());
        after.put("signatureId", eventPayload.getSignatureId());
        if (eventPayload.getRawPayload().containsKey("internalProcess")) {
            after.put("internalProcess", eventPayload.getRawPayload().get("internalProcess"));
        }
        after.put("outputQuantity", eventPayload.getOutputQuantity());
        after.put("lossQuantity", eventPayload.getLossQuantity());
        after.put("materialDetails", rawPayload.get("materialDetails"));
        after.put("inputLosses", rawPayload.get("inputLosses"));
        after.put("inputLossReasons", rawPayload.get("inputLossReasons"));
        after.put("devices", eventPayload.getSelectedDevices());
        after.put("parameterReadings", eventPayload.getDeviceParameterReadings());
        after.put("equipmentParameters", eventPayload.getEquipmentParameters());
        after.put("clearanceFacts", clearanceFacts);
        after.put("parameterAudit", parameterAuditResult);
        after.put("formalSourceSnapshot", formalSourceSnapshot);
        after.put("formalSourceSnapshotHash", identityTrace.frontlineSessionSnapshotHash());
        after.put(MesProductionSubmitRequestIdentity.RAW_KEY, rawPayload.get(MesProductionSubmitRequestIdentity.RAW_KEY));
        return JsonUtils.toJsonString(after);
    }

    private void validateSelectedActiveOrderContext(MesProFrontlineFeedbackSubmitReqVO reqVO) {
        MesProFrontlineFeedbackPayloadReqVO feedback = reqVO.getFeedbackPayload();
        MesProFrontlineProcessPoolContextReqVO context = reqVO.getProcessPoolContext();
        if (context.getActiveOrderId() == null || feedback.getWorkOrderId() == null
                || context.getWorkOrderId() == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "selectedActiveOrder");
        }
        if (!Objects.equals(feedback.getWorkOrderId(), context.getWorkOrderId())
                || !Objects.equals(feedback.getRouteId(), context.getRouteId())
                || !Objects.equals(feedback.getProcessId(), context.getProcessId())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "selectedActiveOrderContext");
        }
    }

    private void authorizeSelectedActiveOrder(MesProFrontlineFeedbackSubmitReqVO reqVO, Long loginUserId,
                                              MesFrontlineSubmitIdentityTrace identityTrace) {
        MesProFrontlineProcessPoolContextReqVO context = reqVO.getProcessPoolContext();
        submitAuthorizationService.authorizeActiveOrder(loginUserId, context.getActiveOrderId(), context.getWorkOrderId(),
                context.getRouteId(), context.getRouteProcessId(), context.getProcessId(),
                identityTrace.sessionSnapshot().content().productionSubmitContext());
    }

    private MesProFrontlineFeedbackSubmitRespVO toSubmitResp(
            cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventResult result) {
        if (result.getParameterAuditResult() == null) {
            throw new IllegalStateException("Existing production submit event is missing parameter audit payload");
        }
        MesProFrontlineFeedbackSubmitRespVO response = new MesProFrontlineFeedbackSubmitRespVO()
                .setFeedbackId(result.getFeedbackId())
                .setRecordbookEntryId(result.getRecordbookEntryId())
                .setRecordbookEventId(result.getRecordbookEventId())
                .setProcessPoolEventId(result.getProcessPoolEventId());
        return applyParameterAudit(response, result.getParameterAuditResult());
    }

    private void attachParameterAudit(MesProFrontlineFeedbackSubmitReqVO reqVO,
                                      MesFrontlineParameterAuditResult parameterAuditResult) {
        Map<String, Object> rawPayload = new java.util.LinkedHashMap<>(reqVO.getRawPayload());
        rawPayload.put("parameterAudit", parameterAuditResult);
        reqVO.setRawPayload(rawPayload);
    }

    private MesProFrontlineFeedbackSubmitRespVO applyParameterAudit(
            MesProFrontlineFeedbackSubmitRespVO response, MesFrontlineParameterAuditResult auditResult) {
        return response
                .setParameterAuditStatus(auditResult.getParameterAuditStatus())
                .setParameterAuditTotalCount(auditResult.getTotalCount())
                .setParameterAuditResolvedCount(auditResult.getResolvedCount())
                .setParameterAuditUnresolvedCount(auditResult.getUnresolvedCount())
                .setAuditItems(auditResult.getAuditItems().stream()
                        .map(this::toAuditItemResp)
                        .toList());
    }

    private MesProFrontlineFeedbackSubmitRespVO.ParameterAuditItemRespVO toAuditItemResp(
            MesFrontlineParameterAuditItem item) {
        return new MesProFrontlineFeedbackSubmitRespVO.ParameterAuditItemRespVO()
                .setReadingIndex(item.getReadingIndex())
                .setMaterialId(item.getMaterialId())
                .setMaterialName(item.getMaterialName())
                .setDeviceId(item.getDeviceId())
                .setParameterCode(item.getParameterCode())
                .setParameterName(item.getParameterName())
                .setUnit(item.getUnit())
                .setValue(item.getValue())
                .setTextValue(item.getTextValue())
                .setValidationMode(item.getValidationMode())
                .setRanges(item.getRanges())
                .setLowerLimit(item.getLowerLimit())
                .setUpperLimit(item.getUpperLimit())
                .setParameterStatus(item.getParameterStatus())
                .setResolutionStatus(item.getResolutionStatus())
                .setReasonCode(item.getReasonCode())
                .setSnapshotSource(item.getSnapshotSource());
    }

    private void validateSubmitContext(MesProFrontlineFeedbackSubmitReqVO reqVO) {
        if (reqVO == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "request");
        }
        if (reqVO.getFeedbackPayload() == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "feedbackPayload");
        }
        if (reqVO.getMaterialDetails() == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "materialDetails");
        }
        if (reqVO.getProcessPoolContext() == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "processPoolContext");
        }
        if (StrUtil.isBlank(reqVO.getProcessPoolSubmissionIdempotencyKey())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "processPoolSubmissionIdempotencyKey");
        }
        if (StrUtil.isBlank(reqVO.getFrontlineSessionSnapshotId())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "frontlineSessionSnapshotId");
        }
        if (StrUtil.isBlank(reqVO.getFrontlineSessionSnapshotHash())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "frontlineSessionSnapshotHash");
        }
        if (reqVO.getRawPayload() == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "rawPayload");
        }
        if (reqVO.getSignatureId() != null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "signatureId must be server generated");
        }
        if (reqVO.getActualEmployeeId() == null || reqVO.getSignatureEmployeeId() == null
                || StrUtil.isBlank(reqVO.getSignaturePassword())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "signature");
        }
        if (reqVO.getProcessPoolContext().getDeviceAccountUserId() == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "deviceAccountUserId");
        }
        if (!Objects.equals(reqVO.getActualEmployeeId(), reqVO.getSignatureEmployeeId())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SIGNATURE_EMPLOYEE_MISMATCH);
        }
    }

    private void applyServerResolvedFeedbackIdentity(MesProFrontlineFeedbackSubmitReqVO reqVO) {
        MesProFrontlineFeedbackPayloadReqVO feedbackPayload = reqVO.getFeedbackPayload();
        if (StrUtil.isBlank(feedbackPayload.getCode())) {
            feedbackPayload.setCode(autoCodeRecordService.generateAutoCode(
                    MesMdAutoCodeRuleCodeEnum.PRO_FEEDBACK_CODE.getCode()));
        }
        if (feedbackPayload.getType() == null) {
            feedbackPayload.setType(MesProFeedbackTypeEnum.SELF.getType());
        }
    }

    private void applyMaterialAggregate(MesProFrontlineFeedbackSubmitReqVO reqVO,
                                        MesProFrontlineFeedbackMaterialSubmission submission) {
        MesProFrontlineFeedbackPayloadReqVO feedback = reqVO.getFeedbackPayload();
        applyServerResolvedMaterialSnapshots(reqVO, submission);
        List<MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO> lossDetails = submission.materials().stream()
                .flatMap(material -> material.lossDetails().stream())
                .toList();
        feedback.setOutputQuantity(submission.productionQuantity())
                .setLossQuantity(submission.totalLossQuantity())
                .setLossDetails(lossDetails)
                .setSelectedDevices(submission.materials().stream()
                        .flatMap(material -> material.selectedDevices().stream())
                        .filter(Objects::nonNull)
                        .collect(java.util.stream.Collectors.toMap(
                                MesProFrontlineFeedbackPayloadReqVO.SelectedDeviceReqVO::getDeviceId,
                                device -> device, (left, ignored) -> left, java.util.LinkedHashMap::new))
                        .values().stream().toList())
                .setDeviceParameterReadings(submission.materials().stream()
                        .flatMap(material -> material.deviceParameterReadings().stream())
                        .toList())
                .setLaborScrapQuantity(submission.totalLossQuantity())
                .setMaterialScrapQuantity(BigDecimal.ZERO)
                .setOtherScrapQuantity(BigDecimal.ZERO);
        MesFrontlineLossReasonSnapshot firstLoss = firstLossReason(submission);
        feedback.setLossReasonId(firstLoss == null ? null : firstLoss.reasonId());
        Map<String, Object> rawPayload = new java.util.LinkedHashMap<>(reqVO.getRawPayload());
        rawPayload.put("materialDetails", reqVO.getMaterialDetails());
        rawPayload.put("outputQuantity", submission.productionQuantity());
        rawPayload.put("progressQuantity", submission.productionQuantity());
        reqVO.setRawPayload(rawPayload);
    }

    static void normalizeProcessDeviceAuditPayload(MesProFrontlineFeedbackSubmitReqVO reqVO) {
        MesProFrontlineFeedbackPayloadReqVO feedback = reqVO.getFeedbackPayload();
        List<MesProFrontlineFeedbackPayloadReqVO.SelectedDeviceReqVO> selectedDevices =
                feedback.getSelectedDevices() == null ? List.of() : feedback.getSelectedDevices();
        List<MesProFrontlineFeedbackPayloadReqVO.DeviceParameterReadingReqVO> parameterReadings =
                feedback.getDeviceParameterReadings() == null ? List.of() : feedback.getDeviceParameterReadings();
        Map<String, Object> rawPayload = new java.util.LinkedHashMap<>(reqVO.getRawPayload());
        rawPayload.put("selectedDevices", selectedDevices);
        rawPayload.put("deviceParameterReadings", parameterReadings);
        rawPayload.put("deviceMeteringValidity", selectedDevices.stream()
                .map(device -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("deviceId", device.getDeviceId());
                    item.put("deviceCode", device.getDeviceCode());
                    item.put("deviceName", device.getDeviceName());
                    item.put("inMeteringValidityPeriod", device.getInMeteringValidityPeriod());
                    return item;
                })
                .toList());
        reqVO.setRawPayload(rawPayload);
    }

    private MesFrontlineParameterAuditResult resolveParameterAudit(
            MesProFrontlineFeedbackSubmitReqVO reqVO,
            MesProFrontlineFeedbackMaterialSubmission materialSubmission) {
        if (materialSubmission == null) {
            return parameterAuditService.resolveAndApply(reqVO);
        }
        List<MesFrontlineParameterAuditResult> results = reqVO.getMaterialDetails().stream()
                .map(material -> parameterAuditService.resolveAndApplyMaterial(
                        reqVO, material.getMaterialId(), material.getMaterialName(),
                        material.getSelectedDevices(), material.getDeviceParameterReadings()))
                .toList();
        List<MesFrontlineParameterAuditItem> items = results.stream()
                .flatMap(result -> result.getAuditItems().stream())
                .toList();
        int unresolvedCount = (int) items.stream()
                .filter(item -> MesFrontlineParameterAuditResult.STATUS_UNRESOLVED.equals(
                        item.getResolutionStatus()))
                .count();
        return new MesFrontlineParameterAuditResult()
                .setParameterAuditStatus(unresolvedCount == 0
                        ? MesFrontlineParameterAuditResult.STATUS_RESOLVED
                        : MesFrontlineParameterAuditResult.STATUS_UNRESOLVED)
                .setTotalCount(items.size())
                .setResolvedCount(items.size() - unresolvedCount)
                .setUnresolvedCount(unresolvedCount)
                .setAuditItems(items);
    }

    private void applyServerResolvedMaterialSnapshots(MesProFrontlineFeedbackSubmitReqVO reqVO,
                                                      MesProFrontlineFeedbackMaterialSubmission submission) {
        if (reqVO.getMaterialDetails() == null || reqVO.getMaterialDetails().isEmpty()) {
            return;
        }
        Map<Long, MesProFrontlineFeedbackMaterialSubmission.Material> snapshotByMaterialId = new HashMap<>();
        for (MesProFrontlineFeedbackMaterialSubmission.Material material : submission.materials()) {
            snapshotByMaterialId.put(material.materialId(), material);
        }
        for (MesProFrontlineFeedbackMaterialReqVO material : reqVO.getMaterialDetails()) {
            MesProFrontlineFeedbackMaterialSubmission.Material snapshot =
                    snapshotByMaterialId.get(material.getMaterialId());
            if (snapshot == null) {
                continue;
            }
            material.setMaterialCode(snapshot.materialCode());
            material.setMaterialName(snapshot.materialName());
            material.setMaterialSpecification(snapshot.materialSpecification());
        }
    }

    private void attachInputMaterialEvidence(MesProFrontlineFeedbackSubmitReqVO reqVO,
                                             List<MesFrontlineProcessMaterial> inputMaterials,
                                             cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection selected) {
        boolean manual = cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection.manual(selected);
        String hash = manual ? selected.source().hash() : null;
        var choices = reqVO.getRawPayload().get("manualPickLots") instanceof Map<?,?> map ? map : Map.of();
        List<Map<String, Object>> evidence = inputMaterials.stream().map(material -> {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("materialId", material.materialId());
            item.put("materialCode", material.materialCode());
            item.put("materialName", material.materialName());
            item.put("batchEvidenceStatus", "PENDING_COMPLETION");
            item.put("batchCodes", List.of());
            item.put("sourcePickListIds", List.of());
            item.put("sourcePickListItemIds", List.of());
            boolean matches = manual && selected.rows().stream().anyMatch(r -> r.code().equals(material.materialCode()));
            if (matches != (material.sourceSnapshotHash() != null)
                    || matches && !Objects.equals(hash, material.sourceSnapshotHash())) {
                throw new IllegalArgumentException("领料来源已变更，请刷新工序重新选择批号");
            }
            if (matches) {
                Object lots = choices.get(String.valueOf(material.materialId()));
                if (!(lots instanceof List<?> batch) || batch.isEmpty() || !material.batchCodes().containsAll(batch))
                    throw new IllegalArgumentException("请选择当前手工领料记录中的批号：" + material.materialName());
                item.put("batchEvidenceStatus", "MANUAL_CONFIRMED");
                item.put("batchCodes", List.copyOf(batch));
                item.put("sourcePickListIds", material.sourcePickListIds());
                item.put("sourcePickListItemIds", selected.rows().stream().filter(r -> r.code().equals(material.materialCode())
                        && batch.contains(r.lot())).map(r -> r.id()).toList());
                item.put("sourceSnapshotHash", hash);
            }
            return Map.copyOf(item);
        }).toList();
        Map<String, Object> rawPayload = new java.util.LinkedHashMap<>(reqVO.getRawPayload());
        rawPayload.put("inputMaterialDetails", evidence);
        reqVO.setRawPayload(rawPayload);
    }

    private static void validateDeviceSelections(MesProFrontlineFeedbackPayloadReqVO payload,
                                                 List<MesFrontlineTeamDeviceOption> allowedDevices) {
        validateDeviceSelections(payload.getSelectedDevice(), payload.getSelectedDevices(),
                payload.getDeviceParameterReadings(), allowedDevices);
    }

    static void validateDeviceSelections(
            MesProFrontlineFeedbackPayloadReqVO.SelectedDeviceReqVO legacySelectedDevice,
            List<MesProFrontlineFeedbackPayloadReqVO.SelectedDeviceReqVO> selectedDevices,
            List<MesProFrontlineFeedbackPayloadReqVO.DeviceParameterReadingReqVO> readings,
            List<MesFrontlineTeamDeviceOption> allowedDevices) {
        if (legacySelectedDevice != null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "selectedDevice is no longer supported");
        }
        List<MesProFrontlineFeedbackPayloadReqVO.SelectedDeviceReqVO> selected =
                selectedDevices == null ? List.of() : selectedDevices;
        List<MesProFrontlineFeedbackPayloadReqVO.DeviceParameterReadingReqVO> submittedReadings =
                readings == null ? List.of() : readings;
        Map<Long, MesFrontlineTeamDeviceOption> allowedById = (allowedDevices == null
                ? List.<MesFrontlineTeamDeviceOption>of() : allowedDevices).stream()
                .collect(java.util.stream.Collectors.toMap(MesFrontlineTeamDeviceOption::deviceId,
                        device -> device, (left, ignored) -> left));
        Set<Long> selectedIds = new HashSet<>();
        Map<String, Integer> selectedCountsByGroup = new HashMap<>();
        for (var device : selected) {
            Long deviceId = device == null ? null : device.getDeviceId();
            MesFrontlineTeamDeviceOption allowed = deviceId == null ? null : allowedById.get(deviceId);
            if (allowed == null || !selectedIds.add(deviceId)) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "selectedDevices=" + deviceId);
            }
            device.setDeviceCode(allowed.deviceCode())
                    .setDeviceName(allowed.deviceName());
            String groupKey = allowed.deviceGroupKey();
            if (StrUtil.isBlank(groupKey)
                    || !List.of("SINGLE", "MULTIPLE").contains(allowed.selectionMode())) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                        "device selection snapshot=" + deviceId);
            }
            int selectedCount = selectedCountsByGroup.merge(groupKey, 1, Integer::sum);
            if ("SINGLE".equals(allowed.selectionMode()) && selectedCount > 1) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                        "SINGLE deviceGroupKey=" + groupKey);
            }
        }
        Map<Long, Set<String>> submittedCodesByDevice = new HashMap<>();
        for (var reading : submittedReadings) {
            if (reading == null || reading.getDeviceId() == null || !selectedIds.contains(reading.getDeviceId())) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "unselected device parameter");
            }
            MesFrontlineTeamDeviceOption device = allowedById.get(reading.getDeviceId());
            String parameterCode = MesDeviceParameterSnapshotCodec.normalizeCode(reading.getParameterCode());
            var parameter = device.parameters().stream()
                    .filter(item -> Objects.equals(
                            MesDeviceParameterSnapshotCodec.normalizeCode(item.parameterCode()), parameterCode))
                    .findFirst()
                    .orElseThrow(() -> exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                            "unknown device parameter=" + reading.getDeviceId() + "|" + parameterCode));
            Set<String> submittedCodes = submittedCodesByDevice.computeIfAbsent(
                    reading.getDeviceId(), ignored -> new HashSet<>());
            if (parameterCode == null || !submittedCodes.add(parameterCode)) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                        "duplicate device parameter=" + reading.getDeviceId() + "|" + parameterCode);
            }
            validateAndApplyParameterReading(device, parameter, reading, parameterCode);
        }
        for (Long selectedId : selectedIds) {
            MesFrontlineTeamDeviceOption device = allowedById.get(selectedId);
            Set<String> submittedCodes = submittedCodesByDevice.getOrDefault(selectedId, Set.of());
            for (var parameter : device.parameters()) {
                if (!MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_TEXT_STANDARD.equals(parameter.valueType())
                        && !submittedCodes.contains(MesDeviceParameterSnapshotCodec.normalizeCode(
                        parameter.parameterCode()))) {
                    throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                            "missing device parameter=" + parameter.parameterCode());
                }
            }
        }
    }

    private static void validateConsistentDeviceMeteringValidity(
            List<MesProFrontlineFeedbackMaterialReqVO> materials) {
        Map<Long, Boolean> validityByDeviceId = new HashMap<>();
        for (MesProFrontlineFeedbackMaterialReqVO material : materials) {
            if (material == null || material.getSelectedDevices() == null) {
                continue;
            }
            for (MesProFrontlineFeedbackPayloadReqVO.SelectedDeviceReqVO device : material.getSelectedDevices()) {
                if (device == null || device.getDeviceId() == null
                        || device.getInMeteringValidityPeriod() == null) {
                    continue;
                }
                Boolean existing = validityByDeviceId.putIfAbsent(
                        device.getDeviceId(), device.getInMeteringValidityPeriod());
                if (existing != null && !Objects.equals(existing, device.getInMeteringValidityPeriod())) {
                    throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                            "deviceMeteringValidity=" + device.getDeviceId());
                }
            }
        }
    }

    private static void validateAndApplyParameterReading(
            MesFrontlineTeamDeviceOption device,
            cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDeviceParameterOption parameter,
            MesProFrontlineFeedbackPayloadReqVO.DeviceParameterReadingReqVO reading,
            String parameterCode) {
        String valueType = parameter.valueType();
        boolean textValueType = MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_TEXT_STANDARD.equals(valueType)
                || MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_SELECT.equals(valueType);
        if (textValueType) {
            if (StrUtil.isBlank(reading.getTextValue())) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                        "missing text device parameter=" + parameterCode);
            }
        } else if (reading.getValue() == null) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                    "missing numeric device parameter=" + parameterCode);
        }
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_BOOLEAN.equals(valueType)
                && BigDecimal.ZERO.compareTo(reading.getValue()) != 0
                && BigDecimal.ONE.compareTo(reading.getValue()) != 0) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED,
                    "invalid boolean device parameter=" + parameterCode);
        }
        if (parameter.ranges() != null && StrUtil.isNotBlank(reading.getTextValue())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "数值参数不能同时填写文本：" + parameterCode);
        }
        String status = textValueType ? "NORMAL" : MesDeviceParameterRanges.status(parameterCode, reading.getValue(),
                parameter.lowerLimit(), parameter.upperLimit(), parameter.validationMode(), parameter.ranges(),
                parameter.valueType(), parameter.decimalScale());
        reading.setDeviceId(device.deviceId())
                .setDeviceCode(device.deviceCode())
                .setDeviceName(device.deviceName())
                .setParameterCode(parameter.parameterCode())
                .setParameterName(parameter.parameterName())
                .setUnit(parameter.unit())
                .setValidationMode(parameter.validationMode())
                .setRanges(parameter.ranges())
                .setValueType(parameter.ranges() == null ? null : parameter.valueType())
                .setDecimalScale(parameter.ranges() == null ? null : parameter.decimalScale())
                .setLowerLimit(parameter.lowerLimit())
                .setUpperLimit(parameter.upperLimit())
                .setParameterStatus(status);
    }

    private MesFrontlineLossReasonSnapshot validateEmptyMaterialSubmission(
            MesProFrontlineFeedbackSubmitReqVO reqVO,
            MesFrontlineSubmitIdentityTrace identityTrace) {
        if (!reqVO.getMaterialDetails().isEmpty()) {
            throw exception(PRO_FRONTLINE_FEEDBACK_MATERIAL_INVALID,
                    "提交物料集合与冻结工序不一致：当前工序未配置批记录物料");
        }
        return materialSubmissionValidator.validateProcessPayload(
                reqVO.getFeedbackPayload(), identityTrace.sessionSnapshot().content().defectReasons());
    }

    private void applyFormalFeedbackAggregate(
            MesProFrontlineFeedbackSplitPayload splitPayload,
            MesProFrontlineFeedbackMaterialSubmission submission) {
        BigDecimal productionQuantity = submission.productionQuantity();
        BigDecimal lossQuantity = submission.totalLossQuantity();
        splitPayload.getFeedbackPayload()
                .setFeedbackQuantity(productionQuantity.add(lossQuantity))
                .setQualifiedQuantity(productionQuantity)
                .setUnqualifiedQuantity(lossQuantity);
    }

    private MesFrontlineLossReasonSnapshot firstLossReason(
            MesProFrontlineFeedbackMaterialSubmission submission) {
        return submission.materials().stream()
                .flatMap(material -> material.lossDetails().stream())
                .findFirst()
                .map(detail -> new MesFrontlineLossReasonSnapshot(
                        detail.getReasonId(), detail.getReasonCode(), detail.getReasonName()))
                .orElse(null);
    }

    private ActiveOrderSnapshotResolver.ActiveOrderSnapshot requireActiveOrderSnapshot(
            MesProFrontlineFeedbackSubmitReqVO reqVO) {
        MesProFrontlineProcessPoolContextReqVO context = reqVO.getProcessPoolContext();
        ActiveOrderSnapshotResolver.ActiveOrderSnapshot snapshot =
                activeOrderSnapshotResolver.requireEffective(context.getActiveOrderId());
        if (!Objects.equals(snapshot.workOrderId(), context.getWorkOrderId())
                || !Objects.equals(snapshot.routeId(), context.getRouteId())) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "activeOrderSnapshot");
        }
        return snapshot;
    }

    private MesProFeedbackMaterialCreateCommand buildMaterialCreateCommand(
            Long feedbackId,
            ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder,
            MesProFrontlineFeedbackSubmitReqVO reqVO,
            MesProFrontlineFeedbackMaterialSubmission submission) {
        MesProFrontlineProcessPoolContextReqVO context = reqVO.getProcessPoolContext();
        List<MesProFeedbackMaterialCreateCommand.Entry> entries = submission.materials().stream()
                .map(material -> new MesProFeedbackMaterialCreateCommand.Entry(
                        material.materialId(), material.materialCode(), material.materialName(),
                        material.materialSpecification(), material.bomQuantity(), material.outputQuantity(),
                        material.lossQuantity(), JsonUtils.toJsonString(material.lossDetails()),
                        material.selectedDevices().isEmpty() ? null : JsonUtils.toJsonString(material.selectedDevices()),
                        JsonUtils.toJsonString(material.deviceParameterReadings())))
                .toList();
        return new MesProFeedbackMaterialCreateCommand(feedbackId, context.getActiveOrderId(),
                context.getWorkOrderId(), context.getRouteId(), activeOrder.routeVersionId(),
                context.getRouteProcessId(), context.getProcessId(), entries);
    }

    private MesFrontlineSubmitIdentityCommand buildSubmitIdentityCommand(MesProFrontlineFeedbackSubmitReqVO reqVO,
                                                                         Long loginUserId) {
        MesProFrontlineProcessPoolContextReqVO context = reqVO.getProcessPoolContext();
        return new MesFrontlineSubmitIdentityCommand(
                loginUserId,
                reqVO.getActualEmployeeId(),
                reqVO.getSignatureEmployeeId(),
                context.getDeviceId(),
                context.getWorkstationId(),
                context.getRouteId(),
                context.getRouteProcessId(),
                context.getProcessId(),
                context.getTemplateType(),
                reqVO.getFrontlineSessionSnapshotId(),
                reqVO.getFrontlineSessionSnapshotHash(), reqVO.getSignatureIdentityDomain());
    }

}
