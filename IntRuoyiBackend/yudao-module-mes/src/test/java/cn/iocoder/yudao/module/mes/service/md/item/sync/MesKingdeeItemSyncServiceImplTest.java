package cn.iocoder.yudao.module.mes.service.md.item.sync;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.service.product.ErpProductUnitService;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemTypeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.unitmeasure.MesMdUnitMeasureDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemTypeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import org.mybatis.spring.SqlSessionTemplate;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesKingdeeItemSyncServiceImplTest {

    @Mock
    private ErpProductMapper productMapper;
    @Mock
    private ErpProductUnitService productUnitService;
    @Mock
    private MesMdItemMapper itemMapper;
    @Mock
    private MesMdItemTypeMapper itemTypeMapper;
    @Mock
    private MesMdUnitMeasureMapper unitMeasureMapper;
    @Mock
    private SqlSessionTemplate sqlSessionTemplate;

    private MesKingdeeItemSyncServiceImpl syncService;

    @Mock
    private ErpKingdeeSyncItemExecutor itemExecutor;

    @BeforeEach
    void setUp() {
        syncService = new MesKingdeeItemSyncServiceImpl(productMapper, productUnitService, itemMapper,
                itemTypeMapper, unitMeasureMapper, sqlSessionTemplate);
        ReflectionTestUtils.setField(syncService, "itemExecutor", itemExecutor);
        org.mockito.Mockito.lenient().when(itemExecutor.execute(any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    try {
                        return new ErpKingdeeSyncItemExecutor.ItemResult<>(true,
                                ((Supplier<?>) invocation.getArgument(3)).get());
                    } catch (IllegalArgumentException error) {
                        return new ErpKingdeeSyncItemExecutor.ItemResult<>(false, null);
                    }
                });
    }

    @Test
    void syncItems_upstreamFailureStillWritesNormalItemsButNeverDisablesMissing() {
        var product = new ErpProductDO().setId(1L).setBarCode("NORMAL").setName("Normal")
                .setUnitId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(productMapper.selectList()).thenReturn(List.of(product));
        when(productUnitService.getProductUnitMap(any(Collection.class)))
                .thenReturn(Map.of(10L, new ErpProductUnitDO().setId(10L).setName("PCS")));
        when(itemMapper.selectListAll()).thenReturn(List.of(new MesMdItemDO().setId(99L)
                .setCode("MISSING").setItemTypeId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus())));
        when(itemTypeMapper.selectByParentIdAndCode(MesMdItemTypeDO.PARENT_ID_ROOT,
                MesKingdeeItemSyncServiceImpl.DEFAULT_ITEM_TYPE_CODE))
                .thenReturn(new MesMdItemTypeDO().setId(20L));
        when(unitMeasureMapper.selectByCode("PCS")).thenReturn(new MesMdUnitMeasureDO().setId(30L));
        when(itemExecutor.hasFailures()).thenReturn(true);

        var result = syncService.syncItems();

        assertEquals(1, result.getCreatedCount());
        assertEquals(0, result.getDisabledCount());
        verify(itemMapper).insert(any(MesMdItemDO.class));
        verify(itemMapper, never()).updateById(any(MesMdItemDO.class));
    }

    @Test
    void syncItemsByProductCodes_onlyProcessesChangedProductCodesWithoutFullDisableSweep() {
        ErpProductDO newProduct = new ErpProductDO()
                .setId(1L)
                .setBarCode("MAT-NEW")
                .setName("Material New")
                .setStandard("Spec A")
                .setUnitId(10L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        ErpProductDO updateProduct = new ErpProductDO()
                .setId(2L)
                .setBarCode("MAT-UPD")
                .setName("Material Updated")
                .setStandard("Spec B")
                .setUnitId(11L)
                .setStatus(CommonStatusEnum.DISABLE.getStatus());
        when(productMapper.selectListByBarCodes(any(Collection.class))).thenReturn(List.of(newProduct, updateProduct));
        when(productUnitService.getProductUnitMap(any(Collection.class))).thenReturn(Map.of(
                10L, new ErpProductUnitDO().setId(10L).setName("BOX"),
                11L, new ErpProductUnitDO().setId(11L).setName("PCS")));
        when(itemMapper.selectListByCodes(any(Collection.class))).thenReturn(List.of(
                new MesMdItemDO().setId(200L).setCode("MAT-UPD").setName("Old").setSpecification("Old")
                        .setUnitMeasureId(31L).setItemTypeId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus())));
        when(itemTypeMapper.selectByParentIdAndCode(MesMdItemTypeDO.PARENT_ID_ROOT,
                MesKingdeeItemSyncServiceImpl.DEFAULT_ITEM_TYPE_CODE))
                .thenReturn(new MesMdItemTypeDO().setId(20L));
        when(unitMeasureMapper.selectByCode("BOX")).thenReturn(null);
        when(unitMeasureMapper.selectByName("BOX")).thenReturn(null);
        when(unitMeasureMapper.selectByCode("PCS")).thenReturn(new MesMdUnitMeasureDO().setId(31L));
        doAnswer(invocation -> {
            MesMdUnitMeasureDO unit = invocation.getArgument(0);
            unit.setId(30L);
            return 1;
        }).when(unitMeasureMapper).insert(any(MesMdUnitMeasureDO.class));

        when(itemMapper.updateErpMaterialSnapshot(any(MesMdItemDO.class))).thenReturn(1);
        MesKingdeeItemSyncResult result =
                syncService.syncItemsByProductCodes(List.of("MAT-NEW", "MAT-UPD"));

        assertEquals(1, result.getCreatedCount());
        assertEquals(1, result.getUpdatedCount());
        assertEquals(0, result.getDisabledCount());
        assertEquals(0, result.getSkippedCount());
        ArgumentCaptor<Collection<String>> productCodesCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(productMapper).selectListByBarCodes(productCodesCaptor.capture());
        verify(sqlSessionTemplate).clearCache();
        assertEquals(List.of("MAT-NEW", "MAT-UPD"), List.copyOf(productCodesCaptor.getValue()));
        ArgumentCaptor<Collection<String>> itemCodesCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(itemMapper).selectListByCodes(itemCodesCaptor.capture());
        assertEquals(List.of("MAT-NEW", "MAT-UPD"), List.copyOf(itemCodesCaptor.getValue()));
        verify(itemMapper, never()).selectListAll();

        ArgumentCaptor<MesMdItemDO> createCaptor = ArgumentCaptor.forClass(MesMdItemDO.class);
        verify(itemMapper).insert(createCaptor.capture());
        assertEquals("MAT-NEW", createCaptor.getValue().getCode());
        assertEquals(30L, createCaptor.getValue().getUnitMeasureId());

        ArgumentCaptor<MesMdItemDO> updateCaptor = ArgumentCaptor.forClass(MesMdItemDO.class);
        verify(itemMapper).updateErpMaterialSnapshot(updateCaptor.capture());
        assertEquals("Spec B", updateCaptor.getValue().getSpecification());

    }

    @Test
    void syncCurrentErpProducts_keepsDistinctRawCodesAndDoesNotDisableOtherItems() {
        var raw = new ErpProductDO().setId(1L).setBarCode(" PR6004005")
                .setName("Raw source material").setUnitId(10L).setStatus(1);
        var canonical = new ErpProductDO().setId(2L).setBarCode("PR6004005")
                .setName("Different source material").setUnitId(10L).setStatus(0);
        when(productMapper.selectList()).thenReturn(List.of(raw, canonical));
        when(productUnitService.getProductUnitMap(any(Collection.class)))
                .thenReturn(Map.of(10L, new ErpProductUnitDO().setId(10L).setName("Pcs")));
        when(itemMapper.selectListByCodes(any(Collection.class))).thenReturn(List.of());
        when(itemTypeMapper.selectByParentIdAndCode(MesMdItemTypeDO.PARENT_ID_ROOT,
                MesKingdeeItemSyncServiceImpl.DEFAULT_ITEM_TYPE_CODE))
                .thenReturn(new MesMdItemTypeDO().setId(20L));
        when(unitMeasureMapper.selectByCode("Pcs"))
                .thenReturn(new MesMdUnitMeasureDO().setId(30L));

        var result = syncService.syncCurrentErpProducts();

        assertEquals(2, result.getCreatedCount());
        assertEquals(0, result.getDisabledCount());
        var captured = ArgumentCaptor.forClass(MesMdItemDO.class);
        org.mockito.Mockito.verify(itemMapper, org.mockito.Mockito.times(2)).insert(captured.capture());
        assertEquals(List.of(" PR6004005", "PR6004005"),
                captured.getAllValues().stream().map(MesMdItemDO::getCode).toList());
        assertEquals(List.of(1, 0),
                captured.getAllValues().stream().map(MesMdItemDO::getStatus).toList());
        verify(itemMapper, never()).selectListAll();
    }

    @Test
    void syncItemsByProductCodes_preservesLeadingWhitespaceInSourceIdentity() {
        when(productMapper.selectListByBarCodes(any(Collection.class))).thenReturn(List.of());
        when(productUnitService.getProductUnitMap(any(Collection.class))).thenReturn(Map.of());
        when(itemMapper.selectListByCodes(any(Collection.class))).thenReturn(List.of());

        syncService.syncItemsByProductCodes(List.of(" PR6004005", "PR6004005"));

        ArgumentCaptor<Collection<String>> codes = ArgumentCaptor.forClass(Collection.class);
        verify(productMapper).selectListByBarCodes(codes.capture());
        assertEquals(List.of(" PR6004005", "PR6004005"), List.copyOf(codes.getValue()));
    }

}
