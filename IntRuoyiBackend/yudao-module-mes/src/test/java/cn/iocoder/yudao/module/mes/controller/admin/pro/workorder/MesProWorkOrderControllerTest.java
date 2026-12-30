package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncRunRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncWatermarkRespVO;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeSyncAdminService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncContext;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncTask;
import cn.iocoder.yudao.module.infra.dal.dataobject.job.JobDO;
import cn.iocoder.yudao.module.infra.service.job.JobService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSupplementBatchCodeReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderEditReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderTemporaryFreezeReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderUpdateTemporaryFrozenReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionOrderSyncRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionOrderSyncRecordMapper;
import cn.iocoder.yudao.module.mes.service.md.client.MesMdClientService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.unitmeasure.MesMdUnitMeasureService;
import cn.iocoder.yudao.module.mes.service.md.vendor.MesMdVendorService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderBatchCodeService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.sync.MesKingdeeProductionOrderSyncResult;
import cn.iocoder.yudao.module.mes.service.pro.workorder.sync.MesKingdeeProductionOrderSyncService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.List;
import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_MANUAL_OPERATION_FORBIDDEN;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesProWorkOrderControllerTest {
    @Mock private MesProWorkOrderBatchCodeService batchCodeService;
    @Mock private MesProWorkOrderService workOrderService;
    @Mock private MesKingdeeProductionOrderSyncService kingdeeProductionOrderSyncService;
    @Mock private ErpKingdeeSyncRuntimeService kingdeeSyncRuntimeService;
    @Mock private ErpKingdeeSyncAdminService kingdeeSyncAdminService;
    @Mock private JobService jobService;
    @Mock private MesMdItemService itemService;
    @Mock private MesMdClientService clientService;
    @Mock private MesMdVendorService vendorService;
    @Mock private MesMdUnitMeasureService unitMeasureService;
    @Mock private MesKingdeeProductionMaterialListMapper productionMaterialListMapper;
    @Mock private MesKingdeeProductionOrderSyncRecordMapper productionOrderSyncRecordMapper;
    @InjectMocks private MesProWorkOrderController controller;

    @Test void manualWriteEndpoints_rejectAndDoNotCallService() {
        MesProWorkOrderUpdateTemporaryFrozenReqVO reqVO = new MesProWorkOrderUpdateTemporaryFrozenReqVO(); reqVO.setId(100L); reqVO.setTemporaryFrozen(true);
        MesProWorkOrderTemporaryFreezeReqVO freezeReqVO = new MesProWorkOrderTemporaryFreezeReqVO(); freezeReqVO.setEnabled(true);
        assertManualWriteForbidden(() -> controller.updateTemporaryFreeze(freezeReqVO));
        assertManualWriteForbidden(() -> controller.updateWorkOrderTemporaryFrozen(reqVO));
        assertManualWriteForbidden(() -> controller.confirmWorkOrder(100L));
        assertManualWriteForbidden(() -> controller.finishWorkOrder(100L));
        assertManualWriteForbidden(() -> controller.cancelWorkOrder(100L));
        verifyNoInteractions(workOrderService);
    }

    @Test void deleteWorkOrder_delegatesUnderExistingPermissionAndPreservesLongId() throws Exception {
        Method method = MesProWorkOrderController.class.getDeclaredMethod("deleteWorkOrder", Long.class);
        assertEquals("@ss.hasPermission('mes:pro-work-order:delete')", method.getAnnotation(PreAuthorize.class).value());
        Long id = 2137813626259447809L;
        assertTrue(controller.deleteWorkOrder(id).getData());
        verify(workOrderService).deleteWorkOrder(id);
    }

    @Test void updateWorkOrder_delegatesToAuditedEditUnderExistingPermission() throws Exception {
        Method method = MesProWorkOrderController.class.getDeclaredMethod("updateWorkOrder", MesProWorkOrderEditReqVO.class);
        assertEquals("@ss.hasPermission('mes:pro-work-order:update')", method.getAnnotation(PreAuthorize.class).value());
        MesProWorkOrderEditReqVO request = new MesProWorkOrderEditReqVO();
        request.setId(123L);
        request.setRemark("修改备注");
        assertTrue(controller.updateWorkOrder(request).getData());
        verify(workOrderService).editWorkOrder(request);
    }

    @Test void updateWorkOrder_rejectsProtectedFieldsAndRetainsExplicitNull() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        for (String field : List.of("code", "productId", "quantity", "quantityProduced", "orderSourceCode",
                "orderSourceType", "status", "businessStatus", "batchCode", "tenantId", "releaseDecisionId", "parentId")) {
            assertThrows(JsonProcessingException.class, () -> mapper.readValue(
                    "{\"id\":123,\"" + field + "\":1}", MesProWorkOrderEditReqVO.class), field);
        }
        var cleared = mapper.readValue("{\"id\":123,\"remark\":null}", MesProWorkOrderEditReqVO.class);
        assertTrue(cleared.isRemarkPresent());
        assertNull(cleared.getRemark());
        assertFalse(cleared.isNamePresent());
        assertFalse(cleared.isRequestDatePresent());
    }

    @Test void createWorkOrder_callsFormalServiceUnderCreatePermission() throws Exception {
        Method method = MesProWorkOrderController.class.getDeclaredMethod("createWorkOrder", MesProWorkOrderCreateReqVO.class);
        assertEquals("@ss.hasPermission('mes:pro-work-order:create')", method.getAnnotation(PreAuthorize.class).value());
        MesProWorkOrderCreateReqVO request = new MesProWorkOrderCreateReqVO();
        request.setCode("WO-MANUAL-1");
        request.setName("正式生产订单");
        request.setType(1);
        request.setOrderSourceType(2);
        request.setProductId(123L);
        request.setQuantity(BigDecimal.TEN);
        request.setRequestDate(LocalDateTime.of(2026, 12, 29, 0, 0));
        when(workOrderService.createWorkOrder(any())).thenReturn(101L);
        assertEquals(101L, controller.createWorkOrder(request).getData());
        ArgumentCaptor<MesProWorkOrderSaveReqVO> captor = ArgumentCaptor.forClass(MesProWorkOrderSaveReqVO.class);
        verify(workOrderService).createWorkOrder(captor.capture());
        assertEquals(request.getCode(), captor.getValue().getCode());
        assertEquals(request.getProductId(), captor.getValue().getProductId());
        assertEquals(request.getQuantity(), captor.getValue().getQuantity());
        assertNull(captor.getValue().getId());
        assertNull(captor.getValue().getParentId());
        assertNull(captor.getValue().getOrderSourceCode());
        assertNull(captor.getValue().getQuantityProduced());
    }

    @Test void createWorkOrder_rejectsExternalIdentitySourceAndBusinessResults() {
        ObjectMapper mapper = new ObjectMapper();
        for (String field : List.of("id", "erpFid", "source", "orderSourceCode", "status",
                "businessStatus", "quantityProduced", "quantityChanged", "quantityScheduled",
                "temporaryFrozen", "tenantId", "releaseDecisionId", "demandBillNo")) {
            assertThrows(JsonProcessingException.class, () -> mapper.readValue(
                    "{\"" + field + "\":\"1\"}", MesProWorkOrderCreateReqVO.class), field);
        }
        verifyNoInteractions(workOrderService);
    }

    @Test void createWorkOrder_validatesRequiredFieldsPositiveQuantityAndSourceEnums() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            MesProWorkOrderCreateReqVO request = new MesProWorkOrderCreateReqVO();
            assertFalse(validator.validate(request).isEmpty());
            request.setCode("WO-MANUAL-1");
            request.setName("正式生产订单");
            request.setType(1);
            request.setOrderSourceType(2);
            request.setProductId(123L);
            request.setQuantity(BigDecimal.TEN);
            request.setRequestDate(LocalDateTime.of(2026, 12, 29, 0, 0));
            assertTrue(validator.validate(request).isEmpty());
            request.setQuantity(BigDecimal.ZERO);
            request.setOrderSourceType(99);
            request.setType(99);
            var fields = validator.validate(request).stream()
                    .map(violation -> violation.getPropertyPath().toString()).toList();
            assertTrue(fields.containsAll(List.of("quantity", "orderSourceType", "type")));
        }
    }

    @Test void supplementBatchCode_onlyAcceptsIdAndTextBatchUnderExistingUpdatePermission() throws Exception {
        Method method = MesProWorkOrderController.class.getDeclaredMethod("supplementBatchCode",
                MesProWorkOrderSupplementBatchCodeReqVO.class);
        assertArrayEquals(new String[]{"/supplement-batch-code"}, method.getAnnotation(PutMapping.class).value());
        assertEquals("@ss.hasPermission('mes:pro-work-order:update')", method.getAnnotation(PreAuthorize.class).value());
        var request = new ObjectMapper().readValue("""
                {"id":"9007199254740993","batchCode":"00106164"}
                """, MesProWorkOrderSupplementBatchCodeReqVO.class);
        assertEquals(9007199254740993L, request.id());
        assertEquals("00106164", request.batchCode());
        assertEquals(Boolean.TRUE, controller.supplementBatchCode(request).getData());
        verify(batchCodeService).supplement(request);
        verifyNoInteractions(workOrderService);
        assertThrows(JsonProcessingException.class, () -> new ObjectMapper().readValue("""
                {"id":1,"batchCode":106164}
                """, MesProWorkOrderSupplementBatchCodeReqVO.class));
    }

    @Test void getWorkOrderPage_exposesBatchCodeCandidate() {
        var row = MesProWorkOrderDO.builder().id(1L).status(1).build();
        when(workOrderService.getWorkOrderPage(any())).thenReturn(new PageResult<>(List.of(row), 1L));
        when(batchCodeService.isCandidate(row)).thenReturn(true);
        var result = controller.getWorkOrderPage(new MesProWorkOrderPageReqVO()).getData().getList();
        assertTrue(result.get(0).getBatchCodeSupplementable());
    }

    @Test void orderPagePreservesHistoricalQuantitiesWithoutAccountingActions() {
        var rows = List.of(MesProWorkOrderDO.builder().id(1L).releaseDecisionId(9007199254740993L)
                        .status(2).outputAccountingStatus("PENDING").build(),
                MesProWorkOrderDO.builder().id(2L).releaseDecisionId(22L).status(2)
                        .outputAccountingStatus("RECORDED").outputAccountingReason("人工确认")
                        .quantityProduced(new BigDecimal("999999999999999999.123456")).build());
        when(workOrderService.getWorkOrderPage(any())).thenReturn(new PageResult<>(rows, 2L));
        var result = controller.getWorkOrderPage(new MesProWorkOrderPageReqVO()).getData().getList();
        var json = new ObjectMapper().valueToTree(result);
        assertFalse(json.get(0).has("outputConfirmationDecisionId"));
        assertFalse(json.get(0).has("outputAccountingStatus"));
        assertFalse(json.get(1).has("outputAccountingReason"));
        assertNull(result.get(0).getQuantityProduced());
        assertFalse(json.get(1).has("outputConfirmationDecisionId"));
        assertEquals("999999999999999999.123456", json.get(1).get("quantityProduced").textValue());
    }

    @Test void contractMappings_exposeRowTemporaryFreezeEndpoint() throws Exception {
        Method method = MesProWorkOrderController.class.getDeclaredMethod("updateWorkOrderTemporaryFrozen", MesProWorkOrderUpdateTemporaryFrozenReqVO.class);
        assertArrayEquals(new String[]{"/update-temporary-frozen"}, method.getAnnotation(PutMapping.class).value());
        assertEquals("@ss.hasPermission('mes:pro-work-order:update')", method.getAnnotation(PreAuthorize.class).value());
    }

    @Test void getKingdeeSyncStatus_reportsConfiguredAutoSyncAndLatestRun() {
        JobDO job = new JobDO(); job.setId(88L); job.setName("Kingdee Production Order Sync"); job.setCronExpression("0 0 2 * * ?"); job.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(jobService.getJobPage(any())).thenReturn(new PageResult<>(List.of(job), 1L));
        ErpKingdeeSyncRunRespVO run = new ErpKingdeeSyncRunRespVO(); run.setStatus(20); run.setTriggerType("MANUAL"); run.setStartedAt(LocalDateTime.of(2026, 6, 25, 9, 0)); run.setEndedAt(LocalDateTime.of(2026, 6, 25, 9, 3)); run.setCreatedCount(3); run.setUpdatedCount(1); run.setSkippedCount(2);
        when(kingdeeSyncAdminService.getRunPage(any())).thenReturn(new PageResult<>(List.of(run), 1L));
        ErpKingdeeSyncWatermarkRespVO watermark = new ErpKingdeeSyncWatermarkRespVO(); watermark.setSyncType("PRODUCTION_ORDER"); watermark.setLastSuccessTime(LocalDateTime.of(2026, 6, 25, 9, 3));
        when(kingdeeSyncAdminService.getWatermarks()).thenReturn(List.of(watermark));
        CommonResult<?> response = controller.getKingdeeSyncStatus();
        assertEquals(0, response.getCode()); assertNotNull(response.getData());
    }

    @Test void syncKingdeeWorkOrders_forcesInitialWindowForManualFullSync() {
        MesKingdeeProductionOrderSyncResult syncResult = new MesKingdeeProductionOrderSyncResult(); syncResult.addCreated(501L);
        when(kingdeeProductionOrderSyncService.syncWorkOrders(any(ErpKingdeeSyncContext.class))).thenReturn(syncResult);
        when(kingdeeSyncRuntimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class))).thenAnswer(invocation -> {
            ErpKingdeeSyncTask task = invocation.getArgument(1);
            return task.run(ErpKingdeeSyncContext.builder().initialSync(false).windowStart(LocalDateTime.of(2026, 6, 23, 10, 0)).windowEnd(LocalDateTime.of(2026, 6, 24, 10, 0)).build());
        });
        CommonResult<?> response = controller.syncKingdeeWorkOrders();
        Assertions.assertEquals(0, response.getCode());
        verify(kingdeeProductionOrderSyncService).syncWorkOrders(any(ErpKingdeeSyncContext.class));
        ArgumentCaptor<ErpKingdeeSyncCommand> commandCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncCommand.class);
        verify(kingdeeSyncRuntimeService).executeSync(commandCaptor.capture(), any(ErpKingdeeSyncTask.class));
        assertEquals(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER, commandCaptor.getValue().getSyncType());
        assertEquals(ErpKingdeeSyncTriggerTypeEnum.MANUAL, commandCaptor.getValue().getTriggerType());
        assertTrue(commandCaptor.getValue().isForceInitialWindowStart());
        assertNotNull(commandCaptor.getValue().getInitialWindowStart());
        assertNotNull(commandCaptor.getValue().getWindowEnd());
    }

    @Test void getWorkOrderPage_shouldExposeProductionMaterialListSummary() {
        MesProWorkOrderDO workOrder = MesProWorkOrderDO.builder()
                .id(1001L)
                .code("WO-1001")
                .name("导管工单")
                .demandBillNo("SO-1001")
                .materialSpecification("泵体 20ml")
                .quantity(new BigDecimal("10"))
                .quantityProduced(BigDecimal.ZERO)
                .quantityChanged(BigDecimal.ZERO)
                .quantityScheduled(BigDecimal.ZERO)
                .workshopName("组装车间")
                .bomVersion("BOM-2026-01")
                .pickMode("是")
                .auxiliaryCode("MAT-MNEMONIC-001")
                .businessStatus("4")
                .drawingNumber("255ACSXXXX")
                .refNo("REF-2026-001")
                .scheduleStatus("1")
                .plannedStartTime(LocalDateTime.of(2026, 3, 25, 0, 0))
                .plannedEndTime(LocalDateTime.of(2026, 3, 26, 0, 0))
                .temporaryFrozen(Boolean.FALSE)
                .build();
        when(workOrderService.getWorkOrderPage(any(MesProWorkOrderPageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(workOrder), 1L));
        when(itemService.getItemMap(any())).thenReturn(Collections.emptyMap());
        when(clientService.getClientMap(any())).thenReturn(Collections.emptyMap());
        when(vendorService.getVendorMap(any())).thenReturn(Collections.emptyMap());
        when(unitMeasureService.getUnitMeasureMap(any())).thenReturn(Collections.emptyMap());
        when(workOrderService.getWorkOrderMap(any())).thenReturn(Collections.emptyMap());
        when(productionMaterialListMapper.selectListByWorkOrderIds(List.of(1001L))).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().workOrderId(1001L).sourceBillNo("PPBOM-001").build(),
                MesKingdeeProductionMaterialListDO.builder().workOrderId(1001L).sourceBillNo("PPBOM-002").build()
        ));

        CommonResult<PageResult<MesProWorkOrderRespVO>> response =
                controller.getWorkOrderPage(new MesProWorkOrderPageReqVO());

        assertEquals(0, response.getCode());
        assertNotNull(response.getData());
        assertEquals(1L, response.getData().getTotal());
        assertEquals(1, response.getData().getList().size());
        MesProWorkOrderRespVO row = response.getData().getList().get(0);
        assertEquals(2L, row.getProductionMaterialListCount());
        assertEquals("PPBOM-001、PPBOM-002", row.getProductionMaterialListSummary());
        assertEquals("SO-1001", row.getDemandBillNo());
        assertEquals("泵体 20ml", row.getProductSpecification());
        assertEquals("组装车间", row.getWorkshopName());
        assertEquals("BOM-2026-01", row.getBomVersion());
        assertEquals("是", row.getPickMode());
        assertEquals("MAT-MNEMONIC-001", row.getAuxiliaryCode());
        assertEquals("4", row.getBusinessStatus());
        assertEquals("255ACSXXXX", row.getDrawingNumber());
        assertEquals("REF-2026-001", row.getRefNo());
        assertEquals("1", row.getScheduleStatus());
        assertEquals(LocalDateTime.of(2026, 3, 25, 0, 0), row.getPlannedStartTime());
        assertEquals(LocalDateTime.of(2026, 3, 26, 0, 0), row.getPlannedEndTime());
    }

    @Test void getWorkOrderPage_usesErpCreateTimeOnlyForErpLinkedOrders() {
        LocalDateTime mesCreateTime = LocalDateTime.of(2026, 3, 25, 9, 0);
        LocalDateTime erpCreateTime = LocalDateTime.of(2025, 8, 16, 10, 30);
        MesProWorkOrderDO erpWorkOrder = MesProWorkOrderDO.builder().id(1001L).build();
        erpWorkOrder.setCreateTime(mesCreateTime);
        MesProWorkOrderDO mesWorkOrder = MesProWorkOrderDO.builder().id(1002L).build();
        mesWorkOrder.setCreateTime(mesCreateTime);
        when(workOrderService.getWorkOrderPage(any(MesProWorkOrderPageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(erpWorkOrder, mesWorkOrder), 2L));
        when(productionOrderSyncRecordMapper.selectByWorkOrderIds(anyCollection()))
                .thenReturn(List.of(MesKingdeeProductionOrderSyncRecordDO.builder()
                        .workOrderId(1001L)
                        .sourceCreateTime(erpCreateTime)
                        .build()));

        CommonResult<PageResult<MesProWorkOrderRespVO>> response =
                controller.getWorkOrderPage(new MesProWorkOrderPageReqVO());

        assertEquals(erpCreateTime, response.getData().getList().get(0).getCreateTime());
        assertEquals(mesCreateTime, response.getData().getList().get(1).getCreateTime());
    }

    @Test void getWorkOrderPage_doesNotUseMesCreateTimeWhenErpTimestampIsMissing() {
        LocalDateTime mesCreateTime = LocalDateTime.of(2026, 3, 25, 9, 0);
        MesProWorkOrderDO workOrder = MesProWorkOrderDO.builder().id(1001L).build();
        workOrder.setCreateTime(mesCreateTime);
        when(workOrderService.getWorkOrderPage(any(MesProWorkOrderPageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(workOrder), 1L));
        when(productionOrderSyncRecordMapper.selectByWorkOrderIds(anyCollection()))
                .thenReturn(List.of(MesKingdeeProductionOrderSyncRecordDO.builder()
                        .workOrderId(1001L)
                        .sourceCreateTime(null)
                        .build()));

        CommonResult<PageResult<MesProWorkOrderRespVO>> response =
                controller.getWorkOrderPage(new MesProWorkOrderPageReqVO());

        assertNull(response.getData().getList().get(0).getCreateTime());
    }

    private void assertManualWriteForbidden(Runnable runnable) {
        ServiceException exception = assertThrows(ServiceException.class, runnable::run);
        assertEquals(PRO_WORK_ORDER_MANUAL_OPERATION_FORBIDDEN.getCode(), exception.getCode());
        assertNotNull(exception.getMessage());
    }

}
