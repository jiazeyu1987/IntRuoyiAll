package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;
import java.util.stream.Collectors;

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
    private final Map<Long,Long> current=new TreeMap<>();
    private final Map<Long,Long> templates=new TreeMap<>();
    private final Map<Long,Map<String,Object>> scopeOwners=new HashMap<>();
    private EdhrStaticReports reports;

    void read(JsonNode config) {
        long step=id(config,"routeProcessId");
        for (boolean template:List.of(false,true)) {
            for (var row:config.path(template?"formBindings":"batchRecordReports")) {
                long key=id(row,"routeBindingId");
                require(frozen.putIfAbsent(key,new Frozen(step,template,row))==null,"同一正式绑定重复出现在工序快照中");
                if (template) {
                    require(!row.hasNonNull("batchRecordReportId") && !row.hasNonNull("batchRecordDefinitionId")
                            && !row.hasNonNull("batchRecordVersionId") && !row.path("formBindingKey").asText("").isBlank(),
                            "独立表单槽位与批记录身份混用");
                    long form=id(row,"formTemplateId"), version=id(row,"lastPublishedTemplateVersionId");
                    templates.putIfAbsent(form,version);
                    require(templates.get(form)==version,"同一模板冻结了不同版本");
                    require("USERS".equals(row.path("candidateSourceType").asText()) && row.path("candidateSourceIds").isArray()
                            && !row.path("candidateSourceIds").isEmpty(),"槽位需要明确的填写人员");
                    require(!row.hasNonNull("permissionScopeId"),"槽位另有独立权限范围，不能省略");
                } else {
                    require(!row.hasNonNull("formTemplateId") && row.path("batchRecordReportId").isTextual()
                            && !row.get("batchRecordReportId").asText().isBlank(),"正式批记录缺少字符串报表编号");
                    id(row,"batchRecordDefinitionId"); id(row,"batchRecordVersionId"); id(row,"permissionScopeId");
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
        for (var value:json.path("candidateSourceIds")) mapped.add(Long.toString(ids.get(USER,positive(value))));
        require(new HashSet<>(mapped).size()==mapped.size(),"槽位候选人员重复");
        return String.join(",",mapped);
    }

    void collect(EdhrSourceTables graph,EdhrStaticReports staticReports,long route,List<Map<String,Object>> configs,Set<Long> steps) {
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
            require(!f.json.hasNonNull("requiredConditionJson") && !f.json.hasNonNull("formDefinitionId")
                    && row.get("form_definition_id")==null && row.get("global_sync_key")==null && row.get("required_condition_json")==null,
                    "绑定含独立表单定义、全局同步或条件规则，不能省略");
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
                require(candidates(f.json,(table,id) -> id).equals(row.get("candidate_source_ids")),"槽位候选人与正式记录不符");
            } else {
                require(row.get("candidate_source_ids")==null && row.get("candidate_source_type")==null,"批记录含未支持的独立候选人");
                long scope=number(row,"permission_scope_id");
                require(scopeOwners.putIfAbsent(scope,row)==null,"多个绑定共用同一对象权限范围");
            }
        }
        for (String table:List.of("mes_pro_edhr_process_form_permission_rule","mes_pro_edhr_work_task_assignment_rule"))
            require(graph.find(table,"route_process_id IN "+in(steps)).isEmpty(),"不能省略工序独立规则："+table);
        require(graph.find("mes_pro_edhr_form_version_route","route_id=?",route).isEmpty(),"路线另有独立表单版本关联");
        collectReports(graph,bindings,route);
        collectScopes(graph,route);
        var versions=graph.find(TEMPLATE,"id IN "+in(new TreeSet<>(templates.values())));
        require(versions.size()==templates.size(),"缺少槽位已发布版本");
        for (var version:versions) {
            long form=number(version,"template_id");
            require(Objects.equals(templates.get(form),number(version,"id")) && "PUBLISHED".equals(version.get("status"))
                    && version.get("batch_record_report_id")==null && version.get("source_file_content") instanceof byte[] data && data.length>0,
                    "槽位模板缺少已发布内容或另有报表关联");
            for (var field:List.of("recognized_schema_json","jimu_schema_json")) {
                require(version.get(field) instanceof String,"模板缺少结构："+field);
                var schema=tree((String)version.get(field));
                require((schema.isArray() || schema.isObject()) && !schema.isEmpty(),"模板结构为空或格式错误："+field);
                EdhrStaticReports.checkStatic(schema);
            }
            for (var f:frozen.values()) if (f.template && id(f.json,"formTemplateId")==form) {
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

    private void collectReports(EdhrSourceTables graph,List<Map<String,Object>> bindings,long route) {
        var definitions=refs(bindings,"batch_record_definition_id");
        var versions=refs(bindings,"batch_record_version_id");
        var defs=graph.find(DEFINITION,"id IN "+in(definitions));
        var approved=graph.find(VERSION,"id IN "+in(versions));
        require(defs.size()==definitions.size() && approved.size()==versions.size(),"缺少批记录定义或版本");
        for (var def:defs) {
            require(def.get("current_version_id")!=null,"批记录定义没有当前生效版本，不能用草稿代替正式表单："+number(def,"id"));
            current.put(number(def,"id"),number(def,"current_version_id"));
        }
        for (var v:approved) {
            require(Objects.equals(current.get(number(v,"definition_id")),number(v,"id")) && "APPROVED".equals(v.get("status"))
                    && number(v,"child_form_member_count")==0 && number(v,"route_id")==route,"只能复制本路线当前已批准且无子表单的批记录版本");
        }
        for (var table:List.of("mes_pro_batch_record_cell_link_rule","mes_pro_batch_record_repeat_group","mes_pro_batch_record_repeat_row_group"))
            require(graph.find(table,"(route_id=? OR batch_record_version_id IN "+in(versions)+" OR batch_record_definition_id IN "+in(definitions)+")",route)
                    .isEmpty(),"批记录有关联或重复行规则，不能省略："+table);
        var meta=graph.find(REPORT,"batch_record_version_id IN "+in(versions));
        for (var report:meta) {
            require(report.get("form_definition_id")==null && report.get("form_version_id")==null
                    && Objects.equals(current.get(number(report,"batch_record_definition_id")),number(report,"batch_record_version_id")),
                    "报表依赖独立表单或版本不一致");
            reports.collect(report);
        }
        for (var f:frozen.values()) if (!f.template) {
            var matches=meta.stream().filter(r -> Objects.equals(r.get("report_id"),f.json.get("batchRecordReportId").asText())).toList();
            require(matches.size()==1,"冻结报表不在对应正式版本");
            var report=matches.get(0);
            match(report,f.json,"batch_record_definition_id","batchRecordDefinitionId");
            match(report,f.json,"batch_record_version_id","batchRecordVersionId");
            if (f.json.hasNonNull("reportCode")) match(report,f.json,"report_code","reportCode");
        }
        graph.add(DEFINITION,defs,Map.of(),"current_version_id");
        graph.add(VERSION,approved,Map.of("definition_id",DEFINITION,"route_id",ROUTE,"submitted_by",USER,"approved_by",USER),
                "source_version_id","source_route_id","approval_instance_id");
        graph.add(new Table(REPORT,meta,Map.of("batch_record_definition_id",DEFINITION,"batch_record_version_id",VERSION),
                Set.of("form_definition_id","form_version_id"),Set.of("report_id","report_code","report_category_id","sample_key"),
                (row,ids) -> reports.mapped(row)));
    }

    private void collectScopes(EdhrSourceTables graph,long route) {
        var scopes=graph.find(SCOPE,"(id IN "+in(scopeOwners.keySet())+" OR (object_type='ROUTE' AND object_id=?))",Long.toString(route));
        require(refs(scopes,"id").containsAll(scopeOwners.keySet()),"正式报表权限范围缺失");
        var rules=graph.find(RULE,"scope_id IN "+in(refs(scopes,"id")));
        for (var scope:scopes) {
            long key=number(scope,"id");
            require(scope.get("parent_scope_id")==null && "ENABLED".equals(scope.get("status")),"权限范围已停用或有上级依赖");
            var binding=scopeOwners.get(key);
            if (binding==null) continue;
            require("ROUTE_PROCESS_BATCH_RECORD".equals(scope.get("object_type")) &&
                    (binding.get("route_process_id")+"|"+binding.get("batch_record_report_id")).equals(scope.get("object_id")),
                    "权限范围与正式绑定对象不一致："+key);
            require(rules.stream().anyMatch(r -> number(r,"scope_id")==key && "ENABLED".equals(r.get("status"))
                    && "ALLOW".equals(r.get("decision")) && "FILL".equals(r.get("ability"))),"报表没有明确的填写授权："+key);
        }
        graph.add(new Table(SCOPE,scopes,Map.of("create_user_id",USER,"update_user_id",USER),Set.of("parent_scope_id"),Set.of("object_id"),
                (row,ids) -> {
                    var owner=scopeOwners.get(number(row,"id"));
                    return Map.of("object_id",owner==null ? Long.toString(ids.get(ROUTE,route)) :
                            ids.get(STEP,number(owner,"route_process_id"))+"|"+reports.report(owner.get("batch_record_report_id")));
                }));
        graph.add(new Table(RULE,rules,Map.of("scope_id",SCOPE,"create_user_id",USER,"update_user_id",USER),Set.of(),Set.of("subject_id"),
                (row,ids) -> {
                    String type=Objects.toString(row.get("subject_type"),"");
                    require(Set.of("USER","ROLE").contains(type),"权限规则主体不是人员或业务角色");
                    return Map.of("subject_id",ids.get(type.equals("USER")?USER:"system_role",number(row,"subject_id")));
                }));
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
        out.put("form_template_id",f.template?ids.get(TEMPLATE,id(f.json,"lastPublishedTemplateVersionId")):null);
        out.put("candidate_source_ids",f.template?candidates(f.json,ids):null);
        var values=new HashMap<>(row);
        values.putAll(out);
        values.put("route_id",ids.get(ROUTE,number(row,"route_id")));
        values.put("route_process_id",ids.get(STEP,f.step));
        values.put("last_published_template_version_id",out.get("form_template_id"));
        values.put("permission_scope_id",f.template?null:ids.get(SCOPE,number(row,"permission_scope_id")));
        values.put("fillable_scope_json",f.json.path("fillableScopeJson").asText(null));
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
            long key=id(json,"routeBindingId");
            require(rows.containsKey(key),"未核验正式绑定："+key);
            var mapped=mapped(rows.get(key),ids);
            var out=(ObjectNode)json;
            remap(out,"routeBindingId",BINDING,ids);
            if (field.equals("formBindings")) {
                remap(out,"lastPublishedTemplateVersionId",TEMPLATE,ids);
                out.put("formTemplateId",id(out,"lastPublishedTemplateVersionId"));
                array(out,"candidateSourceIds",x -> ids.get(USER,x));
            } else {
                String report=(String)mapped.get("batch_record_report_id");
                out.put("batchRecordReportId",report);
                if (out.hasNonNull("reportId")) out.put("reportId",report);
                if (out.hasNonNull("reportCode")) out.put("reportCode","EBR_"+report);
                remap(out,"batchRecordDefinitionId",DEFINITION,ids); remap(out,"batchRecordVersionId",VERSION,ids);
                remap(out,"permissionScopeId",SCOPE,ids);
            }
            out.put("recordCategorySnapshotHash",(String)mapped.get("record_category_snapshot_hash"));
            out.put("slotConfigSnapshotHash",(String)mapped.get("slot_config_snapshot_hash"));
        }
    }

    void link(JdbcTemplate db,Ids ids,long tenant,Set<Long> linkedTemplates) {
        current.forEach((def,version) -> require(db.update("UPDATE mes_pro_batch_record_definition SET current_version_id=? WHERE tenant_id=? AND id=? AND current_version_id IS NULL",
                ids.get(VERSION,version),tenant,ids.get(DEFINITION,def))==1,"批记录当前版本回填失败"));
        templates.values().stream().filter(linkedTemplates::add).forEach(version -> require(db.update("UPDATE bpm_form_template_version SET template_id=id WHERE tenant_id=? AND id=? AND template_id IS NULL",
                tenant,ids.get(TEMPLATE,version))==1,"表单模板身份回填失败"));
    }
}
