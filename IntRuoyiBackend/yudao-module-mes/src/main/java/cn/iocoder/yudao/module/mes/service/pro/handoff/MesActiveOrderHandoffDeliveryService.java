package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.*;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.notification.MesReleaseTaskNotificationPlatformSender;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserIdempotentReqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.*;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.*;

@Service
@Slf4j
public class MesActiveOrderHandoffDeliveryService {
    private static final Set<String> RETIRED_EDHR_NOTICES = Set.of(
            "QA_REVIEW", "QA_DECISION_HANDOFF", "NCR_FREEZE_NOTICE", "NCR_DISPOSITION_NOTICE",
            "PRODUCTION_RETURN", "PQC_RETURN");
    @Resource private MesActiveOrderHandoffDeliveryMapper mapper;
    @Resource private MesActiveOrderHandoffTaskMapper tasks;
    @Resource private MesActiveOrderHandoffDeliveryTransactionService transactions;
    @Resource private MesReleaseTaskNotificationPlatformSender platformSender;
    @Resource private MesActiveOrderHandoffAudit audit;
    @Resource(name = "applicationTaskExecutor") private org.springframework.core.task.TaskExecutor notificationExecutor;

    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public void schedule(MesActiveOrderHandoffTaskDO task) {
        require(TransactionSynchronizationManager.isSynchronizationActive(),"通知意图必须加入正式交接事务");
        require(!"PQC_HANDOFF".equals(task.getTaskType()),"PQC检验接手通知已取消");
        validate(task);
        if (!notificationDeliveryEnabled(task)) return;
        audit.lock(); Long currentTenant=tenant();
        String params=JsonUtils.toJsonString(Map.of("activeOrderId",task.getActiveOrderId().toString(),
                "taskName",label(task.getTaskType()),"actionUrl",task.getActionUrl(),"reason",task.getReason(),"handoffTaskId",task.getId().toString(),"handoffType",task.getTaskType()));
        var recipients=candidates(task.getCandidateUserSnapshot());
        var existing=mapper.forTask(currentTenant,task.getId());
        if(!existing.isEmpty()) {
            require(existing.size()==recipients.size()&&existing.stream().allMatch(row->recipients.contains(row.getUserId())
                    &&Objects.equals(params,row.getTemplateParamsJson())),"既有通知冻结参数或收件人冲突");
            return;
        }
        for(Long user:recipients) {
            var row=new MesActiveOrderHandoffDeliveryDO().setHandoffTaskId(task.getId()).setUserId(user)
                    .setBusinessKey("MES_ACTIVE_HANDOFF:"+currentTenant+":"+task.getActiveOrderId()+":"+task.getId()+":USER:"+user)
                    .setTemplateParamsJson(params).setStatus("PENDING").setAttemptCount(0).setRowVersion(0);
            row.setTenantId(currentTenant);
            require(mapper.insert(row)==1&&row.getId()!=null,"交接通知意图未完整持久化");
            audit.append("delivery-created",MesActiveOrderHandoffDeliveryService.class.getName()+"#schedule","MES_HANDOFF_DELIVERY",row.getId(),0,null,row,"正式交接冻结收件人");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                // The committed intent is the recovery boundary. Fan-out must not hold the
                // business response open while every recipient's message and audit commit.
                Runnable delivery = new org.springframework.security.concurrent.DelegatingSecurityContextRunnable(() -> {
                    Long previous=TenantContextHolder.getTenantId();
                    try { TenantContextHolder.setTenantId(currentTenant); dispatchPending(task.getId()); }
                    catch(RuntimeException failure) { log.error("Committed handoff notification incomplete: tenant={},task={},failure={}",currentTenant,task.getId(),errorSummary(failure)); }
                    finally { if(previous==null)TenantContextHolder.clear();else TenantContextHolder.setTenantId(previous); }
                });
                try { notificationExecutor.execute(delivery); }
                catch(RuntimeException failure) {
                    // Queue rejection retains PENDING receipts for the original recipient's retry.
                    log.error("Committed handoff notification enqueue failed: tenant={},task={},failure={}",currentTenant,task.getId(),errorSummary(failure));
                }
            }
        });
    }
    public boolean notificationDeliveryEnabled(MesActiveOrderHandoffTaskDO task) {
        return notificationDeliveryEnabled(task.getTaskType())
                && !JsonUtils.parseTree(task.getResponsibilitySnapshotJson()).has("activeOrderJoin");
    }
    public boolean notificationDeliveryEnabled(String taskType) {
        require(TYPES.contains(taskType), "未知交接类型");
        return !RETIRED_EDHR_NOTICES.contains(taskType)
                && !Set.of("PQC_HANDOFF", "PRODUCTION_REVIEW", "PQC_REVIEW").contains(taskType);
    }
    public Set<Long> ownReceiptTaskIds(Collection<Long> taskIds, Long actor) {
        require(actor != null, "请先登录");
        if (taskIds.isEmpty()) return Set.of();
        return mapper.selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffDeliveryDO>()
                .select(MesActiveOrderHandoffDeliveryDO::getHandoffTaskId)
                .eq(MesActiveOrderHandoffDeliveryDO::getTenantId, tenant())
                .eq(MesActiveOrderHandoffDeliveryDO::getUserId, actor)
                .in(MesActiveOrderHandoffDeliveryDO::getHandoffTaskId, taskIds))
                .stream().map(MesActiveOrderHandoffDeliveryDO::getHandoffTaskId)
                .collect(java.util.stream.Collectors.toSet());
    }
    public List<MesActiveOrderHandoffDeliveryDO> ownReceipts(Long taskId,Long actor) {
        access(tasks.selectById(taskId),actor);
        return mapper.forTask(tenant(),taskId).stream().filter(row->Objects.equals(actor,row.getUserId())).toList();
    }
    public void retry(Long id,Integer version,Long actor,String reason) {
        require(reason!=null&&!reason.isBlank()&&reason.length()<=1000,"请填写通知重试原因");
        var row=mapper.exact(tenant(),id); require(row!=null,"通知投递不存在");var task=tasks.selectById(row.getHandoffTaskId());access(task,actor);
        require(!RETIRED_EDHR_NOTICES.contains(task.getTaskType()),"eDHR站内信通知已停用，禁止补发历史通知");
        require(!"CANCELED".equals(task.getStatus()),"旧周期交接已取消，禁止重试办理通知");
        require(Objects.equals(actor,row.getUserId()),"仅原收件人可以重试本人通知");
        require(Objects.equals(version,row.getRowVersion())&&Set.of("PENDING","FAILED").contains(row.getStatus()),"通知已发送或版本变化，请刷新");
        dispatch(row,reason.trim());
    }
    private void dispatchPending(Long taskId) {
        var task = tasks.selectById(taskId);
        require(task != null, "交接通知原任务不存在");
        if (RETIRED_EDHR_NOTICES.contains(task.getTaskType())) return;
        if ("CANCELED".equals(task.getStatus()) || Set.of("PRODUCTION_REVIEW", "PQC_REVIEW").contains(task.getTaskType())) return;
        for(var row:mapper.forTask(tenant(),taskId)) {
            if(!"PENDING".equals(row.getStatus()))continue;
            try { dispatch(row,"正式业务提交后自动投递交接通知"); }
            catch(RuntimeException failure) { log.error("Handoff delivery remains recoverable: tenant={},task={},delivery={},failure={}",tenant(),taskId,row.getId(),errorSummary(failure)); }
        }
    }
    private void dispatch(MesActiveOrderHandoffDeliveryDO row,String reason) {
        var task=tasks.selectById(row.getHandoffTaskId());
        require(task!=null&&!Set.of("PQC_HANDOFF", "PQC_REVIEW", "PRODUCTION_REVIEW").contains(task.getTaskType()),"生产复核、PQC检验接手及复核通知已取消或交接不存在");
        require(!RETIRED_EDHR_NOTICES.contains(task.getTaskType()),"eDHR站内信通知已停用，禁止发送历史通知");
        var attempt=transactions.recordAttempt(row.getId(),row.getRowVersion(),reason);
        try {
            var request=new NotifySendSingleToUserIdempotentReqDTO();request.setUserId(attempt.getUserId());request.setTemplateCode(TEMPLATE);request.setBusinessKey(attempt.getBusinessKey());
            Map<String,Object> params=JsonUtils.parseObject(attempt.getTemplateParamsJson(),Map.class);
            require(params!=null&&!params.isEmpty()&&params.values().stream().allMatch(String.class::isInstance),"交接通知冻结参数无效");
            request.setTemplateParams(params);Long message=platformSender.send(request);
            transactions.recordSent(attempt.getId(),attempt.getRowVersion(),message,reason);
        } catch(RuntimeException failure) {
            try { transactions.recordFailed(attempt.getId(),attempt.getRowVersion(),errorSummary(failure),reason); }
            catch(RuntimeException ack) { log.error("Handoff failure ACK rejected: delivery={},failure={}",attempt.getId(),errorSummary(ack));failure.addSuppressed(ack); }
            throw failure("通知投递未完成，请刷新回执后重试（"+errorSummary(failure)+"）");
        }
    }
}
