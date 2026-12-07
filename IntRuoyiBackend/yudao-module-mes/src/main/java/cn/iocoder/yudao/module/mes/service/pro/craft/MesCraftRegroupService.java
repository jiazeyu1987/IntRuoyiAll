package cn.iocoder.yudao.module.mes.service.pro.craft;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo.MesCraftRegroupReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.craft.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.craft.MesProCraftMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteDeviceIdentitySnapshotService;
import com.alibaba.fastjson.*;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.*;

@Service
@Transactional(rollbackFor = Exception.class)
public class MesCraftRegroupService {
    @Resource private MesProCraftService crafts;
    @Resource private MesProCraftMapper craftMapper;
    @Resource private MesProRouteVersionMapper versions;
    @Resource private MesProRouteDeviceIdentitySnapshotService deviceSnapshots;

    static boolean isRegroup(MesProCraftChangeDO change) {
        return "MERGE".equals(change.getChangeType()) || "SPLIT".equals(change.getChangeType());
    }

    static boolean involves(MesProCraftChangeDO change, Long id) {
        return id != null && isRegroup(change) && JSON.parseObject(change.getAfterJson())
                .getJSONObject("fingerprints").containsKey(id.toString());
    }

    public Map<String,Object> preview(MesCraftRegroupReqVO request) {
        crafts.lockCatalog();
        return plan(request).proposal();
    }

    public MesProCraftChangeDO submit(MesCraftRegroupReqVO request) {
        crafts.lockCatalog();
        String requestHash = DigestUtil.sha256Hex(canonical(Arrays.asList(request.mode(), request.sourceIds(),
                request.targetIds(), request.assignments(), request.reason(), request.impactToken())));
        for (MesProCraftChangeDO previous : crafts.changes()) {
            if (!isRegroup(previous)) continue;
            JSONObject saved = JSON.parseObject(previous.getAfterJson());
            if (!request.requestId().toString().equals(saved.getString("requestId"))) continue;
            if (!Objects.equals(saved.getLong("actorId"), SecurityFrameworkUtils.getLoginUserId())
                    || !requestHash.equals(saved.getString("requestHash")))
                throw invalid("请求编号已用于其他工艺变更，请重新打开");
            if ("CANCELLED".equals(previous.getStatus())) throw invalid("此次变更已作废，请重新打开");
            return previous;
        }
        Plan plan = plan(request);
        JSONObject proposal = plan.proposal();
        if (!Objects.equals(request.impactToken(), proposal.getString("impactToken")))
            throw invalid("工艺、路线或分配方案已变化，请重新预览");
        if (!proposal.getJSONArray("blockers").isEmpty() || !proposal.getBooleanValue("complete"))
            throw invalid("请处理候选路线冲突并完成全部设备分配后重新预览");
        proposal.put("requestHash",requestHash);
        return crafts.submitGrouped(request.mode(), proposal.getJSONArray("sources").toJSONString(),
                proposal, request.reason(), plan.routes(), (version, root) -> {
                    for (JSONObject config : MesSharedRouteSnapshotChange.configurations(root))
                        rewrite(version.getId(), config, request, plan.catalog());
                });
    }

    private record Plan(JSONObject proposal, List<MesProRouteVersionDO> routes, Map<Long,MesProCraftDO> catalog) {}

