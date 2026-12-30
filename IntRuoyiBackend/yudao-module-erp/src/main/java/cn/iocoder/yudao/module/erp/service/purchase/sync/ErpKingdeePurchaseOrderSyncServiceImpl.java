package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpKingdeePurchaseOrderSyncRecordDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpKingdeeSupplierSyncRecordDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductCategoryMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductUnitMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpKingdeePurchaseOrderSyncRecordMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpKingdeeSupplierSyncRecordMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import cn.iocoder.yudao.module.erp.service.sync.runtime.*;
import jakarta.annotation.Resource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID;

@Service
@Validated
@RequiredArgsConstructor
public class ErpKingdeePurchaseOrderSyncServiceImpl implements ErpKingdeePurchaseOrderSyncService {

    private final ErpKingdeePurchaseOrderClient kingdeePurchaseOrderClient;
    private final ErpKingdeeConfigService kingdeeConfigService;
    private final ErpKingdeePurchaseOrderSyncRecordMapper syncRecordMapper;
    private final ErpPurchaseOrderMapper purchaseOrderMapper;
    private final ErpPurchaseOrderService purchaseOrderService;
    private final ErpSupplierMapper supplierMapper;
    private final ErpKingdeeSupplierSyncRecordMapper supplierSyncRecordMapper;
    private final ErpProductMapper productMapper;
    private final ErpProductCategoryMapper productCategoryMapper;
    private final ErpProductUnitMapper productUnitMapper;

    @Resource
    private ErpKingdeeSyncItemExecutor itemExecutor;

    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private ErpKingdeeSyncRuntimeTransactionService runtimeTransactionService;

    @Resource
    private ErpKingdeeSyncCheckpointService checkpointService;

    @Override
    public ErpKingdeePurchaseOrderSyncResult syncCheckpoint(Long runId, LocalDateTime start, LocalDateTime end) {
        var properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        String source = JsonUtils.toJsonString(java.util.Arrays.asList(properties.getBaseUrl(),
                properties.getAcctId(), properties.getUsername(), properties.getLcid(), ErpKingdeePurchaseOrder.FORM_ID, properties.getPurchaseOrder().getPurchaseOrgNumber(), start, end));
        var checkpoint = checkpointService.open(runId, cn.hutool.crypto.digest.DigestUtil.sha256Hex(source),
                start == null ? "FULL_UPDATE" : "WINDOW_SKIP");
        ErpKingdeePurchaseOrderSyncResult total = new ErpKingdeePurchaseOrderSyncResult();
        if (Boolean.TRUE.equals(checkpoint.getExhausted())) return total;
        long cursor = checkpoint.getCursorJson() == null ? 0 : Long.parseLong(checkpoint.getCursorJson());
        var reader = kingdeePurchaseOrderClient.openPurchaseOrderReader(properties, start == null, start, start == null ? null : end);
        while (true) {
            var batch = reader.apply(cursor);
            if (batch.orders().isEmpty() && batch.failures().isEmpty()) break;
            if (batch.orders().size() + batch.failures().size() != 1) throw new IllegalStateException("Expected exactly one order");
            long next = Long.parseLong(batch.orders().isEmpty() ? batch.failures().get(0).fid() : batch.orders().get(0).getFid());
            if (next <= cursor) throw new IllegalStateException("Order cursor did not advance");
            var item = syncPurchaseOrders(properties, batch, start != null, runId);
            total.setCreatedCount(total.getCreatedCount() + item.getCreatedCount());
            total.setUpdatedCount(total.getUpdatedCount() + item.getUpdatedCount());
            total.setSkippedCount(total.getSkippedCount() + item.getSkippedCount());
            cursor = next;
        }
        checkpointService.finish(runId);
        return total;
    }

