package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.PqcResultValueValidator;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcProcessInspectionAggregationService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderScopeService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants.ESIGN_COMMAND_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PQC_RETURN_LOCK_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_CHANGE_REASON_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_DIFF_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SIGNATURE_EMPLOYEE_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SCRAP_QUANTITY_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SCRAP_QUANTITY_NEGATIVE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SCRAP_QUANTITY_EXCEEDS_ACTUAL;

@Service
public class MesProcessPoolPqcInspectionCorrectionService {

    private static final String PQC_INSPECTION_TASK_SOURCE_TYPE = "MES_PQC_INSPECTION_TASK";

    private final MesProProcessPoolEventMapper eventMapper;
    private final MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesPqcInspectionPieceDetailMapper pieceDetailMapper;
    private final MesProcessPoolEventRevisionService revisionService;
    private final MesProBatchRecordExecutionSignatureService signatureService;
    private final MesTeamLeaderScopeService scopeService;
    private final MesReportAllocationReleaseStateService releaseStateService;
    private final MesPqcProcessInspectionAggregationService aggregationService;
    private final MesProEdhrNonconformanceReviewService nonconformanceReviewService;

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.frontline.MesPqcSamplingRecalculation samplingRecalculation;
    @Resource
    private cn.iocoder.yudao.module.system.api.permission.PermissionApi permissionApi;
    @Resource
    private MesProcessPoolSubmissionReviewMapper reviewMapper;
    @Resource
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Resource
    private GxpAuditService gxpAuditService;
    @Resource
    private MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    @Resource
    private ElectronicSignatureQueryService electronicSignatureQueryService;
    @Resource
    private MesFrontlineReturnCorrectionService ownReturnService;
    @Resource
    private MesPqcItemEquipmentConfigService itemEquipmentConfigService;
    @Resource
    private MesActiveOrderHandoffService handoffService;

    public MesProcessPoolPqcInspectionCorrectionService(
            MesProProcessPoolEventMapper eventMapper,
            MesProProcessPoolPqcRecordMapper pqcRecordMapper,
            MesPqcInspectionTaskMapper pqcTaskMapper,
            MesPqcInspectionPieceDetailMapper pieceDetailMapper,
            MesProcessPoolEventRevisionService revisionService,
            MesProBatchRecordExecutionSignatureService signatureService,
            MesTeamLeaderScopeService scopeService,
            MesReportAllocationReleaseStateService releaseStateService,
            MesPqcProcessInspectionAggregationService aggregationService,
            MesProEdhrNonconformanceReviewService nonconformanceReviewService) {
        this.eventMapper = eventMapper;
        this.pqcRecordMapper = pqcRecordMapper;
        this.pqcTaskMapper = pqcTaskMapper;
        this.pieceDetailMapper = pieceDetailMapper;
        this.revisionService = revisionService;
        this.signatureService = signatureService;
        this.scopeService = scopeService;
        this.releaseStateService = releaseStateService;
        this.aggregationService = aggregationService;
        this.nonconformanceReviewService = nonconformanceReviewService;
    }

    @jakarta.annotation.Resource
    private MesCorrectionBaselineGuard baselineGuard;

    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_CORRECT")
    public Long correct(MesProcessPoolPqcInspectionCorrectionCommand command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("eventId", command == null ? null : command.getEventId());
        MesWorkflowDiagnostics.reference("expectedRevisionId", command == null ? null : command.getExpectedRevisionId());

        validateCommand(command);
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        return correctInternal(command, null);
    }

