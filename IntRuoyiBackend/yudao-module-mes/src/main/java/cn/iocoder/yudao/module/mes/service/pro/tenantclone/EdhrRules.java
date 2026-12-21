package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrForms.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRowCopy.number;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.*;

/** Rules are collected once across the selection, after all referenced reports and steps are known. */
final class EdhrRules {
    static final String PERMISSION="mes_pro_edhr_process_form_permission_rule",
            TASK="mes_pro_edhr_work_task_assignment_rule", LINK="mes_pro_batch_record_cell_link_rule",
            REPEAT="mes_pro_batch_record_repeat_row_group";
    private static final Map<String,String> LINK_REFS=Map.of("route_id",ROUTE,"route_process_id",STEP,
            "batch_record_definition_id",DEFINITION,"batch_record_version_id",VERSION);
    private final EdhrSourceTables source;
    private final EdhrStaticReports reports;
    private final Map<String,Map<String,Object>> metadata=new HashMap<>();
    private final Map<Long,Set<Long>> reportSets=new HashMap<>();
    static final String ROUTE_VERSION="mes_pro_route_version";
    private record Slot(long step,String key) {}
    private final Map<Slot,Long> slotVersions=new HashMap<>();

    EdhrRules(EdhrSourceTables source,EdhrStaticReports reports,List<Map<String,Object>> meta) {
        this.source=source;
        this.reports=reports;
        for (var row:meta) metadata.put((String)row.get("report_id"),row);
    }

    // syncRouteFormFillRule stores a binding key and a route version in the two batch columns.
    // Identify these from actual formBindings, never from a numeric collision or naming convention.
    void registerSlots(List<Map<String,Object>> bindings,List<Map<String,Object>> routeVersions) {
        Map<Long,Long> active=new HashMap<>();
        for (var version:routeVersions)
            require(active.putIfAbsent(number(version,"route_id"),number(version,"id"))==null,"路线有多个生效版本");
        for (var binding:bindings) if (binding.get("form_template_id")!=null) {
            var slot=new Slot(number(binding,"route_process_id"),(String)binding.get("form_binding_key"));
            Long version=active.get(number(binding,"route_id"));
            require(version!=null && slotVersions.putIfAbsent(slot,version)==null,"表单槽位的正式路线版本不唯一："+slot.key);
        }
    }

    void collect(Set<Long> routes,Map<String,Set<Long>> dependencies) {
        String steps=in(dependencies.get(STEP)), versions=in(dependencies.get(VERSION));
        String templates=in(dependencies.get(TEMPLATE)), selected=in(routes);
        String metaIds=in(dependencies.get(REPORT));
        var permissions=source.find(PERMISSION,"(route_process_id IN "+steps+
                " OR (route_process_id=0 AND batch_record_report_id IN (SELECT report_id FROM "+REPORT+
                " WHERE tenant_id=? AND deleted=0 AND id IN "+metaIds+")))",source.source);
        source.add(new Table(PERMISSION,permissions,Map.of("route_process_id",STEP,"batch_record_definition_id",DEFINITION),
                Set.of(),Set.of("batch_record_report_id","batch_record_version_id","candidate_source_ids"),this::permission));

        var tasks=source.find(TASK,"(route_process_id IN "+steps+" OR (scope_type='ROUTE_PROCESS' AND scope_id IN "+steps+
                ") OR (scope_type IN ('ROUTE','ROUTE_DEADLINE') AND scope_id IN "+selected+"))");
        source.add(new Table(TASK,tasks,Map.of("route_process_id",STEP,"assignee_user_id",USER,"review_user_id",USER),
                Set.of(),Set.of("scope_id","candidate_source_id"),this::task));

        // REPORT_SET is keyed by the smallest metadata ID among siblings, not by the report string.
        if (!metadata.isEmpty()) {
            var sets=source.db.queryForList("SELECT MIN(r.id) AS first_id FROM "+REPORT+" r WHERE r.tenant_id=? AND r.deleted=0 "+
                    "AND r.source_file_sha256<>'' AND r.route_key<>'' GROUP BY r.source_file_sha256,r.route_key "+
                    "HAVING SUM(CASE WHEN r.id IN "+metaIds+" THEN 1 ELSE 0 END)>0",Long.class,source.source);
            for (long first:sets) reportSets.put(first,Set.of());
        }
        String filter="(route_id IN "+selected+" OR route_process_id IN "+steps+" OR batch_record_version_id IN "+versions+
                " OR batch_record_definition_id IN "+in(dependencies.get(DEFINITION))+
                " OR (scope_type='ROUTE_VERSION' AND scope_id IN "+versions+")"+
                " OR (scope_type='FORM_TEMPLATE_VERSION' AND scope_id IN "+templates+")"+
                " OR (scope_type='REPORT_SET' AND scope_id IN "+in(reportSets.keySet())+"))";
        source.add(new Table(LINK,source.find(LINK,filter),LINK_REFS,Set.of(),
                Set.of("scope_id","source_report_id","target_report_id","source_cell_key","source_field_code","template_snapshot_hash"),this::link));
        source.add(new Table(REPEAT,source.find(REPEAT,filter),LINK_REFS,Set.of(),
                Set.of("scope_id","target_report_id","mappings_json","template_snapshot_hash"),this::repeat));

        Ids check=(table,id) -> {
            require(dependencies.getOrDefault(table,Set.of()).contains(id),"规则缺少来源关联："+table+" #"+id);
            return id;
        };
        for (Table table:source.tables) for (var row:table.rows()) {
            try {
                table.references().forEach((field,type) -> {
                    if (row.get(field)!=null && number(row,field)>0) check.get(type,number(row,field));
                });
                table.values(row,check);
            } catch (ErpOperationRejectedException ex) {
                throw new ErpOperationRejectedException(table.name()+" #"+row.get("id")+"："+ex.getMessage(),ex);
            }
        }
    }

