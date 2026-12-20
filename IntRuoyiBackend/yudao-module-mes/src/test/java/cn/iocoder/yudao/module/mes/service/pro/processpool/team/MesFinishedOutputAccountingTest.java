package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseUpstreamClosureCommand;
import cn.iocoder.yudao.module.mes.service.pro.task.MesProTaskService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesFinishedOutputAccountingTest {
    private final MesProWorkOrderServiceImpl service = new MesProWorkOrderServiceImpl();
    private final MesProWorkOrderMapper mapper = mock(MesProWorkOrderMapper.class);
    private final MesProTaskService tasks = mock(MesProTaskService.class);
    private final MesProWorkOrderDO order = new MesProWorkOrderDO().setId(30L).setProductId(501L)
            .setQuantity(BigDecimal.TEN).setStatus(1).setQuantityProduced(BigDecimal.ZERO);
    private final MesReleaseUpstreamClosureCommand close = new MesReleaseUpstreamClosureCommand()
            .setActiveOrderId(11L).setWorkOrderId(30L).setActorUserId(20L).setReleaseDecisionId(44L);
    private final AtomicReference<MesProWorkOrderDO> written = new AtomicReference<>();
    private final MesFinishedOutputCalculator.Result result = new MesFinishedOutputCalculator.Result(
            101L, 501L, new BigDecimal("8.25"), null);

    @BeforeEach void setup() {
        ReflectionTestUtils.setField(service, "workOrderMapper", mapper);
        ReflectionTestUtils.setField(service, "taskService", tasks);
        when(mapper.selectByIdForUpdate(30L)).thenReturn(order);
        when(mapper.updateById(any(MesProWorkOrderDO.class))).thenAnswer(invocation -> {
            written.set(invocation.getArgument(0));
            return 1;
        });
    }

    @Test void wholeReworkRecordsOnlyNewOutputOnceEvenOnLegacyDecimalColumn() {
        legacyColumn();
        service.finishWorkOrderForRelease(close.setFinishedOutput(MesFinishedOutputFact.freeze(result, 9L, true)));
        assertEquals(new BigDecimal("8.25"), written.get().getQuantityProduced());
        assertEquals("RECORDED", written.get().getOutputAccountingStatus());
        assertEquals(2, written.get().getStatus());
        order.setStatus(2).setReleaseDecisionId(44L).setQuantityProduced(written.get().getQuantityProduced());
        service.finishWorkOrderForRelease(close);
        assertThrows(ServiceException.class, () -> service.finishWorkOrderForRelease(close.setReleaseDecisionId(45L)));
        verify(mapper, times(1)).updateById(any(MesProWorkOrderDO.class));
        verify(tasks, times(1)).finishTaskByOrderId(30L);
    }

    @Test void insufficientEvidenceClosesWithReasonButNeverWritesFakeZeroOrPlan() {
        pending(null, "未指定");
        pending(MesFinishedOutputFact.freeze(result, 9L, false), "部分返工");
        pending(MesFinishedOutputFact.freeze(result, null, true), "不符");
        pending(new MesFinishedOutputFact(101L, 501L, null, false, null, "缺少产出明细"), "缺少产出明细");
        order.setProductId(502L);
        pending(MesFinishedOutputFact.freeze(result, null, false), "工单产品");
        order.setProductId(501L).setQuantityProduced(BigDecimal.valueOf(5));
        pending(MesFinishedOutputFact.freeze(result, null, false), "其他来源");
    }

    @Test void noRoundingOrOverflowWhenDeployedColumnOnlySupportsTwoDecimals() {
        legacyColumn();
        for (String value : new String[]{"1.001", "1000000000000"}) {
            pending(new MesFinishedOutputFact(101L, 501L, null, false, new BigDecimal(value), null), "精度");
        }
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
        assertEquals("PENDING", written.get().getOutputAccountingStatus());
        assertTrue(written.get().getOutputAccountingReason().contains("放行后"));
        assertNull(written.get().getQuantityProduced());
        order.setOutputAccountingStatus("PENDING");
        service.updateProducedQuantity(30L, new BigDecimal("2"));
        verify(mapper, times(1)).updateById(any(MesProWorkOrderDO.class));
        verify(mapper, never()).updateProducedQuantity(anyLong(), any());
    }

    @Test void ordinaryFeedbackAndHistoricalOrdersKeepOriginalAccountingPath() {
        service.updateProducedQuantity(30L, BigDecimal.ONE);
        order.setStatus(2).setReleaseDecisionId(44L);
        service.updateProducedQuantity(30L, BigDecimal.ONE);
        verify(mapper, times(2)).updateProducedQuantity(30L, BigDecimal.ONE);
        assertNull(written.get());
    }

    private void pending(MesFinishedOutputFact output, String reason) {
        written.set(null);
        service.finishWorkOrderForRelease(close.setFinishedOutput(output));
        assertEquals(2, written.get().getStatus());
        assertEquals("PENDING", written.get().getOutputAccountingStatus());
        assertTrue(written.get().getOutputAccountingReason().contains(reason));
        assertNull(written.get().getQuantityProduced());
    }

    private void legacyColumn() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:quantity_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=5");
        new JdbcTemplate(source).execute("CREATE TABLE mes_pro_work_order (quantity_produced DECIMAL(14,2))");
        ReflectionTestUtils.setField(service, "dataSource", source);
    }
}
