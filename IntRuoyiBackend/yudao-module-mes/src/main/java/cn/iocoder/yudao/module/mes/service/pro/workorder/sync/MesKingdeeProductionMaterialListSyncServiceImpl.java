package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionMaterialList;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionMaterialListClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderBomMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeResumeCapabilities;
import lombok.extern.slf4j.Slf4j;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
@Validated
@RequiredArgsConstructor
public class MesKingdeeProductionMaterialListSyncServiceImpl implements MesKingdeeProductionMaterialListSyncService {

    @jakarta.annotation.Resource
    private ErpKingdeeSourceLock sourceLock;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpointService;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncRunMapper runMapper;
    private final ErpKingdeeProductionMaterialListClient client;
    private final ErpKingdeeConfigService configService;
    private final MesKingdeeProductionMaterialListMapper materialListMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesProWorkOrderBomMapper workOrderBomMapper;
    private final MesMdItemMapper itemMapper;
    private final MesKingdeeProductionMaterialListBatchWriter batchWriter;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int refreshWorkOrderLinks() {
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        int updated = materialListMapper.refreshWorkOrderLinks(tenantId);
        log.info("生产用料清单工单关联已更新: tenantId={}, updated={}", tenantId, updated);
        return updated;
    }

    @Override
    public ErpKingdeeSyncRunResult syncAllSkipExisting(Long runId) {
        return syncAllSkipExisting(runId, null, null);
    }

    @Override
    public ErpKingdeeSyncRunResult syncAllSkipExisting(Long runId, LocalDateTime windowStart, LocalDateTime windowEnd) {
        return syncPages(runId, windowStart, windowEnd, "WINDOW_SKIP");
    }

    @Override
    public ErpKingdeeSyncRunResult syncAllWithUpdates(Long runId) {
        return syncPages(runId, null, null, "FULL_UPDATE");
    }

    @Override
    public ErpKingdeeSyncRunResult syncAutomaticWindow(Long runId, LocalDateTime windowStart,
                                                       LocalDateTime windowEnd) {
        if (windowStart == null || windowEnd == null || windowStart.isAfter(windowEnd)) {
            throw new IllegalArgumentException("自动同步必须使用有效的固定窗口");
        }
        return syncPages(runId, windowStart, windowEnd, ErpKingdeeResumeCapabilities.AUTO_UPDATE);
    }

