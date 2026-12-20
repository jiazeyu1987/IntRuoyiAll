package cn.iocoder.yudao.module.mes.service.pro.batchrecordcelllink;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesWorkOrderRoutePin;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductBomMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProductionPickListSourceServiceImplTest {

    @Mock private MesRouteDccProjectBindingMapper routeDccProjectBindingMapper;
    @Mock private MesProRouteProductMapper routeProductMapper;
    @Mock private MesProRouteProductBomMapper routeProductBomMapper;
    @Mock private MesProRouteProcessMapper routeProcessMapper;
    @Mock private MesMdItemMapper itemMapper;
    @Mock private MesKingdeeProductionMaterialListMapper productionMaterialListMapper;
    @Mock private ErpKingdeeProductionPickListMapper pickListMapper;
    @Mock private ErpKingdeeProductionPickListItemMapper pickListItemMapper;
    @Mock private MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    @Mock private MesProcessPoolActiveOrderPickListBindingItemMapper pickListBindingItemMapper;

    private MesProductionPickListSourceService service;

    @BeforeEach
    void setUp() {
        service = new MesProductionPickListSourceServiceImpl(routeDccProjectBindingMapper, routeProductMapper,
                routeProductBomMapper, routeProcessMapper, itemMapper, productionMaterialListMapper,
                pickListMapper, pickListItemMapper, pickListBindingMapper, pickListBindingItemMapper);
    }

    @Test
    void emptyBindingSetIsNeverAResolvedMaterialValue() {
        var command = new MesProductionPickListSourceService.ResolveAllCommand(7001L, 5001L, 3101L, 8001L,
                List.of(), "MO-9001", "material.3201.lotNumber");
        assertThrows(ServiceException.class, () -> service.resolveValueFromAll(command));
        MesProductionPickListSourceServiceImpl.validateSourceFieldCode(command.sourceFieldCode());
        assertThrows(ServiceException.class, () ->
                MesProductionPickListSourceServiceImpl.validateSourceFieldCode("materialCode.!.lotNumber"));
    }

    @Test
    void listSourceFields_exposesCurrentRouteProcessBomMaterials() {
        when(routeDccProjectBindingMapper.selectCurrentByRouteId(7001L))
                .thenReturn(MesRouteDccProjectBindingDO.builder().routeId(7001L).dccProjectCodeId(8001L).build());
        when(routeProductMapper.selectListByRouteId(7001L))
                .thenReturn(List.of(MesProRouteProductDO.builder().routeId(7001L).itemId(3101L).build()));
        when(routeProcessMapper.selectListByRouteId(7001L))
                .thenReturn(List.of(MesProRouteProcessDO.builder().id(5001L).routeId(7001L).processId(6001L).build()));
        when(routeProductBomMapper.selectListByRouteIdAndProductId(7001L, 3101L))
                .thenReturn(List.of(MesProRouteProductBomDO.builder()
                        .routeId(7001L).processId(6001L).productId(3101L).itemId(3201L).build()));
        when(itemMapper.selectListByIds(List.of(3201L)))
                .thenReturn(List.of(MesMdItemDO.builder().id(3201L).code("MAT-001").name("手柄").build()));

        List<MesProductionPickListSourceService.SourceField> fields = service.listSourceFields(7001L);

        assertEquals(8, fields.size());
        assertEquals(1, fields.stream().filter(field -> "material.3201.lotNumber".equals(field.fieldCode())
                && "手柄（MAT-001）- 物料批次号".equals(field.fieldName())
                && Long.valueOf(5001L).equals(field.routeProcessId())).count());
    }

    @Test
    void listSourceFields_usesFormalErpMaterialCatalogWhenRouteHasNoProcessBom() {
        when(routeDccProjectBindingMapper.selectCurrentByRouteId(922119L))
                .thenReturn(MesRouteDccProjectBindingDO.builder().routeId(922119L).dccProjectCodeId(147L).build());
        when(routeProductMapper.selectListByRouteId(922119L))
                .thenReturn(List.of(
                        MesProRouteProductDO.builder().routeId(922119L).itemId(902149L).build(),
                        MesProRouteProductDO.builder().routeId(922119L).itemId(901965L).build()));
        when(routeProcessMapper.selectListByRouteId(922119L))
                .thenReturn(List.of(MesProRouteProcessDO.builder()
                        .id(9908090160L).routeId(922119L).processId(922985L).build()));
        when(routeProductBomMapper.selectListByRouteIdAndProductId(922119L, 902149L)).thenReturn(List.of());
        when(routeProductBomMapper.selectListByRouteIdAndProductId(922119L, 901965L)).thenReturn(List.of());
        when(itemMapper.selectListByIds(List.of(902149L, 901965L))).thenReturn(List.of(
                MesMdItemDO.builder().id(902149L).code("AW.107.02.01.2010")
                        .name("按压式球囊扩张压力泵").build(),
                MesMdItemDO.builder().id(901965L).code("AW.107.02.01.2036")
                        .name("球囊扩张压力泵").build()));
        when(productionMaterialListMapper.selectListByProductCode("AW.107.02.01.2010")).thenReturn(List.of());
        when(productionMaterialListMapper.selectListByProductCode("AW.107.02.01.2036"))
                .thenReturn(List.of(erpMaterial("AW.107.02.01.2036", "MAT-001", "手柄")));

        List<MesProductionPickListSourceService.SourceField> fields = service.listSourceFields(922119L);

        assertEquals(8, fields.size());
        assertEquals(1, fields.stream()
                .filter(field -> "materialCode.TUFULTAwMQ.lotNumber".equals(field.fieldCode())
                        && "手柄（MAT-001）- 物料批次号".equals(field.fieldName())
                        && Long.valueOf(9908090160L).equals(field.routeProcessId()))
                .count());
    }

    @Test
    void listSourceFields_rejectsWhenNeitherProcessBomNorErpMaterialCatalogExists() {
        when(routeDccProjectBindingMapper.selectCurrentByRouteId(922119L))
                .thenReturn(MesRouteDccProjectBindingDO.builder().routeId(922119L).dccProjectCodeId(147L).build());
        when(routeProductMapper.selectListByRouteId(922119L))
                .thenReturn(List.of(MesProRouteProductDO.builder().routeId(922119L).itemId(902149L).build()));
        when(routeProcessMapper.selectListByRouteId(922119L))
                .thenReturn(List.of(MesProRouteProcessDO.builder()
                        .id(9908090160L).routeId(922119L).processId(922985L).build()));
        when(routeProductBomMapper.selectListByRouteIdAndProductId(922119L, 902149L)).thenReturn(List.of());
        when(itemMapper.selectListByIds(List.of(902149L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(902149L).code("AW.107.02.01.2010").name("按压式球囊扩张压力泵").build()));
        when(productionMaterialListMapper.selectListByProductCode("AW.107.02.01.2010")).thenReturn(List.of());

        assertThrows(ServiceException.class, () -> service.listSourceFields(922119L));
    }

    @Test
    void resolveValue_usesFirstFormalEntryOfUniqueApprovedPickList() {
        mockReleaseIdentity();
        when(pickListBindingMapper.selectById(8801L)).thenReturn(binding());
        when(pickListBindingMapper.selectListByActiveOrderId(7701L)).thenReturn(List.of(binding()));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(
                bindingItem(9102L, "20", "LOT-SECOND"), bindingItem(9101L, "10", "LOT-FIRST")));

        MesProductionPickListSourceService.ResolvedValue result = service.resolveValue(
                new MesProductionPickListSourceService.ResolveCommand(7001L, 5001L, 3101L, 8001L, 8801L,
                        "MO-9001", "material.3201.lotNumber"));

        assertEquals("LOT-FIRST", result.value());
        assertEquals(9001L, result.pickListId());
        assertEquals(9101L, result.pickListItemId());
    }

    @Test
    void resolveValue_rejectsDuplicateSnapshotEntryBeforeChoosingMaterial() {
        mockReleaseIdentity();
        when(pickListBindingMapper.selectById(8801L)).thenReturn(binding());
        when(pickListBindingMapper.selectListByActiveOrderId(7701L)).thenReturn(List.of(binding()));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(
                bindingItem(9101L, "10", "LOT-A"), bindingItem(9201L, "10", "LOT-B")));

        assertThrows(ServiceException.class, () -> service.resolveValue(
                new MesProductionPickListSourceService.ResolveCommand(7001L, 5001L, 3101L, 8001L, 8801L,
                        "MO-9001", "material.3201.lotNumber")));
    }

    @Test
    void pinnedPickListRequiresItsOwnFrozenProcessAndCannotUseNewProductRoute() {
        when(routeDccProjectBindingMapper.selectCurrentByRouteId(7001L))
                .thenReturn(MesRouteDccProjectBindingDO.builder().routeId(7001L).dccProjectCodeId(8001L).build());
        var pin = new MesWorkOrderRoutePin();
        pin.setWorkOrderId(3301L);
        pin.setItemId(3101L);
        pin.setRouteId(7001L);
        pin.setRouteVersionId(70L);
        var bound = binding();
        bound.setWorkOrderId(3301L);
        when(pickListBindingMapper.selectById(8801L)).thenReturn(bound);
        when(routeProductMapper.selectOrderPin(3301L)).thenReturn(pin);
        when(routeProductMapper.countPinnedOrderProcess(pin, 7701L, 5001L)).thenReturn(0, 1);
        var command = new MesProductionPickListSourceService.ResolveCommand(7001L, 5001L, 3101L, 8001L,
                8801L, "MO-9001", "materialCode.TUFULTAwMQ.lotNumber");
        assertThrows(ServiceException.class, () -> service.resolveValue(command));
        when(routeProcessMapper.selectByIdIgnoreDeleted(5001L))
                .thenReturn(MesProRouteProcessDO.builder().id(5001L).routeId(7001L).processId(6001L).build());
        when(itemMapper.selectById(3101L)).thenReturn(MesMdItemDO.builder().id(3101L).code("AW.107.02.01.2010").build());
        when(pickListBindingMapper.selectListByActiveOrderId(7701L)).thenReturn(List.of(bound));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(bindingItem(9101L, "10", "LOT-FIRST")));
        assertEquals("LOT-FIRST", service.resolveValue(command).value());
    }

    @Test
    void resolveValue_acceptsMaterialCodeFromFormalErpProductCatalog() {
        when(routeDccProjectBindingMapper.selectCurrentByRouteId(7001L))
                .thenReturn(MesRouteDccProjectBindingDO.builder().routeId(7001L).dccProjectCodeId(8001L).build());
        when(routeProductMapper.selectByRouteIdAndItemId(7001L, 3101L))
                .thenReturn(MesProRouteProductDO.builder().routeId(7001L).itemId(3101L).build());
        when(routeProcessMapper.selectById(5001L))
                .thenReturn(MesProRouteProcessDO.builder().id(5001L).routeId(7001L).processId(6001L).build());
        when(routeProductBomMapper.selectListByRouteIdAndProductId(7001L, 3101L)).thenReturn(List.of());
        when(itemMapper.selectById(3101L))
                .thenReturn(MesMdItemDO.builder().id(3101L).code("AW.107.02.01.2010").name("压力泵").build());
        when(pickListBindingMapper.selectById(8801L)).thenReturn(binding());
        when(pickListBindingMapper.selectListByActiveOrderId(7701L)).thenReturn(List.of(binding()));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(
                bindingItem(9102L, "20", "LOT-SECOND"), bindingItem(9101L, "10", "LOT-FIRST")));

        MesProductionPickListSourceService.ResolvedValue result = service.resolveValue(
                new MesProductionPickListSourceService.ResolveCommand(7001L, 5001L, 3101L, 8001L, 8801L,
                        "MO-9001", "materialCode.TUFULTAwMQ.lotNumber"));

        assertEquals("LOT-FIRST", result.value());
    }

    @Test
    void resolveValue_usesSiblingBindingWhenRequestedBindingDoesNotContainMaterialCode() {
        when(routeDccProjectBindingMapper.selectCurrentByRouteId(7001L))
                .thenReturn(MesRouteDccProjectBindingDO.builder().routeId(7001L).dccProjectCodeId(8001L).build());
        when(routeProductMapper.selectByRouteIdAndItemId(7001L, 3101L))
                .thenReturn(MesProRouteProductDO.builder().routeId(7001L).itemId(3101L).build());
        when(routeProcessMapper.selectById(5001L))
                .thenReturn(MesProRouteProcessDO.builder().id(5001L).routeId(7001L).processId(6001L).build());
        when(routeProductBomMapper.selectListByRouteIdAndProductId(7001L, 3101L)).thenReturn(List.of());
        when(itemMapper.selectById(3101L))
                .thenReturn(MesMdItemDO.builder().id(3101L).code("AW.107.02.01.2010").name("压力泵").build());
        MesProcessPoolActiveOrderPickListBindingDO requested = binding(8801L, 9001L, 7701L, "PICK-9001");
        MesProcessPoolActiveOrderPickListBindingDO sibling = binding(8802L, 9002L, 7701L, "PICK-9002");
        when(pickListBindingMapper.selectById(8801L)).thenReturn(requested);
        when(pickListBindingMapper.selectListByActiveOrderId(7701L)).thenReturn(List.of(requested, sibling));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(
                bindingItem(9101L, 8801L, "10", "OTHER-001", "LOT-OTHER")));
        when(pickListBindingItemMapper.selectListByBindingId(8802L)).thenReturn(List.of(
                bindingItem(9202L, 8802L, "20", "MAT-001", "LOT-SECOND"),
                bindingItem(9201L, 8802L, "10", "MAT-001", "LOT-FIRST")));

        MesProductionPickListSourceService.ResolvedValue result = service.resolveValue(
                new MesProductionPickListSourceService.ResolveCommand(7001L, 5001L, 3101L, 8001L, 8801L,
                        "MO-9001", "materialCode.TUFULTAwMQ.lotNumber"));

        assertEquals("LOT-FIRST", result.value());
        assertEquals(9002L, result.pickListId());
        assertEquals(9201L, result.pickListItemId());
    }

    @Test
    void manualBatchCellUsesAllLotsAndTotalWhileErpKeepsItsFirstEntryRule() {
        mockReleaseIdentity();
        var b = binding().setSourceDocumentStatus("MANUAL_CONFIRMED");
        when(pickListBindingMapper.selectById(8801L)).thenReturn(b);
        when(pickListBindingMapper.selectListByActiveOrderId(7701L)).thenReturn(List.of(b));
        when(pickListBindingItemMapper.selectListByBindingId(8801L)).thenReturn(List.of(
                bindingItem(9102L,"20","B").setActualQuantity(new java.math.BigDecimal("4")),
                bindingItem(9101L,"10","A").setActualQuantity(new java.math.BigDecimal("6"))));
        assertEquals("A、B", service.resolveValue(new MesProductionPickListSourceService.ResolveCommand(
                7001L,5001L,3101L,8001L,8801L,"MO-9001","material.3201.lotNumber")).value());
        assertEquals(java.math.BigDecimal.TEN,service.resolveValue(new MesProductionPickListSourceService.ResolveCommand(
                7001L,5001L,3101L,8001L,8801L,"MO-9001","material.3201.actualQuantity")).value());
    }

    private void mockReleaseIdentity() {
        when(routeDccProjectBindingMapper.selectCurrentByRouteId(7001L))
                .thenReturn(MesRouteDccProjectBindingDO.builder().routeId(7001L).dccProjectCodeId(8001L).build());
        when(routeProductMapper.selectByRouteIdAndItemId(7001L, 3101L))
                .thenReturn(MesProRouteProductDO.builder().routeId(7001L).itemId(3101L).build());
        when(routeProcessMapper.selectById(5001L))
                .thenReturn(MesProRouteProcessDO.builder().id(5001L).routeId(7001L).processId(6001L).build());
        when(routeProductBomMapper.selectList(7001L, 6001L, 3101L))
                .thenReturn(List.of(MesProRouteProductBomDO.builder()
                        .routeId(7001L).processId(6001L).productId(3101L).itemId(3201L).build()));
        when(itemMapper.selectById(3201L))
                .thenReturn(MesMdItemDO.builder().id(3201L).code("MAT-001").name("手柄").build());
    }

    private MesProcessPoolActiveOrderPickListBindingDO binding() {
        return binding(8801L, 9001L, 7701L, "PICK-9001");
    }

    private MesProcessPoolActiveOrderPickListBindingDO binding(Long bindingId, Long pickListId, Long activeOrderId,
                                                               String sourceBillNo) {
        return MesProcessPoolActiveOrderPickListBindingDO.builder().id(bindingId).activeOrderId(activeOrderId)
                .pickListId(pickListId)
                .bindingStatus("BOUND")
                .sourceBillNo(sourceBillNo).sourceSnapshotHash("snapshot-hash-" + bindingId).build();
    }

    private MesProcessPoolActiveOrderPickListBindingItemDO bindingItem(Long id, String entryId, String lotNumber) {
        return bindingItem(id, 8801L, entryId, "MAT-001", lotNumber);
    }

    private MesProcessPoolActiveOrderPickListBindingItemDO bindingItem(Long id, Long bindingId, String entryId,
                                                                       String materialNumber, String lotNumber) {
        return MesProcessPoolActiveOrderPickListBindingItemDO.builder().id(id).bindingId(bindingId)
                .pickListItemId(id).sourceEntryId(entryId).sourceLineKey("9001:" + entryId)
                .materialNumber(materialNumber).materialName("手柄").unitName("个")
                .actualQuantity(new BigDecimal("5")).requestedQuantity(new BigDecimal("6"))
                .lotNumber(lotNumber).productionOrderNo("MO-9001").build();
    }

    private ErpKingdeeProductionPickListDO pickList(Long id, String status) {
        return ErpKingdeeProductionPickListDO.builder()
                .id(id).sourceFormId("PRD_PickMtrl").sourceFid(String.valueOf(id))
                .sourceBillNo("PICK-" + id).documentStatus(status)
                .billDate(LocalDateTime.of(2026, 8, 15, 8, 0)).build();
    }

    private MesKingdeeProductionMaterialListDO erpMaterial(String productCode, String materialCode,
                                                            String materialName) {
        return MesKingdeeProductionMaterialListDO.builder()
                .id(9301L).sourceBillNo("PPBOM-001").sourceEntryId("10")
                .productCode(productCode).productionOrderNo("MO-9001")
                .productionOrderLineNo(1).childMaterialCode(materialCode)
                .childMaterialName(materialName).childUnitName("个").build();
    }

    private ErpKingdeeProductionPickListItemDO pickItem(Long id, String entryId, String lotNumber) {
        return ErpKingdeeProductionPickListItemDO.builder()
                .id(id).productionPickListId(9001L).sourceFormId("PRD_PickMtrl")
                .sourceFid("9001").sourceEntryId(entryId).sourceLineKey("9001:" + entryId)
                .sourceBillNo("PICK-001").materialNumber("MAT-001").materialName("手柄")
                .unitName("个").actualQuantity(new BigDecimal("5")).requestedQuantity(new BigDecimal("6"))
                .lotNumber(lotNumber).productionOrderNo("MO-9001").build();
    }
}
