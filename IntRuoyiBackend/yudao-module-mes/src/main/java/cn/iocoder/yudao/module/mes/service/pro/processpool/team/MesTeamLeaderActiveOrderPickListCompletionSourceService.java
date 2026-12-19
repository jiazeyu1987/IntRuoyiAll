package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFormalProductionPickListSourceResolver.Source;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;

/** Freezes every approved formal pick list belonging to the active order's production order. */
@Service
public class MesTeamLeaderActiveOrderPickListCompletionSourceService {

    private final MesFormalProductionPickListSourceResolver sourceResolver;
    private final OrderPickMaterialCatalog materialCatalog;
    private final MesProcessPoolActiveOrderPickListBindingMapper bindingMapper;
    private final MesProcessPoolActiveOrderPickListBindingItemMapper bindingItemMapper;

    public MesTeamLeaderActiveOrderPickListCompletionSourceService(
            MesFormalProductionPickListSourceResolver sourceResolver,
            MesProcessPoolActiveOrderPickListBindingMapper bindingMapper,
            MesProcessPoolActiveOrderPickListBindingItemMapper bindingItemMapper,
            OrderPickMaterialCatalog materialCatalog) {
        this.materialCatalog = materialCatalog;
        this.sourceResolver = sourceResolver;
        this.bindingMapper = bindingMapper;
        this.bindingItemMapper = bindingItemMapper;
    }

    public List<MesOrderException> previewForCompletion(MesProcessPoolActiveOrderDO activeOrder) {
        return planCompletion(activeOrder, false).exceptions();
    }

    public List<MesOrderException> freezeForCompletion(
            MesProcessPoolActiveOrderDO activeOrder, Long actorUserId, String completionIdempotencyKey) {
        if (actorUserId == null || StrUtil.isBlank(completionIdempotencyKey)) {
            throw sourceMissing(activeOrder, "PICK_LIST_COMPLETION_IDENTITY_REQUIRED");
        }
        var plan = planCompletion(activeOrder, true);
        if (!plan.additions().isEmpty()) {
            insertBindings(activeOrder, actorUserId, completionIdempotencyKey, plan.additions());
            var saved = bindingMapper.selectListByActiveOrderId(activeOrder.getId()).stream()
                    .collect(Collectors.toMap(MesProcessPoolActiveOrderPickListBindingDO::getPickListId, b -> b));
            for (Source source : plan.additions()) {
                var binding = saved.get(source.header().getId());
                if (binding == null || !source.hash().equals(binding.getSourceSnapshotHash())) {
                    throw sourceMissing(activeOrder, "PICK_LIST_BINDING_READBACK_FAILED:" + source.header().getId());
                }
                readFrozenItems(activeOrder, plan.productionOrderNo(), binding, source);
            }
        }
        return plan.exceptions();
    }

    private record CompletionPlan(String productionOrderNo, List<Source> additions, List<MesOrderException> exceptions) {}

    private CompletionPlan planCompletion(MesProcessPoolActiveOrderDO order, boolean syncMissing) {
        if (order == null || order.getId() == null || order.getWorkOrderId() == null) {
            throw sourceMissing(order, "ACTIVE_ORDER_IDENTITY_REQUIRED");
        }
        var resolution = sourceResolver.inspectForCompletion(order, syncMissing);
        var sources = resolution.sources().stream().collect(Collectors.toMap(s -> s.header().getId(), s -> s));
        var current = bindingMapper.selectListByActiveOrderId(order.getId());
        List<MesOrderException> issues = new ArrayList<>(resolution.exceptions());
        Set<Long> bound = new HashSet<>();
        Set<String> issued = new HashSet<>();
        for (var binding : current) {
            if (!bound.add(binding.getPickListId())) throw sourceMissing(order, "PICK_LIST_BINDING_DUPLICATED");
            var source = sources.get(binding.getPickListId());
            for (var item : readFrozenItems(order, resolution.productionOrderNo(), binding, source)) {
                if (item.getActualQuantity() != null && item.getActualQuantity().signum() > 0) {
                    issued.add(item.getMaterialNumber().trim());
                }
            }
            if (source != null && !source.hash().equals(binding.getSourceSnapshotHash())) {
                issues.add(new MesOrderException("PICK_LIST_CHANGED", "领料单" + binding.getSourceBillNo() + "已变更，保留原冻结记录"));
            }
        }
        var additions = resolution.sources().stream().filter(s -> !bound.contains(s.header().getId())).toList();
        if (resolution.sources().isEmpty() && issues.isEmpty()) {
            String location = syncMissing ? "ERP" : "本地";
            issues.add(new MesOrderException(bound.isEmpty() ? MesOrderException.PICK_LIST_MISSING : "PICK_LIST_SOURCE_ABSENT",
                    location + "中未查询到生产订单(" + resolution.productionOrderNo() + ")对应的领料单"));
        } else if (bound.isEmpty() && additions.isEmpty()) {
            issues.add(0, new MesOrderException(MesOrderException.PICK_LIST_MISSING,
                    "生产订单(" + resolution.productionOrderNo() + ")无可用领料单绑定"));
        }
        // 已绑定单据仅按冻结行计算，不能用 ERP 后来的变更补料。
        additions.stream().flatMap(s -> s.items().stream())
                .filter(item -> item.getActualQuantity() != null && item.getActualQuantity().signum() > 0)
                .map(item -> item.getMaterialNumber().trim()).forEach(issued::add);
        issues.addAll(materialCatalog.inspectForCompletion(order, resolution.productionOrderNo(), issued));
        return new CompletionPlan(resolution.productionOrderNo(), additions, List.copyOf(issues));
    }

