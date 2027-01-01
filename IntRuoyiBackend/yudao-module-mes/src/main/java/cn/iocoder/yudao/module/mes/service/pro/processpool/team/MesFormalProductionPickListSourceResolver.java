package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;

/** Authoritative source resolver. Only completion may import missing ERP pick lists; lookups remain read-only. */
@Component
public class MesFormalProductionPickListSourceResolver {

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionPickListService pickListSyncService;

    private final MesLocalTestRunSourceGuard localSources;
    private final MesProWorkOrderMapper workOrderMapper;
    private final ErpKingdeeProductionPickListMapper pickListMapper;
    private final ErpKingdeeProductionPickListItemMapper pickListItemMapper;

    public MesFormalProductionPickListSourceResolver(
            MesProWorkOrderMapper workOrderMapper,
            ErpKingdeeProductionPickListMapper pickListMapper,
            ErpKingdeeProductionPickListItemMapper pickListItemMapper,
            MesLocalTestRunSourceGuard localSources) {
        this.localSources = localSources;
        this.workOrderMapper = workOrderMapper;
        this.pickListMapper = pickListMapper;
        this.pickListItemMapper = pickListItemMapper;
    }

    public Resolution resolveSelected(MesProcessPoolActiveOrderDO order) {
        return resolveSelected(order, false);
    }

    public Resolution resolveSelectedForCompletion(MesProcessPoolActiveOrderDO order) {
        return resolveSelected(order, true);
    }

    private Resolution resolveSelected(MesProcessPoolActiveOrderDO order,
                                       boolean syncMissing) {
        var selected = OrderPickSelection.read(order.getPickSelectionJson());
        if (!OrderPickSelection.manual(selected)) return resolve(order.getWorkOrderId(), false, syncMissing);
        return manualResolution(workOrderMapper.selectById(order.getWorkOrderId()), selected);
    }

    private Resolution manualResolution(MesProWorkOrderDO work, OrderPickSelection selected) {
        if (work == null || !Objects.equals(work.getCode(), selected.productionOrderNo())) throw invalid("手工领料工单身份不一致");
        localSources.validate(work, true);
        var source = selected.source();
        return new Resolution(work, work.getCode(), List.of(source), source.hash());
    }

    public record CompletionSources(String productionOrderNo, List<Source> sources, List<MesOrderException> exceptions) {}

    /** 工艺预览使用与完工相同的逐单核验，不进行同步。 */
    public CompletionSources inspectForPreview(MesProWorkOrderDO work) {
        return inspectDocuments(work, false);
    }

    CompletionSources inspectForCompletion(MesProcessPoolActiveOrderDO order, boolean syncMissing) {
        var selected = OrderPickSelection.read(order.getPickSelectionJson());
        var work = workOrderMapper.selectById(order.getWorkOrderId());
        if (work == null || !Objects.equals(work.getId(), order.getWorkOrderId())
                || !Objects.equals(work.getTenantId(), order.getTenantId()) || StrUtil.isBlank(work.getCode())
                || selected != null && !work.getCode().equals(selected.productionOrderNo())) {
            throw invalid("WORK_ORDER_IDENTITY_INVALID:" + order.getWorkOrderId());
        }
        if (OrderPickSelection.manual(selected)) {
            var manual = manualResolution(work, selected);
            return new CompletionSources(manual.productionOrderNo(), manual.sources(), List.of());
        }
        return inspectDocuments(work, syncMissing);
    }

