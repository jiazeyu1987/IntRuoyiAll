package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeAssignmentMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserIdempotentReqDTO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.flowable.bpmn.model.ReceiveTask;
import org.flowable.engine.RuntimeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Current receive-task work, independent of the legacy reading/acknowledgement training chain. */
@Service
public class DccOfflineTrainingRecordService {
    public static final String SOURCE_TYPE = "DCC_OFFLINE_TRAINING_RECORD";
    public static final String STATUS = "PENDING_APPLICANT_TRAINING_RECORD";
    public static final String TEMPLATE_CODE = "dcc_task_assigned";
    private static final Set<String> PROCESS_KEYS = Set.of(
            DccControlledFileProcessDefinitionKeys.UPLOAD, DccControlledFileProcessDefinitionKeys.REVISION);

    @Resource private DccControlledFileMapper files;
    @Resource private DccControlledFileMasterMapper masters;
    @Resource private DccProjectCodeMapper projects;
    @Resource private DccProjectCodeAssignmentMapper projectAssignments;
    @Resource private DccControlledFileAssignmentScopeService fileScope;
    @Resource private DccControlledFileCategoryPermissionSupport categories;
    @Resource private DccControlledFileVersionPolicy versions;
    @Resource private AdminUserApi users;
    @Resource private PermissionApi permissions;
    @Resource private BpmProcessInstanceService processes;
    @Resource private BpmProcessDefinitionService definitions;
    @Resource private RuntimeService runtime;
    @Resource private NotifyMessageSendApi messages;
    @Resource private DccBoundWorkflowContractResolver boundContracts;
    @Resource private DccControlledFileLifecycleService lifecycle;

    public static boolean isNativeWaitingFile(DccControlledFileDO file) {
        return file != null && STATUS.equals(file.getStatus()) && file.getProcessDefinitionKey() != null
                && !file.getProcessDefinitionKey().isBlank() && PROCESS_KEYS.contains(file.getProcessDefinitionKey());
    }

    /** Grants only training operation metadata; file binary authorization remains a separate policy. */
    public boolean canUpload(Long actor, DccControlledFileDO file) {
        if (!isNativeWaitingFile(file) || !isEligibleActor(actor, file)) return false;
        requireWaiting(file);
        return true;
    }

    public boolean canReadProgress(Long actor, DccControlledFileDO file) {
        if (file == null || file.getProcessDefinitionKey() == null || !PROCESS_KEYS.contains(file.getProcessDefinitionKey())
                || !Boolean.TRUE.equals(file.getNeedTraining()) || file.getId() == null || actor == null || actor <= 0
                || !Objects.equals(file.getTenantId(),TenantContextHolder.getRequiredTenantId())
                || file.getCategoryId() == null || file.getDccProjectCodeId() == null
                || file.getProcessInstanceId() == null || file.getProcessInstanceId().isBlank()
                || Boolean.TRUE.equals(file.getDeleted())
                || !(isEligibleActor(actor,file) || isConfirmedOwner(actor,file))) return false;
        if (STATUS.equals(file.getStatus())) {
            requireWaiting(file);
            return true;
        }
        return file.getTrainingRecordFileId() != null && file.getApprovedTime() != null;
    }

    public Waiting requireUpload(Long actor, DccControlledFileDO file) {
        if (!isNativeWaitingFile(file) || !isEligibleActor(actor, file)) {
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_ACTOR_FORBIDDEN");
        }
        return requireWaiting(file);
    }

    /** Exact-round training responsibility, never a permanent project or download grant. */
    public boolean canOrganizeTraining(Long actor, DccControlledFileDO file) {
        if (!isNativeWaitingFile(file) || !isConfirmedOwner(actor,file)) return false;
        requireWaiting(file);
        return true;
    }

    /** Body access is confined to the confirmed owner's current live training task.
     * Upload duty and historical progress visibility never authorize file bytes. */
    public boolean canReadTrainingBody(Long actor, DccControlledFileDO file) {
        return canOrganizeTraining(actor,file);
    }