    private List<MesProcessPoolActiveOrderPickListBindingItemDO> readFrozenItems(
            MesProcessPoolActiveOrderDO order, String number, MesProcessPoolActiveOrderPickListBindingDO binding, Source source) {
        if (binding.getId() == null || binding.getPickListId() == null || !"BOUND".equals(binding.getBindingStatus())
                || !Objects.equals(binding.getTenantId(), order.getTenantId())
                || !order.getId().equals(binding.getActiveOrderId()) || !order.getWorkOrderId().equals(binding.getWorkOrderId())
                || StrUtil.isBlank(binding.getSourceSnapshotHash())) {
            throw sourceMissing(order, "PICK_LIST_BINDING_IDENTITY_INVALID");
        }
        var items = bindingItemMapper.selectListByBindingId(binding.getId());
        if (items.isEmpty() || items.stream().anyMatch(item -> item.getId() == null || item.getPickListItemId() == null
                || !Objects.equals(item.getTenantId(), order.getTenantId()) || !binding.getId().equals(item.getBindingId())
                || !number.equals(StrUtil.trim(item.getProductionOrderNo())) || StrUtil.isBlank(item.getMaterialNumber())
                || StrUtil.isBlank(item.getItemSnapshotHash()))) {
            throw sourceMissing(order, "PICK_LIST_BINDING_ITEMS_INVALID:" + binding.getId());
        }
        if (source != null && source.hash().equals(binding.getSourceSnapshotHash())) {
            validateFrozenItems(order, source, items);
        }
        return items;
    }

    public List<MesProcessPoolActiveOrderPickListBindingDO> freezeAll(
            MesProcessPoolActiveOrderDO activeOrder, Long actorUserId, String completionIdempotencyKey) {
        if (activeOrder == null || activeOrder.getWorkOrderId() == null) {
            throw sourceMissing(activeOrder, "WORK_ORDER_ID_REQUIRED");
        }
        final MesFormalProductionPickListSourceResolver.Resolution resolution;
        try {
            resolution = sourceResolver.resolveSelectedForCompletion(activeOrder);
        } catch (MesFormalProductionPickListSourceException exception) {
            throw sourceMissing(activeOrder, exception.getMessage());
        }
        List<MesFormalProductionPickListSourceResolver.Source> sources = resolution.sources();
        List<MesProcessPoolActiveOrderPickListBindingDO> existing = bindingMapper
                .selectListByActiveOrderId(activeOrder.getId());
        List<MesProcessPoolActiveOrderPickListBindingDO> current = existing == null ? List.of() : List.copyOf(existing);
        validateExistingSet(activeOrder, sources, current, false);
        Map<Long, MesProcessPoolActiveOrderPickListBindingDO> existingByPickListId = current.stream()
                .collect(Collectors.toMap(MesProcessPoolActiveOrderPickListBindingDO::getPickListId,
                        binding -> binding));
        materialCatalog.validateGroupedIssues(activeOrder, () -> {
            // 已绑定的单据以原冻结明细为准，不能用变更后的 ERP 行替换或补足本单分组。
            var issued = sources.stream().filter(source -> !existingByPickListId.containsKey(source.header().getId()))
                    .flatMap(source -> source.items().stream())
                    .filter(item -> item.getActualQuantity() != null && item.getActualQuantity().signum() > 0)
                    .map(item -> item.getMaterialNumber().trim()).collect(Collectors.toCollection(java.util.HashSet::new));
            for (var binding : current) {
                for (var item : bindingItemMapper.selectListByBindingId(binding.getId())) {
                    if (item.getActualQuantity() != null && item.getActualQuantity().signum() > 0) {
                        issued.add(item.getMaterialNumber().trim());
                    }
                }
            }
            return issued;
        });
        insertBindings(activeOrder, actorUserId, completionIdempotencyKey, sources.stream()
                .filter(source -> !existingByPickListId.containsKey(source.header().getId())).toList());
        List<MesProcessPoolActiveOrderPickListBindingDO> completed = bindingMapper
                .selectListByActiveOrderId(activeOrder.getId());
        validateExistingSet(activeOrder, sources, completed == null ? List.of() : completed, true);
        return List.copyOf(completed);
    }

