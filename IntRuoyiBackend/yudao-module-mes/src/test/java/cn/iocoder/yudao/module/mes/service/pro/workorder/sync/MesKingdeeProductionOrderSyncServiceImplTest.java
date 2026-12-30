package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionOrder;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionOrderClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncContext;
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
import cn.iocoder.yudao.module.mes.enums.pro.MesProScheduleOrderDiffStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderSourceTypeEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesKingdeeProductionOrderSyncServiceImplTest {

    @Mock
    private ErpKingdeeProductionOrderClient productionOrderClient;
    @Mock
    private ErpKingdeeConfigService kingdeeConfigService;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesProWorkOrderMapper workOrderMapper;
    @Mock
    private MesKingdeeProductionOrderSyncRecordMapper syncRecordMapper;
    @Mock
    private MesProScheduleOrderMapper scheduleOrderMapper;
    @Mock
    private MesProScheduleOrderDiffMapper scheduleOrderDiffMapper;
    @Mock
    private MesMdItemMapper itemMapper;
    @Mock
    private MesMdItemTypeMapper itemTypeMapper;
    @Mock
    private MesMdUnitMeasureMapper unitMeasureMapper;

    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper completionReceiptMapper;

    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper activeOrderMapper;

    private ErpKingdeeProperties kingdeeProperties;
    private MesKingdeeProductionOrderSyncServiceImpl syncService;
    @Mock private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService syncRuntimeService;
    @Mock private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService gxpAuditService;

    @Mock
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;

    private final java.util.List<cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult> itemProgress = new java.util.ArrayList<>();

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(itemExecutor.execute(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> {
            java.util.function.Supplier<?> work = invocation.getArgument(3);
            Object saved = work.get();
            java.util.function.Function<Object, cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult> counts = invocation.getArgument(4);
            itemProgress.add(counts.apply(saved));
            return new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.ItemResult<>(true, saved);
        });

        kingdeeProperties = new ErpKingdeeProperties();
        kingdeeProperties.setBaseUrl("https://k3.example.com");
        kingdeeProperties.setAcctId("acct");
        kingdeeProperties.setUsername("user");
        kingdeeProperties.setPassword("password");
        kingdeeProperties.setLcid(2052);
        when(kingdeeConfigService.getEffectiveProperties()).thenReturn(kingdeeProperties);
        syncService = new MesKingdeeProductionOrderSyncServiceImpl(
                productionOrderClient, kingdeeConfigService, workOrderService, workOrderMapper,
                syncRecordMapper, scheduleOrderMapper, scheduleOrderDiffMapper,
                itemMapper, itemTypeMapper, unitMeasureMapper, activeOrderMapper, completionReceiptMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "upstreamStatusApplication", new MesUpstreamWorkOrderStatusApplication(workOrderService));
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "itemExecutor", itemExecutor);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService,"gxpAuditService",gxpAuditService);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "syncRuntimeService", syncRuntimeService);
        var sourceLock = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock.class);
        org.mockito.Mockito.lenient().when(sourceLock.withProductionWrite(any())).thenAnswer(
                invocation -> invocation.<java.util.function.Supplier<?>>getArgument(0).get());
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "sourceLock", sourceLock);
        org.mockito.Mockito.lenient().when(syncRuntimeService.executeSync(any(), any())).thenAnswer(invocation -> {
            cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand command = invocation.getArgument(0);
            cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncTask task = invocation.getArgument(1);
            return task.run(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncContext.builder()
                    .targetCode(command.getTargetCode()).build());
        });
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""), MesMdItemDO.class);
        org.mockito.Mockito.lenient().when(unitMeasureMapper.selectByCode("kg"))
                .thenReturn(new MesMdUnitMeasureDO().setId(40L).setCode("kg").setName("千克"));
        org.mockito.Mockito.lenient().when(itemMapper.update(any(MesMdItemDO.class), any()))
                .thenReturn(1);
        org.mockito.Mockito.lenient().when(workOrderMapper.updateErpSnapshot(any())).thenReturn(1);
        org.mockito.Mockito.lenient().when(workOrderMapper.updateById(any(MesProWorkOrderDO.class))).thenReturn(1);
    }

    @Test
    void syncByCode_reportsMissingOrderWithoutWritingLocalData() {
        when(productionOrderClient.fetchProductionOrdersByBillNos(kingdeeProperties, List.of("MISSING")))
                .thenReturn(List.of());
        var error = assertThrows(ServiceException.class, () -> syncService.syncByCode(" MISSING "));
        assertTrue(error.getMessage().contains("ERP中未找到生产订单 MISSING"));
        org.mockito.Mockito.verifyNoInteractions(workOrderService, workOrderMapper, activeOrderMapper);
    }

    @Test
    void syncByCode_reportsConnectionFailureInsteadOfMissingOrder() {
        var cause = new org.springframework.web.client.ResourceAccessException("connection refused");
        when(productionOrderClient.fetchProductionOrdersByBillNos(kingdeeProperties, List.of("MO-001")))
                .thenThrow(cause);
        var error = assertThrows(ServiceException.class, () -> syncService.syncByCode("MO-001"));
        assertTrue(error.getMessage().contains("ERP连接或请求失败"));
        org.junit.jupiter.api.Assertions.assertSame(cause, error.getCause());
        org.mockito.Mockito.verifyNoInteractions(workOrderService, workOrderMapper, activeOrderMapper);
    }

    @Test
    void syncByCode_writesLocalOrderWithoutJoiningActivePool() {
        when(productionOrderClient.fetchProductionOrdersByBillNos(kingdeeProperties, List.of("881MO091049")))
                .thenReturn(List.of(buildOrder()));
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any())).thenReturn(501L);
        assertEquals(1, syncService.syncByCode("881MO091049"));
        var command = org.mockito.ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand.class);
        verify(syncRuntimeService).executeSync(command.capture(), any());
        assertEquals("881MO091049", command.getValue().getTargetCode());
        assertEquals(cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER,
                command.getValue().getSyncType());
        assertNull(command.getValue().getWindowEnd());
        verify(workOrderService).createWorkOrder(any());
        verify(syncRecordMapper).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        org.mockito.Mockito.verifyNoInteractions(activeOrderMapper);
        verify(productionOrderClient, never()).fetchProductionOrders(any());
    }

    @Test
    void syncByCode_rejectsVoidedOrderInsteadOfReportingMissingOrSuccess() {
        var order = buildOrder();
        order.setDocumentStatus("Z");
        when(productionOrderClient.fetchProductionOrdersByBillNos(kingdeeProperties, List.of("881MO091049")))
                .thenReturn(List.of(order));
        var error = assertThrows(ServiceException.class, () -> syncService.syncByCode("881MO091049"));
        assertTrue(error.getMessage().contains("已作废"));
        org.mockito.Mockito.verifyNoInteractions(workOrderService, workOrderMapper, activeOrderMapper);
    }

    @Test
    void syncWorkOrders_rejectsChangedBatchAfterFormalCompletion() {
        var order = buildOrder();
        order.setBatchNumber("ERP-NEW-BATCH");
        var existing = MesProWorkOrderDO.builder().id(501L).code("881MO091049")
                .productId(20L).batchCode("FORMAL-COMPLETED-BATCH").build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        org.mockito.Mockito.lenient().when(completionReceiptMapper.selectFirstByWorkOrderIdForUpdate(501L))
                .thenReturn(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO()
                        .setId(901L).setWorkOrderId(501L));

        ServiceException error = assertThrows(ServiceException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains("完工"));
        var lockOrder = org.mockito.Mockito.inOrder(activeOrderMapper, workOrderMapper, completionReceiptMapper);
        lockOrder.verify(activeOrderMapper).selectAllByWorkOrderIdForUpdate(501L);
        lockOrder.verify(workOrderMapper).selectByIdForUpdate(501L);
        lockOrder.verify(completionReceiptMapper).selectFirstByWorkOrderIdForUpdate(501L);
        verify(workOrderMapper, never()).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(scheduleOrderDiffMapper, never()).insert(any(MesProScheduleOrderDiffDO.class));
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrdersFull_parsesErpResponseThroughToNewWorkOrderSnapshot() {
        kingdeeProperties.getProductionOrder().setQueryLimit(500);
        var restTemplate = new org.springframework.web.client.RestTemplate();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(restTemplate).build();
        var client = new cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionOrderClientImpl(restTemplate);
        syncService = new MesKingdeeProductionOrderSyncServiceImpl(client, kingdeeConfigService,
                workOrderService, workOrderMapper, syncRecordMapper, scheduleOrderMapper, scheduleOrderDiffMapper,
                itemMapper, itemTypeMapper, unitMeasureMapper, activeOrderMapper, completionReceiptMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "upstreamStatusApplication", new MesUpstreamWorkOrderStatusApplication(workOrderService));
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "itemExecutor", itemExecutor);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "gxpAuditService", gxpAuditService);
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.AuthService.ValidateUser.common.kdsvc"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                        "{\"LoginResultType\":1}", org.springframework.http.MediaType.APPLICATION_JSON)
                        .header(org.springframework.http.HttpHeaders.SET_COOKIE, "kdservice-sessionid=test; Path=/"));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "https://k3.example.com/K3Cloud/Kingdee.BOS.WebApi.ServicesStub.DynamicFormService.ExecuteBillQuery.common.kdsvc"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                        [[310119,"881MO091049","C","2026-03-25T00:00:00","MAT-001","Material A","Spec A",12,"2026-03-25T00:00:00","2026-03-26T00:00:00","SO-001","4","kg","千克","ERP-BATCH","组装车间","BOM-001","DRAW-001","REF-001","100","生产组织",true,"MAT-MNEMONIC","1","2026-03-24T08:00:00"]]
                        """, org.springframework.http.MediaType.APPLICATION_JSON));
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any())).thenReturn(501L);

        assertEquals(1, syncService.syncWorkOrdersFull().getCreatedCount());

        var createCaptor = ArgumentCaptor.forClass(MesProWorkOrderSaveReqVO.class);
        verify(workOrderService).createWorkOrder(createCaptor.capture());
        assertEquals("ERP-BATCH", createCaptor.getValue().getBatchCode());
        assertEquals("SO-001", createCaptor.getValue().getOrderSourceCode());
        assertEquals("Spec A", createCaptor.getValue().getMaterialSpecification());
        var snapshotCaptor = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper, org.mockito.Mockito.times(2)).updateById(snapshotCaptor.capture());
        var snapshot = snapshotCaptor.getAllValues().get(0);
        assertEquals("是", snapshot.getPickMode());
        assertEquals("MAT-MNEMONIC", snapshot.getAuxiliaryCode());
        assertEquals("4", snapshot.getBusinessStatus());
        assertEquals("1", snapshot.getScheduleStatus());
        assertEquals("组装车间", snapshot.getWorkshopName());
        assertEquals("BOM-001", snapshot.getBomVersion());
        assertEquals("DRAW-001", snapshot.getDrawingNumber());
        assertEquals("REF-001", snapshot.getRefNo());
        assertEquals(LocalDateTime.of(2026, 3, 26, 0, 0), snapshot.getPlannedEndTime());
        server.verify();
    }

    @Test
    void syncWorkOrders_refreshesExistingProductAndUnitName() {
        var order = buildOrder();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L)
                .setName("旧名称").setSpecification("旧规格").setUnitMeasureId(39L));
        when(unitMeasureMapper.selectByCode("kg"))
                .thenReturn(new MesMdUnitMeasureDO().setId(40L).setCode("kg").setName("旧单位名称"));
        when(unitMeasureMapper.updateById(any(MesMdUnitMeasureDO.class))).thenReturn(1);
        when(workOrderService.createWorkOrder(any())).thenReturn(501L);

        syncService.syncWorkOrders();

        var wrapperCaptor = ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class);
        verify(itemMapper).update(any(MesMdItemDO.class), wrapperCaptor.capture());
        var wrapper = wrapperCaptor.getValue();
        assertTrue(wrapper.getSqlSet().contains("name="));
        assertTrue(wrapper.getSqlSet().contains("specification="));
        assertTrue(wrapper.getSqlSet().contains("unit_measure_id="));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("Material A"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("Spec A"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(40L));
        var unitCaptor = ArgumentCaptor.forClass(MesMdUnitMeasureDO.class);
        verify(unitMeasureMapper).updateById(unitCaptor.capture());
        assertEquals(40L, unitCaptor.getValue().getId());
        assertEquals("千克", unitCaptor.getValue().getName());
    }

    @Test
    void syncWorkOrders_doesNotReportSuccessWhenProductUpdateFails() {
        var order = buildOrder();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(itemMapper.update(any(MesMdItemDO.class), any())).thenReturn(0);

        var error = assertThrows(ServiceException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains("更新产品失败"));
        verify(workOrderService, never()).createWorkOrder(any());
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_doesNotReportSuccessWhenWorkOrderUpdateFails() {
        var order = buildOrder();
        var existing = MesProWorkOrderDO.builder().id(501L).code(order.getBillNo())
                .productId(20L).name("旧物料").build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(workOrderService.getWorkOrder(order.getBillNo())).thenReturn(existing);
        linkToErp(existing);
        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderMapper.updateErpSnapshot(any())).thenReturn(0);

        var error = assertThrows(ServiceException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains("更新生产工单失败"));
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(scheduleOrderDiffMapper, never()).insert(any(MesProScheduleOrderDiffDO.class));
    }

    @Test
    void syncWorkOrders_doesNotReportSuccessWhenNewSnapshotWriteFails() {
        var order = buildOrder();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any())).thenReturn(501L);
        when(workOrderMapper.updateById(any(MesProWorkOrderDO.class))).thenReturn(0);

        var error = assertThrows(ServiceException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains("写入生产工单字段失败"));
        verify(workOrderMapper, org.mockito.Mockito.times(1)).updateById(any(MesProWorkOrderDO.class));
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void syncWorkOrders_rejectsMissingUnitSourceInsteadOfSubstitutingCodeAndName(boolean missingCode) {
        var order = buildOrder();
        if (missingCode) {
            order.setUnitCode(" ");
        } else {
            order.setUnitName(null);
        }
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        var error = assertThrows(ServiceException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains(missingCode ? "FUnitId.FNumber" : "FUnitId.FName"));
        verify(unitMeasureMapper, never()).updateById(any(MesMdUnitMeasureDO.class));
        verify(workOrderService, never()).createWorkOrder(any());
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_allowsBatchCorrectionBeforeCompletion() {
        var order = buildOrder();
        order.setBatchNumber("ERP-CORRECTED-BATCH");
        var existing = MesProWorkOrderDO.builder().id(501L).code("881MO091049")
                .productId(20L).batchCode("OLD-BATCH").build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        syncService.syncWorkOrders();

        var update = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper).updateErpSnapshot(update.capture());
        assertEquals("ERP-CORRECTED-BATCH", update.getValue().getBatchCode());
    }

    @Test
    void syncWorkOrders_allowsOtherMetadataWithUnchangedCompletedBatch() {
        var order = buildOrder();
        order.setBatchNumber("FORMAL-BATCH");
        order.setDrawingNumber("NEW-DRAWING");
        var existing = MesProWorkOrderDO.builder().id(501L).code("881MO091049")
                .productId(20L).batchCode("FORMAL-BATCH").build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        org.mockito.Mockito.lenient().when(completionReceiptMapper.selectFirstByWorkOrderIdForUpdate(501L)).thenReturn(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO()
                        .setId(901L).setWorkOrderId(501L));

        syncService.syncWorkOrders();

        var update = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper).updateErpSnapshot(update.capture());
        assertEquals("FORMAL-BATCH", update.getValue().getBatchCode());
        assertEquals("NEW-DRAWING", update.getValue().getDrawingNumber());
    }

    @Test
    void syncWorkOrders_usesLockedIdentityInsteadOfStaleInitialLookup() {
        var order = buildOrder();
        order.setBatchNumber("INITIAL-BATCH");
        var initial = MesProWorkOrderDO.builder().id(501L).code("881MO091049")
                .productId(20L).batchCode("INITIAL-BATCH").build();
        var locked = MesProWorkOrderDO.builder().id(501L).code("881MO091049")
                .productId(20L).batchCode("COMPLETED-WHILE-WAITING").build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(initial);
        linkToErp(initial);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(initial.getId())).thenReturn(initial);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(locked);
        when(completionReceiptMapper.selectFirstByWorkOrderIdForUpdate(501L)).thenReturn(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO()
                        .setId(901L).setWorkOrderId(501L));

        ServiceException error = assertThrows(ServiceException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains("COMPLETED-WHILE-WAITING"));
        verify(workOrderMapper, never()).updateErpSnapshot(any(MesProWorkOrderDO.class));
    }

    @Test
    void syncWorkOrders_autoCreatesItemUnitTypeAndWorkOrder() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setDrawingNumber("DRAWING-001");
        order.setRefNo("REF-001");
        order.setPickMode("是");
        order.setAuxiliaryCode("MAT-MNEMONIC-001");
        order.setBusinessStatus("4");
        order.setScheduleStatus("1");
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(null);
        when(itemTypeMapper.selectByParentIdAndCode(MesMdItemTypeDO.PARENT_ID_ROOT, "KINGDEE_PRODUCT")).thenReturn(null);
        when(unitMeasureMapper.selectByCode("kg")).thenReturn(null);
        when(unitMeasureMapper.selectByName("千克")).thenReturn(null);
        when(workOrderService.createWorkOrder(any(MesProWorkOrderSaveReqVO.class))).thenReturn(501L);
        doAnswer(invocation -> {
            MesMdItemTypeDO itemType = invocation.getArgument(0);
            itemType.setId(30L);
            return 1;
        }).when(itemTypeMapper).insert(any(MesMdItemTypeDO.class));
        doAnswer(invocation -> {
            MesMdUnitMeasureDO unit = invocation.getArgument(0);
            unit.setId(40L);
            return 1;
        }).when(unitMeasureMapper).insert(any(MesMdUnitMeasureDO.class));
        doAnswer(invocation -> {
            MesMdItemDO item = invocation.getArgument(0);
            item.setId(20L);
            return 1;
        }).when(itemMapper).insert(any(MesMdItemDO.class));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getCreatedCount());
        verify(productionOrderClient).fetchProductionOrdersByBillDateRange(
                org.mockito.ArgumentMatchers.eq(kingdeeProperties),
                org.mockito.ArgumentMatchers.eq(LocalDate.now().minusYears(1)),
                org.mockito.ArgumentMatchers.eq(LocalDate.now()));
        ArgumentCaptor<MesProWorkOrderSaveReqVO> workOrderCaptor = ArgumentCaptor.forClass(MesProWorkOrderSaveReqVO.class);
        verify(workOrderService).createWorkOrder(workOrderCaptor.capture());
        MesProWorkOrderSaveReqVO reqVO = workOrderCaptor.getValue();
        assertEquals(20L, reqVO.getProductId());
        assertEquals("881MO091049", reqVO.getCode());
        assertNull(reqVO.getOrderSourceCode());
        assertEquals("BATCH-881MO091049", reqVO.getBatchCode());
        ArgumentCaptor<MesProWorkOrderDO> updateCaptor = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper, org.mockito.Mockito.times(2)).updateById(updateCaptor.capture());
        List<MesProWorkOrderDO> updates = updateCaptor.getAllValues();
        assertEquals(501L, updates.get(0).getId());
        assertEquals("DRAWING-001", updates.get(0).getDrawingNumber());
        assertEquals("REF-001", updates.get(0).getRefNo());
        assertEquals("是", updates.get(0).getPickMode());
        assertEquals("MAT-MNEMONIC-001", updates.get(0).getAuxiliaryCode());
        assertEquals("4", updates.get(0).getBusinessStatus());
        assertEquals("1", updates.get(0).getScheduleStatus());
        assertEquals(LocalDateTime.of(2026, 3, 25, 0, 0), updates.get(0).getPlannedStartTime());
        assertEquals(MesProWorkOrderStatusEnum.CONFIRMED.getStatus(), updates.get(1).getStatus());
        assertEquals(501L, updates.get(1).getId());
        verify(syncRecordMapper).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrdersFull_updatesExistingWorkOrder() {
        ErpKingdeeProductionOrder order = buildOrder();
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .productId(20L)
                .build();
        when(productionOrderClient.fetchProductionOrders(kingdeeProperties)).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrdersFull();

        assertEquals(0, result.getSkippedCount());
        assertEquals(0, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        verify(workOrderService, never()).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(workOrderMapper).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(syncRecordMapper).updateById(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(productionOrderClient, never()).fetchProductionOrdersByBillNos(any(), any());
    }

    @Test
    void syncWorkOrders_updatesErpSnapshotFieldsAndKeepsLocalExtensions() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setWorkshopName("组装车间");
        order.setBomVersion("BOM-2026-01");
        order.setPickMode("直接领料");
        order.setAuxiliaryCode("K20260113");
        order.setBusinessStatus("424");
        order.setDrawingNumber("255ACSXXXX");
        order.setRefNo("REF-2026-001");
        order.setScheduleStatus("未排产");
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Old material")
                .productId(20L)
                .quantity(new BigDecimal("10"))
                .quantityScheduled(new BigDecimal("7"))
                .temporaryFrozen(Boolean.TRUE)
                .requestDate(LocalDateTime.of(2026, 3, 24, 0, 0))
                .remark("old")
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        syncService.syncWorkOrders();

        ArgumentCaptor<MesProWorkOrderDO> updateCaptor = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper).updateErpSnapshot(updateCaptor.capture());
        MesProWorkOrderDO update = updateCaptor.getValue();
        assertEquals("组装车间", update.getWorkshopName());
        assertEquals("BOM-2026-01", update.getBomVersion());
        assertEquals("直接领料", update.getPickMode());
        assertEquals("K20260113", update.getAuxiliaryCode());
        assertEquals("424", update.getBusinessStatus());
        assertEquals("255ACSXXXX", update.getDrawingNumber());
        assertEquals("REF-2026-001", update.getRefNo());
        assertEquals("未排产", update.getScheduleStatus());
        assertEquals(LocalDateTime.of(2026, 3, 25, 0, 0), update.getPlannedStartTime());
        assertEquals(LocalDateTime.of(2026, 3, 25, 0, 0), update.getPlannedEndTime());
        assertNull(update.getQuantityScheduled());
        assertNull(update.getTemporaryFrozen());
    }

    @Test
    void syncWorkOrders_keepsErpSnapshotFieldsNullWhenErpReturnsBlank() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setWorkshopName(null);
        order.setBomVersion(null);
        order.setPickMode(null);
        order.setAuxiliaryCode(null);
        order.setBusinessStatus(null);
        order.setDrawingNumber(null);
        order.setRefNo(null);
        order.setScheduleStatus(null);
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Old material")
                .productId(20L)
                .quantity(new BigDecimal("10"))
                .requestDate(LocalDateTime.of(2026, 3, 24, 0, 0))
                .remark("old")
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        syncService.syncWorkOrders();

        ArgumentCaptor<MesProWorkOrderDO> updateCaptor = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper).updateErpSnapshot(updateCaptor.capture());
        MesProWorkOrderDO update = updateCaptor.getValue();
        assertNull(update.getWorkshopName());
        assertNull(update.getBomVersion());
        assertNull(update.getPickMode());
        assertNull(update.getAuxiliaryCode());
        assertNull(update.getBusinessStatus());
        assertNull(update.getDrawingNumber());
        assertNull(update.getRefNo());
        assertNull(update.getScheduleStatus());
        assertEquals(LocalDateTime.of(2026, 3, 25, 0, 0), update.getPlannedStartTime());
        assertEquals(LocalDateTime.of(2026, 3, 25, 0, 0), update.getPlannedEndTime());
    }

    @Test
    void syncWorkOrders_initialContextUsesBusinessDateWindowUpToClickDay() {
        LocalDateTime windowStart = LocalDateTime.of(2025, 6, 24, 0, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 24, 17, 30);
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of());

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders(ErpKingdeeSyncContext.builder()
                .initialSync(true)
                .windowStart(windowStart)
                .windowEnd(windowEnd)
                .build());

        assertEquals(0, result.getCreatedCount());
        verify(productionOrderClient).fetchProductionOrdersByBillDateRange(
                org.mockito.ArgumentMatchers.eq(kingdeeProperties),
                org.mockito.ArgumentMatchers.eq(LocalDate.of(2025, 6, 24)),
                org.mockito.ArgumentMatchers.eq(LocalDate.of(2026, 6, 24)));
        verify(productionOrderClient, never()).fetchProductionOrdersModifiedBetween(any(), any(), any());
    }

    @Test
    void syncWorkOrders_incrementalContextUsesModifyWindowAndCreatesFutureBusinessDateOrder() {
        LocalDateTime windowStart = LocalDateTime.of(2026, 6, 23, 18, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 24, 9, 0);
        ErpKingdeeProductionOrder order = buildOrder();
        order.setFid("310130");
        order.setBillNo("TESTERP-FUTURE-001");
        order.setMaterialNumber("MAT-FUTURE");
        order.setPlannedStartDate(LocalDateTime.of(2026, 7, 1, 0, 0));
        order.setPlannedEndDate(LocalDateTime.of(2026, 7, 1, 0, 0));
        order.setSourceModifyTime(LocalDateTime.of(2026, 6, 24, 8, 30));
        when(productionOrderClient.fetchProductionOrdersModifiedBetween(kingdeeProperties, windowStart, windowEnd))
                .thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310130", "MAT-FUTURE")).thenReturn(null);
        when(itemMapper.selectByCode("MAT-FUTURE")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any(MesProWorkOrderSaveReqVO.class))).thenReturn(601L);

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders(ErpKingdeeSyncContext.builder()
                .initialSync(false)
                .windowStart(windowStart)
                .windowEnd(windowEnd)
                .build());

        assertEquals(1, result.getCreatedCount());
        verify(productionOrderClient).fetchProductionOrdersModifiedBetween(kingdeeProperties, windowStart, windowEnd);
        verify(productionOrderClient, never()).fetchProductionOrdersByBillDateRange(any(), any(), any());
        ArgumentCaptor<MesProWorkOrderSaveReqVO> workOrderCaptor = ArgumentCaptor.forClass(MesProWorkOrderSaveReqVO.class);
        verify(workOrderService).createWorkOrder(workOrderCaptor.capture());
        assertEquals("TESTERP-FUTURE-001", workOrderCaptor.getValue().getCode());
        assertEquals(LocalDateTime.of(2026, 7, 1, 0, 0), workOrderCaptor.getValue().getRequestDate());
    }

    @Test
    void syncWorkOrders_createsKingdeeBillNoUsingBillDateWhenPlanDatesAreBlank() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setFid("310121");
        order.setBillNo("123123123");
        order.setMaterialNumber("A001.01.053.001");
        order.setMaterialName("ABS");
        order.setQuantity(new BigDecimal("12"));
        order.setPlannedStartDate(null);
        order.setPlannedEndDate(null);
        order.setBillDate(LocalDateTime.of(2026, 3, 19, 0, 0));
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310121", "A001.01.053.001")).thenReturn(null);
        when(itemMapper.selectByCode("A001.01.053.001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any(MesProWorkOrderSaveReqVO.class))).thenReturn(502L);

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getCreatedCount());
        ArgumentCaptor<MesProWorkOrderSaveReqVO> workOrderCaptor = ArgumentCaptor.forClass(MesProWorkOrderSaveReqVO.class);
        verify(workOrderService).createWorkOrder(workOrderCaptor.capture());
        MesProWorkOrderSaveReqVO reqVO = workOrderCaptor.getValue();
        assertEquals("123123123", reqVO.getCode());
        assertEquals(LocalDateTime.of(2026, 3, 19, 0, 0), reqVO.getRequestDate());
    }

    @Test
    void syncWorkOrders_skipsExistingSourceRecord() {
        ErpKingdeeProductionOrder order = buildOrder();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        MesKingdeeProductionOrderSyncRecordDO syncRecord = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(77L)
                .setWorkOrderId(501L);
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Old material")
                .productId(9L)
                .quantity(new BigDecimal("10"))
                .requestDate(LocalDateTime.of(2026, 3, 24, 0, 0))
                .remark("old")
                .build();
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(syncRecord);
        when(workOrderMapper.selectById(501L)).thenReturn(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(0, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        assertEquals(0, result.getSkippedCount());
        verify(workOrderMapper).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(syncRecordMapper).updateById(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(workOrderService, never()).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
    }

    @Test
    void syncWorkOrders_updatesExistingWorkOrderCodeAndContinuesWithLaterOrders() {
        ErpKingdeeProductionOrder existingOrder = buildOrder();
        ErpKingdeeProductionOrder newOrder = buildOrder();
        newOrder.setFid("310120");
        newOrder.setBillNo("881MO091050");
        newOrder.setMaterialNumber("MAT-002");
        newOrder.setMaterialName("Material B");

        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(existingOrder, newOrder));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(syncRecordMapper.selectBySourceKey("310120", "MAT-002")).thenReturn(null);
        var existing = new MesProWorkOrderDO().setId(900L).setCode("881MO091049").setName("Old A")
                .setProductId(19L).setQuantity(BigDecimal.ONE)
                .setRequestDate(LocalDateTime.of(2026, 3, 20, 0, 0)).setRemark("old");
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        when(workOrderMapper.selectByIdForUpdate(900L)).thenReturn(existing);
        when(workOrderService.getWorkOrder("881MO091050")).thenReturn(null);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(19L));
        when(itemMapper.selectByCode("MAT-002")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any(MesProWorkOrderSaveReqVO.class))).thenReturn(501L);

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        assertEquals(0, result.getSkippedCount());
        verify(workOrderService).getWorkOrder("881MO091049");
        verify(workOrderService).getWorkOrder("881MO091050");
        verify(workOrderService).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(itemMapper).selectByCode("MAT-001");
        verify(itemMapper).selectByCode("MAT-002");
        verify(workOrderMapper, org.mockito.Mockito.times(2)).updateById(any(MesProWorkOrderDO.class));
        verify(workOrderMapper).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(syncRecordMapper).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(syncRecordMapper).updateById(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_defaultsNewWorkOrdersToConfirmed() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setStatus("6");
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any(MesProWorkOrderSaveReqVO.class))).thenReturn(501L);

        syncService.syncWorkOrders();

        ArgumentCaptor<MesProWorkOrderDO> updateCaptor = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper, org.mockito.Mockito.times(2)).updateById(updateCaptor.capture());
        List<MesProWorkOrderDO> updates = updateCaptor.getAllValues();
        MesProWorkOrderDO statusUpdate = updates.get(1);
        assertEquals(MesProWorkOrderStatusEnum.CONFIRMED.getStatus(), statusUpdate.getStatus());
        assertEquals(501L, statusUpdate.getId());
        assertEquals(null, statusUpdate.getFinishDate());
        assertEquals(null, statusUpdate.getCancelDate());
    }

    @Test
    void syncWorkOrders_createsAndFinishesFinishedOrdersVisibleInErpList() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setStatus("5");
        order.setBusinessStatus("结案");
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(workOrderService.createWorkOrder(any(MesProWorkOrderSaveReqVO.class))).thenReturn(501L);

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getCreatedCount());
        assertEquals(1, result.getFinishedCount());
        verify(workOrderService).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(workOrderService).finishWorkOrder(501L);
        verify(syncRecordMapper).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        assertEquals(result.getUpdatedCount() + result.getFinishedCount() + result.getCanceledCount(),
                itemProgress.stream().mapToInt(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult::getUpdatedCount).sum());
    }

    @Test
    void syncWorkOrders_skipsLaterRowsWithSameBillNoInSingleBatch() {
        ErpKingdeeProductionOrder firstOrder = buildOrder();
        firstOrder.setFid("310110");
        firstOrder.setBillNo("908MO000020");
        firstOrder.setMaterialNumber("WQ12F1017501");

        ErpKingdeeProductionOrder secondOrder = buildOrder();
        secondOrder.setFid("310110");
        secondOrder.setBillNo("908MO000020");
        secondOrder.setMaterialNumber("WQ12F1004301");

        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(firstOrder, secondOrder));
        when(syncRecordMapper.selectBySourceKey("310110", "WQ12F1017501")).thenReturn(null);
        when(workOrderService.getWorkOrder("908MO000020")).thenReturn(null);
        when(itemMapper.selectByCode("WQ12F1017501")).thenReturn(new MesMdItemDO().setId(21L));
        when(workOrderService.createWorkOrder(any(MesProWorkOrderSaveReqVO.class))).thenReturn(601L);

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getCreatedCount());
        assertEquals(1, result.getSkippedCount());
        verify(workOrderService).getWorkOrder("908MO000020");
        verify(workOrderService).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(syncRecordMapper).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(itemMapper, never()).selectByCode("WQ12F1004301");
    }

    @Test
    void syncWorkOrders_createsScheduleOrderDiffWhenConfirmedWorkOrderAlreadyScheduled() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setQuantity(new BigDecimal("15"));
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Material A")
                .productId(20L)
                .quantity(new BigDecimal("12"))
                .requestDate(LocalDateTime.of(2026, 3, 24, 0, 0))
                .remark("Kingdee K3Cloud production order: OLD")
                .build();
        MesProScheduleOrderDO scheduleOrder = MesProScheduleOrderDO.builder()
                .id(601L)
                .workOrderId(501L)
                .diffStatus(MesProScheduleOrderDiffStatusEnum.NONE.getStatus())
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));
        when(scheduleOrderMapper.selectEffectiveByWorkOrderId(501L)).thenReturn(scheduleOrder);

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getUpdatedCount());
        ArgumentCaptor<MesProScheduleOrderDiffDO> diffCaptor =
                ArgumentCaptor.forClass(MesProScheduleOrderDiffDO.class);
        verify(scheduleOrderDiffMapper).insert(diffCaptor.capture());
        MesProScheduleOrderDiffDO diff = diffCaptor.getValue();
        assertEquals(601L, diff.getScheduleOrderId());
        assertEquals(501L, diff.getWorkOrderId());
        assertEquals("ERP_WORK_ORDER_SYNC", diff.getDiffType());
        assertEquals(MesProScheduleOrderDiffStatusEnum.PENDING.getStatus(), diff.getStatus());
        verify(scheduleOrderMapper).updateById(new MesProScheduleOrderDO()
                .setId(601L)
                .setDiffStatus(MesProScheduleOrderDiffStatusEnum.PENDING.getStatus()));
    }

    @Test
    void syncWorkOrders_preservesLocalSchedulingAttributesWhenUpdatingExistingWorkOrder() {
        ErpKingdeeProductionOrder order = buildOrder();
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Old material")
                .productId(20L)
                .quantity(new BigDecimal("10"))
                .quantityScheduled(new BigDecimal("7"))
                .temporaryFrozen(Boolean.TRUE)
                .requestDate(LocalDateTime.of(2026, 3, 24, 0, 0))
                .remark("old")
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getUpdatedCount());
        ArgumentCaptor<MesProWorkOrderDO> updateCaptor = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper).updateErpSnapshot(updateCaptor.capture());
        MesProWorkOrderDO update = updateCaptor.getValue();
        assertNull(update.getQuantityScheduled());
        assertNull(update.getTemporaryFrozen());
    }

    @Test
    void syncWorkOrders_doesNotCreateScheduleDiffForLocalSchedulingAttributes() {
        ErpKingdeeProductionOrder order = buildOrder();
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Material A")
                .materialSpecification("Spec A")
                .type(MesProWorkOrderTypeEnum.SELF.getType())
                .orderSourceType(MesProWorkOrderSourceTypeEnum.STORE.getType())
                .productId(20L)
                .quantity(new BigDecimal("12"))
                .quantityScheduled(new BigDecimal("7"))
                .temporaryFrozen(Boolean.TRUE)
                .batchCode("BATCH-881MO091049")
                .plannedStartTime(LocalDateTime.of(2026, 3, 25, 0, 0))
                .plannedEndTime(LocalDateTime.of(2026, 3, 25, 0, 0))
                .requestDate(LocalDateTime.of(2026, 3, 25, 0, 0))
                .remark("Kingdee K3Cloud production order: 881MO091049")
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getUpdatedCount());
        assertTrue(result.getCreatedWorkOrderIds().isEmpty());
        verify(workOrderMapper, never()).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(scheduleOrderDiffMapper, never()).insert(any(MesProScheduleOrderDiffDO.class));
    }

    @Test
    void syncWorkOrders_blankErpBatchRetainsSupplementCommittedWhileWaitingForLock() {
        var source = buildOrder();
        source.setBatchNumber("  ");
        var initial = MesProWorkOrderDO.builder().id(501L).code("881MO091049").productId(20L).build();
        var locked = MesProWorkOrderDO.builder().id(501L).code("881MO091049").productId(20L)
                .name("旧名称").batchCode("00106164").build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(source));
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(initial);
        linkToErp(initial);
        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(locked);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        syncService.syncWorkOrders();

        var update = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper).updateErpSnapshot(update.capture());
        assertEquals("00106164", update.getValue().getBatchCode());
        assertEquals("Material A", update.getValue().getName());
    }

    @Test
    void syncWorkOrders_preservesExistingBatchCodeWhenErpBatchNumberBlank() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setBatchNumber(" ");
        MesProWorkOrderDO existing = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Material A")
                .materialSpecification("Spec A")
                .type(MesProWorkOrderTypeEnum.SELF.getType())
                .orderSourceType(MesProWorkOrderSourceTypeEnum.STORE.getType())
                .productId(20L)
                .quantity(new BigDecimal("12"))
                .batchCode("MES-PRODUCE-BATCH-001")
                .plannedStartTime(LocalDateTime.of(2026, 3, 25, 0, 0))
                .plannedEndTime(LocalDateTime.of(2026, 3, 25, 0, 0))
                .requestDate(LocalDateTime.of(2026, 3, 25, 0, 0))
                .remark("Kingdee K3Cloud production order: 881MO091049")
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(existing);
        linkToErp(existing);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existing.getId())).thenReturn(existing);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getUpdatedCount());
        verify(workOrderMapper, never()).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(scheduleOrderDiffMapper, never()).insert(any(MesProScheduleOrderDiffDO.class));
    }

    @Test
    void syncWorkOrders_keepsUnlinkedLocalOrderWhenErpBillNumberMatches() {
        var order = buildOrder();
        var existing = MesProWorkOrderDO.builder().id(501L).code(order.getBillNo()).build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(workOrderService.getWorkOrder(order.getBillNo())).thenReturn(existing);

        var error = assertThrows(ErpKingdeeSyncDataException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains("已保留本地工单"));
        verify(workOrderMapper, never()).updateErpSnapshot(any());
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(syncRecordMapper, never()).updateById(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void skipsDeletedLocalOrderByCodeAndLinkedOrderById() {
        var order = buildOrder();
        when(productionOrderClient.fetchProductionOrders(kingdeeProperties)).thenReturn(List.of(order));
        when(workOrderMapper.hasDeletedOrder(null, order.getBillNo())).thenReturn(true);
        assertEquals(1, syncService.syncWorkOrdersFull().getSkippedCount());

        when(syncRecordMapper.selectBySourceKey(order.getFid(), order.getMaterialNumber()))
                .thenReturn(new MesKingdeeProductionOrderSyncRecordDO().setWorkOrderId(501L));
        when(workOrderMapper.hasDeletedOrder(501L, null)).thenReturn(true);
        assertEquals(1, syncService.syncWorkOrdersFull().getSkippedCount());
        verify(workOrderService, never()).createWorkOrder(any());
        verify(workOrderMapper, never()).updateErpSnapshot(any());
    }

    private void linkToErp(MesProWorkOrderDO order) {
        when(syncRecordMapper.selectByWorkOrderId(order.getId())).thenReturn(
                new MesKingdeeProductionOrderSyncRecordDO().setId(77L).setSourceFid("310119")
                        .setSourceBillNo("881MO091049").setSourceMaterialNumber("MAT-001")
                        .setWorkOrderId(order.getId()));
    }

    @Test
    void syncWorkOrders_rekeysExistingLinkWhenErpCorrectsMaterialOnSameDocument() {
        var order = buildOrder();
        var existing = MesProWorkOrderDO.builder().id(501L).code(order.getBillNo())
                .name("Old material").productId(19L).build();
        var record = new MesKingdeeProductionOrderSyncRecordDO().setId(77L)
                .setSourceFid(order.getFid()).setSourceBillNo(order.getBillNo())
                .setSourceMaterialNumber("OLD-MATERIAL").setWorkOrderId(501L);
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(workOrderService.getWorkOrder(order.getBillNo())).thenReturn(existing);
        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(existing);
        when(syncRecordMapper.selectByWorkOrderId(501L)).thenReturn(record);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        assertEquals(1, syncService.syncWorkOrders().getUpdatedCount());

        var captor = ArgumentCaptor.forClass(MesKingdeeProductionOrderSyncRecordDO.class);
        verify(syncRecordMapper).updateById(captor.capture());
        assertEquals(77L, captor.getValue().getId());
        assertEquals("MAT-001", captor.getValue().getSourceMaterialNumber());
        assertEquals(501L, captor.getValue().getWorkOrderId());
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(workOrderService, never()).createWorkOrder(any());
    }

    @Test
    void syncWorkOrders_rejectsRebindingWorkOrderToDifferentSourceDocument() {
        var order = buildOrder();
        var existing = MesProWorkOrderDO.builder().id(501L).code(order.getBillNo()).build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any()))
                .thenReturn(List.of(order));
        when(workOrderService.getWorkOrder(order.getBillNo())).thenReturn(existing);
        when(syncRecordMapper.selectByWorkOrderId(501L)).thenReturn(
                new MesKingdeeProductionOrderSyncRecordDO().setId(77L)
                        .setSourceFid("OTHER-FID").setSourceBillNo(order.getBillNo()).setWorkOrderId(501L));

        var error = assertThrows(ServiceException.class, syncService::syncWorkOrders);

        assertTrue(error.getMessage().contains("不能重新绑定"));
        verify(workOrderMapper, never()).updateErpSnapshot(any());
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
        verify(syncRecordMapper, never()).updateById(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_usesSourceRecordWorkOrderWhenBillNoChanges() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setBillNo("881MO091049-REV");
        MesKingdeeProductionOrderSyncRecordDO syncRecord = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(77L)
                .setSourceFid("310119")
                .setSourceBillNo("881MO091049")
                .setSourceMaterialNumber("MAT-001")
                .setWorkOrderId(501L);
        MesProWorkOrderDO sourceLinkedWorkOrder = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Old material")
                .productId(20L)
                .quantity(new BigDecimal("10"))
                .requestDate(LocalDateTime.of(2026, 3, 24, 0, 0))
                .remark("old")
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(syncRecord);
        when(workOrderMapper.selectById(501L)).thenReturn(sourceLinkedWorkOrder);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(sourceLinkedWorkOrder.getId())).thenReturn(sourceLinkedWorkOrder);
        when(workOrderService.getWorkOrder("881MO091049-REV")).thenReturn(null);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(new MesMdItemDO().setId(20L));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(0, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        verify(workOrderService, never()).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        ArgumentCaptor<MesProWorkOrderDO> updateCaptor = ArgumentCaptor.forClass(MesProWorkOrderDO.class);
        verify(workOrderMapper).updateErpSnapshot(updateCaptor.capture());
        assertEquals(501L, updateCaptor.getValue().getId());
        assertEquals("881MO091049-REV", updateCaptor.getValue().getCode());
        ArgumentCaptor<MesKingdeeProductionOrderSyncRecordDO> recordCaptor =
                ArgumentCaptor.forClass(MesKingdeeProductionOrderSyncRecordDO.class);
        verify(syncRecordMapper).updateById(recordCaptor.capture());
        assertEquals(77L, recordCaptor.getValue().getId());
        assertEquals("881MO091049-REV", recordCaptor.getValue().getSourceBillNo());
        assertEquals(501L, recordCaptor.getValue().getWorkOrderId());
    }

    @Test
    void syncWorkOrders_failsFastWhenSourceRecordBillNoConflictsWithAnotherWorkOrder() {
        ErpKingdeeProductionOrder order = buildOrder();
        order.setBillNo("881MO091049-REV");
        MesKingdeeProductionOrderSyncRecordDO syncRecord = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(77L)
                .setSourceFid("310119")
                .setSourceBillNo("881MO091049")
                .setSourceMaterialNumber("MAT-001")
                .setWorkOrderId(501L);
        MesProWorkOrderDO sourceLinkedWorkOrder = MesProWorkOrderDO.builder()
                .id(501L)
                .code("881MO091049")
                .name("Old material")
                .productId(20L)
                .quantity(new BigDecimal("10"))
                .requestDate(LocalDateTime.of(2026, 3, 24, 0, 0))
                .remark("old")
                .build();
        MesProWorkOrderDO conflictingWorkOrder = MesProWorkOrderDO.builder()
                .id(999L)
                .code("881MO091049-REV")
                .name("Other material")
                .productId(21L)
                .quantity(new BigDecimal("5"))
                .requestDate(LocalDateTime.of(2026, 3, 20, 0, 0))
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(syncRecord);
        when(workOrderMapper.selectById(501L)).thenReturn(sourceLinkedWorkOrder);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(sourceLinkedWorkOrder.getId())).thenReturn(sourceLinkedWorkOrder);
        when(workOrderService.getWorkOrder("881MO091049-REV")).thenReturn(conflictingWorkOrder);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(conflictingWorkOrder.getId())).thenReturn(conflictingWorkOrder);

        ServiceException exception = assertThrows(ServiceException.class, () -> syncService.syncWorkOrders());

        assertTrue(exception.getMessage().contains("production order source key conflicts"));
        verify(workOrderService, never()).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(workOrderMapper, never()).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(syncRecordMapper, never()).updateById(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_failsFastWithBusinessMessageWhenSourceRecordKeyIsDuplicated() {
        ErpKingdeeProductionOrder order = buildOrder();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001"))
                .thenThrow(new TooManyResultsException(
                        "Expected one result (or null) to be returned by selectOne(), but found: 2"));

        ServiceException exception = assertThrows(ServiceException.class, () -> syncService.syncWorkOrders());

        assertTrue(exception.getMessage().contains("生产订单同步记录重复"));
        assertTrue(exception.getMessage().contains("sourceFid=310119"));
        assertTrue(exception.getMessage().contains("sourceMaterialNumber=MAT-001"));
        assertTrue(!exception.getMessage().contains("Expected one result"));
        verify(workOrderService, never()).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(workOrderMapper, never()).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_failsFastWithBusinessMessageWhenWorkOrderCodeIsDuplicated() {
        ErpKingdeeProductionOrder order = buildOrder();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049"))
                .thenThrow(new TooManyResultsException(
                        "Expected one result (or null) to be returned by selectOne(), but found: 2"));

        ServiceException exception = assertThrows(ServiceException.class, () -> syncService.syncWorkOrders());

        assertTrue(exception.getMessage().contains("生产工单编码重复"));
        assertTrue(exception.getMessage().contains("workOrderCode=881MO091049"));
        assertTrue(exception.getMessage().contains("sourceKey=310119:MAT-001"));
        assertTrue(!exception.getMessage().contains("Expected one result"));
        verify(workOrderService, never()).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(workOrderMapper, never()).updateErpSnapshot(any(MesProWorkOrderDO.class));
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_failsFastWithBusinessMessageWhenUnitCodeIsDuplicated() {
        ErpKingdeeProductionOrder order = buildOrder();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(order));
        when(syncRecordMapper.selectBySourceKey("310119", "MAT-001")).thenReturn(null);
        when(workOrderService.getWorkOrder("881MO091049")).thenReturn(null);
        when(itemMapper.selectByCode("MAT-001")).thenReturn(null);
        when(unitMeasureMapper.selectByCode("kg"))
                .thenThrow(new TooManyResultsException(
                        "Expected one result (or null) to be returned by selectOne(), but found: 2"));

        ServiceException exception = assertThrows(ServiceException.class, () -> syncService.syncWorkOrders());

        assertTrue(exception.getMessage().contains("计量单位编码重复"));
        assertTrue(exception.getMessage().contains("unitCode=kg"));
        assertTrue(exception.getMessage().contains("workOrderCode=881MO091049"));
        assertTrue(!exception.getMessage().contains("Expected one result"));
        verify(itemMapper, never()).insert(any(MesMdItemDO.class));
        verify(workOrderService, never()).createWorkOrder(any(MesProWorkOrderSaveReqVO.class));
        verify(syncRecordMapper, never()).insert(any(MesKingdeeProductionOrderSyncRecordDO.class));
    }

    @Test
    void syncWorkOrders_doesNotQueryAlreadyCanceledHistoricalOrder() {
        MesKingdeeProductionOrderSyncRecordDO record = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(77L).setSourceBillNo("WO-CANCELED").setWorkOrderId(501L);
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of());
        stubHistoryPage(record);
        when(workOrderMapper.selectListByIds(java.util.Set.of(501L))).thenReturn(List.of(MesProWorkOrderDO.builder()
                .id(501L).status(MesProWorkOrderStatusEnum.CANCELED.getStatus()).build()));

        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(0, result.getCanceledCount());
        verify(productionOrderClient, never()).fetchProductionOrdersByBillNos(any(), any());
        verify(workOrderService, never()).cancelWorkOrderFromErp(any());
    }

    @Test
    void syncWorkOrders_warnsAndContinuesWhenFinishedHistoricalOrderMissingFromKingdee() {
        assertHistoricalOrderStillRequiresErpStatus(MesProWorkOrderDO.builder()
                .id(501L).status(MesProWorkOrderStatusEnum.FINISHED.getStatus()).build(),
                null);
    }

    @Test
    void syncWorkOrders_warnsAndContinuesWhenHistoricalOrderStatusUnknownLocally() {
        assertHistoricalOrderStillRequiresErpStatus(MesProWorkOrderDO.builder().id(501L).build(),
                null);
    }

    @Test
    void syncWorkOrders_rejectsHistoricalRecordWhoseLocalOrderIsMissing() {
        assertHistoricalOrderStillRequiresErpStatus(null,
                "production order sync record points to missing work order: 77");
    }

    private void stubHistoryPage(MesKingdeeProductionOrderSyncRecordDO record) {
        when(syncRecordMapper.selectHistoryPage(org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of(record));
    }

    private void assertHistoricalOrderStillRequiresErpStatus(MesProWorkOrderDO workOrder,
                                                            String expectedMessage) {
        MesKingdeeProductionOrderSyncRecordDO record = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(77L).setSourceBillNo("WO-HISTORY").setWorkOrderId(501L);
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of());
        stubHistoryPage(record);
        when(workOrderMapper.selectListByIds(java.util.Set.of(501L))).thenReturn(workOrder == null ? List.of() : List.of(workOrder));
        if (workOrder != null) {
            when(productionOrderClient.fetchProductionOrdersByBillNos(kingdeeProperties, List.of("WO-HISTORY")))
                    .thenReturn(List.of());
        }

        if (expectedMessage == null) {
            assertNotNull(syncService.syncWorkOrders());
        } else {
            ServiceException error = assertThrows(ServiceException.class, () -> syncService.syncWorkOrders());
            assertTrue(error.getMessage().contains(expectedMessage));
        }
        if (workOrder == null) {
            verify(productionOrderClient, never()).fetchProductionOrdersByBillNos(any(), any());
        } else {
            verify(productionOrderClient).fetchProductionOrdersByBillNos(kingdeeProperties, List.of("WO-HISTORY"));
        }
        verify(workOrderService, never()).cancelWorkOrderFromErp(any());
        verify(workOrderService, never()).finishWorkOrder(any());
        verify(workOrderMapper, never()).updateById(any(MesProWorkOrderDO.class));
    }

    @Test
    void syncWorkOrders_doesNotCancelSyncedWorkOrderWhenKingdeeBillMissing() {
        MesKingdeeProductionOrderSyncRecordDO syncRecord = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(77L)
                .setSourceBillNo("WO-VOID")
                .setSourceMaterialNumber("MAT-001")
                .setWorkOrderId(501L);
        MesProWorkOrderDO existingWorkOrder = MesProWorkOrderDO.builder()
                .id(501L)
                .code("WO-VOID")
                .status(MesProWorkOrderStatusEnum.CONFIRMED.getStatus())
                .build();
        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of());
        stubHistoryPage(syncRecord);
        when(productionOrderClient.fetchProductionOrdersByBillNos(
                org.mockito.ArgumentMatchers.eq(kingdeeProperties),
                org.mockito.ArgumentMatchers.eq(List.of("WO-VOID")))).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existingWorkOrder.getId())).thenReturn(existingWorkOrder);
        when(workOrderMapper.selectListByIds(java.util.Set.of(501L))).thenReturn(List.of(existingWorkOrder));

        assertNotNull(syncService.syncWorkOrders());
        verify(productionOrderClient).fetchProductionOrdersByBillNos(kingdeeProperties, List.of("WO-VOID"));
        verify(workOrderService, org.mockito.Mockito.never()).cancelWorkOrderFromErp(any());
        verify(workOrderMapper, org.mockito.Mockito.never()).updateById(any(MesProWorkOrderDO.class));
    }

    @Test
    void syncWorkOrders_cancelsSyncedWorkOrderWhenKingdeeDocumentVoided() {
        MesKingdeeProductionOrderSyncRecordDO syncRecord = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(78L)
                .setSourceBillNo("WO-VOID")
                .setSourceMaterialNumber("MAT-001")
                .setWorkOrderId(502L);
        MesProWorkOrderDO existingWorkOrder = MesProWorkOrderDO.builder()
                .id(502L)
                .code("WO-VOID")
                .status(MesProWorkOrderStatusEnum.CONFIRMED.getStatus())
                .build();
        ErpKingdeeProductionOrder voidedOrder = buildOrder();
        voidedOrder.setBillNo("WO-VOID");
        voidedOrder.setDocumentStatus("Z");
        voidedOrder.setStatus("5");

        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(voidedOrder));
        stubHistoryPage(syncRecord);
        when(productionOrderClient.fetchProductionOrdersByBillNos(
                org.mockito.ArgumentMatchers.eq(kingdeeProperties),
                org.mockito.ArgumentMatchers.eq(List.of("WO-VOID")))).thenReturn(List.of(voidedOrder));
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existingWorkOrder.getId())).thenReturn(existingWorkOrder);

        when(workOrderMapper.selectListByIds(java.util.Set.of(existingWorkOrder.getId()))).thenReturn(List.of(existingWorkOrder));
        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getCanceledCount());
        verify(workOrderService).cancelWorkOrderFromErp(502L);
        assertEquals(result.getUpdatedCount() + result.getFinishedCount() + result.getCanceledCount(),
                itemProgress.stream().mapToInt(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult::getUpdatedCount).sum());
        verify(itemExecutor).execute(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("WO-VOID"),
                org.mockito.ArgumentMatchers.eq("VERIFY_STATUS"), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void syncWorkOrders_cancelsFinishedSyncedWorkOrderWhenKingdeeDocumentVoided() {
        MesKingdeeProductionOrderSyncRecordDO syncRecord = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(78L)
                .setSourceBillNo("WO-VOID")
                .setSourceMaterialNumber("MAT-001")
                .setWorkOrderId(502L);
        MesProWorkOrderDO existingWorkOrder = MesProWorkOrderDO.builder()
                .id(502L)
                .code("WO-VOID")
                .status(MesProWorkOrderStatusEnum.FINISHED.getStatus())
                .build();
        ErpKingdeeProductionOrder voidedOrder = buildOrder();
        voidedOrder.setBillNo("WO-VOID");
        voidedOrder.setDocumentStatus("Z");
        voidedOrder.setStatus("5");

        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of(voidedOrder));
        stubHistoryPage(syncRecord);
        when(productionOrderClient.fetchProductionOrdersByBillNos(
                org.mockito.ArgumentMatchers.eq(kingdeeProperties),
                org.mockito.ArgumentMatchers.eq(List.of("WO-VOID")))).thenReturn(List.of(voidedOrder));
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existingWorkOrder.getId())).thenReturn(existingWorkOrder);

        when(workOrderMapper.selectListByIds(java.util.Set.of(existingWorkOrder.getId()))).thenReturn(List.of(existingWorkOrder));
        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getCanceledCount());
        verify(workOrderService).cancelWorkOrderFromErp(502L);
        assertEquals(result.getUpdatedCount() + result.getFinishedCount() + result.getCanceledCount(),
                itemProgress.stream().mapToInt(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult::getUpdatedCount).sum());
        verify(itemExecutor).execute(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("WO-VOID"),
                org.mockito.ArgumentMatchers.eq("VERIFY_STATUS"), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void syncWorkOrders_finishesSyncedWorkOrderWhenKingdeeStatusFinished() {
        MesKingdeeProductionOrderSyncRecordDO syncRecord = new MesKingdeeProductionOrderSyncRecordDO()
                .setId(79L)
                .setSourceBillNo("WO-DONE")
                .setSourceMaterialNumber("MAT-001")
                .setWorkOrderId(503L);
        MesProWorkOrderDO existingWorkOrder = MesProWorkOrderDO.builder()
                .id(503L)
                .code("WO-DONE")
                .status(MesProWorkOrderStatusEnum.CONFIRMED.getStatus())
                .build();
        ErpKingdeeProductionOrder finishedOrder = buildOrder();
        finishedOrder.setBillNo("WO-DONE");
        finishedOrder.setDocumentStatus("C");
        finishedOrder.setStatus("5");

        when(productionOrderClient.fetchProductionOrdersByBillDateRange(any(), any(), any())).thenReturn(List.of());
        stubHistoryPage(syncRecord);
        when(productionOrderClient.fetchProductionOrdersByBillNos(
                org.mockito.ArgumentMatchers.eq(kingdeeProperties),
                org.mockito.ArgumentMatchers.eq(List.of("WO-DONE")))).thenReturn(List.of(finishedOrder));
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(existingWorkOrder.getId())).thenReturn(existingWorkOrder);

        when(workOrderMapper.selectListByIds(java.util.Set.of(existingWorkOrder.getId()))).thenReturn(List.of(existingWorkOrder));
        MesKingdeeProductionOrderSyncResult result = syncService.syncWorkOrders();

        assertEquals(1, result.getFinishedCount());
        verify(workOrderService).finishWorkOrder(503L);
        assertEquals(result.getUpdatedCount() + result.getFinishedCount() + result.getCanceledCount(),
                itemProgress.stream().mapToInt(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult::getUpdatedCount).sum());
    }

    private static ErpKingdeeProductionOrder buildOrder() {
        ErpKingdeeProductionOrder order = new ErpKingdeeProductionOrder();
        order.setFid("310119");
        order.setBillNo("881MO091049");
        order.setMaterialNumber("MAT-001");
        order.setMaterialName("Material A");
        order.setMaterialSpecification("Spec A");
        order.setUnitCode("kg");
        order.setUnitName("千克");
        order.setQuantity(new BigDecimal("12"));
        order.setPlannedStartDate(LocalDateTime.of(2026, 3, 25, 0, 0));
        order.setPlannedEndDate(LocalDateTime.of(2026, 3, 25, 0, 0));
        order.setDocumentStatus("C");
        order.setStatus("2");
        order.setBatchNumber("BATCH-881MO091049");
        return order;
    }

}
