package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.unitmeasure.MesMdUnitMeasureDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import org.junit.jupiter.api.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.*;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderPickMaterialCatalogTest {
    final MesProcessPoolActiveOrderProcessSnapshotMapper processes = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
    final MesMdItemMapper items = mock(MesMdItemMapper.class);
    final MesMdUnitMeasureMapper units = mock(MesMdUnitMeasureMapper.class);
    final MesProWorkOrderMapper works = mock(MesProWorkOrderMapper.class);
    final MesKingdeeProductionMaterialListMapper lists = mock(MesKingdeeProductionMaterialListMapper.class);
    final ErpKingdeeProductionPickListItemMapper picks = mock(ErpKingdeeProductionPickListItemMapper.class);
    final cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceMapper pickListHistory = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceMapper.class);
    final OrderPickMaterialCatalog catalog = new OrderPickMaterialCatalog(processes,items,units,works,lists,picks,pickListHistory);
    final MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder().id(7L).workOrderId(9L).routeId(10L).routeVersionId(20L).build();
    MesProcessPoolActiveOrderProcessSnapshotDO process(long id,String inputs,String outputs) {
        String json = "{\"routeProcessId\":"+id+",\"processId\":"+(id+100)+",\"inputMaterialIds\":"+inputs+",\"outputMaterialIds\":"+outputs+"}";
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(7L).workOrderId(9L)
                .routeId(10L).routeVersionId(20L).routeProcessId(id).processId(id+100)
                .processCodeSnapshot("P"+id).processNameSnapshot("工序"+id)
                .productionConfigSnapshotJson(json).productionConfigSnapshotSha256(DigestUtil.sha256Hex(json)).build();
    }
    @BeforeEach void setup() {
        when(pickListHistory.selectPickListHistoryByRoute(10L,20L)).thenReturn(List.of());
        org.springframework.test.util.ReflectionTestUtils.setField(catalog, "registrations",
            mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.OrderMaterialRegistrationMapper.class));
        when(works.selectById(9L)).thenReturn(MesProWorkOrderDO.builder().id(9L).code("MO-9").build());
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of());
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of());
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of(process(1,"[11]","[12]"),process(2,"[11,12]","[]")));
        for (long id : List.of(11L,12L)) when(items.selectById(id)).thenReturn(MesMdItemDO.builder().id(id).code("M"+id).name("物料"+id).unitMeasureId(30L).build());
        when(units.selectById(30L)).thenReturn(MesMdUnitMeasureDO.builder().id(30L).name("件").build());
    }
    @Test void sameOriginalInDifferentProcessesOnlyChecksTheGroupedProcess() {
        var direct = process(1, "[11]", "[]");
        String grouped = """
                {"routeProcessId":1,"processId":101,"inputMaterialIds":[11],"outputMaterialIds":[],
                 "inputMaterialGroups":[{"mode":"ANY","materialIds":[11,12]}],
                 "inputGroupMaterialCodes":{"11":"M11","12":"M12"},
                 "materialGroupWorkOrderId":9,"materialGroupVersionId":20,
                 "materialGroupSelections":{"20:1:inputMaterialGroups:0":{"materialId":11}}}
                """;
        String mapping = """
                "inputReplacements":[{"productCode":"P","inputIds":["11"],"materialCode":"B"}],
                """;
        direct.setProductionConfigSnapshotJson(grouped).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(grouped));
        var mapped = process(2, "[11]", "[]");
        String json = "{" + mapping + mapped.getProductionConfigSnapshotJson().substring(1);
        mapped.setProductionConfigSnapshotJson(json).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(json));
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of(direct, mapped));
        assertThrows(ServiceException.class, () -> catalog.validateGroupedIssues(order, () -> Set.of("B")));
        assertDoesNotThrow(() -> catalog.validateGroupedIssues(order, () -> Set.of("M11")));
        String groupedMapped = "{" + mapping + grouped.substring(1);
        direct.setProductionConfigSnapshotJson(groupedMapped).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(groupedMapped));
        assertDoesNotThrow(() -> catalog.validateGroupedIssues(order, () -> Set.of("B")));
        assertThrows(ServiceException.class, () -> catalog.validateGroupedIssues(order, () -> Set.of("M11")));
    }
    @Test void nonSelectedInputCannotBeAddedBackByTheOrderList() {
        var snapshot = process(1, "[11]", "[]");
        String json = """
                {"routeProcessId":1,"processId":101,"inputMaterialIds":[11],"outputMaterialIds":[],
                 "inputMaterialGroups":[{"mode":"ANY","materialIds":[11,12]}],
                 "inputGroupMaterialCodes":{"11":"M11","12":"M12"},
                 "materialGroupWorkOrderId":9,"materialGroupVersionId":20,
                 "materialGroupSelections":{"20:1:inputMaterialGroups:0":{"materialId":11}}}
                """;
        snapshot.setProductionConfigSnapshotJson(json).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(json));
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of(snapshot));
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(MesKingdeeProductionMaterialListDO.builder()
                .productionOrderNo("MO-9").childMaterialCode("M12").childUnitName("件").build()));
        var other = items.selectById(12L);
        when(items.selectByCode("M12")).thenReturn(other);
        assertEquals(List.of(11L), catalog.list(order).stream().map(OrderPickMaterialCatalog.Material::materialId).toList());
        assertEquals(List.of(11L), catalog.frozenInputs(order).stream().map(OrderPickMaterialCatalog.Material::materialId).toList());
        assertDoesNotThrow(() -> catalog.validateGroupedIssues(order, () -> java.util.Set.of("M11")));
        assertThrows(ServiceException.class, () -> catalog.validateGroupedIssues(order, () -> java.util.Set.of()));
        assertThrows(ServiceException.class, () -> catalog.validateGroupedIssues(order, () -> java.util.Set.of("M11", "M12")));
        var issues = catalog.inspectForCompletion(order, "MO-9", Set.of("M12"));
        assertEquals(2, issues.size());
        assertTrue(issues.stream().anyMatch(i -> "PICK_LIST_MATERIAL_CONFLICT".equals(i.code()) && i.message().contains("M12")));
        assertTrue(issues.stream().anyMatch(i -> "PICK_LIST_MATERIAL_MISSING".equals(i.code()) && i.message().contains("M11")));
        var registrations = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.OrderMaterialRegistrationMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(catalog, "registrations", registrations);
        var wip = new OrderPickMaterialCatalog.Material(11L,"M11","半成品",null,"件",List.of());
        var registration = new OrderMaterialRegistrationService.Selection(1,"MES-BOM-1","MO-9",1L,
                java.time.LocalDateTime.now(),"流转",List.of(new OrderMaterialRegistrationService.Line(1L,wip,"TRANSFER",null)));
        when(registrations.latest(order.getTenantId(),7L)).thenReturn(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(registration));
        assertDoesNotThrow(() -> catalog.validateGroupedIssues(order, () -> java.util.Set.of()));
        assertTrue(catalog.inspectForCompletion(order, "MO-9", Set.of()).isEmpty());
    }
    @Test void confirmedManualListOnlyExposesWarehouseMaterialsToPicking() {
        var registrations = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.OrderMaterialRegistrationMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(catalog, "registrations", registrations);
        var raw = new OrderPickMaterialCatalog.Material(11L,"M11","原料",null,"件",List.of());
        var wip = new OrderPickMaterialCatalog.Material(12L,"M12","半成品",null,"件",List.of());
        var selection = new OrderMaterialRegistrationService.Selection(1,"MES-BOM-1","MO-9",1L,java.time.LocalDateTime.now(),"登记",List.of(
            new OrderMaterialRegistrationService.Line(1L,raw,"ISSUE",java.math.BigDecimal.TEN),
            new OrderMaterialRegistrationService.Line(2L,wip,"TRANSFER",null)));
        when(registrations.latest(order.getTenantId(),7L)).thenReturn(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(selection));
        assertEquals(List.of(raw),catalog.list(order));
        verifyNoInteractions(lists,picks,processes);
        assertTrue(catalog.inspectForCompletion(order, "MO-9", Set.of("M11")).isEmpty());
        assertThrows(ServiceException.class, () -> catalog.inspectForCompletion(order, "OTHER", Set.of()));
        verifyNoInteractions(lists, picks, pickListHistory);
    }

    @Test void manualProductionListUsesOnlyFrozenInputsWithoutReadingErpDocuments() {
        when(lists.selectListByProductionOrderNo("MO-9")).thenThrow(new IllegalStateException("ERP unavailable"));
        when(picks.selectListByProductionOrderNo("MO-9")).thenThrow(new IllegalStateException("ERP unavailable"));
        var result = catalog.frozenInputs(order);
        assertEquals(List.of("M11", "M12"), result.stream().map(OrderPickMaterialCatalog.Material::code).toList());
        assertEquals(List.of("工序1", "工序2"), result.get(0).processes().stream().map(OrderPickMaterialCatalog.Process::name).toList());
        verifyNoInteractions(lists, picks);
    }

    @Test void frozenInputsAreMergedAndRemainSelectableWhenAlsoProducedByTheRoute() {
        var result = catalog.list(order);
        assertEquals(2,result.size());
        assertEquals(11L,result.get(0).materialId());
        assertEquals(List.of("工序1","工序2"),result.get(0).processes().stream().map(OrderPickMaterialCatalog.Process::name).toList());
        assertEquals(12L,result.get(1).materialId());
        assertEquals("件",result.get(0).unit());
    }
    @Test void mergesWholeOrderMaterialsAcrossMultipleDocumentsWithoutRequiringProcessBindings() {
        for (long id : List.of(11L,13L,14L))
            when(items.selectByCode("M"+id)).thenReturn(MesMdItemDO.builder().id(id).code("M"+id).name("物料"+id).unitMeasureId(30L).build());
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().productionOrderNo("MO-9").childMaterialCode("M13").childUnitName("件").build(),
                MesKingdeeProductionMaterialListDO.builder().productionOrderNo("MO-9").childMaterialCode("M11").childUnitName("件").build()));
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(
                ErpKingdeeProductionPickListItemDO.builder().productionOrderNo("MO-9").materialNumber("M13").unitName("件").build(),
                ErpKingdeeProductionPickListItemDO.builder().productionOrderNo("MO-9").materialNumber("M14").unitName("件").build(),
                ErpKingdeeProductionPickListItemDO.builder().productionOrderNo("MO-9").materialNumber("M14").unitName("件").build()));
        var result = catalog.list(order);
        assertEquals(List.of("M13","M11","M14","M12"),result.stream().map(OrderPickMaterialCatalog.Material::code).toList());
        assertTrue(result.get(0).processes().isEmpty());
        assertEquals(2,result.get(1).processes().size());
        verify(lists).selectListByProductionOrderNo("MO-9");
        verify(picks).selectListByProductionOrderNo("MO-9");
    }
    @Test void historicalPickListMaterialIsAddedBeforeOtherCatalogSourcesForSameRouteVersion() {
        when(items.selectByCode("M13")).thenReturn(MesMdItemDO.builder().id(13L).code("M13").name("历史物料").unitMeasureId(30L).build());
        var trace = MesProcessPoolActiveOrderTransferTraceDO.builder().routeId(10L).routeVersionId(20L)
                .sourceSnapshotJson("{\"pickListItem\":{\"materialNumber\":\"M13\",\"unitName\":\"盒\"}}")
                .build();
        when(pickListHistory.selectPickListHistoryByRoute(10L,20L)).thenReturn(List.of(trace));
        var result = catalog.list(order);
        assertEquals("M13",result.get(0).code());
        assertEquals("盒",result.get(0).unit());
    }
    @Test void manualPickingStillRejectsConflictingUnitsButCompletionIgnoresThem() {
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().productionOrderNo("OTHER").childMaterialCode("M11").childUnitName("件").build()));
        assertThrows(ServiceException.class,()->catalog.list(order));
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().productionOrderNo("MO-9").childMaterialCode("M11").childUnitName("盒").build()));
        when(items.selectByCode("M11")).thenReturn(MesMdItemDO.builder().id(11L).code("M11").name("物料11").unitMeasureId(30L).build());
        assertEquals("盒",catalog.list(order).get(0).unit());
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(
                ErpKingdeeProductionPickListItemDO.builder().productionOrderNo("MO-9").materialNumber("M11").unitName("件").build()));
        assertEquals("件",catalog.list(order).get(0).unit());
        assertTrue(catalog.inspectForCompletion(order, "MO-9", Set.of("M11")).isEmpty());
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(
                ErpKingdeeProductionPickListItemDO.builder().productionOrderNo("MO-9").materialNumber("M11").unitName("件").build(),
                ErpKingdeeProductionPickListItemDO.builder().productionOrderNo("MO-9").materialNumber("M11").unitName("盒").build()));
        assertThrows(ServiceException.class,()->catalog.list(order));
        assertTrue(catalog.inspectForCompletion(order, "MO-9", Set.of("M11")).isEmpty());
    }
    @Test void completionDoesNotReadHistoryEvenWhenTheSameRouteUsedDifferentUnits() {
        var trace = MesProcessPoolActiveOrderTransferTraceDO.builder().routeId(10L).routeVersionId(20L)
                .sourceSnapshotJson("{\"pickListItem\":{\"materialNumber\":\"M11\",\"unitName\":\"支\"}}")
                .build();
        when(pickListHistory.selectPickListHistoryByRoute(10L,20L)).thenReturn(List.of(trace));
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(ErpKingdeeProductionPickListItemDO.builder()
                .productionOrderNo("MO-9").materialNumber("M11").unitName("支").build()));
        assertEquals(List.of("MATERIAL_LIST_MISSING"), catalog.inspectForCompletion(order, "MO-9", Set.of("M11"))
                .stream().map(MesOrderException::code).toList());
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(MesKingdeeProductionMaterialListDO.builder()
                .productionOrderNo("MO-9").childMaterialCode("M11").childUnitName("Pcs").build()));
        assertTrue(catalog.inspectForCompletion(order, "MO-9", Set.of("M11")).isEmpty());
        verifyNoInteractions(pickListHistory);
        assertThrows(ServiceException.class, () -> catalog.list(order));
    }
    @Test void completionIgnoresMissingUnitsButStillChecksMaterialCodesAndOrderOwnership() {
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(MesKingdeeProductionMaterialListDO.builder()
                .productionOrderNo("MO-9").childMaterialCode("M11").build()));
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(ErpKingdeeProductionPickListItemDO.builder()
                .productionOrderNo("MO-9").materialNumber("M11").unitName(" ").build()));
        assertTrue(catalog.inspectForCompletion(order, "MO-9", Set.of("M11")).isEmpty());
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(ErpKingdeeProductionPickListItemDO.builder()
                .productionOrderNo("MO-9").materialNumber(" ").build()));
        assertEquals(List.of("PICK_LIST_MATERIAL_MISSING"), catalog.inspectForCompletion(order, "MO-9", Set.of())
                .stream().map(MesOrderException::code).toList());
        when(picks.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(ErpKingdeeProductionPickListItemDO.builder()
                .productionOrderNo("OTHER").materialNumber("M11").build()));
        assertThrows(ServiceException.class, () -> catalog.inspectForCompletion(order, "MO-9", Set.of()));
    }
    @Test void materialListIdentityMismatchStillBlocksEvenWhenInputsAreEmpty() {
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of(process(1, "[]", "[]")));
        when(lists.selectListByProductionOrderNo("MO-9")).thenReturn(List.of(MesKingdeeProductionMaterialListDO.builder()
                .productionOrderNo("MO-9").workOrderId(10L).childMaterialCode("M11").childUnitName("件").build()));
        assertThrows(ServiceException.class, () -> catalog.inspectForCompletion(order, "MO-9", Set.of()));
    }
    @Test void missingProcessConfigurationDoesNotUseErpOrLatestRoute() {
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of());
        assertThrows(ServiceException.class,()->catalog.list(order));
        verifyNoInteractions(items,units);
    }
    @Test void changedOrWrongVersionSnapshotsAreRejected() {
        var p = process(1,"[11]","[]");
        p.setProductionConfigSnapshotJson(p.getProductionConfigSnapshotJson()+" ");
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of(p));
        assertThrows(ServiceException.class,()->catalog.list(order));
        p = process(1,"[11]","[]").setRouteVersionId(99L);
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of(p));
        assertThrows(ServiceException.class,()->catalog.list(order));
    }
    @Test void missingUnitOrMaterialIsAnExplicitError() {
        when(units.selectById(30L)).thenReturn(null);
        assertThrows(ServiceException.class,()->catalog.list(order));
        when(items.selectById(11L)).thenReturn(null);
        assertThrows(ServiceException.class,()->catalog.list(order));
    }
}