    private static long positiveId(String value) {
        try {
            long id=Long.parseLong(value);
            require(id>0,"规则引用编号必须为正数");
            return id;
        } catch (NumberFormatException ex) {
            throw new ErpOperationRejectedException("规则引用编号无效",ex);
        }
    }

    private Map<String,Object> permission(Map<String,Object> row,Ids ids) {
        var out=new HashMap<String,Object>();
        String key=(String)row.get("batch_record_report_id");
        Long slot=slotVersions.get(new Slot(number(row,"route_process_id"),key));
        if (slot!=null) {
            require(!metadata.containsKey(key) && row.get("batch_record_definition_id")==null
                    && number(row,"batch_record_version_id")==slot,"表单槽位权限与路线版本不一致："+key);
            out.put("batch_record_report_id",key);
            out.put("batch_record_version_id",ids.get(ROUTE_VERSION,slot));
        } else {
            out.put("batch_record_report_id",checkedReport(row,"batch_record_report_id"));
            out.put("batch_record_version_id",row.get("batch_record_version_id")==null ? null
                    : ids.get(VERSION,number(row,"batch_record_version_id")));
        }
        String type=switch (Objects.toString(row.get("candidate_source_type"),"")) {
            case "USER","USERS" -> USER;
            case "ROLE" -> "system_role";
            case "DEPT","DEPT_LEADER" -> "system_dept";
            default -> throw new ErpOperationRejectedException("未知工序权限候选来源");
        };
        String candidates=Arrays.stream(Objects.toString(row.get("candidate_source_ids"),"").split(",",-1))
                .map(value -> Long.toString(ids.get(type,positiveId(value.trim())))).collect(Collectors.joining(","));
        out.put("candidate_source_ids",candidates);
        return out;
    }

    private Map<String,Object> task(Map<String,Object> row,Ids ids) {
        long scope=number(row,"scope_id");
        String table=switch (Objects.toString(row.get("scope_type"),"")) {
            case "ROUTE","ROUTE_DEADLINE" -> {
                require(row.get("route_process_id")==null,"路线级任务不能绑定工序");
                yield ROUTE;
            }
            case "ROUTE_PROCESS" -> {
                require(scope==number(row,"route_process_id"),"任务工序与作用域不一致");
                yield STEP;
            }
            default -> throw new ErpOperationRejectedException("未知任务作用域");
        };
        var out=new HashMap<String,Object>();
        out.put("scope_id",ids.get(table,scope));
        Long candidate=null;
        if (row.get("candidate_source_id")!=null) {
            String type=switch (Objects.toString(row.get("candidate_source_type"),"")) {
                case "USER" -> USER;
                case "ROLE_GROUP" -> "system_role";
                case "DEPT_GROUP" -> "system_dept";
                default -> throw new ErpOperationRejectedException("未知任务候选来源");
            };
            candidate=ids.get(type,number(row,"candidate_source_id"));
        }
        out.put("candidate_source_id",candidate);
        return out;
    }

