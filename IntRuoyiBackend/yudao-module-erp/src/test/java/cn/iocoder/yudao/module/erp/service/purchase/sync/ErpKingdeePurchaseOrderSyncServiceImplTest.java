package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpKingdeePurchaseOrderSyncRecordDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpKingdeeSupplierSyncRecordDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductCategoryMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductUnitMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpKingdeePurchaseOrderSyncRecordMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpKingdeeSupplierSyncRecordMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderServiceImpl;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductUnitService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpKingdeePurchaseOrderSyncServiceImplTest {

    @Mock
    private ErpKingdeePurchaseOrderClient kingdeePurchaseOrderClient;
    @Mock
    private ErpKingdeeConfigService kingdeeConfigService;
    @Mock
    private ErpKingdeePurchaseOrderSyncRecordMapper syncRecordMapper;
    @Mock
    private ErpPurchaseOrderMapper purchaseOrderMapper;
    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpSupplierMapper supplierMapper;
    @Mock
    private ErpKingdeeSupplierSyncRecordMapper supplierSyncRecordMapper;
    @Mock
    private ErpProductMapper productMapper;
    @Mock
    private ErpProductCategoryMapper productCategoryMapper;
    @Mock
    private ErpProductUnitMapper productUnitMapper;

    private ErpKingdeeProperties kingdeeProperties;
    private ErpKingdeePurchaseOrderSyncServiceImpl syncService;

    @org.mockito.Mock
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    @BeforeEach
    void setUp() {
        kingdeeProperties = buildConfiguredProperties();
        when(kingdeeConfigService.getEffectiveProperties()).thenReturn(kingdeeProperties);
        org.mockito.Mockito.lenient().when(productUnitMapper.selectByName("PCS"))
                .thenReturn(new ErpProductUnitDO().setId(40L).setName("PCS"));
        syncService = new ErpKingdeePurchaseOrderSyncServiceImpl(
                kingdeePurchaseOrderClient, kingdeeConfigService, syncRecordMapper, purchaseOrderMapper, purchaseOrderService,
                supplierMapper, supplierSyncRecordMapper, productMapper, productCategoryMapper, productUnitMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "itemExecutor", itemExecutor);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "transactionManager",
                org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));
    }

    @Test
    void invalidPricingUnitRejectsOnlyBadOrderAndSavesFollowingOrder() {
        var bad = buildKingdeeOrder("bad", "BAD", "MAT-001");
        bad.getLines().get(0).setUnitName("PCS");
        bad.getLines().get(0).setPriceUnitName("BOX");
        bad.getLines().get(0).setQuantity(BigDecimal.ZERO);
        var good = buildKingdeeOrder("good", "GOOD", "MAT-001");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null))
                .thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(bad, good), List.of()));
        when(purchaseOrderService.createPurchaseOrder(any(ErpPurchaseOrderSaveReqVO.class))).thenReturn(501L);
        var result = syncService.syncPurchaseOrders();
        assertEquals(1, result.getCreatedCount());
        verify(itemExecutor).rejectRead(eq("bad"), eq("BAD"), any(),
                org.mockito.ArgumentMatchers.isA(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException.class));
        verify(purchaseOrderService).createPurchaseOrder(any(ErpPurchaseOrderSaveReqVO.class));
    }

    @Test
    void databaseConnectionFailureStopsBatchInsteadOfRejectingRecord() {
        var source = new ErpKingdeePurchaseOrder();
        source.setFid("fatal");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null))
                .thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(source), List.of()));
        var failure = new org.springframework.dao.DataAccessResourceFailureException("database unavailable");
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "fatal")).thenThrow(failure);
        org.junit.jupiter.api.Assertions.assertSame(failure, org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.dao.DataAccessResourceFailureException.class, syncService::syncPurchaseOrders));
        org.mockito.Mockito.verifyNoInteractions(itemExecutor);
    }

    @Test
    void batchFailureRollsBackOnlyFailedOrderAndContinues() {
        var manager = org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "transactionManager", manager);
        var first = new ErpKingdeePurchaseOrder();
        first.setFid("bad");
        first.setBillNo("BAD");
        var second = new ErpKingdeePurchaseOrder();
        second.setFid("existing");
        second.setBillNo("EXISTING");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(first, second), List.of()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "bad"))
                .thenThrow(new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("broken source"));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "existing"))
                .thenReturn(new ErpKingdeePurchaseOrderSyncRecordDO());
        syncService.syncPurchaseOrdersFullSkipExisting();
        verify(itemExecutor).rejectRead(eq("bad"), eq("BAD"), any(), any());
        verify(manager).rollback(org.mockito.ArgumentMatchers.any());
        verify(manager).commit(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void syncPurchaseOrders_observesStopBeforeWritingNextOrder() {
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null))
                .thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(buildKingdeeOrder("10001", "PO20260512001", "MAT-001")), List.of()));
        Thread.currentThread().interrupt();
        try {
            org.junit.jupiter.api.Assertions.assertThrows(java.util.concurrent.CancellationException.class,
                    () -> syncService.syncPurchaseOrders());
            verifyNoInteractions(purchaseOrderService, productMapper);
            verify(syncRecordMapper, never()).insert(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void syncPurchaseOrders_createsLocalPurchaseOrderAndRecord() {
        ErpKingdeePurchaseOrder kingdeeOrder = buildKingdeeOrder("10001", "PO20260512001", "MAT-001");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(kingdeeOrder), List.of()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001")).thenReturn(null);
        when(purchaseOrderService.createPurchaseOrder(any(ErpPurchaseOrderSaveReqVO.class))).thenReturn(501L);

        ErpKingdeePurchaseOrderSyncResult result = syncService.syncPurchaseOrders();

        assertEquals(1, result.getCreatedCount());
        assertEquals(0, result.getSkippedCount());
        assertEquals(List.of(501L), result.getCreatedPurchaseOrderIds());

        ArgumentCaptor<ErpPurchaseOrderSaveReqVO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderSaveReqVO.class);
        verify(purchaseOrderService).createPurchaseOrder(orderCaptor.capture());
        ErpPurchaseOrderSaveReqVO createReqVO = orderCaptor.getValue();
        assertEquals(10L, createReqVO.getSupplierId());
        assertEquals(new BigDecimal("10"), createReqVO.getDepositPrice());
        assertEquals(new BigDecimal("60.12"), createReqVO.getKingdeeAmounts().getTotalAmount());
        assertEquals(LocalDateTime.of(2026, 5, 12, 9, 30), createReqVO.getOrderTime());
        assertEquals(1, createReqVO.getItems().size());
        assertEquals(20L, createReqVO.getItems().get(0).getProductId());
        assertEquals(new BigDecimal("3.500"), createReqVO.getItems().get(0).getCount());
        assertEquals(new BigDecimal("15.20"), createReqVO.getItems().get(0).getProductPrice());
        assertEquals(new BigDecimal("13"), createReqVO.getItems().get(0).getTaxPercent());

        ArgumentCaptor<ErpKingdeePurchaseOrderSyncRecordDO> recordCaptor =
                ArgumentCaptor.forClass(ErpKingdeePurchaseOrderSyncRecordDO.class);
        verify(syncRecordMapper).insert(recordCaptor.capture());
        ErpKingdeePurchaseOrderSyncRecordDO syncRecord = recordCaptor.getValue();
        assertEquals(ErpKingdeePurchaseOrder.FORM_ID, syncRecord.getSourceFormId());
        assertEquals("10001", syncRecord.getSourceFid());
        assertEquals("PO20260512001", syncRecord.getSourceBillNo());
        assertEquals(501L, syncRecord.getPurchaseOrderId());
        assertEquals(ErpKingdeePurchaseOrderSyncRecordDO.SYNC_STATUS_SUCCESS, syncRecord.getSyncStatus());
    }

    @Test
    void fullHistoryCreatesSourceDraftWithoutInventingSupplierMaterialOrUnit() {
        var order = buildKingdeeOrder("158553", "test", "MAT-001");
        order.setDocumentStatus("Z");
        order.setSupplierNumber(null);
        order.setSupplierName(null);
        order.getLines().get(0).setMaterialNumber(null);
        order.getLines().get(0).setMaterialName(null);
        order.getLines().get(0).setUnitName(null);
        order.getLines().get(0).setPriceUnitName(null);
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, true, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(order), List.of()));
        when(purchaseOrderService.createPurchaseOrder(any())).thenReturn(501L);
        var result = syncService.syncAllWithUpdates();
        assertEquals(1, result.getCreatedCount());
        assertEquals(0, result.getSkippedCount());
        var request = ArgumentCaptor.forClass(ErpPurchaseOrderSaveReqVO.class);
        verify(purchaseOrderService).createPurchaseOrder(request.capture());
        org.junit.jupiter.api.Assertions.assertNull(request.getValue().getSupplierId());
        org.junit.jupiter.api.Assertions.assertNull(request.getValue().getItems().get(0).getProductId());
        org.junit.jupiter.api.Assertions.assertNull(request.getValue().getItems().get(0).getProductUnitId());
        assertEquals(order.getLines().get(0).getPrice(), request.getValue().getItems().get(0).getProductPrice());
        verify(purchaseOrderService, never()).updatePurchaseOrderStatus(any(), any());
        org.mockito.Mockito.verifyNoInteractions(supplierMapper, supplierSyncRecordMapper, productMapper, productUnitMapper);
        verify(syncRecordMapper).insert(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
    }

    @Test
    void syncPurchaseOrders_updatesExistingSourceRecord() {
        ErpKingdeePurchaseOrder kingdeeOrder = buildKingdeeOrder("10001", "PO20260512001", "MAT-001");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(kingdeeOrder), List.of()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001"))
                .thenReturn(new ErpKingdeePurchaseOrderSyncRecordDO().setId(301L).setPurchaseOrderId(501L));
        when(purchaseOrderService.getPurchaseOrder(501L))
                .thenReturn(new ErpPurchaseOrderDO().setId(501L).setStatus(ErpAuditStatus.PROCESS.getStatus()));

        ErpKingdeePurchaseOrderSyncResult result = syncService.syncPurchaseOrders();

        assertEquals(0, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        assertEquals(0, result.getSkippedCount());
        verify(purchaseOrderService, never()).createPurchaseOrder(any());
        verify(purchaseOrderService).updatePurchaseOrderFromKingdee(any(ErpPurchaseOrderSaveReqVO.class), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyList());
        var lockOrder = org.mockito.Mockito.inOrder(purchaseOrderService);
        lockOrder.verify(purchaseOrderService).lockOrder(org.mockito.ArgumentMatchers.anyLong());
        lockOrder.verify(purchaseOrderService).getPurchaseOrder(org.mockito.ArgumentMatchers.anyLong());
        lockOrder.verify(purchaseOrderService).getPurchaseOrderItemListByOrderId(org.mockito.ArgumentMatchers.anyLong());
        lockOrder.verify(purchaseOrderService).updatePurchaseOrderFromKingdee(any(ErpPurchaseOrderSaveReqVO.class), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyList());

        verify(syncRecordMapper, never()).insert(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
    }

    @Test
    void syncAllWithUpdates_readsFullHistoryAndUpdatesExistingSourceRecord() {
        ErpKingdeePurchaseOrder kingdeeOrder = buildKingdeeOrder("10001", "PO20260512001", "MAT-001");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, true, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(kingdeeOrder), List.of()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001"))
                .thenReturn(new ErpKingdeePurchaseOrderSyncRecordDO().setId(301L).setPurchaseOrderId(501L));
        when(purchaseOrderService.getPurchaseOrder(501L))
                .thenReturn(new ErpPurchaseOrderDO().setId(501L).setStatus(ErpAuditStatus.PROCESS.getStatus()));

        ErpKingdeePurchaseOrderSyncResult result = syncService.syncAllWithUpdates();

        assertEquals(0, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        assertEquals(0, result.getSkippedCount());
        verify(purchaseOrderService, never()).createPurchaseOrder(any());
        verify(purchaseOrderService).updatePurchaseOrderFromKingdee(any(ErpPurchaseOrderSaveReqVO.class), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyList());
        verify(syncRecordMapper, never()).insert(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
    }

    @Test
    void syncPurchaseOrdersModifiedBetween_usesModifyTimeWindowAndUpdatesExistingSourceRecord() {
        LocalDateTime windowStart = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeePurchaseOrder kingdeeOrder = buildKingdeeOrder("10001", "PO20260512001", "MAT-001");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, windowStart, windowEnd))
                .thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(kingdeeOrder), List.of()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001"))
                .thenReturn(new ErpKingdeePurchaseOrderSyncRecordDO().setId(301L).setPurchaseOrderId(501L));
        when(purchaseOrderService.getPurchaseOrder(501L))
                .thenReturn(new ErpPurchaseOrderDO().setId(501L).setStatus(ErpAuditStatus.PROCESS.getStatus()));

        ErpKingdeePurchaseOrderSyncResult result = syncService.syncPurchaseOrdersModifiedBetween(windowStart, windowEnd);

        assertEquals(0, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        assertEquals(0, result.getSkippedCount());
        verify(kingdeePurchaseOrderClient).fetchPurchaseOrderBatch(kingdeeProperties, false, windowStart, windowEnd);
        verify(kingdeePurchaseOrderClient, never()).fetchPurchaseOrderBatch(kingdeeProperties, false, null, null);
        verify(purchaseOrderService, never()).createPurchaseOrder(any());
        verify(purchaseOrderService).updatePurchaseOrderFromKingdee(any(ErpPurchaseOrderSaveReqVO.class), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyList());
        verify(syncRecordMapper, never()).insert(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
    }

    @Test
    void syncPurchaseOrdersModifiedBetween_updatesExistingSourceRecordAndRestoresApprovedStatus() {
        LocalDateTime windowStart = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeePurchaseOrder kingdeeOrder = buildKingdeeOrder("10001", "PO20260512001", "MAT-001");
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, windowStart, windowEnd))
                .thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(kingdeeOrder), List.of()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001"))
                .thenReturn(new ErpKingdeePurchaseOrderSyncRecordDO()
                        .setId(301L)
                        .setPurchaseOrderId(501L));
        when(purchaseOrderService.getPurchaseOrder(501L))
                .thenReturn(new ErpPurchaseOrderDO().setId(501L).setStatus(ErpAuditStatus.APPROVE.getStatus()));

        ErpKingdeePurchaseOrderSyncResult result = syncService.syncPurchaseOrdersModifiedBetween(windowStart, windowEnd);

        assertEquals(0, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        assertEquals(0, result.getSkippedCount());
        ArgumentCaptor<ErpPurchaseOrderSaveReqVO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderSaveReqVO.class);
        verify(purchaseOrderService).updatePurchaseOrderFromKingdee(orderCaptor.capture(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyList());
        assertEquals(501L, orderCaptor.getValue().getId());
        assertEquals(10L, orderCaptor.getValue().getSupplierId());
        assertEquals(20L, orderCaptor.getValue().getItems().get(0).getProductId());
        verify(purchaseOrderService, never()).updatePurchaseOrderStatus(any(), any());
        ArgumentCaptor<ErpPurchaseOrderDO> statusCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).updateById(statusCaptor.capture());
        assertEquals("B", statusCaptor.getValue().getKingdeeCloseStatus());
        assertEquals("A", statusCaptor.getValue().getKingdeeCancelStatus());
        verify(syncRecordMapper).updateById(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
        verify(syncRecordMapper, never()).insert(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
    }

    @Test
    void syncPurchaseOrders_missingBaseUrlFailsBeforeExternalCall() {
        kingdeeProperties.setBaseUrl("");

        assertServiceException(() -> syncService.syncPurchaseOrders(),
                ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_CONFIG_MISSING,
                "yudao.erp.kingdee.base-url");
        verifyNoInteractions(kingdeePurchaseOrderClient, syncRecordMapper, purchaseOrderService);
    }

    @Test
    void syncPurchaseOrders_missingMaterialDetailFailsWithoutCreatingOrder() {
        ErpKingdeePurchaseOrder kingdeeOrder = buildKingdeeOrder("10001", "PO20260512001", "MAT-NO-MAP");
        kingdeeProperties.getPurchaseOrder().setSupplierMappings(Map.of());
        kingdeeProperties.getPurchaseOrder().setMaterialMappings(Map.of());
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(kingdeeOrder), List.of()));
        when(kingdeePurchaseOrderClient.fetchMaterialDetails(eq(kingdeeProperties), any())).thenReturn(Map.of());
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001")).thenReturn(null);
        when(supplierSyncRecordMapper.selectBySourceSupplierNumber("SUP-001"))
                .thenReturn(new ErpKingdeeSupplierSyncRecordDO().setSupplierId(10L));
        when(productMapper.selectByBarCode("MAT-NO-MAP")).thenReturn(null);

        syncService.syncPurchaseOrders();
        verify(itemExecutor).rejectRead(eq("10001"), eq("PO20260512001"), any(), any());
        verify(purchaseOrderService, never()).createPurchaseOrder(any());
        verify(syncRecordMapper, never()).insert(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
    }

    @Test
    void syncPurchaseOrders_autoProvisionsMissingSupplierAndProductMasters() {
        ErpKingdeePurchaseOrder kingdeeOrder = buildKingdeeOrder("10001", "PO20260512001", "MAT-001");
        kingdeeProperties.getPurchaseOrder().setSupplierMappings(Map.of());
        kingdeeProperties.getPurchaseOrder().setMaterialMappings(Map.of());
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(kingdeeOrder), List.of()));
        when(kingdeePurchaseOrderClient.fetchMaterialDetails(eq(kingdeeProperties), any()))
                .thenReturn(Map.of("MAT-001", buildMaterialDetail()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001")).thenReturn(null);
        when(supplierSyncRecordMapper.selectBySourceSupplierNumber("SUP-001")).thenReturn(null);
        when(productMapper.selectByBarCode("MAT-001")).thenReturn(null);
        when(productCategoryMapper.selectByCode("CHLB05_SYS")).thenReturn(null);
        when(productUnitMapper.selectByName("PCS")).thenReturn(null);
        when(purchaseOrderService.createPurchaseOrder(any(ErpPurchaseOrderSaveReqVO.class))).thenReturn(501L);
        doAnswer(invocation -> {
            ErpSupplierDO supplier = invocation.getArgument(0);
            supplier.setId(10L);
            return 1;
        }).when(supplierMapper).insert(any(ErpSupplierDO.class));
        doAnswer(invocation -> {
            ErpProductCategoryDO category = invocation.getArgument(0);
            category.setId(30L);
            return 1;
        }).when(productCategoryMapper).insert(any(ErpProductCategoryDO.class));
        doAnswer(invocation -> {
            ErpProductUnitDO unit = invocation.getArgument(0);
            unit.setId(40L);
            when(productUnitMapper.selectByName("PCS")).thenReturn(unit);
            return 1;
        }).when(productUnitMapper).insert(any(ErpProductUnitDO.class));
        doAnswer(invocation -> {
            ErpProductDO product = invocation.getArgument(0);
            product.setId(20L);
            return 1;
        }).when(productMapper).insert(any(ErpProductDO.class));

        ErpKingdeePurchaseOrderSyncResult result = syncService.syncPurchaseOrders();

        assertEquals(1, result.getCreatedCount());
        ArgumentCaptor<ErpPurchaseOrderSaveReqVO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderSaveReqVO.class);
        verify(purchaseOrderService).createPurchaseOrder(orderCaptor.capture());
        ErpPurchaseOrderSaveReqVO createReqVO = orderCaptor.getValue();
        assertEquals(10L, createReqVO.getSupplierId());
        assertEquals(new BigDecimal("10"), createReqVO.getDepositPrice());
        assertEquals(new BigDecimal("60.12"), createReqVO.getKingdeeAmounts().getTotalAmount());
        assertEquals(20L, createReqVO.getItems().get(0).getProductId());
        verify(supplierMapper).insert(any(ErpSupplierDO.class));
        verify(supplierSyncRecordMapper).insert(any(ErpKingdeeSupplierSyncRecordDO.class));
        verify(productCategoryMapper).insert(any(ErpProductCategoryDO.class));
        verify(productUnitMapper).insert(any(ErpProductUnitDO.class));
        verify(productMapper).insert(any(ErpProductDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,false", "true,false", "false,true", "true,true"})
    void sourceAmountDifferencesArePreservedAndReportedOnCreateAndUpdate(boolean updating, boolean headerOnly) {
        var source = buildKingdeeOrder("264222", "881CGDD31637", "MAT-001");
        source.setTotalProductAmount(BigDecimal.ZERO);
        source.setTotalTaxAmount(BigDecimal.ZERO);
        source.setTotalAmount(new BigDecimal("448.25"));
        source.getLines().get(0).setNetAmount(BigDecimal.ZERO);
        source.getLines().get(0).setTaxAmount(BigDecimal.ZERO);
        source.getLines().get(0).setTotalAmount(headerOnly ? BigDecimal.ZERO : new BigDecimal("448.25"));
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, null, null)).thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(source), List.of()));
        if (updating) {
            when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "264222"))
                    .thenReturn(new ErpKingdeePurchaseOrderSyncRecordDO().setId(301L).setPurchaseOrderId(501L));
            when(purchaseOrderService.getPurchaseOrder(501L))
                    .thenReturn(new ErpPurchaseOrderDO().setId(501L).setStatus(ErpAuditStatus.PROCESS.getStatus()));
        } else {
            when(purchaseOrderService.createPurchaseOrder(any(ErpPurchaseOrderSaveReqVO.class))).thenReturn(501L);
        }
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(ErpKingdeePurchaseOrderSyncServiceImpl.class);
        var logs = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        logs.start();
        logger.addAppender(logs);
        try {
            var result = syncService.syncPurchaseOrders();
            assertEquals(updating ? 0 : 1, result.getCreatedCount());
            assertEquals(updating ? 1 : 0, result.getUpdatedCount());
            var request = ArgumentCaptor.forClass(ErpPurchaseOrderSaveReqVO.class);
            var record = ArgumentCaptor.forClass(ErpKingdeePurchaseOrderSyncRecordDO.class);
            if (updating) {
                verify(purchaseOrderService).updatePurchaseOrderFromKingdee(request.capture(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyList());
                verify(syncRecordMapper).updateById(record.capture());
            } else {
                verify(purchaseOrderService).createPurchaseOrder(request.capture());
                verify(syncRecordMapper).insert(record.capture());
            }
            assertEquals(BigDecimal.ZERO, request.getValue().getKingdeeAmounts().getProductAmount());
            assertEquals(BigDecimal.ZERO, request.getValue().getKingdeeAmounts().getTaxAmount());
            assertEquals(new BigDecimal("448.25"), request.getValue().getKingdeeAmounts().getTotalAmount());
            var persistedSource = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(
                    record.getValue().getRawPayload(), ErpKingdeePurchaseOrder.class);
            assertEquals(new BigDecimal("448.25"), persistedSource.getTotalAmount());
            assertEquals(source.getLines().get(0).getTotalAmount(), persistedSource.getLines().get(0).getTotalAmount());
            assertEquals(1, logs.list.stream().filter(event -> event.getLevel() == ch.qos.logback.classic.Level.WARN
                    && event.getFormattedMessage().contains("采购ERP原值快照金额差异")
                    && event.getFormattedMessage().contains("264222")
                    && event.getFormattedMessage().contains("881CGDD31637")
                    && event.getFormattedMessage().contains("448.25")).count());
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }

    @Test
    void incrementalSyncUsesRealOrderServiceToUpdateApprovedOrderWithLegacyNullQuantities() {
        var realService = new ErpPurchaseOrderServiceImpl();
        var itemMapper = org.mockito.Mockito.mock(ErpPurchaseOrderItemMapper.class);
        when(itemMapper.updateSourceItem(any(), eq(501L))).thenReturn(1);
        var inMapper = org.mockito.Mockito.mock(ErpPurchaseInMapper.class);
        var returnMapper = org.mockito.Mockito.mock(ErpPurchaseReturnMapper.class);
        var productService = org.mockito.Mockito.mock(ErpProductService.class);
        var unitService = org.mockito.Mockito.mock(ErpProductUnitService.class);
        ReflectionTestUtils.setField(realService, "purchaseOrderMapper", purchaseOrderMapper);
        ReflectionTestUtils.setField(realService, "purchaseOrderItemMapper", itemMapper);
        ReflectionTestUtils.setField(realService, "purchaseInMapper", inMapper);
        ReflectionTestUtils.setField(realService, "purchaseReturnMapper", returnMapper);
        ReflectionTestUtils.setField(realService, "purchaseInItemMapper", org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper.class));
        ReflectionTestUtils.setField(realService, "purchaseReturnItemMapper", org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper.class));
        ReflectionTestUtils.setField(realService, "productService", productService);
        ReflectionTestUtils.setField(realService, "productUnitService", unitService);
        ReflectionTestUtils.setField(realService, "supplierService", org.mockito.Mockito.mock(ErpSupplierService.class));
        syncService = new ErpKingdeePurchaseOrderSyncServiceImpl(
                kingdeePurchaseOrderClient, kingdeeConfigService, syncRecordMapper, purchaseOrderMapper, realService,
                supplierMapper, supplierSyncRecordMapper, productMapper, productCategoryMapper, productUnitMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "transactionManager",
                org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));

        var order = new ErpPurchaseOrderDO().setId(501L).setStatus(20); // Production failure: both totals are null.
        when(purchaseOrderMapper.selectById(501L)).thenReturn(order);
        when(purchaseOrderMapper.selectByIdForUpdate(501L)).thenReturn(order);
        when(purchaseOrderMapper.updateByIdAndStatus(eq(501L), any(), any())).thenAnswer(call -> {
            assertEquals(order.getStatus(), call.getArgument(1));
            var update = call.getArgument(2, ErpPurchaseOrderDO.class);
            order.setStatus(update.getStatus());
            if (update.getInCount() != null) {
                order.setInCount(update.getInCount()).setReturnCount(update.getReturnCount());
            }
            return 1;
        });
        when(unitService.getProductUnitMap(java.util.Set.of(40L)))
                .thenReturn(Map.of(40L, new ErpProductUnitDO().setId(40L)));
        when(productService.getProduct(20L)).thenReturn(new ErpProductDO().setId(20L));
        when(itemMapper.selectListByOrderId(501L)).thenReturn(List.of(
                new ErpPurchaseOrderItemDO().setId(701L).setOrderId(501L).setSourceEntryId("entry-1")));
        var start = LocalDateTime.of(2026, 11, 24, 2, 0);
        var end = start.plusHours(1);
        when(kingdeePurchaseOrderClient.fetchPurchaseOrderBatch(kingdeeProperties, false, start, end))
                .thenReturn(new ErpKingdeePurchaseOrderReadResult(List.of(buildKingdeeOrder("10001", "PO20260512001", "MAT-001")), List.of()));
        when(syncRecordMapper.selectBySourceKey(ErpKingdeePurchaseOrder.FORM_ID, "10001"))
                .thenReturn(new ErpKingdeePurchaseOrderSyncRecordDO().setId(301L).setPurchaseOrderId(501L));

        var result = syncService.syncPurchaseOrdersModifiedBetween(start, end);

        assertEquals(1, result.getUpdatedCount());
        assertEquals(20, order.getStatus());
        assertEquals(BigDecimal.ZERO, order.getInCount());
        assertEquals(BigDecimal.ZERO, order.getReturnCount());
        verify(inMapper).selectListByOrderId(501L);
        verify(returnMapper).selectListByOrderId(501L);
        verify(itemMapper, never()).insertBatch(org.mockito.ArgumentMatchers.<java.util.Collection<ErpPurchaseOrderItemDO>>any());
        verify(itemMapper, never()).deleteByIds(any());
        verify(itemMapper).updateSourceItem(org.mockito.ArgumentMatchers.<ErpPurchaseOrderItemDO>argThat(row ->
                row.getId().equals(701L) && BigDecimal.ZERO.equals(row.getInCount())), eq(501L));
        verify(syncRecordMapper).updateById(any(ErpKingdeePurchaseOrderSyncRecordDO.class));
        verifyNoInteractions(purchaseOrderService);
    }

    private static ErpKingdeeProperties buildConfiguredProperties() {
        ErpKingdeeProperties properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://k3.example.com/K3Cloud");
        properties.setAcctId("acct");
        properties.setUsername("kingdee-user");
        properties.setPassword("kingdee-password");
        properties.setLcid(2052);

        ErpKingdeeProperties.PurchaseOrderProperties purchaseOrder = new ErpKingdeeProperties.PurchaseOrderProperties();
        purchaseOrder.setPurchaseOrgNumber("881");
        purchaseOrder.setQueryDays(1);
        purchaseOrder.setQueryLimit(200);
        purchaseOrder.setSupplierMappings(Map.of("SUP-001", 10L));
        purchaseOrder.setMaterialMappings(Map.of("MAT-001", 20L));
        properties.setPurchaseOrder(purchaseOrder);
        return properties;
    }

    private static ErpKingdeePurchaseOrder buildKingdeeOrder(String fid, String billNo, String materialNumber) {
        ErpKingdeePurchaseOrder.Line line = new ErpKingdeePurchaseOrder.Line();
        line.setEntryId("entry-1");
        line.setUnitName("PCS");
        line.setPriceUnitName("PCS");
        line.setNetAmount(new BigDecimal("53.20"));
        line.setTaxAmount(new BigDecimal("6.92"));
        line.setTotalAmount(new BigDecimal("60.12"));
        line.setMaterialNumber(materialNumber);
        line.setMaterialName("Material A");
        line.setQuantity(new BigDecimal("3.500"));
        line.setPriceUnitQuantity(line.getQuantity());
        line.setPrice(new BigDecimal("15.20"));
        line.setTaxPercent(new BigDecimal("13"));
        line.setRemark("Line remark");

        ErpKingdeePurchaseOrder order = new ErpKingdeePurchaseOrder();
        order.setFid(fid);
        order.setBillNo(billNo);
        order.setBillDate(LocalDateTime.of(2026, 5, 12, 9, 30));
        order.setDocumentStatus("C");
        order.setCloseStatus("B");
        order.setCancelStatus("A");
        order.setSupplierNumber("SUP-001");
        order.setSupplierName("Supplier A");
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setDepositAmount(new BigDecimal("10"));
        order.setTotalProductAmount(new BigDecimal("53.20"));
        order.setTotalTaxAmount(new BigDecimal("6.92"));
        order.setTotalAmount(new BigDecimal("60.12"));
        order.setLines(List.of(line));
        return order;
    }

    private static ErpKingdeeMaterialDetail buildMaterialDetail() {
        ErpKingdeeMaterialDetail detail = new ErpKingdeeMaterialDetail();
        detail.setMaterialNumber("MAT-001");
        detail.setMaterialName("Material A");
        detail.setSpecification("12ml");
        detail.setCategoryCode("CHLB05_SYS");
        detail.setCategoryName("Finished Goods");
        detail.setUnitName("PCS");
        return detail;
    }

}