    @Override
    public ErpKingdeePurchaseOrderSyncResult syncPurchaseOrders() {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validatePurchaseOrderSyncConfig();
        ErpKingdeePurchaseOrderReadResult purchaseOrders = kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null);
        return syncPurchaseOrders(kingdeeProperties, purchaseOrders, false);
    }

    @Override
    public ErpKingdeePurchaseOrderSyncResult syncAllWithUpdates() {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validatePurchaseOrderSyncConfig();
        return syncPurchaseOrders(properties, kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(properties, true, null, null), false);
    }

    @Override
    public ErpKingdeePurchaseOrderSyncResult syncPurchaseOrdersFullSkipExisting() {
        return syncPurchaseOrdersFullSkipExisting(null, null);
    }

    @Override
    public ErpKingdeePurchaseOrderSyncResult syncPurchaseOrdersFullSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validatePurchaseOrderSyncConfig();
        ErpKingdeePurchaseOrderReadResult purchaseOrders = (windowStart == null ? kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null)
                : kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, windowStart, windowEnd));
        return syncPurchaseOrders(kingdeeProperties, purchaseOrders, true);
    }

    @Override
    public ErpKingdeePurchaseOrderSyncResult syncPurchaseOrdersModifiedBetween(LocalDateTime windowStart,
                                                                               LocalDateTime windowEnd) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validatePurchaseOrderSyncConfig();
        ErpKingdeePurchaseOrderReadResult purchaseOrders = kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, windowStart, windowEnd);
        return syncPurchaseOrders(kingdeeProperties, purchaseOrders, false);
    }

    private ErpKingdeePurchaseOrderSyncResult syncPurchaseOrders(ErpKingdeeProperties kingdeeProperties,
                                                                 ErpKingdeePurchaseOrderReadResult batch,
                                                                 boolean skipExisting) {
        return syncPurchaseOrders(kingdeeProperties, batch, skipExisting, null);
    }

    private ErpKingdeePurchaseOrderSyncResult syncPurchaseOrders(ErpKingdeeProperties kingdeeProperties,
                                                                 ErpKingdeePurchaseOrderReadResult batch,
                                                                 boolean skipExisting, Long checkpointRun) {
        List<ErpKingdeePurchaseOrder> purchaseOrders = batch.orders();
        for (var failure : batch.failures()) {
            reject(checkpointRun, failure.fid(), failure.billNo(), "读取源单", new ErpKingdeeSyncDataException("源单数据校验失败", failure.cause()));
        }
        Map<String, ErpKingdeeMaterialDetail> materialDetails = new HashMap<>();

        ErpKingdeePurchaseOrderSyncResult result = new ErpKingdeePurchaseOrderSyncResult();
        List<ErpKingdeeOrderSyncFailure> failures = new ArrayList<>();
        for (ErpKingdeePurchaseOrder purchaseOrder : purchaseOrders) {
            if (Thread.currentThread().isInterrupted()) { throw new java.util.concurrent.CancellationException("ERP同步已停止"); }
            String[] step = {"读取本地同步关联"};
            try {
                TransactionTemplate transaction = new TransactionTemplate(transactionManager);
                transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                ErpKingdeePurchaseOrderSyncResult single = transaction.execute(status -> {
                ErpKingdeePurchaseOrderSyncResult itemResult = new ErpKingdeePurchaseOrderSyncResult();
                ErpKingdeePurchaseOrderSyncRecordDO syncRecord =
                        syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, purchaseOrder.getFid());
                if (syncRecord != null) {
                    if (skipExisting) {
                        itemResult.addSkipped(purchaseOrder.getFid());
                        recordProgress(itemResult);
                        if (checkpointRun != null) checkpointService.advance(checkpointRun, purchaseOrder.getFid());
                        return itemResult;
                    }
                    step[0] = "更新已有订单及明细";
                    updateExistingPurchaseOrder(kingdeeProperties, purchaseOrder, syncRecord, materialDetails);
                    itemResult.addUpdated(syncRecord.getPurchaseOrderId());
                } else {
                    step[0] = "构建并新增订单";
                    ErpPurchaseOrderSaveReqVO createReqVO = buildCreateReqVO(kingdeeProperties, purchaseOrder, materialDetails);
                    Long purchaseOrderId = purchaseOrderService.createPurchaseOrder(createReqVO);
                    step[0] = "写入源状态及同步记录";
                    updateKingdeeSourceStatus(purchaseOrderId, purchaseOrder);
                    if (isApproved(purchaseOrder)) {
                        purchaseOrderService.updatePurchaseOrderStatus(purchaseOrderId, ErpAuditStatus.APPROVE.getStatus());
                    }
                    syncRecordMapper.insert(buildSyncRecord(purchaseOrder, purchaseOrderId));
                    itemResult.addCreated(purchaseOrderId);
                }
                recordProgress(itemResult);
                if (checkpointRun != null) checkpointService.advance(checkpointRun, purchaseOrder.getFid());
                return itemResult;
                });
                single.getCreatedPurchaseOrderIds().forEach(result::addCreated);
                single.getUpdatedPurchaseOrderIds().forEach(result::addUpdated);
                single.getSkippedSourceFids().forEach(result::addSkipped);
            } catch (java.util.concurrent.CancellationException ex) {
                throw ex;
            } catch (RuntimeException ex) {
                if (!ErpKingdeeSyncFailures.isRecordFailure(ex)) { throw ex; }
                org.slf4j.LoggerFactory.getLogger(ErpKingdeePurchaseOrderSyncServiceImpl.class).error(
                        "ERP订单同步失败 form={} fid={} billNo={} step={} errorType={}",
                        ErpKingdeePurchaseOrder.FORM_ID, purchaseOrder.getFid(), purchaseOrder.getBillNo(),
                        step[0], ex.getClass().getSimpleName());
                reject(checkpointRun, purchaseOrder.getFid(), purchaseOrder.getBillNo(), step[0], ex);
            }
        }

        return result;
    }

    @Override
    public void retryByFid(String fid) {
        var properties = kingdeeConfigService.getEffectiveProperties();
        var order = kingdeePurchaseOrderClient.fetchUniqueByFid(properties, fid);
        if (!fid.equals(order.getFid())) throw new IllegalStateException("源单FID不匹配");
        var result = syncPurchaseOrders(properties, new ErpKingdeePurchaseOrderReadResult(List.of(order), List.of()), false);
        if (result.getCreatedCount()+result.getUpdatedCount()+result.getSkippedCount()!=1)
            throw new IllegalStateException("未确认单条订单的同步结果");
    }

    private void reject(Long runId, String fid, String code, String stage, RuntimeException failure) {
        if (runId == null) itemExecutor.rejectRead(fid, code, stage, failure);
        else itemExecutor.rejectReadAndAdvance(fid, code, stage, failure);
    }

    private void recordProgress(ErpKingdeePurchaseOrderSyncResult result) {
        Long runId = ErpKingdeeOrderSyncContext.getRunId();
        if (runId != null) {
            runtimeTransactionService.recordOrderProgress(runId, ErpKingdeeSyncRunResult.success(null,
                    result.getCreatedCount(), result.getUpdatedCount(), result.getSkippedCount(), 0));
        }
    }

    private void updateExistingPurchaseOrder(ErpKingdeeProperties kingdeeProperties,
                                             ErpKingdeePurchaseOrder purchaseOrder,
                                             ErpKingdeePurchaseOrderSyncRecordDO syncRecord,
                                             Map<String, ErpKingdeeMaterialDetail> materialDetails) {
        Long purchaseOrderId = syncRecord.getPurchaseOrderId();
        purchaseOrderService.lockOrder(purchaseOrderId);
        ErpPurchaseOrderDO localOrder = purchaseOrderService.getPurchaseOrder(purchaseOrderId);
        if (localOrder == null) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "local purchase order is missing for source fid " + purchaseOrder.getFid());
        }
        ErpPurchaseOrderSaveReqVO updateReqVO = buildCreateReqVO(kingdeeProperties, purchaseOrder, materialDetails);
        updateReqVO.setId(purchaseOrderId);
        List<ErpPurchaseOrderSaveReqVO.Item> previousItems = List.of();
        if (purchaseOrderService.getPurchaseOrderItemListByOrderId(purchaseOrderId).stream()
                .anyMatch(item -> StrUtil.isBlank(item.getSourceEntryId()))) {
            if (StrUtil.isBlank(syncRecord.getRawPayload())) {
                throw new IllegalStateException("历史订单缺少原始ERP快照，无法绑定明细EntryID");
            }
            previousItems = buildItems(kingdeeProperties,
                    JsonUtils.parseObject(syncRecord.getRawPayload(), ErpKingdeePurchaseOrder.class), materialDetails);
        }
        purchaseOrderService.updatePurchaseOrderFromKingdee(updateReqVO,
                isApproved(purchaseOrder) ? ErpAuditStatus.APPROVE.getStatus() : ErpAuditStatus.PROCESS.getStatus(), previousItems);
        updateKingdeeSourceStatus(purchaseOrderId, purchaseOrder);

        syncRecordMapper.updateById(new ErpKingdeePurchaseOrderSyncRecordDO()
                .setId(syncRecord.getId())
                .setSourceBillNo(purchaseOrder.getBillNo())
                .setSyncStatus(ErpKingdeePurchaseOrderSyncRecordDO.SYNC_STATUS_SUCCESS)
                .setFailureMessage(null)
                .setRawPayload(JsonUtils.toJsonString(purchaseOrder)));
    }

    private boolean isApproved(ErpKingdeePurchaseOrder purchaseOrder) {
        return "C".equalsIgnoreCase(purchaseOrder.getDocumentStatus());
    }

    private void updateKingdeeSourceStatus(Long purchaseOrderId, ErpKingdeePurchaseOrder purchaseOrder) {
        purchaseOrderMapper.updateById(new ErpPurchaseOrderDO()
                .setId(purchaseOrderId)
                .setKingdeeCloseStatus(purchaseOrder.getCloseStatus())
                .setKingdeeCancelStatus(purchaseOrder.getCancelStatus()));
    }

    private ErpPurchaseOrderSaveReqVO buildCreateReqVO(ErpKingdeeProperties kingdeeProperties,
                                                       ErpKingdeePurchaseOrder kingdeeOrder,
                                                       Map<String, ErpKingdeeMaterialDetail> materialDetails) {
        ErpPurchaseOrderSaveReqVO createReqVO = new ErpPurchaseOrderSaveReqVO();
        createReqVO.setSupplierId(resolveSupplierId(kingdeeProperties, kingdeeOrder));
        createReqVO.setOrderTime(kingdeeOrder.getBillDate());
        createReqVO.setDepositPrice(kingdeeOrder.getDepositAmount());
        createReqVO.setDiscountPercent(BigDecimal.ZERO);
        createReqVO.setRemark("Kingdee K3Cloud采购订单：" + kingdeeOrder.getBillNo());
        createReqVO.setItems(buildItems(kingdeeProperties, kingdeeOrder, materialDetails));
        ErpKingdeeOrderAmounts amounts = new ErpKingdeeOrderAmounts();
        amounts.setProductAmount(kingdeeOrder.getTotalProductAmount());
        amounts.setTaxAmount(kingdeeOrder.getTotalTaxAmount());
        amounts.setTotalAmount(kingdeeOrder.getTotalAmount());
        amounts.setDiscountAmount(kingdeeOrder.getDiscountAmount());
        amounts.setLines(new ArrayList<>());
        for (var line : kingdeeOrder.getLines()) {
            var amount = new ErpKingdeeOrderAmounts.Line();
            amount.setNetAmount(line.getNetAmount());
            amount.setTaxAmount(line.getTaxAmount());
            amount.setTotalAmount(line.getTotalAmount());
            amounts.getLines().add(amount);
        }
        try {
            amounts.validateSourceSnapshot(createReqVO.getItems().size());
        } catch (ErpKingdeeSyncDataException e) {
            throw new ErpKingdeeSyncDataException("采购ERP金额快照不完整: FID=" + kingdeeOrder.getFid()
                    + ", billNo=" + kingdeeOrder.getBillNo() + ", amounts=" + JsonUtils.toJsonString(amounts)
                    + ", reason=" + e.getMessage(), e);
        }
        boolean amountDifference = amounts.getProductAmount().add(amounts.getTaxAmount())
                .compareTo(amounts.getTotalAmount()) != 0
                || amounts.getLines().stream().anyMatch(line -> line.getNetAmount().add(line.getTaxAmount())
                        .compareTo(line.getTotalAmount()) != 0);
        if (amountDifference) {
            org.slf4j.LoggerFactory.getLogger(ErpKingdeePurchaseOrderSyncServiceImpl.class).warn(
                    "采购ERP原值快照金额差异: FID={}, billNo={}, amounts={}",
                    kingdeeOrder.getFid(), kingdeeOrder.getBillNo(), JsonUtils.toJsonString(amounts));
        }
        createReqVO.setDiscountPercent(amounts.discountPercent());
        createReqVO.setKingdeeAmounts(amounts);
        return createReqVO;
    }

    private List<ErpPurchaseOrderSaveReqVO.Item> buildItems(ErpKingdeeProperties kingdeeProperties,
                                                            ErpKingdeePurchaseOrder kingdeeOrder,
                                                            Map<String, ErpKingdeeMaterialDetail> materialDetails) {
        if (CollUtil.isEmpty(kingdeeOrder.getLines())) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "purchase order lines are empty");
        }
        List<ErpPurchaseOrderSaveReqVO.Item> items = new ArrayList<>(kingdeeOrder.getLines().size());
        for (ErpKingdeePurchaseOrder.Line line : kingdeeOrder.getLines()) {
            ErpPurchaseOrderSaveReqVO.Item item = new ErpPurchaseOrderSaveReqVO.Item();
            item.setSourceEntryId(line.getEntryId());
            item.setProductId(resolveProductId(kingdeeProperties, line, materialDetails));
            item.setProductUnitId(StrUtil.isBlank(line.getUnitName()) ? null : ensureOrderUnit(line.getUnitName()));
            // Source drafts may have no unit. Preserve their reported price without inventing a conversion.
            item.setProductPrice(StrUtil.isBlank(line.getUnitName()) || StrUtil.isBlank(line.getPriceUnitName())
                    ? line.getPrice() : ErpKingdeeOrderAmounts.transactionUnitPrice(line.getPrice(), line.getQuantity(),
                    line.getPriceUnitQuantity(), line.getUnitName(), line.getPriceUnitName()));
            item.setCount(line.getQuantity());
            item.setTaxPercent(line.getTaxPercent());
            item.setRemark(line.getRemark());
            items.add(item);
        }
        return items;
    }

    private Long resolveSupplierId(ErpKingdeeProperties kingdeeProperties, ErpKingdeePurchaseOrder kingdeeOrder) {
        if (StrUtil.isBlank(kingdeeOrder.getSupplierNumber())) {
            return null; // Preserve an absent source supplier; do not create a placeholder.
        }
        Long supplierId = kingdeeProperties.getSupplierId(kingdeeOrder.getSupplierNumber());
        if (supplierId != null) {
            return supplierId;
        }
        ErpKingdeeSupplierSyncRecordDO syncRecord =
                supplierSyncRecordMapper.selectBySourceSupplierNumber(kingdeeOrder.getSupplierNumber());
        if (syncRecord != null) {
            return syncRecord.getSupplierId();
        }
        if (StrUtil.isBlank(kingdeeOrder.getSupplierName())) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "supplier name is blank for supplier " + kingdeeOrder.getSupplierNumber());
        }

        ErpSupplierDO supplier = new ErpSupplierDO();
        supplier.setName(kingdeeOrder.getSupplierName());
        supplier.setStatus(CommonStatusEnum.ENABLE.getStatus());
        supplier.setSort(0);
        supplierMapper.insert(supplier);

        ErpKingdeeSupplierSyncRecordDO supplierSyncRecord = new ErpKingdeeSupplierSyncRecordDO();
        supplierSyncRecord.setSourceSupplierNumber(kingdeeOrder.getSupplierNumber());
        supplierSyncRecord.setSourceSupplierName(kingdeeOrder.getSupplierName());
        supplierSyncRecord.setSupplierId(supplier.getId());
        supplierSyncRecordMapper.insert(supplierSyncRecord);
        return supplier.getId();
    }

    private Long resolveProductId(ErpKingdeeProperties kingdeeProperties,
                                  ErpKingdeePurchaseOrder.Line line,
                                  Map<String, ErpKingdeeMaterialDetail> materialDetails) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("采购同步已停止，当前事务回滚");
        }
        if (StrUtil.isBlank(line.getMaterialNumber())) {
            return null; // Source draft lines are retained even when no material is selected.
        }
        Long productId = kingdeeProperties.getProductId(line.getMaterialNumber());
        if (productId != null) {
            return productId;
        }
        ErpProductDO existingProduct = productMapper.selectByBarCode(line.getMaterialNumber());
        if (existingProduct != null) {
            return existingProduct.getId();
        }

        if (productMapper.hasDeletedBarCode(line.getMaterialNumber())) {
            throw new ErpKingdeeSyncDataException("物料已在本地删除，无法自动创建：" + line.getMaterialNumber());
        }
        ErpKingdeeMaterialDetail detail = materialDetails.computeIfAbsent(
                line.getMaterialNumber(),
                key -> fetchMaterialDetail(kingdeeProperties, key));
        if (detail == null) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "material detail is missing for material " + line.getMaterialNumber());
        }
        ErpProductDO product = new ErpProductDO();
        product.setName(resolveProductName(detail, line));
        product.setBarCode(line.getMaterialNumber());
        product.setCategoryId(ensureProductCategory(detail));
        product.setUnitId(ensureProductUnit(detail));
        product.setStatus(CommonStatusEnum.ENABLE.getStatus());
        product.setStandard(detail.getSpecification());
        product.setPurchasePrice(line.getPrice());
        productMapper.insert(product);
        return product.getId();
    }

    private ErpKingdeeMaterialDetail fetchMaterialDetail(ErpKingdeeProperties kingdeeProperties, String materialNumber) {
        Map<String, ErpKingdeeMaterialDetail> details =
                kingdeePurchaseOrderClient.fetchMaterialDetails(kingdeeProperties, List.of(materialNumber));
        return details.get(materialNumber);
    }

    private String resolveProductName(ErpKingdeeMaterialDetail detail, ErpKingdeePurchaseOrder.Line line) {
        String productName = StrUtil.blankToDefault(detail.getMaterialName(), line.getMaterialName());
        if (StrUtil.isBlank(productName)) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "material name is blank for material " + line.getMaterialNumber());
        }
        return productName;
    }

    private Long ensureProductCategory(ErpKingdeeMaterialDetail detail) {
        if (StrUtil.isBlank(detail.getCategoryCode()) || StrUtil.isBlank(detail.getCategoryName())) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "material category is blank for material " + detail.getMaterialNumber());
        }
        ErpProductCategoryDO category = productCategoryMapper.selectByCode(detail.getCategoryCode());
        if (category != null) {
            return category.getId();
        }
        category = new ErpProductCategoryDO();
        category.setParentId(ErpProductCategoryDO.PARENT_ID_ROOT);
        category.setName(detail.getCategoryName());
        category.setCode(detail.getCategoryCode());
        category.setSort(0);
        category.setStatus(CommonStatusEnum.ENABLE.getStatus());
        productCategoryMapper.insert(category);
        return category.getId();
    }

    private Long ensureOrderUnit(String name) {
        if (StrUtil.isBlank(name)) { throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID, "ERP order unit is blank"); }
        ErpProductUnitDO unit = productUnitMapper.selectByName(name);
        if (unit == null) {
            unit = new ErpProductUnitDO();
            unit.setName(name);
            unit.setStatus(CommonStatusEnum.ENABLE.getStatus());
            productUnitMapper.insert(unit);
        }
        return unit.getId();
    }

    private Long ensureProductUnit(ErpKingdeeMaterialDetail detail) {
        if (StrUtil.isBlank(detail.getUnitName())) {
            throw exception(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID,
                    "material unit is blank for material " + detail.getMaterialNumber());
        }
        ErpProductUnitDO unit = productUnitMapper.selectByName(detail.getUnitName());
        if (unit != null) {
            return unit.getId();
        }
        unit = new ErpProductUnitDO();
        unit.setName(detail.getUnitName());
        unit.setStatus(CommonStatusEnum.ENABLE.getStatus());
        productUnitMapper.insert(unit);
        return unit.getId();
    }

    private ErpKingdeePurchaseOrderSyncRecordDO buildSyncRecord(ErpKingdeePurchaseOrder kingdeeOrder,
                                                                Long purchaseOrderId) {
        ErpKingdeePurchaseOrderSyncRecordDO record = new ErpKingdeePurchaseOrderSyncRecordDO();
        record.setSourceFormId(ErpKingdeePurchaseOrder.FORM_ID);
        record.setSourceFid(kingdeeOrder.getFid());
        record.setSourceBillNo(kingdeeOrder.getBillNo());
        record.setPurchaseOrderId(purchaseOrderId);
        record.setSyncStatus(ErpKingdeePurchaseOrderSyncRecordDO.SYNC_STATUS_SUCCESS);
        record.setRawPayload(JsonUtils.toJsonString(kingdeeOrder));
        return record;
    }

}
