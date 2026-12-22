package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionPublishProjectionServiceImpl.routeFormActionCode;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRowCopy.number;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.*;

/** Keep the two published lists independent. No legacy single-report field creates a binding. */
final class EdhrForms {
    static final String BINDING="mes_pro_route_flow_process_batch_record", TEMPLATE="bpm_form_template_version",
            DEFINITION="mes_pro_batch_record_definition", VERSION="mes_pro_batch_record_version", REPORT="mes_pro_batch_record_report",
            SCOPE="mes_pro_edhr_permission_scope", RULE="mes_pro_edhr_permission_rule", USER="system_users",
            ROUTE="mes_pro_route", STEP="mes_pro_route_process", CONFIG="mes_pro_route_flow_process_config";
    private record Frozen(long step,boolean template,JsonNode json) {}
    private final Map<Long,Frozen> frozen=new LinkedHashMap<>();
    private final Map<Long,Map<String,Object>> rows=new HashMap<>();
    private final Map<Long,Long> templates=new TreeMap<>();
    private final Map<Long,Map<String,Object>> scopeOwners=new HashMap<>();
    private final Map<Long,Long> historicalScopes=new TreeMap<>();
    private EdhrStaticReports reports;

    void read(JsonNode config) {
        long step=id(config,"routeProcessId");
        for (boolean template:List.of(false,true)) {
            String field=template?"formBindings":"batchRecordReports";
            int index=0;
            for (var row:config.path(field)) {
                String path="工序 "+step+" "+field+"["+index+"]";
                index++;
                long key=refId(row,"routeBindingId",path);
                require(frozen.putIfAbsent(key,new Frozen(step,template,row))==null,"同一正式绑定重复出现在工序快照中");
                if (template) {
                    require(!row.hasNonNull("batchRecordReportId") && !row.hasNonNull("batchRecordDefinitionId")
                            && !row.hasNonNull("batchRecordVersionId") && !row.path("formBindingKey").asText("").isBlank(),
                            "独立表单槽位与批记录身份混用");
                    long form=refId(row,"formTemplateId",path), version=refId(row,"lastPublishedTemplateVersionId",path);
                    templates.putIfAbsent(form,version);
                    require(templates.get(form)==version,"同一模板冻结了不同版本");
                    references(row,"candidateSourceIds",path);
                    require(!row.hasNonNull("permissionScopeId"),"槽位另有独立权限范围，不能省略");
                } else {
                    require(!row.hasNonNull("formTemplateId") && row.path("batchRecordReportId").isTextual()
                            && !row.get("batchRecordReportId").asText().isBlank(),"正式批记录缺少字符串报表编号");
                    refId(row,"batchRecordDefinitionId",path);
                    refId(row,"batchRecordVersionId",path);
                    if (row.hasNonNull("permissionScopeId")) refId(row,"permissionScopeId",path);
                    if (row.hasNonNull("reportId")) require(row.get("reportId").equals(row.get("batchRecordReportId")),"报表编号不一致");
                }
            }
        }
    }

    int slots() { return (int) frozen.values().stream().filter(Frozen::template).count(); }
    int records() { return frozen.size()-slots(); }

    private static void match(Map<String,Object> row,JsonNode json,String column,String field) {
        require(Objects.equals(Objects.toString(row.get(column),null),json.path(field).asText(null)),"正式绑定与快照不符："+field);
    }

    private static String candidates(JsonNode json,Ids ids) {
        List<String> mapped=new ArrayList<>();
        for (long value:references(json,"candidateSourceIds","formBindings")) mapped.add(Long.toString(ids.get(candidateTable(json),value)));
        require(new HashSet<>(mapped).size()==mapped.size(),"槽位候选人员重复");
        return String.join(",",mapped);
    }

