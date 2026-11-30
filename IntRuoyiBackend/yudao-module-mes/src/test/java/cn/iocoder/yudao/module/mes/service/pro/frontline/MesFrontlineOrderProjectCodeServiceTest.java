package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesFrontlineOrderProjectCodeServiceTest {
    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock private DccProjectCodeMapper projectCodeMapper;
    @InjectMocks private MesFrontlineOrderProjectCodeService service;

    @Test
    void resolvesOnlyFormalOrderBindingAndSharesProjectLookup() {
        when(activeOrderMapper.selectByIds(List.of(1L, 2L, 3L))).thenReturn(List.of(
                new MesProcessPoolActiveOrderDO().setId(1L).setDccProjectCodeId(10L),
                new MesProcessPoolActiveOrderDO().setId(2L).setDccProjectCodeId(10L),
                new MesProcessPoolActiveOrderDO().setId(3L)));
        when(projectCodeMapper.selectByIds(Set.of(10L))).thenReturn(List.of(
                DccProjectCodeDO.builder().id(10L).projectCode("ID-001-01").build()));

        assertEquals(Map.of(1L, "ID-001-01", 2L, "ID-001-01"), service.resolve(List.of(1L, 2L, 3L)));
        verify(projectCodeMapper).selectByIds(Set.of(10L));
    }

    @Test
    void unboundOrderDoesNotInferProjectFromProductOrRoute() {
        when(activeOrderMapper.selectByIds(List.of(1L))).thenReturn(List.of(
                new MesProcessPoolActiveOrderDO().setId(1L).setRouteId(100L)));
        assertEquals(Map.of(), service.resolve(List.of(1L)));
        verifyNoInteractions(projectCodeMapper);
    }

    @Test
    void missingBoundProjectFailsInsteadOfAppearingUnbound() {
        when(activeOrderMapper.selectByIds(List.of(1L))).thenReturn(List.of(
                new MesProcessPoolActiveOrderDO().setId(1L).setDccProjectCodeId(10L)));
        when(projectCodeMapper.selectByIds(Set.of(10L))).thenReturn(List.of());
        assertThrows(IllegalStateException.class, () -> service.resolve(List.of(1L)));
    }

    @Test
    void missingOrderFails() {
        when(activeOrderMapper.selectByIds(List.of(1L))).thenReturn(List.of());
        assertThrows(IllegalStateException.class, () -> service.resolve(List.of(1L)));
    }

    @Test
    void emptyListDoesNotQueryDatabase() {
        assertEquals(Map.of(), service.resolve(List.of()));
        verifyNoInteractions(activeOrderMapper, projectCodeMapper);
    }
}