    private Plan plan(MesCraftRegroupReqVO request) {
        boolean merge = "MERGE".equals(request.mode());
        Set<Long> sources = new LinkedHashSet<>(request.sourceIds()), targets = new LinkedHashSet<>(request.targetIds());
        if (sources.size() != request.sourceIds().size() || targets.size() != request.targetIds().size()
                || (merge ? sources.size() < 2 || targets.size() != 1 : sources.size() != 1 || targets.size() < 2))
            throw invalid("合并需选择至少两条来源和一条目标，拆分需选择一条来源和至少两条目标");
        if (merge && !request.assignments().isEmpty()) throw invalid("合并只能使用指定目标工艺");
        Set<Long> all = new LinkedHashSet<>(sources);
        all.addAll(targets);
        Map<Long,MesProCraftDO> catalog = new LinkedHashMap<>();
        JSONObject fingerprints = new JSONObject(true);
        for (Long id : all) {
            crafts.assertNoPending(id);
            MesProCraftDO craft = crafts.require(id);
            catalog.put(id,craft);
            fingerprints.put(id.toString(),craft.getFingerprint());
        }
        if (catalog.values().stream().map(MesProCraftDO::getProcessId).distinct().count() != 1)
            throw invalid("参与合并或拆分的工艺必须属于同一道工序");
        Set<Long> affected = affectedSources(request.mode(), sources, targets);
        List<MesProRouteVersionDO> routes = activeReferences(affected);
        Set<String> keys = new HashSet<>();
        JSONArray rows = new JSONArray();
        JSONObject routeHashes = new JSONObject(true);
        for (MesProRouteVersionDO version : routes) {
            JSONObject root = JSON.parseObject(version.getRouteSnapshotJson());
            routeHashes.put(version.getId().toString(), version.getRouteSnapshotSha256());
            Map<Long,JSONObject> nodes = new HashMap<>();
            MesSharedRouteSnapshotChange.nodes(root).forEach(n -> nodes.put(n.getLong("routeProcessId"),n));
            JSONArray versionRows = new JSONArray();
            Set<Long> deviceIds = new LinkedHashSet<>();
            for (JSONObject config : MesSharedRouteSnapshotChange.configurations(root)) {
                for (JSONObject binding : bindings(config)) {
                    Long from = binding.getLong("craftId");
                    if (!affected.contains(from)) continue;
                    if (!Objects.equals(catalog.get(from).getProcessId(),config.getLong("processId")))
                        throw invalid("来源工艺与路线节点所属工序不一致");
                    Long nodeId = config.getLong("routeProcessId");
                    JSONObject node = nodes.get(nodeId);
                    JSONArray devices = binding.getJSONArray("craftDeviceIds");
                    if (node == null || devices == null || devices.isEmpty()) throw invalid("工艺绑定缺少路线节点或执行设备");
                    for (Long device : devices.toJavaList(Long.class)) {
                        String key = key(version.getId(),nodeId,device);
                        if (!keys.add(key)) throw invalid("同一步骤的设备工艺分配重复：" + key);
                        Long to = merge ? request.targetIds().get(0) : request.assignments().get(key);
                        if (to != null && !targets.contains(to)) throw invalid("设备分配的目标工艺不在选择范围");
                        JSONObject row = new JSONObject(true);
                        row.put("key",key); row.put("route",root.getString("routeName")); row.put("version",version.getVersionNo());
                        row.put("node",Objects.toString(node.getString("processName"),"") + " #" + nodeId);
                        row.put("deviceId", device.toString()); row.put("sourceId",from); row.put("targetId",to);
                        versionRows.add(row); deviceIds.add(device);
                    }
                }
            }
            var identities = deviceSnapshots.require(version.getId(),deviceIds);
            for (JSONObject row : versionRows.toJavaList(JSONObject.class)) {
                var device = identities.get(row.getLong("deviceId"));
                row.put("device",device.deviceCode() + " / " + device.deviceName());
                rows.add(row);
            }
        }
        if (!keys.containsAll(request.assignments().keySet())) throw invalid("设备分配范围已变化，请重新加载");
        JSONObject proposal = new JSONObject(true);
        proposal.put("sourceIds",request.sourceIds()); proposal.put("targetIds",request.targetIds());
        proposal.put("fingerprints",fingerprints); proposal.put("routeHashes",routeHashes);
        proposal.put("sources",craftSnapshots(sources,catalog));
        proposal.put("targets",craftSnapshots(targets,catalog));
        proposal.put("rows",rows); proposal.put("mode",request.mode()); proposal.put("reason",request.reason());
        proposal.put("requestId",request.requestId().toString());
        proposal.put("blockers",openConflicts(affected,routes,Set.of()));
        proposal.put("complete",merge || keys.equals(request.assignments().keySet()));
        proposal.put("actorId", SecurityFrameworkUtils.getLoginUserId());
        proposal.put("impactToken", DigestUtil.sha256Hex(canonical(proposal)));
        return new Plan(proposal,routes,catalog);
    }

    private static JSONArray craftSnapshots(Set<Long> ids, Map<Long,MesProCraftDO> catalog) {
        JSONArray result = new JSONArray();
        for (Long id : ids) {
            MesProCraftDO craft = catalog.get(id);
            JSONObject snapshot = new JSONObject(true);
            snapshot.put("id",id);
            snapshot.put("name",craft.getName());
            snapshot.put("code",craft.getCode());
            snapshot.put("processId",craft.getProcessId());
            snapshot.put("parametersJson",craft.getParametersJson());
            snapshot.put("fingerprint",craft.getFingerprint());
            result.add(snapshot);
        }
        return result;
    }

    // 已采用合并目标的路线不需要另建版本。
    private static Set<Long> affectedSources(String mode, Collection<Long> sources, Collection<Long> targets) {
        Set<Long> affected = new HashSet<>(sources);
        if ("MERGE".equals(mode)) affected.removeAll(targets);
        return affected;
    }

    private static String key(Long version, Long node, Long device) { return version + "/" + node + "/" + device; }

    private boolean references(MesProRouteVersionDO version, Set<Long> sources) {
        JSONObject root = JSON.parseObject(version.getRouteSnapshotJson());
        return MesSharedRouteSnapshotChange.configurations(root).stream().flatMap(c -> bindings(c).stream())
                .anyMatch(b -> sources.contains(b.getLong("craftId")));
    }