    void collect(EdhrSourceTables graph,EdhrStaticReports staticReports,long route,List<Map<String,Object>> configs,
                 Set<Long> steps,Set<Long> selectedRoutes) {
        reports=staticReports;
        // Match MesProRouteFlowProcessBatchRecordMapper.selectCurrentProjectionListByRouteIdAndUseType.
        // Superseded process configurations can retain rows for earlier published versions.
        var batchConfigs=refs(configs.stream().filter(c -> "BATCH".equals(c.get("use_type"))).toList(),"id");
        var bindings=graph.find(BINDING,"route_id=? AND use_type='BATCH' AND route_flow_process_config_id IN "+in(batchConfigs),route);
        require(bindings.size()==frozen.size(),"正式绑定数量与发布快照不符");
        for (var row:bindings) {
            long key=number(row,"id");
            Frozen f=frozen.get(key);
            require(f!=null && f.step==number(row,"route_process_id") && "BATCH".equals(row.get("use_type"))
                    && configs.stream().anyMatch(c -> number(c,"id")==number(row,"route_flow_process_config_id")
                    && number(c,"route_process_id")==f.step && "BATCH".equals(c.get("use_type"))),"正式绑定未关联对应的批记录工序："+key);
            rows.put(key,row);
            require(!f.json.hasNonNull("formDefinitionId") && row.get("form_definition_id")==null,
                    "绑定含未支持的独立表单定义");
            // globalSyncKey is a route-local editor group, not a database ID.
            require(f.template || row.get("global_sync_key")==null,"批记录不能使用表单槽位同步组");
            if (row.get("required_condition_json")!=null || f.json.hasNonNull("requiredConditionJson")) {
                var condition=parse(f.json.path("requiredConditionJson").asText(null));
                require(condition.size()==1 && "HAS_ACTUAL_LOSS".equals(condition.path("type").asText())
                        && condition.equals(parse((String)row.get("required_condition_json"))),
                        "条件必填规则未知或与快照不一致："+key);
            }
            for (var field:List.of("batchRecordReportId","batchRecordDefinitionId","batchRecordVersionId","formSlotType","reportSort",
                    "permissionScopeId","recordCategory","validationProfile","requiredPolicy","ownerRoleKey","archiveVisibility",
                    "recordCategorySnapshotHash","slotConfigSnapshotHash","formTemplateId","lastPublishedTemplateVersionId",
                    "lastPublishedTemplateVersionNo","formBindingKey","sharedFormKey","candidateSourceType","globalSyncKey")) {
                match(row,f.json,field.replaceAll("([A-Z])","_$1").toLowerCase(Locale.ROOT),field);
            }
            require(row.get("recordbook_enabled") instanceof Boolean && (!f.json.hasNonNull("recordbookEnabled")
                    || Objects.equals(row.get("recordbook_enabled"),f.json.get("recordbookEnabled").booleanValue())),"记录本开关不一致");
            require(f.json.hasNonNull("instanceScope") ? f.json.path("instanceScope").asText().equals(row.get("instance_scope"))
                    : "PROCESS".equals(row.get("instance_scope")),"实例范围不符");
            if (row.get("fillable_scope_json")!=null || f.json.hasNonNull("fillableScopeJson")) {
                require(row.get("fillable_scope_json")!=null && f.json.hasNonNull("fillableScopeJson") &&
                        parse(row.get("fillable_scope_json").toString()).equals(parse(f.json.get("fillableScopeJson").asText())),"可填范围不一致");
            }
            if (f.template) {
                require(candidates(f.json,(table,id) -> id).equals(Objects.toString(row.get("candidate_source_ids"),"")),"槽位候选人与正式记录不符");
            } else {
                require(row.get("candidate_source_ids")==null && row.get("candidate_source_type")==null,"批记录含未支持的独立候选人");
                if (row.get("permission_scope_id")==null) continue;
                long scope=number(row,"permission_scope_id");
                var first=scopeOwners.putIfAbsent(scope,row);
                require(first==null || Objects.equals(first.get("batch_record_report_id"),row.get("batch_record_report_id")),
                        "不同报表不能共用同一对象权限范围："+scope);
            }
        }
        collectReports(graph,bindings,selectedRoutes);
        collectScopes(graph,route,steps,selectedRoutes);
        var versions=graph.find(TEMPLATE,"id IN "+in(new TreeSet<>(templates.values())));
        require(versions.size()==templates.size(),"缺少槽位已发布版本");
        for (var version:versions) {
            long form=number(version,"template_id");
            require(Objects.equals(templates.get(form),number(version,"id")) && "PUBLISHED".equals(version.get("status"))
                    && (version.get("batch_record_report_id")==null || ("FORMTPL:"+version.get("id")).equals(version.get("batch_record_report_id")))
                    && version.get("source_file_content") instanceof String,"槽位模板缺少已发布内容或另有报表关联");
            try {
                require(Base64.getDecoder().decode((String)version.get("source_file_content")).length>0,"槽位模板源文件为空");
            } catch (IllegalArgumentException ex) {
                throw new cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException("槽位模板源文件不是有效的 Base64",ex);
            }
            for (var field:List.of("recognized_schema_json","jimu_schema_json")) {
                require(version.get(field) instanceof String,"模板缺少结构："+field);
                var schema=tree((String)version.get(field));
                require((schema.isArray() || schema.isObject()) && !schema.isEmpty(),"模板结构为空或格式错误："+field);
                EdhrStaticReports.checkStatic(schema);
            }
            for (var f:frozen.values()) if (f.template && refId(f.json,"formTemplateId","formBindings")==form) {
                match(version,f.json,"version_no","lastPublishedTemplateVersionNo");
                match(version,f.json,"template_name","formTemplateName");
            }
        }
        graph.add(TEMPLATE,versions,Map.of(),"template_id","batch_record_report_id");
        graph.add(new Table(BINDING,bindings,Map.of("route_id",ROUTE,"route_process_id",STEP,"route_flow_process_config_id",CONFIG,
                "batch_record_definition_id",DEFINITION,"batch_record_version_id",VERSION,"permission_scope_id",SCOPE,
                "last_published_template_version_id",TEMPLATE),Set.of("form_definition_id"),Set.of("batch_record_report_id","form_template_id",
                "candidate_source_ids","record_category_snapshot_hash","slot_config_snapshot_hash"),this::mapped));
    }

