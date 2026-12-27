package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.module.erp.dal.dataobject.sync.*;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.*;
import cn.iocoder.yudao.module.erp.enums.sync.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpKingdeeSyncResumeTransactionTest {
    final ErpKingdeeSyncRunMapper runs = mock(ErpKingdeeSyncRunMapper.class);
    final ErpKingdeeSyncWatermarkMapper marks = mock(ErpKingdeeSyncWatermarkMapper.class);
    final ErpKingdeeSyncCheckpointMapper checkpoints = mock(ErpKingdeeSyncCheckpointMapper.class);
    final ErpKingdeeSyncCheckpointService service = new ErpKingdeeSyncCheckpointService(checkpoints, runs);
    final ErpKingdeeSyncRuntimeTransactionService transactions = new ErpKingdeeSyncRuntimeTransactionService(marks, runs);
    final LocalDateTime start = LocalDateTime.of(2026, 11, 1, 0, 0);
    final LocalDateTime end = start.plusDays(1);
    ErpKingdeeSyncRunDO run;
    ErpKingdeeSyncCheckpointDO checkpoint;

    @BeforeEach void setup() {
        var metadata = new org.apache.ibatis.builder.MapperBuilderAssistant(
                new com.baomidou.mybatisplus.core.MybatisConfiguration(), "resume-test");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(metadata, ErpKingdeeSyncRunDO.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(metadata, ErpKingdeeSyncCheckpointDO.class);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        ReflectionTestUtils.setField(transactions, "checkpointService", service);
        ReflectionTestUtils.setField(transactions, "checkpointMapper", checkpoints);
        run = ErpKingdeeSyncRunDO.builder().id(7L).syncType("PRODUCTION_MATERIAL_LIST")
                .triggerType("FULL").status(30).createdCount(12).updatedCount(3).skippedCount(4)
                .failedCount(0).windowStartTime(start).windowEndTime(end).startedAt(start).build();
        checkpoint = ErpKingdeeSyncCheckpointDO.builder().id(9L).runId(7L)
                .mode("FULL_UPDATE").syncType("PRODUCTION_MATERIAL_LIST").exhausted(false).resumeCount(2).build();
        when(runs.selectById(7L)).thenReturn(run);
        when(runs.lockForCheckpoint(7L)).thenReturn(run);
        when(checkpoints.selectByRunId(7L)).thenReturn(checkpoint);
        when(runs.update(isNull(), any())).thenReturn(1);
        when(checkpoints.update(isNull(), any())).thenReturn(1);
    }

    ErpKingdeeSyncCommand command() {
        return ErpKingdeeSyncCommand.builder().resumeRunId(7L)
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).pageTransactions(true)
                .windowEnd(end.plusDays(10)).build();
    }

    @Test void resumeUsesOriginalIdentityAndWindowWithoutReplacingCountersOrStartTime() {
        var execution = transactions.start(command());
        assertEquals(7L, execution.getRunId());
        assertEquals(start, execution.getContext().getWindowStart());
        assertEquals(end, execution.getContext().getWindowEnd());
        assertTrue(execution.getContext().isPageTransactions());
        verify(runs, never()).insert(any(ErpKingdeeSyncRunDO.class));
        verify(runs).update(isNull(), any());
        verify(checkpoints).update(isNull(), any());
        assertEquals(12, run.getCreatedCount());
        assertEquals(3, run.getUpdatedCount());
        assertEquals(4, run.getSkippedCount());
        assertEquals(start, run.getStartedAt());
        verifyNoInteractions(marks);
    }

    @Test void pausedRunContinuesWithTheSameWindowAndIdentity() {
        run.setStatus(60);
        var execution = transactions.start(command());
        assertEquals(run.getId(), execution.getRunId());
        assertEquals(start, execution.getContext().getWindowStart());
        assertEquals(end, execution.getContext().getWindowEnd());
        verify(runs, never()).insert(any(ErpKingdeeSyncRunDO.class));
    }

    @Test void finishCannotMarkCheckpointExhaustedAfterPauseWinsRowLock() {
        run.setStatus(50);
        assertThrows(IllegalStateException.class, () -> service.finish(7L));
        verify(checkpoints, never()).updateById(any(ErpKingdeeSyncCheckpointDO.class));
        verifyNoInteractions(marks);
    }

    @Test void laterBusinessWritePreventsOldCheckpointExecution() {
        when(runs.hasLaterWrites(7L, "PRODUCTION_MATERIAL_LIST")).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> transactions.start(command()));
        verify(checkpoints, never()).update(any(), any());
        verify(runs, never()).update(any(), any());
    }

    @Test void rejectedCompareAndSetDoesNotIncrementResumeCount() {
        when(runs.update(isNull(), any())).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> transactions.start(command()));
        verify(checkpoints, never()).update(any(), any());
        verifyNoInteractions(marks);
    }

    @Test void missingCurrentTenantRunAndIneligibleRunsCannotResume() {
        when(runs.selectById(7L)).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        when(runs.selectById(7L)).thenReturn(run);
        run.setStatus(20);
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        run.setStatus(30); run.setTriggerType("MANUAL");
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        run.setTriggerType("FULL"); run.setSyncType("SALE_ORDER");
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        run.setSyncType("PRODUCTION_MATERIAL_LIST"); run.setTargetCode("TARGET");
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        run.setTargetCode(null); checkpoint.setExhausted(true); run.setFailedCount(1);
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        checkpoint.setExhausted(false);
        when(checkpoints.selectByRunId(7L)).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        verify(runs, never()).update(any(), any());
    }

    @AfterEach void clearTenant() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
    }

    @Test void openRequiresExactFingerprintAndModeWithoutRewritingExistingCheckpoint() {
        run.setStatus(10);
        checkpoint.setSourceFingerprint("source-a");
        checkpoint.setMode("FULL_UPDATE");
        assertThrows(IllegalStateException.class, () -> service.open(7L, "source-b", "FULL_UPDATE"));
        assertThrows(IllegalStateException.class, () -> service.open(7L, "source-a", "WINDOW_SKIP"));
        assertThrows(IllegalArgumentException.class, () -> service.open(7L, "source-a", "UNKNOWN"));
        assertThrows(IllegalArgumentException.class, () -> service.open(7L, "source-a", null));
        checkpoint.setExhausted(true);
        assertSame(checkpoint, service.open(7L, "source-a", "FULL_UPDATE"));
        verify(checkpoints, never()).insert(any(ErpKingdeeSyncCheckpointDO.class));
        verify(checkpoints, never()).updateById(any(ErpKingdeeSyncCheckpointDO.class));
    }

    @Test void exhaustedCleanRunCanRetryCompletionButMissingTenantIsRejected() {
        checkpoint.setExhausted(true);
        assertSame(checkpoint, service.requireResumable(7L));
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        assertThrows(RuntimeException.class, () -> service.requireResumable(7L));
        assertThrows(RuntimeException.class, () -> service.get(7L));
    }

    @Test void persistedFailuresPreventWatermarkEvenWhenCurrentAttemptReportsSuccess() {
        run.setFailedCount(2);
        var execution = new ErpKingdeeSyncExecution(7L, ErpKingdeeSyncContext.builder()
                .runId(7L).syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).pageTransactions(true)
                .windowStart(start).windowEnd(end).build());
        var failure = assertThrows(ErpKingdeeSyncPartialFailure.class,
                () -> transactions.complete(execution, ErpKingdeeSyncRunResult.success(end, 0, 0, 0, 0)));
        assertEquals(2, failure.getFailedCount());
        verifyNoInteractions(marks);
        verify(runs, never()).update(any(), any());
    }

    @Test void completingResumedOlderWindowNeverMovesNewerWatermarkBackwards() {
        run.setStatus(10);
        var newer = ErpKingdeeSyncWatermarkDO.builder().syncType("PRODUCTION_MATERIAL_LIST")
                .lastSuccessTime(end.plusDays(1)).build();
        when(marks.selectBySyncType("PRODUCTION_MATERIAL_LIST")).thenReturn(newer);
        when(runs.update(any(ErpKingdeeSyncRunDO.class), any())).thenReturn(1);
        var execution = new ErpKingdeeSyncExecution(7L, ErpKingdeeSyncContext.builder()
                .runId(7L).syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).pageTransactions(true)
                .windowStart(start).windowEnd(end).build());
        transactions.complete(execution, ErpKingdeeSyncRunResult.success(end, 0, 0, 0, 0));
        assertEquals(end.plusDays(1), newer.getLastSuccessTime());
        verify(marks, never()).updateById(any(ErpKingdeeSyncWatermarkDO.class));
        verify(marks, never()).insert(any(ErpKingdeeSyncWatermarkDO.class));
    }

    @Test void automaticMaterialResumeBindsModeAndOriginalWindow() {
        run.setTriggerType("AUTO");
        run.setStatus(60);
        when(marks.selectBySyncType("PRODUCTION_MATERIAL_LIST"))
                .thenReturn(ErpKingdeeSyncWatermarkDO.builder().lastSuccessTime(start).build());
        var auto = command();
        auto.setTriggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO);
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        checkpoint.setMode("AUTO_UPDATE");
        assertThrows(IllegalStateException.class, () -> transactions.start(command()));
        var context = transactions.start(auto).getContext();
        assertEquals(start, context.getWindowStart());
        assertEquals(end, context.getWindowEnd());
        assertEquals(ErpKingdeeSyncTriggerTypeEnum.AUTO, context.getTriggerType());
        verify(runs, never()).insert(any(ErpKingdeeSyncRunDO.class));
        verify(marks, never()).insert(any(ErpKingdeeSyncWatermarkDO.class));
        when(marks.selectBySyncType("PRODUCTION_MATERIAL_LIST"))
                .thenReturn(ErpKingdeeSyncWatermarkDO.builder().lastSuccessTime(start.plusMinutes(2)).build());
        assertThrows(IllegalStateException.class, () -> transactions.start(auto));
        run.setTriggerType("FULL");
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
        run.setTriggerType("AUTO");
        run.setSyncType("SALE_ORDER");
        checkpoint.setSyncType("SALE_ORDER");
        assertThrows(IllegalStateException.class, () -> service.requireResumable(7L));
    }

    @Test void scheduleCannotOverridePauseAndReusesOnlyFailedAutomaticWindow() {
        run.setTriggerType("AUTO");
        run.setStatus(60);
        checkpoint.setMode("AUTO_UPDATE");
        var scheduled = command();
        scheduled.setResumeRunId(null);
        scheduled.setTriggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO);
        when(runs.selectLatestAuto("PRODUCTION_MATERIAL_LIST")).thenReturn(run);
        when(marks.selectBySyncType("PRODUCTION_MATERIAL_LIST"))
                .thenReturn(ErpKingdeeSyncWatermarkDO.builder().lastSuccessTime(start).build());
        assertThrows(IllegalStateException.class, () -> transactions.start(scheduled));
        verify(runs, never()).insert(any(ErpKingdeeSyncRunDO.class));
        run.setStatus(30);
        var execution = transactions.start(scheduled);
        assertEquals(7L, execution.getRunId());
        assertEquals(end, execution.getContext().getWindowEnd());
        verify(runs, never()).insert(any(ErpKingdeeSyncRunDO.class));
    }
}