    private void insertBindings(MesProcessPoolActiveOrderDO activeOrder, Long actorUserId,
                                String completionIdempotencyKey, List<Source> sources) {
        LocalDateTime boundAt = LocalDateTime.now();
        for (Source source : sources) {
            MesProcessPoolActiveOrderPickListBindingDO binding = MesProcessPoolActiveOrderPickListBindingDO.builder()
                    .id(IdUtil.getSnowflakeNextId()).activeOrderId(activeOrder.getId())
                    .workOrderId(activeOrder.getWorkOrderId()).pickListId(source.header().getId())
                    .sourceFid(source.header().getSourceFid()).sourceBillNo(source.header().getSourceBillNo())
                    .sourceDocumentStatus(source.header().getDocumentStatus())
                    .sourceModifyTime(source.header().getSourceModifyTime()).sourceSnapshotHash(source.hash())
                    .bindingStatus("BOUND").boundBy(actorUserId).boundAt(boundAt)
                    .idempotencyKey(completionIdempotencyKey + ":PICK_LIST:" + source.header().getId())
                    .requestPayloadHash(DigestUtil.sha256Hex(activeOrder.getId() + "|" + source.hash()))
                    .bindingVersion(1).build();
            if (bindingMapper.insert(binding) != 1) {
                throw sourceMissing(activeOrder, "PICK_LIST_BINDING_INSERT_FAILED");
            }
            for (ErpKingdeeProductionPickListItemDO item : source.items()) {
                if (bindingItemMapper.insert(toBindingItem(binding.getId(), item)) != 1) {
                    throw sourceMissing(activeOrder, "PICK_LIST_BINDING_ITEM_INSERT_FAILED");
                }
            }
        }
    }