    private CompletionSources inspectDocuments(MesProWorkOrderDO work, boolean syncMissing) {
        boolean localTest = localSources.validate(work, true);
        String number = work.getCode().trim();
        var items = pickListItemMapper.selectListByProductionOrderNo(number);
        if (items.isEmpty() && localTest) throw invalid("LOCAL_TEST_RUN:PICK_ITEMS_REQUIRED");
        var grouped = groupByPickList(number, items);
        if (grouped.isEmpty() && syncMissing) {
            int imported = pickListSyncService.syncByProductionOrderNo(number);
            if (imported == 0) return new CompletionSources(number, List.of(), List.of());
            grouped = groupByPickList(number, pickListItemMapper.selectListByProductionOrderNo(number));
            if (grouped.size() != imported) {
                throw new IllegalStateException("ERP领料同步结果与本地明细不一致：" + number);
            }
        }
        List<Source> sources = new ArrayList<>();
        List<MesOrderException> issues = new ArrayList<>();
        for (var entry : grouped.entrySet()) {
            Long id = entry.getKey();
            var header = completionHeader(work.getTenantId(), id, entry.getValue(), localTest);
            var ordered = orderedItems(number, id, entry.getValue(), localTest);
            if (!localTest && !"C".equalsIgnoreCase(header.getDocumentStatus())) {
                issues.add(new MesOrderException("PICK_LIST_UNAPPROVED",
                        "领料单" + header.getSourceBillNo() + "未审核，不新增绑定"));
            } else if (ordered.stream().anyMatch(item -> StrUtil.isBlank(item.getMaterialNumber()))) {
                issues.add(new MesOrderException("PICK_LIST_MATERIAL_MISSING",
                        "领料单" + header.getSourceBillNo() + "缺少物料编码，不新增绑定"));
            } else {
                sources.add(new Source(header, ordered, snapshotHash(header, ordered)));
            }
        }
        return new CompletionSources(number, List.copyOf(sources), List.copyOf(issues));
    }

    // 即使未审核，也不能把串单、跨租户或测试来源混入当作普通业务提示。
    private ErpKingdeeProductionPickListDO completionHeader(Long tenantId, Long id,
            List<ErpKingdeeProductionPickListItemDO> items, boolean localTest) {
        var header = pickListMapper.selectById(id);
        if (header == null || !id.equals(header.getId()) || !Objects.equals(tenantId, header.getTenantId())
                || StrUtil.isBlank(header.getSourceFid()) || StrUtil.isBlank(header.getSourceBillNo())
                || localTest != MesLocalTestRunSourceGuard.SOURCE.equals(header.getSourceFormId())) {
            throw invalid("FORMAL_PICK_LIST_IDENTITY_INVALID:" + id);
        }
        for (var item : items) {
            if (!Objects.equals(tenantId, item.getTenantId()) || !header.getSourceFid().equals(item.getSourceFid())
                    || !Objects.equals(header.getSourceFormId(), item.getSourceFormId())
                    || item.getSourceBillNo() != null && !header.getSourceBillNo().equals(item.getSourceBillNo())) {
                throw invalid("FORMAL_PICK_LIST_ITEM_IDENTITY_INVALID:" + id);
            }
        }
        if (localTest && !MesLocalTestRunSourceGuard.STATUS.equals(header.getDocumentStatus())) {
            throw invalid("LOCAL_TEST_RUN:PICK_HEADER_MISMATCH");
        }
        return header;
    }

    public Resolution resolve(Long workOrderId) {
        return resolve(workOrderId, false);
    }

    public Resolution preview(Long workOrderId) {
        return resolve(workOrderId, true);
    }

    private Resolution resolve(Long workOrderId, boolean allowEmpty) {
        return resolve(workOrderId, allowEmpty, false);
    }

