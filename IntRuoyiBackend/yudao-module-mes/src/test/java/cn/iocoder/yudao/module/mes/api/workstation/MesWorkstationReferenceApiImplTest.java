package cn.iocoder.yudao.module.mes.api.workstation;
import cn.iocoder.yudao.module.mes.dal.mysql.md.workstation.MesMdWorkstationMachineMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.workstation.MesMdWorkstationMachineDO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class MesWorkstationReferenceApiImplTest {
    @Test void queriesOnlyRequestedMachineryAndReportsPresence() {
        var mapper = mock(MesMdWorkstationMachineMapper.class);
        var api = new MesWorkstationReferenceApiImpl();
        ReflectionTestUtils.setField(api, "workstationMachineMapper", mapper);
        when(mapper.selectListByMachineryIds(List.of(12L))).thenReturn(List.of(new MesMdWorkstationMachineDO()));
        when(mapper.selectListByMachineryIds(List.of(13L))).thenReturn(List.of());
        assertTrue(api.hasMachineryReference(12L));
        assertFalse(api.hasMachineryReference(13L));
        verify(mapper).selectListByMachineryIds(List.of(12L));
        verify(mapper).selectListByMachineryIds(List.of(13L));
        verifyNoMoreInteractions(mapper);
    }
}
