package cn.iocoder.yudao.module.mes.service.pro.craft;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo.MesCraftRegroupReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.craft.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.craft.MesProCraftMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessService;
import com.alibaba.fastjson.*;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.*;

@Service
@Transactional(rollbackFor = Exception.class)
public class MesProcessRegroupService {
    @Resource private MesProCraftService crafts;
    @Resource private MesProSharedChangeService shared;
    @Resource private MesProRouteVersionMapper versions;
    @Resource private MesProProcessMapper processes;
    @Resource private MesProCraftMapper craftMapper;
    @Resource private MesDvMachineryProcessMapper capacities;
    @Resource private MesProRouteProcessService routeProcesses;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper routeSteps;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper routeMapper;

    static boolean handles(MesProCraftChangeDO change) {
        return "PROCESS_MERGE".equals(change.getChangeType()) || "PROCESS_SPLIT".equals(change.getChangeType());
    }

    static boolean involves(MesProCraftChangeDO change, String type, Long id) {
        if (id == null || !handles(change)) return false;
        JSONObject p = JSON.parseObject(change.getAfterJson());
        return switch (type) {
            case "PROCESS" -> p.getJSONObject("processes").containsKey(id.toString());
            case "CRAFT" -> p.getJSONObject("craftHashes").containsKey(id.toString());
            default -> false;
        };
    }

    private Set<Long> retiredProcesses() {
        Set<Long> retired = new HashSet<>(), seen = new HashSet<>();
        // changes() 按最新变更在前返回，只认每道工序最后一次已生效的归属。
        for (MesProCraftChangeDO change : crafts.changes()) {
            if (!handles(change) || !"APPLIED".equals(change.getStatus())) continue;
            JSONObject input = JSON.parseObject(change.getAfterJson()).getJSONObject("input");
            seen.addAll(input.getJSONArray("targetIds").toJavaList(Long.class));
            for (Long id : input.getJSONArray("sourceIds").toJavaList(Long.class))
                if (seen.add(id)) retired.add(id);
        }
        return retired;
    }

    public List<MesProProcessDO> options() {
        Set<Long> retired = retiredProcesses();
        return processes.selectList().stream()
                .filter(p -> Objects.equals(0,p.getStatus()) || retired.contains(p.getId()))
                .sorted(Comparator.comparing(MesProProcessDO::getCode)).toList();
    }

    public JSONObject preview(MesCraftRegroupReqVO request) {
        crafts.lockCatalog();
        return plan(request, null).proposal();
    }

    public MesProCraftChangeDO submit(MesCraftRegroupReqVO request) {
        crafts.lockCatalog();
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        for (MesProCraftChangeDO previous : crafts.changes()) {
            if (!handles(previous)) continue;
            JSONObject p = JSON.parseObject(previous.getAfterJson());
            if (!request.requestId().toString().equals(p.getString("requestId"))) continue;
            if (!Objects.equals(actor,p.getLong("actorId")) || !Objects.equals(request.impactToken(),p.getString("impactToken"))
                    || !canonical(input(request)).equals(canonical(p.getJSONObject("input"))))
                throw invalid("请求编号已用于其他工序变更");
            if ("CANCELLED".equals(previous.getStatus())) throw invalid("该变更已取消，请重新打开");
            return previous;
        }
        Plan plan = plan(request, null);
        JSONObject p = plan.proposal();
        if (!Objects.equals(request.impactToken(), p.getString("impactToken")))
            throw invalid("数据或分配已变化，请重新预览");
        if (!p.getBooleanValue("complete") || !p.getJSONArray("blockers").isEmpty())
            throw invalid("请完成分配并处理预览中的冲突");
        p.put("actorId",actor);
        return crafts.submitGrouped("PROCESS_" + request.mode(), p.getJSONObject("processes").toJSONString(), p,
                request.reason(), plan.changedRoutes(), (version,root) -> rewrite(root,version.getId(),p));
    }

    private record Plan(JSONObject proposal, List<MesProRouteVersionDO> changedRoutes) {}

    private static JSONObject input(MesCraftRegroupReqVO r) {
        JSONObject data = new JSONObject(true);
        data.put("mode", r.mode());
        data.put("sourceIds", r.sourceIds());
        data.put("targetIds", r.targetIds());
        data.put("assignments", r.assignments());
        data.put("reason", r.reason());
        return data;
    }