    private Resolution resolve(Long workOrderId, boolean allowEmpty, boolean syncMissing) {
        MesProWorkOrderDO workOrder = workOrderId == null ? null : workOrderMapper.selectById(workOrderId);
        if (workOrder == null || StrUtil.isBlank(workOrder.getCode())) {
            throw invalid("WORK_ORDER_CODE_REQUIRED:" + workOrderId);
        }
        boolean localTest = localSources.validate(workOrder, true);
        String productionOrderNo = StrUtil.trim(workOrder.getCode());
        List<ErpKingdeeProductionPickListItemDO> discovered =
                pickListItemMapper.selectListByProductionOrderNo(productionOrderNo);
        if (syncMissing && !localTest && (discovered == null || discovered.isEmpty())) {
            int imported = pickListSyncService.syncByProductionOrderNo(productionOrderNo);
            if (imported == 0) {
                throw new ServiceException(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode(),
                        "ERP中未查询到生产订单(" + productionOrderNo + ")对应的领料单，无法继续完工");
            }
            discovered = pickListItemMapper.selectListByProductionOrderNo(productionOrderNo);
        }
        if (allowEmpty && discovered != null && discovered.isEmpty()) return new Resolution(workOrder, productionOrderNo, List.of(), "");
        if (discovered == null || discovered.isEmpty()) {
            throw new ServiceException(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode(),
                    "当前系统缺少生产订单(" + productionOrderNo + ")对应的领料单,请在确保ERP里存在然后在系统里进行同步");
        }
        List<Source> sources = groupByPickList(productionOrderNo, discovered).entrySet().stream()
                .map(entry -> validateSource(productionOrderNo, entry.getKey(), entry.getValue(), localTest))
                .toList();
        String resolutionHash = DigestUtil.sha256Hex(productionOrderNo + "|" + sources.stream()
                .map(Source::hash).collect(Collectors.joining("|")));
        return new Resolution(workOrder, productionOrderNo, sources, resolutionHash);
    }

    private Map<Long, List<ErpKingdeeProductionPickListItemDO>> groupByPickList(
            String productionOrderNo, List<ErpKingdeeProductionPickListItemDO> discovered) {
        if (discovered.stream().anyMatch(item -> item == null || item.getProductionPickListId() == null)) {
            throw invalid("PICK_LIST_ID_REQUIRED:" + productionOrderNo);
        }
        return discovered.stream().collect(Collectors.groupingBy(
                ErpKingdeeProductionPickListItemDO::getProductionPickListId, TreeMap::new, Collectors.toList()));
    }

    private Source validateSource(String productionOrderNo, Long pickListId,
                                  List<ErpKingdeeProductionPickListItemDO> items, boolean localTest) {
        ErpKingdeeProductionPickListDO header = pickListMapper.selectById(pickListId);
        if (header == null || StrUtil.isBlank(header.getSourceFid()) || StrUtil.isBlank(header.getSourceBillNo())
                || !(localTest ? MesLocalTestRunSourceGuard.STATUS.equals(header.getDocumentStatus())
                    && MesLocalTestRunSourceGuard.SOURCE.equals(header.getSourceFormId())
                    : "C".equalsIgnoreCase(header.getDocumentStatus())
                    && !MesLocalTestRunSourceGuard.SOURCE.equals(header.getSourceFormId()))
                || items == null || items.isEmpty()) {
            throw invalid("FORMAL_PICK_LIST_HEADER_OR_STATUS_INVALID:" + pickListId);
        }
        if (items.stream().anyMatch(item -> StrUtil.isBlank(item.getMaterialNumber()))) {
            throw invalid("FORMAL_PICK_LIST_ITEM_INVALID:" + pickListId);
        }
        var ordered = orderedItems(productionOrderNo, pickListId, items, localTest);
        return new Source(header, ordered, snapshotHash(header, ordered));
    }

