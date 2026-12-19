package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.OrderMaterialRegistrationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderActiveOrderPickListCompletionSourceServiceTest {

    @Mock private OrderPickMaterialCatalog materialCatalog;
    @Mock private MesProcessPoolActiveOrderProcessSnapshotMapper processes;
    @Mock private MesKingdeeProductionMaterialListMapper materialLists;
    @Mock private MesProcessPoolActiveOrderTransferTraceMapper history;
    @Mock private OrderMaterialRegistrationMapper registrations;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private ErpKingdeeProductionPickListMapper pickListMapper;
    @Mock private ErpKingdeeProductionPickListItemMapper pickListItemMapper;
    @Mock private MesProcessPoolActiveOrderPickListBindingMapper bindingMapper;
    @Mock private MesProcessPoolActiveOrderPickListBindingItemMapper bindingItemMapper;
    @Mock private cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionPickListService pickListSyncService;
    @Mock private MesLocalTestRunSourceGuard localSources;
    private MesFormalProductionPickListSourceResolver resolver;
    private MesTeamLeaderActiveOrderPickListCompletionSourceService service;

    @BeforeEach
    void setUp() {
        resolver = new MesFormalProductionPickListSourceResolver(workOrderMapper, pickListMapper, pickListItemMapper, localSources);
        org.springframework.test.util.ReflectionTestUtils.setField(resolver, "pickListSyncService", pickListSyncService);
        service = new MesTeamLeaderActiveOrderPickListCompletionSourceService(resolver, bindingMapper, bindingItemMapper, materialCatalog);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectById(30L)).thenReturn(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder()
                        .id(30L).code("MO-001").build());
    }

    @Test
    void freezesEveryMatchingFormalPickList() {
        ErpKingdeeProductionPickListItemDO firstItem = item(101L, 1001L);
        ErpKingdeeProductionPickListItemDO secondItem = item(102L, 1002L);
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(firstItem, secondItem));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        when(pickListMapper.selectById(102L)).thenReturn(header(102L));
        MesProcessPoolActiveOrderPickListBindingDO first = binding(101L).setId(8101L)
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver
                        .snapshotHash(header(101L), List.of(firstItem)));
        MesProcessPoolActiveOrderPickListBindingDO second = binding(102L).setId(8102L)
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver
                        .snapshotHash(header(102L), List.of(secondItem)));
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(), List.of(first, second));
        when(bindingItemMapper.selectListByBindingId(8101L)).thenReturn(List.of(frozen(8101L, firstItem)));
        when(bindingItemMapper.selectListByBindingId(8102L)).thenReturn(List.of(frozen(8102L, secondItem)));
        when(bindingMapper.insert(any(MesProcessPoolActiveOrderPickListBindingDO.class))).thenReturn(1);
        when(bindingItemMapper.insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO.class))).thenReturn(1);

        List<MesProcessPoolActiveOrderPickListBindingDO> result = service.freezeAll(order(), 20L, "complete-1");

        verify(materialCatalog).validateGroupedIssues(org.mockito.ArgumentMatchers.eq(order()), org.mockito.ArgumentMatchers.argThat(
                codes -> codes.get().equals(java.util.Set.of(firstItem.getMaterialNumber(), secondItem.getMaterialNumber()))));
        assertEquals(List.of(101L, 102L), result.stream()
                .map(MesProcessPoolActiveOrderPickListBindingDO::getPickListId).toList());
        org.mockito.Mockito.verifyNoInteractions(pickListSyncService);
        verify(bindingMapper, org.mockito.Mockito.times(2)).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verify(bindingItemMapper, org.mockito.Mockito.times(2)).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO.class));
    }

    @Test
    void missingFormalPickListFailsBeforeWriting() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.freezeAll(order(), 20L, "complete-1"));
        assertEquals("ERP中未查询到生产订单(MO-001)对应的领料单，无法继续完工",
                error.getMessage());
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verify(bindingItemMapper, never()).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO.class));
    }

    @Test
    void completionContinuesAfterImportingAnApprovedBill() {
        var sourceItem = item(101L, 1001L);
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(), List.of(sourceItem));
        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenReturn(1);
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        var saved = binding(101L).setId(8101L).setSourceSnapshotHash(
                MesFormalProductionPickListSourceResolver.snapshotHash(header(101L), List.of(sourceItem)));
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(), List.of(saved));
        when(bindingItemMapper.selectListByBindingId(8101L)).thenReturn(List.of(frozen(8101L, sourceItem)));
        when(bindingMapper.insert(any(MesProcessPoolActiveOrderPickListBindingDO.class))).thenReturn(1);
        when(bindingItemMapper.insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO.class))).thenReturn(1);
        assertEquals(1, service.freezeAll(order(), 20L, "complete-1").size());
        var sequence = org.mockito.Mockito.inOrder(pickListItemMapper, pickListSyncService);
        sequence.verify(pickListItemMapper).selectListByProductionOrderNo("MO-001");
        sequence.verify(pickListSyncService).syncByProductionOrderNo("MO-001");
        sequence.verify(pickListItemMapper).selectListByProductionOrderNo("MO-001");
    }

    @Test
    void importedUnapprovedBillStillBlocksCompletion() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(), List.of(item(101L, 1001L)));
        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenReturn(1);
        when(pickListMapper.selectById(101L)).thenReturn(header(101L).setDocumentStatus("A"));
        assertThrows(ServiceException.class, () -> service.freezeAll(order(), 20L, "complete-1"));
        org.mockito.Mockito.verifyNoInteractions(bindingMapper, bindingItemMapper);
    }

    @Test
    void erpFailureStopsCompletionWithoutWritingBindings() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        when(pickListSyncService.syncByProductionOrderNo("MO-001"))
                .thenThrow(new IllegalStateException("ERP连接失败"));
        assertEquals("ERP连接失败", assertThrows(IllegalStateException.class,
                () -> service.freezeAll(order(), 20L, "complete-1")).getMessage());
        org.mockito.Mockito.verifyNoInteractions(bindingMapper, bindingItemMapper);
    }

    @Test
    void previewAndLocalTestSourcesNeverImportFromErp() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        assertEquals(0, resolver.preview(30L).sources().size());
        when(localSources.validate(any(), org.mockito.ArgumentMatchers.eq(true))).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.freezeAll(order(), 20L, "complete-1"));
        org.mockito.Mockito.verifyNoInteractions(pickListSyncService);
    }

    @Test
    void invalidSecondPickListFailsBeforeWritingAnyBinding() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(item(101L, 1001L), item(102L, 1002L)));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        when(pickListMapper.selectById(102L)).thenReturn(header(102L).setDocumentStatus("A"));

        assertThrows(ServiceException.class, () -> service.freezeAll(order(), 20L, "complete-1"));
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verify(bindingItemMapper, never()).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO.class));
    }

    @Test
    void secondPickListQuantityChangeChangesSnapshotHash() {
        ErpKingdeeProductionPickListItemDO baseline = item(102L, 1002L)
                .setRequestedQuantity(new BigDecimal("8")).setBaseActualQuantity(new BigDecimal("7"));
        String baselineHash = MesFormalProductionPickListSourceResolver
                .snapshotHash(header(102L), List.of(baseline));

        String requestedChanged = MesFormalProductionPickListSourceResolver.snapshotHash(
                header(102L), List.of(item(102L, 1002L)
                        .setRequestedQuantity(new BigDecimal("9")).setBaseActualQuantity(new BigDecimal("7"))));
        String baseActualChanged = MesFormalProductionPickListSourceResolver.snapshotHash(
                header(102L), List.of(item(102L, 1002L)
                        .setRequestedQuantity(new BigDecimal("8")).setBaseActualQuantity(new BigDecimal("6"))));

        org.junit.jupiter.api.Assertions.assertNotEquals(baselineHash, requestedChanged);
        org.junit.jupiter.api.Assertions.assertNotEquals(baselineHash, baseActualChanged);
    }

    @Test
    void existingSecondBindingWithSameItemCountButChangedFrozenIdentityConflicts() {
        ErpKingdeeProductionPickListItemDO firstItem = item(101L, 1001L);
        ErpKingdeeProductionPickListItemDO secondItem = item(102L, 1002L);
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(firstItem, secondItem));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        when(pickListMapper.selectById(102L)).thenReturn(header(102L));
        MesProcessPoolActiveOrderPickListBindingDO first = binding(101L).setId(8101L)
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver
                        .snapshotHash(header(101L), List.of(firstItem)));
        MesProcessPoolActiveOrderPickListBindingDO second = binding(102L).setId(8102L)
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver
                        .snapshotHash(header(102L), List.of(secondItem)));
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(first, second));
        when(bindingItemMapper.selectListByBindingId(8101L)).thenReturn(List.of(frozen(8101L, firstItem)));
        when(bindingItemMapper.selectListByBindingId(8102L)).thenReturn(List.of(
                frozen(8102L, secondItem).setPickListItemId(9999L).setItemSnapshotHash("tampered")));

        assertThrows(ServiceException.class, () -> service.freezeAll(order(), 20L, "complete-1"));
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void existingFirstBindingIsReusedAndOnlyMissingSecondBindingIsInserted() {
        ErpKingdeeProductionPickListItemDO firstItem = item(101L, 1001L);
        ErpKingdeeProductionPickListItemDO secondItem = item(102L, 1002L);
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(firstItem, secondItem));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        when(pickListMapper.selectById(102L)).thenReturn(header(102L));
        MesProcessPoolActiveOrderPickListBindingDO first = binding(101L).setId(8101L)
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver
                        .snapshotHash(header(101L), List.of(firstItem)));
        MesProcessPoolActiveOrderPickListBindingDO second = binding(102L).setId(8102L)
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver
                        .snapshotHash(header(102L), List.of(secondItem)));
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(first), List.of(first, second));
        when(bindingItemMapper.selectListByBindingId(8101L)).thenReturn(List.of(frozen(8101L, firstItem)));
        when(bindingItemMapper.selectListByBindingId(8102L)).thenReturn(List.of(frozen(8102L, secondItem)));
        when(bindingMapper.insert(any(MesProcessPoolActiveOrderPickListBindingDO.class))).thenReturn(1);
        when(bindingItemMapper.insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO.class))).thenReturn(1);

        List<MesProcessPoolActiveOrderPickListBindingDO> result = service.freezeAll(order(), 20L, "complete-1");

        assertEquals(List.of(101L, 102L), result.stream()
                .map(MesProcessPoolActiveOrderPickListBindingDO::getPickListId).toList());
        verify(bindingMapper, org.mockito.Mockito.times(1)).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verify(bindingItemMapper, org.mockito.Mockito.times(1)).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO.class));
    }

    @Test
    void removedSourcePreservesEarlierFrozenBindingWithoutBlocking() {
        ErpKingdeeProductionPickListItemDO firstItem = item(101L, 1001L);
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of(firstItem));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        MesProcessPoolActiveOrderPickListBindingDO first = binding(101L).setId(8101L)
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver
                        .snapshotHash(header(101L), List.of(firstItem)));
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(first, binding(999L).setId(8999L)));

        when(bindingItemMapper.selectListByBindingId(8101L)).thenReturn(List.of(frozen(8101L, firstItem)));
        assertEquals(2, service.freezeAll(order(), 20L, "complete-1").size());
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void modifiedErpDocumentKeepsOriginalFrozenEvidenceAndDoesNotBlockCompletion() {
        var original = item(101L, 1001L).setActualQuantity(new BigDecimal("7"));
        var current = item(101L, 1001L).setActualQuantity(new BigDecimal("8")).setLotNumber(null);
        var originalHash = MesFormalProductionPickListSourceResolver.snapshotHash(header(101L), List.of(original));
        var frozenBinding = binding(101L).setId(8101L).setSourceSnapshotHash(originalHash);
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of(current));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(frozenBinding));
        var result = service.freezeAll(order(), 20L, "complete-1");
        assertEquals(originalHash, result.get(0).getSourceSnapshotHash());
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        org.mockito.Mockito.verifyNoInteractions(bindingItemMapper);
    }

    private MesProcessPoolActiveOrderDO useCatalogWithoutInputs() {
        var catalog = new OrderPickMaterialCatalog(processes, mock(MesMdItemMapper.class), mock(MesMdUnitMeasureMapper.class),
                workOrderMapper, materialLists, pickListItemMapper, history);
        org.springframework.test.util.ReflectionTestUtils.setField(catalog, "registrations", registrations);
        service = new MesTeamLeaderActiveOrderPickListCompletionSourceService(resolver, bindingMapper, bindingItemMapper, catalog);
        String json = """
                {"routeProcessId":1,"processId":101,"inputMaterialIds":[],"outputMaterialIds":[]}
                """;
        when(processes.selectListByActiveOrderId(10L)).thenReturn(List.of(
                MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(10L).workOrderId(30L)
                        .routeId(40L).routeVersionId(50L).routeProcessId(1L).processId(101L)
                        .productionConfigSnapshotJson(json).productionConfigSnapshotSha256(DigestUtil.sha256Hex(json)).build()));
        return order().setRouteId(40L).setRouteVersionId(50L);
    }

    @Test
    void noInputsNoLocalOrErpPicksAndNoMaterialListReportsBothAtPreviewAndCompletion() {
        var active = useCatalogWithoutInputs();
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        when(materialLists.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        var preview = service.previewForCompletion(active);
        assertEquals(List.of("PICK_LIST_MISSING", "MATERIAL_LIST_MISSING"), codes(preview));
        assertTrue(preview.get(1).message().contains("缺少生产用料清单"));
        verifyNoInteractions(pickListSyncService);

        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenReturn(0);
        var submitted = service.freezeForCompletion(active, 20L, "complete-1");
        assertEquals(codes(preview), codes(submitted));
        assertEquals(preview.get(1), submitted.get(1));
        verify(pickListSyncService).syncByProductionOrderNo("MO-001");
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verifyNoInteractions(bindingItemMapper);
    }

    @Test
    void manualEntryUnitConflictIsReportedAtPreviewAndCompletionEvenWithoutGroupedInputs() {
        var active = useCatalogWithoutInputs();
        when(materialLists.selectListByProductionOrderNo("MO-001")).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().productionOrderNo("MO-001").childMaterialCode("M11").childUnitName("盒").build(),
                MesKingdeeProductionMaterialListDO.builder().productionOrderNo("MO-001").childMaterialCode("M11").childUnitName("件").build()));
        var preview = service.previewForCompletion(active);
        assertEquals(List.of("PICK_LIST_MISSING", "PICK_LIST_MATERIAL_CONFLICT"), codes(preview));
        assertTrue(preview.get(1).message().contains("M11"));
        assertEquals(preview.get(1), service.freezeForCompletion(active, 20L, "complete-1").get(1));
        verifyNoInteractions(bindingItemMapper);
    }

    @Test
    void materialListReadFailureIsNotTreatedAsAnEmptyList() {
        var active = useCatalogWithoutInputs();
        var failure = new IllegalStateException("生产用料清单读取失败");
        when(materialLists.selectListByProductionOrderNo("MO-001")).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.previewForCompletion(active)));
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.freezeForCompletion(active, 20L, "complete-1")));
    }

    @Test
    void previewDoesNotSyncAndOnlyCompletionCanReportErpAbsence() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        var preview = service.previewForCompletion(order());
        assertEquals(List.of("PICK_LIST_MISSING"), codes(preview));
        assertTrue(preview.get(0).message().contains("本地"));
        verifyNoInteractions(pickListSyncService);

        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenReturn(0);
        var issues = service.freezeForCompletion(order(), 20L, "complete-1");
        assertEquals(List.of("PICK_LIST_MISSING"), codes(issues));
        assertTrue(issues.get(0).message().contains("ERP"));
        verify(pickListSyncService).syncByProductionOrderNo("MO-001");
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verifyNoInteractions(bindingItemMapper);
    }

    @Test
    void importedUnapprovedBillIsNotBoundOrUsedAsEvidence() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(), List.of(item(101L, 1001L)));
        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenReturn(1);
        when(pickListMapper.selectById(101L)).thenReturn(header(101L).setDocumentStatus("A"));
        var issues = service.freezeForCompletion(order(), 20L, "complete-1");
        assertEquals(List.of("PICK_LIST_MISSING", "PICK_LIST_UNAPPROVED"), codes(issues));
        assertTrue(issues.get(1).message().contains("PL-101"));
        verify(materialCatalog).inspectForCompletion(order(), "MO-001", Set.of());
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verifyNoInteractions(bindingItemMapper);
    }

    @ParameterizedTest
    @CsvSource({"领料含本单未选用的分组物料：MAT-1001,PICK_LIST_MATERIAL_CONFLICT",
            "冻结输入物料缺少实领记录，请核对领料或工序间流转登记：MAT-X,PICK_LIST_MATERIAL_MISSING"})
    void groupedIssueDoesNotDiscardApprovedBillsOrAdmitInvalidOnes(String message, String code) {
        var approved = item(101L, 1001L);
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of(
                item(103L, 1003L).setMaterialNumber(" "), item(102L, 1002L), approved));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        when(pickListMapper.selectById(102L)).thenReturn(header(102L).setDocumentStatus("B"));
        when(pickListMapper.selectById(103L)).thenReturn(header(103L));
        when(materialCatalog.inspectForCompletion(order(), "MO-001", Set.of("MAT-1001")))
                .thenReturn(List.of(new MesOrderException(code, message)));
        var preview = service.previewForCompletion(order());
        assertEquals(List.of("PICK_LIST_UNAPPROVED", "PICK_LIST_MATERIAL_MISSING", code), codes(preview));
        assertEquals(message, preview.get(2).message());
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
        verifyNoInteractions(bindingItemMapper, pickListSyncService);

        var saved = bound(approved);
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(), List.of(saved));
        when(bindingItemMapper.selectListByBindingId(saved.getId())).thenReturn(List.of(frozen(saved.getId(), approved)));
        when(bindingMapper.insert(any(MesProcessPoolActiveOrderPickListBindingDO.class))).thenReturn(1);
        when(bindingItemMapper.insert(any(MesProcessPoolActiveOrderPickListBindingItemDO.class))).thenReturn(1);
        assertEquals(preview, service.freezeForCompletion(order(), 20L, "complete-1"));
        verify(bindingMapper).insert(argThat((MesProcessPoolActiveOrderPickListBindingDO row) ->
                row.getPickListId().equals(101L) && saved.getSourceSnapshotHash().equals(row.getSourceSnapshotHash())));
        verify(bindingItemMapper).insert(argThat((MesProcessPoolActiveOrderPickListBindingItemDO row) ->
                row.getPickListItemId().equals(1001L) && "MAT-1001".equals(row.getMaterialNumber())));
        verify(materialCatalog, org.mockito.Mockito.times(2)).inspectForCompletion(order(), "MO-001", Set.of("MAT-1001"));
    }

    @Test
    void retainedBindingStillCountsWhenErpHasNoBill() {
        var original = item(101L, 1001L);
        var binding = bound(original);
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(binding));
        when(bindingItemMapper.selectListByBindingId(binding.getId())).thenReturn(List.of(frozen(binding.getId(), original)));
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenReturn(0);
        assertEquals(List.of("PICK_LIST_SOURCE_ABSENT"), codes(service.freezeForCompletion(order(), 20L, "complete-1")));
        verify(materialCatalog).inspectForCompletion(order(), "MO-001", Set.of("MAT-1001"));
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void changedBillCannotReplaceFrozenMaterials() {
        var original = item(101L, 1001L);
        var binding = bound(original);
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(binding));
        when(bindingItemMapper.selectListByBindingId(binding.getId())).thenReturn(List.of(frozen(binding.getId(), original)));
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of(item(101L, 1002L)));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        assertEquals(List.of("PICK_LIST_CHANGED"), codes(service.freezeForCompletion(order(), 20L, "complete-1")));
        verify(materialCatalog).inspectForCompletion(order(), "MO-001", Set.of("MAT-1001"));
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void businessLookingErpExceptionAndMissingImportReadbackAreNotAbsence() {
        var failure = new ServiceException(400, "领料含本单未选用的分组物料：ERP");
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of());
        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenThrow(failure).thenReturn(1);
        assertSame(failure, assertThrows(ServiceException.class,
                () -> service.freezeForCompletion(order(), 20L, "complete-1")));
        assertThrows(IllegalStateException.class, () -> service.freezeForCompletion(order(), 20L, "complete-2"));
        verifyNoInteractions(bindingMapper, bindingItemMapper, materialCatalog);
    }

    @Test
    void partialImportReadbackIsNotAnApprovedSubset() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(), List.of(item(101L, 1001L)));
        when(pickListSyncService.syncByProductionOrderNo("MO-001")).thenReturn(2);
        assertThrows(IllegalStateException.class, () -> service.freezeForCompletion(order(), 20L, "complete-1"));
        verifyNoInteractions(bindingMapper, bindingItemMapper, materialCatalog);
    }

    @Test
    void unapprovedStatusDoesNotHideForeignOrderOrLocalTestIdentity() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001"))
                .thenReturn(List.of(item(101L, 1001L).setProductionOrderNo("MO-002")), List.of(item(101L, 1001L)));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L).setDocumentStatus("A"),
                header(101L).setSourceFormId(MesLocalTestRunSourceGuard.SOURCE));
        assertThrows(MesFormalProductionPickListSourceException.class, () -> service.previewForCompletion(order()));
        assertThrows(MesFormalProductionPickListSourceException.class,
                () -> service.freezeForCompletion(order(), 20L, "complete-1"));
        verifyNoInteractions(bindingMapper, bindingItemMapper, pickListSyncService);
    }

    @Test
    void selectedManualOrderMustMatchAndMustNeverImportErp() {
        var selection = new OrderPickSelection(1, "MANUAL", 100L, "MES-100", null, null, 20L,
                java.time.LocalDateTime.of(2026, 12, 1, 8, 0), "MO-002", List.of(
                new OrderPickSelection.Line(1L, 1L, "M", "原料", null, "件", "A", BigDecimal.ONE)));
        var active = order().setPickSelectionJson(JsonUtils.toJsonString(selection));
        assertThrows(MesFormalProductionPickListSourceException.class,
                () -> service.freezeForCompletion(active, 20L, "complete-1"));
        verifyNoInteractions(pickListSyncService, pickListItemMapper, bindingMapper, bindingItemMapper);
    }

    @Test
    void bindingOwnershipAndMissingFrozenLinesRemainHardErrors() {
        var binding = bound(item(101L, 1001L));
        when(bindingMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(binding));
        binding.setWorkOrderId(31L);
        assertThrows(ServiceException.class, () -> service.previewForCompletion(order()));
        binding.setWorkOrderId(30L);
        assertThrows(ServiceException.class, () -> service.previewForCompletion(order()));
        verifyNoInteractions(materialCatalog, pickListSyncService);
    }

    @Test
    void catalogIdentityAndUnexpectedFailuresStillPropagate() {
        var failure = OrderPickSelection.invalid("领料含本单未选用的分组物料：不能按文案识别异常");
        when(materialCatalog.inspectForCompletion(order(), "MO-001", Set.of()))
                .thenThrow(failure, new IllegalStateException("读取失败"));
        assertSame(failure, assertThrows(ServiceException.class, () -> service.previewForCompletion(order())));
        assertThrows(IllegalStateException.class, () -> service.freezeForCompletion(order(), 20L, "complete-1"));
        verify(bindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void bindingItemInsertFailureAndMissingReadbackCannotBeRecordedAsBusinessIssues() {
        when(pickListItemMapper.selectListByProductionOrderNo("MO-001")).thenReturn(List.of(item(101L, 1001L)));
        when(pickListMapper.selectById(101L)).thenReturn(header(101L));
        when(bindingMapper.insert(any(MesProcessPoolActiveOrderPickListBindingDO.class))).thenReturn(1);
        when(bindingItemMapper.insert(any(MesProcessPoolActiveOrderPickListBindingItemDO.class))).thenReturn(0, 1);
        assertThrows(ServiceException.class, () -> service.freezeForCompletion(order(), 20L, "complete-1"));
        assertThrows(ServiceException.class, () -> service.freezeForCompletion(order(), 20L, "complete-2"));
    }

    private List<String> codes(List<MesOrderException> issues) {
        return issues.stream().map(MesOrderException::code).toList();
    }

    private MesProcessPoolActiveOrderPickListBindingDO bound(ErpKingdeeProductionPickListItemDO item) {
        Long id = item.getProductionPickListId();
        return binding(id).setBindingStatus("BOUND").setSourceBillNo("PL-" + id).setSourceDocumentStatus("C")
                .setSourceSnapshotHash(MesFormalProductionPickListSourceResolver.snapshotHash(header(id), List.of(item)));
    }

    private MesProcessPoolActiveOrderDO order() {
        return MesProcessPoolActiveOrderDO.builder().id(10L).workOrderId(30L).leaderUserId(20L).build();
    }

    private ErpKingdeeProductionPickListDO header(Long id) {
        return ErpKingdeeProductionPickListDO.builder().id(id).sourceFid("FID-" + id)
                .sourceBillNo("PL-" + id).documentStatus("C").build();
    }

    private ErpKingdeeProductionPickListItemDO item(Long pickListId, Long id) {
        return ErpKingdeeProductionPickListItemDO.builder().id(id).productionPickListId(pickListId)
                .sourceFid("FID-" + pickListId).sourceEntryId(String.valueOf(id))
                .sourceLineKey(pickListId + ":" + id).materialNumber("MAT-" + id)
                .actualQuantity(BigDecimal.ONE).productionOrderNo("MO-001").build();
    }

    private MesProcessPoolActiveOrderPickListBindingDO binding(Long pickListId) {
        return MesProcessPoolActiveOrderPickListBindingDO.builder().id(8000L + pickListId)
                .activeOrderId(10L).workOrderId(30L).pickListId(pickListId).build();
    }

    private cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO frozen(
            Long bindingId, ErpKingdeeProductionPickListItemDO item) {
        return cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO
                .builder().id(9000L + item.getId()).bindingId(bindingId).pickListItemId(item.getId())
                .sourceEntryId(item.getSourceEntryId()).sourceLineKey(item.getSourceLineKey())
                .materialNumber(item.getMaterialNumber()).materialName(item.getMaterialName())
                .materialSpecification(item.getMaterialSpecification()).unitName(item.getUnitName())
                .requestedQuantity(item.getRequestedQuantity()).actualQuantity(item.getActualQuantity())
                .baseActualQuantity(item.getBaseActualQuantity()).lotNumber(item.getLotNumber())
                .productionOrderNo(item.getProductionOrderNo()).productionOrderLineNo(item.getProductionOrderLineNo())
                .itemSnapshotHash(MesFormalProductionPickListSourceResolver.itemSnapshotHash(item))
                .build();
    }
}
