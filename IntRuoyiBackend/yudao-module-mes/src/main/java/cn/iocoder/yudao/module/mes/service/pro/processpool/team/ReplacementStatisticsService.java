package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementStatisticsMapper.Order;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionVisibilityService;
import cn.iocoder.yudao.module.mes.service.pro.inprocess.MesInProcessOrderReadScope;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.ReplacementStatistics.*;
import cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReplacementStatisticsService {
    private final ReplacementStatisticsMapper mapper;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProEdhrBatchExecutionVisibilityService visibility;
    private final MesProcessPoolActiveOrderMapper activeOrders;
    private final MesPackagingLeaderAccess packaging;
    private final PermissionApi permissions;
    private final MesProcessPoolActiveOrderCompletionReceiptMapper receipts;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processes;
    private final MesFormalProductionPickListSourceResolver picks;
    private final MesActiveOrderReplenishmentQueryService supplements;
    private final ReplacementLotRegistry registry;
    private final MesMdItemMapper materials;
    private final ErpKingdeeProductionPickListMapper pickHeaders;
    private final ErpKingdeeProductionReplenishmentListMapper supplementHeaders;
    private final ErpKingdeeProductionReplenishmentListItemMapper supplementItems;

    public List<Reference> references(Long actor) {
        return visible(actor, null).stream().map(Reference::of).toList();
    }

    public Result query(Long actor, LocalDateTime start, Basis basis) {
        var period = new Period(basis, start, LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
        var entries = new ArrayList<Entry>();
        for (var order : visible(actor, period)) {
            if (order.getReceiptId() == null) collectCurrent(order, entries);
            else collectCompleted(order, entries);
        }
        if (entries.isEmpty()) return new Result(0, 0, List.of());
        var names = new HashMap<String, String>();
        var codes = entries.stream().map(e -> e.material().input()).collect(Collectors.toSet());
        for (var item : materials.selectListByCodes(codes)) names.put(item.getCode(), item.getName());
        return withDocuments(entries, period, names);
    }

    // 已建立批次时复用批记录可见性，未建立批次的在制单沿用活跃订单详情读权限。
    private List<Order> visible(Long actor, Period period) {
        long tenant = TenantContextHolder.getRequiredTenantId();
        var candidates = mapper.candidates(tenant, period != null).stream()
                .filter(o -> period == null || period.includes(o)).toList();
        var ids = candidates.stream().map(Order::getBatchId).filter(Objects::nonNull).distinct().toList();
        var readable = new HashSet<Long>();
        var access = visibility.newVisibilitySession(actor);
        for (int i = 0; i < ids.size(); i += 128) {
            List<MesProEdhrBatchExecutionDO> chunk = batches.selectBatchIds(ids.subList(i, Math.min(i + 128, ids.size())));
            access.filterVisible(chunk).forEach(batch -> readable.add(batch.getId()));
        }
        Map<Long, Order> result = new LinkedHashMap<>();
        boolean activeAccess = permissions.hasAnyPermissions(actor,
                "mes:pro-process-pool-team-leader:query", "mes:pro-in-process-order:query");
        if (activeAccess) {
            var unbatched = candidates.stream().filter(o -> o.getBatchId() == null)
                    .collect(Collectors.toMap(Order::getActiveOrderId, o -> o));
            if (!unbatched.isEmpty()) {
                boolean packagingLeader = packaging.isPackagingLeader(actor);
                for (var order : activeOrders.selectBatchIds(unbatched.keySet())) {
                    if ("ACTIVE".equals(order.getActiveStatus()) && Objects.equals(tenant, order.getTenantId())
                            && (Objects.equals(order.getLeaderUserId(), actor) || packagingLeader
                            || MesInProcessOrderReadScope.canRead(permissions, actor, order))) {
                        result.put(order.getId(), unbatched.get(order.getId()));
                    }
                }
            }
        }
        for (var order : candidates) {
            if (readable.contains(order.getBatchId()) && result.putIfAbsent(order.getActiveOrderId(), order) != null) {
                throw invalidParamException("工单 {} 关联多个有效批次，无法确定统计来源", order.getCode());
            }
        }
        return result.values().stream().sorted(Comparator.comparing(Order::getActiveOrderId).reversed()).toList();
    }

    private void collectCompleted(Order order, List<Entry> entries) {
        var receipt = receipts.selectById(order.getReceiptId());
        if (receipt == null || !Objects.equals(order.getActiveOrderId(), receipt.getActiveOrderId())
                || !Objects.equals(order.getWorkOrderId(), receipt.getWorkOrderId())
                || !"SUCCESS".equals(receipt.getCompletionStatus())) {
            throw invalidParamException("工单 {} 完工回执不一致", order.getCode());
        }
        var source = JSON.parseObject(receipt.getFormalSourceSnapshotJson());
        var binding = source.getJSONObject("activeOrderBinding");
        if (binding == null || !order.getActiveOrderId().equals(binding.getLong("id"))
                || !order.getWorkOrderId().equals(binding.getLong("workOrderId"))
                || !TenantContextHolder.getRequiredTenantId().equals(binding.getLong("tenantId"))) {
            throw invalidParamException("工单 {} 完工来源不一致", order.getCode());
        }
        if (!source.containsKey(FrozenReplacementLots.KEY)) return;
        var evidence = MappedMaterialEvidence.frozen(source);
        for (Object row : source.getJSONArray("snapshots")) {
            var process = (JSONObject) row;
            collectProcess(order, process.getLong("processId"), process.getString("processNameSnapshot"),
                    process.getString("productionConfigSnapshotJson"), evidence, entries);
        }
    }

    private void collectCurrent(Order order, List<Entry> entries) {
        var active = activeOrders.selectById(order.getActiveOrderId());
        if (active == null || !"ACTIVE".equals(active.getActiveStatus()) || !order.getWorkOrderId().equals(active.getWorkOrderId())) {
            throw invalidParamException("工单 {} 缺少有效的活跃订单来源", order.getCode());
        }
        if (OrderPickSelection.manual(OrderPickSelection.read(active.getPickSelectionJson()))) return;
        // 统计不触发同步，不占用正式批号。完工前标明预览，完工后只读回执。
        var evidence = MappedMaterialEvidence.preview(picks.inspectForCompletion(active, false).sources(),
                supplements.readSources(order.getWorkOrderId()), registry, true);
        for (var process : processes.selectListByActiveOrderId(active.getId())) {
            collectProcess(order, process.getProcessId(), process.getProcessNameSnapshot(),
                    process.getProductionConfigSnapshotJson(), evidence, entries);
        }
    }

    static void collectProcess(Order order, Long processId, String name, String snapshot,
                               MappedMaterialEvidence evidence, List<Entry> entries) {
        if (snapshot == null || !snapshot.contains("\"" + InputReplacements.KEY + "\"")) return;
        var config = JSON.parseObject(snapshot);
        var rules = InputReplacements.frozen(config);
        for (var input : config.getJSONArray("inputMaterialIds").toJavaList(Long.class)) {
            if (!rules.applies(input)) continue;
            String code = config.getJSONObject(FrozenReplacementLots.ORIGINAL_CODES).getString(input.toString());
            var resolved = evidence.forInput(rules, input, order.getReceiptId() != null);
            for (var part : resolved.materials()) {
                for (var line : part.picks()) {
                    entries.add(new Entry(order, new Material(processId, name, code, line.materialCode(), line.materialName()),
                            new Document(false, line.documentId(), line.itemId(), line.billNo()), line.lotNumber(),
                            line.mappedLotNumber(), line.quantity(), line.unit()));
                }
            }
            for (var line : resolved.supplements()) {
                entries.add(new Entry(order, new Material(processId, name, code, line.materialCode(), line.name()),
                        new Document(true, line.documentId(), line.itemId(), line.billNo()), line.lot(),
                        line.mappedLotNumber(), line.quantity(), null));
            }
        }
    }

    private record Header(boolean supplement, Long id, String bill) {}

    // 数量与批号来自对应工单的证据。单据日期沿用来源表头，补料单位取对应的原分录。
    private Result withDocuments(List<Entry> entries, Period period, Map<String, String> names) {
        Map<Header, LocalDateTime> headers = new HashMap<>();
        var pickIds = new HashSet<Long>();
        var supplyIds = new HashSet<Long>();
        var itemIds = new HashSet<Long>();
        for (var entry : entries) {
            var doc = entry.source();
            if (doc.supplement()) {
                supplyIds.add(doc.header());
                itemIds.add(doc.item());
            } else pickIds.add(doc.header());
        }
        if (!pickIds.isEmpty()) for (var h : pickHeaders.selectBatchIds(pickIds)) {
            headers.put(new Header(false, h.getId(), h.getSourceBillNo()), h.getBillDate());
        }
        Map<Document, String> units = new HashMap<>();
        if (!supplyIds.isEmpty()) {
            for (var h : supplementHeaders.selectBatchIds(supplyIds)) {
                headers.put(new Header(true, h.getId(), h.getSourceBillNo()), h.getBillDate());
            }
            for (var item : supplementItems.selectBatchIds(itemIds)) {
                units.put(new Document(true, item.getProductionReplenishmentListId(), item.getId(),
                        item.getSourceBillNo()), item.getUnitName());
            }
        }
        var dates = new HashMap<Document, LocalDateTime>();
        var details = new ArrayList<Entry>();
        for (var entry : entries) {
            var doc = entry.source();
            dates.put(doc, headers.get(new Header(doc.supplement(), doc.header(), doc.bill())));
            if (!doc.supplement()) details.add(entry);
            else {
                if (!units.containsKey(doc)) throw invalidParamException("补料单 {} 缺少原始分录", doc.bill());
                details.add(new Entry(entry.order(), entry.material(), doc, entry.lot(), entry.number(),
                        entry.quantity(), units.get(doc)));
            }
        }
        return ReplacementStatistics.summarize(details, period, dates, names);
    }
}
