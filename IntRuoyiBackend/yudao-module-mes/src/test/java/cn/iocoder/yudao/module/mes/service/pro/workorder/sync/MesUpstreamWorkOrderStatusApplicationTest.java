package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class MesUpstreamWorkOrderStatusApplicationTest {
    @Test void explicitVoidWinsOverFinishedAndUsesRealCancellationBoundary() {
        var orders=mock(MesProWorkOrderService.class);
        assertTrue(new MesUpstreamWorkOrderStatusApplication(orders).applyExplicitVoid(1L,"Z","5"));
        verify(orders).cancelWorkOrderFromErp(1L);
        verifyNoMoreInteractions(orders);
    }
    @Test void normalCompletionIsNotMisclassifiedAsVoidAndProtectionPropagates() {
        var orders=mock(MesProWorkOrderService.class);
        var service=new MesUpstreamWorkOrderStatusApplication(orders);
        assertFalse(service.applyExplicitVoid(1L,"C","5"));
        verifyNoInteractions(orders);
        doThrow(new IllegalStateException("released")).when(orders).cancelWorkOrderFromErp(1L);
        assertEquals("released",assertThrows(IllegalStateException.class,()->service.applyExplicitVoid(1L,"Z","5")).getMessage());
    }
}
