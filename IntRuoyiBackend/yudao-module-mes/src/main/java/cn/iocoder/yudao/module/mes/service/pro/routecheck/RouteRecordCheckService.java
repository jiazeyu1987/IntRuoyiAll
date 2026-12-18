package cn.iocoder.yudao.module.mes.service.pro.routecheck;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.version.MesProRouteVersionCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.route.*;
import cn.iocoder.yudao.module.mes.service.qa.regulation.MesQaInspectionRegulationService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Service
@RequiredArgsConstructor
public class RouteRecordCheckService {
    private final MesProRouteVersionWorkflowService workflow;
    private final MesProRouteVersionMapper versions;
    private final MesProRouteCandidateConfigService drafts;
    private final MesRouteDccProjectBindingMapper bindings;
    private final MesProRouteProjectGuard projects;
    private final DccProjectAccessService access;
    private final MesQaInspectionRegulationService qa;
    private final MesQaInspectionRegulationVersionMapper qaVersions;
    private final MesProRouteDeviceIdentitySnapshotService deviceSnapshots;
    private final MesMdItemMapper materials;
    private final RouteRecordReader reader;
    private final SecurityFrameworkService security;

    public record Version(String id, String number, boolean draft) {}
    public record Choices(String project, List<Version> routes, List<Version> regulations) {}
    public record Report(String fingerprint, String project, String route, String regulation,
                         String productionHash, String inspectionHash, List<RouteRecordComparison.Row> rows) {}
    public record Receipt(String routeDraft, String regulationDraft, int count) {}
    public record SelectionRequest(String fingerprint, String newRegulationVersion,
                                   List<RouteRecordComparison.Selection> selections) {}
    private record Loaded(MesProRouteVersionDO route, MesQaInspectionRegulationVersionDO regulation,
                          JSONObject configs, MesQaInspectionRegulationSaveReqVO qaRequest,
                          RouteRecordComparison result, Report report) {}

    private MesRouteDccProjectBindingDO binding(Long routeId, boolean edit) {
        var binding = edit ? bindings.selectCurrentByRouteIdForUpdate(routeId) : bindings.selectCurrentByRouteId(routeId);
        if (binding == null || binding.getDccProjectCodeId() == null) throw invalidParamException("请先绑定路线的 DCC 项目代码");
        if (edit) access.assertProjectEditorOrOwner(getLoginUserId(), binding.getDccProjectCodeId());
        else access.assertProjectViewerOrAbove(getLoginUserId(), binding.getDccProjectCodeId());
        return binding;
    }

    private static boolean available(MesProRouteVersionDO v) {
        return Boolean.TRUE.equals(v.getActive()) || Boolean.FALSE.equals(v.getActive()) && "DRAFT".equals(v.getLifecycleStatus());
    }

    public Choices choices(Long routeId) {
        Long projectId = binding(routeId, false).getDccProjectCodeId();
        var routes = workflow.listByRouteId(routeId).stream().filter(RouteRecordCheckService::available)
                .map(v -> new Version(v.getId().toString(), v.getVersionNo(), !v.getActive())).toList();
        var regulations = qa.listVersions(projectId, "MES_QA").stream()
                .filter(o -> Boolean.TRUE.equals(o.getCurrentPublished()) || "DRAFT".equals(o.getLifecycleStatus()))
                .map(o -> new Version(o.getVersionId().toString(), o.getVersionNo(), "DRAFT".equals(o.getLifecycleStatus()))).toList();
        return new Choices(projects.boundProjectCode(routeId), routes, regulations);
    }

    @Transactional(readOnly = true)
    public Report check(Long routeVersion, Long qaVersion, MultipartFile production, MultipartFile inspection) throws IOException {
        return load(routeVersion, qaVersion, production, inspection, false).report();
    }

    private static byte[] bytes(MultipartFile file) throws IOException {
        String name = file.getOriginalFilename();
        if (name == null || !name.matches("(?i).+\\.docx?") || file.isEmpty() || file.getSize() > 20L * 1024 * 1024)
            throw invalidParamException("请选择非空且不超过 20 MB 的 Word 记录文件（.doc / .docx）");
        return file.getBytes();
    }

    private Loaded load(Long routeVersion, Long qaVersion, MultipartFile production, MultipartFile inspection,
                        boolean edit) throws IOException {
        var route = workflow.getVersion(routeVersion);
        if (!available(route)) throw invalidParamException("只能选择当前生效路线或可编辑草稿");
        var binding = binding(route.getRouteId(), edit);
        var project = projects.boundProjectCode(route.getRouteId());
        var option = qa.listVersions(binding.getDccProjectCodeId(), "MES_QA").stream()
                .filter(v -> qaVersion.equals(v.getVersionId()) && (Boolean.TRUE.equals(v.getCurrentPublished()) || "DRAFT".equals(v.getLifecycleStatus())))
                .findFirst().orElseThrow(() -> invalidParamException("所选检验版本不属于该项目或状态已变化"));
        var regulation = qaVersions.selectById(qaVersion);
        if (regulation == null || !option.getRegulationId().equals(regulation.getRegulationId())
                || !option.getLifecycleStatus().equals(regulation.getLifecycleStatus()) || regulation.getSnapshotJson() == null)
            throw invalidParamException("检验规程版本已变化或缺少快照");
        var request = JSON.parseObject(regulation.getSnapshotJson(), MesQaInspectionRegulationSaveReqVO.class);
        if (request == null || !binding.getDccProjectCodeId().equals(request.getDccProjectCodeId())
                || !regulation.getVersionNo().equals(request.getVersionNo())) throw invalidParamException("检验规程快照与项目或版本不匹配");
        request.setRegulationId(regulation.getRegulationId());
        request.setExpectedDraftRevision(regulation.getDraftRevision());
        var pp = bytes(production);
        var pqc = bytes(inspection);
        var records = reader.production(pp, production.getOriginalFilename(), project);
        var steps = records.steps();
        var checks = reader.inspection(pqc, inspection.getOriginalFilename(), project);
        var configs = config(route);
        var comparison = compareRoute(route, configs, records);
        comparison.compareFileOrder(steps, checks);
        comparison.compareQa(checks, request);
        String ppHash = DigestUtil.sha256Hex(pp), pqcHash = DigestUtil.sha256Hex(pqc);
        String fingerprint = DigestUtil.sha256Hex(JSON.toJSONString(Arrays.asList(binding.getId(), binding.getVersion(), project,
                routeVersion, route.getLifecycleStatus(), route.getActive(), route.getRouteSnapshotSha256(), qaVersion,
                regulation.getLifecycleStatus(), regulation.getDraftRevision(), DigestUtil.sha256Hex(regulation.getSnapshotJson()),
                ppHash, pqcHash, comparison.rows().toString())));
        return new Loaded(route, regulation, configs, request, comparison, new Report(fingerprint, project,
                route.getVersionNo(), regulation.getVersionNo(), ppHash, pqcHash, comparison.rows()));
    }

