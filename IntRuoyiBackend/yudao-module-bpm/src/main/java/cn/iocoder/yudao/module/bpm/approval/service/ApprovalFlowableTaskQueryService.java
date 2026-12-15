package cn.iocoder.yudao.module.bpm.approval.service;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.service.ownership.ApprovalProcessOwnershipService;
import cn.iocoder.yudao.module.bpm.dal.mysql.approval.ApprovalFlowableTaskQueryMapper;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskViewType;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.flowable.engine.*;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.task.service.impl.TaskQueryImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.START_USER_NODE_ID;

@Service
public class ApprovalFlowableTaskQueryService {
    private final ApprovalFlowableTaskQueryMapper mapper;
    private final TaskService tasks;
    private final HistoryService history;
    private final ProcessEngineConfiguration configuration;
    private final PermissionApi permissions;
    private final ManagementService management;
    private final ApprovalProcessOwnershipService ownership;
    @jakarta.annotation.Resource
    private List<ApprovalTaskSummaryEnricher> summaryEnrichers = List.of();
    public ApprovalFlowableTaskQueryService(ApprovalFlowableTaskQueryMapper mapper, TaskService tasks,
            HistoryService history, ProcessEngineConfiguration configuration, PermissionApi permissions,
            ManagementService management,ApprovalProcessOwnershipService ownership) {
        this.mapper=mapper; this.tasks=tasks; this.history=history; this.configuration=configuration;
        this.permissions=permissions;
        this.management=management;
        this.ownership=ownership;
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<Task> todo(ApprovalTaskQueryContext context,String projection) {
        var nativeProjection=nativeTaskFields(context,false);
        return todo(context,projection,nativeProjection.fields(),nativeProjection);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<Task> todo(ApprovalTaskQueryContext context, String projection,
            Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> fields) {
        return todo(context,projection,fields,null);
    }
    private PageResult<Task> todo(ApprovalTaskQueryContext context,String projection,
            Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> fields,NativeApprovalListFilterSql.Projection nativeProjection) {
        Map<String,Object> p=parameters(context,projection,false); verify(p);
        applyFilters(p, context, fields, nativeProjection, "t.PROC_INST_ID_", !Boolean.TRUE.equals(p.get("done")));
        long count=ApprovalQueryDiagnostics.measure("count", String.valueOf(context.getModuleCode()), context, () -> mapper.count(p));
        if (ApprovalQueryWindow.from(context).limit() == 0 || count == 0) {
            return new PageResult<>(List.of(), count);
        }
        List<String> ids=ApprovalQueryDiagnostics.measure("window", String.valueOf(context.getModuleCode()), context, () -> mapper.window(p));
        if(ids.isEmpty()) return new PageResult<>(List.of(),count);
        var rows=tasks.createTaskQuery().taskIds(new HashSet<>(ids)).taskTenantId((String)p.get("tenantText"))
                .active().includeProcessVariables().includeTaskLocalVariables().list();
        return new PageResult<>(exactOrder(ids,rows,Task::getId),count);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<HistoricTaskInstance> done(ApprovalTaskQueryContext context,String projection) {
        var nativeProjection=nativeTaskFields(context,true);
        return done(context,projection,nativeProjection.fields(),nativeProjection);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<HistoricTaskInstance> done(ApprovalTaskQueryContext context, String projection,
            Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> fields) {
        return done(context,projection,fields,null);
    }
    private PageResult<HistoricTaskInstance> done(ApprovalTaskQueryContext context,String projection,
            Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> fields,NativeApprovalListFilterSql.Projection nativeProjection) {
        Map<String,Object> p=parameters(context,projection,true); verify(p);
        applyFilters(p, context, fields, nativeProjection, "t.PROC_INST_ID_", !Boolean.TRUE.equals(p.get("done")));
        long count=ApprovalQueryDiagnostics.measure("count", String.valueOf(context.getModuleCode()), context, () -> mapper.count(p));
        if (ApprovalQueryWindow.from(context).limit() == 0 || count == 0) {
            return new PageResult<>(List.of(), count);
        }
        List<String> ids=ApprovalQueryDiagnostics.measure("window", String.valueOf(context.getModuleCode()), context, () -> mapper.window(p));
        if(ids.isEmpty()) return new PageResult<>(List.of(),count);
        var rows=history.createHistoricTaskInstanceQuery().taskIds(new HashSet<>(ids))
                .taskTenantId((String)p.get("tenantText")).finished().includeTaskLocalVariables().list();
        return new PageResult<>(exactOrder(ids,rows,HistoricTaskInstance::getId),count);
    }

    private NativeApprovalListFilterSql.Projection nativeTaskFields(
            ApprovalTaskQueryContext context, boolean done) {
        boolean domainPermissions = done || List.of("mes:pro-batch-record-execution:approve",
                "mes:pro-batch-record-execution:track", "mes:pro-batch-record-execution:signature-query")
                .stream().allMatch(permission -> permissions.hasAnyPermissions(context.getLoginUserId(), permission));
        return NativeApprovalListFilterSql.taskFields(context, done, summaryEnrichers, domainPermissions);
    }

    private static com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> listFilters(
            ApprovalTaskQueryContext context,
            Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> fields) {
        var request = new cn.iocoder.yudao.framework.common.pojo.PageParam();
        request.setListFilters(context.getListFilters());
        return cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.wrapper(request, fields);
    }

    private static void applyFilters(Map<String, Object> parameters, ApprovalTaskQueryContext context,
            Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> fields,
            NativeApprovalListFilterSql.Projection projection, String process, boolean runtime) {
        var filters = listFilters(context, fields);
        parameters.put("ew", filters);
        // Values stay bound parameters: only server-owned SQL expressions determine JOIN dependencies.
        String predicate = filters.getSqlSegment();
        String extra = projection == null ? "" : projection.joinsFor(predicate);
        parameters.put("nativeExtraSql", extra);
        if ("BPM".equals(parameters.get("projection"))) {
            parameters.put("nativeVariablesSql", NativeApprovalListFilterSql.variablesJoin(process, runtime, predicate + extra));
        }
    }

    private void verify(Map<String,Object> p) {
        if(mapper.countBrokenProvenance(p)!=0) throw new IllegalStateException("APPROVAL_OWNERSHIP_PROVENANCE_INCOMPLETE");
        Objects.requireNonNull(mapper.ownerships(p),"APPROVAL_OWNERSHIP_ROWS_REQUIRED")
                .forEach(row->{ApprovalProcessOwnershipService.verify(row);ownership.verifyRegistrationSnapshot(row);});
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Set<String> unownedHistoricProcesses(Set<String> processIds) {
        if (processIds.isEmpty()) return Set.of();
        Long tenant=TenantContextHolder.getRequiredTenantId();
        return Set.copyOf(mapper.unownedHistoricProcesses(Map.of("tenant",tenant,
                "tenantText",tenant.toString(),"processIds",processIds)));
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<org.flowable.engine.history.HistoricProcessInstance> initiated(ApprovalTaskQueryContext context) {
        var p=parameters(context,"BPM",true);
        var nativeProjection=NativeApprovalListFilterSql.initiatedFields(context,summaryEnrichers);
        applyFilters(p, context, nativeProjection.fields(), nativeProjection, "p.PROC_INST_ID_", false);
        long count=ApprovalQueryDiagnostics.measure("countInitiated", String.valueOf(context.getModuleCode()), context, () -> mapper.countInitiated(p));
        if (ApprovalQueryWindow.from(context).limit() == 0 || count == 0) {
            return new PageResult<>(List.of(), count);
        }
        var ids=ApprovalQueryDiagnostics.measure("windowInitiated", String.valueOf(context.getModuleCode()), context, () -> mapper.windowInitiated(p));
        var rows=ids.stream().map(id->Objects.requireNonNull(history.createHistoricProcessInstanceQuery()
                .processInstanceId(id).processInstanceTenantId((String)p.get("tenantText")).includeProcessVariables().singleResult(),
                "APPROVAL_PROCESS_WINDOW_CHANGED")).toList();
        return new PageResult<>(rows,count);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<cn.iocoder.yudao.module.bpm.dal.dataobject.task.BpmProcessInstanceCopyDO> copied(ApprovalTaskQueryContext context) {
        var p=parameters(context,"BPM",true);
        p.remove("nativeVariablesSql");
        var nativeProjection=NativeApprovalListFilterSql.copiedFields(context,summaryEnrichers);
        if (context.getListFilters()!=null && !context.getListFilters().isBlank()) p.put("nativeExtraSql",nativeProjection.joins());
        p.put("ew",listFilters(context,nativeProjection.fields()));
        return new PageResult<>(ApprovalQueryDiagnostics.measure("windowCopied", String.valueOf(context.getModuleCode()), context, () -> mapper.windowCopied(p)),ApprovalQueryDiagnostics.measure("countCopied", String.valueOf(context.getModuleCode()), context, () -> mapper.countCopied(p)));
    }

    private Map<String,Object> parameters(ApprovalTaskQueryContext context,String projection,boolean done) {
        if(!Set.of("BPM","DCC_TASK").contains(projection)) throw new IllegalArgumentException("APPROVAL_PROJECTION_UNSUPPORTED");
        if(!"mysql".equals(configuration.getDatabaseType()) || configuration.getDatabaseTablePrefix()!=null
                && !configuration.getDatabaseTablePrefix().isEmpty())
            throw new IllegalStateException("APPROVAL_QUERY_REQUIRES_MYSQL_UNPREFIXED_FLOWABLE");
        Long tenant=TenantContextHolder.getRequiredTenantId(); Long user=context.getLoginUserId();
        if(user==null || user<=0) throw new IllegalArgumentException("APPROVAL_QUERY_ACTOR_REQUIRED");
        ApprovalQueryWindow w=ApprovalQueryWindow.from(context);
        var p=new HashMap<String,Object>(); p.put("tenant",tenant); p.put("tenantText",tenant.toString());
        p.put("userId",user); p.put("userText",user.toString()); p.put("global",context.isGlobalView());
        p.put("done",done); p.put("projection",projection); p.put("startNode",START_USER_NODE_ID);
        p.put("offset",w.offset());p.put("limit",w.limit());p.put("keyword",literalKeyword(context.getKeyword()));
        Collection<String> groups=null;
        if(!done && !context.isGlobalView()) {
            var query=tasks.createTaskQuery().taskCandidateOrAssigned(user.toString());
            if(!(query instanceof TaskQueryImpl actual)) throw new IllegalStateException("APPROVAL_QUERY_FLOWABLE_VERSION_UNSUPPORTED");
            groups=management.executeCommand(new CandidateGroupsRead(actual));
        }
        p.put("candidateGroups",groups);
        boolean role=!done && !context.isGlobalView()
                && permissions.hasAnyRoles(user,"dcc_registration_certificate_approver");
        p.put("registrationUpload",role && permissions.hasAnyPermissions(user,"dcc:registration-certificate:upload:approve"));
        p.put("registrationDownload",role && permissions.hasAnyPermissions(user,"dcc:registration-certificate:access-request:approve"));
        return p;
    }

    /** Explicit engine read command, also used while exporting a workbench generation. */
    public static final class CandidateGroupsRead implements org.flowable.common.engine.impl.interceptor.Command<Collection<String>> {
        private final TaskQueryImpl query;
        public CandidateGroupsRead(TaskQueryImpl query){this.query=Objects.requireNonNull(query);}
        @Override public Collection<String> execute(org.flowable.common.engine.impl.interceptor.CommandContext context){return query.getCandidateGroups();}
    }

    /** Restricted adapter for the existing formal batch-void approval, never a global BPM inbox. */
    public Map<String,Object> edhrVoidWorkbenchParameters(long tenant,long user,boolean export) {
        if (!Objects.equals(TenantContextHolder.getRequiredTenantId(),tenant))
            throw new IllegalStateException("EDHR_VOID_WORKBENCH_TENANT_MISMATCH");
        var context=ApprovalTaskQueryContext.of(user,ApprovalTaskViewType.TODO,
                cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode.BPM,null,1,100,export);
        var p=parameters(context,"BPM",false);
        p.put("edhrVoidOnly",true);
        verify(p);
        return p;
    }

    /** Same DCC task candidate/ownership contract as the approval center, scoped to this tenant. */
    public Map<String,Object> dccWorkbenchParameters(long tenant,long user) {
        if (!Objects.equals(TenantContextHolder.getRequiredTenantId(),tenant))
            throw new IllegalStateException("DCC_APPROVAL_WORKBENCH_TENANT_MISMATCH");
        var context=ApprovalTaskQueryContext.of(user,ApprovalTaskViewType.TODO,
                cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode.DCC,null,1,100,false);
        var p=parameters(context,"DCC_TASK",false);
        verify(p);
        return p;
    }

    static String literalKeyword(String keyword) {
        if(keyword==null || keyword.isBlank()) return null;
        return "%"+keyword.trim().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%";
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public void requireNativeTaskAuthority(String taskId,Long actor) {
        if (!hasNativeTaskAuthority(taskId, actor)) throw new cn.iocoder.yudao.framework.common.exception.ServiceException(403, "当前用户不具备该待办的审批资格，请刷新待办或联系管理员核对审批候选配置");
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public boolean hasNativeTaskAuthority(String taskId,Long actor) {
        var context=ApprovalTaskQueryContext.of(actor,ApprovalTaskViewType.TODO,
                cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode.BPM,null,1,1,false);
        var p=parameters(context,"BPM",false);p.put("taskId",taskId);verify(p);
        return mapper.count(p)==1;
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public boolean isFormalRegistrationCandidate(String taskId,Long actor) {
        var context=ApprovalTaskQueryContext.of(actor,ApprovalTaskViewType.TODO,
                cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode.BPM,null,1,1,false);
        var p=parameters(context,"BPM",false);p.put("taskId",taskId);p.put("registrationOnly",true);verify(p);
        return mapper.count(p)==1;
    }
    /** Same current-task authority as the inbox, scoped to exactly one process. */
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public boolean hasCurrentProcessTaskAuthority(String processInstanceId, Long actor) {
        if (actor == null || processInstanceId == null || processInstanceId.isBlank()) return false;
        var context=ApprovalTaskQueryContext.of(actor,ApprovalTaskViewType.TODO,
                cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode.BPM,null,1,1,false);
        var p=parameters(context,"BPM",false);
        p.put("processInstanceId",processInstanceId);
        verify(p);
        return mapper.count(p)>0;
    }

    static <T> List<T> exactOrder(List<String> ids,List<T> rows,java.util.function.Function<T,String> identity) {
        var byId=new HashMap<String,T>();
        for(T row:Objects.requireNonNull(rows,"APPROVAL_QUERY_SOURCE_ROWS_REQUIRED"))
            if(byId.put(identity.apply(row),row)!=null) throw new IllegalStateException("APPROVAL_QUERY_SOURCE_DUPLICATE");
        if(byId.size()!=ids.size()) throw new IllegalStateException("APPROVAL_QUERY_SOURCE_WINDOW_CHANGED");
        return ids.stream().map(id->Objects.requireNonNull(byId.get(id),"APPROVAL_QUERY_SOURCE_WINDOW_CHANGED")).toList();
    }
}
