package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineEventReadDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProcessPoolTimelineProductionQuantitiesTest {

    @Test
    void pageAndDetailExposeOrderTotalAndProcessCumulativeQuantity() {
        var mapper = mock(MesProProcessPoolTimelineReadMapper.class);
        var event = ProcessPoolTimelineTestSupport.event(
                1001L, "2026-07-30T08:30:00", 2001L, 6001L, 9001L, "PRODUCTION", 30001L)
                .setEventType("PRODUCTION_SUBMIT")
                .setReportOutputQuantity(new BigDecimal("10"))
                .setReportManagementStatus("UNALLOCATED");
        when(mapper.selectTimelineCount(any(), any())).thenReturn(1L);
        when(mapper.selectTimelinePage(any(), any())).thenReturn(List.of(event));
        when(mapper.selectTimelineDetailById(1001L)).thenReturn(event);
        when(mapper.selectProductionOrderQuantitiesByEventIds(List.of(1001L))).thenReturn(List.of(
                new ProcessPoolTimelineEventReadDO().setId(1001L)
                        .setWorkOrderQuantity(new BigDecimal("500"))
                        .setProcessReportedQuantity(new BigDecimal("110.75"))));

        var service = ProcessPoolTimelineTestSupport.service(mapper);
        var pageRow = service.getTimelinePage(ProcessPoolTimelineTestSupport.pageReq()).getList().get(0);
        var detail = service.getTimelineDetail(1001L);
        for (var row : List.of(pageRow, detail)) {
            assertEquals(new BigDecimal("500"), row.getWorkOrderQuantity());
            assertEquals(new BigDecimal("110.75"), row.getProcessReportedQuantity());
            assertEquals(0, new BigDecimal("10").compareTo(row.getOutputQuantity()));
            assertEquals(0, new BigDecimal("1").compareTo(row.getLossQuantity()));
        }
        verify(mapper, times(2)).selectProductionOrderQuantitiesByEventIds(List.of(1001L));
    }
}