    private String checkedReport(Map<String,Object> row,String field) {
        Object report=row.get(field);
        var meta=metadata.get(report);
        require(meta!=null,"规则引用了范围外的报表："+report);
        for (String key:List.of("batch_record_definition_id","batch_record_version_id"))
            require(row.get(key)==null || number(row,key)==number(meta,key),"规则与报表版本不一致："+report);
        if ("REPORT_SET".equals(row.get("scope_type")))
            require(reportSets.get(number(row,"scope_id")).contains(number(meta,"id")),"报表不属于规则指定的报表集");
        return reports.report(report);
    }

    private Set<Long> members(long first) {
        require(reportSets.containsKey(first),"报表集不在复制范围内");
        if (reportSets.get(first).isEmpty()) {
            var root=source.one(REPORT,"id=?",first);
            var siblings=source.find(REPORT,"source_file_sha256=? AND route_key=?",root.get("source_file_sha256"),root.get("route_key"));
            reportSets.put(first,refs(siblings,"id"));
        }
        return reportSets.get(first);
    }

    private Map<String,Object> target(Map<String,Object> row,Ids ids) {
        var out=new HashMap<String,Object>();
        long scope=number(row,"scope_id");
        String type=Objects.toString(row.get("scope_type"),"");
        if ("ROUTE_VERSION".equals(type)) {
            require(scope==number(row,"batch_record_version_id"),"批记录版本与联动作用域不一致");
            out.put("scope_id",ids.get(VERSION,scope));
        } else {
            require(row.get("batch_record_version_id")==null && row.get("batch_record_definition_id")==null,
                    "非批记录版本规则混入版本编号");
            if ("FORM_TEMPLATE_VERSION".equals(type)) {
                long mapped=ids.get(TEMPLATE,scope);
                require(("FORMTPL:"+scope).equals(row.get("target_report_id")),"表单模板联动目标不符");
                out.put("scope_id",mapped);
                out.put("target_report_id","FORMTPL:"+mapped);
                return out;
            }
            require("REPORT_SET".equals(type),"无法识别联动作用域："+type);
            out.put("scope_id",members(scope).stream().mapToLong(id -> ids.get(REPORT,id)).min().orElseThrow());
        }
        out.put("target_report_id",checkedReport(row,"target_report_id"));
        return out;
    }

    private static String deviceField(String field,Ids ids) {
        int index=field.indexOf("@device:");
        if (index<0) return field; // @deviceGroup uses an encoded name, not an ID.
        int start=index+"@device:".length();
        return field.substring(0,start)+ids.get(EdhrProduction.DEVICE,positiveId(field.substring(start)));
    }

    private static String poolCell(String field) {
        return field.length()<=32 ? field : "PPR:"+DigestUtil.sha256Hex(field).substring(0,28);
    }