    private List<MesProRouteVersionDO> activeReferences(Set<Long> sources) {
        return versions.selectActiveListWithExistingRoutes().stream().filter(v -> references(v,sources))
                .sorted(Comparator.comparing(MesProRouteVersionDO::getId)).toList();
    }

    private List<String> openConflicts(Set<Long> sources, List<MesProRouteVersionDO> active, Set<Long> own) {
        Set<Long> affected = new HashSet<>();
        active.forEach(v -> affected.add(v.getRouteId()));
        return crafts.openCandidates().stream().filter(v -> !own.contains(v.getId()))
                .filter(v -> affected.contains(v.getRouteId()) || references(v,sources))
                .map(v -> JSON.parseObject(v.getRouteSnapshotJson()).getString("routeName") + " " + v.getVersionNo() + " 已有未完成候选版本")
                .sorted().toList();
    }

    static void rewrite(Long versionId, JSONObject config, MesCraftRegroupReqVO request, Map<Long,MesProCraftDO> catalog) {
        if (bindings(config).stream().noneMatch(b -> request.sourceIds().contains(b.getLong("craftId")))) return;
        Map<Long,JSONObject> metadata = new LinkedHashMap<>();
        Set<Long> changedDevices = new HashSet<>();
        JSONArray newRules = new JSONArray();
        for (JSONObject binding : bindings(config)) {
            Long from = binding.getLong("craftId");
            for (Long device : binding.getJSONArray("craftDeviceIds").toJavaList(Long.class)) {
                Long to = from;
                if (request.sourceIds().contains(from)) {
                    to = "MERGE".equals(request.mode()) ? request.targetIds().get(0)
                            : request.assignments().get(key(versionId,config.getLong("routeProcessId"),device));
                }
                boolean changed = !Objects.equals(to,from);
                JSONObject item = metadata.get(to);
                if (item == null) {
                    item = new JSONObject(true);
                    item.put("craftId",to);
                    item.put("craftCode",changed ? catalog.get(to).getCode() : binding.getString("craftCode"));
                    item.put("craftFingerprint",changed ? fingerprint(config.getLong("processId"),JSON.parseArray(catalog.get(to).getParametersJson())) : binding.getString("craftFingerprint"));
                    item.put("craftDeviceIds",new JSONArray());
                    metadata.put(to,item);
                }
                item.getJSONArray("craftDeviceIds").add(device);
                if (changed) {
                    changedDevices.add(device);
                    newRules.addAll(expand(config,JSON.parseArray(catalog.get(to).getParametersJson()),List.of(device)));
                }
            }
        }
        for (JSONObject rule : config.getJSONArray("parameterRules").toJavaList(JSONObject.class))
            if (!changedDevices.contains(rule.getLong("deviceId"))) newRules.add(rule);
        var items = new ArrayList<>(metadata.values());
        config.putAll(items.remove(0));
        if (items.isEmpty()) config.remove("additionalCraftBindings");
        else config.put("additionalCraftBindings",new JSONArray(new ArrayList<>(items)));
        config.put("parameterRules",newRules);
    }

    void verify(MesProCraftChangeDO change) {
        JSONObject proposal = JSON.parseObject(change.getAfterJson());
        JSONObject hashes = proposal.getJSONObject("fingerprints");
        for (String key : hashes.keySet())
            if (!Objects.equals(crafts.require(Long.valueOf(key)).getFingerprint(),hashes.getString(key)))
                throw invalid("参与变更的工艺已修改，请重新预览");
        Set<Long> sources = affectedSources(change.getChangeType(), proposal.getJSONArray("sourceIds").toJavaList(Long.class),
                proposal.getJSONArray("targetIds").toJavaList(Long.class));
        List<MesProRouteVersionDO> active = activeReferences(sources);
        JSONObject versions = proposal.getJSONObject("routeHashes");
        if (versions.size() != active.size() || active.stream().anyMatch(v ->
                !Objects.equals(v.getRouteSnapshotSha256(),versions.getString(v.getId().toString()))))
            throw invalid("工艺关联路线已变化，请重新预览");
        Set<Long> own = new HashSet<>(JSON.parseArray(change.getCandidateIdsJson()).toJavaList(Long.class));
        if (!openConflicts(sources,active,own).isEmpty()) throw invalid("存在新的候选版本引用，请先处理");
    }

    void retireSources(MesProCraftChangeDO change) {
        JSONObject proposal = JSON.parseObject(change.getAfterJson());
        Set<Long> retired = new LinkedHashSet<>(proposal.getJSONArray("sourceIds").toJavaList(Long.class));
        retired.removeAll(proposal.getJSONArray("targetIds").toJavaList(Long.class));
        for (Long id : retired)
            if (craftMapper.deleteById(id) != 1) throw invalid("原工艺归档失败");
    }
}
