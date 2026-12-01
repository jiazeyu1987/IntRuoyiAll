package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.*;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderPickRegistrationServiceTest {
    final MesProcessPoolActiveOrderMapper orders=mock(MesProcessPoolActiveOrderMapper.class);
    final MesProWorkOrderMapper works=mock(MesProWorkOrderMapper.class);
    final MesKingdeeProductionMaterialListMapper catalog=mock(MesKingdeeProductionMaterialListMapper.class);
    final MesFormalProductionPickListSourceResolver erp=mock(MesFormalProductionPickListSourceResolver.class);
    final MesLocalTestRunSourceGuard guard=mock(MesLocalTestRunSourceGuard.class);
    final OrderPickRegistrationService service=new OrderPickRegistrationService(orders,works,catalog,erp,guard,mock(MesPackagingLeaderAccess.class));
    final MesProcessPoolActiveOrderDO order=MesProcessPoolActiveOrderDO.builder().id(7L).leaderUserId(2L)
            .workOrderId(9L).activeStatus("ACTIVE").businessStatus("ACTIVE").version(3).build();
    final OrderPickRegistrationService.Command command=new OrderPickRegistrationService.Command(0,"MANUAL","P-1",
            "现场分批领料",List.of(entry("A",6),entry("B",4)));
    static OrderPickRegistrationService.Entry entry(String lot,int qty){
        return new OrderPickRegistrationService.Entry(11L,lot,BigDecimal.valueOf(qty));
    }
    @BeforeEach void setup(){
        order.setTenantId(1L);
        when(orders.selectByIdForUpdate(7L)).thenReturn(order);
        when(works.selectById(9L)).thenReturn(MesProWorkOrderDO.builder().id(9L).code("MO-1").build());
        when(catalog.selectListByProductionOrderNo("MO-1")).thenReturn(List.of(MesKingdeeProductionMaterialListDO.builder()
                .id(11L).workOrderId(9L).childMaterialCode("M1").childMaterialName("料").childUnitName("件").build()));
        when(orders.appendPickRevision(eq(1L),eq(7L),anyInt(),anyString())).thenReturn(1);
        when(orders.selectPickSource(eq(7L),eq(3),anyString())).thenAnswer(call->{
            order.setPickSelectionJson(call.getArgument(2,String.class));return 1;
        });
    }
    @Test void manualSelectionUsesOnlyRegisteredRowsAcrossSerializationAndCompletion(){
        var saved=service.save(2L,7L,command).selection();
        assertEquals(2L,saved.actorId());assertEquals("P-1",saved.paperNo());
        verifyNoInteractions(erp);
        var headers=mock(ErpKingdeeProductionPickListMapper.class);
        var items=mock(ErpKingdeeProductionPickListItemMapper.class);
        var resolver=new MesFormalProductionPickListSourceResolver(works,headers,items,guard);
        var effective=resolver.resolveSelected(order);
        assertEquals(1,effective.sources().size());
        var frozen=effective.sources().get(0);
        assertEquals(OrderPickSelection.CONFIRMED,frozen.header().getDocumentStatus());
        assertEquals(List.of("A","B"),frozen.items().stream().map(x->x.getLotNumber()).toList());
        assertEquals(saved.source().hash(),frozen.hash());
        assertEquals(BigDecimal.TEN,frozen.items().stream().map(x->x.getActualQuantity()).reduce(BigDecimal.ZERO,BigDecimal::add));
        verifyNoInteractions(headers,items);
        var input=new MesFrontlineProcessMaterial(22L,"M1","料","","INPUT",null,List.of(),null,null,null,List.of(),List.of(),List.of(),null);
        var runtime=saved.withEvidence(input,frozen.hash());
        assertEquals(List.of("A","B"),runtime.batchCodes());
        assertEquals(BigDecimal.TEN,runtime.actualQuantity());
        assertEquals(saved.documentId(),runtime.sourcePickListIds().get(0));
    }
    @Test void refusesOverwriteAfterUseAndByOtherLeader(){
        when(orders.pickSourceReferenced(1L,7L)).thenReturn(true);
        assertThrows(ServiceException.class,()->service.save(2L,7L,command));
        assertThrows(ServiceException.class,()->service.save(3L,7L,command));
        verify(orders,never()).appendPickRevision(anyLong(),anyLong(),anyInt(),anyString());
    }
    @Test void staleDraftCannotReplaceNewerSelectionAndSwitchingRequiresValidErp(){
        service.save(2L,7L,command);
        assertThrows(ServiceException.class,()->service.save(2L,7L,command));
        var back=new OrderPickRegistrationService.Command(1,"ERP",null,"改用原单",List.of());
        when(erp.resolve(9L)).thenThrow(new ServiceException(400,"ERP单不可用"));
        assertThrows(ServiceException.class,()->service.save(2L,7L,back));
        assertEquals("MANUAL",OrderPickSelection.read(order.getPickSelectionJson()).mode());
        doReturn(mock(MesFormalProductionPickListSourceResolver.Resolution.class)).when(erp).resolve(9L);
        assertEquals("ERP",service.save(2L,7L,back).selection().mode());
    }
    @Test void damagedSelectionCannotSilentlyBecomeErp(){
        assertThrows(ServiceException.class,()->OrderPickSelection.read("{\"mode\":\"INVALID\"}"));
        assertNull(OrderPickSelection.read(null));
    }

    @Test void duplicateLotDoesNotDoubleCount(){
        var duplicate=new OrderPickRegistrationService.Command(0,"MANUAL",null,"盘点",List.of(entry("A",6),entry(" A ",4)));
        assertThrows(ServiceException.class,()->service.save(2L,7L,duplicate));
        verify(orders,never()).appendPickRevision(anyLong(),anyLong(),anyInt(),anyString());
    }
}
