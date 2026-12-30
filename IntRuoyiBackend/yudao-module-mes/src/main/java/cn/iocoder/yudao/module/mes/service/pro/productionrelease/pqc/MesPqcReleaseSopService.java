package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMaterialMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionSnapshotResolver;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteProcessSopPreviewService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.HashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只沿正式报工的执行证据读取原件，不读取订单当前版或流程最新版。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MesPqcReleaseSopService {
    private final MesPqcReleaseOrderDetailService orders;
    private final MesProProcessPoolEventMapper events;
    private final MesProFeedbackMaterialMapper materials;
    private final MesProRouteVersionSnapshotResolver routes;
    private final MesRouteProcessSopPreviewService files;

    public record Link(String eventId, List<String> processNames, boolean available, String missingReason) {}
    private record Source(String url, String missingReason) {}

    @Transactional(readOnly = true)
    public List<Link> links(Long viewerId, Long applicationId, MesTeamLeaderActiveOrderDetail detail) {
        var application = orders.requireSource(viewerId, applicationId).application();
        var grouped = new LinkedHashMap<String, Link>();
        var eventIds = detail.getProcesses().stream().flatMap(process -> process.getSubmissions().stream())
                .map(MesTeamLeaderActiveOrderDetail.SubmissionDetail::getEventId).filter(Objects::nonNull).distinct().toList();
        var eventMap = eventIds.isEmpty() ? Map.<Long, MesProProcessPoolEventDO>of() : events.selectBatchIds(eventIds)
                .stream().collect(Collectors.toMap(MesProProcessPoolEventDO::getId, Function.identity()));
        var feedbackIds = eventMap.values().stream().map(MesProProcessPoolEventDO::getFeedbackSourceId)
                .filter(Objects::nonNull).distinct().toList();
        var materialMap = feedbackIds.isEmpty() ? Map.<Long, List<MesProFeedbackMaterialDO>>of() : materials
                .selectList(MesProFeedbackMaterialDO::getFeedbackId, feedbackIds).stream()
                .collect(Collectors.groupingBy(MesProFeedbackMaterialDO::getFeedbackId));
        var sources = new HashMap<Long, Source>();
        var nodes = new HashMap<String, MesProRouteVersionSnapshotResolver.ResolvedRouteProcessSnapshot>();
        for (var process : detail.getProcesses()) {
            if (process.getSubmissions().isEmpty()) {
                grouped.put("process:" + process.getRouteProcessId(), new Link(null, List.of(process.getProcessName()),
                        false, "未找到本工序的正式报工执行记录"));
            }
            for (var submission : process.getSubmissions()) {
                var eventId = submission.getEventId();
                var source = sources.computeIfAbsent(eventId, ignored -> {
                    var event = eventId == null ? null : eventMap.get(eventId);
                    try {
                        return source(application, event, event == null || event.getFeedbackSourceId() == null ? List.of()
                                : materialMap.getOrDefault(event.getFeedbackSourceId(), List.of()), nodes);
                    } catch (AccessDeniedException | ServiceException | IllegalStateException | com.alibaba.fastjson.JSONException error) {
                        // 列表保留具体缺失项，点击预览仍重新执行全部校验并报错。
                        log.warn("PQC SOP evidence unavailable, applicationId={}, eventId={}", applicationId, eventId, error);
                        if (error instanceof ServiceException) return missing(error.getMessage());
                        if (error instanceof AccessDeniedException) return missing("本次报工缺少本订单已签署的工序归属证据");
                        return missing("本次报工的冻结工艺快照缺失或校验失败，无法确认 SOP 原件");
                    }
                });
                String key = source.url() == null ? "event:" + submission.getEventId() : source.url();
                var previous = grouped.get(key);
                var names = new LinkedHashSet<String>();
                if (previous != null) names.addAll(previous.processNames());
                names.add(process.getProcessName());
                grouped.put(key, new Link(eventId == null ? null : eventId.toString(), List.copyOf(names),
                        source.url() != null, source.missingReason()));
            }
        }
        return new ArrayList<>(grouped.values());
    }

    @Transactional(readOnly = true)
    public FileDO preview(Long viewerId, Long applicationId, Long eventId) {
        var application = orders.requireSource(viewerId, applicationId).application();
        var event = events.selectById(eventId);
        var source = source(application, event, event == null || event.getFeedbackSourceId() == null ? List.of()
                : materials.selectList(MesProFeedbackMaterialDO::getFeedbackId, event.getFeedbackSourceId()), new HashMap<>());
        if (source.url() == null) throw invalidParamException(source.missingReason());
        return files.submittedSopFile(source.url());
    }

    private Source source(MesProcessPoolActiveOrderReleaseApplicationDO application, MesProProcessPoolEventDO event,
                          List<MesProFeedbackMaterialDO> executionMaterials,
                          Map<String, MesProRouteVersionSnapshotResolver.ResolvedRouteProcessSnapshot> nodes) {
        if (event == null || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())
                || !Objects.equals(event.getWorkOrderId(), application.getWorkOrderId())
                || !Objects.equals(event.getRouteId(), application.getRouteId()) || event.getSignatureId() == null
                || !"MES_PRO_FEEDBACK".equals(event.getFeedbackSourceType()) || event.getFeedbackSourceId() == null) {
            throw new AccessDeniedException("报工记录不属于本次生产放行订单");
        }
        var payload = JSON.parseObject(event.getRawPayload());
        var identity = payload == null ? null : payload.getJSONObject("activeOrderProcess");
        if (identity == null || !Objects.equals(identity.getLong("activeOrderId"), application.getActiveOrderId())
                || !Objects.equals(identity.getLong("routeProcessId"), event.getRouteProcessId())
                || !Objects.equals(identity.getLong("processId"), event.getProcessId())) {
            throw new AccessDeniedException("报工记录缺少本订单的冻结工序归属");
        }
        var context = payload.getJSONObject("productionSubmitContext");
        String configJson = context == null ? null : context.getString("productionConfigSnapshotJson");
        if (configJson == null || configJson.isBlank()) return missing("本次报工缺少冻结的工艺配置，无法确认执行的 SOP 原件");
        if (!DigestUtil.sha256Hex(configJson).equals(context.getString("productionConfigSnapshotSha256"))) {
            throw invalidParamException("本次报工的冻结工艺配置校验失败");
        }
        JSONObject config = JSON.parseObject(configJson);
        if (config == null) return missing("本次报工的冻结工艺配置为空，无法确认 SOP 原件");
        var versionIds = new LinkedHashSet<Long>();
        if (config.getLong("routeVersionId") != null) versionIds.add(config.getLong("routeVersionId"));
        // 物料报工明细也在提交时保存执行版本，与签署配置同时存在时必须一致。
        for (var material : executionMaterials) {
            if (!Objects.equals(material.getActiveOrderId(), application.getActiveOrderId())
                    || !Objects.equals(material.getWorkOrderId(), application.getWorkOrderId())
                    || !Objects.equals(material.getRouteId(), event.getRouteId())
                    || !Objects.equals(material.getRouteProcessId(), event.getRouteProcessId())
                    || !Objects.equals(material.getProcessId(), event.getProcessId()) || material.getRouteVersionId() == null) {
                throw invalidParamException("本次报工物料的执行版本归属不一致");
            }
            versionIds.add(material.getRouteVersionId());
        }
        if (versionIds.isEmpty()) return missing("本次报工未保存执行的工艺版本，无法确认 SOP 原件");
        if (versionIds.size() != 1) throw invalidParamException("本次报工记录的工艺版本不一致");
        Long nodeId = config.getLong("routeProcessId");
        if (nodeId == null) return missing("本次报工缺少执行的工序编号，无法确认 SOP 原件");
        Long versionId = versionIds.iterator().next();
        var node = nodes.computeIfAbsent(versionId + ":" + nodeId, ignored -> routes.resolve(versionId, nodeId));
        if (!Objects.equals(node.routeId(), event.getRouteId()) || !Objects.equals(node.processId(), event.getProcessId())) {
            throw invalidParamException("本次报工与执行的工艺工序不一致");
        }
        var original = JSON.parseObject(node.configSnapshotJson());
        if (!original.containsKey("sopFileUrl")) return missing("执行的工艺工序未保存 SOP 绑定记录");
        String url = original.getString("sopFileUrl");
        if (url == null || url.isBlank()) return missing("本次生产工序未关联 SOP 原件");
        return new Source(url, null);
    }

    private static Source missing(String reason) { return new Source(null, reason); }
}