    private void validateExistingSet(MesProcessPoolActiveOrderDO activeOrder,
                                     List<MesFormalProductionPickListSourceResolver.Source> sources,
                                     List<MesProcessPoolActiveOrderPickListBindingDO> existing,
                                     boolean requireComplete) {
        Map<Long, MesFormalProductionPickListSourceResolver.Source> expected = sources.stream()
                .collect(Collectors.toMap(source -> source.header().getId(), source -> source));
        Map<Long, MesProcessPoolActiveOrderPickListBindingDO> actual = existing.stream().collect(
                Collectors.toMap(MesProcessPoolActiveOrderPickListBindingDO::getPickListId, binding -> binding));
        if (requireComplete && !actual.keySet().containsAll(expected.keySet())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT,
                    activeOrder.getId(), "PICK_LIST_SOURCE_SET_CHANGED");
        }
        for (Map.Entry<Long, MesProcessPoolActiveOrderPickListBindingDO> actualEntry : actual.entrySet()) {
            MesFormalProductionPickListSourceResolver.Source source = expected.get(actualEntry.getKey());
            MesProcessPoolActiveOrderPickListBindingDO binding = actualEntry.getValue();
            // Keep earlier frozen evidence. ERP changes are recorded on active-order traces, not a completion gate.
            if (source == null || !Objects.equals(binding.getSourceSnapshotHash(), source.hash())) {
                continue;
            }
            List<MesProcessPoolActiveOrderPickListBindingItemDO> frozenItems = bindingItemMapper.selectListByBindingId(binding.getId());
            validateFrozenItems(activeOrder, source, frozenItems);
        }
    }

    private void validateFrozenItems(MesProcessPoolActiveOrderDO activeOrder, Source source,
                                     List<MesProcessPoolActiveOrderPickListBindingItemDO> frozenItems) {
        if (frozenItems == null || frozenItems.size() != source.items().size()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT,
                    activeOrder.getId(), "PICK_LIST_SOURCE_CHANGED:" + source.header().getId());
        }
        Map<Long, MesProcessPoolActiveOrderPickListBindingItemDO> frozenBySourceId = frozenItems.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(MesProcessPoolActiveOrderPickListBindingItemDO::getPickListItemId,
                        item -> item, (left, right) -> {
                            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT,
                                    activeOrder.getId(), "PICK_LIST_FROZEN_ITEM_DUPLICATED:" + source.header().getId());
                        }));
        if (frozenBySourceId.size() != source.items().size()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT,
                    activeOrder.getId(), "PICK_LIST_FROZEN_ITEM_SET_CHANGED:" + source.header().getId());
        }
        for (ErpKingdeeProductionPickListItemDO sourceItem : source.items()) {
            MesProcessPoolActiveOrderPickListBindingItemDO frozen = frozenBySourceId.get(sourceItem.getId());
            if (!sameFrozenItem(frozen, sourceItem)) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_IDEMPOTENCY_CONFLICT,
                        activeOrder.getId(), "PICK_LIST_FROZEN_ITEM_CHANGED:" + sourceItem.getId());
            }
        }
    }

    private MesProcessPoolActiveOrderPickListBindingItemDO toBindingItem(Long bindingId,
                                                                          ErpKingdeeProductionPickListItemDO item) {
        return MesProcessPoolActiveOrderPickListBindingItemDO.builder()
                .id(IdUtil.getSnowflakeNextId()).bindingId(bindingId).pickListItemId(item.getId())
                .sourceEntryId(item.getSourceEntryId()).sourceLineKey(item.getSourceLineKey())
                .materialNumber(item.getMaterialNumber()).materialName(item.getMaterialName())
                .materialSpecification(item.getMaterialSpecification()).unitName(item.getUnitName())
                .requestedQuantity(item.getRequestedQuantity()).actualQuantity(item.getActualQuantity())
                .baseActualQuantity(item.getBaseActualQuantity()).lotNumber(item.getLotNumber())
                .productionOrderNo(item.getProductionOrderNo()).productionOrderLineNo(item.getProductionOrderLineNo())
                .sourceModifyTime(item.getSourceModifyTime())
                .itemSnapshotHash(MesFormalProductionPickListSourceResolver.itemSnapshotHash(item))
                .build();
    }

    private static boolean sameFrozenItem(MesProcessPoolActiveOrderPickListBindingItemDO frozen,
                                          ErpKingdeeProductionPickListItemDO source) {
        return frozen != null && Objects.equals(frozen.getPickListItemId(), source.getId())
                && Objects.equals(frozen.getSourceEntryId(), source.getSourceEntryId())
                && Objects.equals(frozen.getSourceLineKey(), source.getSourceLineKey())
                && Objects.equals(frozen.getMaterialNumber(), source.getMaterialNumber())
                && Objects.equals(frozen.getMaterialName(), source.getMaterialName())
                && Objects.equals(frozen.getMaterialSpecification(), source.getMaterialSpecification())
                && Objects.equals(frozen.getUnitName(), source.getUnitName())
                && sameDecimal(frozen.getRequestedQuantity(), source.getRequestedQuantity())
                && sameDecimal(frozen.getActualQuantity(), source.getActualQuantity())
                && sameDecimal(frozen.getBaseActualQuantity(), source.getBaseActualQuantity())
                && Objects.equals(frozen.getLotNumber(), source.getLotNumber())
                && Objects.equals(frozen.getProductionOrderNo(), source.getProductionOrderNo())
                && Objects.equals(frozen.getProductionOrderLineNo(), source.getProductionOrderLineNo())
                && Objects.equals(frozen.getSourceModifyTime(), source.getSourceModifyTime())
                && Objects.equals(frozen.getItemSnapshotHash(),
                MesFormalProductionPickListSourceResolver.itemSnapshotHash(source));
    }

    private static boolean sameDecimal(java.math.BigDecimal left, java.math.BigDecimal right) {
        return left == null ? right == null : right != null && left.compareTo(right) == 0;
    }

    private RuntimeException sourceMissing(MesProcessPoolActiveOrderDO activeOrder, String reason) {
        return exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                activeOrder == null ? null : activeOrder.getId(), reason);
    }

}
