package cn.iocoder.yudao.module.mes.service.pro.scheduleorder;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.*;
import com.alibaba.fastjson.JSON;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 同一正式版本内读取工序、连线和排产系数。发布会重新生成工序行 ID，不能混用当前投影。 */
public record MesPinnedScheduleRoute(List<MesProRouteProcessDO> processes,
                                     List<MesProRouteProcessFlowEdgeDO> edges,
                                     Map<Long, MesProRouteFlowProcessConfigDO> uses) {
    public static MesPinnedScheduleRoute read(MesProRouteVersionDO version) {
        var root = JSON.parseObject(version.getRouteSnapshotJson());
        var configs = root == null ? null : root.getJSONObject("configSnapshots");
        var graph = configs == null ? null : configs.getJSONObject("flowGraph");
        if (graph == null || graph.getJSONArray("nodes") == null || graph.getJSONArray("nodes").isEmpty()
                || graph.getJSONArray("edges") == null || configs.getJSONArray("scheduleUseConfigs") == null) {
            throw invalidParamException("原工艺版本 {} 缺少排产快照", version.getId());
        }
        var nodes = graph.getJSONArray("nodes");
        var processes = new ArrayList<MesProRouteProcessDO>();
        var ids = new HashSet<Long>();
        for (int i = 0; i < nodes.size(); i++) {
            var node = nodes.getJSONObject(i);
            var id = node.getLong("routeProcessId");
            if (id == null || !ids.add(id) || node.getLong("processId") == null || node.getInteger("sort") == null) {
                throw invalidParamException("原工艺版本 {} 的工序不完整或重复", version.getId());
            }
            processes.add(MesProRouteProcessDO.builder().routeId(version.getRouteId()).id(id)
                    .processId(node.getLong("processId")).sort(node.getInteger("sort"))
                    .workstationId(node.getLong("routeProcessWorkstationId")).build());
        }
        var uses = new LinkedHashMap<Long, MesProRouteFlowProcessConfigDO>();
        for (var use : configs.getJSONArray("scheduleUseConfigs").toJavaList(MesProRouteFlowProcessConfigDO.class)) {
            if (!version.getRouteId().equals(use.getRouteId()) || !"SCHEDULE".equals(use.getUseType())
                    || !ids.contains(use.getRouteProcessId()) || uses.put(use.getRouteProcessId(), use) != null) {
                throw invalidParamException("原工艺版本 {} 的排产工序归属异常", version.getId());
            }
        }
        return new MesPinnedScheduleRoute(processes, graph.getJSONArray("edges").toJavaList(MesProRouteProcessFlowEdgeDO.class), uses);
    }
}
