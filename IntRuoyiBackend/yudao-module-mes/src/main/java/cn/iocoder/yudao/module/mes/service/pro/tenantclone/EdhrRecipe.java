package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.function.LongUnaryOperator;

/** Rebuild the published recipe, including the numeric keys of material and process maps. */
final class EdhrRecipe {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final MesProRouteSnapshotCanonicalizer canonical;
    final EdhrProduction production;
    final EdhrForms forms=new EdhrForms();
    private final ObjectNode recipe;
    static final String MACHINE="mes_dv_machinery", MACHINE_TYPE="mes_dv_machinery_type", WORKSHOP="mes_md_workshop";
    final Set<Long> machines=new TreeSet<>(), workshops=new TreeSet<>();
    static final String BOM="mes_pro_route_product_bom";
    final Set<Long> bomProcesses=new TreeSet<>();
    private final Set<Long> items = new TreeSet<>();

    EdhrRecipe(MesProRouteSnapshotCanonicalizer canonical, long route, String json, String digest) {
        this.canonical = canonical;
        require(canonical.validate(route,json).ready() && canonical.sha256(json).equals(digest), "来源正式路线快照无效");
        recipe = parse(json);
        JsonNode configs = recipe.path("configSnapshots");
        for (String key:List.of("products","scheduleConfigs"))
            require(!configs.hasNonNull(key) || configs.get(key).isContainerNode(),"路线配置格式错误："+key);
        var boms=configs.path("productBoms");
        if (configs.hasNonNull("productBoms")) {
            require(boms.isContainerNode(),"产品 BOM 配置格式错误");
            Set<String> keys=new HashSet<>();
            for (var bom:boms) {
                String key=bomKey(bom);
                require(keys.add(key) && (!boms.isObject() || boms.get(key)==bom),"产品 BOM 组合键重复或与内容不符："+key);
                bomProcesses.add(id(bom,"processId"));
                items.add(id(bom,"productId"));
                items.add(id(bom,"itemId"));
            }
        }
        var shared=configs.path("sharedSourceSnapshots");
        require(shared.isMissingNode() || shared.isObject(),"共享快照不是按对象编号保存");
        shared.fields().forEachRemaining(entry -> {
            var machine=entry.getValue();
            long key=refId(machine,"id","sharedSourceSnapshots");
            require(entry.getKey().equals("DEVICE:"+key),"共享快照不是已支持的设备对象："+entry.getKey());
            machines.add(key);
            if (machine.hasNonNull("workshopId")) workshops.add(refId(machine,"workshopId","sharedSourceSnapshots.DEVICE:"+key));
        });
        for (String key:List.of("batchUseConfigs","scheduleUseConfigs","routeStartProductionLeaders","batchRecordAttachmentOwners"))
            require(!configs.hasNonNull(key) || configs.get(key).isArray(),"路线配置不是数组："+key);
        for (var product : configs.path("products")) items.add(id(product,"itemId"));
        production = new EdhrProduction(configs.path("productionProcessConfigs"));
        for (String key : List.of("batchUseConfigs","scheduleUseConfigs")) {
            for (var step : configs.path(key)) {
                if (key.equals("batchUseConfigs")) {
                    // The explicit flag selects a draft editor's source, not the validity of an ACTIVE version.
                    // Require both frozen lists and reconcile each entry against the current process configuration.
                    require(step.path("batchRecordReports").isArray() && step.path("formBindings").isArray(),
                            "缺少明确的逐工序批记录或表单槽位配置，工序编号："+step.path("routeProcessId").asText());
                    for (String field:List.of("batchRecordReportId","reportId")) {
                        require(!step.hasNonNull(field) || step.path(field).asText().isBlank(),
                                "工序仍含独立单报表编号，不能代替正式批记录绑定："+step.path("routeProcessId").asText());
                    }
                    forms.read(step);
                } else require(step.path("batchRecordReports").isEmpty() && step.path("formBindings").isEmpty(),
                        "排产配置包含独立表单，不能按批记录绑定推断");
                for (var field : List.of("inputMaterialIds","outputMaterialIds"))
                    items.addAll(references(step,field,key+" 工序 "+id(step,"routeProcessId")));
            }
        }
    }

