package cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.service.pro.scheduleorder.MesProScheduleOrderService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class MesProScheduleOrderSourceScopeControllerTest {
    @Test void detectsChangedScopeEvenWhenWipResultIsEmpty() {
        var service = mock(MesProScheduleOrderService.class);
        var controller = new MesProScheduleOrderController();
        ReflectionTestUtils.setField(controller, "scheduleOrderService", service);
        when(service.getLatestSuccessfulApplyLogId()).thenReturn(10L, 11L);
        when(service.getProcessWipStatistics()).thenReturn(List.of());
        var error = assertThrows(ServiceException.class, () -> controller.getProcessWipStatistics(10L));
        assertTrue(error.getMessage().contains("排产范围已变化"));
    }
}
