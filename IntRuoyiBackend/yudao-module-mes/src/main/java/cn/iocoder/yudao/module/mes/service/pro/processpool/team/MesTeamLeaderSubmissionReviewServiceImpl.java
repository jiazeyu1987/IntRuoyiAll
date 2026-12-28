package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesTeamLeaderReviewSignatureContext;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureResult;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PRODUCTION_REVIEW_ALLOCATION_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_PQC_LEADER_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_REJECT_REMARK_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_STATUS_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_TERMINAL_EXISTS;

@Service
@Validated
public class MesTeamLeaderSubmissionReviewServiceImpl implements MesTeamLeaderSubmissionReviewService {

    private static final Set<String> VALID_REVIEW_STATUSES = Set.of(
            MesProcessPoolSubmissionReviewDO.STATUS_APPROVED,
            MesProcessPoolSubmissionReviewDO.STATUS_REJECTED);

    private final MesTeamLeaderScopeService scopeService;
    private final MesProProcessPoolEventMapper eventMapper;
    private final MesProcessPoolSubmissionReviewMapper reviewMapper;
    private final MesPqcProcessInspectionAggregationService processInspectionAggregationService;

    @Resource
    private MesReportAllocationCommandService reportAllocationCommandService;

    @Resource
    private MesProBatchRecordExecutionSignatureService signatureService;

    @Resource
    private MesProProcessPoolEventRevisionMapper revisionMapper;

    @Resource
    private GxpAuditService gxpAuditService;
    @Resource
    private MesWorkflowSignatureLockService workflowSignatureLockService;

    @Resource
    private MesReleaseAffectedStateCollector affectedStateCollector;

    @Resource
    private MesPqcInspectionTaskMapper pqcTaskMapper;
    @Resource
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Resource
    private MesReportAllocationReleaseStateService releaseStateService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesSignedReturnCorrectionResolver returnCorrectionResolver;
    public MesTeamLeaderSubmissionReviewServiceImpl(MesTeamLeaderScopeService scopeService,
                                                    MesProProcessPoolEventMapper eventMapper,
                                                    MesProcessPoolSubmissionReviewMapper reviewMapper,
                                                    MesPqcProcessInspectionAggregationService processInspectionAggregationService) {
        this.scopeService = scopeService;
        this.eventMapper = eventMapper;
        this.reviewMapper = reviewMapper;
        this.processInspectionAggregationService = processInspectionAggregationService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("SUBMISSION_REVIEW")
    public Long reviewSubmission(MesTeamLeaderSubmissionReviewReqBO reqBO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", reqBO == null ? null : reqBO.getLeaderUserId());
        MesWorkflowDiagnostics.reference("eventId", reqBO == null ? null : reqBO.getEventId());

        validateReq(reqBO);
        if (MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION.equals(reqBO.getLeaderType())
                && MesProcessPoolSubmissionReviewDO.STATUS_REJECTED.equals(reqBO.getReviewStatus())) {
            // The production command discovers its lock targets before acquiring the signing locks.
            return reportAllocationCommandService.rejectProductionSubmission(
                    reqBO.getEventId(), reqBO.getLeaderUserId(), reqBO.getReviewRemark(),
                    reqBO.getSignaturePassword(), reqBO.getExpectedReview());
        }
        workflowSignatureLockService.acquire(reqBO.getLeaderUserId());
        MesProProcessPoolEventDO observedEvent = eventMapper.selectById(reqBO.getEventId());
        if (observedEvent == null) {
            throw exception(PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS, reqBO.getEventId());
        }
        PqcReviewOrder order = lockPqcReviewOrder(observedEvent);
        MesWorkflowDiagnostics.stage("SUBMISSION_GROUP_LOCK");
        List<MesProProcessPoolEventDO> members = lockReviewMembers(observedEvent);
        MesProProcessPoolEventDO event = members.stream()
                .filter(member -> Objects.equals(reqBO.getEventId(), member.getId()))
                .findFirst()
                .orElseThrow(() -> exception(PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS, reqBO.getEventId()));
        // Validate the whole group before creating any signature, review or aggregate.
        List<ReviewContext> contexts = MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                ? preparePqcReviews(reqBO, event, members, order) : List.of(prepareReview(reqBO, event));
        Long requestedReviewId = null;
        for (ReviewContext context : contexts) {
            Long reviewId = reviewMember(reqBO, context);
            if (Objects.equals(context.event().getId(), reqBO.getEventId())) {
                requestedReviewId = reviewId;
            }
        }
        return requestedReviewId;
    }

    private PqcReviewOrder lockPqcReviewOrder(MesProProcessPoolEventDO observedEvent) {
        if (!MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(observedEvent.getEventType())) {
            return null;
        }
        // Ordinary reads only discover the lock target. Locked tasks below must confirm its ownership.
        Long activeOrderId = resolvePqcInspectionTask(observedEvent).getActiveOrderId();
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);
        MesWorkflowDiagnostics.stage("ACTIVE_ORDER_LOCK");
        return new PqcReviewOrder(activeOrderId, activeOrderMapper.selectByIdForUpdate(activeOrderId));
    }

