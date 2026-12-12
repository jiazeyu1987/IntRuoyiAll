package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineService;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesCompletedHandoffReadServiceTest {
    MesCompletedHandoffReadService reader;
    MesActiveOrderHandoffTaskDO task;
    MesProProcessPoolEventDO event;
    MesProcessPoolActiveOrderDO order;
    ProcessPoolTimelineService timeline;
    MesActiveOrderHandoffOwnerResolver owners;

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        reader = new MesCompletedHandoffReadService();
        var handoffs = new MesActiveOrderHandoffService();
        var tasks = mock(MesActiveOrderHandoffTaskMapper.class);
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        var events = mock(MesProProcessPoolEventMapper.class);
        owners = mock(MesActiveOrderHandoffOwnerResolver.class);
        timeline = mock(ProcessPoolTimelineService.class);
        ReflectionTestUtils.setField(handoffs, "tasks", tasks);
        ReflectionTestUtils.setField(handoffs, "orders", orders);
        ReflectionTestUtils.setField(handoffs, "owners", owners);
        ReflectionTestUtils.setField(reader, "handoffs", handoffs);
        ReflectionTestUtils.setField(reader, "owners", owners);
        ReflectionTestUtils.setField(reader, "events", events);
        ReflectionTestUtils.setField(reader, "timeline", timeline);
        task = new MesActiveOrderHandoffTaskDO().setId(10L).setActiveOrderId(20L).setWorkOrderId(30L)
                .setTaskType("PRODUCTION_HANDOFF").setSourceType("ACTIVE_ORDER").setSourceId(20L).setRoundId(20L)
                .setCandidateUserSnapshot("40").setStatus("DONE").setCompletedBy(40L)
                .setCompletedAt(LocalDateTime.now()).setCompletionSourceId(50L)
                .setActionUrl("/mes/pro/feedback/edhr-batch-production-fill?activeOrderId=20&cycleId=20&handoffTaskId=10&roundId=20&handoffType=PRODUCTION_HANDOFF");
        task.setTenantId(1L);
        order = MesProcessPoolActiveOrderDO.builder().id(20L).activeStatus("ACTIVE").build();
        order.setTenantId(1L);
        event = MesProProcessPoolEventDO.builder().id(50L).workOrderId(30L).eventType("PRODUCTION_SUBMIT")
                .rawPayload("{\"activeOrderId\":20}").build();
        event.setTenantId(1L);
        when(tasks.selectById(10L)).thenReturn(task);
        when(orders.selectById(20L)).thenReturn(order);
        when(events.selectById(50L)).thenReturn(event);
        when(owners.originalActor(event)).thenReturn(40L);
        var detail = new ProcessPoolTimelineDetailRespVO();
        detail.setId(50L).setWorkOrderId(30L);
        when(timeline.getTimelineDetail(50L)).thenReturn(detail);
    }
    @AfterEach void cleanup() { TenantContextHolder.clear(); }

    @Test void readsCompletedProductionInOriginalActiveOrClosedCycle() {
        assertEquals(50L, reader.read(10L, 40L).submission().getId());
        order.setActiveStatus("CLOSED");
        var result = reader.read(10L, 40L);
        assertFalse(result.submission().getReadonlyActions().getCanModifyOriginalRecord());
        assertFalse(result.submission().getReadonlyActions().getCanExecuteFifoAllocation());
    }

    @Test void readsOnlyOriginalPqcTaskAndRound() {
        task.setTaskType("PQC_HANDOFF").setSourceType("PQC_INSPECTION_TASK").setSourceId(60L).setRoundId(60L)
                .setActionUrl("/mes/pro/feedback/edhr-batch-pqc-fill?activeOrderId=20&pqcTaskId=60&handoffTaskId=10&roundId=60&handoffType=PQC_HANDOFF");
        event.setEventType("PQC_INSPECTION").setFeedbackSourceId(60L);
        when(owners.pqcTask(event)).thenReturn(new MesPqcInspectionTaskDO().setActiveOrderId(20L));
        assertEquals(50L, reader.read(10L, 40L).submission().getId());
        event.setFeedbackSourceId(61L);
        assertThrows(RuntimeException.class, () -> reader.read(10L, 40L));
    }

    @Test void rejectsOtherCandidateAndTenantBeforeReadingEvent() {
        assertThrows(RuntimeException.class, () -> reader.read(10L, 41L));
        TenantContextHolder.setTenantId(2L);
        assertThrows(RuntimeException.class, () -> reader.read(10L, 40L));
        verifyNoInteractions(timeline);
    }

    @Test void rejectsCanceledAndTodoTasks() {
        task.setStatus("CANCELED");
        assertThrows(RuntimeException.class, () -> reader.read(10L, 40L));
        task.setStatus("TODO");
        assertThrows(RuntimeException.class, () -> reader.read(10L, 40L));
        verifyNoInteractions(timeline);
    }

    @Test void rejectsMismatchedCycleWorkOrderAndSigner() {
        event.setRawPayload("{\"activeOrderId\":21}");
        assertThrows(RuntimeException.class, () -> reader.read(10L, 40L));
        event.setRawPayload("{\"activeOrderId\":20}").setWorkOrderId(31L);
        assertThrows(RuntimeException.class, () -> reader.read(10L, 40L));
        event.setWorkOrderId(30L);
        when(owners.originalActor(event)).thenReturn(41L);
        assertThrows(RuntimeException.class, () -> reader.read(10L, 40L));
        verifyNoInteractions(timeline);
    }
}
