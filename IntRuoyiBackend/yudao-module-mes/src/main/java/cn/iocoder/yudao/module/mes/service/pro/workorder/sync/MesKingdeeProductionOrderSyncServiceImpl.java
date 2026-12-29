package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionOrder;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionOrderClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncContext;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemTypeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.unitmeasure.MesMdUnitMeasureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDiffDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionOrderSyncRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemTypeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderDiffMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionOrderSyncRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.md.MesMdItemTypeEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProScheduleOrderDiffStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderSourceTypeEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import jakarta.annotation.Resource;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID;

@Service
@Validated
@RequiredArgsConstructor
@Slf4j
public class MesKingdeeProductionOrderSyncServiceImpl implements MesKingdeeProductionOrderSyncService {

    @jakarta.annotation.Resource
    private ErpKingdeeSourceLock sourceLock;

    private static final String DEFAULT_ITEM_TYPE_CODE = "KINGDEE_PRODUCT";
    private static final String DEFAULT_ITEM_TYPE_NAME = "Kingdee Imported Product";
    private static final String KINGDEE_VOID_DOCUMENT_STATUS = "Z";
    private static final String KINGDEE_FINISHED_STATUS = "5";

    private final ErpKingdeeProductionOrderClient productionOrderClient;
    private final ErpKingdeeConfigService kingdeeConfigService;
    private final MesProWorkOrderService workOrderService;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesKingdeeProductionOrderSyncRecordMapper syncRecordMapper;
    private final MesProScheduleOrderMapper scheduleOrderMapper;
    private final MesProScheduleOrderDiffMapper scheduleOrderDiffMapper;
    private final MesMdItemMapper itemMapper;
    private final MesMdItemTypeMapper itemTypeMapper;
    private final MesMdUnitMeasureMapper unitMeasureMapper;
    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderCompletionReceiptMapper completionReceiptMapper;
    @Resource
    private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService gxpAuditService;
    @Resource
    private ErpKingdeeSyncRuntimeService syncRuntimeService;

    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public MesKingdeeProductionOrderSyncResult syncWorkOrders() {
        LocalDateTime windowEnd = LocalDateTime.now();
        return syncWorkOrders(ErpKingdeeSyncContext.builder()
                .initialSync(true)
                .windowStart(windowEnd.toLocalDate().minusYears(1).atStartOfDay())
                .windowEnd(windowEnd)
                .build());
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public MesKingdeeProductionOrderSyncResult syncWorkOrdersFull() {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateBaseConfig();
        return syncProductionOrders(kingdeeProperties,
                productionOrderClient.fetchProductionOrders(kingdeeProperties), false);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public MesKingdeeProductionOrderSyncResult syncWorkOrdersFull(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncProductionOrders(properties,
                productionOrderClient.fetchProductionOrdersModifiedBetween(properties, windowStart, windowEnd), false, true);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public MesKingdeeProductionOrderSyncResult syncWorkOrders(ErpKingdeeSyncContext context) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateBaseConfig();
        List<ErpKingdeeProductionOrder> productionOrders = fetchProductionOrders(kingdeeProperties, context);
        return syncProductionOrders(kingdeeProperties, productionOrders, true);
    }

    private MesKingdeeProductionOrderSyncResult syncProductionOrders(
            ErpKingdeeProperties kingdeeProperties,
            List<ErpKingdeeProductionOrder> productionOrders,
            boolean verifyInactiveOrders) {
        return syncProductionOrders(kingdeeProperties, productionOrders, verifyInactiveOrders, false);
    }

    private MesKingdeeProductionOrderSyncResult syncProductionOrders(ErpKingdeeProperties kingdeeProperties,
            List<ErpKingdeeProductionOrder> productionOrders, boolean verifyInactiveOrders, boolean skipExisting) {
        Map<String, List<ErpKingdeeProductionOrder>> bills = new LinkedHashMap<>();
        for (var order : productionOrders) {
            bills.computeIfAbsent(order.getFid(), ignored -> new ArrayList<>()).add(order);
        }
        MesKingdeeProductionOrderSyncResult total = new MesKingdeeProductionOrderSyncResult();
        Set<String> processedCodes = new LinkedHashSet<>();
        for (var entry : bills.entrySet()) {
            for (var order : entry.getValue()) {
                if (!isKingdeeVoided(order)) processedCodes.add(buildWorkOrderCode(order));
            }
            var outcome = itemExecutor.execute(entry.getKey(), entry.getValue().get(0).getBillNo(), "SAVE",
                    () -> syncProductionOrderBill(kingdeeProperties, entry.getValue(), false, skipExisting),
                    one -> ErpKingdeeSyncRunResult.success(null, one.getCreatedCount(), one.getUpdatedCount() + one.getFinishedCount() + one.getCanceledCount(), one.getSkippedCount(), 0));
            if (outcome.succeeded()) mergeResult(total, outcome.value());
        }
        // Never infer that rejected source bills disappeared from ERP.
        if (verifyInactiveOrders && !itemExecutor.hasFailures()) {
            syncInactiveWorkOrders(kingdeeProperties, total, processedCodes);
        }
        return total;
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpoints;

    @Override
    public MesKingdeeProductionOrderSyncResult syncCheckpointed(Long runId, LocalDateTime start, LocalDateTime end, boolean skip) {
        var properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateProductionOrderSyncConfig();
        String fingerprint = cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                        "PRD_MO:v1", properties.getBaseUrl(), properties.getAcctId(), properties.getUsername(),
                        properties.getLcid(), start, end)));
        var checkpoint = checkpoints.open(runId, fingerprint, skip ? "WINDOW_SKIP" : "FULL_UPDATE");
        var total = new MesKingdeeProductionOrderSyncResult();
        if (Boolean.TRUE.equals(checkpoint.getExhausted())) return total;
        productionOrderClient.streamCompleteOrders(properties, start, end, checkpoint.getCursorJson(), (fid, lines) -> {
            var outcome = itemExecutor.executeAndAdvance(fid, lines.get(0).getBillNo(), "SAVE",
                    () -> syncProductionOrderBill(properties, lines, false, skip),
                    one -> ErpKingdeeSyncRunResult.success(null, one.getCreatedCount(),
                            one.getUpdatedCount() + one.getFinishedCount() + one.getCanceledCount(), one.getSkippedCount(), 0));
            if (outcome.succeeded()) mergeResult(total, outcome.value());
        });
        checkpoints.finish(runId);
        return total;
    }

