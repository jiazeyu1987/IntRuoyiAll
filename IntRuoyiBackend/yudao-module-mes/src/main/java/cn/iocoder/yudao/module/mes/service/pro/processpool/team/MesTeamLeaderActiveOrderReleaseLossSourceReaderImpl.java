package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;

@Service
@Slf4j
public class MesTeamLeaderActiveOrderReleaseLossSourceReaderImpl
        implements MesTeamLeaderActiveOrderReleaseLossSourceReader {

    @Resource
    private MesProProcessPoolEventRevisionMapper revisionMapper;

    private static final String FEEDBACK_SOURCE_TYPE = "MES_PRO_FEEDBACK";

    @Resource
    private MesProductionSignatureEvidenceService productionSignatureEvidenceService;

    private final MesProProcessPoolEventMapper eventMapper;
    private final MesProFeedbackMapper feedbackMapper;
    private final MesProcessPoolReportAllocationMapper allocationMapper;
    private final MesProcessPoolSubmissionReviewMapper reviewMapper;

    public MesTeamLeaderActiveOrderReleaseLossSourceReaderImpl(
            MesProProcessPoolEventMapper eventMapper,
            MesProFeedbackMapper feedbackMapper,
            MesProcessPoolReportAllocationMapper allocationMapper,
            MesProcessPoolSubmissionReviewMapper reviewMapper) {
        this.eventMapper = eventMapper;
        this.feedbackMapper = feedbackMapper;
        this.allocationMapper = allocationMapper;
        this.reviewMapper = reviewMapper;
    }

    @Override
    public MesTeamLeaderActiveOrderReleaseLossSourceReadResult read(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command) {
        try {
            return read(command, true);
        } catch (org.springframework.dao.DataAccessException failure) {
            // MySQL 的 NOWAIT 冲突（3572）也可能由驱动包装成未分类 SQL 异常。
            if (!(failure instanceof org.springframework.dao.PessimisticLockingFailureException)
                    && !(failure.getMostSpecificCause() instanceof java.sql.SQLException sql && sql.getErrorCode() == 3572))
                throw failure;
            var conflict = new ServiceException(409, "报工或损耗记录正在被其他操作使用，本次完工未提交。请刷新订单，核对状态后重试。");
            conflict.initCause(failure);
            throw conflict;
        }
    }

    @Override
    public MesTeamLeaderActiveOrderReleaseLossSourceReadResult readOnly(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command) {
        return read(command, false);
    }

    private MesTeamLeaderActiveOrderReleaseLossSourceReadResult read(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command, boolean lock) {
        validateCommand(command);
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = command.getProcessSnapshots().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(MesProcessPoolActiveOrderProcessSnapshotDO::getRouteProcessId)
                        .thenComparing(MesProcessPoolActiveOrderProcessSnapshotDO::getProcessId))
                .toList();
        List<MesProcessPoolReportAllocationDO> targetAllocations = allocationMapper.selectList(new LambdaQueryWrapperX<MesProcessPoolReportAllocationDO>()
                .eq(MesProcessPoolReportAllocationDO::getTenantId, command.getTenantId())
                .eq(MesProcessPoolReportAllocationDO::getActiveOrderId, command.getActiveOrderId())
                .eq(MesProcessPoolReportAllocationDO::getLifecycleStatus, "CURRENT")
                .orderByAsc(MesProcessPoolReportAllocationDO::getId).last(lock ? "FOR UPDATE" : ""));
        if (targetAllocations == null || targetAllocations.stream().anyMatch(allocation -> allocation == null
                || !Objects.equals(command.getActiveOrderId(), allocation.getActiveOrderId())
                || !Objects.equals(command.getWorkOrderId(), allocation.getWorkOrderId())
                || allocation.getEventId() == null || allocation.getAllocatedQuantity() == null
                || allocation.getAllocatedQuantity().signum() < 0)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "lossSourceTargetAllocations");
        }
        targetAllocations = targetAllocations.stream().filter(allocation -> allocation.getAllocatedQuantity().signum() > 0).toList();
        List<Long> sourceEventIds = targetAllocations.stream().map(MesProcessPoolReportAllocationDO::getEventId).distinct().toList();
        // 工单条件和跨单分配主键不能用 OR 合并锁读，否则并发完工会扫描、锁住其他工单的报工事件。
        var own = eventMapper.selectList(productionEvents(command)
                .eq(MesProProcessPoolEventDO::getWorkOrderId, command.getWorkOrderId())
                .apply("CASE WHEN JSON_VALID(raw_payload) THEN JSON_UNQUOTE(JSON_EXTRACT(raw_payload, '$.activeOrderId')) END = {0}",
                        command.getActiveOrderId())
                .orderByAsc(MesProProcessPoolEventDO::getId).last(lock ? "FOR UPDATE NOWAIT" : ""));
        var eventsById = new java.util.TreeMap<Long, MesProProcessPoolEventDO>();
        for (var event : own) eventsById.put(event.getId(), event);
        var remaining = sourceEventIds.stream().filter(id -> !eventsById.containsKey(id)).sorted().toList();
        if (!remaining.isEmpty()) {
            var allocated = eventMapper.selectList(productionEvents(command)
                    .in(MesProProcessPoolEventDO::getId, remaining)
                    .orderByAsc(MesProProcessPoolEventDO::getId).last(lock ? "FOR UPDATE NOWAIT" : ""));
            for (var event : allocated) eventsById.put(event.getId(), event);
        }
        List<MesProProcessPoolEventDO> events = List.copyOf(eventsById.values());
        LinkedHashSet<Long> feedbackIds = new LinkedHashSet<>();
        for (MesProProcessPoolEventDO event : events) {
            if (event != null && FEEDBACK_SOURCE_TYPE.equals(event.getFeedbackSourceType())
                    && event.getFeedbackSourceId() != null) {
                feedbackIds.add(event.getFeedbackSourceId());
            }
        }
        Map<Long, MesProFeedbackDO> feedbackById = new LinkedHashMap<>();
        if (!feedbackIds.isEmpty()) {
            List<MesProFeedbackDO> feedbacks = feedbackMapper.selectList(new LambdaQueryWrapperX<MesProFeedbackDO>()
                    .in(MesProFeedbackDO::getId, feedbackIds).orderByAsc(MesProFeedbackDO::getId)
                    .last(lock ? "FOR UPDATE" : ""));
            if (feedbacks != null) {
                feedbacks.stream().filter(Objects::nonNull)
                        .sorted(Comparator.comparing(MesProFeedbackDO::getId))
                        .forEach(feedback -> feedbackById.putIfAbsent(feedback.getId(), feedback));
            }
        }

        List<MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource> sources = new ArrayList<>();
        List<MesTeamLeaderActiveOrderReleaseBlocker> blockers = new ArrayList<>();
        if (!events.stream().map(MesProProcessPoolEventDO::getId).toList().containsAll(sourceEventIds)) {
            blockers.add(blocker("LOSS_SOURCE_INVALID", null, "PRODUCTION_EVENT", null, null,
                    "分配指向的正式生产来源事件缺失", "请恢复分配对应的生产来源后重新申请"));
        }
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            List<MesProProcessPoolEventDO> matchingEvents = events.stream()
                    .filter(event -> matches(command, snapshot, event))
                    .toList();
            int sourcesBefore = sources.size();
            int blockersBefore = blockers.size();
            for (MesProProcessPoolEventDO event : matchingEvents) {
                MesProFeedbackDO feedback = feedbackById.get(event.getFeedbackSourceId());
                MesProcessPoolReportAllocationDO allocation = uniqueAllocation(command, snapshot, event, targetAllocations);
                if (allocation == null && targetAllocations.stream().anyMatch(item -> Objects.equals(event.getId(), item.getEventId()))) {
                    blockers.add(blocker("LOSS_SOURCE_INVALID", snapshot, "PRODUCTION_EVENT", event.getId(), "allocation",
                            "当前输出分配与工序身份不唯一或不一致", "请核对当前分配"));
                    continue;
                }
                // Unallocated historical submissions cannot provide evidence for this cycle.
                // Inspect only their identity before validating the current source payload.
                if (allocation == null && !JSON.isValidObject(event.getRawPayload())) continue;
                JSONObject payload = JSON.parseObject(event.getRawPayload());
                if (allocation == null && (payload == null
                        || !String.valueOf(command.getActiveOrderId()).equals(payload.getString("activeOrderId"))
                        || payload.getJSONObject("activeOrderProcess") == null
                        || !String.valueOf(snapshot.getId()).equals(payload.getJSONObject("activeOrderProcess").getString("activeOrderProcessSnapshotId")))) continue;
                boolean legacySimulation = MesCompletionLossCheck.legacyZeroCandidate(command, snapshot, event, allocation, payload);
                if (payload == null || payload.getLong("activeOrderId") == null || payload.getLong("activeOrderId") <= 0
                        || (!legacySimulation && payload.getJSONObject("activeOrderProcess") == null)) {
                    blockers.add(blocker("LOSS_SOURCE_INVALID", snapshot, "PRODUCTION_EVENT", event.getId(), "activeOrderProcess",
                            "签名来源缺少订单工序归属", "请核对签名来源"));
                    continue;
                }
                boolean owned = legacySimulation || (Objects.equals(command.getActiveOrderId(), payload.getLong("activeOrderId"))
                        && Objects.equals(snapshot.getId(), payload.getJSONObject("activeOrderProcess").getLong("activeOrderProcessSnapshotId")));
                if (payload != null && Objects.equals(command.getActiveOrderId(), payload.getLong("activeOrderId")) && !owned) {
                    blockers.add(blocker("LOSS_SOURCE_INVALID", snapshot, "PRODUCTION_EVENT", event.getId(), "activeOrderProcessSnapshotId",
                            "签名损耗工序快照与当前订单工序不一致", "请核对签名来源"));
                    continue;
                }
                if (allocation == null && !owned) continue;
                var reviews = reviewMapper.selectList(new LambdaQueryWrapperX<MesProcessPoolSubmissionReviewDO>()
                        .eq(MesProcessPoolSubmissionReviewDO::getTenantId, command.getTenantId())
                        .eq(MesProcessPoolSubmissionReviewDO::getEventId, event.getId())
                        .eq(MesProcessPoolSubmissionReviewDO::getLeaderType, "PRODUCTION")
                        .orderByAsc(MesProcessPoolSubmissionReviewDO::getId).last(lock ? "FOR UPDATE" : ""));
                MesProcessPoolSubmissionReviewDO review = reviews == null ? null : reviews.stream()
                        .filter(item -> "PRODUCTION".equals(item.getLeaderType()))
                        .max(Comparator.comparing(MesProcessPoolSubmissionReviewDO::getId)).orElse(null);
                if (allocation == null && (review == null || !"APPROVED".equals(review.getReviewStatus()))) continue;
                // Exclude only the pending extra report identified by the locked completion check.
                // A reviewed event or an already-signed loss can never be removed via this flag.
                if (allocation != null && allocation.getReviewId() == null && review == null
                        && command.getPendingEventIds().contains(event.getId())) continue;
                // Same effective revision ordering as MesProProcessPoolEventRevisionMapper.
                var revisions = revisionMapper.selectList(new LambdaQueryWrapperX<MesProProcessPoolEventRevisionDO>()
                        .eq(MesProProcessPoolEventRevisionDO::getTenantId, command.getTenantId())
                        .eq(MesProProcessPoolEventRevisionDO::getEventId, event.getId())
                        .eq(MesProProcessPoolEventRevisionDO::getRevisionStatus, MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE)
                        .orderByDesc(MesProProcessPoolEventRevisionDO::getServerRevisionTime)
                        .orderByDesc(MesProProcessPoolEventRevisionDO::getId).last(lock ? "FOR UPDATE" : ""));
                var revision = revisions == null || revisions.isEmpty() ? null : revisions.get(0);
                // A correction signed by the original approving leader takes effect without a
                // second review. Preserve the original approval identity; never relabel its signature.
                boolean reviewedOrLeaderCorrected = review != null
                        && (Objects.equals(review.getSourceRevisionId(), revision == null ? null : revision.getId())
                        || (revision != null && Objects.equals(revision.getRevisionSignatureUserId(), review.getLeaderUserId())));
                boolean currentRevision = reviewedOrLeaderCorrected
                        && (revision == null || (revision.getRevisionSignatureId() != null && revision.getRevisionSignatureUserId() != null
                        && revision.getServerRevisionTime() != null && StrUtil.isNotBlank(revision.getRevisionSignatureSnapshot())
                        && Objects.equals(JSON.parseObject(revision.getAfterPayload()), payload)));
                if (!lock && !command.isCompletionCheck() && (review == null || !"APPROVED".equals(review.getReviewStatus()))) continue;
                if (!currentRevision || !validFormalJoin(command, snapshot, event, feedback, allocation, review)) {
                    boolean correctionAwaitingReview = revision != null && review != null
                            && !Objects.equals(review.getSourceRevisionId(), revision.getId());
                    blockers.add(blocker("LOSS_SOURCE_INVALID", snapshot, "PRODUCTION_FEEDBACK",
                            event.getFeedbackSourceId(), null,
                            correctionAwaitingReview ? "当前有个报工被修改，无法完工"
                                    : "损耗来源未形成当前活跃订单的生产反馈、签名提交、分配和生产复核唯一闭环",
                            correctionAwaitingReview ? "请驳回或者批准此项修改"
                                    : "请修复正式生产反馈追溯后重新申请"));
                    continue;
                }
                boolean signaturesValid;
                try {
                    signaturesValid = validSignatures(feedback, event, allocation, review);
                } catch (ServiceException ex) {
                    if (!command.isCompletionCheck() || !Objects.equals(ex.getCode(),
                            MesProductionSignatureEvidenceService.EVIDENCE_INVALID.getCode())) throw ex;
                    log.warn("[completion-loss] evidence invalid locked={} tenantId={} orderId={} workOrderId={} routeProcessId={} eventId={} reviewId={} code={}",
                            lock, command.getTenantId(), command.getActiveOrderId(), command.getWorkOrderId(),
                            snapshot.getRouteProcessId(), event.getId(), review.getId(), ex.getCode());
                    if (lock) throw ex;
                    // 预览只转换明确的证据校验错误，保留原错误码；服务异常和锁定提交仍按原错误失败。
                    blockers.add(blocker("PRODUCTION_SIGNATURE_REQUIRED", snapshot, "PRODUCTION_EVENT", event.getId(),
                            "signatureId", ex.getMessage() + "（" + ex.getCode() + "）", legacySimulation
                                    ? "请核对原模拟批次和报工会话记录" : "请核对原报工签名和提交记录"));
                    continue;
                }
                if (!signaturesValid || (legacySimulation && !MesCompletionLossCheck.matchesReview(event, feedback, review, revision))) {
                    blockers.add(blocker("PRODUCTION_SIGNATURE_REQUIRED", snapshot, "PRODUCTION_REVIEW",
                            review.getId(), null,
                            legacySimulation ? "旧模拟报工的反馈或复核证据不一致" : "生产反馈提交或生产组长 APPROVED 复核缺少正式签名证据",
                            legacySimulation ? "请核对模拟批次、反馈损耗及组长复核记录" : "请由正式填写人和生产组长完成电子签名"));
                    continue;
                }
                BigDecimal quantity = owned ? payload.getBigDecimal("lossQuantity") : BigDecimal.ZERO;
                List<MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail> details = owned
                        ? payload.getList("lossDetails", MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail.class) : List.of();
                if (quantity == null || quantity.signum() < 0 || details == null
                        || (owned && (feedback.getUnqualifiedQuantity() == null
                        || quantity.compareTo(feedback.getUnqualifiedQuantity()) != 0))
                        || (owned && !legacySimulation && (!Objects.equals(quantity.signum() > 0, payload.getBoolean("hasActualLoss"))
                        || !Objects.equals(quantity.signum() == 0, payload.getBoolean("zeroLossConfirmed"))
                        || !Objects.equals(quantity.signum() > 0 ? "REQUIRED" : "NO_LOSS", payload.getString("lossDecision"))))
                        || details.stream().anyMatch(item -> item == null || item.getQuantity() == null || item.getQuantity().signum() <= 0
                        || item.getReasonId() == null || StrUtil.hasBlank(item.getReasonCode(), item.getReasonName()))
                        || details.stream().map(MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail::getQuantity)
                        .reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(quantity) != 0) {
                    blockers.add(blocker("LOSS_SOURCE_INVALID", snapshot, "PRODUCTION_EVENT", event.getId(), "lossDetails",
                            "签名生产损耗数量或原因快照缺失、不一致", "请完成签名更正并重新批准"));
                    continue;
                }
                sources.add(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource()
                        .setDeterminationMode(legacySimulation ? MesCompletionLossCheck.LEGACY_SIMULATION : DETERMINATION_MODE)
                        .setSnapshot(snapshot).setFeedback(feedback).setEvent(event).setAllocation(allocation).setReview(review)
                        .setReplenishmentSources(List.of()).setFormalLossQuantity(quantity).setLossDetails(details)
                        .setHasActualLoss(quantity.signum() > 0).setZeroLossConfirmed(!legacySimulation && quantity.signum() == 0)
                        .setLossDecision(quantity.signum() > 0 ? "REQUIRED" : "NO_LOSS"));
            }
            if (sources.size() == sourcesBefore && (!command.isCompletionCheck() || blockers.size() == blockersBefore)) {
                blockers.add(blocker("LOSS_SOURCE_NOT_FORMED", snapshot, "ROUTE_PROCESS",
                        snapshot.getRouteProcessId(), null,
                        "当前活跃订单工序缺少正式生产反馈提交",
                        "请完成当前批次生产反馈并形成签名事件"));
            }
        }
        sources.sort(Comparator
                .comparing((MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource source) ->
                        source.getSnapshot().getRouteProcessId())
                .thenComparing(source -> source.getEvent().getId()));
        return new MesTeamLeaderActiveOrderReleaseLossSourceReadResult()
                .setProcessSources(List.copyOf(sources))
                .setBlockers(List.copyOf(blockers));
    }

    private void validateCommand(MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command) {
        if (command == null || command.getTenantId() == null || command.getTenantId() <= 0
                || command.getActiveOrderId() == null || command.getActiveOrderId() <= 0
                || command.getWorkOrderId() == null || command.getWorkOrderId() <= 0
                || command.getRouteId() == null || command.getRouteId() <= 0
                || command.getProcessSnapshots() == null || command.getProcessSnapshots().isEmpty()
                || command.getProcessSnapshots().stream().anyMatch(snapshot -> snapshot == null
                || snapshot.getId() == null || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null
                || !Objects.equals(command.getTenantId(), snapshot.getTenantId())
                || !Objects.equals(command.getActiveOrderId(), snapshot.getActiveOrderId())
                || !Objects.equals(command.getWorkOrderId(), snapshot.getWorkOrderId())
                || !Objects.equals(command.getRouteId(), snapshot.getRouteId())
                || command.getRouteVersionId() == null || !Objects.equals(command.getRouteVersionId(), snapshot.getRouteVersionId()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "activeOrderReleaseLossSourceRead");
        }
    }

    private boolean matches(MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command,
                            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                            MesProProcessPoolEventDO event) {
        return event != null && event.getId() != null
                && MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())
                && FEEDBACK_SOURCE_TYPE.equals(event.getFeedbackSourceType())
                && event.getFeedbackSourceId() != null
                && event.getWorkOrderId() != null
                && Objects.equals(command.getRouteId(), event.getRouteId())
                && Objects.equals(snapshot.getRouteProcessId(), event.getRouteProcessId())
                && Objects.equals(snapshot.getProcessId(), event.getProcessId());
    }

    private MesProcessPoolReportAllocationDO uniqueAllocation(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            MesProProcessPoolEventDO event, List<MesProcessPoolReportAllocationDO> allocations) {
        List<MesProcessPoolReportAllocationDO> formal = allocations == null ? List.of() : allocations.stream()
                .filter(Objects::nonNull)
                .filter(allocation -> Objects.equals(command.getActiveOrderId(), allocation.getActiveOrderId())
                        && Objects.equals(command.getWorkOrderId(), allocation.getWorkOrderId())
                        && Objects.equals(snapshot.getRouteProcessId(), allocation.getRouteProcessId())
                        && Objects.equals(snapshot.getProcessId(), allocation.getProcessId())
                        && Objects.equals(event.getId(), allocation.getEventId()))
                .toList();
        return formal.size() == 1 ? formal.get(0) : null;
    }

    private boolean validFormalJoin(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            MesProProcessPoolEventDO event,
            MesProFeedbackDO feedback,
            MesProcessPoolReportAllocationDO allocation,
            MesProcessPoolSubmissionReviewDO review) {
        return feedback != null && feedback.getId() != null
                && Objects.equals(event.getFeedbackSourceId(), feedback.getId())
                && Objects.equals(event.getWorkOrderId(), feedback.getWorkOrderId())
                && Objects.equals(command.getRouteId(), feedback.getRouteId())
                && Objects.equals(snapshot.getProcessId(), feedback.getProcessId())
                && (allocation == null || (allocation.getId() != null && allocation.getReviewId() != null))
                && review != null && review.getId() != null
                && Objects.equals(event.getId(), review.getEventId())
                && (allocation == null || Objects.equals(allocation.getReviewId(), review.getId()));
    }

    private boolean validSignatures(MesProFeedbackDO feedback,
                                    MesProProcessPoolEventDO event,
                                    MesProcessPoolReportAllocationDO allocation,
                                    MesProcessPoolSubmissionReviewDO review) {
        return event.getActualEmployeeId() != null && event.getSignatureId() != null
                && event.getSignatureUserId() != null && event.getServerSubmitTime() != null
                && productionSignatureEvidenceService.isValidForEvent(event)
                && Objects.equals(event.getActualEmployeeId(), event.getSignatureUserId())
                && Objects.equals(feedback.getFeedbackUserId(), event.getSignatureUserId())
                && "PRODUCTION".equals(review.getLeaderType())
                && MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(review.getReviewStatus())
                && review.getLeaderUserId() != null && review.getReviewSignatureId() != null
                && review.getReviewSignatureUserId() != null && review.getReviewedAt() != null
                && StrUtil.isNotBlank(review.getReviewSignatureSnapshotJson())
                && Objects.equals(review.getLeaderUserId(), review.getReviewSignatureUserId())
                && Objects.equals(feedback.getApproveUserId(), review.getReviewSignatureUserId())
                && (allocation == null || (Objects.equals(allocation.getLeaderUserId(), review.getLeaderUserId())
                && MesReportAllocationReviewBinding.matches(allocation, review)));
    }

    private LambdaQueryWrapperX<MesProProcessPoolEventDO> productionEvents(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command) {
        var query = new LambdaQueryWrapperX<MesProProcessPoolEventDO>();
        query.eq(MesProProcessPoolEventDO::getTenantId, command.getTenantId())
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT);
        return query;
    }

    private MesTeamLeaderActiveOrderReleaseBlocker blocker(
            String type,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            String objectType,
            Object objectId,
            String fieldCode,
            String reason,
            String suggestion) {
        return new MesTeamLeaderActiveOrderReleaseBlocker()
                .setBlockerType(type)
                .setObjectType(objectType)
                .setObjectId(objectId == null ? null : String.valueOf(objectId))
                .setRouteProcessId(snapshot == null ? null : snapshot.getRouteProcessId())
                .setProcessId(snapshot == null ? null : snapshot.getProcessId())
                .setFieldCode(fieldCode)
                .setReason(reason)
                .setSuggestion(suggestion);
    }
}