    // 同一事件由订单和事件行锁串行化；首次更正没有历史版本，避免锁住其他事件的插入间隙。
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @MesWorkflowOperation("PQC_RETURN_RESUBMIT")
    public MesFrontlineReturnCorrectionService.CorrectionResult correctOwnReturned(MesProcessPoolPqcInspectionCorrectionCommand command,
                                   Long activeOrderId, Long rejectedReviewId, Long expectedRevisionId) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("eventId", command == null ? null : command.getEventId());
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);
        MesWorkflowDiagnostics.reference("rejectedReviewId", rejectedReviewId);
        MesWorkflowDiagnostics.reference("expectedRevisionId", expectedRevisionId);

        validateCommand(command);
        try {
            MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
            gxpAuditService.acquireLedgerLock();
            MesWorkflowDiagnostics.stage("LOCK_RETURN_ROUND");
            var context = ownReturnService.requireOwnReturned(command.getEventId(), activeOrderId,
                    rejectedReviewId, expectedRevisionId, command.getActorUserId(), "PQC");
            Long revisionId = correctInternal(command, context);
            MesWorkflowDiagnostics.stage("COMPLETE_RETURN");
            return ownReturnService.complete(context, revisionId, command.getActorUserId());
        } catch (PessimisticLockingFailureException failure) {
            // 让事务代理回滚整笔更正，不能自动重放签名。
            var conflict = exception(PRO_PROCESS_POOL_PQC_RETURN_LOCK_CONFLICT);
            conflict.initCause(failure);
            throw conflict;
        }
    }

    private Long correctInternal(MesProcessPoolPqcInspectionCorrectionCommand command,
                                 MesFrontlineReturnCorrectionService.ReturnContext ownReturn) {
        MesWorkflowDiagnostics.stage("LOCK_PQC_CORRECTION");
        MesProProcessPoolEventDO source = eventMapper.selectById(command.getEventId());
        if (source == null) {
            throw exception(PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS, command.getEventId());
        }
        validatePqcEvent(source);
        MesPqcInspectionTaskDO sourceTask = pqcTaskMapper.selectById(source.getFeedbackSourceId());
        validateTask(source, sourceTask);
        if (ownReturn == null) {
            scopeService.assertCanAccessEmployee(command.getActorUserId(),
                    MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC, source.getActualEmployeeId());
        }
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(sourceTask.getActiveOrderId());
        if (activeOrder == null || !Objects.equals(activeOrder.getTenantId(), sourceTask.getTenantId())
                || !Objects.equals(activeOrder.getWorkOrderId(), sourceTask.getWorkOrderId())
                || !"ACTIVE".equals(activeOrder.getActiveStatus())
                || !"ACTIVE".equals(activeOrder.getBusinessStatus())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.activeCycleRequired");
        }
        nonconformanceReviewService.ensureWorkOrderNotFrozen(sourceTask.getWorkOrderId(), "PQC检验更正");
        MesProProcessPoolEventDO event = eventMapper.selectByIdForUpdate(command.getEventId());
        if (event == null) {
            throw exception(PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS, command.getEventId());
        }
        validatePqcEvent(event);
        if (ownReturn == null) baselineGuard.requireCurrent(event, command.getExpectedRevisionId(), command.getExpectedPayloadHash());
        if (ownReturn == null) {
            scopeService.assertCanAccessEmployee(command.getActorUserId(),
                    MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC, event.getActualEmployeeId());
        } else if (!Objects.equals(ownReturn.event().getId(), event.getId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "ownReturn.eventChanged");
        }
        MesPqcInspectionTaskDO task = pqcTaskMapper.selectByIdForUpdate(event.getFeedbackSourceId());
        validateTask(event, task);
        if (!Objects.equals(task.getActiveOrderId(), activeOrder.getId())
                || !Objects.equals(task.getWorkOrderId(), sourceTask.getWorkOrderId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.cycleChanged");
        }
        if (releaseStateService.findReleasedActiveOrderIdsForUpdate(List.of(task.getActiveOrderId()))
                .contains(task.getActiveOrderId())
                || releaseStateService.isReleaseApplicationLockedForUpdate(task.getActiveOrderId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "releasedPqcInspectionForm");
        }

        // Identity pre-reads may establish an older snapshot; correction decisions require current facts.
        MesProProcessPoolPqcRecordDO record = pqcRecordMapper.selectByEventIdForUpdate(event.getId());
        if (record == null || !Objects.equals(record.getTenantId(), event.getTenantId())
                || !Objects.equals(record.getEventId(), event.getId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcRecord");
        }
        List<MesPqcInspectionPieceDetailDO> existingDetails = pieceDetailMapper.selectListByTaskIdForUpdate(task.getId());
        validateExistingDetails(task, existingDetails);
        MesPqcInspectionTaskDO originalTask = org.springframework.beans.BeanUtils.instantiateClass(MesPqcInspectionTaskDO.class);
        org.springframework.beans.BeanUtils.copyProperties(task, originalTask);
        if (ownReturn != null && command.getInspectionTotal() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "inspectionTotal");
        }
        if (command.getInspectionTotal() != null && command.getInspectionTotal() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "inspectionTotal");
        }
        if (task.getDailyProductionQuantity() != null && command.getInspectionTotal() != null
                && !command.getInspectionTotal().equals(com.alibaba.fastjson.JSON.parseObject(event.getRawPayload()).getLong("inspectionTotal"))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "分日检验更正应保留原签名的抽样基数");
        }
        if (command.getInspectionTotal() != null && !"FIRST".equals(task.getInspectionType())) {
            var sampling = samplingRecalculation.calculate(task, command.getInspectionTotal());
            var plan = new java.util.LinkedHashMap<>(MesPqcInspectionItemPlan.require(task));
            sampling.forEach((code, evidence) -> plan.put(code, evidence.inspectionQuantity()));
            task.setInspectionItemPlanJson(MesPqcInspectionItemPlan.encode(plan));
            task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(sampling));
            task.setPlannedInspectionQuantity(plan.values().stream().mapToInt(Integer::intValue).max().orElseThrow());
        }
        Map<String, MesPqcItemEquipmentOption> changedEquipment = ownReturn == null ? Map.of()
                : resolveOwnReturnedEquipmentChanges(command, task, existingDetails);
        List<MesPqcInspectionPieceDetailDO> updatedDetails = buildUpdatedDetails(command, task, existingDetails);
        if (ownReturn != null && originalTask.getDraftInspectionItemQuantityJson() != null) {
            var saved = MesPqcInspectionItemPlan.requireDraftQuantities(originalTask, MesPqcInspectionItemPlan.require(originalTask));
            var requested = updatedDetails.stream().collect(Collectors.groupingBy(
                    MesPqcInspectionPieceDetailDO::getItemCode, Collectors.summingInt(piece -> 1)));
            if (!saved.equals(requested)) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "巡检数量与已保存草稿不一致，请刷新后重新核对");
            }
        }
        for (var detail : updatedDetails) {
            var equipment = changedEquipment.get(detail.getItemCode());
            if (equipment != null) {
                detail.setSelectedEquipmentId(equipment.equipmentId());
                detail.setSelectedEquipmentCode(equipment.equipmentCode());
                detail.setSelectedEquipmentName(equipment.equipmentName());
                detail.setSelectedEquipmentNumber(equipment.equipmentNumber());
            }
        }
        String inspectionResult = resolveInspectionResult(updatedDetails);
        ObjectNode afterPayload = buildAfterPayload(event, task, command, updatedDetails, inspectionResult);
        MesProcessPoolSubmissionReviewDO previousReview = reviewMapper.selectLatestByEventIdForUpdate(event.getId());
        boolean leaderReturnedCorrection = ownReturn == null && previousReview != null
                && MesProcessPoolSubmissionReviewDO.STATUS_REJECTED.equals(previousReview.getReviewStatus());
        if (leaderReturnedCorrection && (previousReview.getId() == null || previousReview.getId() <= 0
                || !Objects.equals(previousReview.getEventId(), event.getId())
                || !Objects.equals(previousReview.getTenantId(), event.getTenantId())
                || !MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC.equals(previousReview.getLeaderType()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.rejectedLeaderRound");
        }
        // Never inherit an earlier correction's review link from the previous payload.
        afterPayload.remove("supersededReviewId");
        if (previousReview != null) {
            afterPayload.put("supersededReviewId", previousReview.getId());
        }
        boolean alreadyAggregated = MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_AGGREGATED
                .equals(record.getProcessInspectionAggregationStatus());
        if (ownReturn != null && (alreadyAggregated || previousReview == null
                || !Objects.equals(previousReview.getId(), ownReturn.review().getId()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "ownReturn.rejectedPqcRoundChanged");
        }
        if (alreadyAggregated && (previousReview == null
                || !Objects.equals(record.getProcessInspectionReviewId(), previousReview.getId())
                || !MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(previousReview.getReviewStatus())
                || !MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC.equals(previousReview.getLeaderType()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.currentReview");
        }
        List<MesProcessPoolEventRevisionFieldChangeBO> changes = buildChanges(
                event, task, command, existingDetails, updatedDetails, inspectionResult);
        if (ownReturn != null) {
            // A signed resubmission changes its review-round association even when inspection values stay unchanged.
            // Persist and audit that association explicitly; never invent inspection-value changes.
            ObjectNode beforePayload = requireObject(event.getRawPayload(), "rawPayload");
            if (changes.isEmpty()) {
                afterPayload = beforePayload.deepCopy();
                afterPayload.put("supersededReviewId", ownReturn.review().getId());
            }
            afterPayload.put("pqcResubmissionRejectedReviewId", ownReturn.review().getId());
            addChange(changes, "PQC.RESUBMISSION_REJECTED_REVIEW_ID", "PQC重新提交对应的退回轮次",
                    text(beforePayload.get("pqcResubmissionRejectedReviewId")),
                    String.valueOf(ownReturn.review().getId()));
        }
        if (changes.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_REVISION_DIFF_REQUIRED);
        }

        GxpAuditStateEnvelope before = correctionAuditState(event, originalTask, record, existingDetails, previousReview);
        String afterPayloadJson = JsonUtils.toJsonString(afterPayload);
        String signedChallenge = MesCorrectionBaselineGuard.challenge(event.getId(), baselineGuard.currentRevisionId(event.getId()), event.getRawPayload(), afterPayloadJson, command.getChangeReason());
        MesProBatchRecordExecutionFieldAuditSignatureResult signature =
                recordCorrectionSignature(command, event, afterPayloadJson);
        String signatureContentHash = verifyCorrectionSignature(command, event, afterPayloadJson, signature);
        MesWorkflowDiagnostics.stage("WRITE_PQC_REVISION");
        Long revisionId = revisionService.updatePqcInspectionRecord(
                MesProcessPoolEventRevisionUpdateReqBO.builder()
                        .eventId(event.getId())
                        .afterPayload(afterPayloadJson)
                        .changeReason(command.getChangeReason().trim())
                        .revisionSignatureId(signature.getSignatureId())
                        .revisionSignatureUserId(signature.getActorId())
                        .revisionSignatureSnapshot(JsonUtils.toJsonString(signature))
                        .modifiedByUserId(signature.getActorId())
                        .changedFields(changes)
                        .build());

        MesWorkflowDiagnostics.stage("UPDATE_PQC_RECORD");
        updateFormalPqcTables(record, task, command, updatedDetails, afterPayloadJson, inspectionResult);
        if (alreadyAggregated) {
            Long reviewId = createCorrectionReview(event, previousReview, signature, revisionId,
                    command.getChangeReason(), afterPayloadJson);
            aggregationService.refreshCorrectedPqcSubmission(event.getId(), previousReview.getId(), reviewId);
        }
        MesProProcessPoolEventDO finalEvent = eventMapper.selectByIdForUpdate(event.getId());
        MesPqcInspectionTaskDO finalTask = pqcTaskMapper.selectByIdForUpdate(task.getId());
        MesProProcessPoolPqcRecordDO finalRecord = pqcRecordMapper.selectByEventIdForUpdate(event.getId());
        MesProcessPoolSubmissionReviewDO finalReview = reviewMapper.selectLatestByEventIdForUpdate(event.getId());
        GxpAuditStateEnvelope after = correctionAuditState(finalEvent, finalTask, finalRecord,
                pieceDetailMapper.selectListByTaskIdForUpdate(task.getId()), finalReview);
        appendCorrectionAudit(command, event, task, revisionId, signature, previousReview, finalReview,
                before, after, afterPayloadJson, signatureContentHash, signedChallenge);
        if (leaderReturnedCorrection) {
            handoffService.completeLeaderPqcCorrectionAndScheduleReview(event.getId(), previousReview.getId(),
                    revisionId, command.getActorUserId());
        }
        return revisionId;
    }

    /** Change only the task association; original event, inspection time and signed revision remain traceable. */
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_ROUND_CORRECT")
    public Long correctPatrolRound(Long actor,
            cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcCorrectRoundReqVO req) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actor", actor);

        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        var sourceRead = pqcTaskMapper.selectById(req.getSourceTaskId());
        if (sourceRead == null) throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "源巡检任务不存在");
        var order = activeOrderMapper.selectByIdForUpdate(sourceRead.getActiveOrderId());
        if (order == null || !"ACTIVE".equals(order.getActiveStatus()) || !"ACTIVE".equals(order.getBusinessStatus())
                || order.getReleaseDecisionId() != null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "只能更正当前未放行订单的巡检轮次");
        }
        nonconformanceReviewService.ensurePqcSubmissionNotFrozen(order.getId(), order.getWorkOrderId(), "更正巡检轮次");
        if (releaseStateService.findReleasedActiveOrderIdsForUpdate(List.of(order.getId())).contains(order.getId())
                || releaseStateService.isReleaseApplicationLockedForUpdate(order.getId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "放行申请已锁定，禁止更正轮次");
        }
        var event = eventMapper.selectByIdForUpdate(req.getExpectedSubmittedEventId());
        if (event == null) throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "原提交已变化，请刷新");
        validatePqcEvent(event);
        var lockedTasks = pqcTaskMapper.selectListByActiveOrderIdForUpdate(order.getId());
        var source = lockedTasks.stream().filter(t -> req.getSourceTaskId().equals(t.getId())).findFirst().orElse(null);
        var target = lockedTasks.stream().filter(t -> req.getTargetTaskId().equals(t.getId())).findFirst().orElse(null);
        validateTask(event, source);
        if (!Objects.equals(source.getSubmittedContentHash(), req.getExpectedContentHash())
                || !"PATROL".equals(source.getInspectionType()) || target == null
                || !"PATROL".equals(target.getInspectionType()) || !"PENDING".equals(target.getTaskStatus())
                || target.getSubmittedEventId() != null || StrUtil.isNotBlank(target.getSubmittedContentHash())
                || Objects.equals(source.getRoundNo(), target.getRoundNo())
                || !Objects.equals(source.getRegulationVersionId(), target.getRegulationVersionId())
                || !Objects.equals(source.getQaProcessId(), target.getQaProcessId())
                || !Objects.equals(source.getWorkOrderId(), target.getWorkOrderId())
                || !Objects.equals(source.getInspectionGroupNo(), target.getInspectionGroupNo())
                || !MesPqcInspectionItemPlan.require(source).equals(MesPqcInspectionItemPlan.require(target))
                || CollUtil.isNotEmpty(pieceDetailMapper.selectListByTaskIdForUpdate(target.getId()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "目标必须是同一工序、同一检验项目及抽样数量的空白待检轮次，请刷新");
        }
        var previousReview = reviewMapper.selectLatestByEventIdForUpdate(event.getId());
        // Existing reviewed evidence keeps the established leader correction authority.
        if (previousReview != null || !Objects.equals(actor, event.getActualEmployeeId())) {
            if (!permissionApi.hasAnyRolesOrSuperAdmin(actor, "pqc_leader_permission", "pqc_packaging_leader_permission")) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "已复核或他人的巡检记录须由PQC组长更正");
            }
            scopeService.assertCanAccessEmployee(actor, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC, event.getActualEmployeeId());
        }
        var record = pqcRecordMapper.selectByEventIdForUpdate(event.getId());
        var pieces = pieceDetailMapper.selectListByTaskIdForUpdate(source.getId());
        validateExistingDetails(source, pieces);
        if (record == null) throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "原巡检正式记录缺失");
        boolean aggregated = MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_AGGREGATED
                .equals(record.getProcessInspectionAggregationStatus());
        if (aggregated && (previousReview == null || !"APPROVED".equals(previousReview.getReviewStatus())
                || !Objects.equals(previousReview.getId(), record.getProcessInspectionReviewId())
                || !"CONFIRMED".equals(source.getTaskStatus()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "原巡检复核及汇集状态不一致");
        }
        String reason = "确认将第 " + source.getRoundNo() + " 轮巡检工序移至第 " + target.getRoundNo() + " 轮";
        var command = new MesProcessPoolPqcInspectionCorrectionCommand().setActorUserId(actor).setChangeReason(reason);
        var before = correctionAuditState(event, source, record, pieces, previousReview);
        var afterPayload = requireObject(event.getRawPayload(), "rawPayload").deepCopy();
        afterPayload.put("pqcTaskId", target.getId());
        afterPayload.put("pqcSubmissionIdempotencyKey", "pqc-task-" + target.getId());
        afterPayload.put("roundNo", target.getRoundNo());
        afterPayload.put("round", target.getRoundNo());
        afterPayload.put("businessDate", target.getBusinessDate().toString());
        if (afterPayload.get("pqcDraft") instanceof ObjectNode draft) draft.put("patrolRound", target.getRoundNo());
        afterPayload.remove("supersededReviewId");
        if (previousReview != null) afterPayload.put("supersededReviewId", previousReview.getId());
        String afterJson = JsonUtils.toJsonString(afterPayload);
        String challenge = MesCorrectionBaselineGuard.challenge(event.getId(), baselineGuard.currentRevisionId(event.getId()), event.getRawPayload(), afterJson, reason);
        MesWorkflowDiagnostics.stage("CREATE_SIGNATURE");
        var signature = signatureService.recordPqcPatrolRoundSignature(reason, challenge, req.getSignaturePassword());
        String signatureHash = verifyCorrectionSignature(command, event, afterJson, signature, MesProBatchRecordExecutionSignatureService.ACTION_PQC_PATROL_ROUND_CORRECTION);
        List<MesProcessPoolEventRevisionFieldChangeBO> changes = new ArrayList<>();
        addChange(changes, "PQC.PATROL_ROUND", "巡检轮次（工序）", source.getRoundNo().toString(), target.getRoundNo().toString());
        addChange(changes, "PQC.TASK_ID", "巡检任务归属", source.getId().toString(), target.getId().toString());
        Long revisionId = revisionService.updatePqcInspectionRecord(MesProcessPoolEventRevisionUpdateReqBO.builder()
                .eventId(event.getId()).afterPayload(afterJson).changeReason(reason.trim())
                .revisionSignatureId(signature.getSignatureId()).revisionSignatureUserId(signature.getActorId())
                .revisionSignatureSnapshot(JsonUtils.toJsonString(signature)).modifiedByUserId(actor).changedFields(changes).build());
        if (eventMapper.updateById(new MesProProcessPoolEventDO().setId(event.getId())
                .setFeedbackSourceId(target.getId()).setRecordbookSourceId(target.getId())
                .setEventIdempotencyKey("pqc-task-" + target.getId())) != 1
                || pqcRecordMapper.updateById(new MesProProcessPoolPqcRecordDO().setId(record.getId()).setRawPayload(afterJson)) != 1) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "巡检归属更正写入失败");
        }
        for (var piece : pieces) {
            if (pieceDetailMapper.updateById(new MesPqcInspectionPieceDetailDO().setId(piece.getId()).setTaskId(target.getId())) != 1)
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "巡检逐支记录迁移失败");
        }
        if (pqcTaskMapper.updateById(new MesPqcInspectionTaskDO().setId(target.getId())
                .setTaskStatus(source.getTaskStatus()).setActualInspectionQuantity(source.getActualInspectionQuantity())
                .setSubmittedEventId(event.getId()).setSubmittedContentHash(
                        MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(afterJson))) != 1
                || pqcTaskMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .eq(MesPqcInspectionTaskDO::getId, source.getId()).set(MesPqcInspectionTaskDO::getTaskStatus, "PENDING")
                .set(MesPqcInspectionTaskDO::getActualInspectionQuantity, 0).set(MesPqcInspectionTaskDO::getSubmittedEventId, null)
                .set(MesPqcInspectionTaskDO::getSubmittedContentHash, null)) != 1) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "巡检任务更正失败");
        }
        if (aggregated) {
            Long reviewId = createCorrectionReview(event, previousReview, signature, revisionId, reason, afterJson);
            aggregationService.refreshCorrectedPqcSubmission(event.getId(), previousReview.getId(), reviewId);
        }
        var finalEvent = eventMapper.selectByIdForUpdate(event.getId());
        var finalTask = pqcTaskMapper.selectByIdForUpdate(target.getId());
        var finalRecord = pqcRecordMapper.selectByEventIdForUpdate(event.getId());
        var finalReview = reviewMapper.selectLatestByEventIdForUpdate(event.getId());
        var after = correctionAuditState(finalEvent, finalTask, finalRecord,
                pieceDetailMapper.selectListByTaskIdForUpdate(target.getId()), finalReview);
        appendCorrectionAudit(command, finalEvent, finalTask, revisionId, signature, previousReview, finalReview,
                before, after, afterJson, signatureHash, challenge);
        if (previousReview != null && "REJECTED".equals(previousReview.getReviewStatus())) {
            handoffService.completeLeaderPqcCorrectionAndScheduleReview(event.getId(), previousReview.getId(), revisionId, actor);
        }
        return revisionId;
    }

    private void appendCorrectionAudit(MesProcessPoolPqcInspectionCorrectionCommand command,
                                       MesProProcessPoolEventDO event, MesPqcInspectionTaskDO task,
                                       Long revisionId, MesProBatchRecordExecutionFieldAuditSignatureResult signature,
                                       MesProcessPoolSubmissionReviewDO previous, MesProcessPoolSubmissionReviewDO current,
                                       GxpAuditStateEnvelope before, GxpAuditStateEnvelope after,
                                       String signedPayload, String signatureContentHash, String challenge) {
        if (revisionId == null || revisionId <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.revisionId");
        }
        List<GxpAuditRelation> links = new ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "PROCESS_POOL_EVENT", event.getId().toString(), null, null));
        links.add(new GxpAuditRelation("SOURCE", "PQC_INSPECTION_TASK", task.getId().toString(), null, null));
        links.add(new GxpAuditRelation("SOURCE", "ACTIVE_ORDER", task.getActiveOrderId().toString(), null, null));
        links.add(new GxpAuditRelation("SOURCE", "WORK_ORDER", task.getWorkOrderId().toString(), null, null));
        links.add(new GxpAuditRelation("REVISION", "REVISION", revisionId.toString(), null, null));
        links.add(new GxpAuditRelation("SIGNATURE", "SIGNATURE", signature.getSignatureId().toString(), null, null));
        if (previous != null) links.add(new GxpAuditRelation("PREVIOUS_REVIEW", "PQC_REVIEW",
                previous.getId().toString(), null, null));
        if (current != null && (previous == null || !Objects.equals(previous.getId(), current.getId()))) {
            links.add(new GxpAuditRelation("CORRECTION_REVIEW", "PQC_REVIEW", current.getId().toString(), null, null));
        }
        String operation = "mes.pqc-inspection.correct";
        ObjectNode identity = auditObject("tenantId", event.getTenantId(), "operationId", operation,
                "identity", List.of(event.getId().toString(), revisionId.toString()));
        gxpAuditService.append(GxpAuditCommand.builder().eventSchemaVersion(2).operationId(operation)
                .subjectId("MES_PROCESS_POOL_EVENT:" + event.getId()).subjectVersion(after.getObjectVersion())
                .beforeState(before).afterState(after).reasonSource("USER")
                .reasonCode("MES_PQC_INSPECTION_CORRECT").reason(command.getChangeReason().trim())
                .idempotencyKey("GXP2:" + MesProBatchRecordExecutionFieldAuditHasher.sha256(canonicalAudit(identity)))
                .requestId("MES-PQC-CORRECTION:" + revisionId).resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD").sourceLocator(MesProcessPoolPqcInspectionCorrectionService.class.getName() + "#correct")
                .signatureRecordId(signature.getSignatureId().toString()).signatureContentHash(signatureContentHash).links(links)
                .evidences(List.of(new GxpAuditEvidence("SIGNATURE", signature.getSignatureId().toString(),
                                null, signatureContentHash, "PQC_INSPECTION_CORRECTION"),
                        // The challenge binds the signed request; it is not the signature record content hash.
                        new GxpAuditEvidence("SIGNATURE_CHALLENGE", signature.getSignatureId().toString(),
                                null, challenge, "SIGNED_CORRECTION_REQUEST_V3"),
                        new GxpAuditEvidence("REVISION", revisionId.toString(), null,
                                MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(signedPayload), "CORRECTED_PAYLOAD")))
                .build());
    }

    private String verifyCorrectionSignature(MesProcessPoolPqcInspectionCorrectionCommand command,
                                            MesProProcessPoolEventDO event, String payload,
                                            MesProBatchRecordExecutionFieldAuditSignatureResult signature) {
        return verifyCorrectionSignature(command, event, payload, signature, MesProBatchRecordExecutionSignatureService.ACTION_FIELD_CHANGE);
    }

    private String verifyCorrectionSignature(MesProcessPoolPqcInspectionCorrectionCommand command,
                                            MesProProcessPoolEventDO event, String payload,
                                            MesProBatchRecordExecutionFieldAuditSignatureResult signature, String action) {
        if (signature == null || signature.getSignatureId() == null || signature.getSignedAt() == null
                || !Objects.equals(command.getActorUserId(), signature.getActorId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "correctionSignature.actor");
        }
        if (!Objects.equals(event.getTenantId(),
                cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "correctionSignature.tenant");
        }
        ElectronicSignatureQueryService.Inspection inspection;
        try {
            inspection = electronicSignatureQueryService.inspect(signature.getSignatureId());
        } catch (ServiceException ex) {
            if (!ESIGN_COMMAND_INVALID.getCode().equals(ex.getCode())) throw ex;
            var failure = exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "correctionSignature.binding");
            failure.initCause(ex);
            throw failure;
        }
        var evidence = inspection.evidence();
        String challenge = MesCorrectionBaselineGuard.challenge(event.getId(), baselineGuard.currentRevisionId(event.getId()), event.getRawPayload(), payload, command.getChangeReason());
        String subject = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter
                .encodeSubjectId(0L, action,
                        null, null, null, null, null, null, null, null, null, null, null, null, null, null, challenge);
        if (evidence == null || !Objects.equals(signature.getSignatureId(), evidence.id())
                || !Objects.equals(command.getActorUserId(), evidence.actorId())
                || !"MES".equals(evidence.moduleCode()) || !action.equals(evidence.actionCode())
                || !"MES_BATCH_RECORD".equals(evidence.subjectType()) || !subject.equals(evidence.subjectId())
                || !MesProBatchRecordExecutionFieldAuditHasher.sha256(subject).equals(evidence.subjectVersion())
                || !command.getChangeReason().trim().equals(evidence.reason())
                || StrUtil.isBlank(evidence.contentHash()) || StrUtil.isBlank(evidence.evidenceHash())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "correctionSignature.binding");
        }
        var verified = inspection.verification();
        var expected = new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter()
                .loadAndAuthorize(new cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand(
                        command.getActorUserId(), "MES", action, "MES_BATCH_RECORD", subject,
                        evidence.subjectVersion(), command.getChangeReason().trim()));
        if (verified == null || !Objects.equals(signature.getSignatureId(), verified.signatureId())
                || !"VALID".equals(verified.verificationStatus())
                || !evidence.contentHash().equals(verified.storedContentHash())
                || !evidence.contentHash().equals(verified.calculatedContentHash())
                || !evidence.evidenceHash().equals(verified.storedEvidenceHash())
                || !evidence.evidenceHash().equals(verified.calculatedEvidenceHash())
                || !JsonUtils.parseTree(expected.canonicalContentJson()).equals(evidence.businessContent())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "correctionSignature.content");
        }
        return evidence.contentHash();
    }

    private GxpAuditStateEnvelope correctionAuditState(MesProProcessPoolEventDO event, MesPqcInspectionTaskDO task,
                                                      MesProProcessPoolPqcRecordDO record,
                                                      List<MesPqcInspectionPieceDetailDO> pieces,
                                                      MesProcessPoolSubmissionReviewDO review) {
        if (event == null || task == null || record == null || pieces == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.auditFacts");
        }
        ObjectNode payload = requireObject(event.getRawPayload(), "pqcInspectionCorrection.auditPayload");
        ObjectNode data = auditObject("eventId", event.getId(), "submittedEventId", event.getId(),
                "tenantId", event.getTenantId(), "taskId", task.getId(), "pqcTaskId", task.getId(),
                "recordId", record.getId(), "activeOrderId", task.getActiveOrderId(), "workOrderId", task.getWorkOrderId(),
                "routeId", task.getRouteId(), "routeVersionId", task.getRouteVersionId(),
                "routeProcessId", task.getRouteProcessId(), "processId", task.getProcessId(),
                "regulationVersionId", task.getRegulationVersionId(), "qaProcessId", task.getQaProcessId(),
                "inspectionType", task.getInspectionType(), "shiftCode", task.getShiftCode(), "roundNo", task.getRoundNo(),
                "actualEmployeeId", event.getActualEmployeeId(), "actualInspectionQuantity", task.getActualInspectionQuantity(),
                "scrapQuantity", payload.get("scrapQuantity"), "inspectionResult", record.getInspectionResult(),
                "aggregationStatus", record.getProcessInspectionAggregationStatus(),
                "currentReviewId", review == null ? null : review.getId(),
                "aggregationReviewId", record.getProcessInspectionReviewId(),
                "submissionSignatureId", event.getSignatureId(), "submissionSignatureUserId", event.getSignatureUserId());
        data.set("review", review == null ? com.fasterxml.jackson.databind.node.NullNode.instance : auditObject(
                "reviewId", review.getId(), "reviewStatus", review.getReviewStatus(), "reason", review.getReviewRemark(),
                "signatureId", review.getReviewSignatureId(), "signatureUserId", review.getReviewSignatureUserId()));
        ArrayNode pieceRows = data.putArray("pieces");
        pieces.stream().sorted(java.util.Comparator.comparing(MesPqcInspectionPieceDetailDO::getSampleNo)
                .thenComparing(MesPqcInspectionPieceDetailDO::getItemCode)).forEach(p -> pieceRows.add(auditObject(
                "id", p.getId(), "taskId", p.getTaskId(), "sampleNo", p.getSampleNo(), "itemCode", p.getItemCode(),
                "itemName", p.getItemName(), "inspectionMethod", p.getInspectionMethod(), "standardText", p.getStandardText(),
                "resultType", p.getResultType(), "itemResult", p.getItemResult(), "measuredValue", p.getMeasuredValue(),
                "judgement", p.getJudgement(), "standardLowerLimit", p.getStandardLowerLimit(),
                "standardUpperLimit", p.getStandardUpperLimit(), "standardPrecision", p.getStandardPrecision(),
                "standardUnit", p.getStandardUnit(), "selectedEquipmentId", p.getSelectedEquipmentId(),
                "selectedEquipmentCode", p.getSelectedEquipmentCode(), "selectedEquipmentName", p.getSelectedEquipmentName(),
                "selectedEquipmentNumber", p.getSelectedEquipmentNumber())));
        ArrayNode aggregateRows = data.putArray("aggregateRows");
        // Current-read collection: the earlier identity read may have established an RR snapshot.
        aggregateDetailMapper.selectListByActiveOrderIdForUpdate(task.getActiveOrderId()).stream()
                .filter(row -> Objects.equals(event.getId(), row.getEventId()))
                .forEach(row -> aggregateRows.add(auditObject("id", row.getId(), "eventId", row.getEventId(),
                        "reviewId", row.getReviewId(), "sourcePqcRecordId", row.getSourcePqcRecordId(),
                        "sourcePieceDetailId", row.getSourcePieceDetailId(), "pqcTaskId", row.getPqcTaskId(),
                        "activeOrderId", row.getActiveOrderId(), "workOrderId", row.getWorkOrderId(),
                        "routeId", row.getRouteId(), "routeVersionId", row.getRouteVersionId(),
                        "routeProcessId", row.getRouteProcessId(), "processId", row.getProcessId(),
                        "regulationVersionId", row.getRegulationVersionId(), "inspectionType", row.getInspectionType(),
                        "shiftCode", row.getShiftCode(), "roundNo", row.getRoundNo(),
                        "actualInspectionQuantity", row.getActualInspectionQuantity(), "sampleNo", row.getSampleNo(),
                        "itemCode", row.getItemCode(), "itemName", row.getItemName(), "inspectionMethod", row.getInspectionMethod(),
                        "standardText", row.getStandardText(), "resultType", row.getResultType(),
                        "itemResult", row.getItemResult(), "measuredValue", row.getMeasuredValue(), "judgement", row.getJudgement(),
                        "standardLowerLimit", row.getStandardLowerLimit(), "standardUpperLimit", row.getStandardUpperLimit(),
                        "standardPrecision", row.getStandardPrecision(), "standardUnit", row.getStandardUnit(),
                        "selectedEquipmentId", row.getSelectedEquipmentId(), "selectedEquipmentCode", row.getSelectedEquipmentCode(),
                        "selectedEquipmentName", row.getSelectedEquipmentName(), "selectedEquipmentNumber", row.getSelectedEquipmentNumber())));
        String json = canonicalAudit(data);
        return GxpAuditStateEnvelope.builder().state("PRESENT").canonicalJson(json)
                .objectVersion("sha256:" + MesProBatchRecordExecutionFieldAuditHasher.sha256(json)).build();
    }

    private static ObjectNode auditObject(Object... fields) {
        ObjectNode node = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        for (int i = 0; i < fields.length; i += 2) {
            Object value = fields[i + 1];
            String key = (String) fields[i];
            if (value == null) node.putNull(key);
            else if (value instanceof JsonNode json) node.set(key, normalizeAudit(json));
            else if (value instanceof List<?> list) {
                ArrayNode array = node.putArray(key);
                list.forEach(item -> array.add(item.toString()));
            } else if (value instanceof BigDecimal number) node.put(key, number.stripTrailingZeros().toPlainString());
            else node.put(key, value.toString());
        }
        return node;
    }

    private static JsonNode normalizeAudit(JsonNode node) {
        if (node.isObject()) {
            ObjectNode sorted = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
            java.util.TreeSet<String> keys = new java.util.TreeSet<>();
            node.fieldNames().forEachRemaining(keys::add);
            keys.forEach(key -> sorted.set(key, normalizeAudit(node.get(key))));
            return sorted;
        }
        if (node.isArray()) {
            ArrayNode array = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
            node.forEach(value -> array.add(normalizeAudit(value)));
            return array;
        }
        if (node.isNumber()) return com.fasterxml.jackson.databind.node.TextNode.valueOf(
                node.decimalValue().stripTrailingZeros().toPlainString());
        return node;
    }

    private static String canonicalAudit(JsonNode node) {
        return JsonUtils.toJsonString(normalizeAudit(node));
    }

    private Long createCorrectionReview(MesProProcessPoolEventDO event,
                                        MesProcessPoolSubmissionReviewDO previousReview,
                                        MesProBatchRecordExecutionFieldAuditSignatureResult signature,
                                        Long revisionId, String reason, String afterPayloadJson) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("actionType", "PQC_INSPECTION_CORRECTION");
        evidence.put("processPoolEventId", event.getId());
        evidence.put("revisionId", revisionId);
        evidence.put("supersededReviewId", previousReview.getId());
        evidence.put("signatureId", signature.getSignatureId());
        evidence.put("actorId", signature.getActorId());
        evidence.put("payloadHash", MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(afterPayloadJson));
        evidence.put("signature", signature);
        MesProcessPoolSubmissionReviewDO review = MesProcessPoolSubmissionReviewDO.builder()
                .eventId(event.getId()).leaderUserId(signature.getActorId())
                .leaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC)
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                .reviewRemark(reason.trim()).reviewedAt(signature.getSignedAt())
                .reviewSignatureId(signature.getSignatureId()).reviewSignatureUserId(signature.getActorId())
                .reviewSignatureSnapshotJson(JsonUtils.toJsonString(evidence)).build();
        review.setTenantId(event.getTenantId());
        if (reviewMapper.insert(review) != 1 || review.getId() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.reviewInsert");
        }
        return review.getId();
    }

    private void validateCommand(MesProcessPoolPqcInspectionCorrectionCommand command) {
        if (command == null || command.getEventId() == null || command.getEventId() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "eventId");
        }
        if (command.getActorUserId() == null || command.getActorUserId() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "actorUserId");
        }
        if (command.getActualInspectionQuantity() == null || command.getActualInspectionQuantity() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "actualInspectionQuantity");
        }
        if (command.getScrapQuantity() == null) {
            throw exception(PRO_PQC_SCRAP_QUANTITY_REQUIRED);
        }
        if (command.getScrapQuantity() < 0) {
            throw exception(PRO_PQC_SCRAP_QUANTITY_NEGATIVE, command.getScrapQuantity());
        }
        if (command.getScrapQuantity() > command.getActualInspectionQuantity()) {
            throw exception(PRO_PQC_SCRAP_QUANTITY_EXCEEDS_ACTUAL,
                    command.getScrapQuantity(), command.getActualInspectionQuantity());
        }
        if (CollUtil.isEmpty(command.getItemResults())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "itemResults");
        }
        if (StrUtil.isBlank(command.getChangeReason())) {
            throw exception(PRO_PROCESS_POOL_REVISION_CHANGE_REASON_REQUIRED);
        }
        if (StrUtil.isBlank(command.getSignaturePassword())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "signaturePassword");
        }
    }

    private void validatePqcEvent(MesProProcessPoolEventDO event) {
        if (!MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                || !PQC_INSPECTION_TASK_SOURCE_TYPE.equals(event.getFeedbackSourceType())
                || !PQC_INSPECTION_TASK_SOURCE_TYPE.equals(event.getRecordbookSourceType())
                || event.getFeedbackSourceId() == null
                || !Objects.equals(event.getFeedbackSourceId(), event.getRecordbookSourceId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionEvent");
        }
    }

    private void validateTask(MesProProcessPoolEventDO event, MesPqcInspectionTaskDO task) {
        if (task == null
                || task.getActiveOrderId() == null
                || task.getWorkOrderId() == null
                || !Objects.equals(event.getTenantId(), task.getTenantId())
                || !Objects.equals(event.getFeedbackSourceId(), task.getId())
                || !Objects.equals(event.getWorkOrderId(), task.getWorkOrderId())
                || !Objects.equals(event.getRouteId(), task.getRouteId())
                || task.getRouteProcessId() != null || task.getProcessId() != null
                || event.getRouteProcessId() != null || event.getProcessId() != null
                || task.getQaProcessId() == null || task.getQaProcessId() <= 0
                || !Objects.equals(event.getQaProcessId(), task.getQaProcessId())
                || !Objects.equals(event.getId(), task.getSubmittedEventId())
                || !(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                || MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionTask");
        }
    }

    private void validateExistingDetails(MesPqcInspectionTaskDO task, List<MesPqcInspectionPieceDetailDO> details) {
        if (CollUtil.isEmpty(details)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionPieceDetails");
        }
        for (MesPqcInspectionPieceDetailDO detail : details) {
            if (detail == null || detail.getId() == null || !Objects.equals(task.getTenantId(), detail.getTenantId())
                    || !Objects.equals(task.getId(), detail.getTaskId()) || detail.getSampleNo() == null
                    || StrUtil.isBlank(detail.getItemCode()) || StrUtil.isBlank(detail.getMeasuredValue())) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionPieceDetails");
            }
        }
    }

    private Map<String, MesPqcItemEquipmentOption> resolveOwnReturnedEquipmentChanges(
            MesProcessPoolPqcInspectionCorrectionCommand command, MesPqcInspectionTaskDO task,
            List<MesPqcInspectionPieceDetailDO> details) {
        Map<String, MesPqcItemEquipmentOption> changes = new LinkedHashMap<>();
        Map<String, List<MesPqcItemEquipmentOption>> options = null;
        for (var requested : command.getItemResults()) {
            var original = details.stream().filter(d -> Objects.equals(d.getItemCode(), requested.getItemCode()))
                    .findFirst().orElseThrow(() -> exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "itemResults.itemCode"));
            String equipmentNumber = StrUtil.trimToNull(requested.getSelectedEquipmentNumber());
            if (Objects.equals(original.getSelectedEquipmentId(), requested.getSelectedEquipmentId())
                    && Objects.equals(StrUtil.trimToNull(original.getSelectedEquipmentNumber()), equipmentNumber)) {
                continue;
            }
            // Like the original form, an empty selection explicitly clears all equipment snapshot fields.
            if (requested.getSelectedEquipmentId() == null && equipmentNumber == null) {
                changes.put(requested.getItemCode(), new MesPqcItemEquipmentOption(
                        requested.getItemCode(), null, null, null, null, false, Integer.MAX_VALUE));
                continue;
            }
            if (equipmentNumber == null || equipmentNumber.length() > 64) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                        "检验项目「" + requested.getItemCode() + "」请填写不超过64字的设备编号");
            }
            if (options == null) {
                options = itemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                        task.getDccProjectCodeId(), task.getRegulationVersionId(), MesPqcInspectionItemPlan.require(task).keySet());
            }
            var itemOptions = options.getOrDefault(requested.getItemCode(), List.of());
            if (requested.getSelectedEquipmentId() == null && equipmentNumber != null
                    && equipmentNumber.length() <= 64 && !itemOptions.isEmpty()) {
                changes.put(requested.getItemCode(), new MesPqcItemEquipmentOption(
                        requested.getItemCode(), null, null, null, equipmentNumber, false, Integer.MAX_VALUE));
                continue;
            }
            var selected = itemOptions.stream()
                    .filter(option -> Objects.equals(option.equipmentId(), requested.getSelectedEquipmentId())
                            && Objects.equals(option.equipmentNumber(), requested.getSelectedEquipmentNumber()))
                    .findFirst().orElseThrow(() -> exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                            "检验项目「" + requested.getItemCode() + "」请选择当前配置中的设备，或填写不超过64字的其他设备"));
            changes.put(requested.getItemCode(), selected);
        }
        return changes;
    }

    private List<MesPqcInspectionPieceDetailDO> buildUpdatedDetails(
            MesProcessPoolPqcInspectionCorrectionCommand command,
            MesPqcInspectionTaskDO task,
            List<MesPqcInspectionPieceDetailDO> existingDetails) {
        Map<String, List<MesPqcInspectionPieceDetailDO>> existingByItem = existingDetails.stream()
                .collect(Collectors.groupingBy(MesPqcInspectionPieceDetailDO::getItemCode,
                        LinkedHashMap::new, Collectors.toList()));
        Map<String, MesProcessPoolPqcInspectionCorrectionCommand.ItemResultCommand> requestedByItem =
                command.getItemResults().stream()
                        .collect(Collectors.toMap(
                                item -> normalizeItemCode(item.getItemCode()),
                                Function.identity(),
                                (left, right) -> {
                                    throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "itemResults.itemCode");
                                },
                                LinkedHashMap::new));
        if (!existingByItem.keySet().equals(requestedByItem.keySet())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "itemResults.itemCode");
        }
        if (!MesPqcInspectionItemPlan.require(task).keySet().equals(existingByItem.keySet())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "frozenInspectionItemPlan");
        }
        List<MesPqcInspectionPieceDetailDO> updated = new ArrayList<>();
        for (Map.Entry<String, List<MesPqcInspectionPieceDetailDO>> entry : existingByItem.entrySet()) {
            MesProcessPoolPqcInspectionCorrectionCommand.ItemResultCommand requested = requestedByItem.get(entry.getKey());
            List<String> values = requested.getSampleValues();
            int plannedQuantity = MesPqcInspectionItemPlan.require(task).get(entry.getKey());
            if (values == null || values.size() < plannedQuantity) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "itemResults.sampleValues");
            }
            MesPqcInspectionPieceDetailDO template = entry.getValue().get(0);
            for (int i = 0; i < values.size(); i += 1) {
                String measuredValue = Objects.toString(values.get(i), "").trim();
                if (StrUtil.isBlank(measuredValue)) {
                    throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "itemResults.sampleValues");
                }
                MesPqcInspectionPieceDetailDO detail = copyDetailTemplate(template, task, i + 1, measuredValue);
                detail.setSelectedEquipmentId(requested.getSelectedEquipmentId() == null
                        ? template.getSelectedEquipmentId() : requested.getSelectedEquipmentId());
                detail.setSelectedEquipmentNumber(StrUtil.blankToDefault(
                        requested.getSelectedEquipmentNumber(), template.getSelectedEquipmentNumber()));
                detail.setJudgement(resolvePieceJudgement(detail, measuredValue));
                updated.add(detail);
            }
        }
        Map<String, Integer> actualQuantities = updated.stream().collect(Collectors.groupingBy(
                MesPqcInspectionPieceDetailDO::getItemCode, Collectors.summingInt(detail -> 1)));
        if (!MesPqcInspectionItemPlan.matchesActualQuantities(task, actualQuantities, command.getActualInspectionQuantity())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "actualInspectionQuantity");
        }
        return updated;
    }

    private MesPqcInspectionPieceDetailDO copyDetailTemplate(MesPqcInspectionPieceDetailDO template,
                                                            MesPqcInspectionTaskDO task,
                                                            int sampleNo,
                                                            String measuredValue) {
        MesPqcInspectionPieceDetailDO detail = MesPqcInspectionPieceDetailDO.builder()
                .taskId(task.getId())
                .sampleNo(sampleNo)
                .itemCode(template.getItemCode())
                .itemName(template.getItemName())
                .inspectionMethod(template.getInspectionMethod())
                .standardText(template.getStandardText())
                .selectedEquipmentId(template.getSelectedEquipmentId())
                .selectedEquipmentCode(template.getSelectedEquipmentCode())
                .selectedEquipmentName(template.getSelectedEquipmentName())
                .selectedEquipmentNumber(template.getSelectedEquipmentNumber())
                .standardLowerLimit(template.getStandardLowerLimit())
                .standardUpperLimit(template.getStandardUpperLimit())
                .standardUnit(template.getStandardUnit())
                .standardPrecision(template.getStandardPrecision())
                .resultType(template.getResultType())
                .itemResult(measuredValue)
                .measuredValue(measuredValue)
                .build();
        detail.setTenantId(task.getTenantId());
        return detail;
    }

    private ObjectNode buildAfterPayload(MesProProcessPoolEventDO event,
                                         MesPqcInspectionTaskDO task,
                                         MesProcessPoolPqcInspectionCorrectionCommand command,
                                         List<MesPqcInspectionPieceDetailDO> details,
                                         String inspectionResult) {
        ObjectNode payload = requireObject(event.getRawPayload(), "rawPayload").deepCopy();
        payload.put("activeOrderId", task.getActiveOrderId());
        payload.put("pqcTaskId", task.getId());
        if (command.getInspectionTotal() != null) payload.put("inspectionTotal", command.getInspectionTotal());
        payload.put("actualInspectionQuantity", command.getActualInspectionQuantity());
        payload.set("inspectionItemPlan", JsonUtils.getObjectMapper().valueToTree(MesPqcInspectionItemPlan.require(task)));
        payload.set("inspectionSamplingPlan", JsonUtils.getObjectMapper().valueToTree(MesPqcInspectionItemPlan.requireSampling(task)));
        payload.put("inspectionQuantity", command.getActualInspectionQuantity());
        payload.put("scrapQuantity", command.getScrapQuantity());
        payload.put("inspectionResult", inspectionResult);
        payload.remove("nonconformanceDescription");
        payload.remove("defectDescription");
        JsonNode pqcDraft = payload.get("pqcDraft");
        if (pqcDraft instanceof ObjectNode) {
            ((ObjectNode) pqcDraft).remove("defectDescription");
            ((ObjectNode) pqcDraft).remove("nonconformanceDescription");
        }
        payload.set("pqcItemDetails", buildPqcItemDetailsSnapshot(details));
        payload.put("pieceDetailCount", details.size());
        return payload;
    }

    private ArrayNode buildPqcItemDetailsSnapshot(List<MesPqcInspectionPieceDetailDO> details) {
        Map<String, ObjectNode> snapshotByItem = new LinkedHashMap<>();
        for (MesPqcInspectionPieceDetailDO detail : details) {
            ObjectNode item = snapshotByItem.computeIfAbsent(detail.getItemCode(), key -> {
                ObjectNode value = JsonUtils.getObjectMapper().createObjectNode();
                value.put("itemCode", detail.getItemCode());
                putNullable(value, "itemName", detail.getItemName());
                putNullable(value, "selectedEquipmentId", detail.getSelectedEquipmentId());
                putNullable(value, "selectedEquipmentCode", detail.getSelectedEquipmentCode());
                putNullable(value, "selectedEquipmentName", detail.getSelectedEquipmentName());
                putNullable(value, "selectedEquipmentNumber", detail.getSelectedEquipmentNumber());
                putNullable(value, "standardText", detail.getStandardText());
                putNullable(value, "standardLowerLimit", detail.getStandardLowerLimit());
                putNullable(value, "standardUpperLimit", detail.getStandardUpperLimit());
                putNullable(value, "standardUnit", detail.getStandardUnit());
                putNullable(value, "standardPrecision", detail.getStandardPrecision());
                putNullable(value, "inspectionMethod", detail.getInspectionMethod());
                putNullable(value, "resultType", detail.getResultType());
                value.set("sampleValues", JsonUtils.getObjectMapper().createArrayNode());
                putNullable(value, "judgement", detail.getJudgement());
                return value;
            });
            if (MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(detail.getJudgement())) {
                item.put("judgement", MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
            }
            ((ArrayNode) item.get("sampleValues")).add(detail.getMeasuredValue());
        }
        ArrayNode array = JsonUtils.getObjectMapper().createArrayNode();
        snapshotByItem.values().forEach(array::add);
        return array;
    }

    private List<MesProcessPoolEventRevisionFieldChangeBO> buildChanges(
            MesProProcessPoolEventDO event,
            MesPqcInspectionTaskDO task,
            MesProcessPoolPqcInspectionCorrectionCommand command,
            List<MesPqcInspectionPieceDetailDO> beforeDetails,
            List<MesPqcInspectionPieceDetailDO> afterDetails,
            String afterInspectionResult) {
        List<MesProcessPoolEventRevisionFieldChangeBO> changes = new ArrayList<>();
        ObjectNode beforePayload = requireObject(event.getRawPayload(), "rawPayload");
        if (command.getInspectionTotal() != null) addChange(changes, "PQC.INSPECTION_TOTAL", "PQC检验总数",
                text(beforePayload.get("inspectionTotal")), String.valueOf(command.getInspectionTotal()));
        addChange(changes, "PQC.ACTUAL_INSPECTION_QUANTITY", "PQC检验数量",
                String.valueOf(task.getActualInspectionQuantity()),
                String.valueOf(command.getActualInspectionQuantity()));
        addChange(changes, "PQC.SCRAP_QUANTITY", "PQC损耗数量",
                text(beforePayload.get("scrapQuantity")), String.valueOf(command.getScrapQuantity()));
        addChange(changes, "PQC.INSPECTION_RESULT", "PQC判定结果",
                text(beforePayload.get("inspectionResult")), afterInspectionResult);

        Map<String, String> beforeSamples = sampleTextByItem(beforeDetails);
        Map<String, String> afterSamples = sampleTextByItem(afterDetails);
        Set<String> itemCodes = new LinkedHashSet<>(beforeSamples.keySet());
        itemCodes.addAll(afterSamples.keySet());
        for (String itemCode : itemCodes) {
            addChange(changes, "PQC.ITEM." + itemCode, "PQC项目：" + itemCode,
                    beforeSamples.get(itemCode), afterSamples.get(itemCode));
        }
        for (var before : beforeDetails.stream().collect(Collectors.toMap(
                MesPqcInspectionPieceDetailDO::getItemCode, Function.identity(), (left, right) -> left)).values()) {
            var after = afterDetails.stream().filter(d -> Objects.equals(d.getItemCode(), before.getItemCode()))
                    .findFirst().orElseThrow();
            addChange(changes, "PQC.EQUIPMENT." + before.getItemCode(), "PQC检验设备：" + before.getItemName(),
                    JsonUtils.toJsonString(java.util.Arrays.asList(before.getSelectedEquipmentId(), before.getSelectedEquipmentCode(),
                            before.getSelectedEquipmentName(), before.getSelectedEquipmentNumber())),
                    JsonUtils.toJsonString(java.util.Arrays.asList(after.getSelectedEquipmentId(), after.getSelectedEquipmentCode(),
                            after.getSelectedEquipmentName(), after.getSelectedEquipmentNumber())));
        }
        return changes;
    }

    private Map<String, String> sampleTextByItem(List<MesPqcInspectionPieceDetailDO> details) {
        return details.stream().collect(Collectors.groupingBy(MesPqcInspectionPieceDetailDO::getItemCode,
                LinkedHashMap::new,
                Collectors.mapping(MesPqcInspectionPieceDetailDO::getMeasuredValue, Collectors.joining(","))));
    }

    private void addChange(List<MesProcessPoolEventRevisionFieldChangeBO> changes, String code, String name,
                           String before, String after) {
        String beforeValue = StrUtil.blankToDefault(before, "");
        String afterValue = StrUtil.blankToDefault(after, "");
        if (Objects.equals(beforeValue, afterValue)) {
            return;
        }
        changes.add(MesProcessPoolEventRevisionFieldChangeBO.builder()
                .fieldCode(code)
                .fieldName(name)
                .beforeValue(beforeValue)
                .afterValue(afterValue)
                .affectsQuantityFragment(false)
                .originalField(MesProcessPoolFragmentOriginalField.QUALITY_STATUS)
                .build());
    }

    private MesProBatchRecordExecutionFieldAuditSignatureResult recordCorrectionSignature(
            MesProcessPoolPqcInspectionCorrectionCommand command, MesProProcessPoolEventDO event, String afterPayloadJson) {
        String challengeHash = MesCorrectionBaselineGuard.challenge(event.getId(), baselineGuard.currentRevisionId(event.getId()), event.getRawPayload(), afterPayloadJson, command.getChangeReason());
        MesProBatchRecordExecutionFieldAuditSignatureResult signature =
                signatureService.recordFieldChangeSignature(
                        new MesProBatchRecordExecutionFieldAuditSignatureCommand()
                                .setExecutionId(0L)
                                .setPassword(command.getSignaturePassword())
                                .setReasonCategory("PQC_INSPECTION_CORRECTION")
                                .setReasonText(command.getChangeReason().trim())
                                .setSignatureChallengeHash(challengeHash));
        if (signature == null || signature.getSignatureId() == null || signature.getSignatureId() <= 0
                || signature.getSignedAt() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionCorrection.signature");
        }
        if (!Objects.equals(signature.getActorId(), command.getActorUserId())) {
            throw exception(PRO_PROCESS_POOL_SIGNATURE_EMPLOYEE_MISMATCH);
        }
        return signature;
    }

    private void updateFormalPqcTables(MesProProcessPoolPqcRecordDO record,
                                       MesPqcInspectionTaskDO task,
                                       MesProcessPoolPqcInspectionCorrectionCommand command,
                                       List<MesPqcInspectionPieceDetailDO> updatedDetails,
                                       String afterPayloadJson,
                                       String inspectionResult) {
        int taskUpdated = pqcTaskMapper.updateById(new MesPqcInspectionTaskDO()
                .setId(task.getId())
                .setInspectionItemPlanJson(task.getInspectionItemPlanJson())
                .setInspectionSamplingPlanJson(task.getInspectionSamplingPlanJson())
                .setPlannedInspectionQuantity(task.getPlannedInspectionQuantity())
                .setActualInspectionQuantity(command.getActualInspectionQuantity()));
        if (taskUpdated <= 0 || (task.getDraftInspectionItemQuantityJson() != null
                && pqcTaskMapper.updateReturnedPatrolItemQuantities(task.getId(), task.getActiveOrderId(),
                        task.getSubmittedEventId(), null) != 1)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionTask.update");
        }
        pieceDetailMapper.deleteByTaskId(task.getId());
        if (!Boolean.TRUE.equals(pieceDetailMapper.insertBatch(updatedDetails))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcInspectionPieceDetails.update");
        }
        int recordUpdated = pqcRecordMapper.updateById(new MesProProcessPoolPqcRecordDO()
                .setId(record.getId())
                .setInspectionResult(inspectionResult)
                .setRawPayload(afterPayloadJson));
        if (recordUpdated <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcRecord.update");
        }
    }

    private String resolveInspectionResult(List<MesPqcInspectionPieceDetailDO> details) {
        return details.stream().anyMatch(detail ->
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(detail.getJudgement()))
                ? MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE
                : MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS;
    }

    private String resolvePieceJudgement(MesPqcInspectionPieceDetailDO detail, String value) {
        try {
            return PqcResultValueValidator.validate(detail.getResultType(), value,
                    detail.getStandardLowerLimit(), detail.getStandardUpperLimit(),
                    detail.getStandardPrecision()).judgement();
        } catch (IllegalArgumentException ex) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "itemResults.sampleValues: " + ex.getMessage());
        }
    }

    private ObjectNode requireObject(String json, String fieldName) {
        if (StrUtil.isBlank(json)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, fieldName);
        }
        try {
            return requireObject(JsonUtils.parseTree(json), fieldName);
        } catch (RuntimeException ex) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, fieldName);
        }
    }

    private ObjectNode requireObject(JsonNode node, String fieldName) {
        if (!(node instanceof ObjectNode object)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, fieldName);
        }
        return object;
    }

    private String normalizeItemCode(String itemCode) {
        if (StrUtil.isBlank(itemCode)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "itemResults.itemCode");
        }
        return itemCode.trim();
    }

    private String text(JsonNode node) {
        return node == null || node.isNull() ? "" : node.asText();
    }

    private void putNullable(ObjectNode node, String fieldName, String value) {
        if (value == null) {
            node.putNull(fieldName);
        } else {
            node.put(fieldName, value);
        }
    }

    private void putNullable(ObjectNode node, String fieldName, Long value) {
        if (value == null) {
            node.putNull(fieldName);
        } else {
            node.put(fieldName, value);
        }
    }

    private void putNullable(ObjectNode node, String fieldName, Integer value) {
        if (value == null) {
            node.putNull(fieldName);
        } else {
            node.put(fieldName, value);
        }
    }

    private void putNullable(ObjectNode node, String fieldName, BigDecimal value) {
        if (value == null) {
            node.putNull(fieldName);
        } else {
            node.put(fieldName, value);
        }
    }
}
