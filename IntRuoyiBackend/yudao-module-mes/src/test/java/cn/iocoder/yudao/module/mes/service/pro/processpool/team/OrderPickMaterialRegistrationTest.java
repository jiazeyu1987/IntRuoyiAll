package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderPickMaterialRegistrationTest {
    final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    final MesProWorkOrderMapper works = mock(MesProWorkOrderMapper.class);
    final OrderMaterialRegistrationMapper revisions = mock(OrderMaterialRegistrationMapper.class);
    final OrderPickMaterialCatalog catalog = mock(OrderPickMaterialCatalog.class);
    final MesPackagingLeaderAccess access = mock(MesPackagingLeaderAccess.class);
    final OrderMaterialRegistrationService service = new OrderMaterialRegistrationService(orders, works, revisions, catalog, access);
    final MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder().id(7L).workOrderId(9L)
            .leaderUserId(10L).activeStatus("ACTIVE").businessStatus("ACTIVE").build();
    final AtomicReference<String> saved = new AtomicReference<>();
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L); order.setTenantId(1L);
        when(orders.selectByIdForUpdate(7L)).thenReturn(order);
        when(orders.selectById(7L)).thenReturn(order);
        when(works.selectById(9L)).thenReturn(MesProWorkOrderDO.builder().id(9L).code("MO9").build());
        when(catalog.frozenInputs(order)).thenReturn(List.of(
                new OrderPickMaterialCatalog.Material(11L,"RAW","原料",null,"件",List.of()),
                new OrderPickMaterialCatalog.Material(12L,"WIP","半成品",null,"件",List.of())));
        when(revisions.latest(1L,7L)).thenAnswer(i -> saved.get());
        when(revisions.history(1L,7L)).thenAnswer(i -> saved.get() == null ? List.of() : List.of(saved.get()));
        when(revisions.append(eq(1L),eq(7L),anyInt(),anyString())).thenAnswer(i -> { saved.set(i.getArgument(3)); return 1; });
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }
    OrderMaterialRegistrationService.Command command(int revision) {
        return new OrderMaterialRegistrationService.Command(revision,"登记",List.of(
                new OrderMaterialRegistrationService.Entry(11L,"ISSUE",BigDecimal.TEN),
                new OrderMaterialRegistrationService.Entry(12L,"TRANSFER",null)));
    }
    @Test void savesSnapshotAndProjectsSameSourceIntoBatchDossier() {
        var view = service.save(10L,7L,command(0));
        assertEquals(1, view.selection().revision()); assertEquals(10L,view.selection().actorId());
        var rows = service.selectedRows(7L,9L,"MO9");
        assertEquals(2,rows.size()); assertEquals("MES_MANUAL",rows.get(0).getSourceFormId());
        assertEquals(BigDecimal.TEN,rows.get(0).getRequiredQuantity());
        assertNull(rows.get(1).getRequiredQuantity()); assertEquals("工序间流转",rows.get(1).getIssueMethod());
        var erp = mock(cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee.MesKingdeeProductionMaterialListQueryService.class);
        var detail = new MesTeamLeaderActiveOrderDetail();
        detail.setActiveOrderId(7L); detail.setWorkOrderId(9L); detail.setWorkOrderCode("MO9");
        var reader = new MesTeamLeaderActiveOrderProductionMaterialService(mock(MesTeamLeaderActiveOrderDetailService.class), erp, service);
        assertEquals(rows, reader.getListForValidatedDetail(detail));
        verifyNoInteractions(erp);
        assertThrows(ServiceException.class, () -> service.save(10L,7L,command(0)));
        var second = service.save(10L,7L,command(1));
        assertEquals(2,second.selection().revision()); assertEquals(view.selection().billNo(),second.selection().billNo());
    }
    @Test void rejectsCrossOwnerCrossTenantAndReferencedOrders() {
        assertThrows(ServiceException.class, () -> service.save(99L,7L,command(0)));
        TenantContextHolder.setTenantId(2L);
        assertThrows(ServiceException.class, () -> service.save(10L,7L,command(0)));
        TenantContextHolder.setTenantId(1L); when(orders.pickSourceReferenced(1L,7L)).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.save(10L,7L,command(0)));
        verify(revisions,never()).append(any(),any(),anyInt(),anyString());
    }
    @Test void rejectsDuplicateUnknownAndInvalidQuantities() {
        for (var entries : List.of(
                List.of(new OrderMaterialRegistrationService.Entry(11L,"ISSUE",BigDecimal.ZERO),new OrderMaterialRegistrationService.Entry(12L,"TRANSFER",null)),
                List.of(new OrderMaterialRegistrationService.Entry(11L,"ISSUE",BigDecimal.ONE),new OrderMaterialRegistrationService.Entry(11L,"TRANSFER",null)),
                List.of(new OrderMaterialRegistrationService.Entry(11L,"ISSUE",BigDecimal.ONE),new OrderMaterialRegistrationService.Entry(99L,"TRANSFER",null)),
                List.of(new OrderMaterialRegistrationService.Entry(11L,"ISSUE",BigDecimal.ONE),new OrderMaterialRegistrationService.Entry(12L,"TRANSFER",BigDecimal.ONE)))) {
            assertThrows(ServiceException.class, () -> service.save(10L,7L,new OrderMaterialRegistrationService.Command(0,"登记",entries)));
        }
        verify(revisions,never()).append(any(),any(),anyInt(),anyString());
    }
}
