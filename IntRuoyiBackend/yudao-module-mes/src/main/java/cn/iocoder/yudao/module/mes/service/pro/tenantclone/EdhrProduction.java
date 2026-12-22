package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters;
import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;

import java.util.*;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRowCopy.number;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.in;

/** Published parameters belong to team devices, not machinery master records. */
final class EdhrProduction {
    static final String DEVICE="mes_pro_process_pool_team_device", CRAFT="mes_pro_craft",
            STEP="mes_pro_route_process", PROCESS="mes_pro_process";
    private record Loss(long step, long process, JsonNode row) {}
    private record Scheme(long process, String code, String hash) {}
    private final Map<Long,Scheme> crafts=new TreeMap<>();
    private final Set<Long> devices=new TreeSet<>();
    private final Map<String,Loss> losses=new LinkedHashMap<>();
    private final Map<Long,Long> lossIds=new TreeMap<>();
    private List<Map<String,Object>> catalog=List.of();
    private long nextNumber;

    private static List<JsonNode> craftBindings(JsonNode step) {
        List<JsonNode> bindings=new ArrayList<>();
        if (step.hasNonNull("craftId")) bindings.add(step);
        if (step.hasNonNull("additionalCraftBindings")) {
            var additional=step.get("additionalCraftBindings");
            require(additional.isArray(),"附加工艺必须是数组");
            require(additional.isEmpty() || !bindings.isEmpty(),"附加工艺缺少主工艺关联");
            additional.forEach(bindings::add);
        }
        return bindings;
    }
    List<Object> evidence() { return List.of(catalog,nextNumber); }

    EdhrProduction(JsonNode steps) {
        require(steps.isMissingNode() || steps.isArray(),"工序生产配置格式错误");
        for (var step:steps) {
            long process=id(step,"processId"), node=id(step,"routeProcessId");
            String path="productionProcessConfigs 工序 "+node;
            var groups=step.path("deviceSelectionGroups");
            require(groups.isArray(),path+" 缺少正式设备配置");
            Set<Long> available=new HashSet<>();
            for (int i=0;i<groups.size();i++) {
                String groupPath=path+".deviceSelectionGroups["+i+"]";
                require(groups.get(i).hasNonNull("deviceIds"),groupPath+" 缺少设备身份");
                for (long device:references(groups.get(i),"deviceIds",groupPath))
                    require(available.add(device),groupPath+" 设备身份重复");
            }
            devices.addAll(available);
            var rules=step.path("parameterRules");
            require(rules.isArray(),path+" 缺少正式参数配置");
            for (int i=0;i<rules.size();i++) {
                var rule=rules.get(i);
                long device=refId(rule,"deviceId",path+".parameterRules["+i+"]");
                require(id(rule,"routeProcessId")==node && id(rule,"processId")==process
                        && available.contains(device),path+" 工艺参数与工序或设备组不符");
            }
            var schemes=MesProCraftParameters.extractSchemes(JSON.parseObject(step.toString()));
            var bindings=craftBindings(step);
            Set<Long> assigned=new HashSet<>();
            require(bindings.size()==schemes.size(),"工艺绑定与正式参数方案数量不一致");
            for (int i=0;i<bindings.size();i++) {
                var binding=bindings.get(i);
                String bindingPath=i==0 ? path : path+".additionalCraftBindings["+(i-1)+"]";
                long key=refId(binding,"craftId",bindingPath);
                var members=references(binding,"craftDeviceIds",bindingPath);
                require(!members.isEmpty() && members.stream().allMatch(assigned::add),"工艺执行设备缺失或重复");
                var matches=schemes.stream().filter(s -> new HashSet<>(members).equals(new HashSet<>(s.deviceIds()))).toList();
                require(matches.size()==1,"设备未绑定对应的参数方案");
                String hash=MesProCraftParameters.fingerprint(process,matches.get(0).parameters());
                require(hash.equals(binding.path("craftFingerprint").textValue()),"正式工艺参数指纹不符");
                var scheme=new Scheme(process,binding.path("craftCode").textValue(),hash);
                crafts.putIfAbsent(key,scheme);
                require(scheme.equals(crafts.get(key)),"同一工艺存在不同参数或工序");
            }
            require(step.path("lossReasons").isArray(),"缺少工序损耗配置");
            for (int i=0;i<step.get("lossReasons").size();i++) {
                var reason=step.get("lossReasons").get(i);
                String code=reason.path("reasonCode").asText("");
                require(!code.isBlank() && !reason.path("reasonName").asText("").isBlank()
                        && reason.path("enabled").isBoolean() && (!reason.has("sort") || reason.path("sort").isIntegralNumber())
                        && losses.putIfAbsent(node+"|"+code,new Loss(node,process,reason))==null,"损耗原因不完整或重复");
                long reasonId=refId(reason,"id",path+".lossReasons["+i+"]");
                lossIds.put(reasonId,reasonId);
            }
        }
    }