    private record PqcReviewOrder(Long activeOrderId, MesProcessPoolActiveOrderDO order) {
    }

    private List<ReviewContext> preparePqcReviews(MesTeamLeaderSubmissionReviewReqBO request,
                                                   MesProProcessPoolEventDO event,
                                                   List<MesProProcessPoolEventDO> members,
                                                   PqcReviewOrder lockedOrder) {
        // 纠轮会保留提交组号。锁完整组后按正式任务确定本次签名范围，不能按前端勾选或办理人权限裁剪。
        if (lockedOrder == null) {
            throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "PQC任务归属已变化，");
        }
        Long activeOrderId = lockedOrder.activeOrderId();
        var order = lockedOrder.order();
        MesWorkflowDiagnostics.stage("PQC_TASK_LOCK");
        Map<Long, MesPqcInspectionTaskDO> tasks = new LinkedHashMap<>();
        for (var member : members) {
            var task = pqcTaskMapper.selectInitialByIdForUpdate(member.getFeedbackSourceId());
            if (task != null && !Objects.equals(member.getId(), event.getId())
                    && !Objects.equals(task.getActiveOrderId(), activeOrderId)) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcReview.submissionGroup.memberContext");
            }
            if (task != null && "MES_PQC_INSPECTION_TASK".equals(member.getFeedbackSourceType())
                    && Objects.equals(task.getActiveOrderId(), activeOrderId)
                    && Objects.equals(task.getSubmittedEventId(), member.getId())
                    && task.getTaskStatus() != null && !"CANCELLED".equals(task.getTaskStatus())) {
                tasks.put(member.getId(), task);
            }
        }
        if (!tasks.containsKey(event.getId())) {
            throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "PQC任务不属于本次加入的有效首次检验，");
        }
        var currentMembers = members.stream().filter(member -> tasks.containsKey(member.getId())).toList();
        validateDisplayedContexts(request, currentMembers);
        var contexts = currentMembers.stream()
                .map(member -> prepareReview(request, member, tasks.get(member.getId()))).toList();
        if (contexts.stream().noneMatch(ReviewContext::requiresWrite)) {
            return contexts; // 已签名的终态重放只返回原复核编号。
        }
        if (order == null || !"ACTIVE".equals(order.getActiveStatus()) || order.getBusinessStatus() == null
                || "COMPLETED".equals(order.getBusinessStatus()) || "RELEASED".equals(order.getBusinessStatus())
                || order.getReleaseDecisionId() != null || order.getReleasedAt() != null
                || releaseStateService.findReleasedActiveOrderIdsForUpdate(List.of(activeOrderId)).contains(activeOrderId)) {
            throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "PQC订单已完工、已放行或不再活跃，");
        }
        for (ReviewContext context : contexts) {
            if (context.requiresWrite()) {
                var task = tasks.get(context.event().getId());
                nonconformanceReviewService.ensurePqcSubmissionNotFrozen(
                        task.getActiveOrderId(), task.getWorkOrderId(), "PQC组长复核");
                nonconformanceReviewService.ensureWorkOrderNotFrozen(task.getWorkOrderId(), "PQC组长复核");
            }
        }
        return contexts;
    }

    private void validateDisplayedContexts(MesTeamLeaderSubmissionReviewReqBO request, List<MesProProcessPoolEventDO> members) {
        var expected=request.getExpectedReviews();
        if(expected==null || expected.size()!=members.size()) throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "PQC");
        var indexed=new java.util.HashMap<Long,MesSubmissionReviewExpectedContext>();
        for(var value:expected) {
            if(value==null || value.getEventId()==null || value.getPayloadHash()==null
                    ||value.getRevisionId()==null||value.getReviewId()==null||value.getReviewRound()==null
                    ||indexed.put(value.getEventId(),value)!=null) throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "PQC");
        }
        for(var event:members) {
            var value=indexed.get(event.getId());
            var review=reviewMapper.selectLatestByEventIdForUpdate(event.getId());
            var revisions=revisionMapper.selectListByEventIdForUpdate(event.getId());
            Long revisionId=revisions.isEmpty()?0L:revisions.get(0).getId();
            if(value==null ||!Objects.equals(value.getPayloadHash(),MesProBatchRecordExecutionFieldAuditHasher.sha256(event.getRawPayload()))
                    ||!Objects.equals(value.getRevisionId(),revisionId)
                    ||(!isExactDisplayedReplay(request,review)
                    &&(!Objects.equals(value.getReviewId(),review==null?0L:review.getId())
                    ||!Objects.equals(value.getReviewRound(),review==null?0:review.getReviewRound()))))
                throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "PQC");
        }
    }

    private boolean isExactDisplayedReplay(MesTeamLeaderSubmissionReviewReqBO request, MesProcessPoolSubmissionReviewDO review) {
        if (review == null || !isIdempotentReplay(request, review)) return false;
        var snapshot=JsonUtils.parseTree(review.getReviewSignatureSnapshotJson());
        return snapshot.has("expectedReviews")&&snapshot.get("expectedReviews").equals(
                JsonUtils.parseTree(JsonUtils.toJsonString(request.getExpectedReviews())));
    }

    private List<MesProProcessPoolEventDO> lockReviewMembers(MesProProcessPoolEventDO observedEvent) {
        // Discover the group without locking the requested member ahead of its siblings.
        Long eventId = observedEvent.getId();
        String groupId = submissionGroupId(observedEvent);
        if (groupId == null) {
            MesProProcessPoolEventDO lockedEvent = eventMapper.selectByIdForUpdate(eventId);
            if (lockedEvent == null) {
                throw exception(PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS, eventId);
            }
            if (submissionGroupId(lockedEvent) != null) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcReview.submissionGroup.changed");
            }
            if (!Objects.equals(observedEvent.getEventType(), lockedEvent.getEventType())
                    || !Objects.equals(observedEvent.getFeedbackSourceType(), lockedEvent.getFeedbackSourceType())
                    || !Objects.equals(observedEvent.getFeedbackSourceId(), lockedEvent.getFeedbackSourceId())) {
                throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "PQC来源已变化，");
            }
            return List.of(lockedEvent);
        }
        if (observedEvent.getTenantId() == null || observedEvent.getWorkOrderId() == null
                || observedEvent.getRouteId() == null || observedEvent.getQaProcessId() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcReview.submissionGroup.context");
        }
        List<MesProProcessPoolEventDO> members = eventMapper.selectPqcReviewGroupForUpdate(
                observedEvent.getTenantId(), groupId);
        MesProProcessPoolEventDO event = members.stream()
                .filter(member -> Objects.equals(eventId, member.getId()))
                .findFirst()
                .orElse(null);
        if (event == null || !Objects.equals(groupId, submissionGroupId(event))
                || !Objects.equals(observedEvent.getTenantId(), event.getTenantId())
                || !Objects.equals(observedEvent.getWorkOrderId(), event.getWorkOrderId())
                || !Objects.equals(observedEvent.getRouteId(), event.getRouteId())
                || !Objects.equals(observedEvent.getQaProcessId(), event.getQaProcessId())
                || !Objects.equals(observedEvent.getActualEmployeeId(), event.getActualEmployeeId())
                || !Objects.equals(observedEvent.getFeedbackSourceType(), event.getFeedbackSourceType())
                || !Objects.equals(observedEvent.getFeedbackSourceId(), event.getFeedbackSourceId())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcReview.submissionGroup.members");
        }
        // 同一次巡检可以提交多个 QA 工序，每条记录仍须有自己的工序。
        for (MesProProcessPoolEventDO member : members) {
            if (!Objects.equals(observedEvent.getTenantId(), member.getTenantId())
                    || !Objects.equals(groupId, submissionGroupId(member))
                    || !Objects.equals(event.getWorkOrderId(), member.getWorkOrderId())
                    || !Objects.equals(event.getRouteId(), member.getRouteId())
                    || member.getQaProcessId() == null
                    || !Objects.equals(event.getActualEmployeeId(), member.getActualEmployeeId())
                    || !Objects.equals(event.getFeedbackSourceType(), member.getFeedbackSourceType())) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcReview.submissionGroup.memberContext");
            }
        }
        return members;
    }

    private String submissionGroupId(MesProProcessPoolEventDO event) {
        if (!MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                || StrUtil.isBlank(event.getRawPayload())) {
            return null;
        }
        var group = JsonUtils.parseTree(event.getRawPayload()).path("pqcSubmissionGroupId");
        if (group.isMissingNode() || group.isNull() || (group.isTextual() && StrUtil.isBlank(group.textValue()))) {
            return null;
        }
        if (!group.isTextual()) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcReview.submissionGroup.id");
        }
        return group.textValue();
    }

    private ReviewContext prepareReview(MesTeamLeaderSubmissionReviewReqBO reqBO, MesProProcessPoolEventDO event) {
        return prepareReview(reqBO, event, null);
    }

    private ReviewContext prepareReview(MesTeamLeaderSubmissionReviewReqBO reqBO, MesProProcessPoolEventDO event,
                                       MesPqcInspectionTaskDO pqcTask) {
        if (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                && !MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC.equals(reqBO.getLeaderType())) {
            throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_PQC_LEADER_REQUIRED,
                    reqBO.getEventId(), reqBO.getLeaderType());
        }
        if (!MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())) {
            scopeService.assertCanAccessEmployee(reqBO.getLeaderUserId(), reqBO.getLeaderType(),
                    event.getActualEmployeeId());
        }
        MesProcessPoolSubmissionReviewDO existingReview =
                reviewMapper.selectLatestByEventIdForUpdate(event.getId());
        MesProProcessPoolEventRevisionDO correction = findSignedCorrection(event, existingReview);
        if (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())) {
            Long sourceRevisionId = correction != null ? correction.getId()
                    : existingReview == null ? null : existingReview.getSourceRevisionId();
            handoffService.assertCanReviewPqcEvent(event.getId(), sourceRevisionId, reqBO.getLeaderUserId());
        }
        if (existingReview != null && correction == null) {
            boolean alreadyApprovedGroupMember = !Objects.equals(reqBO.getEventId(), event.getId())
                    && MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(existingReview.getReviewStatus());
            if (alreadyApprovedGroupMember || isIdempotentReplay(reqBO, existingReview)) {
                return new ReviewContext(event, existingReview, null, pqcTask);
            }
            throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_TERMINAL_EXISTS,
                    event.getId(), existingReview.getReviewStatus());
        }
        if (MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(reqBO.getReviewStatus())
                && MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
            throw exception(PRO_PROCESS_POOL_PRODUCTION_REVIEW_ALLOCATION_REQUIRED, reqBO.getEventId());
        }
        return new ReviewContext(event, existingReview, correction, pqcTask);
    }

    private Long reviewMember(MesTeamLeaderSubmissionReviewReqBO reqBO, ReviewContext context) {
        MesProProcessPoolEventDO event = context.event();
        if (!context.requiresWrite()) {
            return context.existingReview().getId();
        }
        String affectedRowsBefore = JsonUtils.toJsonString(affectedStateCollector.capturePqcSubmission(
                event.getId(), event.getFeedbackSourceId()));
        ReviewSignaturePayload reviewSignature = recordReviewSignature(reqBO, event, context.correction());
        MesProcessPoolSubmissionReviewDO review = MesProcessPoolSubmissionReviewDO.builder()
                .eventId(event.getId())
                .leaderUserId(reqBO.getLeaderUserId())
                .leaderType(reqBO.getLeaderType())
                .reviewStatus(reqBO.getReviewStatus())
                .reviewRemark(reqBO.getReviewRemark())
                .reviewedAt(LocalDateTime.now())
                .reviewSignatureId(reviewSignature.reviewSignatureId())
                .reviewSignatureUserId(reviewSignature.reviewSignatureUserId())
                .reviewSignatureSnapshotJson(reviewSignature.reviewSignatureSnapshotJson())
                .reviewRound(context.existingReview() == null ? 0 : requiredReviewRound(context.existingReview()) + 1)
                .sourceRevisionId(context.correction() == null ? null : context.correction().getId())
                .supersededReviewId(context.existingReview() == null ? null : context.existingReview().getId())
                .build();
        reviewMapper.insert(review);
        if (MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(reqBO.getReviewStatus())
                && MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())) {
            processInspectionAggregationService.aggregateApprovedPqcSubmission(event.getId(), review.getId());
        }
        appendPqcReviewGxpAudit(event, review, affectedRowsBefore, context.pqcTask());
        handoffService.reviewed(event.getId(), review.getId());
        return review.getId();
    }
    private int requiredReviewRound(MesProcessPoolSubmissionReviewDO review) {
        cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.require(
                review.getReviewRound() != null && review.getReviewRound() >= 0, "正式复核轮次缺失，请核对迁移");
        return review.getReviewRound();
    }

    private record ReviewContext(MesProProcessPoolEventDO event,
                                 MesProcessPoolSubmissionReviewDO existingReview,
                                 MesProProcessPoolEventRevisionDO correction,
                                 MesPqcInspectionTaskDO pqcTask) {
        boolean requiresWrite() {
            return existingReview == null || correction != null;
        }
    }

    private MesProProcessPoolEventRevisionDO findSignedCorrection(
            MesProProcessPoolEventDO event, MesProcessPoolSubmissionReviewDO previous) {
        return returnCorrectionResolver.find(event, previous);
    }

    private void appendPqcReviewGxpAudit(MesProProcessPoolEventDO event,
                                         MesProcessPoolSubmissionReviewDO review,
                                         String affectedRowsBefore,
                                         MesPqcInspectionTaskDO pqcTask) {
        if (review.getId() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "submissionReview.reviewId");
        }
        boolean approved = MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(review.getReviewStatus());
        String operationId = approved ? "mes.pqc.review.approve" : "mes.pqc.review.reject";
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("eventId", event.getId());
        before.put("state", "ABSENT");
        before.put("affectedRows", JsonUtils.parseObject(affectedRowsBefore, Map.class));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("event", pqcReviewEventSnapshot(event));
        after.put("review", pqcReviewSnapshot(review));
        after.put("aggregationState", approved ? "AGGREGATED" : "NOT_APPLICABLE");
        after.put("affectedRows", affectedStateCollector.capturePqcSubmission(
                event.getId(), event.getFeedbackSourceId()));
        List<GxpAuditRelation> links = new ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "PROCESS_POOL_EVENT",
                String.valueOf(event.getId()), String.valueOf(review.getId()), null));
        links.add(new GxpAuditRelation("REVIEW", "PQC_REVIEW",
                String.valueOf(review.getId()), String.valueOf(review.getId()), null));
        links.add(new GxpAuditRelation("SOURCE", "PQC_INSPECTION_TASK",
                String.valueOf(pqcTask.getId()), null, null));
        links.add(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                String.valueOf(pqcTask.getActiveOrderId()), null, null));
        links.add(new GxpAuditRelation("SIGNATURE", "SIGNATURE",
                String.valueOf(review.getReviewSignatureId()), null, null));
        gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId(operationId)
                .subjectId("MES_PROCESS_POOL_EVENT:" + event.getId())
                .subjectVersion(String.valueOf(review.getId()))
                .reason(approved ? "PQC复核已通过" : review.getReviewRemark())
                .reasonCode(approved ? "MES_PQC_REVIEW_APPROVE" : "MES_PQC_REVIEW_REJECT")
                .reasonSource(approved ? "SYSTEM" : "USER")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state("ABSENT")
                        .objectVersion(String.valueOf(event.getId()))
                        .canonicalJson(JsonUtils.toJsonString(before))
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state(approved ? "PQC_REVIEW_APPROVED" : "PQC_REVIEW_REJECTED")
                        .objectVersion(String.valueOf(review.getId()))
                        .canonicalJson(JsonUtils.toJsonString(after))
                        .build())
                .idempotencyKey("PQC_REVIEW:" + review.getId())
                .requestId("MES-PQC-REVIEW:" + event.getId() + ":" + review.getId())
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.processpool.team."
                        + "MesTeamLeaderSubmissionReviewServiceImpl#reviewSubmission")
                .signatureRecordId(String.valueOf(review.getReviewSignatureId()))
                .links(links)
                .evidences(List.of(new GxpAuditEvidence("FORMAL_PQC_REVIEW_SOURCE",
                        String.valueOf(event.getId()), String.valueOf(review.getId()), null, "PQC_REVIEW")))
                .build());
    }

    private MesPqcInspectionTaskDO resolvePqcInspectionTask(MesProProcessPoolEventDO event) {
        Long feedbackSourceId = event.getFeedbackSourceId();
        if (feedbackSourceId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcReview.feedbackSourceId");
        }
        MesPqcInspectionTaskDO pqcTask = pqcTaskMapper.selectById(feedbackSourceId);
        if (pqcTask == null || !Objects.equals(feedbackSourceId, pqcTask.getId())
                || pqcTask.getActiveOrderId() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "pqcReview.pqcInspectionTask.activeOrderId");
        }
        return pqcTask;
    }

    private Map<String, Object> pqcReviewEventSnapshot(MesProProcessPoolEventDO event) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("eventId", event.getId());
        snapshot.put("eventType", event.getEventType());
        snapshot.put("workOrderId", event.getWorkOrderId());
        snapshot.put("routeId", event.getRouteId());
        snapshot.put("routeProcessId", event.getRouteProcessId());
        snapshot.put("processId", event.getProcessId());
        snapshot.put("qaProcessId", event.getQaProcessId());
        snapshot.put("feedbackSourceType", event.getFeedbackSourceType());
        snapshot.put("feedbackSourceId", event.getFeedbackSourceId());
        snapshot.put("actualEmployeeId", event.getActualEmployeeId());
        snapshot.put("signatureId", event.getSignatureId());
        snapshot.put("serverSubmitTime", event.getServerSubmitTime());
        snapshot.put("rawPayload", event.getRawPayload());
        return snapshot;
    }

    private Map<String, Object> pqcReviewSnapshot(MesProcessPoolSubmissionReviewDO review) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("reviewId", review.getId());
        snapshot.put("eventId", review.getEventId());
        snapshot.put("leaderUserId", review.getLeaderUserId());
        snapshot.put("leaderType", review.getLeaderType());
        snapshot.put("reviewStatus", review.getReviewStatus());
        snapshot.put("reviewRemark", review.getReviewRemark());
        snapshot.put("reviewedAt", review.getReviewedAt());
        snapshot.put("reviewSignatureId", review.getReviewSignatureId());
        snapshot.put("reviewSignatureUserId", review.getReviewSignatureUserId());
        snapshot.put("reviewSignatureSnapshotJson", review.getReviewSignatureSnapshotJson());
        return snapshot;
    }
    private boolean isIdempotentReplay(MesTeamLeaderSubmissionReviewReqBO reqBO,
                                       MesProcessPoolSubmissionReviewDO existingReview) {
        String stored = existingReview.getReviewSignatureSnapshotJson();
        if (StrUtil.isBlank(stored) || existingReview.getReviewSignatureId() == null
                || existingReview.getReviewSignatureId() <= 0
                || !Objects.equals(existingReview.getLeaderUserId(), existingReview.getReviewSignatureUserId())) {
            return false;
        }
        Map<String, Object> receipt = JsonUtils.parseObject(stored, new com.fasterxml.jackson.core.type.TypeReference<>() {});
        return existingReview.getId() != null
                && receipt != null && SignatureBusinessTime.matchesReceipt(receipt)
                && Objects.equals(reqBO.getLeaderUserId(), existingReview.getLeaderUserId())
                && Objects.equals(reqBO.getLeaderType(), existingReview.getLeaderType())
                && Objects.equals(reqBO.getReviewStatus(), existingReview.getReviewStatus())
                && Objects.equals(normalizeRemark(reqBO.getReviewRemark()),
                normalizeRemark(existingReview.getReviewRemark()));
    }

    private String normalizeRemark(String remark) {
        return StrUtil.isBlank(remark) ? null : StrUtil.trim(remark);
    }

    private void validateReq(MesTeamLeaderSubmissionReviewReqBO reqBO) {
        if (reqBO == null || reqBO.getEventId() == null || reqBO.getLeaderUserId() == null
                || StrUtil.isBlank(reqBO.getLeaderType())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "submissionReview");
        }
        if (StrUtil.isBlank(reqBO.getSignaturePassword())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "submissionReview.signaturePassword");
        }
        if (!VALID_REVIEW_STATUSES.contains(reqBO.getReviewStatus())) {
            throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_STATUS_INVALID, reqBO.getReviewStatus());
        }
        if (MesProcessPoolSubmissionReviewDO.STATUS_REJECTED.equals(reqBO.getReviewStatus())
                && StrUtil.isBlank(reqBO.getReviewRemark())) {
            throw exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_REJECT_REMARK_REQUIRED, reqBO.getEventId());
        }
    }

    private ReviewSignaturePayload recordReviewSignature(MesTeamLeaderSubmissionReviewReqBO reqBO,
                                                         MesProProcessPoolEventDO event,
                                                         MesProProcessPoolEventRevisionDO correction) {
        Long signatureId = signatureService.recordTeamLeaderReviewSignature(
                reqBO.getLeaderUserId(),
                reqBO.getSignaturePassword(),
                buildReviewSignatureComment(reqBO, event),
                new MesTeamLeaderReviewSignatureContext(
                        event.getId(), reqBO.getReviewStatus(),
                        MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(event.getRawPayload()),
                        correction == null ? null : correction.getId(),
                        correction == null ? null : correction.getRevisionSignatureId(),
                        correction == null ? null : JsonUtils.parseTree(correction.getAfterPayload())
                                .path("supersededReviewId").longValue()));
        return new ReviewSignaturePayload(
                signatureId,
                reqBO.getLeaderUserId(),
                buildReviewSignatureSnapshot(reqBO, event, signatureId, correction));
    }

    private String buildReviewSignatureComment(MesTeamLeaderSubmissionReviewReqBO reqBO,
                                               MesProProcessPoolEventDO event) {
        return "组长复核:" + reqBO.getLeaderType() + ":" + event.getId() + ":" + reqBO.getReviewStatus();
    }

    private String buildReviewSignatureSnapshot(MesTeamLeaderSubmissionReviewReqBO reqBO,
                                                MesProProcessPoolEventDO event,
                                                Long signatureId,
                                                MesProProcessPoolEventRevisionDO correction) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("signatureId", signatureId);
        SignatureBusinessTime.bindRequest(payload);
        payload.put("actorId", reqBO.getLeaderUserId());
        payload.put("actionType", MesProBatchRecordExecutionSignatureService.ACTION_TEAM_LEADER_REVIEW);
        payload.put("processPoolEventId", event.getId());
        payload.put("eventType", event.getEventType());
        payload.put("leaderType", reqBO.getLeaderType());
        payload.put("reviewStatus", reqBO.getReviewStatus());
        payload.put("payloadHash", MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(event.getRawPayload()));
        if("PQC_INSPECTION".equals(event.getEventType())) payload.put("expectedReviews",reqBO.getExpectedReviews());
        if (correction != null) {
            payload.put("revisionId", correction.getId());
            payload.put("revisionSignatureId", correction.getRevisionSignatureId());
            payload.put("supersededReviewId", JsonUtils.parseTree(correction.getAfterPayload())
                    .path("supersededReviewId").longValue());
        }
        return JsonUtils.toJsonString(payload);
    }

    private record ReviewSignaturePayload(Long reviewSignatureId,
                                          Long reviewSignatureUserId,
                                          String reviewSignatureSnapshotJson) {
    }

}