    private ErpKingdeeSyncRunResult syncPages(Long runId, LocalDateTime windowStart,
                                               LocalDateTime windowEnd, String mode) {
        java.util.Objects.requireNonNull(runId, "生产用料清单同步任务编号不能为空");
        var run = java.util.Objects.requireNonNull(runMapper.selectById(runId), "同步任务不存在");
        java.util.Objects.requireNonNull(run.getWindowEndTime(), "同步任务结束窗口不能为空");
        boolean automatic = ErpKingdeeResumeCapabilities.AUTO_UPDATE.equals(mode);
        boolean updateExisting = !"WINDOW_SKIP".equals(mode);
        if (!ErpKingdeeResumeCapabilities.matches("PRODUCTION_MATERIAL_LIST", run.getTriggerType(), mode)
                || run.getTargetCode() != null) {
            throw new IllegalArgumentException("同步模式与原任务不一致");
        }
        if ((automatic || !updateExisting) && (!java.util.Objects.equals(windowStart, run.getWindowStartTime())
                || !java.util.Objects.equals(windowEnd, run.getWindowEndTime()))) {
            throw new IllegalArgumentException("同步窗口与原任务不一致");
        }
        ErpKingdeeProperties properties = configService.getEffectiveProperties();
        properties.validateProductionOrderSyncConfig();
        String source = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                properties.getBaseUrl(), properties.getAcctId(), properties.getUsername(), properties.getLcid(), "PRD_PPBOM"));
        // Keep old full/window fingerprints intact. Automatic checkpoints bind both ends as well.
        if (automatic) source += "|" + mode + "|" + windowStart + "|" + windowEnd;
        var checkpoint = checkpointService.open(runId, cn.hutool.crypto.digest.DigestUtil.sha256Hex(source), mode);
        int[] counts = new int[3];
        long[] sourceRows = {0};
        try {
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> consumer = page -> {
                ErpKingdeeSyncRunResult result = automatic
                        ? sourceLock.withProductionWrite(() -> writePageIsolated(runId, page, false, true))
                        : writePageIsolated(runId, page, windowStart != null, updateExisting);
                counts[0] = Math.addExact(counts[0], result.getCreatedCount());
                counts[1] = Math.addExact(counts[1], result.getUpdatedCount());
                counts[2] = Math.addExact(counts[2], result.getSkippedCount());
                sourceRows[0] += page.size();
                log.info("生产用料清单批次已提交: runId={}, sourceRows={}, created={}, updated={}, skipped={}",
                        runId, sourceRows[0], counts[0], counts[1], counts[2]);
            };
            if (!Boolean.TRUE.equals(checkpoint.getExhausted())) {
                client.forEachProductionMaterialListPage(properties, windowStart, run.getWindowEndTime(),
                        checkpoint.getCursorJson(), consumer);
            }
            checkpointService.finish(runId);
        } catch (RuntimeException failure) {
            throw new IllegalStateException((automatic ? "生产用料清单自动同步失败" : "生产用料清单全量同步失败")
                    + "，已提交源数据 " + sourceRows[0]
                    + " 行；已提交批次保留，失败批次已回滚。原因：" + failure.getMessage(), failure);
        }
        return ErpKingdeeSyncRunResult.success(null, counts[0], counts[1], counts[2], 0);
    }

    private ErpKingdeeSyncRunResult writePageIsolated(Long runId,
            List<ErpKingdeeProductionMaterialList> page, boolean skipExisting, boolean updateExisting) {
        try {
            return writeBatch(runId, page, skipExisting, updateExisting);
        } catch (RuntimeException failure) {
            if (!cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncFailures.isRecordFailure(failure)) {
                throw failure;
            }
            // The page transaction has rolled back. Retry complete source keys only;
            // all lookup maps live inside the writer transaction and are rebuilt.
            java.util.Map<java.util.List<Object>, List<ErpKingdeeProductionMaterialList>> groups = new java.util.LinkedHashMap<>();
            for (ErpKingdeeProductionMaterialList row : page) {
                java.util.List<Object> key = java.util.Arrays.asList(row.getBillNo(), row.getProductionOrderNo(),
                        row.getProductionOrderLineNo(), row.getChildMaterialCode());
                groups.computeIfAbsent(key, ignored -> new java.util.ArrayList<>()).add(row);
            }
            int created = 0, updated = 0, skipped = 0;
            for (var group : groups.entrySet()) {
                String code = group.getKey().toString();
                var outcome = itemExecutor.execute(null, code, "生产用料清单写入",
                        () -> writeBatch(runId, group.getValue(), skipExisting, updateExisting),
                        // Writer records its counters in the same transaction as the data.
                        ignored -> ErpKingdeeSyncRunResult.success(null, 0, 0, 0, 0));
                if (outcome.succeeded()) {
                    created = Math.addExact(created, outcome.value().getCreatedCount());
                    updated = Math.addExact(updated, outcome.value().getUpdatedCount());
                    skipped = Math.addExact(skipped, outcome.value().getSkippedCount());
                }
            }
            return ErpKingdeeSyncRunResult.success(null, created, updated, skipped, 0);
        }
    }

    private ErpKingdeeSyncRunResult writeBatch(Long runId, List<ErpKingdeeProductionMaterialList> rows,
                                               boolean skipExisting, boolean updateExisting) {
        return updateExisting ? batchWriter.writeRefreshPage(runId, rows)
                : skipExisting ? batchWriter.writePage(runId, rows, true) : batchWriter.writePage(runId, rows);
    }
    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public MesKingdeeProductionMaterialListSyncResult syncModifiedBetween(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = configService.getEffectiveProperties();
        properties.validateProductionOrderSyncConfig();
        List<ErpKingdeeProductionMaterialList> rows =
                client.fetchProductionMaterialListsModifiedBetween(properties, windowStart, windowEnd);
        return syncRows(rows, false);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public MesKingdeeProductionMaterialListSyncResult syncByProductionOrderNos(Collection<String> productionOrderNos) {
        ErpKingdeeProperties properties = configService.getEffectiveProperties();
        properties.validateProductionOrderSyncConfig();
        List<ErpKingdeeProductionMaterialList> rows =
                client.fetchProductionMaterialListsByProductionOrderNos(properties, productionOrderNos);
        return syncRows(rows, false);
    }

    private MesKingdeeProductionMaterialListSyncResult syncRows(
            List<ErpKingdeeProductionMaterialList> rows, boolean skipExisting) {
        MesKingdeeProductionMaterialListSyncResult result = new MesKingdeeProductionMaterialListSyncResult();
        var billNos = rows.stream()
                .map(ErpKingdeeProductionMaterialList::getBillNo).collect(java.util.stream.Collectors.toSet());
        var deletedBills = materialListMapper.deletedSourceBills(billNos);
        var localBills = materialListMapper.localSourceBills(billNos);
        java.util.Map<String, List<ErpKingdeeProductionMaterialList>> keys = new java.util.LinkedHashMap<>();
        for (ErpKingdeeProductionMaterialList row : rows) {
            String key = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                    java.util.Arrays.asList(row.getBillNo(), row.getProductionOrderNo(),
                            row.getProductionOrderLineNo(), row.getChildMaterialCode()));
            if (deletedBills.contains(row.getBillNo())) {
                result.addSkipped(key);
            } else {
                keys.computeIfAbsent(key, ignored -> new java.util.ArrayList<>()).add(row);
            }
        }
        for (var entry : keys.entrySet()) {
            var saved = itemExecutor.execute(null, entry.getKey(), "生产用料清单写入", () -> {
                MesKingdeeProductionMaterialListSyncResult local = new MesKingdeeProductionMaterialListSyncResult();
                for (ErpKingdeeProductionMaterialList row : entry.getValue()) {
                    if (localBills.contains(row.getBillNo())) {
                        throw new ErpKingdeeSyncDataException("与本地新建用料清单单号重复，已保留本地清单：" + row.getBillNo());
                    }
                    List<MesProWorkOrderDO> orders = workOrderMapper.selectListByCodes(
                            Collections.singleton(row.getProductionOrderNo()));
                    if (orders.isEmpty()) upsertRow(row, null, local, skipExisting);
                    else for (MesProWorkOrderDO order : orders) upsertRow(row, order, local, skipExisting);
                }
                return local;
            }, local -> ErpKingdeeSyncRunResult.success(null, local.getCreatedCount(),
                    local.getUpdatedCount(), local.getSkippedCount(), 0));
            if (saved.succeeded()) {
                result.getCreatedIds().addAll(saved.value().getCreatedIds());
                result.getUpdatedIds().addAll(saved.value().getUpdatedIds());
                result.getSkippedKeys().addAll(saved.value().getSkippedKeys());
            }
        }        return result;
    }

    private void upsertRow(ErpKingdeeProductionMaterialList row, MesProWorkOrderDO workOrder,
                           MesKingdeeProductionMaterialListSyncResult result, boolean skipExisting) {
        if (workOrder != null) {
            workOrder = workOrderMapper.selectByIdForUpdate(workOrder.getId());
            if (workOrder == null) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                        cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_EXISTS);
            }
        }
        MesKingdeeProductionMaterialListDO existing = materialListMapper.selectBySourceLine(row.getBillNo(),
                row.getProductionOrderNo(), row.getProductionOrderLineNo(), row.getChildMaterialCode());
        if (skipExisting && existing != null && !MesKingdeeProductionMaterialListRowMapping.shouldBackfillErpColumns(existing, row)) {
            result.addSkipped(row.getBillNo() + "|" + row.getProductionOrderNo() + "|"
                    + row.getProductionOrderLineNo() + "|" + row.getChildMaterialCode());
            return;
        }
        MesKingdeeProductionMaterialListDO mapped = buildRow(row, workOrder);
        if (existing == null) {
            materialListMapper.insert(mapped);
            result.addCreated(mapped.getId());
            return;
        }
        mapped.setId(existing.getId());
        materialListMapper.updateById(mapped);
        result.addUpdated(existing.getId());
    }

    private MesKingdeeProductionMaterialListDO buildRow(ErpKingdeeProductionMaterialList row, MesProWorkOrderDO workOrder) {
        MesMdItemDO productItem = resolveProductItem(row, workOrder);
        MesMdItemDO childItem = itemMapper.selectByCode(row.getChildMaterialCode());
        return MesKingdeeProductionMaterialListRowMapping.map(row, workOrder, productItem, childItem,
                workOrder == null ? null : resolveWorkOrderBomId(workOrder.getId(), childItem));
    }

    private MesMdItemDO resolveProductItem(ErpKingdeeProductionMaterialList row, MesProWorkOrderDO workOrder) {
        if (StrUtil.isNotBlank(row.getProductCode())) {
            return itemMapper.selectByCode(row.getProductCode());
        }
        if (workOrder == null || workOrder.getProductId() == null) {
            return null;
        }
        return itemMapper.selectById(workOrder.getProductId());
    }

    private Long resolveWorkOrderBomId(Long workOrderId, MesMdItemDO childItem) {
        if (workOrderId == null || childItem == null) {
            return null;
        }
        List<MesProWorkOrderBomDO> bomRows = workOrderBomMapper.selectListByWorkOrderId(workOrderId);
        if (bomRows == null) {
            return null;
        }
        for (MesProWorkOrderBomDO bomRow : bomRows) {
            if (childItem.getId().equals(bomRow.getItemId())) {
                return bomRow.getId();
            }
        }
        return null;
    }


    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public int syncByCode(String code) {
        ErpKingdeeProperties properties = configService.getEffectiveProperties();
        List<ErpKingdeeProductionMaterialList> rows = client.fetchProductionMaterialListsByCode(properties, code);
        MesKingdeeProductionMaterialListSyncResult result = syncRows(rows, false);
        return result.getCreatedCount() + result.getUpdatedCount();
    }

}