    private Map<String,Object> link(Map<String,Object> row,Ids ids) {
        var out=target(row,ids);
        String type=Objects.toString(row.get("source_type"),"");
        String field=(String)row.get("source_field_code"),cell=(String)row.get("source_cell_key");
        String oldPart=null,newPart=null;
        boolean remapHash=false;
        if ("BATCH_RECORD_CELL".equals(type)) {
            out.put("source_report_id",checkedReport(row,"source_report_id"));
        } else {
            require(type.equals(row.get("source_report_id")),"联动虚拟来源与类型不一致");
            out.put("source_report_id",type);
            switch (type) {
                case "PRODUCTION_WORK_ORDER","PRODUCTION_LOSS" -> { /* business field codes */ }
                case "PROCESS_POOL_REPORT" -> {
                    require(field!=null && poolCell(field).equals(cell),"报工来源字段与单元格键不一致");
                    oldPart=type+":"+field;
                    remapHash=field.contains("@device:");
                    field=deviceField(field,ids);
                    cell=poolCell(field);
                    newPart=type+":"+field;
                }
                case "PRODUCTION_PICK_LIST" -> {
                    require(field!=null && field.equals(cell),"领料来源字段不一致");
                    oldPart=type+":"+field;
                    if (field.startsWith("material.")) {
                        remapHash=true;
                        int end=field.indexOf('.',9);
                        require(end>9,"领料来源物料编号无效");
                        field="material."+ids.get("mes_md_item",positiveId(field.substring(9,end)))+field.substring(end);
                    } else require(field.startsWith("materialCode."),"未知领料来源字段");
                    cell=field;
                    newPart=type+":"+field;
                }
                case "PQC_AGGREGATE_DETAIL" -> {
                    int end=cell==null ? -1 : cell.indexOf('|');
                    require(end>11 && cell.startsWith("QA_PROCESS:") && cell.substring(end+1).equals(field),"PQC 来源工序字段无效");
                    remapHash=true;
                    oldPart=type+":"+cell;
                    cell="QA_PROCESS:"+ids.get(EdhrInspections.PROCESS,positiveId(cell.substring(11,end)))+cell.substring(end);
                    newPart=type+":"+cell;
                }
                default -> throw new ErpOperationRejectedException("未知联动来源："+type);
            }
        }
        out.put("source_field_code",field);
        out.put("source_cell_key",cell);
        Object hash=row.get("template_snapshot_hash");
        if (remapHash) {
            String layout=layout(row);
            require(DigestUtil.sha256Hex(oldPart+"|"+layout).equals(hash),"联动来源与原模板摘要不符");
            hash=DigestUtil.sha256Hex(newPart+"|"+layout);
        }
        out.put("template_snapshot_hash",hash);
        return out;
    }

    private String layout(Map<String,Object> row) {
        if (!"FORM_TEMPLATE_VERSION".equals(row.get("scope_type")))
            return reports.layoutHash((String)row.get("target_report_id"));
        var version=source.one(TEMPLATE,"id=?",number(row,"scope_id"));
        var schema=parse((String)version.get("jimu_schema_json"));
        var layout=schema.path("sheetLayoutJson");
        require(layout.isTextual() && !layout.textValue().isBlank() && schema.path("cellRules").isArray()
                && !schema.path("cellRules").isEmpty(),"模板联动缺少可校验的显式布局");
        return DigestUtil.sha256Hex(layout.textValue());
    }

    private Map<String,Object> repeat(Map<String,Object> row,Ids ids) {
        require("ROUTE_VERSION".equals(row.get("scope_type")) && "PROCESS_POOL_REPORT".equals(row.get("source_type")),
                "重复行规则缺少有效批记录版本或报工来源");
        var out=target(row,ids);
        String records=(String)row.get("records_json"),mappings=(String)row.get("mappings_json");
        var entries=tree(mappings);
        var sequence=tree(records);
        require(sequence.isArray() && !sequence.isEmpty() && entries.isArray() && !entries.isEmpty(),"重复行规则缺少记录或映射");
        boolean changed=false,deviceBound=false;
        for (var entry:entries) {
            require("PROCESS_POOL_REPORT".equals(entry.path("sourceType").asText()) && entry.path("sourceFieldCode").isTextual(),
                    "重复行规则含未知来源");
            String field=entry.get("sourceFieldCode").textValue();
            deviceBound|=field.contains("@device:");
            String mapped=deviceField(field,ids);
            if (!mapped.equals(field)) {
                ((ObjectNode)entry).put("sourceFieldCode",mapped);
                changed=true;
            }
        }
        Object hash=row.get("template_snapshot_hash");
        if (deviceBound) {
            String prefix=layout(row)+"|"+records+"|";
            require(DigestUtil.sha256Hex(prefix+mappings).equals(hash),"重复行与原模板摘要不符");
            if (changed) mappings=entries.toString();
            hash=DigestUtil.sha256Hex(prefix+mappings);
        }
        out.put("mappings_json",mappings);
        out.put("template_snapshot_hash",hash);
        return out;
    }
}
