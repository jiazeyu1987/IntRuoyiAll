package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesPqcProductionMappingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationProductBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetVersionMemberMapper;
import cn.iocoder.yudao.module.mes.service.qa.regulation.MesQaInspectionRegulationService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Service
@RequiredArgsConstructor
public class MesPqcProductionMappingService {
    private final MesProRouteVersionMapper versions;
    private final MesProRouteVersionSnapshotResolver snapshots;
    private final MesRouteDccProjectBindingMapper projects;
    private final DccProjectAccessService access;
    private final MesQaInspectionRegulationService qa;
    private final MesQaCommonRegulationProductBindingMapper common;
    private final MesQaCommonRegulationSetVersionMemberMapper members;
    private final MesPqcProductionMappingMapper mappings;

    public record Step(String id, String name) {}
    public record Binding(String qaId, List<String> related, String source) {}
    public record Group(String versionId, String label, int revision, List<Step> inspections, List<Binding> bindings) {}
    public record Config(String routeVersionId, String routeVersion, List<Step> production, List<Group> groups) {}
    public record Edit(String routeVersionId, String versionId, int revision, List<Binding> bindings) {}

    public static List<Binding> decode(MesPqcProductionMappingDO row) {
        return JsonUtils.parseArray(row.getBindingsJson(), Binding.class);
    }

    @Transactional(readOnly = true)
    public Config load(Long routeId) {
        var project = projects.selectCurrentByRouteId(routeId);
        if (project == null) throw invalidParamException("请先绑定路线的项目代码");
        Long projectId = project.getDccProjectCodeId();
        access.assertProjectEditorOrOwner(getLoginUserId(), projectId);
        var route = versions.selectActiveByRouteId(routeId);
        if (route == null) throw invalidParamException("工艺路线尚未生效");
        var snapshot = snapshots.resolveVersion(route.getId());
        var nodes = JSON.parseObject(snapshot.routeSnapshotJson()).getJSONObject("configSnapshots")
                .getJSONObject("flowGraph").getJSONArray("nodes");
        var steps = nodes.toJavaList(JSONObject.class).stream().filter(n -> n.getLong("routeProcessId") != null)
                .sorted(Comparator.comparingInt(n -> n.getIntValue("sort")))
                .map(n -> new Step(n.getString("routeProcessId"), n.getString("processName"))).toList();
        if (steps.isEmpty()) throw invalidParamException("生效路线缺少生产工序");
        List<Group> groups = new ArrayList<>();
        groups.add(group(route.getId(), qa.getPublishedVersion(projectId, null)));
        var packaging = common.selectEnabledByProjectId(projectId);
        if (packaging != null) {
            if (packaging.getCommonRegulationSetVersionId() == null) {
                groups.add(group(route.getId(), qa.getLockedCommonVersionForOrder(
                        packaging.getRegulationId(), packaging.getRegulationVersionId())));
            } else {
                var bound = members.selectListBySetVersionId(packaging.getCommonRegulationSetVersionId());
                if (bound.isEmpty()) throw invalidParamException("已绑定的通用检验规程套缺少成员");
                for (var member : bound) groups.add(group(route.getId(), qa.getLockedCommonVersionForOrder(
                        member.getRegulationId(), member.getRegulationVersionId())));
            }
        }
        return new Config(route.getId().toString(), route.getVersionNo(), steps, groups);
    }

    private Group group(Long route, MesQaInspectionRegulationPublishedVersionRespVO spec) {
        var version = spec.getPublishedVersionId();
        var row = mappings.latest(route, version);
        var inspections = spec.getProcesses().stream()
                .map(i -> new Step(i.getQaProcessId().toString(), i.getProcessName())).toList();
        return new Group(version.toString(), spec.getRegulationCode() + " · " + spec.getVersionNo(),
                row == null ? 0 : row.getRevision(), inspections, row == null ? List.of() : decode(row));
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(Long routeId, Edit edit) {
        if (projects.selectCurrentByRouteIdForUpdate(routeId) == null) throw invalidParamException("路线绑定已失效");
        var config = load(routeId);
        var group = config.groups().stream().filter(g -> g.versionId().equals(edit.versionId())).findFirst()
                .orElseThrow(() -> invalidParamException("检验规程已变更，请刷新"));
        validate(config, group, edit);
        insert(Long.valueOf(config.routeVersionId()), Long.valueOf(group.versionId()), group.revision() + 1, edit.bindings());
    }

    // 与保存关联共用项目绑定锁。在发布事务中只转写旧正式工序，不按名称、排序或临时节点猜测。
    public void inheritOnPublish(MesProRouteVersionDO candidate, Map<Long, MesProRouteProcessDO> projected) {
        if (projects.selectCurrentByRouteIdForUpdate(candidate.getRouteId()) == null) return;
        Set<Long> copied = new HashSet<>();
        for (var row : mappings.revisionsForPublish(candidate.getSourceRouteVersionId())) {
            if (!copied.add(row.getRegulationVersionId())) continue;
            var bindings = decode(row).stream().map(binding -> {
                var related = binding.related().stream().map(id -> projectedId(projected, id)).toList();
                var source = projectedId(projected, binding.source());
                if (!related.contains(source)) throw invalidParamException("检验产量来源不在关联工序中，请检查原版本检验关联");
                return new Binding(binding.qaId(), related, source);
            }).toList();
            insert(candidate.getId(), row.getRegulationVersionId(), 1, bindings);
        }
    }

    private String projectedId(Map<Long, MesProRouteProcessDO> projected, String id) {
        var process = projected.get(Long.valueOf(id));
        if (process == null || process.getId() == null) {
            throw invalidParamException("新版缺少检验关联的生产工序 " + id + "，请先调整原版本检验关联再发布");
        }
        return process.getId().toString();
    }

    private void insert(Long routeVersion, Long regulationVersion, int revision, List<Binding> bindings) {
        var row = new MesPqcProductionMappingDO();
        row.setRegulationVersionId(regulationVersion);
        row.setRouteVersionId(routeVersion);
        row.setRevision(revision);
        row.setBindingsJson(JsonUtils.toJsonString(bindings));
        if (mappings.insert(row) != 1) throw new IllegalStateException("工序关联保存失败");
    }

    static void validate(Config config, Group group, Edit edit) {
        if (!config.routeVersionId().equals(edit.routeVersionId()) || group.revision() != edit.revision())
            throw invalidParamException("路线版本或工序关联已变更，请刷新后重试");
        var valid = config.production().stream().map(Step::id).collect(Collectors.toSet());
        var missing = group.inspections().stream().map(Step::id).collect(Collectors.toSet());
        if (edit.bindings() == null || edit.bindings().isEmpty()) throw invalidParamException("请配置检验工序");
        for (var row : edit.bindings()) {
            if (row == null || !missing.remove(row.qaId()) || row.related() == null || row.source() == null
                    || !row.related().contains(row.source()) || !valid.containsAll(row.related())
                    || new HashSet<>(row.related()).size() != row.related().size())
                throw invalidParamException("请为每道检验工序从关联的生产工序中选择一道产量来源");
        }
        if (!missing.isEmpty()) throw invalidParamException("请完整配置当前规程的检验工序");
    }
}
