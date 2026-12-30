package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProductionPayloadId;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesHandoffExecutionScope;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.*;

/** Commands called inside the transaction of the corresponding successful business action. */
@Service
@Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
public class MesActiveOrderHandoffService {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess packagingAccess;
    @Resource private MesActiveOrderHandoffTaskMapper tasks;
    @Resource private MesProcessPoolActiveOrderMapper orders;
    @Resource private MesProProcessPoolEventMapper events;
    @Resource private MesProcessPoolSubmissionReviewMapper reviews;
    @Resource private MesProProcessPoolEventRevisionMapper revisions;
    @Resource private MesPqcInspectionTaskMapper pqcTasks;
    @Resource private MesActiveOrderHandoffOwnerResolver owners;
    @Resource private MesNcrFreezeRecipientResolver freezeRecipients;
    @Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrTaskDeadlineService deadlineService;
    @Resource private MesActiveOrderHandoffDeliveryService delivery;
    @Resource private MesActiveOrderHandoffAudit audit;
    @Resource private MesSignedReturnCorrectionResolver correctionResolver;
    @Resource private MesProcessPoolReportAllocationMapper allocations;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper workOrders;
    @Resource private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshots;

    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public List<MesActiveOrderHandoffTaskDO> listOwnTasks(Long actor) {
        require(actor!=null,"请先登录");
        return tasks.own(tenant(),actor).stream().filter(t -> "TODO".equals(t.getStatus())
                && !Boolean.TRUE.equals(t.getNotificationOnly())).toList();
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public List<MesActiveOrderHandoffTaskDO> listOwnHistory(Long actor) {
        require(actor!=null,"请先登录"); return tasks.ownHistory(tenant(),actor);
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public List<MesActiveOrderHandoffTaskDO> listOwnReturnTasks(Long actor,String leaderType) {
        require(Set.of("PRODUCTION","PQC").contains(leaderType),"退回业务类型无效");
        var own = listOwnTasks(actor).stream().filter(t -> (leaderType + "_RETURN").equals(t.getTaskType()) && current(t));
        if ("PQC".equals(leaderType)) return own.toList();
        return java.util.stream.Stream.concat(own, signerProductionReturns(actor, null).stream()).toList();
    }

    // 组长和原签名人使用同一条整改待办。临时人员即使编号与系统账号相同也不能在本人入口处理。
    private List<MesActiveOrderHandoffTaskDO> signerProductionReturns(Long actor, Long eventId) {
        return tasks.productionReturnsForSigner(tenant(), actor, eventId).stream()
                .filter(t -> "LEADER_PRODUCTION_RETURN".equals(JsonUtils.parseTree(t.getResponsibilitySnapshotJson())
                        .path("correctionOrigin").asText()))
                .toList();
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public MesActiveOrderHandoffTaskDO findOwnReturn(Long eventId,Long rejectedReviewId,Long actor) {
        var rows=listOwnTasks(actor).stream().filter(t->Set.of("PRODUCTION_RETURN","PQC_RETURN").contains(t.getTaskType())
                &&"PROCESS_POOL_EVENT".equals(t.getSourceType())&&Objects.equals(eventId,t.getSourceId())
                &&Objects.equals(rejectedReviewId,t.getRoundId())&&"TODO".equals(t.getStatus())).toList();
        if (rows.stream().noneMatch(t -> "PQC_RETURN".equals(t.getTaskType()))) {
            var assigned = signerProductionReturns(actor, eventId).stream()
                    .filter(t -> Objects.equals(t.getRoundId(), rejectedReviewId)).toList();
            if (!assigned.isEmpty()) {
                require(rows.isEmpty() && assigned.size() == 1, "原报工退回轮次存在多笔整改待办");
                var task = assigned.get(0);
                var original = event(eventId);
                var previous = reviews.selectLatestByEventIdForUpdate(eventId);
                require(Objects.equals(owners.originalActor(original), actor) && previous != null
                        && Objects.equals(previous.getId(), rejectedReviewId), "仅原签名人可更正当前驳回轮次");
                var currentTask = requireProductionReturnRound(original, previous);
                require(Objects.equals(currentTask.getId(), task.getId()), "原退回交接已变化，请刷新");
                return currentTask;
            }
        }
        require(rows.size()==1,"该本人退回任务不存在、已完成或已关闭");
        var task=rows.get(0); access(task,actor); require(current(task),"旧周期退回任务禁止办理"); return task;
    }

    public void completeReturnAndScheduleReview(Long eventId,Long rejectedReviewId,Long revisionId,Long actorUserId) {
        audit.lock(); var task=findOwnReturn(eventId,rejectedReviewId,actorUserId);
        var revision=revisions.selectById(revisionId); var event=event(eventId); var previous=reviews.selectById(rejectedReviewId);
        require(previous!=null&&Objects.equals(previous.getEventId(),eventId)&&"REJECTED".equals(previous.getReviewStatus())
                &&Objects.equals(previous.getTenantId(),tenant()),"原正式拒绝记录不匹配");
        require(revision!=null&&Objects.equals(revision.getTenantId(),tenant())&&Objects.equals(revision.getEventId(),eventId)
                &&"EFFECTIVE".equals(revision.getRevisionStatus())&&Objects.equals(revision.getModifiedByUserId(),actorUserId)
                &&Objects.equals(revision.getRevisionSignatureUserId(),actorUserId)&&revision.getRevisionSignatureId()!=null
                &&revision.getRevisionSignatureId()>0,"本人更正缺少有效签名版本");
        var after=JsonUtils.parseTree(revision.getAfterPayload());
        require(after.path("supersededReviewId").isIntegralNumber()
                &&Objects.equals(after.path("supersededReviewId").longValue(),rejectedReviewId)
                &&Objects.equals(MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(event.getRawPayload()),
                    MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(revision.getAfterPayload())),"更正版本未正式覆盖原退回记录");
        var signature=JsonUtils.parseObject(revision.getRevisionSignatureSnapshot(),MesProBatchRecordExecutionFieldAuditSignatureResult.class);
        require(signature!=null&&signature.getSignedAt()!=null&&Objects.equals(signature.getActorId(),actorUserId)
                &&Objects.equals(signature.getSignatureId(),revision.getRevisionSignatureId()),"本人更正签名快照不匹配");
        correctionResolver.verifyRevision(event,previous,revision,actorUserId);
        var order=order(task.getActiveOrderId(),true);
        String type=task.getTaskType().replace("_RETURN","_REVIEW");
        Long routeProcessId=submissionRouteProcess(event,order);
        require(Objects.equals(task.getRouteProcessId(),routeProcessId),"本人退回工序与原正式提交来源不一致");
        close(task,actorUserId,revisionId,"DONE");
        // The original rejected review owns this round; current responsibility edits cannot redirect it.
        owners.user(previous.getLeaderUserId(),"mes:pro-process-pool-team-leader:review");
        createCorrectionRound(order,type,EVENT_SIGNED_REVISION,eventId,revisionId,previous.getLeaderUserId().toString(),actorUserId,
                false,revision.getChangeReason(),routeProcessId,false,"OWN_RETURN_CORRECTION");
    }

    /** Existing formal leader correction has its own frozen origin; it never impersonates an own return. */
    public void completeLeaderPqcCorrectionAndScheduleReview(Long eventId,Long rejectedReviewId,Long revisionId,Long actor) {
        audit.lock();var event=event(eventId);var previous=reviews.selectById(rejectedReviewId);
        var latestReview=reviews.selectLatestByEventIdForUpdate(eventId);
        require(previous!=null&&latestReview!=null&&Objects.equals(latestReview.getId(),rejectedReviewId),"组长补正必须绑定最新原拒绝记录");
        var revision=revisions.selectById(revisionId);require(revision!=null,"组长正式补正版本不存在");
        var latestRevisions=revisions.selectListByEventId(eventId);
        require(!latestRevisions.isEmpty()&&Objects.equals(latestRevisions.get(0).getId(),revisionId),"组长补正版本已被后续版本覆盖");
        correctionResolver.verifyLeaderPqcRevision(event,previous,revision,actor);
        var order=order(active(event),true);
        Long routeProcessId=submissionRouteProcess(event,order);
        var returned=tasks.byIdentity(order.getId(),"PQC_RETURN","PROCESS_POOL_EVENT",eventId,rejectedReviewId);
        require(returned!=null&&Objects.equals(returned.getTenantId(),tenant())
                &&Objects.equals(returned.getRouteProcessId(),routeProcessId)
                &&candidates(returned.getCandidateUserSnapshot()).equals(List.of(owners.originalActor(event))),"组长补正缺少原正式本人退回记录");
        if ("TODO".equals(returned.getStatus())) {
            require(tasks.isCurrentTodo(tenant(),returned.getId()), "原退回交接已失效，禁止组长补正");
        }
        close(returned,actor,revisionId,"DONE");
        owners.user(previous.getLeaderUserId(),"mes:pro-process-pool-team-leader:review");
        createCorrectionRound(order,"PQC_REVIEW",EVENT_SIGNED_REVISION,eventId,revisionId,previous.getLeaderUserId().toString(),actor,
                false,revision.getChangeReason(),routeProcessId,false,"LEADER_PQC_CORRECTION");
    }

    public void productionReady(Long activeOrderId,Long actor) {
        prepareProductionHandoffs(activeOrderId,actor,true);
    }

    private void prepareProductionHandoffs(Long activeOrderId,Long actor,boolean atOrderJoin) {
        audit.lock(); var order=order(activeOrderId,true);
        String receivers=owners.productionEmployees(order);
        // Each formal employee owns their initial action; another employee's first submit cannot consume it.
        for (Long receiver : candidates(receivers))
            create(order,"PRODUCTION_HANDOFF","ACTIVE_ORDER",activeOrderId,receiver,receiver.toString(),actor,false,
                    "当轮正式人员责任已确认，请接手生产",null,false,null,atOrderJoin);
        for (var pqc : pqcTasks.selectInitialListByActiveOrderId(activeOrderId))
            if ("PENDING".equals(pqc.getTaskStatus())) preparePqcHandoff(pqc.getId(),actor,atOrderJoin);
    }

    /** The inspection task is the source identity, independent of notification delivery. */
    public void pqcReady(Long pqcTaskId,Long actor) {
        preparePqcHandoff(pqcTaskId,actor,false);
    }

    private void preparePqcHandoff(Long pqcTaskId,Long actor,boolean atOrderJoin) {
        audit.lock(); var pqc=pqcTasks.selectById(pqcTaskId);
        require(pqc!=null&&Objects.equals(pqc.getTenantId(),tenant()),"PQC正式任务不存在");
        var order=order(pqc.getActiveOrderId(),true); pqcRouteProcess(pqc,order);
        require("PENDING".equals(pqc.getTaskStatus()),"只有待检验的正式任务可以创建个人接手");
        require(initialInspection(pqc, order), "只有当前有效范围的检验可以创建接手");
        create(order,"PQC_HANDOFF","PQC_INSPECTION_TASK",pqcTaskId,pqcTaskId,
                owners.pqcEmployees(),actor,false,"请完成整单本轮全部适用工序检验并签名提交",null,false,null,atOrderJoin);
    }

    private static boolean initialInspection(MesPqcInspectionTaskDO task, MesProcessPoolActiveOrderDO order) {
        return Integer.valueOf(1).equals(task.getInspectionGroupNo()) && Integer.valueOf(1).equals(task.getRoundNo())
                && !Boolean.TRUE.equals(task.getSuperseded()) && task.getBusinessDate() != null
                && ((order.getJoinedAt() != null && order.getJoinedAt().toLocalDate().equals(task.getBusinessDate()))
                    || (task.getDailyProductionQuantity() != null && task.getDailyProductionQuantity() > 0
                        && ("FIRST".equals(task.getInspectionType()) || "PATROL".equals(task.getInspectionType()))));
    }

    public void cancelPqcHandoff(Long pqcTaskId,Long actor) {
        audit.lock(); var pqc=pqcTasks.selectById(pqcTaskId);
        require(pqc!=null&&Objects.equals(pqc.getTenantId(),tenant())&&"CANCELLED".equals(pqc.getTaskStatus()),"PQC撤销来源无效");
        var task=tasks.byIdentity(pqc.getActiveOrderId(),"PQC_HANDOFF","PQC_INSPECTION_TASK",pqcTaskId,pqcTaskId);
        if(task!=null) { validate(task); close(task,actor,pqcTaskId,"CANCELED"); }
    }

    public void restorePqcHandoff(Long pqcTaskId,Long actor) {
        audit.lock(); var pqc=pqcTasks.selectById(pqcTaskId);
        require(pqc!=null&&Objects.equals(pqc.getTenantId(),tenant())&&"PENDING".equals(pqc.getTaskStatus()),"PQC恢复来源无效");
        var order=order(pqc.getActiveOrderId(),true); pqcRouteProcess(pqc,order);
        require(executionOpen(order), "已完工或放行的订单不能恢复接手");
        if (!initialInspection(pqc, order)) return; // 恢复巡检记录不等于恢复非首批接手。
        var existing=tasks.byIdentity(order.getId(),"PQC_HANDOFF","PQC_INSPECTION_TASK",pqcTaskId,pqcTaskId);
        if(existing==null) { pqcReady(pqcTaskId,actor); return; }
        var task=tasks.lock(existing.getId()); validate(task);
        require(Objects.equals(task.getTenantId(),tenant()) && "CANCELED".equals(task.getStatus())
                && Objects.equals(task.getCompletionSourceId(),pqcTaskId), "PQC接手并非原巡检撤销任务");
        require(tasks.reopen(tenant(),task.getId(),task.getRowVersion())==1,"PQC接手版本变化，请刷新");
        audit.append("task-restored",getClass().getName()+"#restorePqcHandoff","MES_HANDOFF_TASK",task.getId(),
                task.getRowVersion()+1,task,tasks.selectById(task.getId()),"正式巡检轮次恢复，沿用原冻结责任");
    }

    /** 旧的普通驳回待办仅留在原办理入口，不能接管生产作业。按正式复核轮次区分撤回批准。 */
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public Set<Long> productionWithdrawalTaskIds(List<MesActiveOrderHandoffTaskDO> rows) {
        var returns = rows.stream().filter(task -> "TODO".equals(task.getStatus()) &&
                (("PRODUCTION_REVIEW".equals(task.getTaskType()) && EVENT_REJECTED_REVIEW.equals(task.getSourceType()))
                || ("PRODUCTION_RETURN".equals(task.getTaskType()) && "PROCESS_POOL_EVENT".equals(task.getSourceType())))).toList();
        if (returns.isEmpty()) return Set.of();
        var byId = reviews.selectBatchIds(returns.stream().map(MesActiveOrderHandoffTaskDO::getRoundId).distinct().toList())
                .stream().collect(java.util.stream.Collectors.toMap(MesProcessPoolSubmissionReviewDO::getId, r -> r));
        Set<Long> ids = new HashSet<>();
        for (var task : returns) {
            var review = byId.get(task.getRoundId());
            require(review != null && Objects.equals(tenant(), review.getTenantId())
                    && Objects.equals(task.getSourceId(), review.getEventId())
                    && "PRODUCTION".equals(review.getLeaderType()) && "REJECTED".equals(review.getReviewStatus()),
                    "生产整改待办与原复核轮次不一致");
            if (review.withdrawsProductionApproval()) ids.add(task.getId());
        }
        return ids;
    }

    public void requireNoPendingProductionReturn(Long activeOrderId, Long routeProcessId, Long employeeId, String domain) {
        var pending = tasks.pendingProductionReturns(tenant(), activeOrderId, routeProcessId);
        var withdrawals = productionWithdrawalTaskIds(pending);
        for (var task : pending) {
            if (!withdrawals.contains(task.getId())) continue;
            var original = event(task.getSourceId());
            if (!Objects.equals(original.getActualEmployeeId(), employeeId)) continue;
            require(!Objects.equals(owners.submissionIdentity(original).domain(), domain),
                    "本工序有已撤回批准的报工，请刷新后先修改原报工并重新提交。");
        }
    }

    public void productionSubmitted(Long activeOrderId,Long eventId,Long actor) {
        audit.lock(); var order=order(activeOrderId,true); var event=event(eventId);
        require("PRODUCTION_SUBMIT".equals(event.getEventType())&&Objects.equals(activeOrderId,active(event)),"生产提交与活跃周期不一致");
        var identity=owners.submissionIdentity(event); require(Objects.equals(identity.signerId(),actor),"生产提交接手人与原签名人不一致");
        Long reviewLeader = owners.submissionProductionLeader(event, order);
        // Cross-team work does not consume the original team's personal task.
        if(identity.isSystemUser() && Objects.equals(reviewLeader, order.getLeaderUserId()))
            closeMatching(activeOrderId,"PRODUCTION_HANDOFF","ACTIVE_ORDER",activeOrderId,actor,eventId);
        Long operator=identity.isSystemUser()?actor:identity.operatorId();
        createDefaultRound(order,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",eventId,eventId,reviewLeader.toString(),operator,false,
                "本人生产提交已完成，请组长签名复核",event.getRouteProcessId(),false);
    }
    public void pqcSubmitted(Long pqcTaskId,Long eventId,Long actor) {
        audit.lock(); var event=event(eventId); var pqc=owners.pqcTask(event);
        require(Objects.equals(pqc.getId(),pqcTaskId)&&"SUBMITTED".equals(pqc.getTaskStatus()),"PQC提交正式任务来源不一致");
        require(Objects.equals(owners.originalActor(event),actor),"PQC提交接手人与原签名人不一致");
        var order=order(pqc.getActiveOrderId(),true);
        Long routeProcessId=submissionRouteProcess(event,order);
        owners.qualifiedPqcSubmitter(actor);
        Long leader = owners.pqcLeader(event);
        var handoff=tasks.byIdentity(order.getId(),"PQC_HANDOFF","PQC_INSPECTION_TASK",pqcTaskId,pqcTaskId);
        // An authorized substitute may finish the shared inspection; retain the actual signed actor.
        if(handoff!=null) { validate(handoff); close(handoff,actor,eventId,"DONE"); }
        createDefaultRound(order,"PQC_REVIEW","PROCESS_POOL_EVENT",eventId,eventId,
                leader.toString(),actor,false,
                "本人PQC检验提交已完成，请组长签名复核",routeProcessId,false);
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public void assertCanReviewPqcEvent(Long eventId,Long sourceRevisionId,Long actor) {
        var event=event(eventId);var pqc=owners.pqcTask(event);
        String source=sourceRevisionId==null?"PROCESS_POOL_EVENT":EVENT_SIGNED_REVISION;
        Long round=sourceRevisionId==null?eventId:sourceRevisionId;
        if(sourceRevisionId!=null) {
            var revision=revisions.selectById(sourceRevisionId);
            require(revision!=null&&Objects.equals(revision.getTenantId(),tenant())
                    &&Objects.equals(revision.getEventId(),eventId)&&"EFFECTIVE".equals(revision.getRevisionStatus()),
                    "PQC复核补正轮次不是原事件的有效正式版本");
        }
        var task=tasks.byIdentity(pqc.getActiveOrderId(),"PQC_REVIEW",source,eventId,round);
        require(task!=null&&Objects.equals(task.getSourceType(),source)&&Objects.equals(task.getRoundId(),round),"PQC当前复核轮次缺少正式冻结责任");
        validate(task);
        // DONE 仅供签名复核的幂等重放；不得把取消或过期的待办用于新复核。
        require("DONE".equals(task.getStatus()) || tasks.isCurrentTodo(tenant(), task.getId()),
                "PQC复核已结束或不属于当前有效范围，禁止办理");
        require(owners.frozenPqcReviewers(event,task).contains(actor),"当前账号不是本事件冻结的PQC复核办理人");
        owners.user(actor,"mes:pro-process-pool-team-leader:review");
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public Set<Long> listOwnPqcReviewEventIds(Long actor) {
        return listOwnPqcReviewEventIds(actor, null, null);
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public Set<Long> listOwnPqcReviewEventIds(Long actor, Long eventId, Long workOrderId) {
        return listOwnPqcReviewEventIds(actor, eventId, workOrderId, null, eventId != null);
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public Set<Long> listOwnPqcReviewEventIds(Long actor, Long eventId, Long workOrderId, String workOrderCode) {
        return listOwnPqcReviewEventIds(actor, eventId, workOrderId, workOrderCode, false);
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public Set<Long> listOwnPqcReviewEventIds(Long actor, Long eventId, Long workOrderId, String workOrderCode,
                                              boolean history) {
        owners.user(actor,"mes:pro-process-pool-team-leader:review");
        var rows=tasks.selectList(pqcReviewResponsibilities(actor, history)
                .eq(eventId != null, MesActiveOrderHandoffTaskDO::getSourceId, eventId)
                .apply(workOrderId != null || (workOrderCode != null && !workOrderCode.isBlank()), "EXISTS (SELECT 1 FROM mes_pro_process_pool_event scoped_event"
                        + " WHERE scoped_event.id=mes_active_order_handoff_task.source_id"
                        + " AND scoped_event.tenant_id=mes_active_order_handoff_task.tenant_id"
                        + " AND scoped_event.deleted=FALSE"
                        + " AND ({0} IS NULL OR scoped_event.work_order_id={0})"
                        + " AND ({1} IS NULL OR EXISTS (SELECT 1 FROM mes_pro_work_order scoped_order"
                        + " WHERE scoped_order.id=scoped_event.work_order_id"
                        + " AND scoped_order.tenant_id=scoped_event.tenant_id AND scoped_order.deleted=FALSE"
                        + " AND scoped_order.code LIKE CONCAT('%',{1},'%'))))",
                        workOrderId, workOrderCode == null || workOrderCode.isBlank() ? null : workOrderCode.trim()));
        return frozenPqcReviewEvents(actor, rows);
    }
    public void validatePqcReviewReader(Long actor) {
        owners.user(actor,"mes:pro-process-pool-team-leader:review");
    }
    public Set<Long> validateOwnPqcReviewEvents(Long actor, Set<Long> eventIds) {
        if(eventIds.isEmpty())return Set.of();
        return frozenPqcReviewEvents(actor, tasks.selectList(pqcReviewResponsibilities(actor, false)
                .in(MesActiveOrderHandoffTaskDO::getSourceId,eventIds)));
    }

    private LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO> pqcReviewResponsibilities(Long actor, boolean history) {
        var query = new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>();
        query.eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant())
                .eq(MesActiveOrderHandoffTaskDO::getTaskType, "PQC_REVIEW")
                .apply("LOCATE(CONCAT(',',{0},','),CONCAT(',',candidate_user_snapshot,','))>0",actor);
        if (history) {
            // 详情和历史保留原冻结责任，包括从未办理就随完工终止的任务；不据此授权写入。
            query.in(MesActiveOrderHandoffTaskDO::getStatus, "TODO", "DONE", "CANCELED")
                    .exists("SELECT 1 FROM mes_pro_process_pool_event e WHERE e.id=mes_active_order_handoff_task.source_id"
                            + " AND e.tenant_id=mes_active_order_handoff_task.tenant_id AND e.deleted=FALSE")
                    .exists("SELECT 1 FROM mes_pro_process_pool_active_order a WHERE a.id=mes_active_order_handoff_task.active_order_id"
                            + " AND a.tenant_id=mes_active_order_handoff_task.tenant_id AND a.deleted=FALSE");
        } else {
            // 这是整组签名的授权集合，不是个人待办。补正再审仍要核对同组已通过成员的冻结责任。
            query.in(MesActiveOrderHandoffTaskDO::getStatus, "TODO", "DONE").apply(MesHandoffExecutionScope.CURRENT_SQL);
        }
        return query;
    }

    private Set<Long> frozenPqcReviewEvents(Long actor, List<MesActiveOrderHandoffTaskDO> rows) {
        require(rows!=null,"PQC本人冻结复核责任查询失败");
        if(rows.isEmpty())return Set.of();
        for(var task:rows){access(task,actor);validate(task);}
        return owners.frozenPqcReviewEventIds(rows,events.selectBatchIds(rows.stream()
                .map(MesActiveOrderHandoffTaskDO::getSourceId).collect(java.util.stream.Collectors.toSet())),actor);
    }
    public void reviewed(Long eventId,Long reviewId) {
        audit.lock(); var event=event(eventId); var review=reviews.selectById(reviewId);
        require(review!=null&&Objects.equals(tenant(),review.getTenantId())&&Objects.equals(eventId,review.getEventId())
                &&review.getReviewSignatureId()!=null&&review.getReviewSignatureId()>0
                &&Objects.equals(review.getLeaderUserId(),review.getReviewSignatureUserId()),"组长正式复核签名来源不一致");
        boolean production="PRODUCTION_SUBMIT".equals(event.getEventType()); var order=order(active(event),true);
        var latest=reviews.selectLatestByEventIdForUpdate(eventId);
        require(latest!=null&&Objects.equals(latest.getId(),reviewId),"旧复核轮次禁止关闭或创建新轮交接");
        Long routeProcessId=submissionRouteProcess(event,order);
        Long round=review.getSourceRevisionId()==null?eventId:review.getSourceRevisionId();
        boolean withdrawal = production && review.withdrawsProductionApproval();
        if (withdrawal) {
            // A signed rejection revokes a previous approval. Its return round is reviewId;
            // the previous review task must remain completed by the previous approval.
            var approval=reviews.selectById(review.getSupersededReviewId());
            require(approval!=null&&Objects.equals(tenant(),approval.getTenantId())
                    &&Objects.equals(eventId,approval.getEventId())&&"APPROVED".equals(approval.getReviewStatus())
                    &&Objects.equals(review.getLeaderUserId(),approval.getLeaderUserId())
                    &&Objects.equals(review.getLeaderType(),approval.getLeaderType())
                    &&approval.getReviewSignatureId()!=null&&approval.getReviewSignatureId()>0
                    &&Objects.equals(approval.getLeaderUserId(),approval.getReviewSignatureUserId())
                    &&approval.getReviewRound()!=null&&review.getReviewRound()!=null
                    &&review.getReviewRound()==approval.getReviewRound()+1,"批准撤销必须来自上一正式批准并创建新的拒绝轮次");
            Long approvalRound=approval.getSourceRevisionId()==null?eventId:approval.getSourceRevisionId();
            var approvedTask=tasks.byIdentity(order.getId(),"PRODUCTION_REVIEW",
                    approval.getSourceRevisionId()==null?"PROCESS_POOL_EVENT":EVENT_SIGNED_REVISION,eventId,approvalRound);
            require(approvedTask!=null&&"DONE".equals(approvedTask.getStatus())
                    &&Objects.equals(approvedTask.getCompletedBy(),approval.getLeaderUserId()),"批准撤销缺少已完成的原复核交接");
            close(approvedTask,approval.getLeaderUserId(),approval.getId(),"DONE");
        } else {
            closeReviewRound(order.getId(),production?"PRODUCTION_REVIEW":"PQC_REVIEW",
                    review.getSourceRevisionId()==null?"PROCESS_POOL_EVENT":EVENT_SIGNED_REVISION,eventId,round,review.getLeaderUserId(),reviewId);
        }
        if("REJECTED".equals(review.getReviewStatus())) {
            require(review.getReviewRemark()!=null&&!review.getReviewRemark().isBlank(),"退回原因不能为空");
            var identity=owners.submissionIdentity(event);
            // 普通生产驳回已撤销产量分配。保留签名和原因，现场沟通后由实际员工另行报工。
            if (production && !withdrawal) {
                require(identity.isSystemUser() || Objects.equals(owners.profileProductionLeader(event), review.getLeaderUserId()),
                        "临时人员退回原生产组长责任不一致");
                return;
            }
            if (production && identity.isSystemUser()) {
                createCorrectionRound(order,"PRODUCTION_REVIEW",EVENT_REJECTED_REVIEW,eventId,reviewId,review.getLeaderUserId().toString(),
                        review.getLeaderUserId(),false,"生产记录已退回，请责任组长整改并由原员工确认签名："+review.getReviewRemark(),routeProcessId,false,"LEADER_PRODUCTION_RETURN");
            } else if(identity.isSystemUser()) createDefaultRound(order,production?"PRODUCTION_RETURN":"PQC_RETURN","PROCESS_POOL_EVENT",eventId,reviewId,
                    identity.signerId().toString(),review.getLeaderUserId(),false,review.getReviewRemark(),routeProcessId,false);
            else {
                require(production && Objects.equals(owners.profileProductionLeader(event),review.getLeaderUserId()),"临时人员退回原生产组长责任不一致");
                createCorrectionRound(order,"PRODUCTION_REVIEW",EVENT_REJECTED_REVIEW,eventId,reviewId,review.getLeaderUserId().toString(),
                        review.getLeaderUserId(),false,"临时人员报工退回，请责任组长更正后重新签名复核："+review.getReviewRemark(),routeProcessId,false,"LEADER_PROFILE_RETURN");
            }
        } else {
            require("APPROVED".equals(review.getReviewStatus()),"正式复核结果无效");
            if(production) closeDecisionHandoff(order.getId(),review.getLeaderUserId(),reviewId);

        }
    }

    /** Supports the existing employee-addressed return and the new leader-addressed return explicitly. */
    public MesActiveOrderHandoffTaskDO requireProductionLeaderReturn(MesProProcessPoolEventDO event,
            MesProcessPoolSubmissionReviewDO previous, Long actor) {
        require(previous != null && Objects.equals(previous.getLeaderUserId(), actor),
                "生产整改必须由原退回轮次的责任组长办理");
        owners.user(actor,"mes:pro-process-pool:event-revision:update");
        return requireProductionReturnRound(event, previous);
    }

    /** 两个入口先分别验证办理人，再核对同一笔驳回的归属；本人更正不会获得组长权限。 */
    private MesActiveOrderHandoffTaskDO requireProductionReturnRound(MesProProcessPoolEventDO event,
            MesProcessPoolSubmissionReviewDO previous) {
        Long leader = previous.getLeaderUserId();
        require(leader != null && Objects.equals(previous.getTenantId(),tenant())
                && "REJECTED".equals(previous.getReviewStatus()) && "PRODUCTION".equals(previous.getLeaderType())
                && Objects.equals(previous.getEventId(),event.getId())
                && "PRODUCTION_SUBMIT".equals(event.getEventType()) && owners.submissionIdentity(event).isSystemUser(),
                "生产整改与原员工签名或驳回轮次不一致");
        var order = order(active(event),true);
        require(Objects.equals(owners.submissionProductionLeader(event,order),leader),"生产整改员工不属于当前责任组长");
        var leaderTask=tasks.byIdentity(order.getId(),"PRODUCTION_REVIEW",EVENT_REJECTED_REVIEW,event.getId(),previous.getId());
        var employeeTask=tasks.byIdentity(order.getId(),"PRODUCTION_RETURN","PROCESS_POOL_EVENT",event.getId(),previous.getId());
        var pending=java.util.stream.Stream.of(leaderTask,employeeTask).filter(Objects::nonNull)
                .filter(t->"TODO".equals(t.getStatus())).toList();
        require(pending.size()==1,"原退回轮次缺少唯一有效整改任务");
        var task=pending.get(0);
        require(Objects.equals(task.getTenantId(),tenant()) && current(task) && tasks.isCurrentTodo(tenant(),task.getId())
                && Objects.equals(task.getWorkOrderId(),event.getWorkOrderId())
                && Objects.equals(task.getRouteProcessId(),event.getRouteProcessId()),"整改任务与原工单工序不一致");
        if ("PRODUCTION_RETURN".equals(task.getTaskType())) {
            require(candidates(task.getCandidateUserSnapshot()).equals(List.of(event.getSignatureUserId())),"历史生产退回任务原签名人不一致");
        } else {
            access(task,leader);
            require("LEADER_PRODUCTION_RETURN".equals(JsonUtils.parseTree(task.getResponsibilitySnapshotJson()).path("correctionOrigin").asText()),
                    "生产整改缺少正式组长办理来源");
        }
        return task;
    }

    public MesActiveOrderHandoffTaskDO requireWrongEmployeeReturn(MesProProcessPoolEventDO event,
            MesProcessPoolSubmissionReviewDO review, Long actor) {
        require(Objects.equals(actor, review.getLeaderUserId()) && Objects.equals(review.getTenantId(), tenant())
                && Objects.equals(review.getEventId(), event.getId()) && "PRODUCTION".equals(review.getLeaderType())
                && "REJECTED".equals(review.getReviewStatus()) && "PRODUCTION_SUBMIT".equals(event.getEventType()),
                "仅原生产组长可结束本轮误报整改");
        if (owners.submissionIdentity(event).isSystemUser()) {
            return requireProductionReturnRound(event, review);
        }
        var order = order(active(event), true);
        var task = tasks.byIdentity(order.getId(), "PRODUCTION_REVIEW", EVENT_REJECTED_REVIEW, event.getId(), review.getId());
        access(task, actor);
        require(Objects.equals(actor, owners.profileProductionLeader(event)) && current(task)
                && "TODO".equals(task.getStatus()) && tasks.isCurrentTodo(tenant(), task.getId())
                && Objects.equals(task.getWorkOrderId(), event.getWorkOrderId())
                && Objects.equals(task.getRouteProcessId(), event.getRouteProcessId())
                && "LEADER_PROFILE_RETURN".equals(JsonUtils.parseTree(task.getResponsibilitySnapshotJson()).path("correctionOrigin").asText()),
                "临时人员报工整改已变化，请刷新");
        return task;
    }

    public void cancelWrongEmployeeReturn(MesActiveOrderHandoffTaskDO task, Long actor, Long signatureId) {
        require(signatureId != null && signatureId > 0, "结束误报整改缺少组长签名");
        close(task, actor, signatureId, "CANCELED", LocalDateTime.now(),
                "员工选错，原组长签名结束报工整改，签名编号 " + signatureId);
    }

    public void completeApprovedProductionCorrection(Long eventId, Long reviewId, Long revisionId, Long actor) {
        audit.lock();
        var event = event(eventId);
        var previous = reviews.selectLatestByEventIdForUpdate(eventId);
        require(previous != null && Objects.equals(previous.getId(), reviewId), "生产更正原通过轮次已变化");
        var revision = revisions.selectById(revisionId);
        correctionResolver.verifyApprovedProductionRevision(event, previous, revision, actor);
        var latest = revisions.selectListByEventId(eventId);
        require(!latest.isEmpty() && Objects.equals(latest.get(0).getId(), revisionId), "生产更正版本已被覆盖");
        createCorrectionRound(order(active(event), true), "PRODUCTION_REVIEW", EVENT_SIGNED_REVISION, eventId, revisionId,
                previous.getLeaderUserId().toString(), actor, false, "已通过生产记录已签名更正，请重新审核新版本",
                event.getRouteProcessId(), false, "APPROVED_PRODUCTION_CORRECTION");
    }

    public void completeProductionLeaderReturnCorrection(Long eventId, Long rejectedReviewId, Long revisionId, Long actor) {
        audit.lock(); var event=event(eventId); var previous=reviews.selectLatestByEventIdForUpdate(eventId);
        require(previous!=null && Objects.equals(previous.getId(),rejectedReviewId),"生产整改退回轮次已变化");
        var task=requireProductionLeaderReturn(event,previous,actor);
        var revision=revisions.selectById(revisionId);
        correctionResolver.verifyProductionLeaderRevision(event,previous,revision,actor);
        var latestRevisions=revisions.selectListByEventId(eventId);
        require(!latestRevisions.isEmpty() && Objects.equals(latestRevisions.get(0).getId(),revisionId),
                "生产整改版本已被后续版本覆盖");
        // Consume the original task, including historical employee-addressed tasks; never duplicate the report.
        close(task,actor,revisionId,"DONE");
        createCorrectionRound(order(task.getActiveOrderId(),true),"PRODUCTION_REVIEW",EVENT_SIGNED_REVISION,eventId,revisionId,
                previous.getLeaderUserId().toString(),actor,false,"生产记录已由原员工确认签名，请复核整改新版本",
                event.getRouteProcessId(),false,"LEADER_PRODUCTION_CORRECTION");
    }

    public void completeProfileLeaderCorrection(Long eventId, Long rejectedReviewId, Long revisionId, Long actor) {
        audit.lock(); var event=event(eventId); var previous=reviews.selectById(rejectedReviewId);
        var latest=reviews.selectLatestByEventIdForUpdate(eventId); var revision=revisions.selectById(revisionId);
        require(previous!=null && latest!=null && Objects.equals(latest.getId(),rejectedReviewId)
                && Objects.equals(actor,previous.getLeaderUserId()) && Objects.equals(actor,owners.profileProductionLeader(event)),
                "临时人员组长更正必须绑定当前原拒绝轮次");
        require(revision!=null && Objects.equals(revision.getEventId(),eventId) && Objects.equals(revision.getTenantId(),tenant())
                && Objects.equals(revision.getModifiedByUserId(),actor) && Objects.equals(revision.getRevisionSignatureUserId(),actor)
                && "EFFECTIVE".equals(revision.getRevisionStatus()), "责任组长更正未形成正式签名版本");
        var latestRevisions=revisions.selectListByEventId(eventId);
        require(!latestRevisions.isEmpty() && Objects.equals(latestRevisions.get(0).getId(),revisionId),"组长补正版本已被后续版本覆盖");
        correctionResolver.verifyProfileLeaderRevision(event,previous,revision,actor);
        var order=order(active(event),true);
        var returned=tasks.byIdentity(order.getId(),"PRODUCTION_REVIEW",EVENT_REJECTED_REVIEW,eventId,rejectedReviewId);
        access(returned,actor);
        require("LEADER_PROFILE_RETURN".equals(JsonUtils.parseTree(returned.getResponsibilitySnapshotJson()).path("correctionOrigin").asText()),
                "临时人员组长补正缺少原正式退回来源");
        if ("TODO".equals(returned.getStatus())) {
            require(tasks.isCurrentTodo(tenant(),returned.getId()), "原退回交接已失效，禁止组长补正");
        }
        close(returned,actor,revisionId,"DONE");
        createCorrectionRound(order,"PRODUCTION_REVIEW",EVENT_SIGNED_REVISION,eventId,revisionId,actor.toString(),actor,false,
                "临时人员报工已由责任组长签名更正，请对新版本独立复核",event.getRouteProcessId(),false,"LEADER_PROFILE_CORRECTION");
    }

    /** A shared event keeps its original review cycle; downstream work belongs to formal allocation targets. */
    public void allocationReviewed(Long eventId, Long reviewId, Collection<MesProcessPoolReportAllocationDO> targets) {
        audit.lock(); var event = event(eventId); var review = reviews.selectById(reviewId);
        var latest = reviews.selectLatestByEventIdForUpdate(eventId);
        require("PRODUCTION_SUBMIT".equals(event.getEventType()) && review != null
                && Objects.equals(tenant(), review.getTenantId()) && Objects.equals(eventId, review.getEventId())
                && "APPROVED".equals(review.getReviewStatus()) && review.getReviewSignatureId() != null
                && review.getReviewSignatureId() > 0 && Objects.equals(review.getLeaderUserId(), review.getReviewSignatureUserId())
                && latest != null && Objects.equals(reviewId, latest.getId()), "分配交接缺少当轮正式生产复核签名");
        var source = order(active(event), false);
        Long round = review.getSourceRevisionId() == null ? eventId : review.getSourceRevisionId();
        var reviewTask = tasks.byIdentity(source.getId(), "PRODUCTION_REVIEW", review.getSourceRevisionId()==null?"PROCESS_POOL_EVENT":EVENT_SIGNED_REVISION, eventId, round);
        access(reviewTask, review.getLeaderUserId());
        require("ACTIVE".equals(source.getActiveStatus()) || ("DONE".equals(reviewTask.getStatus())
                && Objects.equals(reviewId, reviewTask.getCompletionSourceId())), "归档源周期不能产生新的复核动作");
        close(reviewTask, review.getLeaderUserId(), reviewId, "DONE");
        var current = allocations.selectListByEventIdForUpdate(eventId);
        Set<Long> handled = new HashSet<>();
        for (var target : targets) {
            require(target.getId() != null && current.stream().anyMatch(a -> Objects.equals(a.getId(), target.getId())
                    && Objects.equals(a.getActiveOrderId(), target.getActiveOrderId())
                    && Objects.equals(a.getWorkOrderId(), target.getWorkOrderId())
                    && Objects.equals(a.getRouteProcessId(), target.getRouteProcessId())
                    && Objects.equals(a.getProcessId(), target.getProcessId())
                    && a.getAllocatedQuantity().compareTo(target.getAllocatedQuantity()) == 0), "PQC交接目标不是当前正式分配");
            var order = order(target.getActiveOrderId(), true);
            require(Objects.equals(order.getWorkOrderId(), target.getWorkOrderId()), "分配目标工单与正式周期不一致");
            if (!handled.add(order.getId())) continue;
            closeDecisionHandoff(order.getId(), review.getLeaderUserId(), reviewId);

        }
    }
    /** The creator explicitly selects the QA; permission possession alone never assigns responsibility. */
    public void qaReviewCreated(MesProEdhrNonconformanceReviewDO review, Long reviewer, Long initiator) {
        audit.lock();
        require(review != null && review.getId() != null && "pending_review".equals(review.getReviewStatus()),
                "仅待评审的不合格单可派发QA责任");
        require(reviewer != null && reviewer > 0,"请选择QA评审责任人");
        owners.user(reviewer,"mes:pro-edhr-nonconformance-review:dispose");
        var active = order(review.getActiveOrderId(),true);
        require(Objects.equals(active.getWorkOrderId(), review.getWorkOrderId()),"QA评审与活跃订单工单不一致");
        createDefaultRound(active,"QA_REVIEW","NONCONFORMANCE_REVIEW",review.getId(),review.getId(),
                reviewer.toString(),initiator,false,"工单/批次已冻结，不合格评审待QA处置："+review.getNonconformanceReason(),null,false);
    }
    /** Result-only ledger: freezes real affected responsibility, never another approval or execution task. */
    public void ncrFrozen(MesProEdhrNonconformanceReviewDO review, Long initiator) {
        audit.lock();
        require(review != null && review.getId() != null && Objects.equals(tenant(),review.getTenantId())
                && "pending_review".equals(review.getReviewStatus()),"冻结告知必须来自本租户正式待评审NCR");
        var active=order(review.getActiveOrderId(),true);
        require(Objects.equals(active.getWorkOrderId(),review.getWorkOrderId()),"冻结告知工单与正式周期不一致");
        // A retry uses the original frozen recipients even if responsibility has since moved.
        var existing=tasks.byIdentity(active.getId(),"NCR_FREEZE_NOTICE","NONCONFORMANCE_REVIEW",review.getId(),review.getId());
        if(existing!=null) { validate(existing); return; }
        String recipients=freezeRecipients.resolve(review);
        if(recipients.isEmpty())return; // Only QA is responsible; its original formal task already notifies it.
        createDefaultRound(active,"NCR_FREEZE_NOTICE","NONCONFORMANCE_REVIEW",review.getId(),review.getId(),
                recipients,initiator,true,"NCR "+review.getReviewCode()+" 已冻结工单/批次，暂停受影响生产、检验和放行，等待QA正式处置："
                        +review.getNonconformanceReason(),null,true);
    }
    public void assertQaCanDispose(Long reviewId,Long activeOrderId,Long actor) {
        require(reviewId!=null&&reviewId>0,"不合格评审编号缺失");
        order(activeOrderId,true);
        owners.user(actor,"mes:pro-edhr-nonconformance-review:dispose");
        var task=tasks.byIdentity(activeOrderId,"QA_REVIEW","NONCONFORMANCE_REVIEW",reviewId,reviewId);
        access(task,actor);
        require("TODO".equals(task.getStatus()) && !Boolean.TRUE.equals(task.getNotificationOnly()),"QA评审交接已关闭或不可办理");
    }
    public void qaDisposed(MesProEdhrNonconformanceReviewDO review,Long oldActiveOrderId,Long successorId,Long actor) {
        audit.lock(); var task=tasks.byIdentity(oldActiveOrderId,"QA_REVIEW","NONCONFORMANCE_REVIEW",review.getId(),review.getId());
        require("closed".equals(review.getReviewStatus())&&Objects.equals(actor,review.getQaUserId())
                &&review.getClosedAt()!=null,"QA处置尚未正式完成");
        access(task,actor);
        close(task,actor,review.getId(),"DONE",review.getClosedAt());
        var target=order(successorId==null?oldActiveOrderId:successorId,false);
        boolean voided="void".equals(review.getDisposition());
        if(successorId!=null||voided)retireCycle(oldActiveOrderId,actor,review.getId());
        Long nextLeader=owners.productionLeader(target);
        createDefaultRound(target,"QA_DECISION_HANDOFF","NONCONFORMANCE_REVIEW",review.getId(),review.getId(),
                nextLeader.toString(),actor,voided,review.getDisposition()+"："+review.getReviewOpinion(),null,voided);
        notifyFrozenRecipientsOfQaDisposition(review,oldActiveOrderId,nextLeader,actor);
        if(successorId!=null)prepareProductionHandoffs(successorId,actor,false);
    }
    private void notifyFrozenRecipientsOfQaDisposition(MesProEdhrNonconformanceReviewDO review,Long oldActiveOrderId,
            Long nextLeader,Long actor) {
        var frozen=tasks.byIdentity(oldActiveOrderId,"NCR_FREEZE_NOTICE","NONCONFORMANCE_REVIEW",review.getId(),review.getId());
        // ncrFrozen deliberately creates no separate notice when QA is the only affected person.
        if(frozen==null)return;
        validate(frozen);
        require(Objects.equals(tenant(),frozen.getTenantId())&&Objects.equals(review.getWorkOrderId(),frozen.getWorkOrderId())
                &&Objects.equals(oldActiveOrderId,frozen.getActiveOrderId())&&Objects.equals(review.getId(),frozen.getSourceId())
                &&Objects.equals(review.getId(),frozen.getRoundId()),"QA结果告知与原冻结责任不一致");
        var recipients=new TreeSet<>(candidates(frozen.getCandidateUserSnapshot()));
        recipients.remove(nextLeader); // The actual next leader already receives the formal result handoff.
        if(recipients.isEmpty())return;
        String outcome=switch(review.getDisposition()) {
            case "concession_release" -> "让步放行；请按正式业务要求继续，让步不代替PQC生产放行或上市批准";
            case "rework" -> "返工；请按新返工周期及任务办理，原周期不得继续正常生产";
            case "void" -> "作废；工单/批次停止正常推进";
            default -> throw failure("QA结果告知缺少有效正式处置结论");
        };
        createDefaultRound(order(oldActiveOrderId,false),"NCR_DISPOSITION_NOTICE","NONCONFORMANCE_REVIEW",review.getId(),review.getId(),
                MesActiveOrderHandoffOwnerResolver.snapshot(recipients),actor,true,
                "NCR "+review.getReviewCode()+" QA处置结果："+outcome+"。处置意见："+review.getReviewOpinion(),null,true);
    }
    public void retireCycle(Long activeOrderId,Long actor,Long source) {
        audit.lock(); for(var task:tasks.selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getActiveOrderId,activeOrderId).eq(MesActiveOrderHandoffTaskDO::getStatus,"TODO")))
            close(task,actor,source,"CANCELED");
    }
    public void productionLeaderContinued(Long activeOrderId,Long actor,Long businessSourceId) {
        audit.lock();require(businessSourceId!=null&&businessSourceId>0,"组长接手完成必须来自正式业务成功记录");
        var order=order(activeOrderId,true);require(Objects.equals(order.getLeaderUserId(),actor)
                || packagingAccess.canAccess(actor,order),"当前组长无权完成该订单接手");
        owners.user(actor,"mes:pro-process-pool-team-leader:review");
        closeDecisionHandoff(activeOrderId,actor,businessSourceId);
    }
    public void executionCompleted(Long activeOrderId,Long actor,Long receiptId) {
        audit.lock();
        require(receiptId != null && receiptId > 0 && "COMPLETED".equals(order(activeOrderId,true).getBusinessStatus()),
                "结束执行交接需要已完工订单和正式完工回执");
        for(var task:tasks.selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getTenantId,tenant())
                .eq(MesActiveOrderHandoffTaskDO::getActiveOrderId,activeOrderId)
                .eq(MesActiveOrderHandoffTaskDO::getNotificationOnly,false)
                .in(MesActiveOrderHandoffTaskDO::getTaskType,MesHandoffExecutionScope.EXECUTION_TYPES)
                .eq(MesActiveOrderHandoffTaskDO::getStatus,"TODO")))
            close(task,actor,receiptId,"CANCELED",LocalDateTime.now(),"订单完工，终止未办理的执行交接。完工回执：" + receiptId);
    }
    /** 只恢复本轮完工关闭、且仍指向有效执行来源的交接。先恢复订单，再按当前来源筛选。 */
    public void resumeAfterWithdrawal(Long activeOrderId, Long completedBy, Long receiptId, LocalDateTime completedAt) {
        audit.lock();
        var canceled = tasks.selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant())
                .eq(MesActiveOrderHandoffTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesActiveOrderHandoffTaskDO::getCompletionSourceId, receiptId)
                .eq(MesActiveOrderHandoffTaskDO::getCompletedBy, completedBy)
                .ge(MesActiveOrderHandoffTaskDO::getCompletedAt, completedAt)
                .eq(MesActiveOrderHandoffTaskDO::getNotificationOnly, false)
                .eq(MesActiveOrderHandoffTaskDO::getStatus, "CANCELED")
                .in(MesActiveOrderHandoffTaskDO::getTaskType, MesHandoffExecutionScope.EXECUTION_TYPES)
                .apply(MesHandoffExecutionScope.CURRENT_SQL).last("FOR UPDATE"));
        for (var task : canceled) {
            require(tasks.resumeAfterWithdrawal(tenant(), task.getId(), task.getRowVersion(), receiptId) == 1,
                    "交接任务已变化，请刷新订单");
            audit.append("task-restored", MesActiveOrderHandoffService.class.getName() + "#resumeAfterWithdrawal",
                    "MES_HANDOFF_TASK", task.getId(), task.getRowVersion() + 1, task, tasks.selectById(task.getId()),
                    "撤销完工，恢复原执行交接。完工回执：" + receiptId);
        }
    }

    private void closeDecisionHandoff(Long activeOrderId,Long actor,Long source) {
        for(var task:tasks.selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getActiveOrderId,activeOrderId).eq(MesActiveOrderHandoffTaskDO::getTaskType,"QA_DECISION_HANDOFF")
                .eq(MesActiveOrderHandoffTaskDO::getStatus,"TODO"))) {
            var activeOrder = order(activeOrderId, false);
            if (packagingAccess.canAccess(actor, activeOrder)) {
                validate(task);
                require(candidates(task.getCandidateUserSnapshot()).contains(activeOrder.getLeaderUserId()),
                        "QA结果接手责任与原工单不一致");
            } else access(task,actor);
            close(task,actor,source,"DONE");
        }
    }
    private void closeMatching(Long activeId,String type,String sourceType,Long sourceId,Long actor,Long completionSource) {
        var rows=tasks.selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getActiveOrderId,activeId).eq(MesActiveOrderHandoffTaskDO::getTaskType,type)
                .eq(MesActiveOrderHandoffTaskDO::getSourceType,sourceType).eq(MesActiveOrderHandoffTaskDO::getSourceId,sourceId)
                .eq(MesActiveOrderHandoffTaskDO::getStatus,"TODO"));
        for(var task:rows) if(candidates(task.getCandidateUserSnapshot()).contains(actor)) {
            access(task,actor); close(task,actor,completionSource,"DONE");
        }
    }
    private void closeReviewRound(Long activeId,String type,String sourceType,Long eventId,Long roundId,Long actor,Long completionSource) {
        var task=tasks.byIdentity(activeId,type,sourceType,eventId,roundId);
        access(task,actor);close(task,actor,completionSource,"DONE");
    }
    private void close(MesActiveOrderHandoffTaskDO candidate,Long actor,Long source,String state) {
        close(candidate,actor,source,state,LocalDateTime.now());
    }
    private void close(MesActiveOrderHandoffTaskDO candidate,Long actor,Long source,String state,LocalDateTime at) {
        close(candidate,actor,source,state,at,"正式业务成功关闭交接");
    }
    private void close(MesActiveOrderHandoffTaskDO candidate,Long actor,Long source,String state,LocalDateTime at,String reason) {
        var task=tasks.lock(candidate.getId()); require(task!=null&&Objects.equals(tenant(),task.getTenantId()),"交接记录不存在");
        if(!"TODO".equals(task.getStatus())) {
            require(Objects.equals(state,task.getStatus())&&Objects.equals(source,task.getCompletionSourceId()),"交接已由另一正式动作关闭"); return;
        }
        audit.lock(); require(tasks.close(tenant(),task.getId(),task.getRowVersion(),state,actor,source,at)==1,"交接版本变化，请刷新");
        var after=tasks.selectById(task.getId());audit.append("task-closed",MesActiveOrderHandoffService.class.getName()+"#close",
                "MES_HANDOFF_TASK",task.getId(),after.getRowVersion(),task,after,reason);
    }
    private MesActiveOrderHandoffTaskDO createDefaultRound(MesProcessPoolActiveOrderDO order,String type,String source,Long sourceId,Long round,
            String receivers,Long initiator,boolean notificationOnly,String reason,Long routeProcessId,boolean completed) {
        return create(order,type,source,sourceId,round,receivers,initiator,notificationOnly,reason,routeProcessId,completed,null,false);
    }
    private MesActiveOrderHandoffTaskDO createCorrectionRound(MesProcessPoolActiveOrderDO order,String type,String source,Long sourceId,Long round,
            String receivers,Long initiator,boolean notificationOnly,String reason,Long routeProcessId,boolean completed,String correctionOrigin) {
        return create(order,type,source,sourceId,round,receivers,initiator,notificationOnly,reason,routeProcessId,completed,correctionOrigin,false);
    }
    private MesActiveOrderHandoffTaskDO create(MesProcessPoolActiveOrderDO order,String type,String source,Long sourceId,Long round,
            String receivers,Long initiator,boolean notificationOnly,String reason,Long routeProcessId,boolean completed,String correctionOrigin,boolean atOrderJoin) {
        if (MesHandoffExecutionScope.EXECUTION_TYPES.contains(type)) {
            require(executionOpen(order), "已完工或放行的订单不能新增执行交接");
        }
        var existing=tasks.byIdentity(order.getId(),type,source,sourceId,round);
        if(existing!=null) {
            require(Objects.equals(existing.getCandidateUserSnapshot(),receivers),"交接重放与原冻结责任不一致");
            if(correctionOrigin!=null) require(correctionOrigin.equals(JsonUtils.parseTree(existing.getResponsibilitySnapshotJson()).path("correctionOrigin").asText()),
                    "交接重放与原正式补正来源不一致");
            return existing;
        }
        require(reason!=null&&!reason.isBlank(),"交接原因或业务意见缺失");
        var workOrder=workOrders.selectById(order.getWorkOrderId());
        require(workOrder!=null&&Objects.equals(workOrder.getTenantId(),tenant())&&workOrder.getCode()!=null&&!workOrder.getCode().isBlank(),"交接缺少正式工单编码");
        String processLabel="整单";Long processId=null;
        if(routeProcessId!=null) {
            // Publishing a new route replaces live nodes; an in-flight order keeps its frozen nodes.
            var matching=processSnapshots.selectListByActiveOrderId(order.getId()).stream()
                    .filter(snapshot->Objects.equals(snapshot.getRouteProcessId(),routeProcessId)).toList();
            require(matching.size()==1,"交接工序不属于当轮正式路线");
            var snapshot=matching.get(0);
            require(Objects.equals(snapshot.getTenantId(),tenant())
                    &&Objects.equals(snapshot.getActiveOrderId(),order.getId())
                    &&Objects.equals(snapshot.getWorkOrderId(),order.getWorkOrderId())
                    &&Objects.equals(snapshot.getRouteId(),order.getRouteId())
                    &&order.getRouteVersionId()!=null
                    &&Objects.equals(snapshot.getRouteVersionId(),order.getRouteVersionId())
                    &&snapshot.getProcessId()!=null&&snapshot.getProcessId()>0,
                    "交接工序不属于当轮正式路线");
            require(snapshot.getProcessNameSnapshot()!=null&&!snapshot.getProcessNameSnapshot().isBlank(),"交接缺少正式工序名称");
            processId=snapshot.getProcessId();processLabel=snapshot.getProcessNameSnapshot();
        }
        boolean originalSubmission="PROCESS_POOL_EVENT".equals(source)&&type.endsWith("_REVIEW");
        var initiatorIdentity=owners.initiatorSnapshot(initiator,originalSubmission?event(sourceId):null);
        var responsibility=new LinkedHashMap<String,Object>();
        // Preserve the original responsibility for submissions and NCR without dispatching personal work.
        if(atOrderJoin) responsibility.put("activeOrderJoin",true);
        responsibility.put("identityDomain","SYSTEM_USER");responsibility.put("userIds",candidates(receivers));
        responsibility.put("activeOrderId",order.getId());responsibility.put("sourceType",source);responsibility.put("sourceId",sourceId);responsibility.put("roundId",round);
        responsibility.put("workOrderId",order.getWorkOrderId());responsibility.put("workOrderCode",workOrder.getCode());
        responsibility.put("routeProcessId",routeProcessId);responsibility.put("processId",processId);responsibility.put("processName",processLabel);
        if(routeProcessId!=null) responsibility.put("routeVersionId",order.getRouteVersionId());
        if(Set.of("PROCESS_POOL_EVENT",EVENT_SIGNED_REVISION).contains(source)&&Set.of("PQC_REVIEW","PQC_RETURN").contains(type)) {
            var pqc=owners.pqcTask(event(sourceId));
            responsibility.put("pqcTaskId",pqc.getId());responsibility.put("qaProcessId",pqc.getQaProcessId());
            responsibility.put("routeVersionId",pqc.getRouteVersionId());responsibility.put("regulationVersionId",pqc.getRegulationVersionId());
        }
        if("PQC_HANDOFF".equals(type)) {
            var pqc=pqcTasks.selectById(sourceId); pqcRouteProcess(pqc,order);
            responsibility.put("pqcTaskId",pqc.getId());responsibility.put("qaProcessId",pqc.getQaProcessId());
            responsibility.put("routeVersionId",pqc.getRouteVersionId());responsibility.put("regulationVersionId",pqc.getRegulationVersionId());
            responsibility.put("inspectionType",pqc.getInspectionType());responsibility.put("roundNo",pqc.getRoundNo());
        }
        if(EVENT_SIGNED_REVISION.equals(source)||EVENT_REJECTED_REVIEW.equals(source)) {
            require(correctionOrigin!=null&&!correctionOrigin.isBlank(),"补正轮次必须明确正式来源");
            responsibility.put("correctionOrigin",correctionOrigin);
        }
        responsibility.put("initiator",initiatorIdentity);responsibility.put("activeStatus",order.getActiveStatus());responsibility.put("businessStatus",order.getBusinessStatus());
        String businessState=switch(type) {
            case "PRODUCTION_HANDOFF" -> "人员已确认，待生产接手";
            case "PRODUCTION_REVIEW" -> "LEADER_PRODUCTION_RETURN".equals(correctionOrigin)?"生产记录已退回，待组长整改和原员工签名":"LEADER_PROFILE_RETURN".equals(correctionOrigin)?"临时人员报工已退回，待责任组长签名更正":originalSubmission?"生产已提交，待组长复核":"生产已签名补正，待组长再审";
            case "PQC_HANDOFF" -> "整单QA检验任务已生成，待PQC检验";
            case "PQC_REVIEW" -> originalSubmission?"PQC已提交，待组长复核":"PQC已签名补正，待组长再审";
            case "PRODUCTION_RETURN","PQC_RETURN" -> "组长已退回，待签名更正";
            case "QA_REVIEW" -> "不合格评审已创建，待QA处置";
            case "NCR_FREEZE_NOTICE" -> "工单/批次已冻结，受影响业务暂停，等待QA处置";
            case "NCR_DISPOSITION_NOTICE" -> "QA处置已完成，结果仅供查看";
            case "QA_DECISION_HANDOFF" -> completed?"QA已正式作废，结果只读":"QA已正式处置，待原生产组长接手";
            default -> throw failure("未知交接业务状态");
        };
        responsibility.put("handoffBusinessState",businessState);
        String frozenReason=reason+"\n【工序："+processLabel+"；发起人："+initiatorIdentity.get("name")
                +"；状态："+businessState+"】";
        var task=new MesActiveOrderHandoffTaskDO().setId(IdUtil.getSnowflakeNextId()).setActiveOrderId(order.getId())
                .setWorkOrderId(order.getWorkOrderId()).setRouteProcessId(routeProcessId).setTaskType(type)
                .setSourceType(source).setSourceId(sourceId).setRoundId(round).setCandidateUserSnapshot(receivers)
                .setResponsibilitySnapshotJson(JsonUtils.toJsonString(responsibility))
                .setInitiatedBy(initiator).setNotificationOnly(notificationOnly).setStatus(completed?"DONE":"TODO")
                .setReason(frozenReason).setRowVersion(0);
        if(!notificationOnly&&!completed&&Set.of("QA_REVIEW","QA_DECISION_HANDOFF").contains(type))
            task.setDueTime(deadlineService.calculateDueTime(order.getRouteId(),type,LocalDateTime.now()));
        task.setTenantId(tenant()); if(completed)task.setCompletedBy(initiator).setCompletedAt(LocalDateTime.now()).setCompletionSourceId(sourceId);
        task.setActionUrl(actionUrl(task));validate(task);
        require(tasks.insert(task)==1,"正式交接任务未持久化");
        audit.append("task-created",MesActiveOrderHandoffService.class.getName()+"#create","MES_HANDOFF_TASK",task.getId(),0,null,task,reason);
        if (notificationOnly || (!atOrderJoin && !Set.of("QA_REVIEW", "QA_DECISION_HANDOFF",
                "PRODUCTION_RETURN", "PQC_RETURN", "PQC_HANDOFF").contains(type)))
            delivery.schedule(task);
        return task;
    }
    private String actionUrl(MesActiveOrderHandoffTaskDO task) {
        String path=switch(task.getTaskType()) {
            case "PRODUCTION_HANDOFF","PRODUCTION_RETURN" -> "/mes/pro/feedback/edhr-batch-production-fill";
            case "PQC_HANDOFF","PQC_RETURN" -> "/mes/pro/feedback/edhr-batch-pqc-fill";
            case "PQC_REVIEW" -> "/mes/pro/process-pool/pqc-leader";
            case "NCR_FREEZE_NOTICE","NCR_DISPOSITION_NOTICE" -> "/user/profile";
            case "QA_REVIEW" -> "/mes/pro/feedback/edhr-nonconformance-review";
            case "QA_DECISION_HANDOFF" -> "DONE".equals(task.getStatus())?"/user/profile":"/mes/pro/process-pool/production-leader";
            default -> "/mes/pro/process-pool/production-leader";
        };
        String sourceKey=switch(task.getSourceType()) {case "PROCESS_POOL_EVENT",EVENT_SIGNED_REVISION,EVENT_REJECTED_REVIEW->"eventId";case "PQC_INSPECTION_TASK"->"pqcTaskId";case "NONCONFORMANCE_REVIEW"->"reviewId";case "ACTIVE_ORDER"->"cycleId";default->throw failure("交接来源类型无效");};
        String url=path+"?activeOrderId="+task.getActiveOrderId()+"&"+sourceKey+"="+task.getSourceId()+"&handoffTaskId="+task.getId()+"&roundId="+task.getRoundId()+"&handoffType="+task.getTaskType();
        if(Set.of("QA_DECISION_HANDOFF","NCR_FREEZE_NOTICE","NCR_DISPOSITION_NOTICE").contains(task.getTaskType())&&"DONE".equals(task.getStatus()))url+="&tab=notifyMessage";
        if(task.getTaskType().endsWith("_RETURN"))url+="&returnTaskId="+task.getId()+"&rejectedReviewId="+task.getRoundId();
        return url;
    }
    private MesProProcessPoolEventDO event(Long id) { var e=events.selectById(id);require(e!=null&&Objects.equals(e.getTenantId(),tenant()),"正式提交事件不存在");return e; }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public Long active(MesProProcessPoolEventDO event) {
        if("PQC_INSPECTION".equals(event.getEventType())) {
            return owners.pqcTask(event).getActiveOrderId();
        }
        Long cycle = MesProductionPayloadId.positive(JsonUtils.parseTree(event.getRawPayload()).path("activeOrderId"));
        require(cycle != null, "生产提交缺少冻结活跃周期身份");
        return cycle;
    }
    private Long submissionRouteProcess(MesProProcessPoolEventDO event,MesProcessPoolActiveOrderDO order) {
        if("PRODUCTION_SUBMIT".equals(event.getEventType())) return event.getRouteProcessId();
        return pqcRouteProcess(owners.pqcTask(event),order);
    }
    private Long pqcRouteProcess(MesPqcInspectionTaskDO task,MesProcessPoolActiveOrderDO order) {
        require(task!=null&&task.getId()!=null&&task.getId()>0&&Objects.equals(task.getTenantId(),tenant())
                &&Objects.equals(task.getActiveOrderId(),order.getId())&&Objects.equals(task.getWorkOrderId(),order.getWorkOrderId())
                &&Objects.equals(task.getRouteId(),order.getRouteId()),"PQC正式任务不属于当轮工单、路线或活跃周期");
        require(task.getRouteProcessId()==null&&task.getProcessId()==null
                &&task.getQaProcessId()!=null&&task.getRegulationVersionId()!=null,
                "整单PQC任务必须关联冻结QA工序，不得关联生产工序");
        cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task);
        return null;
    }
    private MesProcessPoolActiveOrderDO order(Long id,boolean active) {
        var order=orders.selectByIdForUpdate(id);require(order!=null&&Objects.equals(order.getTenantId(),tenant()),"活跃周期不存在");
        if(active)require("ACTIVE".equals(order.getActiveStatus()),"旧周期已关闭，禁止办理");return order;
    }
    public record NavigationContext(MesActiveOrderHandoffTaskDO task, boolean current, boolean processable,
            boolean profileLeaderCorrection) { }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public NavigationContext navigationContext(Long taskId,Long actor) {
        var task=tasks.selectById(taskId);access(task,actor);validate(task);
        boolean isCurrent=current(task);
        if(isCurrent&&"TODO".equals(task.getStatus())&&"PQC_HANDOFF".equals(task.getTaskType())) {
            var pqc=pqcTasks.selectById(task.getSourceId());
            var order=orders.selectById(task.getActiveOrderId());pqcRouteProcess(pqc,order);
            require("PENDING".equals(pqc.getTaskStatus()),"原PQC检验已提交或撤销，请刷新个人任务");
            require(tasks.isCurrentTodo(tenant(),task.getId()),
                    "原PQC检验不属于当前工单当前有效范围的待接手任务，禁止导航");
            owners.qualifiedPqcSubmitter(actor);
        }
        if (isCurrent && "TODO".equals(task.getStatus()) && MesHandoffExecutionScope.EXECUTION_TYPES.contains(task.getTaskType())
                && !"PQC_HANDOFF".equals(task.getTaskType())) {
            require(tasks.isCurrentTodo(tenant(),task.getId()), "订单执行已结束或非首批有效检验，禁止办理；请查看原周期历史");
        }
        boolean closedDone=!isCurrent&&"DONE".equals(task.getStatus())
                &&task.getCompletedBy()!=null&&task.getCompletedBy()>0&&task.getCompletedAt()!=null
                &&task.getCompletionSourceId()!=null&&task.getCompletionSourceId()>0;
        require(!"CANCELED".equals(task.getStatus()),"旧周期交接已取消，请在历史记录中查看，禁止办理新周期");
        require(isCurrent||closedDone||("QA_DECISION_HANDOFF".equals(task.getTaskType())&&"DONE".equals(task.getStatus())
                &&task.getReason().startsWith("void：")),"旧周期交接已失效，禁止办理；请查看原周期历史");
        boolean profileCorrection=false;
        if(isCurrent && "TODO".equals(task.getStatus()) && Set.of("PRODUCTION_REVIEW","PQC_REVIEW").contains(task.getTaskType())) {
            var previous=reviews.selectLatestByEventIdForUpdate(task.getSourceId());
            if(EVENT_REJECTED_REVIEW.equals(task.getSourceType())) {
                require("PRODUCTION_REVIEW".equals(task.getTaskType()),"临时人员补正只能属于原生产复核");
                require(previous!=null && "REJECTED".equals(previous.getReviewStatus()) && Objects.equals(previous.getId(),task.getRoundId()),"临时人员更正交接不是当前拒绝轮次");
                var event=event(task.getSourceId());
                String origin=JsonUtils.parseTree(task.getResponsibilitySnapshotJson()).path("correctionOrigin").asText();
                if ("LEADER_PRODUCTION_RETURN".equals(origin)) {
                    requireProductionLeaderReturn(event,previous,actor);
                } else {
                    require("LEADER_PROFILE_RETURN".equals(origin) && !owners.submissionIdentity(event).isSystemUser()
                            && Objects.equals(actor,previous.getLeaderUserId()) && Objects.equals(actor,owners.profileProductionLeader(event)),
                            "临时人员更正交接缺少原组长正式责任");
                }
                profileCorrection=true;
            } else if(EVENT_SIGNED_REVISION.equals(task.getSourceType())) {
                var correction=correctionResolver.find(event(task.getSourceId()),previous);
                require(correction!=null && Objects.equals(task.getRoundId(),correction.getId()),
                        "再审交接不是当前正式签名补正轮次");
            }
        }
        return new NavigationContext(task,isCurrent,isCurrent&&"TODO".equals(task.getStatus()),profileCorrection);
    }
    @Transactional(readOnly=true,propagation=Propagation.SUPPORTS)
    public boolean current(MesActiveOrderHandoffTaskDO task) {
        var order=orders.selectById(task.getActiveOrderId());
        return order!=null && Objects.equals(tenant(),order.getTenantId()) && "ACTIVE".equals(order.getActiveStatus())
                && (!MesHandoffExecutionScope.EXECUTION_TYPES.contains(task.getTaskType()) || executionOpen(order));
    }

    private static boolean executionOpen(MesProcessPoolActiveOrderDO order) {
        return !"COMPLETED".equals(order.getBusinessStatus()) && !"RELEASED".equals(order.getBusinessStatus())
                && order.getReleaseDecisionId() == null && order.getReleasedAt() == null;
    }
}
