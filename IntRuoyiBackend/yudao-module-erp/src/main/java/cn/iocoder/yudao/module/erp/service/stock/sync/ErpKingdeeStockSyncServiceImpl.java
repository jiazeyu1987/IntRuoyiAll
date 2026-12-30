package cn.iocoder.yudao.module.erp.service.stock.sync;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpKingdeeWarehouseSyncRecordDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductCategoryMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductUnitMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpKingdeeWarehouseSyncRecordMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpWarehouseMapper;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID;

@Service
@Validated
@RequiredArgsConstructor
public class ErpKingdeeStockSyncServiceImpl implements ErpKingdeeStockSyncService {

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    private static final String DEFAULT_CATEGORY_CODE = "KINGDEE_STOCK_PRODUCT";
    private static final String DEFAULT_CATEGORY_NAME = "Kingdee Imported Stock Product";

    private final ErpKingdeeInventoryClient inventoryClient;
    private final ErpKingdeeConfigService kingdeeConfigService;
    private final ErpStockMapper stockMapper;
    private final ErpWarehouseMapper warehouseMapper;
    private final ErpKingdeeWarehouseSyncRecordMapper warehouseSyncRecordMapper;
    private final ErpProductMapper productMapper;
    private final ErpProductCategoryMapper productCategoryMapper;
    private final ErpProductUnitMapper productUnitMapper;

