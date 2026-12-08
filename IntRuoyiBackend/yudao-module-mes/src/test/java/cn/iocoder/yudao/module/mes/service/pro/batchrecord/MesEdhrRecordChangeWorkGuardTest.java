package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class MesEdhrRecordChangeWorkGuardTest {
    MesEdhrRecordChangeWorkGuard guard = new MesEdhrRecordChangeWorkGuard();
    MesProEdhrRecordChangeEventMapper events = mock(MesProEdhrRecordChangeEventMapper.class);
    MesProBatchRecordExecutionMapper executions = mock(MesProBatchRecordExecutionMapper.class);
    MesProEdhrBatchExecutionArchiveMapper archives = mock(MesProEdhrBatchExecutionArchiveMapper.class);
    MesEdhrRecordChangeApprovalEvidence evidence = mock(MesEdhrRecordChangeApprovalEvidence.class);
    MesProEdhrRecordChangeEventDO event;
    MesProBatchRecordExecutionDO target;
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        ReflectionTestUtils.setField(guard, "events", events);
        ReflectionTestUtils.setField(guard, "archives", archives);
        when(archives.selectListByBatchExecutionId(2L)).thenReturn(List.of());
        ReflectionTestUtils.setField(guard, "executions", executions);
        ReflectionTestUtils.setField(guard, "evidence", evidence);
        event = new MesProEdhrRecordChangeEventDO().setId(3L).setBatchExecutionId(2L)
                .setTargetScope("EXECUTION").setChangeType("REOPEN").setExecutionId(4L)
                .setEffectiveAt(java.time.LocalDateTime.of(2026, 12, 7, 12, 0));
        target = new MesProBatchRecordExecutionDO().setId(4L).setBatchExecutionId(2L)
                .setStatus(5).setReopenedByChangeEventId(3L);
        when(events.selectById(3L)).thenReturn(event);
        when(executions.selectById(4L)).thenReturn(target);
    }
    @AfterEach void cleanup() { TenantContextHolder.clear(); }
    @Test void approvedExecutionReopenRetainsExactScope() {
        guard.requireApproved(3L, 2L, 4L, 4L, false);
        verify(evidence).requireApproved(event);
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 9L, 4L, 4L, false));
        target.setReopenedByChangeEventId(8L);
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 2L, 4L, 4L, false));
    }
    @Test void releasedOrderRequiresApprovedBatchReopenToo() {
        when(events.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 2L, 4L, 4L, true));
        var batchEvent = new MesProEdhrRecordChangeEventDO().setId(7L).setEffectiveAt(event.getEffectiveAt());
        when(events.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(batchEvent));
        guard.requireApproved(3L, 2L, 4L, 4L, true);
        verify(evidence).requireApproved(batchEvent);
        event.setEffectiveAt(batchEvent.getEffectiveAt().minusSeconds(1));
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 2L, 4L, 4L, true));
        event.setEffectiveAt(batchEvent.getEffectiveAt().plusSeconds(1));
        guard.requireApproved(3L, 2L, 4L, 4L, true);
        var archive = new MesProEdhrBatchExecutionArchiveDO().setId(10L).setArchiveValidFlag(true);
        when(archives.selectListByBatchExecutionId(2L)).thenReturn(List.of(archive));
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 2L, 4L, 4L, true));
        archive.setArchiveValidFlag(false).setInvalidatedByChangeEventId(7L);
        batchEvent.setSourceArchiveId(10L);
        guard.requireApproved(3L, 2L, 4L, 4L, true);
    }
    @Test void supplementMustMatchBothSourceAndNewRevision() {
        event.setChangeType("SUPPLEMENT").setSourceExecutionId(8L).setNewExecutionId(4L);
        target.setStatus(0).setSupplementFlag(true).setSupplementSourceExecutionId(8L);
        guard.requireApproved(3L, 2L, 8L, 4L, false);
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 2L, 9L, 4L, false));
        target.setStatus(MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_SUBMITTED);
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 2L, 8L, 4L, false));
        target.setStatus(MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_DRAFT);
        doThrow(new IllegalStateException("unapproved")).when(evidence).requireApproved(event);
        assertThrows(IllegalStateException.class, () -> guard.requireApproved(3L, 2L, 8L, 4L, false));
    }
}