    void collect(EdhrSourceGraph graph, Set<Long> steps, long version, JdbcTemplate db, long tenant) {
        var rows=graph.find(CRAFT,"id IN "+in(crafts.keySet()));
        require(rows.size()==crafts.size(),"工艺库缺失正式路线引用的工艺");
        graph.add(new EdhrSourceGraph.Table(CRAFT,rows,Map.of("process_id",PROCESS),Set.of(),Set.of("fingerprint"),
                (row,ids) -> {
                    var scheme=crafts.get(number(row,"id"));
                    var parameters=JSON.parseArray((String)row.get("parameters_json"));
                    require(scheme.process==number(row,"process_id") && Objects.equals(scheme.code,row.get("code"))
                            && MesProCraftParameters.rowFingerprint((String)row.get("name"),scheme.process,parameters).equals(row.get("fingerprint"))
                            && scheme.hash.equals(MesProCraftParameters.fingerprint(scheme.process,parameters)),"工艺库与发布快照不一致");
                    return Map.of("fingerprint",MesProCraftParameters.rowFingerprint((String)row.get("name"),ids.get(PROCESS,scheme.process),parameters));
                }));
        String rules="mes_pro_process_pool_device_parameter_rule";
        graph.add(rules,graph.find(rules,"route_process_id IN "+in(steps)),Map.of("route_process_id",STEP,
                "process_id",PROCESS,"device_id",DEVICE,"leader_user_id","system_users"));
        // The published snapshot is authoritative; projection row IDs may differ from the frozen IDs.
        var projected=graph.find("mes_pro_route_process_loss_reason","route_version_id=?",version);
        require(projected.isEmpty() || projected.size()==losses.size(),"发布损耗原因与投影条数不符");
        for (var row:projected) {
            Loss loss=losses.get(row.get("route_process_id")+"|"+row.get("reason_code"));
            require(loss!=null && loss.process==number(row,"process_id") && loss.row.path("reasonName").asText().equals(row.get("reason_name"))
                    && (!loss.row.has("sort") || loss.row.get("sort").asInt()==number(row,"sort")) && Objects.equals(loss.row.path("enabled").asBoolean(),row.get("enabled")),
                    "发布损耗原因与投影不一致");
        }
        graph.add("mes_pro_route_process_loss_reason",projected,Map.of("route_version_id","mes_pro_route_version",
                "route_process_id",STEP,"process_id",PROCESS));
        if (losses.isEmpty()) return;
        catalog=db.queryForList("SELECT id,reason_number,reason_code,reason_name FROM mes_pro_loss_reason WHERE tenant_id=? AND id IN "
                +in(lossIds.keySet())+" ORDER BY id",tenant);
        require(catalog.size()==lossIds.size(),"正式工序引用了损耗原因库之外的编号");
        var sequence=db.queryForList("SELECT next_number FROM mes_pro_loss_reason_sequence WHERE tenant_id=?",Long.class,tenant);
        require(sequence.size()==1 && catalog.stream().allMatch(row -> number(row,"reason_number")<sequence.get(0)),"损耗原因序列缺失或无效");
        nextNumber=sequence.get(0);
        for (var loss:losses.values()) require(catalog.stream().anyMatch(row -> number(row,"id")==refId(loss.row,"id","lossReasons")
                && loss.row.get("reasonCode").asText().equals(row.get("reason_code")) && loss.row.get("reasonName").asText().equals(row.get("reason_name"))),
                "损耗原因库与正式工序绑定不一致");
    }