    private void mergeResult(MesKingdeeProductionOrderSyncResult total, MesKingdeeProductionOrderSyncResult one) {
        one.getCreatedWorkOrderIds().forEach(total::addCreated);
        one.getUpdatedWorkOrderIds().forEach(total::addUpdated);
        one.getFinishedWorkOrderIds().forEach(total::addFinished);
        one.getCanceledWorkOrderIds().forEach(total::addCanceled);
        one.getSkippedSourceKeys().forEach(total::addSkipped);
    }

    private MesKingdeeProductionOrderSyncResult syncProductionOrderBill(ErpKingdeeProperties kingdeeProperties,
            List<ErpKingdeeProductionOrder> productionOrders, boolean verifyInactiveOrders, boolean skipExisting) {
        // The outer transaction can update other orders before later cancelling a void order.
        // Acquire the shared audit ledger before its first business read/write lock.
        gxpAuditService.acquireLedgerLock();
        MesKingdeeProductionOrderSyncResult result = new MesKingdeeProductionOrderSyncResult();
        Set<String> processedSourceKeys = new LinkedHashSet<>();
        Set<String> processedWorkOrderCodes = new LinkedHashSet<>();
        for (ErpKingdeeProductionOrder productionOrder : productionOrders) {
            if (isKingdeeVoided(productionOrder)) {
                continue;
            }
            String sourceKey = buildSourceKey(productionOrder);
            if (!processedSourceKeys.add(sourceKey)) {
                result.addSkipped(sourceKey);
                continue;
            }
            String workOrderCode = buildWorkOrderCode(productionOrder);
            if (!processedWorkOrderCodes.add(workOrderCode)) {
                result.addSkipped(sourceKey);
                continue;
            }
            MesKingdeeProductionOrderSyncRecordDO syncRecord = selectSyncRecord(productionOrder);
            if (syncRecord != null && syncRecord.getWorkOrderId() != null
                    && workOrderMapper.hasDeletedOrder(syncRecord.getWorkOrderId(), null)) {
                result.addSkipped(sourceKey);
                continue;
            }
            MesProWorkOrderDO existingWorkOrder = resolveExistingWorkOrder(syncRecord, sourceKey, workOrderCode);
            if (syncRecord == null && existingWorkOrder == null && workOrderMapper.hasDeletedOrder(null, workOrderCode)) {
                result.addSkipped(sourceKey);
                continue;
            }
            if (syncRecord == null && existingWorkOrder != null) {
                // ERP may correct a material on the same source document. Retain its one-to-one
                // work-order link and rekey that record, rather than inserting a second link.
                syncRecord = syncRecordMapper.selectByWorkOrderId(existingWorkOrder.getId());
                if (syncRecord == null) {
                    throw new ErpKingdeeSyncDataException("同号工单未关联 ERP，已保留本地工单：" + workOrderCode);
                }
                if (!Objects.equals(syncRecord.getSourceFid(), productionOrder.getFid())
                        || !Objects.equals(syncRecord.getSourceBillNo(), productionOrder.getBillNo())) {
                    throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                            "生产工单已绑定不同ERP来源，不能重新绑定: workOrderId=" + existingWorkOrder.getId()
                                    + ", existingSourceFid=" + syncRecord.getSourceFid()
                                    + ", incomingSourceKey=" + sourceKey);
                }
            }
            if (skipExisting && existingWorkOrder != null) {
                result.addSkipped(sourceKey);
                continue;
            }
            Long productId = ensureMesItem(productionOrder);
            if (existingWorkOrder == null) {
                Long workOrderId = workOrderService.createWorkOrder(buildCreateReqVO(productionOrder, productId));
                if (workOrderMapper.updateById(buildErpSnapshotUpdate(workOrderId, productionOrder)) != 1) {
                    throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                            "ERP同步写入生产工单字段失败: workOrderId=" + workOrderId);
                }
                updateWorkOrderStatus(workOrderId);
                saveOrUpdateSyncRecord(syncRecord, productionOrder, workOrderId);
                result.addCreated(workOrderId);
                finishWorkOrderIfKingdeeFinished(productionOrder, new MesProWorkOrderDO()
                        .setId(workOrderId)
                        .setStatus(MesProWorkOrderStatusEnum.CONFIRMED.getStatus()), result);
                continue;
            }
            syncExistingWorkOrder(existingWorkOrder, productionOrder, productId);
            saveOrUpdateSyncRecord(syncRecord, productionOrder, existingWorkOrder.getId());
            result.addUpdated(existingWorkOrder.getId());
            finishWorkOrderIfKingdeeFinished(productionOrder, existingWorkOrder, result);
        }
        if (verifyInactiveOrders) {
            syncInactiveWorkOrders(kingdeeProperties, result, processedWorkOrderCodes);
        }
        return result;
    }

    private List<ErpKingdeeProductionOrder> fetchProductionOrders(ErpKingdeeProperties kingdeeProperties,
                                                                  ErpKingdeeSyncContext context) {
        if (context.isInitialSync()) {
            return productionOrderClient.fetchProductionOrdersByBillDateRange(kingdeeProperties,
                    context.getWindowStart().toLocalDate(), context.getWindowEnd().toLocalDate());
        }
        return productionOrderClient.fetchProductionOrdersModifiedBetween(kingdeeProperties,
                context.getWindowStart(), context.getWindowEnd());
    }

    private void syncExistingWorkOrder(MesProWorkOrderDO existingWorkOrder,
                                       ErpKingdeeProductionOrder productionOrder,
                                       Long productId) {
        // Completion holds the active-order row before receipt/work-order locks. Include every
        // historical state so archived or reworked receipts retain the same identity protection.
        activeOrderMapper.selectAllByWorkOrderIdForUpdate(existingWorkOrder.getId());
        existingWorkOrder = workOrderMapper.selectByIdForUpdate(existingWorkOrder.getId());
        if (existingWorkOrder == null) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "ERP同步对应的生产工单不存在");
        }
        MesProWorkOrderDO updated = buildUpdatedWorkOrder(existingWorkOrder, productionOrder, productId);
        if (!Objects.equals(existingWorkOrder.getBatchCode(), updated.getBatchCode())
                && completionReceiptMapper.selectFirstByWorkOrderIdForUpdate(existingWorkOrder.getId()) != null) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "工单 " + existingWorkOrder.getCode() + " 已生成正式完工回执，不能通过ERP同步修改批号（"
                            + existingWorkOrder.getBatchCode() + " -> " + updated.getBatchCode() + "）");
        }
        if (!hasWorkOrderChanged(existingWorkOrder, updated)) {
            return;
        }
        if (workOrderMapper.updateErpSnapshot(updated) != 1) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "ERP同步更新生产工单失败: workOrderId=" + existingWorkOrder.getId());
        }
        createScheduleOrderDiffIfNeeded(existingWorkOrder, updated);
    }

    private MesProWorkOrderDO resolveExistingWorkOrder(MesKingdeeProductionOrderSyncRecordDO syncRecord,
                                                       String sourceKey,
                                                       String workOrderCode) {
        MesProWorkOrderDO sourceLinkedWorkOrder = resolveSourceLinkedWorkOrder(syncRecord, sourceKey);
        MesProWorkOrderDO workOrderByCode = selectWorkOrderByCode(workOrderCode, sourceKey);
        if (sourceLinkedWorkOrder != null && workOrderByCode != null
                && !Objects.equals(sourceLinkedWorkOrder.getId(), workOrderByCode.getId())) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "production order source key conflicts with existing work order code: "
                            + sourceKey + " -> " + workOrderCode);
        }
        return sourceLinkedWorkOrder != null ? sourceLinkedWorkOrder : workOrderByCode;
    }

    private MesProWorkOrderDO resolveSourceLinkedWorkOrder(MesKingdeeProductionOrderSyncRecordDO syncRecord,
                                                           String sourceKey) {
        if (syncRecord == null) {
            return null;
        }
        if (syncRecord.getWorkOrderId() == null) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "production order sync record workOrderId is blank: " + syncRecord.getId()
                            + ", sourceKey=" + sourceKey);
        }
        MesProWorkOrderDO workOrder = workOrderMapper.selectById(syncRecord.getWorkOrderId());
        if (workOrder == null) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "production order sync record points to missing work order: " + syncRecord.getId()
                            + ", sourceKey=" + sourceKey);
        }
        return workOrder;
    }

    private MesKingdeeProductionOrderSyncRecordDO selectSyncRecord(ErpKingdeeProductionOrder productionOrder) {
        try {
            return syncRecordMapper.selectBySourceKey(productionOrder.getFid(), productionOrder.getMaterialNumber());
        } catch (TooManyResultsException ex) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "生产订单同步记录重复: sourceFid=" + productionOrder.getFid()
                            + ", sourceMaterialNumber=" + productionOrder.getMaterialNumber()
                            + ", sourceKey=" + buildSourceKey(productionOrder));
        }
    }

    private MesProWorkOrderDO selectWorkOrderByCode(String workOrderCode, String sourceKey) {
        try {
            return workOrderService.getWorkOrder(workOrderCode);
        } catch (TooManyResultsException ex) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "生产工单编码重复: workOrderCode=" + workOrderCode + ", sourceKey=" + sourceKey);
        }
    }

    private MesProWorkOrderSaveReqVO buildCreateReqVO(ErpKingdeeProductionOrder productionOrder, Long productId) {
        MesProWorkOrderSaveReqVO reqVO = new MesProWorkOrderSaveReqVO();
        String workOrderCode = buildWorkOrderCode(productionOrder);
        reqVO.setCode(workOrderCode);
        reqVO.setName(productionOrder.getMaterialName());
        reqVO.setType(MesProWorkOrderTypeEnum.SELF.getType());
        reqVO.setOrderSourceType(resolveSourceType(productionOrder));
        reqVO.setOrderSourceCode(resolveOrderSourceCode(productionOrder, workOrderCode));
        reqVO.setDemandBillNo(resolveDemandBillNo(productionOrder));
        reqVO.setProductId(productId);
        reqVO.setMaterialSpecification(resolveMaterialSpecification(productionOrder));
        reqVO.setQuantity(productionOrder.getQuantity());
        reqVO.setQuantityProduced(BigDecimal.ZERO);
        reqVO.setQuantityChanged(BigDecimal.ZERO);
        reqVO.setQuantityScheduled(BigDecimal.ZERO);
        reqVO.setBatchCode(StrUtil.trimToNull(productionOrder.getBatchNumber()));
        reqVO.setRequestDate(resolveRequestDate(productionOrder));
        reqVO.setRemark("Kingdee K3Cloud production order: " + productionOrder.getBillNo());
        return reqVO;
    }

    private Integer resolveSourceType(ErpKingdeeProductionOrder productionOrder) {
        return StrUtil.isNotBlank(productionOrder.getSourceBillNo())
                ? MesProWorkOrderSourceTypeEnum.ORDER.getType()
                : MesProWorkOrderSourceTypeEnum.STORE.getType();
    }

    private String resolveOrderSourceCode(ErpKingdeeProductionOrder productionOrder, String workOrderCode) {
        String sourceBillNo = StrUtil.trimToNull(productionOrder.getSourceBillNo());
        if (StrUtil.equals(sourceBillNo, workOrderCode)) {
            return null;
        }
        return sourceBillNo;
    }

    private String resolveDemandBillNo(ErpKingdeeProductionOrder productionOrder) {
        return StrUtil.trimToNull(productionOrder.getSourceBillNo());
    }

    private String resolveMaterialSpecification(ErpKingdeeProductionOrder productionOrder) {
        return StrUtil.trimToNull(productionOrder.getMaterialSpecification());
    }

    private LocalDateTime resolveRequestDate(ErpKingdeeProductionOrder productionOrder) {
        if (productionOrder.getPlannedEndDate() != null) {
            return productionOrder.getPlannedEndDate();
        }
        if (productionOrder.getPlannedStartDate() != null) {
            return productionOrder.getPlannedStartDate();
        }
        if (productionOrder.getBillDate() != null) {
            return productionOrder.getBillDate();
        }
        throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                "production order request date is blank for bill " + productionOrder.getBillNo());
    }

    private Long ensureMesItem(ErpKingdeeProductionOrder productionOrder) {
        MesMdItemDO item = selectItemByCode(productionOrder);
        if (item != null) {
            Long unitMeasureId = ensureUnitMeasure(productionOrder);
            if (!Objects.equals(item.getName(), productionOrder.getMaterialName())
                    || !Objects.equals(item.getSpecification(), productionOrder.getMaterialSpecification())
                    || !Objects.equals(item.getUnitMeasureId(), unitMeasureId)) {
                int updated = itemMapper.update(new MesMdItemDO(), new LambdaUpdateWrapper<MesMdItemDO>()
                        .eq(MesMdItemDO::getId, item.getId())
                        .set(MesMdItemDO::getName, productionOrder.getMaterialName())
                        .set(MesMdItemDO::getSpecification, productionOrder.getMaterialSpecification())
                        .set(MesMdItemDO::getUnitMeasureId, unitMeasureId));
                if (updated != 1) {
                    throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                            "ERP同步更新产品失败: materialNumber=" + productionOrder.getMaterialNumber());
                }
            }
            return item.getId();
        }
        item = new MesMdItemDO();
        item.setCode(productionOrder.getMaterialNumber());
        item.setName(productionOrder.getMaterialName());
        item.setSpecification(productionOrder.getMaterialSpecification());
        item.setUnitMeasureId(ensureUnitMeasure(productionOrder));
        item.setItemTypeId(ensureItemType());
        item.setStatus(CommonStatusEnum.ENABLE.getStatus());
        item.setSafeStockFlag(Boolean.FALSE);
        item.setMinStock(BigDecimal.ZERO);
        item.setMaxStock(BigDecimal.ZERO);
        item.setHighValue(Boolean.FALSE);
        item.setBatchFlag(Boolean.FALSE);
        item.setRemark("Kingdee imported item");
        itemMapper.insert(item);
        return item.getId();
    }

    private MesMdItemDO selectItemByCode(ErpKingdeeProductionOrder productionOrder) {
        try {
            return itemMapper.selectByCode(productionOrder.getMaterialNumber());
        } catch (TooManyResultsException ex) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "物料编码重复: materialNumber=" + productionOrder.getMaterialNumber()
                            + ", workOrderCode=" + buildWorkOrderCode(productionOrder));
        }
    }

    private Long ensureItemType() {
        MesMdItemTypeDO itemType = selectDefaultItemType();
        if (itemType != null) {
            return itemType.getId();
        }
        itemType = new MesMdItemTypeDO();
        itemType.setParentId(MesMdItemTypeDO.PARENT_ID_ROOT);
        itemType.setCode(DEFAULT_ITEM_TYPE_CODE);
        itemType.setName(DEFAULT_ITEM_TYPE_NAME);
        itemType.setItemOrProduct(MesMdItemTypeEnum.PRODUCT.getValue());
        itemType.setSort(0);
        itemType.setStatus(CommonStatusEnum.ENABLE.getStatus());
        itemTypeMapper.insert(itemType);
        return itemType.getId();
    }

    private MesMdItemTypeDO selectDefaultItemType() {
        try {
            return itemTypeMapper.selectByParentIdAndCode(MesMdItemTypeDO.PARENT_ID_ROOT, DEFAULT_ITEM_TYPE_CODE);
        } catch (TooManyResultsException ex) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "物料分类编码重复: parentId=" + MesMdItemTypeDO.PARENT_ID_ROOT
                            + ", code=" + DEFAULT_ITEM_TYPE_CODE);
        }
    }

    private Long ensureUnitMeasure(ErpKingdeeProductionOrder productionOrder) {
        String unitCode = StrUtil.trimToNull(productionOrder.getUnitCode());
        String unitName = StrUtil.trimToNull(productionOrder.getUnitName());
        if (unitCode == null || unitName == null) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    (unitCode == null ? "FUnitId.FNumber" : "FUnitId.FName")
                            + " is blank for material " + productionOrder.getMaterialNumber());
        }
        MesMdUnitMeasureDO unitMeasure = selectUnitMeasureByCode(unitCode, productionOrder);
        if (unitMeasure == null) {
            unitMeasure = selectUnitMeasureByName(unitName, productionOrder);
        }
        if (unitMeasure != null) {
            if (!Objects.equals(unitMeasure.getName(), unitName)
                    && unitMeasureMapper.updateById(new MesMdUnitMeasureDO()
                    .setId(unitMeasure.getId()).setName(unitName)) != 1) {
                throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                        "ERP同步更新计量单位失败: unitCode=" + unitCode);
            }
            return unitMeasure.getId();
        }
        unitMeasure = new MesMdUnitMeasureDO();
        unitMeasure.setCode(unitCode);
        unitMeasure.setName(unitName);
        unitMeasure.setPrimaryFlag(Boolean.TRUE);
        unitMeasure.setChangeRate(BigDecimal.ONE);
        unitMeasure.setStatus(CommonStatusEnum.ENABLE.getStatus());
        unitMeasure.setRemark("Kingdee imported unit");
        unitMeasureMapper.insert(unitMeasure);
        return unitMeasure.getId();
    }

    private MesMdUnitMeasureDO selectUnitMeasureByCode(String unitCode, ErpKingdeeProductionOrder productionOrder) {
        try {
            return unitMeasureMapper.selectByCode(unitCode);
        } catch (TooManyResultsException ex) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "计量单位编码重复: unitCode=" + unitCode
                            + ", workOrderCode=" + buildWorkOrderCode(productionOrder));
        }
    }

    private MesMdUnitMeasureDO selectUnitMeasureByName(String unitName, ErpKingdeeProductionOrder productionOrder) {
        try {
            return unitMeasureMapper.selectByName(unitName);
        } catch (TooManyResultsException ex) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "计量单位名称重复: unitName=" + unitName
                            + ", workOrderCode=" + buildWorkOrderCode(productionOrder));
        }
    }

    private void updateWorkOrderStatus(Long workOrderId) {
        MesProWorkOrderDO update = new MesProWorkOrderDO()
                .setId(workOrderId)
                .setStatus(MesProWorkOrderStatusEnum.CONFIRMED.getStatus());
        if (workOrderMapper.updateById(update) != 1) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "ERP同步更新生产工单状态失败: workOrderId=" + workOrderId);
        }
    }

    private String buildWorkOrderCode(ErpKingdeeProductionOrder productionOrder) {
        if (StrUtil.isBlank(productionOrder.getBillNo())) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "production order billNo is blank for fid " + productionOrder.getFid());
        }
        return productionOrder.getBillNo();
    }

    private String buildSourceKey(ErpKingdeeProductionOrder productionOrder) {
        if (StrUtil.isBlank(productionOrder.getFid())) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "production order fid is blank for bill " + productionOrder.getBillNo());
        }
        if (StrUtil.isBlank(productionOrder.getMaterialNumber())) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "production order materialNumber is blank for fid " + productionOrder.getFid());
        }
        return productionOrder.getFid() + ":" + productionOrder.getMaterialNumber();
    }

    private MesProWorkOrderDO buildUpdatedWorkOrder(MesProWorkOrderDO existingWorkOrder,
                                                    ErpKingdeeProductionOrder productionOrder,
                                                    Long productId) {
        String workOrderCode = buildWorkOrderCode(productionOrder);
        return new MesProWorkOrderDO()
                .setId(existingWorkOrder.getId())
                .setCode(workOrderCode)
                .setName(productionOrder.getMaterialName())
                .setType(MesProWorkOrderTypeEnum.SELF.getType())
                .setOrderSourceType(resolveSourceType(productionOrder))
                .setOrderSourceCode(resolveOrderSourceCode(productionOrder, workOrderCode))
                .setDemandBillNo(resolveDemandBillNo(productionOrder))
                .setProductId(productId)
                .setMaterialSpecification(resolveMaterialSpecification(productionOrder))
                .setQuantity(productionOrder.getQuantity())
                .setBatchCode(resolveBatchCode(existingWorkOrder, productionOrder))
                .setWorkshopName(StrUtil.trimToNull(productionOrder.getWorkshopName()))
                .setBomVersion(StrUtil.trimToNull(productionOrder.getBomVersion()))
                .setPickMode(StrUtil.trimToNull(productionOrder.getPickMode()))
                .setAuxiliaryCode(StrUtil.trimToNull(productionOrder.getAuxiliaryCode()))
                .setBusinessStatus(StrUtil.trimToNull(productionOrder.getBusinessStatus()))
                .setDrawingNumber(StrUtil.trimToNull(productionOrder.getDrawingNumber()))
                .setRefNo(StrUtil.trimToNull(productionOrder.getRefNo()))
                .setScheduleStatus(StrUtil.trimToNull(productionOrder.getScheduleStatus()))
                .setPlannedStartTime(productionOrder.getPlannedStartDate())
                .setPlannedEndTime(productionOrder.getPlannedEndDate())
                .setRequestDate(resolveRequestDate(productionOrder))
                .setRemark("Kingdee K3Cloud production order: " + productionOrder.getBillNo());
    }

    private String resolveBatchCode(MesProWorkOrderDO existingWorkOrder, ErpKingdeeProductionOrder productionOrder) {
        String erpBatchCode = StrUtil.trimToNull(productionOrder.getBatchNumber());
        return erpBatchCode != null ? erpBatchCode : StrUtil.trimToNull(existingWorkOrder.getBatchCode());
    }

    private MesProWorkOrderDO buildErpSnapshotUpdate(Long workOrderId,
                                                     ErpKingdeeProductionOrder productionOrder) {
        return new MesProWorkOrderDO()
                .setId(workOrderId)
                .setDemandBillNo(resolveDemandBillNo(productionOrder))
                .setMaterialSpecification(resolveMaterialSpecification(productionOrder))
                .setWorkshopName(StrUtil.trimToNull(productionOrder.getWorkshopName()))
                .setBomVersion(StrUtil.trimToNull(productionOrder.getBomVersion()))
                .setPickMode(StrUtil.trimToNull(productionOrder.getPickMode()))
                .setAuxiliaryCode(StrUtil.trimToNull(productionOrder.getAuxiliaryCode()))
                .setBusinessStatus(StrUtil.trimToNull(productionOrder.getBusinessStatus()))
                .setDrawingNumber(StrUtil.trimToNull(productionOrder.getDrawingNumber()))
                .setRefNo(StrUtil.trimToNull(productionOrder.getRefNo()))
                .setScheduleStatus(StrUtil.trimToNull(productionOrder.getScheduleStatus()))
                .setPlannedStartTime(productionOrder.getPlannedStartDate())
                .setPlannedEndTime(productionOrder.getPlannedEndDate());
    }

    private boolean hasWorkOrderChanged(MesProWorkOrderDO existingWorkOrder, MesProWorkOrderDO updatedWorkOrder) {
        return !Objects.equals(existingWorkOrder.getCode(), updatedWorkOrder.getCode())
                || !Objects.equals(existingWorkOrder.getType(), updatedWorkOrder.getType())
                || !Objects.equals(existingWorkOrder.getName(), updatedWorkOrder.getName())
                || !Objects.equals(existingWorkOrder.getOrderSourceType(), updatedWorkOrder.getOrderSourceType())
                || !Objects.equals(existingWorkOrder.getOrderSourceCode(), updatedWorkOrder.getOrderSourceCode())
                || !Objects.equals(existingWorkOrder.getDemandBillNo(), updatedWorkOrder.getDemandBillNo())
                || !Objects.equals(existingWorkOrder.getProductId(), updatedWorkOrder.getProductId())
                || !Objects.equals(existingWorkOrder.getMaterialSpecification(), updatedWorkOrder.getMaterialSpecification())
                || compareDecimal(existingWorkOrder.getQuantity(), updatedWorkOrder.getQuantity()) != 0
                || !Objects.equals(existingWorkOrder.getBatchCode(), updatedWorkOrder.getBatchCode())
                || !Objects.equals(existingWorkOrder.getWorkshopName(), updatedWorkOrder.getWorkshopName())
                || !Objects.equals(existingWorkOrder.getBomVersion(), updatedWorkOrder.getBomVersion())
                || !Objects.equals(existingWorkOrder.getPickMode(), updatedWorkOrder.getPickMode())
                || !Objects.equals(existingWorkOrder.getAuxiliaryCode(), updatedWorkOrder.getAuxiliaryCode())
                || !Objects.equals(existingWorkOrder.getBusinessStatus(), updatedWorkOrder.getBusinessStatus())
                || !Objects.equals(existingWorkOrder.getDrawingNumber(), updatedWorkOrder.getDrawingNumber())
                || !Objects.equals(existingWorkOrder.getRefNo(), updatedWorkOrder.getRefNo())
                || !Objects.equals(existingWorkOrder.getScheduleStatus(), updatedWorkOrder.getScheduleStatus())
                || !Objects.equals(existingWorkOrder.getPlannedStartTime(), updatedWorkOrder.getPlannedStartTime())
                || !Objects.equals(existingWorkOrder.getPlannedEndTime(), updatedWorkOrder.getPlannedEndTime())
                || !Objects.equals(existingWorkOrder.getRequestDate(), updatedWorkOrder.getRequestDate())
                || !Objects.equals(existingWorkOrder.getRemark(), updatedWorkOrder.getRemark());
    }

    private void createScheduleOrderDiffIfNeeded(MesProWorkOrderDO existingWorkOrder, MesProWorkOrderDO updatedWorkOrder) {
        MesProScheduleOrderDO scheduleOrder = selectEffectiveScheduleOrder(existingWorkOrder);
        if (scheduleOrder == null) {
            return;
        }
        Map<String, Object> oldValue = buildDiffPayload(existingWorkOrder);
        Map<String, Object> newValue = buildDiffPayload(updatedWorkOrder);
        if (Objects.equals(oldValue, newValue)) {
            return;
        }
        scheduleOrderDiffMapper.insert(MesProScheduleOrderDiffDO.builder()
                .scheduleOrderId(scheduleOrder.getId())
                .workOrderId(existingWorkOrder.getId())
                .diffType("ERP_WORK_ORDER_SYNC")
                .oldValueJson(JsonUtils.toJsonString(oldValue))
                .newValueJson(JsonUtils.toJsonString(newValue))
                .status(MesProScheduleOrderDiffStatusEnum.PENDING.getStatus())
                .remark("Kingdee nightly sync detected work order snapshot drift")
                .build());
        scheduleOrderMapper.updateById(new MesProScheduleOrderDO()
                .setId(scheduleOrder.getId())
                .setDiffStatus(MesProScheduleOrderDiffStatusEnum.PENDING.getStatus()));
    }

    private MesProScheduleOrderDO selectEffectiveScheduleOrder(MesProWorkOrderDO existingWorkOrder) {
        try {
            return scheduleOrderMapper.selectEffectiveByWorkOrderId(existingWorkOrder.getId());
        } catch (TooManyResultsException ex) {
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "排产工单有效记录重复: workOrderId=" + existingWorkOrder.getId()
                            + ", workOrderCode=" + existingWorkOrder.getCode());
        }
    }

    private Map<String, Object> buildDiffPayload(MesProWorkOrderDO workOrder) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", workOrder.getName());
        payload.put("orderSourceType", workOrder.getOrderSourceType());
        payload.put("orderSourceCode", workOrder.getOrderSourceCode());
        payload.put("demandBillNo", workOrder.getDemandBillNo());
        payload.put("productId", workOrder.getProductId());
        payload.put("materialSpecification", workOrder.getMaterialSpecification());
        payload.put("quantity", workOrder.getQuantity());
        payload.put("batchCode", workOrder.getBatchCode());
        payload.put("workshopName", workOrder.getWorkshopName());
        payload.put("bomVersion", workOrder.getBomVersion());
        payload.put("pickMode", workOrder.getPickMode());
        payload.put("auxiliaryCode", workOrder.getAuxiliaryCode());
        payload.put("businessStatus", workOrder.getBusinessStatus());
        payload.put("drawingNumber", workOrder.getDrawingNumber());
        payload.put("refNo", workOrder.getRefNo());
        payload.put("scheduleStatus", workOrder.getScheduleStatus());
        payload.put("plannedStartTime", workOrder.getPlannedStartTime());
        payload.put("plannedEndTime", workOrder.getPlannedEndTime());
        payload.put("requestDate", workOrder.getRequestDate());
        payload.put("remark", workOrder.getRemark());
        return payload;
    }

    private void saveOrUpdateSyncRecord(MesKingdeeProductionOrderSyncRecordDO syncRecord,
                                        ErpKingdeeProductionOrder productionOrder,
                                        Long workOrderId) {
        if (syncRecord == null) {
            syncRecordMapper.insert(new MesKingdeeProductionOrderSyncRecordDO()
                    .setSourceFid(productionOrder.getFid())
                    .setSourceBillNo(productionOrder.getBillNo())
                    .setSourceMaterialNumber(productionOrder.getMaterialNumber())
                    .setWorkOrderId(workOrderId)
                    .setSourceCreateTime(productionOrder.getSourceCreateTime()));
            return;
        }
        syncRecordMapper.updateById(new MesKingdeeProductionOrderSyncRecordDO()
                .setId(syncRecord.getId())
                .setSourceBillNo(productionOrder.getBillNo())
                .setSourceMaterialNumber(productionOrder.getMaterialNumber())
                .setWorkOrderId(workOrderId)
                .setSourceCreateTime(productionOrder.getSourceCreateTime()));
    }

    private static final int HISTORY_PAGE_SIZE = 500;

    private void syncInactiveWorkOrders(ErpKingdeeProperties kingdeeProperties,
                                        MesKingdeeProductionOrderSyncResult result,
                                        Set<String> activeWorkOrderCodes) {
        Map<String, List<MesKingdeeProductionOrderSyncRecordDO>> recordsByBillNo = new LinkedHashMap<>();
        Long afterId = null;
        while (true) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("ERP同步已停止");
            }
            var page = syncRecordMapper.selectHistoryPage(afterId, HISTORY_PAGE_SIZE);
            if (page.isEmpty()) break;
            Long lastId = page.get(page.size() - 1).getId();
            if (lastId == null || (afterId != null && lastId <= afterId)) {
                throw new IllegalStateException("生产订单历史关联查询游标未推进");
            }
            collectHistoricalOrders(page, activeWorkOrderCodes, recordsByBillNo);
            if (page.size() < HISTORY_PAGE_SIZE) break;
            afterId = lastId;
        }
        if (recordsByBillNo.isEmpty()) return;
        // Validate all links before asking for statuses. Share one login and de-duplicate across page boundaries.
        List<String> billNosToVerify = new ArrayList<>(recordsByBillNo.keySet());
        List<ErpKingdeeProductionOrder> statusOrders =
                productionOrderClient.fetchProductionOrdersByBillNos(kingdeeProperties, billNosToVerify);
        if (itemExecutor.hasFailures()) return;
        Map<String, ErpKingdeeProductionOrder> statusOrderByBillNo = new LinkedHashMap<>();
        for (ErpKingdeeProductionOrder statusOrder : statusOrders) {
            statusOrderByBillNo.putIfAbsent(statusOrder.getBillNo(), statusOrder);
        }
        Set<Long> changedWorkOrderIds = new LinkedHashSet<>();
        for (String billNo : billNosToVerify) {
            ErpKingdeeProductionOrder statusOrder = statusOrderByBillNo.get(billNo);
            if (statusOrder == null) {
                log.warn("ERP status query did not return historical production order; skipping status reconciliation: billNo={}",
                        billNo);
                continue;
            }
            for (MesKingdeeProductionOrderSyncRecordDO syncRecord : recordsByBillNo.get(billNo)) {
                if (!changedWorkOrderIds.add(syncRecord.getWorkOrderId())) {
                    continue;
                }
                var outcome = itemExecutor.execute(syncRecord.getSourceFid(), billNo, "VERIFY_STATUS", () -> {
                    gxpAuditService.acquireLedgerLock();
                    MesKingdeeProductionOrderSyncResult single = new MesKingdeeProductionOrderSyncResult();
                    syncInactiveWorkOrder(syncRecord, statusOrder, single);
                    return single;
                }, one -> ErpKingdeeSyncRunResult.success(null, 0,
                        one.getUpdatedCount() + one.getFinishedCount() + one.getCanceledCount(), one.getSkippedCount(), 0));
                if (outcome.succeeded()) mergeResult(result, outcome.value());
            }
        }
    }

    private void collectHistoricalOrders(List<MesKingdeeProductionOrderSyncRecordDO> page,
                                         Set<String> activeWorkOrderCodes,
                                         Map<String, List<MesKingdeeProductionOrderSyncRecordDO>> recordsByBillNo) {
        List<MesKingdeeProductionOrderSyncRecordDO> candidates = new ArrayList<>();
        Set<Long> workOrderIds = new LinkedHashSet<>();
        for (var record : page) {
            if (record.getWorkOrderId() == null) {
                throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                        "production order sync record workOrderId is blank: " + record.getId());
            }
            String billNo = StrUtil.trimToNull(record.getSourceBillNo());
            if (billNo == null) {
                throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                        "production order sync record sourceBillNo is blank: " + record.getId());
            }
            if (!activeWorkOrderCodes.contains(billNo)) {
                candidates.add(record);
                workOrderIds.add(record.getWorkOrderId());
            }
        }
        if (workOrderIds.isEmpty()) return;
        Map<Long, MesProWorkOrderDO> orders = new LinkedHashMap<>();
        for (var order : workOrderMapper.selectListByIds(workOrderIds)) {
            orders.put(order.getId(), order);
        }
        for (var record : candidates) {
            MesProWorkOrderDO order = orders.get(record.getWorkOrderId());
            if (order == null) {
                if (workOrderMapper.hasDeletedOrder(record.getWorkOrderId(), null)) continue;
                throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                        "production order sync record points to missing work order: " + record.getId());
            }
            // 已完工工单仍可能被作废，未知状态也需要回查。只排除已取消工单。
            if (!Objects.equals(order.getStatus(), MesProWorkOrderStatusEnum.CANCELED.getStatus())) {
                recordsByBillNo.computeIfAbsent(StrUtil.trim(record.getSourceBillNo()), ignored -> new ArrayList<>())
                        .add(record);
            }
        }
    }

    private void syncInactiveWorkOrder(MesKingdeeProductionOrderSyncRecordDO syncRecord,
                                       ErpKingdeeProductionOrder statusOrder,
                                       MesKingdeeProductionOrderSyncResult result) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectByIdForUpdate(syncRecord.getWorkOrderId());
        if (workOrder == null) {
            if (workOrderMapper.hasDeletedOrder(syncRecord.getWorkOrderId(), null)) {
                result.addSkipped(syncRecord.getSourceFid() + ":" + syncRecord.getSourceMaterialNumber());
                return;
            }
            throw ServiceExceptionUtil.exception(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID,
                    "production order sync record points to missing work order: " + syncRecord.getId());
        }
        if (statusOrder == null) {
            log.warn("ERP status query did not return historical production order; skipping status reconciliation: billNo={}",
                    syncRecord.getSourceBillNo());
            return;
        }
        if (isKingdeeVoided(statusOrder)) {
            cancelSyncedWorkOrder(workOrder, statusOrder.getDocumentStatus(), result);
            return;
        }
        if (isKingdeeFinished(statusOrder)) {
            finishSyncedWorkOrder(workOrder, result);
        }
    }

    private void finishWorkOrderIfKingdeeFinished(ErpKingdeeProductionOrder productionOrder,
                                                  MesProWorkOrderDO workOrder,
                                                  MesKingdeeProductionOrderSyncResult result) {
        if (isKingdeeFinished(productionOrder)) {
            finishSyncedWorkOrder(workOrder, result);
        }
    }

    private boolean isKingdeeVoided(ErpKingdeeProductionOrder statusOrder) {
        return statusOrder != null
                && KINGDEE_VOID_DOCUMENT_STATUS.equals(statusOrder.getDocumentStatus());
    }

    private boolean isKingdeeFinished(ErpKingdeeProductionOrder statusOrder) {
        return statusOrder != null && KINGDEE_FINISHED_STATUS.equals(statusOrder.getStatus());
    }

    @Resource private MesUpstreamWorkOrderStatusApplication upstreamStatusApplication;

    private void cancelSyncedWorkOrder(MesProWorkOrderDO workOrder, String documentStatus,
                                       MesKingdeeProductionOrderSyncResult result) {
        if (Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.CANCELED.getStatus())) {
            return;
        }
        upstreamStatusApplication.applyExplicitVoid(workOrder.getId(), documentStatus);
        result.addCanceled(workOrder.getId());
    }

    private void finishSyncedWorkOrder(MesProWorkOrderDO workOrder,
                                       MesKingdeeProductionOrderSyncResult result) {
        if (Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.FINISHED.getStatus())
                || Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.CANCELED.getStatus())) {
            return;
        }
        if (Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.CONFIRMED.getStatus())) {
            workOrderService.finishWorkOrder(workOrder.getId());
        } else {
            workOrderMapper.updateById(new MesProWorkOrderDO()
                    .setId(workOrder.getId())
                    .setStatus(MesProWorkOrderStatusEnum.FINISHED.getStatus())
                    .setFinishDate(LocalDateTime.now()));
        }
        result.addFinished(workOrder.getId());
    }

    private int compareDecimal(BigDecimal left, BigDecimal right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return -1;
        }
        if (right == null) {
            return 1;
        }
        return left.compareTo(right);
    }


    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public int syncByCode(String code) {
        code = StrUtil.trimToEmpty(code);
        if (code.isEmpty() || code.length() > 100 || code.contains("'")
                || code.chars().anyMatch(Character::isISOControl)) {
            throw ServiceExceptionUtil.exception0(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID.getCode(),
                    "请输入有效的完整生产订单号");
        }
        String targetCode = code;
        // 先独立提交运行记录，再由统一运行器将业务写入和成功结果一起提交。
        // 外层接口事务必须挂起，否则失败回滚会把运行记录一并抹掉。
        ErpKingdeeSyncRunResult result = syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().pageTransactions(true)
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.MANUAL)
                .targetCode(targetCode)
                .build(), context -> syncProductionOrderByCode(targetCode));
        return result.getCreatedCount() + result.getUpdatedCount();
    }

    private ErpKingdeeSyncRunResult syncProductionOrderByCode(String code) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        List<ErpKingdeeProductionOrder> orders;
        try {
            orders = productionOrderClient.fetchProductionOrdersByBillNos(properties, List.of(code));
        } catch (org.springframework.web.client.RestClientException cause) {
            var failure = ServiceExceptionUtil.exception0(
                    cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PRODUCTION_ORDER_REQUEST_FAIL.getCode(),
                    "ERP连接或请求失败，订单尚未同步，请检查ERP服务及网络连接后重试");
            failure.initCause(cause);
            throw failure;
        }
        if (orders.isEmpty()) {
            throw ServiceExceptionUtil.exception0(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID.getCode(),
                    "ERP中未找到生产订单 " + code + "，请检查订单号是否正确");
        }
        var result = sourceLock.withProductionWrite(() -> syncProductionOrders(properties, orders, false));
        if (result.getCreatedCount() + result.getUpdatedCount() == 0) {
            throw ServiceExceptionUtil.exception0(KINGDEE_PRODUCTION_ORDER_RESPONSE_INVALID.getCode(),
                    "ERP生产订单 " + code + " 不可同步，请检查订单是否已作废或已在本地删除");
        }
        return ErpKingdeeSyncRunResult.success(null, result.getCreatedCount(), result.getUpdatedCount(),
                result.getSkippedCount(), 0);
    }

}
