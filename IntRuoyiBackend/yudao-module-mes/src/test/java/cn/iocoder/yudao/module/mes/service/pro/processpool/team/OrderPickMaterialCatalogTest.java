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
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderPickMaterialCatalogTest {
    final MesProcessPoolActiveOrderProcessSnapshotMapper processes = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
    final MesMdItemMapper items = mock(MesMdItemMapper.class);
    final MesMdUnitMeasureMapper units = mock(MesMdUnitMeasureMapper.class);
    final OrderPickMaterialCatalog catalog = new OrderPickMaterialCatalog(processes,items,units);
    final MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder().id(7L).workOrderId(9L).routeId(10L).routeVersionId(20L).build();
    MesProcessPoolActiveOrderProcessSnapshotDO process(long id,String inputs,String outputs) {
        String json = "{\"routeProcessId\":"+id+",\"processId\":"+(id+100)+",\"inputMaterialIds\":"+inputs+",\"outputMaterialIds\":"+outputs+"}";
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(7L).workOrderId(9L)
                .routeId(10L).routeVersionId(20L).routeProcessId(id).processId(id+100)
                .processCodeSnapshot("P"+id).processNameSnapshot("工序"+id)
                .productionConfigSnapshotJson(json).productionConfigSnapshotSha256(DigestUtil.sha256Hex(json)).build();
    }
    @BeforeEach void setup() {
        when(processes.selectListByActiveOrderId(7L)).thenReturn(List.of(process(1,"[11]","[12]"),process(2,"[11,12]","[]")));
        for (long id : List.of(11L,12L)) when(items.selectById(id)).thenReturn(MesMdItemDO.builder().id(id).code("M"+id).name("物料"+id).unitMeasureId(30L).build());
        when(units.selectById(30L)).thenReturn(MesMdUnitMeasureDO.builder().id(30L).name("件").build());
    }
    @Test void frozenInputsAreMergedAcrossProcessesAndInternalTransfersAreSeparated() {
        var result = catalog.list(order);
        assertEquals(2,result.size());
        assertEquals(11L,result.get(0).materialId());
        assertEquals(List.of("工序1","工序2"),result.get(0).processes().stream().map(OrderPickMaterialCatalog.Process::name).toList());
        assertFalse(result.get(0).internalTransfer());
        assertTrue(result.get(1).internalTransfer());
        assertEquals("件",result.get(0).unit());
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
