package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOutputMaterialProgressCalculator;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_ACTIVE_ORDER_PROCESS_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_ACTIVE_ORDER_PROCESS_SNAPSHOT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_ROUTE_PROCESS_WORKSTATION_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS;

@Service
public class MesFrontlineActiveOrderProcessServiceImpl implements MesFrontlineActiveOrderProcessService {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess packagingAccess;


    private static final String STATUS_ACTIVE = "ACTIVE";

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProRouteVersionMapper routeVersionMapper;
    private final MesProcessPoolReportAllocationMapper reportAllocationMapper;
    private final MesProProcessPoolEventMapper processPoolEventMapper;

    public MesFrontlineActiveOrderProcessServiceImpl(
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
            MesProRouteVersionMapper routeVersionMapper,
            MesProcessPoolReportAllocationMapper reportAllocationMapper,
            MesProProcessPoolEventMapper processPoolEventMapper) {
        this.activeOrderMapper = activeOrderMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.routeVersionMapper = routeVersionMapper;
        this.reportAllocationMapper = reportAllocationMapper;
        this.processPoolEventMapper = processPoolEventMapper;
    }

    @Override
    public List<MesFrontlineActiveOrderProcess> listProcesses(Long leaderUserId, Long activeOrderId) {
        return listProcesses(requireActiveOrder(leaderUserId, activeOrderId));
    }

    @Override
    public List<MesFrontlineActiveOrderProcess> listPqcProductionProgress(Long activeOrderId) {
        var order = activeOrderMapper.selectById(activeOrderId);
        if (order == null || !MesFrontlineExecutionStateGuard.isOpenActiveOrder(order)) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        return listProcesses(order);
    }

    private List<MesFrontlineActiveOrderProcess> listProcesses(MesProcessPoolActiveOrderDO activeOrder) {
        Long activeOrderId = activeOrder.getId();
        MesProRouteVersionDO routeVersion = requireLockedRouteVersion(activeOrder);
        JSONObject routeSnapshot = parseRouteSnapshot(activeOrder, routeVersion);
        Map<ProcessIdentity, JSONObject> nodes = parseProcessNodes(activeOrder, routeSnapshot);
        List<MesProcessPoolActiveOrderProcessSnapshotDO> processSnapshots =
                processSnapshotMapper.selectListByActiveOrderId(activeOrderId);
        if (processSnapshots == null || processSnapshots.isEmpty()) {
            throw snapshotInvalid(activeOrderId, "缺少逐工序目标快照");
        }
        if (processSnapshots.size() != nodes.size()) {
            throw snapshotInvalid(activeOrderId, "冻结流程工序与逐工序目标快照数量不一致");
        }
        Set<ProcessIdentity> snapshotIdentities = new LinkedHashSet<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : processSnapshots) {
            if (snapshot == null || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null
                    || !snapshotIdentities.add(new ProcessIdentity(snapshot.publishedNodeId(),
                    snapshot.getProcessId()))) {
                throw snapshotInvalid(activeOrderId, "逐工序目标快照身份缺失或重复");
            }
        }
        if (!snapshotIdentities.equals(nodes.keySet())) {
            throw snapshotInvalid(activeOrderId, "逐工序目标快照与锁定工艺版本工序不一致");
        }
        Map<ProcessIdentity, ProcessProgress> submittedQuantities =
                resolveSubmittedQuantities(activeOrder, processSnapshots);
        String routeCode = normalize(routeSnapshot.getString("routeCode"));
        String routeName = normalize(routeSnapshot.getString("routeName"));
        return processSnapshots.stream()
                .map(snapshot -> toProcess(activeOrder, routeVersion, routeCode, routeName, nodes, snapshot,
                        submittedQuantities.get(new ProcessIdentity(snapshot.getRouteProcessId(),
                                snapshot.getProcessId()))))
                .sorted(Comparator
                        .comparing(MesFrontlineActiveOrderProcess::sort,
                                Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(MesFrontlineActiveOrderProcess::routeProcessId))
                .toList();
    }