    private Plan plan(MesCraftRegroupReqVO r, MesProCraftChangeDO own) {
        boolean merge = "MERGE".equals(r.mode());
        Set<Long> sources = new LinkedHashSet<>(r.sourceIds()), targets = new LinkedHashSet<>(r.targetIds());
        if (sources.size() != r.sourceIds().size() || targets.size() != r.targetIds().size()
                || (merge ? sources.size() < 2 || targets.size() != 1 : sources.size() != 1 || targets.size() < 2))
            throw invalid("合并需至少两个来源、一个目标；拆分需一个来源、至少两个目标");
        if (merge && !r.assignments().isEmpty()) throw invalid("合并只能使用指定目标");
        Set<Long> all = new LinkedHashSet<>(sources);
        all.addAll(targets);
        Set<Long> affected = new LinkedHashSet<>(sources);
        if (merge) affected.removeAll(targets);
        JSONObject catalog = new JSONObject(true), craftHashes = new JSONObject(true), owners = new JSONObject(true);
        JSONObject bindingHashes = new JSONObject(true);
        JSONArray rows = new JSONArray();
        Set<String> keys = new HashSet<>(), blockers = new TreeSet<>();
        for (Long id : all) {
            if (own == null) shared.assertNoPending("PROCESS", id, null);
            JSONObject p = shared.readSource("PROCESS",id);
            if (!Objects.equals(0,p.getInteger("status")) && (sources.contains(id) || !retiredProcesses().contains(id)))
                throw invalid("来源须为启用工序，停用目标仅可选择之前合并或拆分停用的工序");
            catalog.put(id.toString(),p);
        }
        for (Long id : affected) {
            for (MesProCraftDO craft : crafts.list(id)) {
                if (own == null) crafts.assertNoPending(craft.getId());
                String key = craft.getId().toString();
                craftHashes.put(key, craft.getFingerprint());
                Long dest = addRow(r,keys,rows,"craft:"+key,"工艺",craft.getCode()+" / "+craft.getName(),id,catalog);
                rows.getJSONObject(rows.size()-1).put("parameters",JSON.parseArray(craft.getParametersJson()));
                if (dest != null) {
                    owners.put(key,dest);
                    bindingHashes.put(key,fingerprint(dest,JSON.parseArray(craft.getParametersJson())));
                }
            }
        }
        JSONObject capacityHashes = new JSONObject(true);
        Map<Long,Long> identities = routeProcesses.getProcessIdentityMap(all);
        Map<String, Set<Long>> machineOrigins = new HashMap<>();
        var capacityRows = own == null ? capacities.selectListByProcessIds(identities.keySet())
                : capacities.lockByProcessIds(identities.keySet());
        for (MesDvMachineryProcessDO cap : capacityRows) {
            Long from = identities.get(cap.getProcessId()), dest = from;
            capacityHashes.put(cap.getId().toString(), DigestUtil.sha256Hex(JSON.toJSONString(cap)));
            if (affected.contains(from)) dest = addRow(r,keys,rows,"capacity:"+cap.getId(),"设备产能",
                    cap.getMachineryCode()+" / "+cap.getDeviceName()+"（记录 #"+cap.getId()
                            +"，数量 "+Objects.toString(cap.getDeviceQuantity(),"未填")+"，单台小时产能 "
                            +Objects.toString(cap.getStandardHourlyCapacity(),"未填")+"）",from,catalog);
            if (dest != null) {
                Set<Long> origins = machineOrigins.computeIfAbsent(cap.getMachineryId()+"/"+dest, k -> new HashSet<>());
                origins.add(from);
                if (origins.size()>1) blockers.add("设备 "+cap.getMachineryCode()+" 在同一目标存在多份产能，请先核对设备产能");
            }
        }
        JSONObject routeHashes = new JSONObject(true);
        List<MesProRouteVersionDO> changed = new ArrayList<>();
        Set<Long> affectedRoutes = new HashSet<>();
        Set<String> versionedSteps = new HashSet<>();
        for (MesProRouteVersionDO version : versions.selectActiveListWithExistingRoutes().stream()
                .sorted(Comparator.comparing(MesProRouteVersionDO::getId)).toList()) {
            JSONObject root = JSON.parseObject(version.getRouteSnapshotJson());
            List<JSONObject> nodes = MesSharedRouteSnapshotChange.nodes(root);
            if (nodes.stream().noneMatch(n -> affected.contains(n.getLong("processId")))) continue;
            affectedRoutes.add(version.getRouteId());
            routeHashes.put(version.getId().toString(),version.getRouteSnapshotSha256());
            String label = root.getString("routeName")+" "+version.getVersionNo();
            Map<Long,Long> destinations = new HashMap<>();
            Set<Long> seen = new HashSet<>(), original = new HashSet<>();
            boolean modified = false;
            for (JSONObject node : nodes) {
                Long from = node.getLong("processId"), dest = from, nodeId = node.getLong("routeProcessId");
                if (affected.contains(from)) {
                    versionedSteps.add(version.getRouteId()+"/"+from);
                    if (nodeId == null || !original.add(from)) throw invalid(label+" 缺少唯一的工序步骤");
                    dest = addRow(r,keys,rows,nodeKey(version.getId(),nodeId),"路线步骤",label+" / "+node.getString("processName")+" #"+nodeId,from,catalog);
                    destinations.put(nodeId,dest);
                    modified |= dest != null && !dest.equals(from);
                }
                if (dest != null && !seen.add(dest)) blockers.add(label+" 分配后会重复使用同一工序，请先调整路线步骤");
            }
            for (JSONObject config : MesSharedRouteSnapshotChange.configurations(root)) {
                Long dest = destinations.get(config.getLong("routeProcessId"));
                if (dest == null) continue;
                for (JSONObject b : bindings(config)) {
                    String craftId = b.getString("craftId");
                    if (!craftHashes.containsKey(craftId)) throw invalid(label+" 绑定的工艺不属于原工序");
                    Long owner = owners.getLong(craftId);
                    if (owner != null && !dest.equals(owner))
                        blockers.add(label+" 与工艺 "+b.getString("craftCode")+" 必须分到同一工序；跨工序共用时请先拆分工艺");
                }
            }
            if (modified) changed.add(version);
        }
        for (var step : routeSteps.selectListByProcessIds(identities.keySet())) {
            Long from = identities.get(step.getProcessId());
            if (affected.contains(from) && !versionedSteps.contains(step.getRouteId()+"/"+from)) {
                var route = routeMapper.selectById(step.getRouteId());
                if (route != null) blockers.add(route.getName()+" 的工序缺少对应的正式路线步骤，请先核对路线版本");
            }
        }
        Set<Long> ownIds = own == null ? Set.of() : new HashSet<>(JSON.parseArray(own.getCandidateIdsJson()).toJavaList(Long.class));
        for (MesProRouteVersionDO v : crafts.openCandidates()) {
            if (ownIds.contains(v.getId())) continue;
            JSONObject root = JSON.parseObject(v.getRouteSnapshotJson());
            if (affectedRoutes.contains(v.getRouteId()) || MesSharedRouteSnapshotChange.nodes(root).stream()
                    .anyMatch(n -> affected.contains(n.getLong("processId"))))
                blockers.add(root.getString("routeName")+" "+v.getVersionNo()+" 已有未完成的候选版本");
        }
        if (!keys.containsAll(r.assignments().keySet())) throw invalid("分配范围已变化，请重新打开");
        JSONObject p = new JSONObject(true);
        p.put("input",input(r)); p.put("requestId",r.requestId().toString());
        p.put("bindingHashes",bindingHashes);
        p.put("processes",catalog); p.put("craftHashes",craftHashes); p.put("craftOwners",owners);
        p.put("capacityHashes",capacityHashes); p.put("routeHashes",routeHashes); p.put("rows",rows);
        p.put("blockers",new JSONArray(new ArrayList<>(blockers)));
        p.put("complete",merge || keys.equals(r.assignments().keySet()));
        p.put("impactToken",DigestUtil.sha256Hex(canonical(p)));
        return new Plan(p,changed);
    }