    private void collectReports(EdhrSourceTables graph,List<Map<String,Object>> bindings,Set<Long> selectedRoutes) {
        Map<Long,Long> current=new TreeMap<>();
        var definitions=refs(bindings,"batch_record_definition_id");
        var versions=refs(bindings,"batch_record_version_id");
        var defs=graph.find(DEFINITION,"id IN "+in(definitions));
        require(defs.size()==definitions.size(),"缺少批记录定义");
        for (var def:defs) if (def.get("current_version_id")!=null)
            current.put(number(def,"id"),number(def,"current_version_id"));
        // A binding and the definition's current pointer are independent. Never promote a draft.
        versions.addAll(current.values());
        var selected=graph.find(VERSION,"id IN "+in(versions));
        require(selected.size()==versions.size(),"缺少批记录版本");
        Map<Long,Long> owners=new HashMap<>();
        for (var v:selected) {
            require(v.get("route_id")==null || selectedRoutes.contains(number(v,"route_id")),
                    "批记录版本引用了范围外的路线："+v.get("route_id")+"，不能改绑到当前路线");
            require(number(v,"child_form_member_count")==0,"批记录版本含未支持的子表单关联");
            owners.put(number(v,"id"),number(v,"definition_id"));
        }
        current.forEach((definition,version) -> require(definition.equals(owners.get(version)),"批记录当前版本不属于对应定义"));
        var meta=graph.find(REPORT,"batch_record_version_id IN "+in(versions));
        for (var report:meta) {
            require(report.get("form_definition_id")==null && report.get("form_version_id")==null
                    && Objects.equals(owners.get(number(report,"batch_record_version_id")),number(report,"batch_record_definition_id")),
                    "报表依赖独立表单或版本不一致");
            reports.collect(report);
        }
        for (var f:frozen.values()) if (!f.template) {
            var matches=meta.stream().filter(r -> Objects.equals(r.get("report_id"),f.json.get("batchRecordReportId").asText())).toList();
            require(matches.size()==1,"冻结报表不在对应批记录版本");
            var report=matches.get(0);
            match(report,f.json,"batch_record_definition_id","batchRecordDefinitionId");
            match(report,f.json,"batch_record_version_id","batchRecordVersionId");
            if (f.json.hasNonNull("reportCode")) match(report,f.json,"report_code","reportCode");
        }
        graph.add(DEFINITION,defs,Map.of(),"current_version_id");
        graph.add(VERSION,selected,Map.of("definition_id",DEFINITION,"route_id",ROUTE,"submitted_by",USER,"approved_by",USER),
                "source_version_id","source_route_id","approval_instance_id");
        graph.add(new Table(REPORT,meta,Map.of("batch_record_definition_id",DEFINITION,"batch_record_version_id",VERSION),
                Set.of("form_definition_id","form_version_id"),Set.of("report_id","report_code","report_category_id","sample_key"),
                (row,ids) -> reports.mapped(row)));
    }

