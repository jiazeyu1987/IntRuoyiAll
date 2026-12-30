package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionReplenishmentListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionReplenishmentListRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionReplenishmentList;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionReplenishmentListClient;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionReplenishmentListSyncResult;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Service
@Validated
public class ErpKingdeeProductionReplenishmentListServiceImpl
        implements ErpKingdeeProductionReplenishmentListService {

    @Resource
    private ErpKingdeeProductionReplenishmentListClient productionReplenishmentListClient;
    @Resource
    private ErpKingdeeConfigService kingdeeConfigService;
    @Resource
    private ErpKingdeeProductionReplenishmentListMapper productionReplenishmentListMapper;
    @Resource
    private ErpKingdeeProductionReplenishmentListItemMapper productionReplenishmentListItemMapper;

    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    @Override
    public PageResult<ErpProductionReplenishmentListRespVO> getPage(
            ErpProductionReplenishmentListPageReqVO pageReqVO) {
        List<Long> productionReplenishmentListIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getProductionOrderNo())) {
            productionReplenishmentListIds = productionReplenishmentListItemMapper
                    .selectReplenishmentListIdsByProductionOrderNo(pageReqVO.getProductionOrderNo());
            if (CollUtil.isEmpty(productionReplenishmentListIds)) {
                return PageResult.empty();
            }
        }
        PageResult<ErpKingdeeProductionReplenishmentListDO> pageResult =
                productionReplenishmentListMapper.selectPageByProductionReplenishmentListIds(pageReqVO,
                        productionReplenishmentListIds);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        List<ErpKingdeeProductionReplenishmentListItemDO> itemList =
                productionReplenishmentListItemMapper.selectListByReplenishmentListIds(
                        convertSet(pageResult.getList(), ErpKingdeeProductionReplenishmentListDO::getId));
        Map<Long, List<ErpKingdeeProductionReplenishmentListItemDO>> itemMap =
                convertMultiMap(itemList,
                        ErpKingdeeProductionReplenishmentListItemDO::getProductionReplenishmentListId);
        return BeanUtils.toBean(pageResult, ErpProductionReplenishmentListRespVO.class, replenishmentList -> {
            List<ErpProductionReplenishmentListRespVO.Item> items = BeanUtils.toBean(
                    itemMap.get(replenishmentList.getId()), ErpProductionReplenishmentListRespVO.Item.class);
            replenishmentList.setItems(items);
            replenishmentList.setMaterialNames(joinDistinct(items.stream()
                    .map(ErpProductionReplenishmentListRespVO.Item::getMaterialName)
                    .toList()));
            replenishmentList.setProductionOrderNos(joinDistinct(items.stream()
                    .map(ErpProductionReplenishmentListRespVO.Item::getProductionOrderNo)
                    .toList()));
        });
    }

    private String joinDistinct(List<String> values) {
        return values.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .collect(Collectors.joining("，"));
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public ErpKingdeeProductionReplenishmentListSyncResult syncAll(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncReplenishmentLists(productionReplenishmentListClient.fetchProductionReplenishmentLists(
                properties, windowStart, windowEnd), false);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public ErpKingdeeProductionReplenishmentListSyncResult syncAllSkipExisting(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncReplenishmentLists(productionReplenishmentListClient.fetchProductionReplenishmentLists(
                properties, windowStart, windowEnd), true);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public ErpKingdeeProductionReplenishmentListSyncResult syncRecentSkipExisting(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncReplenishmentLists(productionReplenishmentListClient.fetchProductionReplenishmentListsModifiedBetween(
                properties, windowStart, windowEnd), true);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public ErpKingdeeProductionReplenishmentListSyncResult syncModifiedBetween(
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncReplenishmentLists(productionReplenishmentListClient
                .fetchProductionReplenishmentListsModifiedBetween(properties, windowStart, windowEnd), false);
    }

    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpoints;

    @Override
    public ErpKingdeeProductionReplenishmentListSyncResult syncCheckpoint(Long runId, LocalDateTime start, LocalDateTime end, boolean recent) {
        var properties = kingdeeConfigService.getEffectiveProperties();
        String source = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                properties.getBaseUrl(), properties.getAcctId(), properties.getUsername(), properties.getLcid(), ErpKingdeeProductionReplenishmentList.FORM_ID, start, end));
        var checkpoint = checkpoints.open(runId, cn.hutool.crypto.digest.DigestUtil.sha256Hex(source),
                recent ? "WINDOW_SKIP" : "FULL_UPDATE");
        var total = new ErpKingdeeProductionReplenishmentListSyncResult();
        if (!Boolean.TRUE.equals(checkpoint.getExhausted())) {
            productionReplenishmentListClient.forEachAfter(properties, start, end, recent,
                    checkpoint.getCursorJson() == null ? 0 : Long.parseLong(checkpoint.getCursorJson()),
                    bill -> total.add(syncReplenishmentLists(List.of(bill), recent, true)));
            checkpoints.finish(runId);
        }
        return total;
    }

    private ErpKingdeeProductionReplenishmentListSyncResult syncReplenishmentLists(
            List<ErpKingdeeProductionReplenishmentList> replenishmentLists, boolean skipExisting) {
        return syncReplenishmentLists(replenishmentLists, skipExisting, false);
    }

    private ErpKingdeeProductionReplenishmentListSyncResult syncReplenishmentLists(
            List<ErpKingdeeProductionReplenishmentList> replenishmentLists, boolean skipExisting, boolean checkpoint) {
        LocalDateTime now = LocalDateTime.now();
        ErpKingdeeProductionReplenishmentListSyncResult result =
                new ErpKingdeeProductionReplenishmentListSyncResult();
        for (ErpKingdeeProductionReplenishmentList replenishmentList : replenishmentLists) {
            java.util.function.Supplier<ErpKingdeeProductionReplenishmentListSyncResult> work = () -> {
                ErpKingdeeProductionReplenishmentListSyncResult single = new ErpKingdeeProductionReplenishmentListSyncResult();
            ErpKingdeeProductionReplenishmentListDO existing =
                    productionReplenishmentListMapper.selectBySource(
                            ErpKingdeeProductionReplenishmentList.FORM_ID, replenishmentList.getFid());
            if (existing == null && productionReplenishmentListMapper.hasDeletedSource(ErpKingdeeProductionReplenishmentList.FORM_ID, replenishmentList.getFid())) {
                single.addSkipped(replenishmentList.getFid());
                return single;
            }
            if (productionReplenishmentListMapper.hasLocalBill(replenishmentList.getBillNo())) {
                throw new ErpKingdeeSyncDataException("与本地新建补料单单号重复，已保留本地单据：" + replenishmentList.getBillNo());
            }
            ErpKingdeeProductionReplenishmentListDO record = buildRecord(replenishmentList, now);
            if (skipExisting && existing != null) {
                single.addSkipped(replenishmentList.getFid());
                return single;
            }
            if (existing == null) {
                productionReplenishmentListMapper.insert(record);
                single.addCreated();
            } else {
                record.setId(existing.getId());
                productionReplenishmentListMapper.updateById(record);
                single.addUpdated();
            }
            upsertItems(record.getId(), replenishmentList, now);
                return single;
            };
            java.util.function.Function<ErpKingdeeProductionReplenishmentListSyncResult, cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult> counts = single -> cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(
                    null, single.getCreatedCount(), single.getUpdatedCount(), single.getSkippedCount(), 0);
            var outcome = checkpoint ? itemExecutor.executeAndAdvance(replenishmentList.getFid(), replenishmentList.getBillNo(), "SAVE", work, counts)
                    : itemExecutor.execute(replenishmentList.getFid(), replenishmentList.getBillNo(), "SAVE", work, counts);
            if (outcome.succeeded()) {
                result.add(outcome.value());
            }
        }
        return result;
    }

    private ErpKingdeeProductionReplenishmentListDO buildRecord(
            ErpKingdeeProductionReplenishmentList replenishmentList, LocalDateTime now) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        ErpKingdeeProductionReplenishmentListDO record = ErpKingdeeProductionReplenishmentListDO.builder()
                .sourceFormId(ErpKingdeeProductionReplenishmentList.FORM_ID)
                .sourceFid(replenishmentList.getFid())
                .sourceBillNo(replenishmentList.getBillNo())
                .billDate(replenishmentList.getBillDate())
                .documentStatus(replenishmentList.getDocumentStatus())
                .stockOrgNumber(replenishmentList.getStockOrgNumber())
                .stockOrgName(replenishmentList.getStockOrgName())
                .productionOrgNumber(replenishmentList.getProductionOrgNumber())
                .productionOrgName(replenishmentList.getProductionOrgName())
                .ownerNumber(replenishmentList.getOwnerNumber())
                .ownerName(replenishmentList.getOwnerName())
                .departmentNumber(replenishmentList.getDepartmentNumber())
                .departmentName(replenishmentList.getDepartmentName())
                .description(replenishmentList.getDescription())
                .sourceModifyTime(replenishmentList.getSourceModifyTime())
                .lastSyncTime(now)
                .rawPayload(JsonUtils.toJsonString(replenishmentList))
                .build();
        record.setTenantId(tenantId);
        return record;
    }

    private void upsertItems(Long replenishmentListId, ErpKingdeeProductionReplenishmentList replenishmentList,
                             LocalDateTime now) {
        productionReplenishmentListItemMapper.deleteByProductionReplenishmentListId(replenishmentListId);
        for (ErpKingdeeProductionReplenishmentList.Line line : replenishmentList.getLines()) {
            String sourceLineKey = replenishmentList.getFid() + "|" + line.getEntryId();
            ErpKingdeeProductionReplenishmentListItemDO record =
                    buildItemRecord(replenishmentListId, replenishmentList, line, sourceLineKey, now);
            productionReplenishmentListItemMapper.insert(record);
        }
    }

    private ErpKingdeeProductionReplenishmentListItemDO buildItemRecord(
            Long replenishmentListId, ErpKingdeeProductionReplenishmentList replenishmentList,
            ErpKingdeeProductionReplenishmentList.Line line, String sourceLineKey,
            LocalDateTime now) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        ErpKingdeeProductionReplenishmentListItemDO record = ErpKingdeeProductionReplenishmentListItemDO.builder()
                .productionReplenishmentListId(replenishmentListId)
                .sourceFormId(ErpKingdeeProductionReplenishmentList.FORM_ID)
                .sourceFid(replenishmentList.getFid())
                .sourceEntryId(line.getEntryId())
                .sourceLineKey(sourceLineKey)
                .sourceBillNo(replenishmentList.getBillNo())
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
                .sourceModifyTime(replenishmentList.getSourceModifyTime())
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
        var rows = productionReplenishmentListClient.fetchByCode(kingdeeConfigService.getEffectiveProperties(), code);
        if (rows.size()!=1 || !code.equals(rows.get(0).getBillNo()) || !fid.equals(rows.get(0).getFid()))
            throw new IllegalStateException("单号未返回唯一匹配原FID的单据");
        var result = syncReplenishmentLists(rows, false);
        if (result.getCreatedCount()+result.getUpdatedCount()+result.getSkippedCount()!=1)
            throw new IllegalStateException("未确认单条单据的同步结果");
    }

    @Override
    public int syncByCode(String code) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        var result = syncReplenishmentLists(productionReplenishmentListClient.fetchByCode(properties, code), false);
        return result.getCreatedCount() + result.getUpdatedCount();
    }

}