    String identities(String raw,String hash,Ids ids) {
        require(raw!=null && DigestUtil.sha256Hex(raw).equals(hash),"设备身份快照校验失败");
        var source=parse(raw);
        var result=source.objectNode();
        require(source.size()==devices.size(),"设备身份与工序设备数量不一致");
        for (long device:devices) {
            var identity=source.path(Long.toString(device));
            require(refId(identity,"deviceId","设备身份快照["+device+"]")==device && !identity.path("deviceCode").asText("").isBlank()
                    && !identity.path("deviceName").asText("").isBlank(),"设备身份快照内容不一致");
            long target=ids.get(DEVICE,device);
            require(!result.has(Long.toString(target)),"目标设备身份重复");
            result.set(Long.toString(target),((ObjectNode)identity).put("deviceId",target));
        }
        return result.toString();
    }

    void insertLosses(JdbcTemplate db,long tenant,long actor,Map<Long,Long> assigned) {
        if (catalog.isEmpty()) return;
        if (assigned.isEmpty()) require(db.update("INSERT INTO mes_pro_loss_reason_sequence(tenant_id,next_number) VALUES (?,?)",tenant,nextNumber)==1,
                "损耗原因序列创建失败");
        for (var row:catalog) {
            long old=number(row,"id");
            if (assigned.containsKey(old)) {
                lossIds.put(old,assigned.get(old));
                continue;
            }
            long id=IdWorker.getId();
            require(db.update("INSERT INTO mes_pro_loss_reason(id,tenant_id,reason_number,reason_code,reason_name,creator) VALUES (?,?,?,?,?,?)",
                    id,tenant,row.get("reason_number"),row.get("reason_code"),row.get("reason_name"),actor)==1,"损耗原因写入失败");
            assigned.put(old,id);
            lossIds.put(old,id);
        }
    }

    // Process IDs are already mapped by EdhrRecipe before rebuilding craft fingerprints.
    void remapResources(JsonNode steps,Ids ids) {
        for (var step:steps) {
            for (var group:step.path("deviceSelectionGroups")) array(group,"deviceIds",x -> ids.get(DEVICE,x));
            for (var rule:step.path("parameterRules")) {
                remapRef(rule,"deviceId",DEVICE,ids);
            }
            var bindings=craftBindings(step);
            var schemes=MesProCraftParameters.extractSchemes(JSON.parseObject(step.toString()));
            for (var binding:bindings) {
                long target=ids.get(CRAFT,refId(binding,"craftId","productionProcessConfigs"));
                var out=(ObjectNode)binding;
                if (binding.get("craftId").isTextual()) out.put("craftId",Long.toString(target)); else out.put("craftId",target);
                array(binding,"craftDeviceIds",x -> ids.get(DEVICE,x));
                Set<Long> members=new HashSet<>(references(binding,"craftDeviceIds","productionProcessConfigs"));
                var mapped=schemes.stream().filter(s -> members.equals(new HashSet<>(s.deviceIds()))).toList();
                require(mapped.size()==1,"目标设备工艺参数不一致");
                out.put("craftFingerprint",MesProCraftParameters.fingerprint(id(step,"processId"),mapped.get(0).parameters()));
            }
            for (var reason:step.path("lossReasons")) {
                Long target=lossIds.get(refId(reason,"id","lossReasons"));
                require(target!=null,"缺少目标损耗原因映射");
                if (reason.get("id").isTextual()) ((ObjectNode)reason).put("id",target.toString());
                else ((ObjectNode)reason).put("id",target);
            }
        }
    }
}