    @Override
    public MesFrontlineActiveOrderProcess requireProcess(Long leaderUserId, Long activeOrderId, Long routeId,
                                                         Long routeProcessId, Long processId) {
        return listProcesses(leaderUserId, activeOrderId).stream()
                .filter(process -> Objects.equals(process.routeId(), routeId)
                        && Objects.equals(process.routeProcessId(), routeProcessId)
                        && Objects.equals(process.processId(), processId))
                .findFirst()
                .orElseThrow(() -> exception(PRO_FRONTLINE_ACTIVE_ORDER_PROCESS_MISMATCH,
                        activeOrderId, routeProcessId, processId));
    }

    @Override
    public String getFrozenSopFileUrl(Long leaderUserId, Long activeOrderId, Long routeId,
                                      Long routeProcessId, Long processId) {
        MesFrontlineActiveOrderProcess process = requireProcess(
                leaderUserId, activeOrderId, routeId, routeProcessId, processId);
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrder(leaderUserId, activeOrderId);
        if (!Objects.equals(process.routeId(), activeOrder.getRouteId())
                || !Objects.equals(process.routeVersionId(), activeOrder.getRouteVersionId())) {
            throw snapshotInvalid(activeOrderId, "读取 SOP 时锁定工艺路线或版本发生变化");
        }
        JSONObject node = parseProcessNodes(activeOrder,
                parseRouteSnapshot(activeOrder, requireLockedRouteVersion(activeOrder)))
                .get(new ProcessIdentity(process.publishedNodeId(), processId));
        if (node == null || !node.containsKey("sopFileUrl")) {
            throw snapshotInvalid(activeOrderId, "冻结工序缺少 SOP 文件绑定字段");
        }
        Object fileUrl = node.get("sopFileUrl");
        if (fileUrl != null && !(fileUrl instanceof String)) {
            throw snapshotInvalid(activeOrderId, "冻结工序 SOP 文件绑定字段格式无效");
        }
        return normalize((String) fileUrl);
    }

