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
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final MesProRouteSnapshotCanonicalizer canonical;
    private final ObjectNode recipe;
    private final ObjectNode inspection;
    private final Set<Long> items = new TreeSet<>();
    private final Set<Long> leaders = new TreeSet<>();

    EdhrRecipe(MesProRouteSnapshotCanonicalizer canonical, long route, String json, String digest, String qa) {
        this.canonical = canonical;
        require(canonical.validate(route,json).ready() && canonical.sha256(json).equals(digest), "来源正式路线快照无效");
        recipe = parse(json);
        inspection = parse(qa);
        JsonNode configs = recipe.path("configSnapshots");
        require(configs.path("products").isObject() && configs.path("scheduleConfigs").isObject(),"缺少正式产品或工序排产配置");
        require(configs.path("productBoms").isEmpty() && configs.path("sharedSourceSnapshots").isEmpty(),
                "当前复制范围不支持带共享表单或产品 BOM 的路线");
        require(configs.path("batchUseConfigs").isArray() && !configs.path("batchUseConfigs").isEmpty(),
                "缺少逐工序批记录配置");
        for (var product : configs.path("products")) items.add(id(product,"itemId"));
        for (var row : configs.path("routeStartProductionLeaders")) {
            require("USERS".equals(row.path("candidateSourceType").asText()),"复制路线要求按人员绑定生产组长");
            for (var person : row.path("candidateSourceIds")) leaders.add(positive(person));
        }
        require(!leaders.isEmpty(),"缺少工序开始生产组长");
        for (var node : configs.path("flowGraph").path("nodes"))
            require(node.path("sopFileUrl").asText("").isBlank(),"复制尚不支持带 SOP 文件的工序");
        for (var step : configs.path("productionProcessConfigs")) {
            for (var field : List.of("deviceSelectionGroups","parameterRules","lossReasons"))
                require(step.path(field).isEmpty(),"请选用不依赖设备组、参数规则和损耗配置的独立路线："+field);
        }
        for (String key : List.of("batchUseConfigs","scheduleUseConfigs")) {
            for (var step : configs.path(key)) {
                if (key.equals("batchUseConfigs")) {
                    require(step.path("batchRecordBindingSnapshotExplicit").asBoolean(false)
                            && step.path("batchRecordReports").isArray() && step.path("formBindings").isArray(),
                            "缺少明确的逐工序批记录或表单槽位配置");
                }
                require(step.path("batchRecordReports").isEmpty(),"不能跳过逐工序正式批记录绑定");
                require(step.path("formBindings").isEmpty(),"不能跳过表单槽位绑定");
                for (var field : List.of("inputMaterialIds","outputMaterialIds"))
                    for (var material : step.path(field)) items.add(positive(material));
            }
        }
        require(inspection.path("commonRegulationVersionIds").isEmpty(),"该 QA 依赖通用规程，不能独立复制");
        for (var process : inspection.path("processes")) for (var item : process.path("items"))
            require(item.path("equipmentOptions").isEmpty(),"该 QA 依赖检验设备，请选择独立规程");
    }

    Set<Long> items() { return Set.copyOf(items); }
    Set<Long> leaders() { return Set.copyOf(leaders); }
    record Published(String json, String digest) {}
    interface Ids { long get(String table, long source); }

    Published publish(Ids ids, long version, Map<Long,Long> schedules) {
        ObjectNode root = recipe.deepCopy();
        long route = ids.get("mes_pro_route", id(root,"routeId"));
        root.put("id",route).put("routeId",route).put("routeVersionId",version);
        ObjectNode configs = (ObjectNode)root.get("configSnapshots");
        ObjectNode graph = (ObjectNode)configs.get("flowGraph");
        graph.put("routeId",route);
        for (var node : graph.path("nodes")) {
            remap(node,"processId","mes_pro_process",ids);
            remap(node,"workstationId","mes_md_workstation",ids);
            remap(node,"routeProcessWorkstationId","mes_md_workstation",ids);
        }
        for (String group : List.of("nodes","layouts","boundaryEdges"))
            for (var node : graph.path(group)) remap(node,"routeProcessId","mes_pro_route_process",ids);
        for (var edge : graph.path("edges")) {
            remap(edge,"sourceRouteProcessId","mes_pro_route_process",ids);
            remap(edge,"targetRouteProcessId","mes_pro_route_process",ids);
        }
        for (var row : configs.path("routeStartProductionLeaders")) {
            remap(row,"productionLineId","mes_pro_route",ids);
            array(row,"candidateSourceIds",old -> ids.get("system_users",old));
        }
        for (var product : configs.path("products")) {
            remap(product,"itemId","mes_md_item",ids);
            remap(product,"routeId","mes_pro_route",ids);
        }
        keys(configs,"products",old -> ids.get("mes_md_item",old));
        for (var row : configs.path("scheduleConfigs")) {
            long process = id(row,"routeProcessId");
            require(schedules.containsKey(process),"工序缺少正式版排产参数");
            ((ObjectNode)row).put("id",schedules.get(process)).put("routeVersionId",version).put("routeId",route);
            remap(row,"routeProcessId","mes_pro_route_process",ids);
            remap(row,"calendarRuleId","mes_pro_schedule_calendar_rule",ids);
            for (var field : List.of("creator","updater")) if(row.hasNonNull(field))
                ((ObjectNode)row).put(field,Long.toString(ids.get("system_users",Long.parseLong(row.get(field).asText()))));
        }
        keys(configs,"scheduleConfigs",old -> ids.get("mes_pro_route_process",old));
        for (var group : List.of("productionProcessConfigs","batchUseConfigs","scheduleUseConfigs")) {
            for (var row : configs.path(group)) {
                remap(row,"routeProcessId","mes_pro_route_process",ids);
                remap(row,"processId","mes_pro_process",ids);
                for (var field : List.of("inputMaterialIds","outputMaterialIds"))
                    array(row,field,old -> ids.get("mes_md_item",old));
                keys((ObjectNode)row,"outputMaterialQuantityFactors",old -> ids.get("mes_md_item",old));
            }
        }
        String json = canonical.canonicalize(root.toString());
        require(canonical.validate(route,json).ready(),"目标路线正式版本校验失败");
        return new Published(json,canonical.sha256(json));
    }

    String qa(Ids ids) {
        var result = inspection.deepCopy();
        remap(result,"regulationId","mes_qa_inspection_regulation",ids);
        remap(result,"dccProjectCodeId","dcc_project_code",ids);
        return result.toString();
    }

    private static void keys(ObjectNode parent,String field,LongUnaryOperator mapping) {
        if (!parent.hasNonNull(field)) return;
        require(parent.get(field).isObject(),"快照不是编号映射："+field);
        ObjectNode next=JSON.createObjectNode();
        parent.get(field).fields().forEachRemaining(e -> {
            String key=Long.toString(mapping.applyAsLong(Long.parseLong(e.getKey())));
            require(!next.has(key),"目标快照编号重复："+field);
            next.set(key,e.getValue());
        });
        parent.set(field,next);
    }
    private static void array(JsonNode row,String key,LongUnaryOperator mapping) {
        if (!row.hasNonNull(key)) return;
        require(row.get(key).isArray(), "快照不是编号数组：" + key);
        ArrayNode mapped=JSON.createArrayNode();
        for (var old : row.get(key)) mapped.add(mapping.applyAsLong(positive(old)));
        ((ObjectNode)row).set(key,mapped);
    }
    private static void remap(JsonNode row,String key,String table,Ids ids) {
        if (row.hasNonNull(key)) ((ObjectNode)row).put(key,ids.get(table,id(row,key)));
    }
    private static ObjectNode parse(String value) {
        try { return (ObjectNode)JSON.readTree(value); }
        catch (JsonProcessingException | ClassCastException ex) { throw new ErpOperationRejectedException("正式版本不是有效的 JSON 对象",ex); }
    }
    private static long positive(JsonNode n) {
        require(n.isIntegralNumber() && n.canConvertToLong() && n.longValue()>0,"快照存在无效编号");
        return n.longValue();
    }
    private static long id(JsonNode n,String key) { return positive(n.path(key)); }
    static void require(boolean ok, String message) { if (!ok) throw new ErpOperationRejectedException(message); }
}
