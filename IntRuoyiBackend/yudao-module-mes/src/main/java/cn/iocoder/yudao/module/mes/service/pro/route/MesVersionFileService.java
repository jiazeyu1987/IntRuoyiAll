package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.FileUploadSecurityPolicy;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** 业务版本是唯一文件索引。文控按项目读取正式快照，无需再上传或异步复制。 */
@Service
@RequiredArgsConstructor
public class MesVersionFileService {
    private final FileService files;
    private final FileUploadSecurityPolicy policy;
    private final SecurityFrameworkService security;
    private final MesRouteSopLibraryService library;
    private final MesProRouteVersionMapper routes;
    private final MesProRouteVersionSnapshotResolver resolver;
    private final MesQaInspectionRegulationMapper regulations;
    private final MesQaInspectionRegulationVersionMapper versions;

    public record Row(String kind, String versionId, String versionNo, MesVersionFile file) {}

    private static String directory(String kind) {
        if (!List.of("record", "inspection", "common").contains(kind)) {
            throw invalidParamException("文件类型无效");
        }
        return "mes/edhr-document/" + TenantContextHolder.getRequiredTenantId() + "/" + kind + "/";
    }

    public MesVersionFile upload(String kind, MultipartFile upload) throws IOException {
        requireEdit(kind);
        String name = upload.getOriginalFilename();
        if (upload.isEmpty() || name == null || name.isBlank() || name.contains("\\") || name.contains("/")
                || name.equals(".") || name.equals("..")) throw invalidParamException("文件名无效或文件为空");
        byte[] bytes = upload.getBytes();
        policy.validate(name, bytes);
        Long id = files.createFileAndReturnId(bytes, name, directory(kind) + UUID.randomUUID(), upload.getContentType());
        return new MesVersionFile(id.toString(), files.getFile(id).getName());
    }

    public MesVersionFile bind(String kind, MesVersionFile submitted, MesVersionFile previous) {
        String id = submitted.getFileId();
        if (id == null) throw invalidParamException("文件编号缺失");
        if (id.isEmpty()) return new MesVersionFile("", null);
        if (previous != null && id.equals(previous.getFileId())) return previous;
        FileDO file = ownUpload(kind, id);
        return new MesVersionFile(id, file.getName());
    }

    private void requireEdit(String kind) {
        String permission = "record".equals(kind) ? "mes:pro-route:update" : "mes:qc-template:update";
        if (!security.hasPermission(permission)) throw new AccessDeniedException("无文件维护权限");
    }

    private FileDO ownUpload(String kind, String id) {
        requireEdit(kind);
        FileDO file = original(kind, id);
        if (!Objects.equals(file.getCreator(), String.valueOf(getLoginUserId()))) {
            throw new AccessDeniedException("只能绑定本人上传的文件");
        }
        return file;
    }

    private FileDO original(String kind, String id) {
        if (id == null || !id.matches("[1-9][0-9]{0,18}")) throw invalidParamException("无效的文件编号");
        long fileId;
        try {
            fileId = Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw invalidParamException("文件编号超出范围");
        }
        FileDO file = files.getFile(fileId);
        if (!file.getPath().startsWith(directory(kind))) throw new AccessDeniedException("文件不属于当前租户和业务");
        return file;
    }

    static MesVersionFile recordOf(MesProRouteVersionDO version) {
        JSONObject snapshot = JSON.parseObject(version.getRouteSnapshotJson());
        JSONObject config = snapshot == null ? null : snapshot.getJSONObject("configSnapshots");
        return config == null ? null : config.getObject("productionRecord", MesVersionFile.class);
    }

    static MesVersionFile inspectionOf(MesQaInspectionRegulationVersionDO version) {
        JSONObject snapshot = JSON.parseObject(version.getSnapshotJson());
        if (snapshot == null) throw invalidParamException("规程版本快照缺失");
        return snapshot.getObject("regulationFile", MesVersionFile.class);
    }

    private static boolean isFormalInspection(MesQaInspectionRegulationVersionDO version) {
        return version != null && ("PUBLISHED".equals(version.getLifecycleStatus())
                || "RETIRED".equals(version.getLifecycleStatus()));
    }

    public Map<Long, String> inspectionFileIds(Collection<Long> versionIds) {
        Map<Long, String> ids = new HashMap<>();
        if (versionIds.isEmpty()) return ids;
        for (var version : versions.selectBatchIds(versionIds)) {
            if (!isFormalInspection(version)) continue;
            var file = inspectionOf(version);
            if (file != null && file.getFileId() != null && !file.getFileId().isBlank()) {
                ids.put(version.getId(), file.getFileId());
            }
        }
        return ids;
    }