    private void collectScopes(EdhrSourceTables graph,long route,Set<Long> steps,Set<Long> selectedRoutes) {
        var scopes=graph.find(SCOPE,"(id IN "+in(scopeOwners.keySet())+" OR (object_type='ROUTE' AND object_id=?))",Long.toString(route));
        require(refs(scopes,"id").containsAll(scopeOwners.keySet()),"正式报表权限范围缺失");
        var rules=graph.find(RULE,"scope_id IN "+in(refs(scopes,"id")));
        Map<Long,Long> scopeSteps=new HashMap<>();
        for (var scope:scopes) {
            long key=number(scope,"id");
            require(scope.get("parent_scope_id")==null,"权限范围有上级依赖，不能省略");
            var binding=scopeOwners.get(key);
            if (binding==null) continue;
            // Preserve the scope's own object. Replacing its step with the binding's step could grant new access.
            String object=Objects.toString(scope.get("object_id"),"");
            String error="权限范围引用的工序或报表无法映射："+key+"，原对象："+object;
            int separator=object.indexOf('|');
            require("ROUTE_PROCESS_BATCH_RECORD".equals(scope.get("object_type")) && separator>0
                    && object.substring(separator+1).equals(binding.get("batch_record_report_id")),error);
            String raw=object.substring(0,separator);
            require(raw.matches("[1-9][0-9]{0,18}") && (raw.length()<19 || raw.compareTo(Long.toString(Long.MAX_VALUE))<=0),error);
            long step=Long.parseLong(raw);
            if (!steps.contains(step)) {
                step=historicalScopeStep(graph,selectedRoutes,steps,step,error);
                historicalScopes.put(key,step);
            }
            scopeSteps.put(key,step);
        }
        graph.add(new Table(SCOPE,scopes,Map.of("create_user_id",USER,"update_user_id",USER),Set.of("parent_scope_id"),Set.of("object_id"),
                (row,ids) -> {
                    long key=number(row,"id");
                    var owner=scopeOwners.get(key);
                    return Map.of("object_id",owner==null ? Long.toString(ids.get(ROUTE,route)) :
                            ids.get(STEP,scopeSteps.get(key))+"|"+reports.report(owner.get("batch_record_report_id")));
                }));
        graph.add(new Table(RULE,rules,Map.of("scope_id",SCOPE,"create_user_id",USER,"update_user_id",USER),Set.of(),Set.of("subject_id"),
                (row,ids) -> {
                    String type=Objects.toString(row.get("subject_type"),"");
                    require(Set.of("USER","ROLE").contains(type),"权限规则主体不是人员或业务角色");
                    return Map.of("subject_id",ids.get(type.equals("USER")?USER:"system_role",number(row,"subject_id")));
                }));
    }

    // Republishing can replace the route-process row while retaining the frozen scope ID.
    // The deleted row proves identity only; it must never be inserted into the new route.
    private long historicalScopeStep(EdhrSourceTables graph,Set<Long> selectedRoutes,Set<Long> steps,long oldStep,String error) {
        var matches=graph.db.queryForList("""
                SELECT live.id FROM mes_pro_route_process prev
                JOIN mes_pro_route_process live ON live.tenant_id=prev.tenant_id AND live.route_id=prev.route_id
                    AND live.process_id=prev.process_id AND live.deleted=0
                WHERE prev.tenant_id=? AND prev.id=? AND prev.deleted=1 AND prev.process_id>0 AND prev.route_id IN
                """+in(selectedRoutes),Long.class,graph.source,oldStep);
        require(matches.size()==1 && steps.contains(matches.get(0)),error+"，同路线同工序的有效记录数："+matches.size());
        return matches.get(0);
    }

    // A reused report may be referenced by several routes. Only its original route's
    // published binding can prove ownership, regardless of which graph was collected first.
    Map<Long,Long> historicalScopes() { return Map.copyOf(historicalScopes); }

    void validateHistoricalScopes(List<Map<String,Object>> bindings) {
        historicalScopes.forEach((scope,step) -> require(bindings.stream().anyMatch(row ->
                row.get("permission_scope_id")!=null && number(row,"permission_scope_id")==scope
                && number(row,"route_process_id")==step && Objects.equals(row.get("batch_record_report_id"),
                scopeOwners.get(scope).get("batch_record_report_id"))),
                "历史权限范围在对应工序没有正式报表绑定："+scope+"，工序："+step));
    }

    // Published MES slots are matched by the route VERSION and binding key, not by the route ID.
    // Do not create a policy for an unconfigured source or copy unrelated DCC approval policies.
    private record SlotPolicy(Map<String,Object> row,String bindingKey,long templateVersion) {}
    private final List<SlotPolicy> policies=new ArrayList<>();

