package cn.iocoder.yudao.module.mes.service;

import cn.iocoder.yudao.module.mes.service.md.workstation.*;
import cn.iocoder.yudao.module.mes.service.pro.process.*;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessService;
import cn.iocoder.yudao.module.mes.dal.mysql.md.workstation.MesMdWorkshopMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.workstation.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryProcessDO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class MasterDataDeleteReferenceTest {
    @Test void workshopRejectsEquipmentAndAllowsUnreferenced() {
        var service = new MesMdWorkshopServiceImpl();
        var workshops = mock(MesMdWorkshopMapper.class);
        var machines = mock(MesDvMachineryMapper.class);
        var stations = mock(MesMdWorkstationService.class);
        ReflectionTestUtils.setField(service, "workshopMapper", workshops);
        ReflectionTestUtils.setField(service, "machineryMapper", machines);
        ReflectionTestUtils.setField(service, "workstationService", stations);
        when(workshops.selectById(1L)).thenReturn(new MesMdWorkshopDO());
        when(stations.getWorkstationCountByWorkshopId(1L)).thenReturn(0L);
        when(machines.selectCount(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), eq(1L))).thenReturn(1L);
        org.junit.jupiter.api.Assertions.assertEquals("车间已被设备引用，不能删除", assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.deleteWorkshop(1L)).getMessage());
        verify(workshops, never()).deleteById(1L);
        when(machines.selectCount(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), eq(1L))).thenReturn(0L);
        service.deleteWorkshop(1L);
        verify(workshops).deleteById(1L);
    }
    @Test void processRejectsEitherReferenceBeforeDeletingContents() {
        var service = new MesProProcessServiceImpl();
        var processes = mock(MesProProcessMapper.class);
        var machines = mock(MesDvMachineryProcessMapper.class);
        var stations = mock(MesMdWorkstationService.class);
        var contents = mock(MesProProcessContentService.class);
        ReflectionTestUtils.setField(service, "processMapper", processes);
        ReflectionTestUtils.setField(service, "machineryProcessMapper", machines);
        ReflectionTestUtils.setField(service, "workstationService", stations);
        ReflectionTestUtils.setField(service, "processContentService", contents);
        ReflectionTestUtils.setField(service, "routeProcessService", mock(MesProRouteProcessService.class));
        when(processes.selectById(1L)).thenReturn(new MesProProcessDO());
        when(machines.selectListByProcessId(1L)).thenReturn(List.of(new MesDvMachineryProcessDO()));
        org.junit.jupiter.api.Assertions.assertEquals("工序已被设备产能引用，不能删除", assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.deleteProcess(1L)).getMessage());
        when(machines.selectListByProcessId(1L)).thenReturn(List.of());
        when(stations.getWorkstationListByProcessIds(List.of(1L))).thenReturn(List.of(new MesMdWorkstationDO()));
        org.junit.jupiter.api.Assertions.assertEquals("工序已被工作站引用，不能删除", assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.deleteProcess(1L)).getMessage());
        verifyNoInteractions(contents);
        verify(processes, never()).deleteById(1L);
        when(stations.getWorkstationListByProcessIds(List.of(1L))).thenReturn(List.of());
        service.deleteProcess(1L);
        verify(contents).deleteProcessContentByProcessId(1L);
        verify(processes).deleteById(1L);
    }
}
