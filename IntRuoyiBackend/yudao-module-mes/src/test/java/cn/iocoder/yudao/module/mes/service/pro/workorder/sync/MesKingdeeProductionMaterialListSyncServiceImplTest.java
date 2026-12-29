package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesKingdeeProductionMaterialListSyncServiceImplTest {

    @Mock
    private ErpKingdeeProductionMaterialListClient client;
    @Mock
    private ErpKingdeeConfigService configService;
    @Mock
    private MesKingdeeProductionMaterialListMapper materialListMapper;
    @Mock
    private MesProWorkOrderMapper workOrderMapper;
    @Mock
    private MesProWorkOrderBomMapper workOrderBomMapper;
    @Mock
    private MesMdItemMapper itemMapper;

    @Mock
    private MesKingdeeProductionMaterialListBatchWriter batchWriter;

    @Mock
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor itemExecutor;
    private ErpKingdeeProperties properties;
    private MesKingdeeProductionMaterialListSyncServiceImpl syncService;

    @Mock private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpointService;
    @Mock private cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncRunMapper runMapper;
    @Mock private cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock sourceLock;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(runMapper.selectById(91L)).thenReturn(
                cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncRunDO.builder().id(91L).triggerType("FULL").windowEndTime(java.time.LocalDateTime.of(2026, 11, 29, 12, 0)).build());
        org.mockito.Mockito.lenient().when(checkpointService.open(org.mockito.ArgumentMatchers.eq(91L), any(), any())).thenReturn(
                cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO.builder().exhausted(false).build());
        properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://k3.example.com");
        properties.setAcctId("acct");
        properties.setUsername("user");
        properties.setPassword("password");
        properties.setLcid(2052);
        properties.getProductionOrder().setQueryLimit(500);
        when(configService.getEffectiveProperties()).thenReturn(properties);
        syncService = new MesKingdeeProductionMaterialListSyncServiceImpl(
                client, configService, materialListMapper, workOrderMapper, workOrderBomMapper, itemMapper, batchWriter);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "sourceLock", sourceLock);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "itemExecutor", itemExecutor);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "checkpointService", checkpointService);
        org.springframework.test.util.ReflectionTestUtils.setField(syncService, "runMapper", runMapper);
        org.mockito.Mockito.lenient().when(itemExecutor.execute(any(), any(), any(), any(), any()))
                .thenAnswer(call -> {
                    java.util.function.Supplier<?> action = call.getArgument(3);
                    return new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.ItemResult<>(true, action.get());
                });
    }

    @Test
    void exhaustedResumeOnlyRetriesCompletionWithoutReadingOrWritingPages() {
        var checkpointService = (cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService)
                org.springframework.test.util.ReflectionTestUtils.getField(syncService, "checkpointService");
        when(checkpointService.open(org.mockito.ArgumentMatchers.eq(91L), any(), any())).thenReturn(
                cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO.builder()
                        .exhausted(true).mode("FULL_UPDATE").build());
        var result = syncService.syncAllWithUpdates(91L);
        assertEquals(0, result.getCreatedCount());
        assertEquals(0, result.getUpdatedCount());
        org.mockito.Mockito.verifyNoInteractions(client, batchWriter);
        verify(checkpointService).finish(91L);
    }

    @Test
    void syncModifiedBetween_skipsDeletedBillWithoutReinsertingIt() {
        var start = LocalDateTime.of(2026, 6, 12, 8, 0);
        var end = start.plusHours(1);
        when(client.fetchProductionMaterialListsModifiedBetween(properties, start, end)).thenReturn(List.of(buildRow()));
        when(materialListMapper.deletedSourceBills(Set.of("PPBOM0030888"))).thenReturn(Set.of("PPBOM0030888"));
        var result = syncService.syncModifiedBetween(start, end);
        assertEquals(1, result.getSkippedCount());
        assertEquals(0, result.getCreatedCount());
        assertEquals(0, result.getUpdatedCount());
        org.mockito.Mockito.verifyNoInteractions(itemExecutor, workOrderMapper);
    }

    @Test
    void syncModifiedBetween_insertsMappedProductionMaterialListLine() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeeProductionMaterialList row = buildRow();
        when(client.fetchProductionMaterialListsModifiedBetween(properties, start, end)).thenReturn(List.of(row));
        when(materialListMapper.selectBySourceLine("PPBOM0030888", "CODXMO20260", 1, "A001.02.014.300"))
                .thenReturn(null);
        when(workOrderMapper.selectListByCodes(argThat((Collection<String> codes) ->
                codes != null && codes.contains("CODXMO20260")))).thenReturn(List.of(
                        new MesProWorkOrderDO().setId(501L).setCode("CODXMO20260").setProductId(20L)
                ));
        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(
                new MesProWorkOrderDO().setId(501L).setCode("CODXMO20260").setProductId(20L));
        when(itemMapper.selectByCode("AW.106.03.08.10")).thenReturn(new MesMdItemDO().setId(20L).setCode("AW.106.03.08.10"));
        when(itemMapper.selectByCode("A001.02.014.300")).thenReturn(new MesMdItemDO().setId(30L));
        when(workOrderBomMapper.selectListByWorkOrderId(501L)).thenReturn(List.of(
                new MesProWorkOrderBomDO().setId(601L).setItemId(30L)));

        MesKingdeeProductionMaterialListSyncResult result = syncService.syncModifiedBetween(start, end);

        assertEquals(1, result.getCreatedCount());
        ArgumentCaptor<MesKingdeeProductionMaterialListDO> captor =
                ArgumentCaptor.forClass(MesKingdeeProductionMaterialListDO.class);
        verify(materialListMapper).insert(captor.capture());
        MesKingdeeProductionMaterialListDO saved = captor.getValue();
        assertEquals("PRD_PPBOM", saved.getSourceFormId());
        assertEquals("PPBOM0030888", saved.getSourceBillNo());
        assertEquals("AW.106.03.08.10", saved.getProductCode());
        assertEquals("CODXMO20260", saved.getProductionOrderNo());
        assertEquals(501L, saved.getWorkOrderId());
        assertEquals(601L, saved.getWorkOrderBomId());
        assertEquals(20L, saved.getProductId());
        assertEquals(30L, saved.getChildMaterialId());
        assertEquals("ZYDG-001", saved.getDrawingNumber());
        assertEquals(BigDecimal.ONE, saved.getRequiredQuantity());
        assertEquals(LocalDateTime.of(2026, 6, 12, 0, 0), saved.getDemandTime());
        assertEquals("直接领料", saved.getIssueMethod());
    }

    @Test
    void syncModifiedBetween_updatesExistingLine() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeeProductionMaterialList row = buildRow();
        when(client.fetchProductionMaterialListsModifiedBetween(properties, start, end)).thenReturn(List.of(row));
        when(materialListMapper.selectBySourceLine("PPBOM0030888", "CODXMO20260", 1, "A001.02.014.300"))
                .thenReturn(new MesKingdeeProductionMaterialListDO().setId(77L));
        when(workOrderMapper.selectListByCodes(argThat((Collection<String> codes) ->
                codes != null && codes.contains("CODXMO20260")))).thenReturn(List.of(
                        new MesProWorkOrderDO().setId(501L).setCode("CODXMO20260").setProductId(20L)
                ));
        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(
                new MesProWorkOrderDO().setId(501L).setCode("CODXMO20260").setProductId(20L));
        when(itemMapper.selectByCode("AW.106.03.08.10")).thenReturn(new MesMdItemDO().setId(20L).setCode("AW.106.03.08.10"));
        when(itemMapper.selectByCode("A001.02.014.300")).thenReturn(new MesMdItemDO().setId(30L));
        when(workOrderBomMapper.selectListByWorkOrderId(501L)).thenReturn(List.of(
                new MesProWorkOrderBomDO().setId(601L).setItemId(30L)));

        MesKingdeeProductionMaterialListSyncResult result = syncService.syncModifiedBetween(start, end);

        assertEquals(1, result.getUpdatedCount());
        ArgumentCaptor<MesKingdeeProductionMaterialListDO> captor =
                ArgumentCaptor.forClass(MesKingdeeProductionMaterialListDO.class);
        verify(materialListMapper).updateById(captor.capture());
        assertEquals(77L, captor.getValue().getId());
    }

    @Test
    void fullSyncProcessesOneMillionRowsInBoundedPagesAndOnlyKeepsCounts() {
        when(batchWriter.writeRefreshPage(org.mockito.ArgumentMatchers.eq(91L), any()))
                .thenReturn(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 1000, 0, 0, 0));
        org.mockito.Mockito.doAnswer(invocation -> {
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> consume = invocation.getArgument(4);
            for (int pageNo = 0; pageNo < 1000; pageNo++) {
                consume.accept(java.util.stream.IntStream.range(0, 1000).mapToObj(index -> buildRow()).toList());
                // Mockito otherwise retains invocation arguments, obscuring the application's memory behavior.
                org.mockito.Mockito.clearInvocations(batchWriter);
            }
            return null;
        }).when(client).forEachProductionMaterialListPage(org.mockito.ArgumentMatchers.eq(properties), any(), any(), any(), any());
        var result = syncService.syncAllWithUpdates(91L);
        assertEquals(1_000_000, result.getCreatedCount());
        assertEquals(0, result.getUpdatedCount());
        assertEquals(0, result.getSkippedCount());
        org.mockito.Mockito.verifyNoInteractions(materialListMapper, workOrderMapper, workOrderBomMapper, itemMapper);
    }

    @Test
    void fullSyncFailureReportsOnlyPreviouslyCommittedPagesAndStops() {
        var page = List.of(buildRow());
        IllegalStateException failure = new IllegalStateException("write failed");
        when(batchWriter.writeRefreshPage(91L, page))
                .thenReturn(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 1, 0, 0, 0))
                .thenThrow(failure);
        org.mockito.Mockito.doAnswer(invocation -> {
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> consume = invocation.getArgument(4);
            consume.accept(page);
            consume.accept(page);
            org.junit.jupiter.api.Assertions.fail("must not continue after a failed page");
            return null;
        }).when(client).forEachProductionMaterialListPage(org.mockito.ArgumentMatchers.eq(properties), any(), any(), any(), any());
        var error = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> syncService.syncAllWithUpdates(91L));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("已提交源数据 1 行"));
        assertEquals(failure, error.getCause());
    }

    @Test
    void syncModifiedBetween_shouldInsertRowsForEachMatchedTenantWorkOrder() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime end = LocalDateTime.of(2026, 6, 12, 9, 0);
        ErpKingdeeProductionMaterialList row = buildRow();
        MesProWorkOrderDO tenant1WorkOrder = new MesProWorkOrderDO();
        tenant1WorkOrder.setId(501L);
        tenant1WorkOrder.setTenantId(1L);
        tenant1WorkOrder.setCode("CODXMO20260");
        tenant1WorkOrder.setProductId(20L);
        MesProWorkOrderDO tenant122WorkOrder = new MesProWorkOrderDO();
        tenant122WorkOrder.setId(502L);
        tenant122WorkOrder.setTenantId(122L);
        tenant122WorkOrder.setCode("CODXMO20260");
        tenant122WorkOrder.setProductId(120L);
        when(client.fetchProductionMaterialListsModifiedBetween(properties, start, end)).thenReturn(List.of(row));
        when(workOrderMapper.selectListByCodes(argThat((Collection<String> codes) ->
                codes != null && codes.contains("CODXMO20260")))).thenReturn(List.of(
                        tenant1WorkOrder,
                        tenant122WorkOrder
                ));
        when(materialListMapper.selectBySourceLine("PPBOM0030888", "CODXMO20260", 1, "A001.02.014.300"))
                .thenReturn(null);
        when(itemMapper.selectByCode("AW.106.03.08.10"))
                .thenReturn(new MesMdItemDO().setId(20L).setCode("AW.106.03.08.10"));
        when(itemMapper.selectByCode("A001.02.014.300"))
                .thenReturn(new MesMdItemDO().setId(30L));
        when(workOrderBomMapper.selectListByWorkOrderId(501L))
                .thenReturn(List.of(new MesProWorkOrderBomDO().setId(601L).setItemId(30L)));
        when(workOrderBomMapper.selectListByWorkOrderId(502L))
                .thenReturn(List.of(new MesProWorkOrderBomDO().setId(602L).setItemId(30L)));

        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(tenant1WorkOrder);
        when(workOrderMapper.selectByIdForUpdate(502L)).thenReturn(tenant122WorkOrder);
        List<MesKingdeeProductionMaterialListDO> insertedRows = new ArrayList<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            MesKingdeeProductionMaterialListDO target = invocation.getArgument(0);
            target.setId(1000L + insertedRows.size());
            insertedRows.add(target);
            return null;
        }).when(materialListMapper).insert(any(MesKingdeeProductionMaterialListDO.class));

        MesKingdeeProductionMaterialListSyncResult result = syncService.syncModifiedBetween(start, end);

        assertEquals(2, result.getCreatedCount());
        assertEquals(2, insertedRows.size());
        assertEquals(List.of(501L, 502L), insertedRows.stream().map(MesKingdeeProductionMaterialListDO::getWorkOrderId).toList());
        assertEquals(List.of(601L, 602L), insertedRows.stream().map(MesKingdeeProductionMaterialListDO::getWorkOrderBomId).toList());
    }

    @Test
    void syncByProductionOrderNos_shouldFetchTargetOrderAndInsertMappedRow() {
        ErpKingdeeProductionMaterialList row = buildRow();
        when(client.fetchProductionMaterialListsByProductionOrderNos(properties, Set.of("CODXMO20260")))
                .thenReturn(List.of(row));
        when(materialListMapper.selectBySourceLine("PPBOM0030888", "CODXMO20260", 1, "A001.02.014.300"))
                .thenReturn(null);
        MesProWorkOrderDO targetWorkOrder = new MesProWorkOrderDO();
        targetWorkOrder.setId(501L);
        targetWorkOrder.setTenantId(1L);
        targetWorkOrder.setCode("CODXMO20260");
        targetWorkOrder.setProductId(20L);
        when(workOrderMapper.selectListByCodes(argThat((Collection<String> codes) ->
                codes != null && codes.contains("CODXMO20260")))).thenReturn(List.of(
                        targetWorkOrder
                ));
        when(workOrderMapper.selectByIdForUpdate(501L)).thenReturn(targetWorkOrder);
        when(itemMapper.selectByCode("AW.106.03.08.10")).thenReturn(new MesMdItemDO().setId(20L).setCode("AW.106.03.08.10"));
        when(itemMapper.selectByCode("A001.02.014.300")).thenReturn(new MesMdItemDO().setId(30L));
        when(workOrderBomMapper.selectListByWorkOrderId(501L)).thenReturn(List.of(
                new MesProWorkOrderBomDO().setId(601L).setItemId(30L)));

        MesKingdeeProductionMaterialListSyncResult result = syncService.syncByProductionOrderNos(Set.of("CODXMO20260"));

        assertEquals(1, result.getCreatedCount());
        verify(materialListMapper).insert(any(MesKingdeeProductionMaterialListDO.class));
    }

    private static ErpKingdeeProductionMaterialList buildRow() {
        return ErpKingdeeProductionMaterialList.builder()
                .formId("PRD_PPBOM")
                .entryId("1001")
                .billNo("PPBOM0030888")
                .productCode("AW.106.03.08.10")
                .productionOrderNo("CODXMO20260")
                .productionOrderLineNo(1)
                .productionOrderStatus("计划")
                .childMaterialCode("A001.02.014.300")
                .childMaterialName("造影导管软端")
                .childMaterialSpecification("4F")
                .childMaterialType("标准件")
                .numerator(new BigDecimal("3"))
                .denominator(new BigDecimal("1000"))
                .childUnitName("支")
                .drawingNumber("ZYDG-001")
                .requiredQuantity(BigDecimal.ONE)
                .issueMethod("直接领料")
                .demandTime(LocalDateTime.of(2026, 6, 12, 0, 0))
                .sourceModifyTime(LocalDateTime.of(2026, 6, 12, 8, 30))
                .rawPayload("[1001]")
                .build();
    }


    @Test
    void autoSeeksOriginalCursorRefreshesPerPageAndStopsAtFailedWrite() {
        var start = LocalDateTime.of(2026, 12, 25, 0, 0);
        var end = start.plusDays(1);
        var run = cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncRunDO.builder()
                .id(92L).triggerType("AUTO").syncType("PRODUCTION_MATERIAL_LIST")
                .windowStartTime(start).windowEndTime(end).build();
        when(runMapper.selectById(92L)).thenReturn(run);
        var cursor = cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterialListCursor.of(buildRow()).toJson();
        var checkpoint = cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO.builder()
                .cursorJson(cursor).mode("AUTO_UPDATE").exhausted(false).build();
        when(checkpointService.open(org.mockito.ArgumentMatchers.eq(92L), any(),
                org.mockito.ArgumentMatchers.eq("AUTO_UPDATE"))).thenReturn(checkpoint);
        var written = new java.util.concurrent.atomic.AtomicInteger();
        var holdingMutex = new java.util.concurrent.atomic.AtomicBoolean();
        when(sourceLock.withProductionWrite(any())).thenAnswer(call -> {
            org.junit.jupiter.api.Assertions.assertTrue(holdingMutex.compareAndSet(false, true));
            try {
                return call.<java.util.function.Supplier<?>>getArgument(0).get();
            } finally {
                holdingMutex.set(false);
            }
        });
        when(batchWriter.writeRefreshPage(org.mockito.ArgumentMatchers.eq(92L), any())).thenAnswer(call -> {
            org.junit.jupiter.api.Assertions.assertTrue(holdingMutex.get());
            if (written.getAndIncrement() == 1) throw new IllegalStateException("second commit interrupted");
            return cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 0, 1, 0, 0);
        });
        org.mockito.Mockito.doAnswer(call -> {
            assertEquals(start, call.getArgument(1));
            assertEquals(end, call.getArgument(2));
            assertEquals(cursor, call.getArgument(3));
            java.util.function.Consumer<List<ErpKingdeeProductionMaterialList>> pages = call.getArgument(4);
            pages.accept(List.of(buildRow()));
            assertEquals(1, written.get());
            org.junit.jupiter.api.Assertions.assertFalse(holdingMutex.get());
            pages.accept(List.of(buildRow()));
            return org.junit.jupiter.api.Assertions.fail("must stop when the second commit fails");
        }).when(client).forEachProductionMaterialListPage(any(), any(), any(), any(), any());
        var error = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> syncService.syncAutomaticWindow(92L, start, end));
        assertEquals("second commit interrupted", error.getCause().getMessage());
        verify(checkpointService, never()).finish(92L);
        verify(client, never()).fetchProductionMaterialListsModifiedBetween(any(), any(), any());
        org.junit.jupiter.api.Assertions.assertFalse(holdingMutex.get());
    }
}
