package cn.iocoder.yudao.module.mes.service.dv.machinery;
import cn.iocoder.yudao.module.mes.api.workstation.MesWorkstationReferenceApi;
import cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
class MachineryDeleteReferenceTest {
    @Test void rejectsEitherReferenceAndAllowsUnreferenced() {
        var service = new MesDvMachineryServiceImpl();
        var machines = mock(MesDvMachineryMapper.class);
        var processes = mock(MesDvMachineryProcessMapper.class);
        var stations = mock(MesWorkstationReferenceApi.class);
        ReflectionTestUtils.setField(service, "machineryMapper", machines);
        ReflectionTestUtils.setField(service, "machineryProcessMapper", processes);
        ReflectionTestUtils.setField(service, "workstationReferenceApi", stations);
        ReflectionTestUtils.setField(service, "checkPlanMachineryService", mock(cn.iocoder.yudao.module.mes.service.dv.checkplan.MesDvCheckPlanMachineryService.class));
        ReflectionTestUtils.setField(service, "checkRecordService", mock(cn.iocoder.yudao.module.mes.service.dv.checkrecord.MesDvCheckRecordService.class));
        ReflectionTestUtils.setField(service, "maintenRecordService", mock(cn.iocoder.yudao.module.mes.service.dv.maintenrecord.MesDvMaintenRecordService.class));
        ReflectionTestUtils.setField(service, "repairService", mock(cn.iocoder.yudao.module.mes.service.dv.repair.MesDvRepairService.class));
        when(machines.selectById(1L)).thenReturn(new MesDvMachineryDO());
        when(processes.selectListByMachineryId(1L)).thenReturn(List.of(new MesDvMachineryProcessDO()));
        org.junit.jupiter.api.Assertions.assertEquals("设备已被工序产能引用，不能删除", assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.deleteMachinery(1L)).getMessage());
        when(processes.selectListByMachineryId(1L)).thenReturn(List.of());
        when(stations.hasMachineryReference(1L)).thenReturn(true);
        org.junit.jupiter.api.Assertions.assertEquals("设备已被工作站引用，不能删除", assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.deleteMachinery(1L)).getMessage());
        verify(machines, never()).deleteById(1L);
        when(stations.hasMachineryReference(1L)).thenReturn(false);
        service.deleteMachinery(1L);
        verify(machines).deleteById(1L);
    }
}