    private List<ErpKingdeeProductionPickListItemDO> orderedItems(String productionOrderNo, Long pickListId,
            List<ErpKingdeeProductionPickListItemDO> items, boolean localTest) {
        if (items.stream().anyMatch(item -> item.getId() == null
                || !Objects.equals(item.getProductionPickListId(), pickListId)
                || !Objects.equals(StrUtil.trim(item.getProductionOrderNo()), productionOrderNo)
                || StrUtil.isBlank(item.getSourceFid()) || StrUtil.isBlank(item.getSourceEntryId())
                || StrUtil.isBlank(item.getSourceLineKey())
                || !localTest && MesLocalTestRunSourceGuard.SOURCE.equals(item.getSourceFormId()))) {
            throw invalid("FORMAL_PICK_LIST_ITEM_INVALID:" + pickListId);
        }
        List<ErpKingdeeProductionPickListItemDO> ordered = items.stream()
                .sorted(Comparator.comparing(ErpKingdeeProductionPickListItemDO::getSourceEntryId)
                        .thenComparing(ErpKingdeeProductionPickListItemDO::getId)).toList();
        if (ordered.stream().map(ErpKingdeeProductionPickListItemDO::getSourceEntryId)
                .distinct().count() != ordered.size()) {
            throw invalid("FORMAL_PICK_LIST_ITEM_ID_DUPLICATED:" + pickListId);
        }
        return ordered;
    }

    public static String snapshotHash(ErpKingdeeProductionPickListDO header,
                                      List<ErpKingdeeProductionPickListItemDO> items) {
        String seed = normalized(header.getId()) + "|" + normalized(header.getSourceFormId()) + "|"
                + normalized(header.getSourceFid()) + "|" + normalized(header.getSourceBillNo()) + "|"
                + normalized(header.getBillDate()) + "|" + normalized(header.getDocumentStatus()) + "|"
                + normalized(header.getStockOrgNumber()) + "|" + normalized(header.getStockOrgName()) + "|"
                + normalized(header.getProductionOrgNumber()) + "|" + normalized(header.getProductionOrgName()) + "|"
                + normalized(header.getOwnerNumber()) + "|" + normalized(header.getOwnerName()) + "|"
                + normalized(header.getDepartmentNumber()) + "|" + normalized(header.getDepartmentName()) + "|"
                + normalized(header.getDescription()) + "|" + normalized(header.getSourceModifyTime()) + "|"
                + items.stream().map(MesFormalProductionPickListSourceResolver::itemSeed)
                .collect(Collectors.joining("||"));
        return DigestUtil.sha256Hex(seed);
    }

    public static String itemSnapshotHash(ErpKingdeeProductionPickListItemDO item) {
        return DigestUtil.sha256Hex(itemSeed(item));
    }

    private static String itemSeed(ErpKingdeeProductionPickListItemDO item) {
        return String.join("|", normalized(item.getId()), normalized(item.getProductionPickListId()),
                normalized(item.getSourceFormId()), normalized(item.getSourceFid()),
                normalized(item.getSourceEntryId()), normalized(item.getSourceLineKey()),
                normalized(item.getSourceBillNo()), normalized(item.getMaterialNumber()),
                normalized(item.getMaterialName()), normalized(item.getMaterialSpecification()),
                normalized(item.getUnitName()), normalized(item.getRequestedQuantity()),
                normalized(item.getActualQuantity()), normalized(item.getBaseActualQuantity()),
                normalized(item.getWarehouseNumber()), normalized(item.getWarehouseName()),
                normalized(item.getStockLocationNumber()), normalized(item.getStockLocationName()),
                normalized(item.getLotNumber()), normalized(item.getProductionOrderNo()),
                normalized(item.getProductionOrderLineNo()), normalized(item.getProductionMaterialListNo()),
                normalized(item.getProductionMaterialListLineNo()), normalized(item.getWorkshopNumber()),
                normalized(item.getWorkshopName()), normalized(item.getStockStatusNumber()),
                normalized(item.getStockStatusName()), normalized(item.getSourceModifyTime()));
    }

    private static String normalized(Object value) {
        if (value instanceof java.math.BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        return Objects.toString(value, "").trim();
    }

    private MesFormalProductionPickListSourceException invalid(String reason) {
        return new MesFormalProductionPickListSourceException(reason);
    }

    public record Resolution(MesProWorkOrderDO workOrder, String productionOrderNo,
                             List<Source> sources, String hash) {
    }

    public record Source(ErpKingdeeProductionPickListDO header,
                         List<ErpKingdeeProductionPickListItemDO> items, String hash) {
    }
}
