package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProductionMaterialListDeleteServiceTest {
    private final MesProductionMaterialListDeleteService service = new MesProductionMaterialListDeleteService();
    private final MesKingdeeProductionMaterialListMapper mapper = mock(MesKingdeeProductionMaterialListMapper.class);
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(7L);
        ReflectionTestUtils.setField(service, "materialListMapper", mapper);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }
    private List<MesKingdeeProductionMaterialListDO> rows() {
        return List.of(MesKingdeeProductionMaterialListDO.builder().id(1L).sourceBillNo("BILL")
                .productionOrderNo("ORDER-A").build(),
                MesKingdeeProductionMaterialListDO.builder().id(2L).sourceBillNo("BILL")
                .productionOrderNo("ORDER-B").build());
    }
    @Test void deletesWholeMultiOrderBillInTenantAfterLockAndDependencyCheck() {
        when(mapper.selectBillForEdit(7L, "BILL", true)).thenReturn(rows());
        when(mapper.softDeleteBill(7L, "BILL")).thenReturn(2);
        when(mapper.selectBillForEdit(7L, "BILL", false)).thenReturn(List.of());
        service.delete("BILL");
        var order = inOrder(mapper);
        order.verify(mapper).selectBillForEdit(7L, "BILL", true);
        order.verify(mapper).hasDeleteDependencies(7L, "BILL");
        order.verify(mapper).softDeleteBill(7L, "BILL");
        order.verify(mapper).selectBillForEdit(7L, "BILL", false);
        order.verifyNoMoreInteractions();
    }
    @Test void missingOrOtherTenantBillCannotDelete() {
        when(mapper.selectBillForEdit(7L, "BILL", true)).thenReturn(List.of());
        assertThrows(ServiceException.class, () -> service.delete("BILL"));
        verify(mapper, never()).softDeleteBill(any(), any());
        verify(mapper, never()).hasDeleteDependencies(any(), any());
    }
    @Test void rejectsForeignBillRows() {
        when(mapper.selectBillForEdit(7L, "BILL", true)).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().id(1L).sourceBillNo("OTHER").build()));
        assertThrows(IllegalStateException.class, () -> service.delete("BILL"));
        verify(mapper, never()).softDeleteBill(any(), any());
    }
    @Test void referencedBillCannotDelete() {
        when(mapper.selectBillForEdit(7L, "BILL", true)).thenReturn(rows());
        when(mapper.hasDeleteDependencies(7L, "BILL")).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.delete("BILL"));
        verify(mapper, never()).softDeleteBill(any(), any());
    }
    @Test void partialDeletionFailsInsideRollbackTransaction() throws Exception {
        when(mapper.selectBillForEdit(7L, "BILL", true)).thenReturn(rows());
        when(mapper.softDeleteBill(7L, "BILL")).thenReturn(1);
        assertThrows(ServiceException.class, () -> service.delete("BILL"));
        assertArrayEquals(new Class<?>[]{Exception.class}, service.getClass().getMethod("delete", String.class)
                .getAnnotation(Transactional.class).rollbackFor());
    }
    @Test void remainingRowsCannotReportSuccess() {
        when(mapper.selectBillForEdit(7L, "BILL", true)).thenReturn(rows());
        when(mapper.softDeleteBill(7L, "BILL")).thenReturn(2);
        when(mapper.selectBillForEdit(7L, "BILL", false)).thenReturn(rows());
        assertThrows(ServiceException.class, () -> service.delete("BILL"));
    }
    @Test void dependencyFailurePropagatesWithoutDeleting() {
        when(mapper.selectBillForEdit(7L, "BILL", true)).thenReturn(rows());
        var failure = new IllegalStateException("查询失败");
        when(mapper.hasDeleteDependencies(7L, "BILL")).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.delete("BILL")));
        verify(mapper, never()).softDeleteBill(any(), any());
    }
}