    private static String bomKey(JsonNode bom) {
        return id(bom,"processId")+":"+id(bom,"productId")+":"+id(bom,"itemId");
    }

    static void collectMachines(ObjectNode inspection,Set<Long> machines) {
        int p=0;
        for (var process : inspection.path("processes")) {
            int i=0;
            for (var item : process.path("items")) {
                int e=0;
                for (var equipment:equipmentOptions(inspection,item)) {
                    machines.add(refId(equipment,"equipmentId","processes["+p+"].items["+i+"].equipmentOptions["+e+"]"));
                    e++;
                }
                i++;
            }
            p++;
        }
    }

    // Fastjson can serialize a reused array as an internal reference. Preserve the reference and
    // remap the concrete array exactly once; arbitrary paths and chains are not accepted.
    private static final java.util.regex.Pattern EQUIPMENT_REF=java.util.regex.Pattern.compile(
            "\\$\\.processes\\[([0-9]{1,8})]\\.items\\[([0-9]{1,8})]\\.equipmentOptions");
    private static JsonNode equipmentOptions(JsonNode qa,JsonNode item) {
        var options=item.path("equipmentOptions");
        if (options.isMissingNode() || options.isNull() || options.isArray()) return options;
        var path=EQUIPMENT_REF.matcher(options.path("$ref").asText(""));
        require(options.size()==1 && path.matches() && qa.path("processes").path(Integer.parseInt(path.group(1)))
                .path("items").path(Integer.parseInt(path.group(2))).path("equipmentOptions").isArray(),"检验设备快照引用无效");
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    // Projection row IDs in the frozen JSON predate publication. Use the same business keys as
    // MesProRouteTransferSnapshot; only the explicit batch binding IDs remain authoritative.
    void bindProjections(List<EdhrSourceGraph.Table> tables) {
        JsonNode configs=recipe.get("configSnapshots"),graph=configs.get("flowGraph");
        bind(configs.path("products"),tables,"mes_pro_route_product","itemId");
        bind(configs.path("productBoms"),tables,BOM,"processId","productId","itemId");
        for (String group:List.of("batchUseConfigs","scheduleUseConfigs")) {
            bind(configs.path(group),tables,EdhrForms.CONFIG,"routeProcessId","useType");
        }
        bind(graph.path("edges"),tables,"mes_pro_route_process_flow_edge","sourceRouteProcessId","targetRouteProcessId","relationType");
        bind(graph.path("boundaryEdges"),tables,"mes_pro_route_process_flow_boundary_edge","boundaryType","routeProcessId");
        bind(graph.path("layouts"),tables,"mes_pro_route_process_flow_layout","routeProcessId");
    }

    private static void bind(JsonNode nodes,List<EdhrSourceGraph.Table> tables,String name,String... fields) {
        var rows=tables.stream().filter(t -> name.equals(t.name())).findFirst().orElseThrow().rows();
        for (var node:nodes) {
            if (!name.equals(BOM) && !node.hasNonNull("id") && !node.hasNonNull("routeFlowConfigId")) continue;
            var matches=rows.stream().filter(row -> Arrays.stream(fields).allMatch(field ->
                    node.hasNonNull(field) && node.get(field).asText().equals(Objects.toString(
                            row.get(field.replaceAll("([A-Z])","_$1").toLowerCase(Locale.ROOT)),null)))).toList();
            require(matches.size()==1,"正式快照无法唯一关联当前配置："+name);
            var current=matches.get(0);
            if (name.equals(BOM)) {
                require(node.path("quantity").isNumber() && current.get("quantity") instanceof Number quantity
                        && node.get("quantity").decimalValue().compareTo(new java.math.BigDecimal(quantity.toString()))==0,
                        "产品 BOM 数量与正式配置不符："+bomKey(node));
            }
            if (!name.equals(BOM) || node.hasNonNull("id")) ((ObjectNode)node).put("id",EdhrRowCopy.number(current,"id"));
            if (node.hasNonNull("routeFlowConfigId")) ((ObjectNode)node).put("routeFlowConfigId",EdhrRowCopy.number(current,"route_flow_config_id"));
        }
    }

    Set<Long> items() { return Set.copyOf(items); }
    record Published(String json, String digest) {}
    interface Ids {
        long get(String table, long source);
        default String file(String url) { throw new ErpOperationRejectedException("未提供工序附件映射"); }
    }

    static String sop(String url,Ids ids) {
        return url==null || url.isBlank() ? url : ids.file(url);
    }

    // Match the validator's recursive definition, including identities in nested
    // bindings, loss reasons, and schedule metadata. Never remap a target ID twice.
    static void remapProcessIdentities(JsonNode node,Ids ids) {
        if (node.isArray()) {
            node.forEach(child -> remapProcessIdentities(child,ids));
        } else if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                String key=entry.getKey();
                if (MesProRouteSnapshotCanonicalizer.isRouteProcessReferenceKey(key))
                    remap(node,key,EdhrForms.STEP,ids);
                else if ("processId".equals(key)) remap(node,key,"mes_pro_process",ids);
                else remapProcessIdentities(entry.getValue(),ids);
            });
        }
    }

    Published publish(Ids ids, long version, Map<Long,Long> schedules) {
        ObjectNode root = recipe.deepCopy();
        long route = ids.get("mes_pro_route", id(root,"routeId"));
        root.put("id",route).put("routeId",route).put("routeVersionId",version);
        if (root.hasNonNull("parentId") && !root.get("parentId").asText().equals("0")) remap(root,"parentId","mes_pro_route",ids);
        ObjectNode configs = (ObjectNode)root.get("configSnapshots");
        // Schedule IDs are indexed by the source step, not by the new step.
        for (var row : configs.path("scheduleConfigs")) {
            long process = id(row,"routeProcessId");
            require(schedules.containsKey(process),"工序缺少正式版排产参数");
            ((ObjectNode)row).put("id",schedules.get(process)).put("routeVersionId",version).put("routeId",route);
        }
        remapProcessIdentities(root,ids);
        ObjectNode graph = (ObjectNode)configs.get("flowGraph");
        graph.put("routeId",route);
        if (configs.hasNonNull("sharedSourceSnapshots")) {
            var shared=configs.objectNode();
            for (var machine:configs.get("sharedSourceSnapshots")) {
                remapRef(machine,"id",MACHINE,ids);
                remapRef(machine,"machineryTypeId",MACHINE_TYPE,ids);
                remapRef(machine,"workshopId",WORKSHOP,ids);
                ((ObjectNode)machine).remove(List.of("creator","updater","createTime","updateTime","tenantId"));
                String key="DEVICE:"+id(machine,"id");
                require(!shared.has(key),"共享设备快照重复");
                shared.set(key,machine);
            }
            configs.set("sharedSourceSnapshots",shared);
        }
        for (var node : graph.path("nodes")) {
            if (node.hasNonNull("sopFileUrl"))
                ((ObjectNode)node).put("sopFileUrl",sop(node.get("sopFileUrl").textValue(),ids));
            remapRef(node,"workstationId","mes_md_workstation",ids);
            remapRef(node,"routeProcessWorkstationId","mes_md_workstation",ids);
        }
        for (var layout:graph.path("layouts")) remap(layout,"id","mes_pro_route_process_flow_layout",ids);
        for (var edge:graph.path("boundaryEdges")) remap(edge,"id","mes_pro_route_process_flow_boundary_edge",ids);
        for (var edge : graph.path("edges")) {
            remap(edge,"id","mes_pro_route_process_flow_edge",ids);
        }
        for (var owner:configs.path("batchRecordAttachmentOwners")) remapCandidates(owner,ids);
        for (var row : configs.path("routeStartProductionLeaders")) {
            remapRef(row,"productionLineId","mes_pro_route",ids);
            remapCandidates(row,ids);
        }
        for (var product : configs.path("products")) {
            remap(product,"id","mes_pro_route_product",ids);
            remap(product,"itemId","mes_md_item",ids);
            remap(product,"routeId","mes_pro_route",ids);
        }
        if (configs.path("products").isObject()) keys(configs,"products",old -> ids.get("mes_md_item",old));
        ObjectNode bomKeys=configs.objectNode();
        for (var bom:configs.path("productBoms")) {
            ((ObjectNode)bom).remove(List.of("creator","updater","createTime","updateTime","tenantId"));
            remap(bom,"id",BOM,ids);
            remap(bom,"routeId","mes_pro_route",ids);
            remap(bom,"productId","mes_md_item",ids);
            remap(bom,"itemId","mes_md_item",ids);
            String key=bomKey(bom);
            require(!bomKeys.has(key),"目标产品 BOM 组合键重复："+key);
            bomKeys.set(key,bom);
        }
        if (configs.path("productBoms").isObject()) configs.set("productBoms",bomKeys);
        for (var row : configs.path("scheduleConfigs")) {
            ((ObjectNode)row).remove("copiedFromConfigId");
            remapRef(row,"itemId","mes_md_item",ids);
            remapRef(row,"calendarRuleId","mes_pro_schedule_calendar_rule",ids);
            for (var field : List.of("creator","updater")) if(row.hasNonNull(field))
                ((ObjectNode)row).put(field,Long.toString(ids.get("system_users",refId(row,field,"scheduleConfigs"))));
        }
        if (configs.path("scheduleConfigs").isObject()) keys(configs,"scheduleConfigs",old -> ids.get("mes_pro_route_process",old));
        for (var group : List.of("batchUseConfigs","scheduleUseConfigs")) {
            for (var row : configs.path(group)) {
                forms.remapConfig(row,ids);
                for (var field : List.of("inputMaterialIds","outputMaterialIds"))
                    array(row,field,old -> ids.get("mes_md_item",old));
                keys((ObjectNode)row,"outputMaterialQuantityFactors",old -> ids.get("mes_md_item",old));
            }
        }
        production.remapResources(configs.path("productionProcessConfigs"),ids);
        String json = canonical.canonicalize(root.toString());
        var validation=canonical.validate(route,json);
        if (!validation.ready()) {
            var first=validation.blockers().get(0);
            throw new ErpOperationRejectedException("目标路线正式版本校验失败，来源路线 "+id(recipe,"routeId")
                    +"："+first.reasonCode()+" "+first.detail());
        }
        return new Published(json,canonical.sha256(json));
    }

    static void remapCandidates(JsonNode row,Ids ids) {
        array(row,"candidateSourceIds",old -> ids.get(candidateTable(row),old));
    }

    static String candidateTable(JsonNode row) {
        String type=row.path("candidateSourceType").asText();
        require(Set.of("USERS","USER","ROLE").contains(type),"无法映射候选人类型："+type);
        return "ROLE".equals(type)?"system_role":"system_users";
    }

    static String qa(ObjectNode inspection,Ids ids) {
        var result = inspection.deepCopy();
        Map<String,Long> commonVersions=new HashMap<>();
        array(result,"commonRegulationVersionIds",old -> {
            long target=ids.get(EdhrInspections.VERSION,old);
            commonVersions.put(Long.toString(old),target);
            return target;
        });
        remapBatchRanges(result,commonVersions);
        remapRef(result,"regulationId","mes_qa_inspection_regulation",ids);
        remapRef(result,"dccProjectCodeId","dcc_project_code",ids);
        for (var process:result.path("processes")) for (var item:process.path("items"))
            for (var equipment:equipmentOptions(result,item)) remapRef(equipment,"equipmentId",MACHINE,ids);
        return result.toString();
    }

    // QaBatchRanges.Step 的通用工序键内含冻结版本号，不能沿用来源租户的编号。
    private static void remapBatchRanges(ObjectNode snapshot,Map<String,Long> commonVersions) {
        if (!snapshot.hasNonNull("batchRanges")) return;
        require(snapshot.get("batchRanges").isArray(),"QA 检验范围必须是数组");
        for (var range:snapshot.get("batchRanges")) {
            require(range.isObject(),"QA 检验范围格式错误");
            for (String field:List.of("startKey","endKey")) {
                if (range.hasNonNull(field))
                    ((ObjectNode)range).put(field,qaProcessKey(range.get(field),commonVersions));
            }
            if (!range.hasNonNull("processKeys")) continue;
            require(range.get("processKeys").isArray(),"QA 自定义检验范围必须是工序键数组");
            ArrayNode keys=JSON.createArrayNode();
            for (var key:range.get("processKeys")) keys.add(qaProcessKey(key,commonVersions));
            ((ObjectNode)range).set("processKeys",keys);
        }
    }

    private static String qaProcessKey(JsonNode node,Map<String,Long> commonVersions) {
        require(node.isTextual(),"QA 检验范围工序键必须是文本");
        String key=node.textValue();
        if (key.startsWith("P:") && !key.substring(2).isBlank()) return key;
        int delimiter=key.indexOf(':',2);
        require(key.startsWith("C:") && delimiter>2 && !key.substring(delimiter+1).isBlank(),
                "QA 检验范围工序键格式错误："+key);
        Long target=commonVersions.get(key.substring(2,delimiter));
        require(target!=null,"QA 检验范围引用了未绑定的通用规程版本："+key);
        return "C:"+target+key.substring(delimiter);
    }

    private static void keys(ObjectNode parent,String field,LongUnaryOperator mapping) {
        if (!parent.hasNonNull(field)) return;
        require(parent.get(field).isObject(),"快照不是编号映射："+field);
        ObjectNode next=JSON.createObjectNode();
        parent.get(field).fields().forEachRemaining(e -> {
            String key=Long.toString(mapping.applyAsLong(decimalId(e.getKey(),field+" 的键")));
            require(!next.has(key),"目标快照编号重复："+field);
            next.set(key,e.getValue());
        });
        parent.set(field,next);
    }
    static void array(JsonNode row,String key,LongUnaryOperator mapping) {
        if (!row.hasNonNull(key)) return;
        ArrayNode mapped=JSON.createArrayNode();
        for (long old : references(row,key,"快照")) mapped.add(mapping.applyAsLong(old));
        ((ObjectNode)row).set(key,mapped);
    }
    static void remapRef(JsonNode row,String key,String table,Ids ids) {
        if (row.hasNonNull(key)) ((ObjectNode)row).put(key,ids.get(table,refId(row,key,table)));
    }
    static void remap(JsonNode row,String key,String table,Ids ids) {
        if (row.hasNonNull(key)) ((ObjectNode)row).put(key,ids.get(table,id(row,key)));
    }
    static JsonNode tree(String value) {
        require(value!=null && !value.isBlank(),"快照内容为空");
        try { return JSON.readTree(value); }
        catch (JsonProcessingException ex) { throw new ErpOperationRejectedException("正式版本不是有效的 JSON",ex); }
    }
    static ObjectNode parse(String value) {
        JsonNode node=tree(value);
        require(node.isObject(),"快照必须是 JSON 对象");
        return (ObjectNode)node;
    }
    // Formal route, process, product and BOM identities must remain JSON integers.
    static long id(JsonNode row,String key) { return positive(row.path(key),key); }
    private static long positive(JsonNode n,String path) {
        require(n.isIntegralNumber() && n.canConvertToLong() && n.longValue()>0,
                "快照编号无效："+path+"（"+n.getNodeType()+"，应为 64 位正整数）");
        return n.longValue();
    }

    // Business references can be serialized as decimal strings to avoid JS precision loss.
    // Never coerce blank, fractional, padded or overflowing values with asLong/getLong.
    private static long decimalId(String text,String path) {
        require(text.matches("[1-9][0-9]{0,18}") && (text.length()<19 || text.compareTo(Long.toString(Long.MAX_VALUE))<=0),
                "快照编号无效："+path+"（STRING，应为 64 位正整数的十进制文本）");
        return Long.parseLong(text);
    }
    private static long reference(JsonNode value,String path) {
        return value.isTextual() ? decimalId(value.textValue(),path) : positive(value,path);
    }
    static long refId(JsonNode row,String key,String context) {
        return reference(row.path(key),context+"."+key);
    }
    static List<Long> references(JsonNode row,String key,String context) {
        if (!row.hasNonNull(key)) return List.of();
        JsonNode values=row.get(key);
        String path=context+"."+key;
        require(values.isArray(),"快照不是编号数组："+path);
        List<Long> result=new ArrayList<>(values.size());
        for (int i=0;i<values.size();i++) result.add(reference(values.get(i),path+"["+i+"]"));
        return result;
    }
    static void require(boolean ok, String message) { if (!ok) throw new ErpOperationRejectedException(message); }
}
