package cn.iocoder.yudao.module.mes.service.pro.schedulerworkbench;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedulerworkbench.MesProSchedulerWorkbenchMapper;
import cn.iocoder.yudao.module.mes.service.pro.scheduleorder.MesProScheduleOrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesProSchedulerWorkbenchPlannedQuantityServiceTest {
    @InjectMocks private MesProSchedulerWorkbenchServiceImpl service;
    @Mock private MesProSchedulerWorkbenchMapper schedulerWorkbenchMapper;
    @Mock private MesProScheduleOrderService scheduleOrderService;

    @Test
    void invalidTargetMustFailInsteadOfShowingZeroPlannedQuantity() {
        when(scheduleOrderService.getLatestSuccessfulApplyScheduleOrderIds()).thenReturn(Set.of(1L));
        when(schedulerWorkbenchMapper.selectCurrentSchedulePlannedQuantity(Set.of(1L))).thenReturn(null);
        var error = assertThrows(IllegalStateException.class, () -> service.getSummary(LocalDate.of(2026, 12, 8)));
        assertTrue(error.getMessage().contains("工序目标数量必须大于 0"));
        verify(schedulerWorkbenchMapper, never()).selectCurrentScheduleReportedQuantity(any());
    }

    @Test
    void zeroForNoMatchingActiveOrdersIsNotAnInvalidTarget() {
        when(scheduleOrderService.getLatestSuccessfulApplyScheduleOrderIds()).thenReturn(Set.of(1L));
        when(schedulerWorkbenchMapper.selectCurrentSchedulePlannedQuantity(Set.of(1L))).thenReturn(BigDecimal.ZERO);
        assertEquals(BigDecimal.ZERO, service.getSummary(LocalDate.of(2026, 12, 8)).getCurrentSchedulePlannedQuantity());
    }
}
