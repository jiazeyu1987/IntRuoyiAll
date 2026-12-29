package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionPickList;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionPickListClient;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionPickListSyncResult;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Service
@Slf4j
@Validated
public class ErpKingdeeProductionPickListServiceImpl
        implements ErpKingdeeProductionPickListService {

    @Resource
    private ErpKingdeeProductionPickListClient productionPickListClient;
    @Resource
    private ErpKingdeeConfigService kingdeeConfigService;
    @Resource
    private ErpKingdeeProductionPickListMapper productionPickListMapper;
    @Resource
    private ErpKingdeeProductionPickListItemMapper productionPickListItemMapper;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    @Override
    public PageResult<ErpProductionPickListRespVO> getPage(
            ErpProductionPickListPageReqVO pageReqVO) {
        PickListFilters filters = splitOrderFilters(pageReqVO);
        List<Long> productionPickListIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getProductionOrderNo())) {
            productionPickListIds = productionPickListItemMapper
                    .selectPickListIdsByProductionOrderNo(pageReqVO.getProductionOrderNo());
            if (CollUtil.isEmpty(productionPickListIds)) {
                return PageResult.empty();
            }
        }
        // Each order condition matches a bill's lines independently; intersect bill IDs,
        // so two order conditions may be satisfied by different lines of the same bill.
        for (PageParam orderFilter : filters.orderFilters()) {
            List<Long> matchedIds = productionPickListItemMapper.selectPickListIdsByOrderFilter(orderFilter);
            if (productionPickListIds == null) {
                productionPickListIds = new ArrayList<>(matchedIds);
            } else {
                productionPickListIds = new ArrayList<>(productionPickListIds);
                productionPickListIds.retainAll(new HashSet<>(matchedIds));
            }
            if (productionPickListIds.isEmpty()) {
                return PageResult.empty();
            }
        }
        PageResult<ErpKingdeeProductionPickListDO> pageResult =
                productionPickListMapper.selectPageByProductionPickListIds(filters.headerRequest(),
                        productionPickListIds);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        List<ErpKingdeeProductionPickListItemDO> itemList =
                productionPickListItemMapper.selectListByPickListIds(
                        convertSet(pageResult.getList(), ErpKingdeeProductionPickListDO::getId));
        Map<Long, List<ErpKingdeeProductionPickListItemDO>> itemMap =
                convertMultiMap(itemList,
                        ErpKingdeeProductionPickListItemDO::getProductionPickListId);
        return BeanUtils.toBean(pageResult, ErpProductionPickListRespVO.class, pickList -> {
            List<ErpProductionPickListRespVO.Item> items = BeanUtils.toBean(
                    itemMap.get(pickList.getId()), ErpProductionPickListRespVO.Item.class);
            pickList.setItems(items);
            pickList.setMaterialNames(joinDistinct(items.stream()
                    .map(ErpProductionPickListRespVO.Item::getMaterialName)
                    .toList()));
            pickList.setProductionOrderNos(joinDistinct(items.stream()
                    .map(ErpProductionPickListRespVO.Item::getProductionOrderNo)
                    .toList()));
        });
    }

    private PickListFilters splitOrderFilters(ErpProductionPickListPageReqVO request) {
        if (StrUtil.isBlank(request.getListFilters())) {
            return new PickListFilters(request, List.of());
        }
        // Validate every condition before querying, including filters following an empty match.
        var fields = new HashMap<>(ErpKingdeeProductionPickListMapper.listFilterFields());
        fields.putAll(ErpKingdeeProductionPickListItemMapper.orderFilterFields());
        ListFilterQueryUtils.wrapper(request, fields);
        var headerConditions = JsonNodeFactory.instance.arrayNode();
        List<PageParam> orderFilters = new ArrayList<>();
        for (var condition : JsonUtils.parseTree(request.getListFilters())) {
            if ("productionOrderNos".equals(condition.get("key").asText())) {
                PageParam filter = new PageParam();
                filter.setListFilters(JsonNodeFactory.instance.arrayNode().add(condition).toString());
                orderFilters.add(filter);
            } else {
                headerConditions.add(condition);
            }
        }
        if (orderFilters.isEmpty()) {
            return new PickListFilters(request, List.of());
        }
        var headerRequest = BeanUtils.toBean(request, ErpProductionPickListPageReqVO.class);
        headerRequest.setListFilters(headerConditions.isEmpty() ? null : headerConditions.toString());
        return new PickListFilters(headerRequest, orderFilters);
    }

    private record PickListFilters(ErpProductionPickListPageReqVO headerRequest,
                                   List<PageParam> orderFilters) { }

    private String joinDistinct(List<String> values) {
        return values.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .collect(Collectors.joining("，"));
    }

    @Override
    public ErpKingdeeProductionPickListSyncResult syncAll(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        ErpKingdeeProductionPickListSyncResult total = new ErpKingdeeProductionPickListSyncResult();
        try {
            productionPickListClient.forEachProductionPickListBatch(properties, windowStart, windowEnd, batch -> {
                ErpKingdeeProductionPickListSyncResult committed = Objects.requireNonNull(
                        syncPickLists(batch, false));
                total.add(committed);
                log.info("生产领料单批次已提交: created={}, updated={}",
                        total.getCreatedCount(), total.getUpdatedCount());
            });
        } catch (RuntimeException failure) {
            throw new IllegalStateException("生产领料单全量同步失败，已提交新增 " + total.getCreatedCount()
                    + " 条、更新 " + total.getUpdatedCount() + " 条；已提交批次保留，失败批次已回滚。原因："
                    + failure.getMessage(), failure);
        }
        return total;
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public ErpKingdeeProductionPickListSyncResult syncAllSkipExisting(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncPickLists(productionPickListClient.fetchProductionPickLists(
                properties, windowStart, windowEnd), true);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public ErpKingdeeProductionPickListSyncResult syncRecentSkipExisting(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncPickLists(productionPickListClient.fetchProductionPickListsModifiedBetween(
                properties, windowStart, windowEnd), true);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public ErpKingdeeProductionPickListSyncResult syncModifiedBetween(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncPickLists(productionPickListClient
                .fetchProductionPickListsModifiedBetween(properties, windowStart, windowEnd), false);
    }

    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpoints;

    @Override
    public ErpKingdeeProductionPickListSyncResult syncCheckpoint(Long runId, LocalDateTime start, LocalDateTime end, boolean recent) {
        var properties = kingdeeConfigService.getEffectiveProperties();
        String source = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                properties.getBaseUrl(), properties.getAcctId(), properties.getUsername(), properties.getLcid(), ErpKingdeeProductionPickList.FORM_ID, start, end));
        var checkpoint = checkpoints.open(runId, cn.hutool.crypto.digest.DigestUtil.sha256Hex(source),
                recent ? "WINDOW_SKIP" : "FULL_UPDATE");
        var total = new ErpKingdeeProductionPickListSyncResult();
        if (!Boolean.TRUE.equals(checkpoint.getExhausted())) {
            productionPickListClient.forEachAfter(properties, start, end, recent,
                    checkpoint.getCursorJson() == null ? 0 : Long.parseLong(checkpoint.getCursorJson()),
                    bill -> total.add(syncPickLists(List.of(bill), recent, true)));
            checkpoints.finish(runId);
        }
        return total;
    }

    private ErpKingdeeProductionPickListSyncResult syncPickLists(
            List<ErpKingdeeProductionPickList> pickLists, boolean skipExisting) {
        return syncPickLists(pickLists, skipExisting, false);
    }

    private ErpKingdeeProductionPickListSyncResult syncPickLists(
            List<ErpKingdeeProductionPickList> pickLists, boolean skipExisting, boolean checkpoint) {
        LocalDateTime now = LocalDateTime.now();
        ErpKingdeeProductionPickListSyncResult result =
                new ErpKingdeeProductionPickListSyncResult();
        for (ErpKingdeeProductionPickList pickList : pickLists) {
            java.util.function.Supplier<ErpKingdeeProductionPickListSyncResult> work =
                    () -> savePickList(pickList, now, skipExisting);
            java.util.function.Function<ErpKingdeeProductionPickListSyncResult, cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult> counts = single -> cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(
                    null, single.getCreatedCount(), single.getUpdatedCount(), single.getSkippedCount(), 0);
            var outcome = checkpoint ? itemExecutor.executeAndAdvance(pickList.getFid(), pickList.getBillNo(), "SAVE", work, counts)
                    : itemExecutor.execute(pickList.getFid(), pickList.getBillNo(), "SAVE", work, counts);
            if (outcome.succeeded()) {
                result.add(outcome.value());
            }
        }
        return result;
    }

    private ErpKingdeeProductionPickListSyncResult savePickList(
            ErpKingdeeProductionPickList pickList, LocalDateTime now, boolean skipExisting) {
        ErpKingdeeProductionPickListSyncResult single = new ErpKingdeeProductionPickListSyncResult();
        ErpKingdeeProductionPickListDO existing =
                productionPickListMapper.selectBySource(
                        ErpKingdeeProductionPickList.FORM_ID, pickList.getFid());
        if (existing == null && productionPickListMapper.hasDeletedSource(ErpKingdeeProductionPickList.FORM_ID, pickList.getFid())) {
            single.addSkipped(pickList.getFid());
            return single;
        }
        if (productionPickListMapper.hasLocalBill(pickList.getBillNo())) {
            throw new ErpKingdeeSyncDataException("与本地新建领料单单号重复，已保留本地单据：" + pickList.getBillNo());
        }
        ErpKingdeeProductionPickListDO record = buildRecord(pickList, now);
        if (skipExisting && existing != null) {
            single.addSkipped(pickList.getFid());
            return single;
        }
        if (existing == null) {
            productionPickListMapper.insert(record);
            single.addCreated();
        } else {
            record.setId(existing.getId());
            productionPickListMapper.updateById(record);
            single.addUpdated();
        }
        upsertItems(record.getId(), pickList, now);
        return single;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int syncByProductionOrderNo(String productionOrderNo) {
        if (StrUtil.isBlank(productionOrderNo)) throw new IllegalArgumentException("生产订单号不能为空");
        var properties = kingdeeConfigService.getEffectiveProperties();
        var bills = productionPickListClient.fetchByProductionOrderNo(properties, productionOrderNo.trim());
        // Use the completion transaction: subsequent source reads see our writes even at REPEATABLE READ.
        // Any import failure aborts completion, rather than skipping a failed bill.
        LocalDateTime now = LocalDateTime.now();
        int written = 0;
        for (var bill : bills) {
            var result = savePickList(bill, now, false);
            written += result.getCreatedCount() + result.getUpdatedCount();
        }
        return written;
    }

    private ErpKingdeeProductionPickListDO buildRecord(
            ErpKingdeeProductionPickList pickList, LocalDateTime now) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        ErpKingdeeProductionPickListDO record = ErpKingdeeProductionPickListDO.builder()
                .sourceFormId(ErpKingdeeProductionPickList.FORM_ID)
                .sourceFid(pickList.getFid())
                .sourceBillNo(pickList.getBillNo())
                .billDate(pickList.getBillDate())
                .documentStatus(pickList.getDocumentStatus())
                .stockOrgNumber(pickList.getStockOrgNumber())
                .stockOrgName(pickList.getStockOrgName())
                .productionOrgNumber(pickList.getProductionOrgNumber())
                .productionOrgName(pickList.getProductionOrgName())
                .ownerNumber(pickList.getOwnerNumber())
                .ownerName(pickList.getOwnerName())
                .departmentNumber(pickList.getDepartmentNumber())
                .departmentName(pickList.getDepartmentName())
                .description(pickList.getDescription())
                .sourceModifyTime(pickList.getSourceModifyTime())
                .lastSyncTime(now)
                .rawPayload(JsonUtils.toJsonString(pickList))
                .build();
        record.setTenantId(tenantId);
        return record;
    }

    private void upsertItems(Long pickListId, ErpKingdeeProductionPickList pickList,
                             LocalDateTime now) {
        productionPickListItemMapper.deleteByProductionPickListId(pickListId);
        List<ErpKingdeeProductionPickListItemDO> records = new ArrayList<>(pickList.getLines().size());
        for (ErpKingdeeProductionPickList.Line line : pickList.getLines()) {
            String sourceLineKey = pickList.getFid() + "|" + line.getEntryId();
            ErpKingdeeProductionPickListItemDO record =
                    buildItemRecord(pickListId, pickList, line, sourceLineKey, now);
            records.add(record);
        }
        if (!records.isEmpty() && !Boolean.TRUE.equals(productionPickListItemMapper.insertBatch(records, 1000))) {
            throw new IllegalStateException("Production pick list item batch insert failed: fid=" + pickList.getFid());
        }
    }

    private ErpKingdeeProductionPickListItemDO buildItemRecord(
            Long pickListId, ErpKingdeeProductionPickList pickList,
            ErpKingdeeProductionPickList.Line line, String sourceLineKey,
            LocalDateTime now) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        ErpKingdeeProductionPickListItemDO record = ErpKingdeeProductionPickListItemDO.builder()
                .productionPickListId(pickListId)
                .sourceFormId(ErpKingdeeProductionPickList.FORM_ID)
                .sourceFid(pickList.getFid())
                .sourceEntryId(line.getEntryId())
                .sourceLineKey(sourceLineKey)
                .sourceBillNo(pickList.getBillNo())
                .materialNumber(line.getMaterialNumber())
                .materialName(line.getMaterialName())
                .materialSpecification(line.getMaterialSpecification())
                .unitName(line.getUnitName())
                .requestedQuantity(line.getRequestedQuantity())
                .actualQuantity(line.getActualQuantity())
                .baseActualQuantity(line.getBaseActualQuantity())
                .warehouseNumber(line.getWarehouseNumber())
                .warehouseName(line.getWarehouseName())
                .stockLocationNumber(line.getStockLocationNumber())
                .stockLocationName(line.getStockLocationName())
                .lotNumber(line.getLotNumber())
                .productionOrderNo(line.getProductionOrderNo())
                .productionOrderLineNo(line.getProductionOrderLineNo())
                .productionMaterialListNo(line.getProductionMaterialListNo())
                .productionMaterialListLineNo(line.getProductionMaterialListLineNo())
                .workshopNumber(line.getWorkshopNumber())
                .workshopName(line.getWorkshopName())
                .stockStatusNumber(line.getStockStatusNumber())
                .stockStatusName(line.getStockStatusName())
                .sourceModifyTime(pickList.getSourceModifyTime())
                .lastSyncTime(now)
                .rawPayload(JsonUtils.toJsonString(line))
                .build();
        record.setTenantId(tenantId);
        return record;
    }


    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public void retryExact(String fid, String code) {
        if (fid == null || fid.isBlank() || code == null || code.isBlank()) throw new IllegalArgumentException("缺少原FID或单号");
        var rows = productionPickListClient.fetchByCode(kingdeeConfigService.getEffectiveProperties(), code);
        if (rows.size()!=1 || !code.equals(rows.get(0).getBillNo()) || !fid.equals(rows.get(0).getFid()))
            throw new IllegalStateException("单号未返回唯一匹配原FID的单据");
        var result = syncPickLists(rows, false);
        if (result.getCreatedCount()+result.getUpdatedCount()+result.getSkippedCount()!=1)
            throw new IllegalStateException("未确认单条单据的同步结果");
    }

    @Override
    public int syncByCode(String code) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        var result = syncPickLists(productionPickListClient.fetchByCode(properties, code), false);
        return result.getCreatedCount() + result.getUpdatedCount();
    }

}
