package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** 只读投影。按正式版本自身的节点取文件，当前工序已删除或解绑时历史仍可独立查询。 */
@Service
@RequiredArgsConstructor
public class MesRouteSopLibraryService {
    private final DccProjectCodeService projects;
    private final MesRouteDccProjectBindingMapper bindings;
    private final MesProRouteVersionMapper versions;
    private final MesProRouteVersionSnapshotResolver resolver;
    private final MesRouteProcessSopPreviewService preview;
    private final SecurityFrameworkService security;

    public record Row(Long versionId, String versionNo, String routeName, Long routeProcessId,
                      String processName, Integer sort, String fileName) {}

    public List<Row> list(Long projectId, Long routeId, boolean history) {
        List<Long> routes = scope(projectId, routeId);
        List<Row> rows = new ArrayList<>();
        for (var version : versions.selectSopVersions(routes, history)) {
            var published = resolver.resolveSopCatalogSnapshot(version);
            if (published.isEmpty()) continue;
            JSONObject snapshot = published.get();
            var configs = snapshot.getJSONObject("configSnapshots");
            var nodes = configs.getJSONObject("flowGraph").getJSONArray("nodes");
            var production = configs.getJSONArray("productionProcessConfigs");
            Map<Long, JSONObject> configsByNode = new HashMap<>();
            if (production != null) {
                for (int j = 0; j < production.size(); j++) {
                    var config = production.getJSONObject(j);
                    if (config == null || config.getLong("routeProcessId") == null
                            || configsByNode.putIfAbsent(config.getLong("routeProcessId"), config) != null) {
                        throw invalidParamException("工艺版本的工序配置缺少编号或重复：" + version.getVersionNo());
                    }
                }
            }
            for (int i = 0; i < nodes.size(); i++) {
                var node = nodes.getJSONObject(i);
                String url = node.getString("sopFileUrl");
                if (url == null) continue;
                Long nodeId = node.getLong("routeProcessId");
                String name = node.getString("processName");
                if (production != null) {
                    var config = configsByNode.get(nodeId);
                    if (config == null || !Objects.equals(node.getLong("processId"), config.getLong("processId"))) {
                        throw invalidParamException("工艺版本的工序配置不一致：" + version.getVersionNo());
                    }
                    name = config.getString("processName");
                }
                if (StrUtil.isBlank(name)) throw invalidParamException("工艺版本缺少工序名称：" + version.getVersionNo());
                String path = URI.create(url).getPath();
                if (StrUtil.isBlank(path) || path.endsWith("/")) throw invalidParamException("工艺版本 SOP 文件地址无效");
                rows.add(new Row(version.getId(), version.getVersionNo(), snapshot.getString("routeName"),
                        nodeId, name, node.getInteger("sort"), path.substring(path.lastIndexOf('/') + 1)));
            }
        }
        return rows;
    }

    public FileDO file(Long projectId, Long routeId, Long versionId, Long nodeId,
                       boolean download, HttpServletRequest request) {
        var routes = scope(projectId, routeId);
        if (download && projectId != null && !security.hasPermission("dcc:controlled-file:download-read-only")
                && !security.hasPermission("dcc:controlled-file:edit")) {
            throw new AccessDeniedException("无项目文件下载权限");
        }
        var version = versions.selectById(versionId);
        if (version == null || !routes.contains(version.getRouteId())) {
            throw new AccessDeniedException("工艺版本不属于当前查询范围");
        }
        var node = resolver.resolveNode(resolver.resolvePublished(version, versionId), nodeId);
        String url = JSON.parseObject(node.configSnapshotJson()).getString("sopFileUrl");
        if (StrUtil.isBlank(url)) throw invalidParamException("该版本工序未绑定 SOP");
        return preview.authorize(preview.resolveSystemFile(url), request);
    }

    private List<Long> scope(Long projectId, Long routeId) {
        if ((projectId == null) == (routeId == null)) throw invalidParamException("请指定一个项目或工艺流程");
        if (projectId != null) {
            require("dcc:project-code:query");
            require("dcc:controlled-file:query");
            projects.getReadableProjectCode(getLoginUserId(), projectId);
            return bindings.selectCurrentListByDccProjectCodeId(projectId).stream()
                    .map(MesRouteDccProjectBindingDO::getRouteId).distinct().toList();
        }
        require("mes:pro-route:query");
        require("mes:pro-route:version-query");
        return List.of(routeId);
    }

    private void require(String permission) {
        if (!security.hasPermission(permission)) throw new AccessDeniedException("无权查看该范围的工序 SOP");
    }
}