    @Override
    public ErpKingdeeStockSyncResult syncStocks() {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateBaseConfig();
        List<ErpKingdeeInventoryRow> rows = inventoryClient.fetchInventoryRows(kingdeeProperties);
        ErpKingdeeStockSyncResult result = syncRows(rows, false);
        if (itemExecutor.hasFailures() || rows.stream().anyMatch(row -> row.getSourceReadFailure() != null)) return result;
        var cleanupOutcome = itemExecutor.execute("cleanup", "cleanup", "STOCK_CLEANUP", () -> {
        int cleared = 0;
        // A complete source snapshot also clears stock groups removed at the source.
        // Restrict this to warehouses explicitly bound to ERP; local warehouses stay local.
        java.util.Set<Long> sourceWarehouses = warehouseSyncRecordMapper.selectList().stream()
                .map(ErpKingdeeWarehouseSyncRecordDO::getWarehouseId).collect(java.util.stream.Collectors.toSet());
        java.util.Set<String> sourceGroups = rows.stream().map(row -> row.getStockOrgNumber() + "|"
                + row.getWarehouseNumber() + "|" + row.getMaterialNumber()).collect(java.util.stream.Collectors.toSet());
        java.util.Map<Long, ErpKingdeeWarehouseSyncRecordDO> warehouseSources = new java.util.HashMap<>();
        warehouseSyncRecordMapper.selectList().forEach(row -> warehouseSources.put(row.getWarehouseId(), row));
        if (!sourceWarehouses.isEmpty()) {
            java.util.List<ErpStockDO> current = stockMapper.selectList(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<ErpStockDO>()
                    .in(ErpStockDO::getWarehouseId, sourceWarehouses));
            java.util.Map<Long, ErpProductDO> products = new java.util.HashMap<>();
            if (!current.isEmpty()) productMapper.selectBatchIds(current.stream().map(ErpStockDO::getProductId).toList())
                    .forEach(product -> products.put(product.getId(), product));
            var manualIds = stockMapper.manualStockIds(null);
            for (ErpStockDO stock : current) {
                if (manualIds.contains(stock.getId())) continue;
                ErpProductDO product = products.get(stock.getProductId());
                if (product == null) throw new IllegalStateException("ERP库存引用无效物料: " + stock.getProductId());
                ErpKingdeeWarehouseSyncRecordDO warehouse = warehouseSources.get(stock.getWarehouseId());
                String key = warehouse.getSourceStockOrgNumber() + "|" + warehouse.getSourceWarehouseNumber() + "|" + product.getBarCode();
                if (!sourceGroups.contains(key) && stock.getCount().signum() != 0) {
                    if (stockMapper.updateById(new ErpStockDO().setId(stock.getId()).setCount(BigDecimal.ZERO)) != 1)
                        throw new IllegalStateException("ERP库存清零失败: " + stock.getId());
                    cleared++;
                }
            }
        }
        return cleared;
        }, value -> cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 0, value, 0, 0));
        if (cleanupOutcome.succeeded()) result.setUpdatedCount(result.getUpdatedCount() + cleanupOutcome.value());
        return result;
    }

    @Override
    public ErpKingdeeStockSyncResult syncStocksFullSkipExisting() {
        return syncStocksFullSkipExisting(null, null);
    }

    @Override
    public ErpKingdeeStockSyncResult syncStocksFullSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateBaseConfig();
        List<ErpKingdeeInventoryRow> rows = (windowStart == null ? inventoryClient.fetchInventoryRows(kingdeeProperties)
                : inventoryClient.fetchInventoryRowsModifiedBetween(kingdeeProperties, windowStart, windowEnd));
        return syncRows(windowStart == null ? rows : fetchGroupSnapshots(kingdeeProperties, rows), true);
    }

    @Override
    public List<ErpKingdeeInventoryRow> readChangedSnapshot(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        return inventoryClient.fetchChangedInventorySnapshot(kingdeeProperties, windowStart, windowEnd);
    }

    @Override
    public ErpKingdeeStockSyncResult syncStockSnapshot(List<ErpKingdeeInventoryRow> rows) {
        return syncRows(rows, false);
    }

    private List<ErpKingdeeInventoryRow> fetchGroupSnapshots(ErpKingdeeProperties kingdeeProperties,
                                                            List<ErpKingdeeInventoryRow> rows) {
        Map<List<String>, ErpKingdeeInventoryRow> groups = new LinkedHashMap<>();
        for (ErpKingdeeInventoryRow row : rows) {
            var key = List.of(row.getMaterialNumber(), row.getStockOrgNumber(), row.getWarehouseNumber());
            if (row.getSourceReadFailure() != null) groups.put(key, row);
            else groups.putIfAbsent(key, row);
        }
        List<ErpKingdeeInventoryRow> snapshots = new ArrayList<>();
        for (ErpKingdeeInventoryRow group : groups.values()) {
            if (group.getSourceReadFailure() != null) {
                snapshots.add(group);
                continue;
            }
            List<ErpKingdeeInventoryRow> snapshot = inventoryClient.fetchInventoryGroup(kingdeeProperties,
                    group.getMaterialNumber(), group.getStockOrgNumber(), group.getWarehouseNumber());
            if (snapshot.isEmpty()) {
                // 已删除最后一个库存维度时，该仓库物料的完整查询结果为零。
                group.setQuantity(BigDecimal.ZERO);
                snapshots.add(group);
            } else {
                snapshots.addAll(snapshot);
            }
        }
        return snapshots;
    }

    private ErpKingdeeStockSyncResult syncRows(List<ErpKingdeeInventoryRow> rows, boolean skipExisting) {
        Map<String, List<ErpKingdeeInventoryRow>> groups = new LinkedHashMap<>();
        for (ErpKingdeeInventoryRow row : rows) {
            String key = row.getStockOrgNumber() + "|" + row.getWarehouseNumber() + "|" + row.getMaterialNumber();
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row);
        }
        ErpKingdeeStockSyncResult result = new ErpKingdeeStockSyncResult();
        for (var entry : groups.entrySet()) {
            // readRow already persisted the precise source-member failure; do not count it twice.
            if (entry.getValue().stream().anyMatch(row -> row.getSourceReadFailure() != null)) continue;
            var outcome = itemExecutor.execute(entry.getKey(), entry.getKey(), "STOCK_GROUP", () -> {
                return writeStockGroup(entry.getKey(), entry.getValue(), skipExisting);
            }, value -> cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null,
                    value.getCreatedCount(), value.getUpdatedCount(), value.getSkippedCount(), 0));
            if (outcome.succeeded()) {
                var value = outcome.value();
                result.setCreatedCount(result.getCreatedCount() + value.getCreatedCount());
                result.setUpdatedCount(result.getUpdatedCount() + value.getUpdatedCount());
                result.setSkippedCount(result.getSkippedCount() + value.getSkippedCount());
                result.setSyncedCount(result.getSyncedCount() + 1);
            }
        }
        return result;
    }

    private ErpKingdeeStockSyncResult writeStockGroup(String key, List<ErpKingdeeInventoryRow> members, boolean skipExisting) {
                ErpKingdeeInventoryRow first = members.get(0);
                BigDecimal quantity = BigDecimal.ZERO;
                for (ErpKingdeeInventoryRow row : members) {
                    if (row.getSourceReadFailure() != null || row.getQuantity() == null || !java.util.Objects.equals(first.getUnitName(), row.getUnitName()))
                        throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("Invalid inventory group quantity or unit");
                    quantity = quantity.add(row.getQuantity());
                }
                Long productId = prepareProductIds(Map.of(first.getMaterialNumber(), first)).get(first.getMaterialNumber());
                Long warehouseId = ensureWarehouse(first);
                ErpKingdeeStockSyncResult committed = new ErpKingdeeStockSyncResult();
                upsertStocks(Map.of(key, new ErpStockDO().setProductId(productId)
                        .setWarehouseId(warehouseId).setCount(quantity)), skipExisting, committed);
                committed.setSyncedCount(1);
                return committed;
    }

    @jakarta.annotation.Resource private StockWindowSnapshot snapshot;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpoints;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListService inventoryDetails;

    @Override
    public ErpKingdeeStockSyncResult syncWindowCheckpoint(Long runId, LocalDateTime start, LocalDateTime end) {
        java.util.Objects.requireNonNull(start);
        var props = kingdeeConfigService.getEffectiveProperties();
        props.validateBaseConfig();
        var source = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                props.getBaseUrl(), props.getAcctId(), props.getUsername(), props.getLcid(), ErpKingdeeInventoryRow.FORM_ID, start, end));
        var checkpoint = checkpoints.open(runId, cn.hutool.crypto.digest.DigestUtil.sha256Hex(source), "WINDOW_SKIP");
        var total = new ErpKingdeeStockSyncResult();
        if (Boolean.TRUE.equals(checkpoint.getExhausted())) return total;
        int cursor = checkpoint.getCursorJson() == null ? 0 : Integer.parseInt(checkpoint.getCursorJson());
        Integer size = snapshot.size(runId);
        if (size == null) {
            if (cursor != 0) throw new IllegalStateException("Missing committed inventory snapshot");
            var affected = inventoryClient.fetchInventoryRowsModifiedBetweenForSnapshot(props, start, end);
            var groups = new java.util.TreeMap<String, ErpKingdeeInventoryRow>();
            for (var row : affected) {
                var key = stockKey(row);
                if (row.getSourceReadFailure() != null) groups.put(key, row); else groups.putIfAbsent(key, row);
            }
            List<List<ErpKingdeeInventoryRow>> fixed = new ArrayList<>();
            for (var entry : groups.entrySet()) {
                var row = entry.getValue();
                if (row.getSourceReadFailure() != null) { fixed.add(List.of(row)); continue; }
                var rows = inventoryClient.fetchInventoryGroupForSnapshot(props, row.getMaterialNumber(), row.getStockOrgNumber(), row.getWarehouseNumber());
                if (rows.stream().anyMatch(member -> !entry.getKey().equals(stockKey(member))))
                    throw new IllegalStateException("Inventory group response identity changed");
                if (rows.isEmpty()) { row.setQuantity(BigDecimal.ZERO); fixed.add(List.of(row)); }
                else fixed.add(rows);
            }
            snapshot.save(runId, fixed);
            size = fixed.size();
        }
        if (cursor < 0 || cursor > size) throw new IllegalStateException("Invalid inventory snapshot cursor");
        while (cursor < size) {
            var members = snapshot.read(runId, ++cursor);
            String key = stockKey(members.get(0));
            var outcome = itemExecutor.executeAndAdvance(Integer.toString(cursor), key, "STOCK_GROUP", () -> {
                for (var row : members) if (row.getSourceReadFailure() != null)
                    throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException(row.getSourceReadFailure());
                var stock = writeStockGroup(key, members, true);
                var details = inventoryDetails.insertMissingLots(members);
                stock.setCreatedCount(stock.getCreatedCount() + details.getCreatedCount());
                stock.setSkippedCount(stock.getSkippedCount() + details.getSkippedCount());
                return stock;
            }, value -> cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null,
                    value.getCreatedCount(), 0, value.getSkippedCount(), 0));
            if (outcome.succeeded()) {
                total.setCreatedCount(total.getCreatedCount() + outcome.value().getCreatedCount());
                total.setSkippedCount(total.getSkippedCount() + outcome.value().getSkippedCount());
            }
        }
        checkpoints.finish(runId);
        return total;
    }

    private static String stockKey(ErpKingdeeInventoryRow row) {
        return cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                List.of(row.getStockOrgNumber(), row.getWarehouseNumber(), row.getMaterialNumber()));
    }

    private void upsertStocks(Map<String, ErpStockDO> aggregated, boolean skipExisting,
                              ErpKingdeeStockSyncResult result) {
        List<ErpStockDO> stocksToCreate = new ArrayList<>();
        for (ErpStockDO stock : aggregated.values()) {
            ErpStockDO existing = stockMapper.selectByProductIdAndWarehouseId(stock.getProductId(), stock.getWarehouseId());
            if (existing == null) {
                if (stockMapper.hasDeletedStock(stock.getProductId(), stock.getWarehouseId())) {
                    result.addSkipped();
                    continue;
                }
                stocksToCreate.add(stock);
                result.addCreated();
                continue;
            }
            if (stockMapper.manualStockIds(existing.getId()).contains(existing.getId())) {
                throw new ErpKingdeeSyncDataException("与本地新建库存重复，已保留本地数量，库存编号：" + existing.getId());
            }
            if (skipExisting) {
                result.addSkipped();
                continue;
            }
            if (stockMapper.updateById(new ErpStockDO()
                    .setId(existing.getId())
                    .setProductId(existing.getProductId())
                    .setWarehouseId(existing.getWarehouseId())
                    .setCount(stock.getCount())) != 1)
                throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("Inventory update affected no row");
            result.addUpdated();
        }
        if (!stocksToCreate.isEmpty()) {
            stockMapper.insertBatch(stocksToCreate);
        }
    }

    private Long ensureWarehouse(ErpKingdeeInventoryRow row) {
        ErpKingdeeWarehouseSyncRecordDO syncRecord = warehouseSyncRecordMapper
                .selectBySourceKey(row.getStockOrgNumber(), row.getWarehouseNumber());
        if (syncRecord != null) {
            return syncRecord.getWarehouseId();
        }
        String warehouseName = buildWarehouseDisplayName(row);
        ErpWarehouseDO warehouse = warehouseMapper.selectByName(warehouseName);
        if (warehouse == null) {
            warehouse = new ErpWarehouseDO();
            warehouse.setName(warehouseName);
            warehouse.setAddress(row.getStockOrgName());
            warehouse.setSort(0L);
            warehouse.setRemark("Kingdee warehouse " + row.getWarehouseNumber());
            warehouse.setStatus(CommonStatusEnum.ENABLE.getStatus());
            warehouse.setDefaultStatus(Boolean.FALSE);
            warehouseMapper.insert(warehouse);
        }
        warehouseSyncRecordMapper.insert(new ErpKingdeeWarehouseSyncRecordDO()
                .setSourceStockOrgNumber(row.getStockOrgNumber())
                .setSourceStockOrgName(row.getStockOrgName())
                .setSourceWarehouseNumber(row.getWarehouseNumber())
                .setSourceWarehouseName(row.getWarehouseName())
                .setWarehouseId(warehouse.getId()));
        return warehouse.getId();
    }

    private String buildWarehouseDisplayName(ErpKingdeeInventoryRow row) {
        String orgName = StrUtil.blankToDefault(row.getStockOrgName(), row.getStockOrgNumber());
        String warehouseName = StrUtil.blankToDefault(row.getWarehouseName(), row.getWarehouseNumber());
        return orgName + " / " + warehouseName;
    }

    private Map<String, Long> prepareProductIds(Map<String, ErpKingdeeInventoryRow> rowsByMaterial) {
        Map<String, Long> productIds = new HashMap<>();
        if (rowsByMaterial.isEmpty()) {
            return productIds;
        }
        List<String> materialNumbers = new ArrayList<>(rowsByMaterial.keySet());
        List<ErpProductDO> existingProducts = productMapper.selectListByBarCodes(materialNumbers);
        for (ErpProductDO product : existingProducts) {
            productIds.put(product.getBarCode(), product.getId());
        }
        if (productIds.size() == rowsByMaterial.size()) {
            return productIds;
        }

        Long categoryId = ensureProductCategory();
        List<ErpProductDO> productsToCreate = new ArrayList<>();
        List<String> missingMaterialNumbers = new ArrayList<>();
        for (Map.Entry<String, ErpKingdeeInventoryRow> entry : rowsByMaterial.entrySet()) {
            if (productIds.containsKey(entry.getKey())) {
                continue;
            }
            if (productMapper.hasDeletedBarCode(entry.getKey())) {
                throw new ErpKingdeeSyncDataException("库存关联物料已在本地删除，无法自动创建：" + entry.getKey());
            }
            ErpKingdeeInventoryRow row = entry.getValue();
            productsToCreate.add(buildProduct(row, categoryId));
            missingMaterialNumbers.add(entry.getKey());
        }
        // Insert through the current transaction session so its cached empty lookup is invalidated.
        for (ErpProductDO product : productsToCreate) {
            productMapper.insert(product);
        }
        List<ErpProductDO> createdProducts = productMapper.selectListByBarCodes(missingMaterialNumbers);
        for (ErpProductDO product : createdProducts) {
            productIds.put(product.getBarCode(), product.getId());
        }
        for (String materialNumber : missingMaterialNumbers) {
            if (!productIds.containsKey(materialNumber)) {
                throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                        "inventory product create failed for material " + materialNumber);
            }
        }
        return productIds;
    }

    private ErpProductDO buildProduct(ErpKingdeeInventoryRow row, Long categoryId) {
        ErpProductDO product = new ErpProductDO();
        product.setName(StrUtil.blankToDefault(row.getMaterialName(), row.getMaterialNumber()));
        product.setBarCode(row.getMaterialNumber());
        product.setCategoryId(categoryId);
        product.setUnitId(ensureProductUnit(row.getUnitName(), row.getMaterialNumber()));
        product.setStatus(CommonStatusEnum.ENABLE.getStatus());
        product.setStandard(row.getMaterialSpecification());
        return product;
    }

    private Long ensureProductCategory() {
        ErpProductCategoryDO category = productCategoryMapper.selectByCode(DEFAULT_CATEGORY_CODE);
        if (category != null) {
            return category.getId();
        }
        category = new ErpProductCategoryDO();
        category.setParentId(ErpProductCategoryDO.PARENT_ID_ROOT);
        category.setName(DEFAULT_CATEGORY_NAME);
        category.setCode(DEFAULT_CATEGORY_CODE);
        category.setSort(0);
        category.setStatus(CommonStatusEnum.ENABLE.getStatus());
        productCategoryMapper.insert(category);
        return category.getId();
    }

    private Long ensureProductUnit(String unitName, String materialNumber) {
        if (StrUtil.isBlank(unitName)) {
            throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException(
                    "inventory unit is blank for material " + materialNumber);
        }
        ErpProductUnitDO unit = productUnitMapper.selectByName(unitName);
        if (unit != null) {
            return unit.getId();
        }
        unit = new ErpProductUnitDO();
        unit.setName(unitName);
        unit.setStatus(CommonStatusEnum.ENABLE.getStatus());
        productUnitMapper.insert(unit);
        return unit.getId();
    }


    @Override
    public int syncByCode(String code) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        List<ErpKingdeeInventoryRow> rows = inventoryClient.fetchInventoryRowsByCode(properties, code);
        var result = syncRows(rows, false);
        return result.getCreatedCount() + result.getUpdatedCount();
    }

}