    /** 仅供已校验放行申请或组长可见工序、订单和提交任务归属的预览调用。 */
    public FileDO readSubmittedInspection(Long regulationId, Long versionId) {
        var version = versions.selectById(versionId);
        if (!isFormalInspection(version) || !Objects.equals(version.getRegulationId(), regulationId)) throw denied();
        var regulation = regulations.selectById(regulationId);
        if (regulation == null) throw denied();
        String kind;
        if (MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA.equals(regulation.getOwnerModule())) {
            kind = "inspection";
        } else if (MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(regulation.getOwnerModule())) {
            kind = "common";
        } else {
            throw denied();
        }
        var file = inspectionOf(version);
        if (file == null || file.getFileId() == null || file.getFileId().isBlank()) {
            throw invalidParamException("本次检验依据的规程未关联原件");
        }
        return original(kind, file.getFileId());
    }

    private static void add(List<Row> rows, String kind, Long id, String version, MesVersionFile file) {
        if (file != null && file.getFileId() != null && !file.getFileId().isEmpty()) {
            rows.add(new Row(kind, id.toString(), version, file));
        }
    }

    public List<Row> list(Long projectId, boolean history) {
        List<Long> routeIds = library.scope(projectId, null);
        List<Row> rows = new ArrayList<>();
        for (var version : routes.selectSopVersions(routeIds, history)) {
            if (resolver.resolveSopCatalogSnapshot(version).isPresent()) {
                add(rows, "record", version.getId(), version.getVersionNo(), recordOf(version));
            }
        }
        var qa = regulations.selectByDccProjectCodeId(projectId);
        if (qa != null) {
            for (var version : versions.selectListByRegulationId(qa.getId())) {
                if (history ? "RETIRED".equals(version.getLifecycleStatus())
                        : "PUBLISHED".equals(version.getLifecycleStatus()) && version.getId().equals(qa.getCurrentVersionId())) {
                    add(rows, "inspection", version.getId(), version.getVersionNo(), inspectionOf(version));
                }
            }
        }
        return rows;
    }

    public FileDO read(String kind, Long versionId, String fileId, Long projectId, boolean download) {
        if (download && !security.hasPermission("dcc:controlled-file:download-read-only")
                && !security.hasPermission("dcc:controlled-file:edit")) throw new AccessDeniedException("无文件下载权限");
        if (projectId != null) {
            if (versionId == null) throw denied();
            var scope = library.scope(projectId, null);
            if ("record".equals(kind)) {
                var version = routes.selectById(versionId);
                if (version == null || !scope.contains(version.getRouteId())) throw denied();
                resolver.resolvePublished(version, versionId);
                return bound(kind, recordOf(version), fileId);
            }
            if (!"inspection".equals(kind)) throw denied();
            var qa = regulations.selectByDccProjectCodeId(projectId);
            var version = versions.selectById(versionId);
            if (qa == null || version == null || !qa.getId().equals(version.getRegulationId())
                    || !("RETIRED".equals(version.getLifecycleStatus()) || ("PUBLISHED".equals(version.getLifecycleStatus())
                    && version.getId().equals(qa.getCurrentVersionId())))) throw denied();
            return bound(kind, inspectionOf(version), fileId);
        }
        if (download && (!"common".equals(kind) || versionId == null)) throw denied();
        if (versionId == null) return ownUpload(kind, fileId);
        if ("record".equals(kind)) {
            if (!security.hasPermission("mes:pro-route:query") && !security.hasPermission("mes:pro-route:update")) throw denied();
            var version = routes.selectById(versionId);
            if (version == null) throw denied();
            return bound(kind, recordOf(version), fileId);
        }
        if (!security.hasPermission("mes:qc-template:query") && !security.hasPermission("mes:qc-template:update")) throw denied();
        var version = versions.selectById(versionId);
        if (version == null) throw denied();
        var qa = regulations.selectById(version.getRegulationId());
        if (qa == null || !kind.equals(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON
                .equals(qa.getOwnerModule()) ? "common" : "inspection")) throw denied();
        return bound(kind, inspectionOf(version), fileId);
    }

    private FileDO bound(String kind, MesVersionFile snapshot, String fileId) {
        if (snapshot == null || !fileId.equals(snapshot.getFileId())) throw denied();
        return original(kind, fileId);
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("文件不属于所选版本或项目");
    }
}