    private static String nodeKey(Long version, Long node) { return "route:"+version+":"+node; }

    private static Long addRow(MesCraftRegroupReqVO r, Set<String> keys, JSONArray rows, String key, String kind,
                               String label, Long from, JSONObject catalog) {
        if (!keys.add(key)) throw invalid("关联记录重复：" + label);
        Long dest = "MERGE".equals(r.mode()) ? r.targetIds().get(0) : r.assignments().get(key);
        if (dest != null && !r.targetIds().contains(dest)) throw invalid("分配超出所选目标工序");
        JSONObject row = new JSONObject(true);
        row.put("key",key); row.put("kind",kind); row.put("label",label); row.put("sourceId",from); row.put("targetId",dest);
        row.put("source",catalog.getJSONObject(from.toString()).getString("name"));
        if (dest != null) row.put("target",catalog.getJSONObject(dest.toString()).getString("name"));
        rows.add(row);
        return dest;
    }

    static void rewrite(JSONObject root, Long version, JSONObject p) {
        String prefix = "route:"+version+":";
        for (JSONObject row : p.getJSONArray("rows").toJavaList(JSONObject.class)) {
            if (!row.getString("key").startsWith(prefix)) continue;
            Long from = row.getLong("sourceId"), dest = row.getLong("targetId");
            if (Objects.equals(from,dest)) continue;
            for (JSONObject config : MesSharedRouteSnapshotChange.configurations(root)) {
                if (!from.equals(config.getLong("processId"))) continue;
                for (JSONObject binding : bindings(config)) {
                    String hash = p.getJSONObject("bindingHashes").getString(binding.getString("craftId"));
                    if (hash == null) throw invalid("缺少目标工序的工艺分配");
                    binding.put("craftFingerprint",hash);
                }
            }
            MesSharedRouteSnapshotChange.regroupProcess(root,from,p.getJSONObject("processes").getJSONObject(dest.toString()));
        }
    }

