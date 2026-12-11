package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.pojo.*;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.api.task.BpmLifecycleHandoverApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmLifecycleHandoverRecordReqDTO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccLifecycleHandoverReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class DccLifecycleHandoverService {
 @Resource private TaskService taskService;
 @Resource private org.flowable.engine.RuntimeService runtimeService;
 @Resource(name="dccControlledFileMapper") private DccControlledFileMapper files;
 @Resource private DccControlledFileMasterMapper masters;
 @Resource private DccControlledFileRouteSnapshotMapper routes;
 @Resource private DccControlledFileTaskAssigneeSnapshotMapper assignees;
 @Resource private DccWorkflowSignoffAssignmentService signoffs;
 @Resource private DccControlledFileRouteReadinessService readiness;
 @Resource private DccSignatureVerificationService signatures;
 @Resource private DccControlledFileSignatureMapper signatureRows;
 @Resource private BpmLifecycleHandoverApi ledger;
 @Resource private AdminUserApi users;
 public record Row(String id,String name,String processInstanceId,String assigneeUserId,boolean assigneeAvailable,boolean transferable,String blocker) {}
 public PageResult<Row> page(PageParam page,Long assigneeUserId) {
  var tasks=taskService.createTaskQuery().taskTenantId(String.valueOf(TenantContextHolder.getRequiredTenantId())).taskAssignee(String.valueOf(assigneeUserId)).active().list();
  var rows=new ArrayList<Row>();
  for(var task:tasks) {
   var file=findFile(task);
   if(file==null) {
    var facts=runtimeService.getVariables(task.getProcessInstanceId());
    if("DCC".equals(facts.get("systemCode")) && "CONTROLLED_FILE".equals(facts.get("objectType")) && "OBSOLETE".equals(facts.get("actionCode")))
     rows.add(new Row(task.getId(),task.getName(),task.getProcessInstanceId(),task.getAssignee(),false,false,"作废冻结合同不支持人员交接"));
    continue;
   }
   String blocker=blocker(file,task);
   var user=users.getUser(assigneeUserId);
   rows.add(new Row(task.getId(),file.getFileNumber()+" / "+task.getName(),task.getProcessInstanceId(),task.getAssignee(),user!=null&&Integer.valueOf(0).equals(user.getStatus()),blocker==null,blocker));
  }
  int from=Math.min(rows.size(),(page.getPageNo()-1)*page.getPageSize());
  return new PageResult<>(rows.subList(from,Math.min(rows.size(),from+page.getPageSize())),(long)rows.size());
 }
 private DccControlledFileDO findFile(Task task) {
  return files.selectOne(new LambdaQueryWrapper<DccControlledFileDO>().eq(DccControlledFileDO::getProcessInstanceId,task.getProcessInstanceId()));
 }
 static String blocker(DccControlledFileDO file,Task task) {
  if(org.flowable.task.api.DelegationState.PENDING.equals(task.getDelegationState())) return "任务正在委派，请先完成委派处理";
  if(!Set.of("SUPERVISOR_REVIEW","MATRIX_REVIEW","MATRIX_APPROVAL","DOC_CONTROL_REVIEW","DOC_CONTROL_APPROVAL").contains(task.getTaskDefinitionKey())) return "该节点不支持人员交接";
  if(!Objects.equals(file.getStatus(),"PENDING_"+task.getTaskDefinitionKey())) return "文件不在对应待审阶段";
  if(DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(file.getProcessDefinitionKey())) return "作废冻结合同不支持交接";
  return null;
 }
 @Transactional(rollbackFor=Exception.class)
 public void handover(Long actor,DccLifecycleHandoverReqVO request) {
  ledger.validateAndLock(request.getPreviousAssigneeUserId(),request.getAssigneeUserId(),request.getLifecycleDocumentType(),request.getLifecycleDocumentNo());
  var task=taskService.createTaskQuery().taskId(request.getId()).taskTenantId(String.valueOf(TenantContextHolder.getRequiredTenantId())).active().includeTaskLocalVariables().singleResult();
  if(task==null) throw new IllegalStateException("待办不存在或已经完成");
  var identity=findFile(task);
  if(identity==null) throw new IllegalStateException("未找到待办对应文件");
  if(masters.selectByIdForUpdate(identity.getMasterId())==null) throw new IllegalStateException("文件主档不存在");
  var file=files.selectByIdAndTenantForUpdate(TenantContextHolder.getRequiredTenantId(),identity.getId());
  task=taskService.createTaskQuery().taskId(request.getId()).taskTenantId(String.valueOf(TenantContextHolder.getRequiredTenantId())).active().includeTaskLocalVariables().singleResult();
  if(file==null||task==null||!Objects.equals(file.getProcessInstanceId(),task.getProcessInstanceId())||!Objects.equals(task.getAssignee(),String.valueOf(request.getPreviousAssigneeUserId()))) throw new IllegalStateException("待办归属已经改变");
  String blocked=blocker(file,task); if(blocked!=null) throw new IllegalStateException(blocked);
  var recipient=users.getUser(request.getAssigneeUserId());
  if(recipient==null||!Objects.equals(recipient.getTenantId(),TenantContextHolder.getRequiredTenantId())||!Integer.valueOf(0).equals(recipient.getStatus())||Objects.equals(request.getPreviousAssigneeUserId(),request.getAssigneeUserId())) throw new IllegalStateException("接收人必须是本租户可用的其他人员");
  if(Objects.equals(file.getRequesterId(),recipient.getId())) throw new IllegalStateException("申请人不能接收自己的审批任务");
  if(recipient.getPostIds()==null || recipient.getPostIds().isEmpty()) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ROUTE_NOT_READY,"接收人未配置系统岗位");
  readiness.requireReadyParticipants(task.getTaskDefinitionKey(),List.of(recipient.getId()));
  final String stage=task.getTaskDefinitionKey();
  var route=routes.selectListByControlledFileId(file.getId()).stream().filter(r->stage.equals(r.getStageCode())).findFirst().orElseThrow(()->new IllegalStateException("阶段快照缺失"));
  if ("USER".equals(route.getCandidateSourceType())) requireDistinctRecipient(route.getResolvedUserIds(), recipient.getId());
  if("MATRIX_REVIEW".equals(stage) && !"DEPT".equals(route.getCandidateSourceType())
    && !(DccExternalFileReviewServiceImpl.BPM_PROCESS_DEFINITION_KEY.equals(file.getProcessDefinitionKey()) && "USER".equals(route.getCandidateSourceType())))
   throw new IllegalStateException("Matrix candidate snapshot does not match workflow contract");
  DccControlledFileTaskAssigneeSnapshotDO obligation=null;
  if("MATRIX_REVIEW".equals(stage) && "DEPT".equals(route.getCandidateSourceType())) {
   obligation=signoffs.obligation(file.getId(),task);
   if(!Objects.equals(obligation.getDepartmentId(),recipient.getDeptId())) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_HANDOVER_DEPARTMENT_REQUIRED);
   if(obligation.getAssignmentSignatureId()==null ? !Objects.equals(obligation.getAssigneeUserId(),request.getPreviousAssigneeUserId())
        : !DccSignoffMembers.matches(obligation,request.getPreviousAssigneeUserId(),task.getId(),task.getExecutionId()))
    throw new IllegalStateException("会签责任人与待办不一致");
   if(obligation.getSignoffMembersJson()!=null && DccSignoffMembers.containsUser(obligation,recipient.getId()))
    throw new IllegalStateException("接收人已承担该部门的另一会签任务");
  }
  if(signatureRows.selectListByControlledFileId(file.getId()).stream().anyMatch(s->Objects.equals(s.getTaskId(),request.getId()) && Set.of("APPROVE","REJECT","RETURN").contains(s.getActionType()))) throw new IllegalStateException("已签署的审批任务不能交接");
  int obligationIndex=-1;
  if(obligation!=null && obligation.getAssignmentSignatureId()==null) {
   Object raw=runtimeService.getVariable(task.getProcessInstanceId(),"PROCESS_DCC_TASK_OBLIGATION_IDS");
   if(!(raw instanceof Map<?,?> map) || !(map.get(stage) instanceof List<?> ids)) throw new IllegalStateException("流程会签责任索引缺失");
   obligationIndex=ids.indexOf(obligation.getObligationId());
   if(obligationIndex<0) throw new IllegalStateException("流程会签责任索引不匹配");
  }
  String reason="人员交接："+request.getLifecycleDocumentType()+"/"+request.getLifecycleDocumentNo()+"；原人员="+request.getPreviousAssigneeUserId()+"；接收人="+recipient.getId()+"；"+request.getReason();
  signatures.verifyPasswordAndCreateWorkflowSignature(actor,file.getId(),task.getId(),task.getProcessInstanceId(),stage,"TRANSFER",request.getPassword(),reason);
  var update=DccControlledFileRouteSnapshotDO.builder().id(route.getId()).resolvedUserIds(obligation!=null && obligation.getAssignmentSignatureId()!=null ? route.getResolvedUserIds() : replaceAt(route.getResolvedUserIds(),request.getPreviousAssigneeUserId(),recipient.getId(),obligationIndex)).build();
  if("USER".equals(route.getCandidateSourceType())) {
   if(Objects.equals(route.getCandidateSourceId(),request.getPreviousAssigneeUserId())) update.setCandidateSourceId(recipient.getId());
   if(route.getCandidateSourceIds()!=null&&!route.getCandidateSourceIds().isBlank()) update.setCandidateSourceIds(replace(route.getCandidateSourceIds(),request.getPreviousAssigneeUserId(),recipient.getId()));
  }
  if(routes.updateById(update)!=1) throw new IllegalStateException("阶段快照更新失败");
  if(obligation!=null) {
   String recipientName=recipient.getNickname()==null || recipient.getNickname().isBlank() ? recipient.getUsername() : recipient.getNickname();
   if(recipientName==null || recipientName.isBlank()) throw new IllegalStateException("接收人姓名和账号名称均缺失");
   var change=DccControlledFileTaskAssigneeSnapshotDO.builder().id(obligation.getId()).build();
   if(obligation.getSignoffMembersJson()==null || Objects.equals(obligation.getBpmTaskId(),task.getId()))
    change.setAssigneeUserId(recipient.getId()).setAssigneeName(recipientName);
   if(obligation.getSignoffMembersJson()!=null) {
    var changedMembers=new ArrayList<DccSignoffMembers.Member>();
    for(var member:DccSignoffMembers.read(obligation)) changedMembers.add(Objects.equals(member.taskId(),task.getId())
      ? new DccSignoffMembers.Member(recipient.getId(),recipientName,member.taskId(),member.executionId()) : member);
    change.setSignoffMembersJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(changedMembers));
   }
   if(obligation.getAssignmentSignatureId()==null) change.setLeaderUserId(recipient.getId());
   if(assignees.updateById(change)!=1) throw new IllegalStateException("会签责任更新失败");
  }
  if(obligation==null || obligation.getAssignmentSignatureId()==null) {
   for(String variable:List.of("PROCESS_START_USER_SELECT_ASSIGNEES","PROCESS_APPROVE_USER_SELECT_ASSIGNEES")) {
    Object value=runtimeService.getVariable(task.getProcessInstanceId(),variable);
    if(!(value instanceof Map<?,?> existing)) throw new IllegalStateException("流程人员变量缺失："+variable);
    var changed=new LinkedHashMap<Object,Object>(existing);
    Object members=existing.get(stage);
    if(members!=null) {
     if(!(members instanceof List<?> list)) throw new IllegalStateException("流程人员变量格式不正确");
     changed.put(stage,obligationIndex<0 ? replaceMembers(list,request.getPreviousAssigneeUserId(),recipient.getId()) : replaceMembersAt(list,request.getPreviousAssigneeUserId(),recipient.getId(),obligationIndex));
     runtimeService.setVariable(task.getProcessInstanceId(),variable,changed);
    }
   }
  }
  // Assignment listeners must notify only; handover is never an approval.
  taskService.setVariableLocal(task.getId(),cn.iocoder.yudao.module.bpm.service.task.BpmSupervisorHandoverService.HANDOVER_VARIABLE,true);
  taskService.setAssignee(task.getId(),String.valueOf(recipient.getId()));
  ledger.record(new BpmLifecycleHandoverRecordReqDTO().setSourceType("DCC_TASK").setTaskId(task.getId()).setTaskName(file.getFileNumber()+" / "+task.getName()).setProcessInstanceId(task.getProcessInstanceId()).setPreviousUserId(request.getPreviousAssigneeUserId()).setRecipientId(recipient.getId()).setDocumentType(request.getLifecycleDocumentType()).setDocumentNo(request.getLifecycleDocumentNo()).setReason(request.getReason()).setActorId(actor));
 }
 static void requireDistinctRecipient(String users, Long recipient) {
  if(users==null || users.isBlank()) throw new IllegalStateException("阶段人员快照为空");
  if(Arrays.asList(users.split(",")).contains(String.valueOf(recipient)))
   throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ROUTE_NOT_READY,"接收人已承担本阶段审批责任，不能重复交接");
 }
 static String replaceAt(String ids,Long previous,Long recipient,int index) {
  if(index<0) return replace(ids,previous,recipient);
  return String.join(",",replaceMembersAt(Arrays.asList(ids.split(",")),previous,recipient,index).stream().map(String::valueOf).toList());
 }
 static List<Long> replaceMembersAt(List<?> members,Long previous,Long recipient,int index) {
  var result=members.stream().map(v->Long.valueOf(String.valueOf(v))).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
  if(index<0||index>=result.size()||!Objects.equals(result.get(index),previous)) throw new IllegalStateException("流程会签责任人员不匹配");
  result.set(index,recipient); return result;
 }
 static List<Long> replaceMembers(List<?> members,Long previous,Long recipient) {
  var result=new ArrayList<Long>();
  for(Object member:members) {
   Long id=Long.valueOf(String.valueOf(member));
   result.add(Objects.equals(id,previous)?recipient:id);
  }
  return result;
 }
 static String replace(String ids,Long previous,Long recipient) {
  if(ids==null||ids.isBlank()) throw new IllegalStateException("阶段人员快照为空");
  var values=new ArrayList<>(Arrays.asList(ids.split(","))); boolean found=false;
  for(int i=0;i<values.size();i++) if(values.get(i).equals(String.valueOf(previous))) {values.set(i,String.valueOf(recipient));found=true;}
  if(!found) throw new IllegalStateException("阶段快照未包含原人员");
  return String.join(",",values);
 }
}
