package cn.iocoder.yudao.module.erp.service.stock.kingdee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeInventoryListDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeInventoryListMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListCreateReqVO;
import org.springframework.dao.DuplicateKeyException;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListUpdateReqVO;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import java.util.Map;
import java.util.LinkedHashMap;
import org.springframework.transaction.annotation.Transactional;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Validated
public class ErpKingdeeInventoryListServiceImpl implements ErpKingdeeInventoryListService {

    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;
    @Resource
    private ErpKingdeeInventoryClient inventoryClient;
    @Resource
    private ErpKingdeeConfigService kingdeeConfigService;
    @Resource
    private ErpKingdeeInventoryListMapper inventoryListMapper;

    @Resource
    private DataSyncEditHistoryService historyService;

    public static final String MANUAL_SOURCE = "LOCAL_MANUAL";

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ErpKingdeeInventoryListCreateReqVO reqVO) {
        ErpKingdeeInventoryListDO record = BeanUtils.toBean(reqVO, ErpKingdeeInventoryListDO.class);
        record.setMaterialNumber(reqVO.getMaterialNumber().trim());
        record.setMaterialName(reqVO.getMaterialName().trim());
        record.setWarehouseNumber(reqVO.getWarehouseNumber().trim());
        record.setWarehouseName(reqVO.getWarehouseName().trim());
        record.setStockOrgNumber(reqVO.getStockOrgNumber().trim());
        record.setStockOrgName(reqVO.getStockOrgName().trim());
        record.setUnitName(reqVO.getUnitName().trim());
        record.setLotNumber(reqVO.getLotNumber() == null ? "" : reqVO.getLotNumber().trim());
        String key = record.getStockOrgNumber() + "|" + record.getWarehouseNumber() + "|"
                + record.getMaterialNumber() + "|" + record.getLotNumber();
        if (key.length() > 255) throw invalidParamException("组织、仓库、物料编码与批号组合过长");
        if (inventoryListMapper.selectBySourceLine(key) != null)
            throw invalidParamException("该组织、仓库、物料和批号已有库存，不能重复新建");
        record.setSourceFormId(MANUAL_SOURCE);
        record.setSourceLineKey(key);
        try {
            if (inventoryListMapper.insert(record) != 1)
                throw new IllegalStateException("手工即时库存保存失败");
        } catch (DuplicateKeyException ex) {
            throw invalidParamException("该组织、仓库、物料和批号已有库存，不能重复新建");
        }
        return record.getId();
    }

    @Override
    public ErpKingdeeInventoryListRespVO get(Long id) {
        var row = inventoryListMapper.selectForEdit(id, TenantContextHolder.getRequiredTenantId(), false);
        if (row == null) throw invalidParamException("即时库存不存在或不属于当前租户");
        var result = BeanUtils.toBean(row, ErpKingdeeInventoryListRespVO.class);
        result.setQuantityText(row.getQuantity().toPlainString());
        result.setEditVersion(JsonUtils.toJsonString(businessSnapshot(row)));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(ErpKingdeeInventoryListUpdateReqVO reqVO) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var current = inventoryListMapper.selectForEdit(reqVO.getId(), tenantId, true);
        if (current == null) throw invalidParamException("即时库存不存在或不属于当前租户");
        var before = businessSnapshot(current);
        if (!JsonUtils.toJsonString(before).equals(reqVO.getEditVersion()))
            throw invalidParamException("库存已被修改或同步，请重新打开后再保存");
        if (inventoryListMapper.updateBusinessFields(reqVO, tenantId) != 1)
            throw new IllegalStateException("即时库存修改失败");
        var saved = inventoryListMapper.selectForEdit(reqVO.getId(), tenantId, false);
        if (saved == null) throw new IllegalStateException("即时库存修改后无法读取");
        historyService.record("inventory", String.valueOf(reqVO.getId()), before, businessSnapshot(saved));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var current = inventoryListMapper.selectForEdit(id, tenantId, true);
        if (current == null) throw invalidParamException("即时库存不存在或不属于当前租户");
        if (inventoryListMapper.deleteSelected(id, tenantId) != 1)
            throw new IllegalStateException("即时库存删除失败");
        // 只逻辑删除当前库存，保留独立存储的修改记录。
    }

    private Map<String, Object> businessSnapshot(ErpKingdeeInventoryListDO row) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("materialNumber", row.getMaterialNumber());
        values.put("materialName", row.getMaterialName());
        values.put("materialSpecification", row.getMaterialSpecification());
        values.put("warehouseNumber", row.getWarehouseNumber());
        values.put("warehouseName", row.getWarehouseName());
        values.put("lotNumber", row.getLotNumber());
        values.put("unitName", row.getUnitName());
        values.put("quantity", row.getQuantity().stripTrailingZeros().toPlainString());
        values.put("stockOrgNumber", row.getStockOrgNumber());
        values.put("stockOrgName", row.getStockOrgName());
        return values;
    }

    @Override
    public PageResult<ErpKingdeeInventoryListRespVO> getPage(ErpKingdeeInventoryListPageReqVO pageReqVO) {
        PageResult<ErpKingdeeInventoryListRespVO> result = BeanUtils.toBean(
                inventoryListMapper.selectPage(pageReqVO), ErpKingdeeInventoryListRespVO.class);
        result.getList().forEach(row -> row.setQuantityText(row.getQuantity().toPlainString()));
        return result;
    }

    @Override
    public int syncAll() {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        List<ErpKingdeeInventoryRow> rows = inventoryClient.fetchInventoryRows(properties);
        return syncRows(rows, false);
    }

    @Override
    public ErpKingdeeInventoryListSyncResult syncAllSkipExisting() {
        return syncAllSkipExisting(null, null);
    }

    @Override
    public ErpKingdeeInventoryListSyncResult syncAllSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        List<ErpKingdeeInventoryRow> rows = (windowStart == null ? inventoryClient.fetchInventoryRows(properties)
                : inventoryClient.fetchInventoryRowsModifiedBetween(properties, windowStart, windowEnd));
        return syncGrouped(windowStart == null ? rows : fetchSnapshots(properties, rows), true, false);
    }

    @Override
    public int syncLotSnapshot(List<ErpKingdeeInventoryRow> rows) {
        // 空明细表仍需初始化所有批次，变更范围无法覆盖未变动的组。
        if (inventoryListMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ErpKingdeeInventoryListDO>()
                .ne(ErpKingdeeInventoryListDO::getSourceFormId, MANUAL_SOURCE)) == 0) {
            return syncAll();
        }
        return syncRows(rows, false);
    }

    private int syncRows(List<ErpKingdeeInventoryRow> rows, boolean skipExisting) {
        var result = syncGrouped(rows, skipExisting, false);
        return result.getCreatedCount() + result.getUpdatedCount() + result.getSkippedCount();
    }

    private List<ErpKingdeeInventoryRow> fetchSnapshots(ErpKingdeeProperties properties, List<ErpKingdeeInventoryRow> rows) {
        java.util.Map<String, ErpKingdeeInventoryRow> groups = new java.util.LinkedHashMap<>();
        for (var row : rows) {
            String key = row.getStockOrgNumber() + "|" + row.getWarehouseNumber() + "|" + row.getMaterialNumber();
            if (row.getSourceReadFailure() != null) groups.put(key, row);
            else groups.putIfAbsent(key, row);
        }
        List<ErpKingdeeInventoryRow> snapshots = new java.util.ArrayList<>();
        for (var row : groups.values()) {
            if (row.getSourceReadFailure() != null) { snapshots.add(row); continue; }
            var group = inventoryClient.fetchInventoryGroup(properties, row.getMaterialNumber(), row.getStockOrgNumber(), row.getWarehouseNumber());
            if (group.isEmpty()) { row.setQuantity(java.math.BigDecimal.ZERO); snapshots.add(row); }
            else snapshots.addAll(group);
        }
        return snapshots;
    }

    private String sourceLineKey(ErpKingdeeInventoryRow row) {
        return row.getStockOrgNumber() + "|" + row.getWarehouseNumber() + "|"
                + row.getMaterialNumber() + "|" + row.getLotNumber();
    }

    @Override
    public ErpKingdeeInventoryListSyncResult syncAllWithUpdates() {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        List<ErpKingdeeInventoryRow> rows = inventoryClient.fetchInventoryRows(properties);
        return syncGrouped(rows, false, true);
    }

    private ErpKingdeeInventoryListSyncResult syncGrouped(List<ErpKingdeeInventoryRow> rows, boolean skipExisting, boolean cleanup) {
        // The local list represents org/warehouse/material/lot, while ERP may split
        // that group across stock locations or owners. Sum the complete snapshot.
        java.util.Map<String, java.util.List<ErpKingdeeInventoryRow>> grouped = new java.util.LinkedHashMap<>();
        for (ErpKingdeeInventoryRow row : rows)
            grouped.computeIfAbsent(sourceLineKey(row), ignored -> new java.util.ArrayList<>()).add(row);
        ErpKingdeeInventoryListSyncResult result = new ErpKingdeeInventoryListSyncResult();
        LocalDateTime now = LocalDateTime.now();
        for (var entry : grouped.entrySet()) {
            // The reader already recorded the member failure; reject its complete group without a duplicate.
            if (entry.getValue().stream().anyMatch(row -> row.getSourceReadFailure() != null)) continue;
            var outcome = itemExecutor.execute(entry.getKey(), entry.getKey(), "INVENTORY_LIST", () -> {
                var aggregate = aggregateLot(entry.getValue());
                var existing = inventoryListMapper.selectBySourceLine(entry.getKey());
                if (!upsert(aggregate, now, skipExisting, existing)) return LotOutcome.SKIPPED;
                return existing == null ? LotOutcome.CREATED : LotOutcome.UPDATED;
            }, action -> cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null,
                    action == LotOutcome.CREATED ? 1 : 0, action == LotOutcome.UPDATED ? 1 : 0,
                    action == LotOutcome.SKIPPED ? 1 : 0, 0));
            if (outcome.succeeded()) {
                switch (outcome.value()) {
                    case CREATED -> result.addCreated();
                    case UPDATED -> result.addUpdated();
                    case SKIPPED -> result.addSkipped();
                }
            }
        }
        if (!cleanup || itemExecutor.hasFailures() || rows.stream().anyMatch(row -> row.getSourceReadFailure() != null)) return result;
        java.util.Set<String> sourceKeys = grouped.keySet();
        var cleanupOutcome = itemExecutor.execute("cleanup", "cleanup", "INVENTORY_LIST_CLEANUP", () -> {
        int cleared = 0;
        for (ErpKingdeeInventoryListDO existing : inventoryListMapper.selectList()) {
            if (!MANUAL_SOURCE.equals(existing.getSourceFormId()) && !sourceKeys.contains(existing.getSourceLineKey()) && existing.getQuantity().signum() != 0) {
                if (inventoryListMapper.updateById(new ErpKingdeeInventoryListDO().setId(existing.getId())
                        .setQuantity(java.math.BigDecimal.ZERO).setLastSyncTime(now)) != 1)
                    throw new IllegalStateException("ERP库存明细清零失败: " + existing.getId());
                cleared++;
            }
        }
        return cleared;
        }, value -> cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 0, value, 0, 0));
        if (cleanupOutcome.succeeded())
            for (int i = 0; i < cleanupOutcome.value(); i++) result.addUpdated();
        return result;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public ErpKingdeeInventoryListSyncResult insertMissingLots(List<ErpKingdeeInventoryRow> rows) {
        var result = new ErpKingdeeInventoryListSyncResult();
        var now = LocalDateTime.now();
        for (var members : rows.stream().collect(java.util.stream.Collectors.groupingBy(this::sourceLineKey)).values()) {
            var aggregate = aggregateLot(members);
            var existing = inventoryListMapper.selectBySourceLine(sourceLineKey(aggregate));
            if (upsert(aggregate, now, true, existing)) result.addCreated(); else result.addSkipped();
        }
        return result;
    }

    private ErpKingdeeInventoryRow aggregateLot(List<ErpKingdeeInventoryRow> members) {
        ErpKingdeeInventoryRow aggregate = BeanUtils.toBean(members.get(0), ErpKingdeeInventoryRow.class);
        java.math.BigDecimal quantity = java.math.BigDecimal.ZERO;
        for (var row : members) {
            if (row.getSourceReadFailure() != null || row.getQuantity() == null || !java.util.Objects.equals(aggregate.getUnitName(), row.getUnitName()))
                throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("Invalid inventory group quantity or unit");
            quantity = quantity.add(row.getQuantity());
            if (row.getSourceModifyTime() != null && (aggregate.getSourceModifyTime() == null
                    || row.getSourceModifyTime().isAfter(aggregate.getSourceModifyTime())))
                aggregate.setSourceModifyTime(row.getSourceModifyTime());
        }
        aggregate.setQuantity(quantity);
        return aggregate;
    }

    private enum LotOutcome { CREATED, UPDATED, SKIPPED }

    private boolean upsert(ErpKingdeeInventoryRow row, LocalDateTime now, boolean skipExisting,
                           ErpKingdeeInventoryListDO existing) {
        if (row.getSourceReadFailure() != null || row.getQuantity() == null)
            throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("Invalid inventory quantity");
        if (existing != null && MANUAL_SOURCE.equals(existing.getSourceFormId()))
            throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException(
                    "ERP库存与手工库存维度冲突，拒绝覆盖手工记录: " + existing.getId());
        if (existing == null && inventoryListMapper.hasDeletedLot(row.getStockOrgNumber(), row.getWarehouseNumber(),
                row.getMaterialNumber(), row.getLotNumber())) {
            return false;
        }
        String sourceLineKey = sourceLineKey(row);
        ErpKingdeeInventoryListDO record = ErpKingdeeInventoryListDO.builder()
                .sourceFormId(ErpKingdeeInventoryRow.FORM_ID)
                .sourceLineKey(sourceLineKey)
                .materialNumber(row.getMaterialNumber())
                .materialName(row.getMaterialName())
                .materialSpecification(row.getMaterialSpecification())
                .warehouseNumber(row.getWarehouseNumber())
                .warehouseName(row.getWarehouseName())
                .lotNumber(row.getLotNumber())
                .unitName(row.getUnitName())
                .quantity(row.getQuantity())
                .stockOrgNumber(row.getStockOrgNumber())
                .stockOrgName(row.getStockOrgName())
                .sourceModifyTime(row.getSourceModifyTime())
                .lastSyncTime(now)
                .rawPayload(JsonUtils.toJsonString(row))
                .build();
        if (existing == null) {
            if (inventoryListMapper.insert(record) != 1)
                throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("Inventory list insert affected no row");
            return true;
        }
        if (skipExisting) {
            return false;
        }
        record.setId(existing.getId());
        if (inventoryListMapper.updateById(record) != 1)
            throw new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("Inventory list update affected no row");
        return true;
    }


    @Override
    public int syncByCode(String code) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        var result = syncGrouped(inventoryClient.fetchInventoryRowsByCode(properties, code), false, false);
        return result.getCreatedCount() + result.getUpdatedCount();
    }

}