    public List<DccControlledFileDO> listForActor(Long actor) {
        if (!hasEnabledAccount(actor)) return List.of();
        return files.selectOfflineTrainingCandidates(TenantContextHolder.getRequiredTenantId()).stream()
                .filter(file -> canUpload(actor, file) || canOrganizeTraining(actor,file)).toList();
    }

    @Resource private cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService projectAccess;

    /** SQL authorization and displayed-column filters precede count and the bounded task window. */
    public cn.iocoder.yudao.framework.common.pojo.PageResult<DccControlledFileDO> pageForActor(
            cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskQueryContext context) {
        Long actor=context.getLoginUserId(),tenant=TenantContextHolder.getRequiredTenantId();
        if(!hasEnabledAccount(actor))return new cn.iocoder.yudao.framework.common.pojo.PageResult<>(List.of(),0L);
        var trainingCategories=categories.exactCategoryIds(actor,DccFileCategoryPermissionActionEnum.TRAINING_RECORD);
        var editCategories=categories.editableCategoryIds(actor);
        var scope=projectAccess.editorScope(actor);
        String project="dcc_controlled_file.dcc_project_code_id";
        String library="SELECT 1 FROM dcc_project_code ep WHERE ep.id="+project+" AND ep.tenant_id="+tenant+" AND ep.deleted=0";
        String editor;
        if(scope.administrator())editor="EXISTS("+library+")";
        else editor="((NOT EXISTS("+library+" AND ep.library_scope IN ('QMS','GENERAL')) AND "+sqlIn(project,scope.projectIds())+") OR EXISTS("+library+" AND ep.status='ENABLE' AND ((ep.library_scope='QMS' AND "+scope.qms()+") OR (ep.library_scope='GENERAL' AND "+scope.general()+"))))";
        String libraryEditor="EXISTS("+library+" AND ep.library_scope IN ('QMS','GENERAL')) AND "+editor;
        String categoryEditor="NOT EXISTS("+library+" AND ep.library_scope IN ('QMS','GENERAL')) AND "+sqlIn("dcc_controlled_file.category_id",editCategories)+" AND "+editor;
        String upload=sqlIn("dcc_controlled_file.category_id",trainingCategories);
        var fileIds=fileScope.resolveActiveAssignedControlledFileIds(actor);
        if(fileIds!=null)upload="("+upload+" AND "+sqlIn("dcc_controlled_file.id",fileIds)+")";
        if(!permissions.hasAnyPermissions(actor,"dcc:project-code:scope:all") && permissions.hasAnyPermissions(actor,"dcc:project-code-assignment:execute"))
            upload="("+upload+" AND "+sqlIn(project,Objects.requireNonNull(projectAssignments.selectActiveProjectCodeIdsByAssigneeUserId(tenant,actor,LocalDateTime.now()),"active assigned project scope"))+")";
        upload="(dcc_controlled_file.requester_id="+actor+" AND (("+libraryEditor+") OR ("+categoryEditor+") OR ("+upload+")))";
        String owner="(dcc_controlled_file.file_owner_user_id="+actor+" AND dcc_controlled_file.file_owner_signature_id>0 AND NULLIF(TRIM(dcc_controlled_file.file_owner_approval_task_id),'') IS NOT NULL AND NULLIF(TRIM(dcc_controlled_file.process_instance_id),'') IS NOT NULL AND dcc_controlled_file.process_instance_id=dcc_controlled_file.file_owner_process_instance_id AND dcc_controlled_file.file_owner_selected_time IS NOT NULL)";
        var query=new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<DccControlledFileDO>();
        query.eq("tenant_id",tenant).eq("status",STATUS).in("process_definition_key",PROCESS_KEYS).apply("("+upload+" OR "+owner+")");
        if(context.getKeyword()!=null && !context.getKeyword().isBlank()) {
            String key=context.getKeyword().trim().toLowerCase(java.util.Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_");
            query.apply("(LOWER(title) LIKE {0} ESCAPE '!' OR LOWER(file_number) LIKE {0} ESCAPE '!' OR CAST(id AS CHAR) LIKE {0} ESCAPE '!')","%"+key+"%");
        }
        // The WHERE clause already requires upload or owner. Evaluate each duty just once here.
        String node = "CASE WHEN " + upload + " THEN CASE WHEN " + owner
                + " THEN '组织培训并上传本次记录' ELSE '上传本次线下培训记录' END ELSE '组织本轮文件培训' END";
        var filter=new cn.iocoder.yudao.framework.common.pojo.PageParam();filter.setListFilters(context.getListFilters());
        cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.apply(filter,query,cn.iocoder.yudao.module.dcc.approval.DccApprovalListFilterSql.training(node,actor));
        long total=files.selectCount(query);
        var window=cn.iocoder.yudao.module.bpm.approval.service.ApprovalQueryWindow.from(context);
        if(total==0 || window.limit()==0)return new cn.iocoder.yudao.framework.common.pojo.PageResult<>(List.of(),total);
        query.last("ORDER BY (approved_time IS NULL) ASC,approved_time DESC,CAST(CONCAT('DCC_OFFLINE_TRAINING_RECORD:',tenant_id,':',id,':',process_instance_id) AS BINARY) ASC LIMIT "+window.offset()+","+window.limit());
        var result=files.selectList(query);
        // Keep the authoritative workflow/identity checks on every task returned to the caller.
        result.forEach(file->{if(!(canUpload(actor,file) || canOrganizeTraining(actor,file)))throw new IllegalStateException("DCC_OFFLINE_TRAINING_SQL_AUTHORIZATION_MISMATCH");});
        return new cn.iocoder.yudao.framework.common.pojo.PageResult<>(result,total);
    }
    private static String sqlIn(String expression,java.util.Collection<Long> ids) {
        if(ids.isEmpty())return "1=0";
        return expression+" IN ("+ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","))+")";
    }

    public Waiting requireWaiting(DccControlledFileDO file) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (!isNativeWaitingFile(file) || file.getId() == null || file.getId() <= 0
                || !Objects.equals(file.getTenantId(), tenant) || Boolean.TRUE.equals(file.getDeleted())
                || file.getApprovedTime() == null || !Boolean.TRUE.equals(file.getNeedTraining())
                || file.getTrainingRecordFileId() != null || file.getPublishedFileId() != null
                || file.getMasterId() == null || file.getDccProjectCodeId() == null || file.getCategoryId() == null
                || file.getProcessInstanceId() == null || file.getProcessInstanceId().isBlank()) {
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_FILE_INVALID");
        }
        var version = versions.parseStored(file);
        var master = masters.selectById(file.getMasterId());
        var project = projects.selectById(file.getDccProjectCodeId());
        if (version == null || version.isWorkingIteration() || master == null || project == null
                || !Objects.equals(master.getId(), file.getMasterId()) || !Objects.equals(master.getTenantId(), tenant)
                || !Objects.equals(master.getDccProjectCodeId(), file.getDccProjectCodeId())
                || !Objects.equals(project.getId(), file.getDccProjectCodeId()) || !Objects.equals(project.getTenantId(), tenant)
                || Boolean.TRUE.equals(master.getDeleted()) || Boolean.TRUE.equals(project.getDeleted())) {
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_IDENTITY_INVALID");
        }
        var bound=boundContracts.resolve(file);
        if(bound==null || !bound.active() || !Objects.equals(bound.tenantId(),tenant)
                || !Objects.equals(bound.controlledFileId(),file.getId()) || !Objects.equals(bound.processInstanceId(),file.getProcessInstanceId()))
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_BOUND_IDENTITY_INVALID");
        if(bound.trainingAfterDocumentControl()) lifecycle.requirePublicDocumentControlEvidence(file,bound);
        else if(bound.flowRule()!=DccWorkflowDefinitionCatalog.FlowRule.LEGACY_V4_TRAINING_BEFORE_DOCUMENT_CONTROL)
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_BOUND_FLOW_INVALID");
        String round = file.getProcessInstanceId();
        var process = processes.getProcessInstance(round);
        var variables = process == null ? null : process.getProcessVariables();
        if (process == null || process.isSuspended() || !round.equals(process.getId())
                || !tenant.toString().equals(process.getTenantId())
                || !Objects.equals(file.getProcessDefinitionKey(), process.getProcessDefinitionKey())
                || !file.getId().toString().equals(process.getBusinessKey()) || variables == null
                || !file.getId().toString().equals(String.valueOf(variables.get("controlledFileId")))) {
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_PROCESS_INVALID");
        }
        var definition = definitions.getProcessDefinition(process.getProcessDefinitionId());
        var model = definitions.getProcessDefinitionBpmnModel(process.getProcessDefinitionId());
        if (definition == null || !Objects.equals(definition.getId(), process.getProcessDefinitionId())
                || !tenant.toString().equals(definition.getTenantId())
                || !Objects.equals(definition.getKey(), file.getProcessDefinitionKey())
                || model == null || model.getMainProcess() == null
                || !(model.getMainProcess().getFlowElement("TRAINING") instanceof ReceiveTask)) {
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_DEFINITION_INVALID");
        }
        var waiting = runtime.createExecutionQuery().processInstanceId(round).activityId("TRAINING").list();
        if (waiting.size() != 1) throw new IllegalStateException("DCC_OFFLINE_TRAINING_EXECUTION_REQUIRED");
        var execution = waiting.get(0);
        if (execution.getId() == null || execution.getId().isBlank() || !round.equals(execution.getProcessInstanceId())
                || !tenant.toString().equals(execution.getTenantId()) || !"TRAINING".equals(execution.getActivityId())
                || execution.isSuspended()) throw new IllegalStateException("DCC_OFFLINE_TRAINING_EXECUTION_INVALID");
        return new Waiting(file, round, execution.getId());
    }

    private boolean hasEnabledAccount(Long actor) {
        if (actor == null || actor <= 0) return false;
        Long tenant = TenantContextHolder.getRequiredTenantId();
        AdminUserRespDTO account = users.getUser(actor);
        return account != null && Objects.equals(account.getId(), actor) && Objects.equals(account.getTenantId(), tenant)
                && Objects.equals(account.getStatus(), 0);
    }

    private boolean isEligibleActor(Long actor, DccControlledFileDO file) {
        if (file == null || !Objects.equals(actor,file.getRequesterId()) || !hasEnabledAccount(actor)
                || !Objects.equals(file.getTenantId(), TenantContextHolder.getRequiredTenantId())) return false;
        // Effective file editing already includes formal project OWNER/EDIT authorization.
        if (categories.hasFilePermission(file, actor, DccFileCategoryPermissionActionEnum.EDIT)) return true;
        if (!categories.hasWorkflowTrainingPermission(file.getCategoryId(), actor)
                || !fileScope.isWithinAssignedFileScope(actor, file.getId())) return false;
        if (permissions.hasAnyPermissions(actor, "dcc:project-code:scope:all")
                || !permissions.hasAnyPermissions(actor, "dcc:project-code-assignment:execute")) return true;
        return Objects.requireNonNull(projectAssignments.selectActiveProjectCodeIdsByAssigneeUserId(
                TenantContextHolder.getRequiredTenantId(), actor, LocalDateTime.now()), "active assigned project scope")
                .contains(file.getDccProjectCodeId());
    }

    private boolean isConfirmedOwner(Long actor, DccControlledFileDO file) {
        return file != null && Objects.equals(file.getTenantId(),TenantContextHolder.getRequiredTenantId())
                && Objects.equals(actor,file.getFileOwnerUserId()) && hasEnabledAccount(actor)
                && file.getFileOwnerSignatureId() != null && file.getFileOwnerSignatureId() > 0
                && file.getFileOwnerApprovalTaskId() != null && !file.getFileOwnerApprovalTaskId().isBlank()
                && file.getProcessInstanceId() != null && !file.getProcessInstanceId().isBlank()
                && file.getProcessInstanceId().equals(file.getFileOwnerProcessInstanceId())
                && file.getFileOwnerSelectedTime() != null;
    }

    /** Read-only preflight uses the exact eligibility rules of the later training upload. */
    public List<Long> requireConfiguredRecipients(DccControlledFileDO file) {
        if (file==null || file.getId()==null || file.getCategoryId()==null
                || file.getDccProjectCodeId()==null || !Objects.equals(file.getTenantId(),TenantContextHolder.getRequiredTenantId()))
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_PREFLIGHT_IDENTITY_INVALID");
        if (!isEligibleActor(file.getRequesterId(),file))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_OFFLINE_TRAINING_CONFIG_REQUIRED,"本次上传人缺少线下培训记录办理资格");
        return List.of(file.getRequesterId());
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void notifyWaiting(DccControlledFileDO file) {
        Waiting current = requireWaiting(file);
        var recipients = new LinkedHashSet<>(requireConfiguredRecipients(file));
        if (!isConfirmedOwner(file.getFileOwnerUserId(),file))
            throw new IllegalStateException("DCC_OFFLINE_TRAINING_CONFIRMED_OWNER_REQUIRED");
        recipients.add(file.getFileOwnerUserId());
        AdminUserRespDTO applicant = users.getUser(file.getRequesterId());
        if (applicant == null || !Objects.equals(applicant.getTenantId(), file.getTenantId())
                || !Objects.equals(applicant.getId(), file.getRequesterId()) || applicant.getNickname() == null
                || applicant.getNickname().isBlank()) throw new IllegalStateException("DCC_OFFLINE_TRAINING_APPLICANT_REQUIRED");
        String url = detailUrl(file.getId(), current.processInstanceId());
        var params = new LinkedHashMap<String, Object>();
        params.put("processInstanceName", file.getTitle());
        params.put("startUserNickname", applicant.getNickname());
        params.put("detailUrl", url);
        params.put("actionUrl", url);
        params.put("notifyTargetType", SOURCE_TYPE);
        params.put("notifyTargetId", file.getId().toString());
        params.put("notifyProcessInstanceId", current.processInstanceId());
        for (Long recipient : recipients) {
            var recipientParams = new LinkedHashMap<>(params);
            recipientParams.put("taskName",Objects.equals(recipient,file.getRequesterId())
                    ? Objects.equals(recipient,file.getFileOwnerUserId()) ? "组织培训并上传本次线下培训记录" : "上传本次线下培训记录"
                    : "组织本轮文件培训");
            var request = new NotifySendSingleToUserIdempotentReqDTO();
            request.setUserId(recipient);
            request.setTemplateCode(TEMPLATE_CODE);
            request.setTemplateParams(recipientParams);
            request.setBusinessKey(SOURCE_TYPE + ":" + file.getTenantId() + ":" + file.getId()
                    + ":" + current.processInstanceId() + ":" + recipient);
            Long message = messages.sendSingleMessageIdempotentlyToAdmin(request);
            if (message == null || message <= 0) throw new IllegalStateException("DCC_OFFLINE_TRAINING_MESSAGE_ID_REQUIRED");
        }
    }

    public static Map<String, String> detailQuery(String round) {
        return Map.of("management", "1", "from", "workbench", "returnTo", "/dcc/controlled-file/workbench",
                "processInstanceId", round);
    }

    public static String detailUrl(Long fileId, String round) {
        return "/dcc/controlled-file/detail/" + fileId + "?management=1&from=workbench&returnTo="
                + URLEncoder.encode("/dcc/controlled-file/workbench", StandardCharsets.UTF_8)
                + "&processInstanceId=" + URLEncoder.encode(round, StandardCharsets.UTF_8);
    }

    public record Waiting(DccControlledFileDO file, String processInstanceId, String executionId) { }
}