    void collectPolicies(EdhrSourceTables graph,long routeVersion) {
        Set<String> actions=new HashSet<>();
        for (var f:frozen.values()) if (f.template) {
            String key=f.json.get("formBindingKey").textValue();
            String action=routeFormActionCode(routeVersion,key);
            require(actions.add(action),"表单槽位操作编码重复："+key);
            var matches=graph.find("bpm_business_approval_policy","data_domain='MES' AND system_code='MES' "+
                    "AND object_type='EDHR_ROUTE_FORM' AND action_code=? AND object_state IN ('ACTIVE','ALL') AND status='PUBLISHED'",action);
            if (matches.isEmpty()) continue;
            require(matches.size()==1,"表单槽位有多个生效策略："+key);
            var policy=matches.get(0);
            require("DIRECT".equals(policy.get("policy_mode")) && policy.get("process_definition_key")==null
                    && "MES_EDHR_ROUTE_FORM_FILL".equals(policy.get("effect_executor_code"))
                    && "REQUIRED".equals(policy.get("form_policy_type")),"槽位含非标准审批流程："+key);
            var slots=tree((String)policy.get("form_slots_json"));
            var slot=slots.path(0);
            var ref=slot.path("templateVersionRef");
            long version=refId(f.json,"lastPublishedTemplateVersionId","formBindings");
            require(slots.isArray() && slots.size()==1 && "EDHR_ROUTE_FORM".equals(slot.path("slotCode").asText())
                    && slot.path("required").isBoolean() && ref.path("templateCode").isTextual()
                    && ref.get("templateCode").textValue().equals(f.json.get("formTemplateId").asText())
                    && (!ref.hasNonNull("versionId") || refId(ref,"versionId","templateVersionRef")==version),
                    "槽位策略与冻结模板不一致："+key);
            policies.add(new SlotPolicy(policy,key,version));
        }
    }

    List<Map<String,Object>> policyEvidence() {
        return policies.stream().map(SlotPolicy::row).toList();
    }

    void copyPolicies(JdbcTemplate db,Ids ids,long source,long tenant,long actor,long newVersion) {
        for (var policy:policies) {
            long template=ids.get(TEMPLATE,policy.templateVersion);
            var slots=tree((String)policy.row.get("form_slots_json"));
            var ref=(ObjectNode)slots.get(0).get("templateVersionRef");
            ref.put("templateCode",Long.toString(template));
            if (ref.hasNonNull("versionId")) ref.put("versionId",template);
            String action=routeFormActionCode(newVersion,policy.bindingKey);
            require(db.update("""
                    INSERT INTO bpm_business_approval_policy(tenant_id,data_domain,system_code,object_type,action_code,
                        object_state,policy_mode,process_definition_key,effect_executor_code,form_policy_type,form_slots_json,
                        status,remark,creator,updater)
                    SELECT ?,data_domain,system_code,object_type,?,object_state,policy_mode,process_definition_key,
                        effect_executor_code,form_policy_type,?,status,remark,?,? FROM bpm_business_approval_policy
                    WHERE tenant_id=? AND id=? AND deleted=0 AND status='PUBLISHED' AND action_code=?
                    """,tenant,action,slots.toString(),actor,actor,source,number(policy.row,"id"),policy.row.get("action_code"))==1,
                    "表单槽位策略复制失败："+policy.bindingKey);
        }
    }

    static String hash(Map<String,Object> row,boolean template,boolean slot) {
        List<String> keys=new ArrayList<>(List.of("route_id","route_process_id"));
        if (template) keys.addAll(List.of("form_binding_key","form_template_id","last_published_template_version_id"));
        else keys.add("batch_record_report_id");
        if (slot || template) keys.add("form_slot_type");
        keys.addAll(List.of("record_category","validation_profile","recordbook_enabled","permission_scope_id"));
        if (slot) keys.addAll(List.of("required_policy","required_condition_json","owner_role_key","archive_visibility"));
        keys.add("report_sort");
        if (slot) {
            keys.addAll(List.of("instance_scope","shared_form_key","fillable_scope_json"));
            if (template) keys.addAll(List.of("candidate_source_type","candidate_source_ids"));
        }
        return DigestUtil.sha256Hex(keys.stream().map(k -> Objects.toString(row.get(k),"")).collect(Collectors.joining("|")));
    }

