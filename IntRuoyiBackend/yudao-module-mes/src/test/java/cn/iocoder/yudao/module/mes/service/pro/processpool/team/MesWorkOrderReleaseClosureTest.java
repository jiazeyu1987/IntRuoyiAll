package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseUpstreamClosureCommand;
import cn.iocoder.yudao.module.mes.service.pro.task.MesProTaskService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesWorkOrderReleaseClosureTest {
    private final MesProWorkOrderServiceImpl service = new MesProWorkOrderServiceImpl();
    private final MesProWorkOrderMapper mapper = mock(MesProWorkOrderMapper.class);
    private final MesProTaskService tasks = mock(MesProTaskService.class);
    private final MesProWorkOrderDO order = new MesProWorkOrderDO().setId(30L).setProductId(501L)
            .setQuantity(BigDecimal.TEN).setStatus(1).setQuantityProduced(BigDecimal.ZERO);
    private final MesReleaseUpstreamClosureCommand close = new MesReleaseUpstreamClosureCommand()
            .setActiveOrderId(11L).setWorkOrderId(30L).setActorUserId(20L).setReleaseDecisionId(44L);
    private final AtomicReference<MesProWorkOrderDO> written = new AtomicReference<>();

    @BeforeEach void setup() {
        ReflectionTestUtils.setField(service, "workOrderMapper", mapper);
        ReflectionTestUtils.setField(service, "taskService", tasks);
        when(mapper.selectByIdForUpdate(30L)).thenReturn(order);
        when(mapper.updateById(any(MesProWorkOrderDO.class))).thenAnswer(invocation -> {
            written.set(invocation.getArgument(0));
            return 1;
        });
    }

    @Test void releaseClosesOnceWithoutUpdatingQuantityOrAccountingFields() {
        order.setQuantityProduced(new BigDecimal("8.25"));
        service.finishWorkOrderForRelease(close);
        assertNull(written.get().getQuantityProduced());
        assertNull(written.get().getOutputAccountingStatus());
        assertNull(written.get().getOutputAccountingReason());
        assertEquals(44L, written.get().getReleaseDecisionId());
        assertEquals(2, written.get().getStatus());
        order.setStatus(2).setReleaseDecisionId(44L);
        service.finishWorkOrderForRelease(close);
        assertThrows(ServiceException.class, () -> service.finishWorkOrderForRelease(close.setReleaseDecisionId(45L)));
        verify(mapper, times(1)).updateById(any(MesProWorkOrderDO.class));
        verify(tasks, times(1)).finishTaskByOrderId(30L);
    }

    @Test void failedWriteIsNotReportedAsSuccessfulClosure() {
        doReturn(0).when(mapper).updateById(any(MesProWorkOrderDO.class));
        assertThrows(IllegalStateException.class, () -> service.finishWorkOrderForRelease(close));
    }

    @Test void lateFeedbackNeverAddsToReleasedOutputEvenOnRepeat() {
        order.setStatus(2).setReleaseDecisionId(44L).setQuantityProduced(new BigDecimal("8.25"))
                .setOutputAccountingStatus("RECORDED");
        service.updateProducedQuantity(30L, BigDecimal.ZERO);
        assertNull(written.get());
        service.updateProducedQuantity(30L, BigDecimal.ONE);
        order.setOutputAccountingStatus("PENDING");
        service.updateProducedQuantity(30L, new BigDecimal("2"));
        assertNull(written.get());
        verify(mapper, never()).updateProducedQuantity(anyLong(), any());
    }

    @Test void ordinaryFeedbackAndHistoricalOrdersKeepOriginalAccountingPath() {
        service.updateProducedQuantity(30L, BigDecimal.ONE);
        order.setStatus(2).setReleaseDecisionId(44L);
        service.updateProducedQuantity(30L, BigDecimal.ONE);
        verify(mapper, times(2)).updateProducedQuantity(30L, BigDecimal.ONE);
        assertNull(written.get());
    }

}