    private MesProcessPoolActiveOrderDO requireActiveOrder(Long leaderUserId, Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(activeOrderId);
        if (activeOrder == null || !(Objects.equals(activeOrder.getLeaderUserId(), leaderUserId) || packagingAccess.canAccess(leaderUserId, activeOrder))
                || !STATUS_ACTIVE.equals(activeOrder.getActiveStatus())
                || !STATUS_ACTIVE.equals(activeOrder.getBusinessStatus())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        if (activeOrder.getRouteId() == null || activeOrder.getRouteVersionId() == null) {
            throw snapshotInvalid(activeOrderId, "缺少锁定工艺路线或版本");
        }
        return activeOrder;
    }

    private MesProRouteVersionDO requireLockedRouteVersion(MesProcessPoolActiveOrderDO activeOrder) {
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(activeOrder.getRouteVersionId());
        if (routeVersion == null || !Objects.equals(routeVersion.getRouteId(), activeOrder.getRouteId())) {
            throw snapshotInvalid(activeOrder.getId(), "锁定工艺版本不存在或路线身份不一致");
        }
        return routeVersion;
    }

    private JSONObject parseRouteSnapshot(MesProcessPoolActiveOrderDO activeOrder,
                                          MesProRouteVersionDO routeVersion) {
        if (routeVersion.getRouteSnapshotJson() == null || routeVersion.getRouteSnapshotJson().isBlank()) {
            throw snapshotInvalid(activeOrder.getId(), "锁定工艺版本缺少路线快照");
        }
        try {
            JSONObject snapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
            if (snapshot == null || !Objects.equals(snapshot.getLong("routeId"), activeOrder.getRouteId())) {
                throw snapshotInvalid(activeOrder.getId(), "路线快照身份与活跃订单不一致");
            }
            return snapshot;
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw snapshotInvalid(activeOrder.getId(), "路线快照 JSON 无效");
        }
    }

    private Map<ProcessIdentity, JSONObject> parseProcessNodes(MesProcessPoolActiveOrderDO activeOrder,
                                                               JSONObject routeSnapshot) {
        JSONObject configSnapshots = routeSnapshot.getJSONObject("configSnapshots");
        JSONObject flowGraph = configSnapshots == null ? null : configSnapshots.getJSONObject("flowGraph");
        JSONArray nodes = flowGraph == null ? null : flowGraph.getJSONArray("nodes");
        if (nodes == null || nodes.isEmpty()) {
            throw snapshotInvalid(activeOrder.getId(), "路线快照缺少流程工序");
        }
        Map<ProcessIdentity, JSONObject> result = new LinkedHashMap<>();
        for (int index = 0; index < nodes.size(); index++) {
            JSONObject node = nodes.getJSONObject(index);
            Long routeProcessId = node == null ? null : node.getLong("routeProcessId");
            Long processId = node == null ? null : node.getLong("processId");
            if (routeProcessId == null || processId == null
                    || result.putIfAbsent(new ProcessIdentity(routeProcessId, processId), node) != null) {
                throw snapshotInvalid(activeOrder.getId(), "流程工序身份缺失或重复");
            }
        }
        return result;
    }

    private MesFrontlineActiveOrderProcess toProcess(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProRouteVersionDO routeVersion,
            String routeCode,
            String routeName,
            Map<ProcessIdentity, JSONObject> nodes,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            ProcessProgress progress) {
        if (snapshot == null || !Objects.equals(snapshot.getActiveOrderId(), activeOrder.getId())
                || !Objects.equals(snapshot.getRouteId(), activeOrder.getRouteId())
                || !Objects.equals(snapshot.getRouteVersionId(), routeVersion.getId())
                || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null
                || snapshot.getProductionQuantityFactorSnapshot() == null
                || snapshot.getPlannedQuantitySnapshot() == null) {
            throw snapshotInvalid(activeOrder.getId(), "逐工序目标快照身份或数量字段不完整");
        }
        JSONObject node = nodes.get(new ProcessIdentity(snapshot.publishedNodeId(), snapshot.getProcessId()));
        if (node == null) {
            throw snapshotInvalid(activeOrder.getId(), "逐工序目标快照不属于锁定工艺版本");
        }
        FrozenProcessLabel processLabel = resolveProcessLabel(activeOrder.getId(), snapshot, node);
        String processCode = processLabel.processCode();
        String processName = processLabel.processName();
        if (processCode == null || processName == null) {
            throw snapshotInvalid(activeOrder.getId(), "流程工序缺少冻结编码或名称");
        }
        if (progress == null || progress.quantity() == null) {
            throw snapshotInvalid(activeOrder.getId(), "缺少工序已提交数量");
        }
        Long workstationId = node.getLong("routeProcessWorkstationId");
        if (workstationId == null || workstationId <= 0) {
            throw exception(PRO_FRONTLINE_ROUTE_PROCESS_WORKSTATION_REQUIRED,
                    activeOrder.getRouteId(), snapshot.getProcessId());
        }
        return new MesFrontlineActiveOrderProcess(activeOrder.getId(), activeOrder.getRouteId(), routeVersion.getId(),
                routeCode, routeName, snapshot.getRouteProcessId(), snapshot.getProcessId(), processCode, processName,
                node.getInteger("sort"), workstationId, normalize(node.getString("workstationCode")),
                normalize(node.getString("workstationName")),
                cn.iocoder.yudao.module.mes.service.pro.route.MesRouteLossCoefficient.frozen(snapshot.getProductionConfigSnapshotJson()),
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityRange.of(snapshot).lower(), progress.quantity(), progress.lossQuantity(),
                Boolean.TRUE.equals(node.getBoolean("checkFlag")), progress.outputQuantities(),
                progress.lastOutputQuantities(), progress.lastSubmittedQuantity(), MesOutputCompletionRule.REPORT_ANY.equals(
                        JSON.parseObject(snapshot.getProductionConfigSnapshotJson()).getString(MesOutputCompletionRule.MODE)),
                snapshot.publishedNodeId());
    }

    private record ProcessProgress(BigDecimal quantity, BigDecimal lossQuantity,
                                   Map<Long, BigDecimal> outputQuantities, Map<Long, BigDecimal> lastOutputQuantities,
                                   BigDecimal lastSubmittedQuantity) {}

    private static final Comparator<MesProProcessPoolEventDO> SUBMIT_ORDER = Comparator
            .comparing(MesProProcessPoolEventDO::getServerSubmitTime).thenComparing(MesProProcessPoolEventDO::getId);

    private Map<ProcessIdentity, ProcessProgress> resolveSubmittedQuantities(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> processSnapshots) {
        List<MesProcessPoolReportAllocationDO> currentAllocations =
                reportAllocationMapper.selectListByActiveOrderIds(List.of(activeOrder.getId()));
        if (currentAllocations == null) {
            throw snapshotInvalid(activeOrder.getId(), "正式分配查询结果为空");
        }
        List<Long> eventIds = currentAllocations.stream()
                .map(MesProcessPoolReportAllocationDO::getEventId)
                .filter(Objects::nonNull).distinct().toList();
        List<MesProProcessPoolEventDO> productionEvents = eventIds.isEmpty()
                ? List.of() : processPoolEventMapper.selectBatchIds(eventIds);
        Map<ProcessIdentity, ProcessProgress> result = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : processSnapshots) {
            ProcessIdentity identity = new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId());
            BigDecimal quantity = hasSubmittedAllocation(identity, currentAllocations)
                    ? MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(activeOrder, snapshot,
                            productionEvents, currentAllocations)
                    : zeroSubmittedQuantity(snapshot);
            Map<Long, BigDecimal> outputs = MesOutputMaterialProgressCalculator.cumulativeOutputQuantities(
                    activeOrder, snapshot, productionEvents, currentAllocations);
            result.put(identity, processProgress(activeOrder, identity, currentAllocations, productionEvents,
                    quantity, outputs));
        }
        return result;
    }

    private ProcessProgress processProgress(MesProcessPoolActiveOrderDO order, ProcessIdentity identity,
                                            List<MesProcessPoolReportAllocationDO> allocations,
                                            List<MesProProcessPoolEventDO> events,
                                            BigDecimal quantity, Map<Long, BigDecimal> outputs) {
        Set<Long> ids = new LinkedHashSet<>();
        Set<Long> outputEventIds = new LinkedHashSet<>();
        for (MesProcessPoolReportAllocationDO allocation : allocations) {
            if (Objects.equals(identity.routeProcessId(), allocation.getRouteProcessId())
                    && Objects.equals(identity.processId(), allocation.getProcessId())) {
                if (allocation.getEventId() == null) throw snapshotInvalid(order.getId(), "损耗统计缺少正式事件编号");
                ids.add(allocation.getEventId());
                if (allocation.getAllocatedQuantity().signum() > 0) {
                    outputEventIds.add(allocation.getEventId());
                }
            }
        }
        BigDecimal total = BigDecimal.ZERO;
        MesProProcessPoolEventDO latest = null;
        JSONObject latestPayload = null;
        for (MesProProcessPoolEventDO event : events) {
            if (!ids.remove(event.getId())) continue;
            if (!Objects.equals(order.getRouteId(), event.getRouteId())
                    || !Objects.equals(identity.routeProcessId(), event.getRouteProcessId())
                    || !Objects.equals(identity.processId(), event.getProcessId())
                    || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
                throw snapshotInvalid(order.getId(), "损耗统计正式事件身份不一致");
            }
            JSONObject payload = JSON.parseObject(event.getRawPayload());
            BigDecimal loss = payload == null ? null : payload.getBigDecimal("lossQuantity");
            if (loss == null || loss.signum() < 0) throw snapshotInvalid(order.getId(), "正式生产事件缺少有效损耗总量");
            total = total.add(loss);
            if (outputEventIds.contains(event.getId())) {
                if (event.getServerSubmitTime() == null) throw snapshotInvalid(order.getId(), "正式生产事件缺少提交时间");
                if (latest == null || SUBMIT_ORDER.compare(event, latest) > 0) {
                    latest = event;
                    latestPayload = payload;
                }
            }
        }
        if (!ids.isEmpty()) throw snapshotInvalid(order.getId(), "损耗统计正式事件不存在");
        // 累计计算已校验物料明细。上次取同一笔报工的原始值，包括填报为 0 的行，不按系数折算。
        Map<Long, BigDecimal> lastOutputs = new LinkedHashMap<>();
        if (!outputs.isEmpty() && latestPayload != null) {
            JSONArray details = latestPayload.getJSONArray("materialDetails");
            for (int i = 0; i < details.size(); i++) {
                JSONObject detail = details.getJSONObject(i);
                Long materialId = detail.getLong("materialId");
                if (outputs.containsKey(materialId)) lastOutputs.put(materialId, detail.getBigDecimal("outputQuantity"));
            }
        }
        return new ProcessProgress(quantity, total, outputs, lastOutputs,
                latest == null ? null : latest.getReportOutputQuantity());
    }

    private static boolean hasSubmittedAllocation(
            ProcessIdentity identity,
            List<MesProcessPoolReportAllocationDO> currentAllocations) {
        return currentAllocations.stream().anyMatch(allocation ->
                allocation != null
                        && Objects.equals(identity.routeProcessId(), allocation.getRouteProcessId())
                        && Objects.equals(identity.processId(), allocation.getProcessId())
                        && allocation.getAllocatedQuantity() != null
                        && allocation.getAllocatedQuantity().signum() > 0);
    }

    private static BigDecimal zeroSubmittedQuantity(MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        BigDecimal plannedQuantity = snapshot == null ? null : snapshot.getPlannedQuantitySnapshot();
        int scale = plannedQuantity == null ? 6 : Math.max(6, plannedQuantity.scale());
        return BigDecimal.ZERO.setScale(scale, RoundingMode.HALF_UP);
    }

    private static ServiceException snapshotInvalid(Long activeOrderId, String detail) {
        return exception(PRO_FRONTLINE_ACTIVE_ORDER_PROCESS_SNAPSHOT_INVALID, activeOrderId, detail);
    }

    private FrozenProcessLabel resolveProcessLabel(
            Long activeOrderId,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            JSONObject node) {
        String snapshotCode = normalize(snapshot.getProcessCodeSnapshot());
        String snapshotName = normalize(snapshot.getProcessNameSnapshot());
        String routeSnapshotCode = normalize(node.getString("processCode"));
        String routeSnapshotName = normalize(node.getString("processName"));
        if (snapshotCode != null && routeSnapshotCode != null
                && !Objects.equals(snapshotCode, routeSnapshotCode)) {
            throw snapshotInvalid(activeOrderId, "冻结工序编码与路线版本快照不一致");
        }
        if (snapshotName != null && routeSnapshotName != null
                && !Objects.equals(snapshotName, routeSnapshotName)) {
            throw snapshotInvalid(activeOrderId, "冻结工序名称与路线版本快照不一致");
        }
        String processCode = snapshotCode == null ? routeSnapshotCode : snapshotCode;
        String processName = snapshotName == null ? routeSnapshotName : snapshotName;
        return new FrozenProcessLabel(processCode, processName);
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private record ProcessIdentity(Long routeProcessId, Long processId) {
    }

    private record FrozenProcessLabel(String processCode, String processName) {
    }
}