    private Map<String,Object> mapped(Map<String,Object> row,Ids ids) {
        var f=frozen.get(number(row,"id"));
        var out=new HashMap<String,Object>();
        out.put("batch_record_report_id",f.template?null:reports.report(row.get("batch_record_report_id")));
        out.put("form_template_id",f.template?ids.get(TEMPLATE,refId(f.json,"lastPublishedTemplateVersionId","formBindings")):null);
        out.put("candidate_source_ids",row.get("candidate_source_ids")==null?null:candidates(f.json,ids));
        var values=new HashMap<>(row);
        values.putAll(out);
        values.put("route_id",ids.get(ROUTE,number(row,"route_id")));
        values.put("route_process_id",ids.get(STEP,f.step));
        values.put("last_published_template_version_id",out.get("form_template_id"));
        values.put("permission_scope_id",row.get("permission_scope_id")==null?null:ids.get(SCOPE,number(row,"permission_scope_id")));
        values.put("fillable_scope_json",f.json.path("fillableScopeJson").asText(null));
        values.put("required_condition_json",f.json.path("requiredConditionJson").asText(null));
        out.put("record_category_snapshot_hash",hash(values,f.template,false));
        out.put("slot_config_snapshot_hash",hash(values,f.template,true));
        return out;
    }

    Table legacy(String table,List<Map<String,Object>> data,Map<String,String> refs) {
        return new Table(table,data,refs,Set.of(),Set.of("batch_record_report_id"),(row,ids) -> {
            Object id=row.get("batch_record_report_id");
            return Collections.singletonMap("batch_record_report_id",id==null?null:reports.report(id));
        });
    }

    void remapConfig(JsonNode config,Ids ids) {
        remap(config,"id",CONFIG,ids); remap(config,"routeId",ROUTE,ids);
        remap(config,"routeFlowConfigId","mes_pro_route_flow_config",ids);
        if (config.hasNonNull("batchRecordReportId")) ((ObjectNode)config).put("batchRecordReportId",reports.report(config.get("batchRecordReportId").asText()));
        for (var field:List.of("batchRecordReports","formBindings")) for (var json:config.path(field)) {
            long key=refId(json,"routeBindingId",field);
            require(rows.containsKey(key),"未核验正式绑定："+key);
            var mapped=mapped(rows.get(key),ids);
            var out=(ObjectNode)json;
            remapRef(out,"routeBindingId",BINDING,ids);
            if (field.equals("formBindings")) {
                remapRef(out,"lastPublishedTemplateVersionId",TEMPLATE,ids);
                out.put("formTemplateId",id(out,"lastPublishedTemplateVersionId"));
                remapCandidates(out,ids);
            } else {
                String report=(String)mapped.get("batch_record_report_id");
                out.put("batchRecordReportId",report);
                if (out.hasNonNull("reportId")) out.put("reportId",report);
                if (out.hasNonNull("reportCode")) out.put("reportCode","EBR_"+report);
                remapRef(out,"batchRecordDefinitionId",DEFINITION,ids); remapRef(out,"batchRecordVersionId",VERSION,ids);
                remapRef(out,"permissionScopeId",SCOPE,ids);
            }
            out.put("recordCategorySnapshotHash",(String)mapped.get("record_category_snapshot_hash"));
            out.put("slotConfigSnapshotHash",(String)mapped.get("slot_config_snapshot_hash"));
        }
    }

    // Link each identity once after merging all routes. Multiple routes may use the same definition.
    static void link(JdbcTemplate db,Ids ids,long tenant,List<Map<String,Object>> definitions,List<Map<String,Object>> templates) {
        for (var row:definitions) if (row.get("current_version_id")!=null) {
            require(db.update("UPDATE mes_pro_batch_record_definition SET current_version_id=? WHERE tenant_id=? AND id=? AND current_version_id IS NULL",
                    ids.get(VERSION,number(row,"current_version_id")),tenant,ids.get(DEFINITION,number(row,"id")))==1,"批记录当前版本回填失败");
        }
        for (var row:templates) {
            long target=ids.get(TEMPLATE,number(row,"id"));
            require(db.update("UPDATE bpm_form_template_version SET template_id=id,batch_record_report_id=? WHERE tenant_id=? AND id=? AND template_id IS NULL",
                    row.get("batch_record_report_id")==null ? null : "FORMTPL:"+target,tenant,target)==1,"表单模板身份回填失败");
        }
    }
}
