package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesProductionMaterialListCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.unitmeasure.MesMdUnitMeasureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.*;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProductionMaterialListCreateServiceTest {
    private final MesProductionMaterialListCreateService service = new MesProductionMaterialListCreateService();
    private final MesKingdeeProductionMaterialListMapper mapper = mock(MesKingdeeProductionMaterialListMapper.class);
    private final MesProWorkOrderMapper orders = mock(MesProWorkOrderMapper.class);
    private final MesProWorkOrderBomMapper boms = mock(MesProWorkOrderBomMapper.class);
    private final MesMdItemMapper items = mock(MesMdItemMapper.class);
    private final MesMdUnitMeasureMapper units = mock(MesMdUnitMeasureMapper.class);

    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(1L);
        ReflectionTestUtils.setField(service, "materialListMapper", mapper);
        ReflectionTestUtils.setField(service, "workOrderMapper", orders);
        ReflectionTestUtils.setField(service, "bomMapper", boms);
        ReflectionTestUtils.setField(service, "itemMapper", items);
        ReflectionTestUtils.setField(service, "unitMapper", units);
        var order = MesProWorkOrderDO.builder().id(10L).code("WO-1").productId(20L).build();
        order.setTenantId(1L);
        when(orders.selectByTenantIdAndCodeForUpdate(1L, "WO-1")).thenReturn(order);
        when(items.selectById(20L)).thenReturn(MesMdItemDO.builder().id(20L).code("PRODUCT-1").build());
        when(items.selectByCode("M-1")).thenReturn(MesMdItemDO.builder().id(30L).code("M-1")
                .name("真实物料").specification("规格A").unitMeasureId(40L).build());
        when(units.selectById(40L)).thenReturn(MesMdUnitMeasureDO.builder().id(40L).name("个").build());
        when(boms.selectListByWorkOrderId(10L)).thenReturn(List.of(
                MesProWorkOrderBomDO.builder().id(50L).itemId(30L).build()));
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    private MesProductionMaterialListCreateReqVO request() {
        var req = new MesProductionMaterialListCreateReqVO();
        req.setProductionOrderNo("WO-1"); req.setProductionOrderLineNo(1);
        var detail = new MesProductionMaterialListCreateReqVO.Detail();
        detail.setChildMaterialCode("M-1"); detail.setNumerator(BigDecimal.ONE);
        detail.setDenominator(BigDecimal.ONE); detail.setRequiredQuantity(new BigDecimal("1.25"));
        detail.setDemandTime(LocalDateTime.of(2026, 12, 29, 10, 0));
        req.setDetails(List.of(detail)); return req;
    }

    @Test void insertsLocalSnapshotWithoutInventingErpSourceOrSyncTime() {
        when(mapper.insert(any(MesKingdeeProductionMaterialListDO.class))).thenReturn(1);
        String bill = service.create(request());
        var capture = ArgumentCaptor.forClass(MesKingdeeProductionMaterialListDO.class);
        verify(mapper).insert(capture.capture());
        var row = capture.getValue();
        assertTrue(bill.startsWith("LOCAL-PML-")); assertEquals(bill, row.getSourceBillNo());
        assertEquals("LOCAL_MANUAL", row.getSourceFormId()); assertEquals("真实物料", row.getChildMaterialName());
        assertEquals("个", row.getChildUnitName()); assertEquals(10L, row.getWorkOrderId());
        assertEquals(50L, row.getWorkOrderBomId()); assertEquals(new BigDecimal("1.25"), row.getRequiredQuantity());
        assertNull(row.getSourceEntryId()); assertNull(row.getSourceModifyTime());
        assertNull(row.getSourceCreateTime()); assertNull(row.getLastSyncTime());
        verifyNoMoreInteractions(mapper);
    }
    @Test void missingOrderCannotWriteAnything() {
        when(orders.selectByTenantIdAndCodeForUpdate(1L, "WO-1")).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.create(request())); verifyNoInteractions(mapper);
    }
    @Test void checksAllDetailsBeforeInserting() {
        var req = request(); var missing = new MesProductionMaterialListCreateReqVO.Detail();
        missing.setChildMaterialCode("MISSING"); req.setDetails(List.of(req.getDetails().get(0), missing));
        assertThrows(ServiceException.class, () -> service.create(req)); verifyNoInteractions(mapper);
    }
    @Test void duplicateMaterialCannotWriteAnything() {
        var req = request(); req.setDetails(List.of(req.getDetails().get(0), req.getDetails().get(0)));
        assertThrows(ServiceException.class, () -> service.create(req)); verifyNoInteractions(mapper);
    }
    @Test void missingUnitCannotWriteAnything() {
        when(units.selectById(40L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.create(request())); verifyNoInteractions(mapper);
    }
    @Test void validatesRequiredDetailsPositiveQuantitiesAndPrecision() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator(); var req = request();
            assertTrue(validator.validate(req).isEmpty());
            req.getDetails().get(0).setDenominator(BigDecimal.ZERO);
            assertFalse(validator.validate(req).isEmpty());
            req.getDetails().get(0).setDenominator(new BigDecimal("0.0000001"));
            assertFalse(validator.validate(req).isEmpty());
            req.setDetails(List.of()); assertFalse(validator.validate(req).isEmpty());
        }
    }
    @Test void allInsertsShareRollbackTransactionAndErrorsPropagate() throws Exception {
        var transaction = service.getClass().getMethod("create", MesProductionMaterialListCreateReqVO.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[] {Exception.class}, transaction.rollbackFor());
        assertThrows(IllegalStateException.class, () -> service.create(request()));
        var failure = new IllegalStateException("数据库写入失败");
        doThrow(failure).when(mapper).insert(any(MesKingdeeProductionMaterialListDO.class));
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.create(request())));
    }
}