    private static JSONObject config(MesProRouteVersionDO route) {
        if (route.getRouteSnapshotJson() == null || !new MesProRouteSnapshotCanonicalizer().sha256(route.getRouteSnapshotJson())
                .equals(route.getRouteSnapshotSha256())) throw invalidParamException("路线版本快照指纹不匹配，请重新核对版本");
        var configs = JSON.parseObject(route.getRouteSnapshotJson()).getJSONObject("configSnapshots");
        if (configs == null) throw invalidParamException("未找到路线配置快照");
        return configs;
    }

    private RouteRecordComparison compareRoute(MesProRouteVersionDO route, JSONObject configs, RouteRecordReader.Production records) {
        var steps = records.steps();
        var result = new RouteRecordComparison();
        var identities = deviceSnapshots.require(route.getId(), MesProRouteDeviceIdentitySnapshotService.deviceIds(route));
        var ids = RouteSnapshotComparison.materialIds(configs);
        var codes = steps.stream().flatMap(s -> s.materials().keySet().stream()).collect(Collectors.toSet());
        new RouteSnapshotComparison(result, identities, materials.selectListByIds(ids), materials.selectListByCodes(codes))
                .compare(configs, records);
        return result;
    }

    private void require(String permission) {
        if (!security.hasPermission(permission)) throw new AccessDeniedException("没有保存所选配置的权限");
    }

    @Transactional(rollbackFor = Exception.class)
    public Receipt apply(Long routeVersion, Long qaVersion, MultipartFile production, MultipartFile inspection,
                         SelectionRequest selection) throws IOException {
        if (selection == null || selection.fingerprint() == null) throw invalidParamException("请先检查文件");
        var current = load(routeVersion, qaVersion, production, inspection, true);
        if (!current.report.fingerprint().equals(selection.fingerprint())) throw invalidParamException("文件或配置已变化，请重新检查后再选择");
        var sections = current.result.apply(selection.selections());
        String routeNo = null, regulationNo = null;
        if (sections.contains("flowGraph") || sections.contains("batchUseConfigs")) {
            require("mes:pro-route:update");
            require("mes:pro-route:version-update");
            if (sections.contains("batchUseConfigs")) require("mes:pro-route:batch-record-config:update");
            var target = current.route;
            if (target.getActive()) {
                require("mes:pro-route:version-create");
                var active = versions.selectActiveByRouteIdForUpdate(target.getRouteId());
                if (active == null || !active.getId().equals(target.getId()) || versions.selectOpenCandidateByRouteId(target.getRouteId()) != null)
                    throw invalidParamException("来源已变化或已有候选版本，请选择已有草稿重新检查");
                var create = new MesProRouteVersionCreateReqVO();
                create.setRouteId(target.getRouteId());
                create.setSourceRouteVersionId(target.getId());
                create.setChangeReason("文件一致性检查：" + current.report.productionHash());
                target = workflow.createCandidate(create);
                var baseline = config(current.route);
                var created = config(target);
                for (String field : List.of("flowGraph", "batchUseConfigs", "productionProcessConfigs")) {
                    if (!Objects.equals(baseline.get(field), created.get(field)))
                        throw invalidParamException("创建草稿时路线数据有变化，请先创建独立草稿再重新检查");
                }
            }
            Map<String, Object> updates = new LinkedHashMap<>();
            for (String key : sections) if (!"qa".equals(key)) updates.put(key, current.configs.get(key));
            if (sections.contains("batchUseConfigs")) {
                String issue = MesRouteOutputFactors.problem(current.configs);
                if (issue != null) throw invalidParamException(issue);
            }
            drafts.saveConfigSnapshots(target.getId(), target.getRouteSnapshotSha256(), updates);
            routeNo = target.getVersionNo();
        }
        if (sections.contains("qa")) {
            require("mes:qc-template:update");
            var request = current.qaRequest;
            if (!"DRAFT".equals(current.regulation.getLifecycleStatus())) {
                if (selection.newRegulationVersion() == null || selection.newRegulationVersion().isBlank())
                    throw invalidParamException("请明确指定新检验规程草稿版本号");
                request.setExpectedDraftRevision(0L);
                request.setVersionNo(selection.newRegulationVersion().trim());
                request.setEffectiveDate(null);
            }
            regulationNo = qa.saveDraft(request).getVersionNo();
        }
        return new Receipt(routeNo, regulationNo, selection.selections().size());
    }
}