    void verifyAndApply(MesProCraftChangeDO change) {
        JSONObject p = JSON.parseObject(change.getAfterJson()), input = p.getJSONObject("input");
        Map<String,Long> assignments = new LinkedHashMap<>();
        JSONObject selected = input.getJSONObject("assignments");
        selected.keySet().forEach(k -> assignments.put(k,selected.getLong(k)));
        MesCraftRegroupReqVO r = new MesCraftRegroupReqVO(input.getString("mode"),input.getJSONArray("sourceIds").toJavaList(Long.class),
                input.getJSONArray("targetIds").toJavaList(Long.class),assignments,input.getString("reason"),UUID.fromString(p.getString("requestId")),p.getString("impactToken"));
        if (!r.impactToken().equals(plan(r,change).proposal().getString("impactToken")))
            throw invalid("工序、工艺、设备产能或路线已变化，请重新预览");
        for (JSONObject row : p.getJSONArray("rows").toJavaList(JSONObject.class)) {
            Long to = row.getLong("targetId");
            if (to.equals(row.getLong("sourceId"))) continue;
            String key = row.getString("key");
            if (key.startsWith("craft:")) {
                MesProCraftDO craft = crafts.require(Long.valueOf(key.substring(6)));
                craft.setProcessId(to);
                craft.setFingerprint(rowFingerprint(craft.getName(),to,JSON.parseArray(craft.getParametersJson())));
                if (craftMapper.updateById(craft) != 1) throw invalid("工艺归属更新失败");
            } else if (key.startsWith("capacity:")) {
                JSONObject target = p.getJSONObject("processes").getJSONObject(to.toString());
                var cap = MesDvMachineryProcessDO.builder().id(Long.valueOf(key.substring(9))).processId(to)
                        .processCode(target.getString("code")).processName(target.getString("name")).build();
                if (capacities.updateById(cap) != 1) throw invalid("设备产能分配失败");
            }
        }
        for (Long id : r.targetIds()) {
            if (p.getJSONObject("processes").getJSONObject(id.toString()).getIntValue("status") == 1
                    && processes.updateById(MesProProcessDO.builder().id(id).status(0).build()) != 1)
                throw invalid("重新启用目标工序失败");
        }
        for (Long id : r.sourceIds()) {
            if (!r.targetIds().contains(id) && processes.updateById(MesProProcessDO.builder().id(id).status(1).build()) != 1)
                throw invalid("来源工序停用失败");
        }
    }
}
