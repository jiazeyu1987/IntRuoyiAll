package cn.iocoder.yudao.module.mes.job.workorder;

import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncContext;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncTask;
import cn.iocoder.yudao.module.mes.service.pro.workorder.sync.MesKingdeeProductionMaterialListSyncService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KingdeeProductionMaterialListSyncJobTest {

    @Test
    void failedTenantIsReportedAndWholeJobRetryIsDisabled() throws Exception {
        KingdeeProductionMaterialListSyncJob job = new KingdeeProductionMaterialListSyncJob(
                mock(MesKingdeeProductionMaterialListSyncService.class), mock(ErpKingdeeSyncRuntimeService.class));
        Assertions.assertFalse(job.supportsAutomaticRetry());
        assertTrue(KingdeeProductionMaterialListSyncJob.class.getMethod("execute", String.class)
                .getAnnotation(cn.iocoder.yudao.framework.tenant.core.job.TenantJob.class).failOnError());
    }

    @Test
    void execute_shouldSyncProductionMaterialListsByRuntimeWindow() {
        MesKingdeeProductionMaterialListSyncService syncService =
                mock(MesKingdeeProductionMaterialListSyncService.class);
        ErpKingdeeSyncRuntimeService runtimeService = mock(ErpKingdeeSyncRuntimeService.class);
        LocalDateTime windowStart = LocalDateTime.of(2026, 6, 12, 8, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 9, 0);
        var result = cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 1, 1, 0, 0);
        when(syncService.syncAutomaticWindow(91L, windowStart, windowEnd)).thenReturn(result);
        when(runtimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class)))
                .thenAnswer(invocation -> invocation.<ErpKingdeeSyncTask>getArgument(1).run(
                        ErpKingdeeSyncContext.builder().runId(91L)
                                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                                .windowStart(windowStart)
                                .windowEnd(windowEnd)
                                .build()));
        KingdeeProductionMaterialListSyncJob job = new KingdeeProductionMaterialListSyncJob(syncService, runtimeService);

        String output = job.execute("");

        assertTrue(output.contains("created=1"));
        assertTrue(output.contains("updated=1"));
        ArgumentCaptor<ErpKingdeeSyncCommand> commandCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncCommand.class);
        verify(runtimeService).executeSync(commandCaptor.capture(), any(ErpKingdeeSyncTask.class));
        assertEquals(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST, commandCaptor.getValue().getSyncType());
        Assertions.assertTrue(commandCaptor.getValue().isPageTransactions());
        verify(syncService).syncAutomaticWindow(91L, windowStart, windowEnd);
        verify(syncService, never()).syncModifiedBetween(any(), any());
    }

    @Test
    void execute_shouldExposeRuntimeFailure() {
        MesKingdeeProductionMaterialListSyncService syncService =
                mock(MesKingdeeProductionMaterialListSyncService.class);
        ErpKingdeeSyncRuntimeService runtimeService = mock(ErpKingdeeSyncRuntimeService.class);
        when(runtimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class)))
                .thenThrow(new IllegalStateException("material runtime failed"));
        KingdeeProductionMaterialListSyncJob job = new KingdeeProductionMaterialListSyncJob(syncService, runtimeService);

        Assertions.assertThrows(IllegalStateException.class, () -> job.execute(""));
    }

    @Test
    void execute_shouldDispatchExplicitFullParameterToFullSync() {
        MesKingdeeProductionMaterialListSyncService syncService =
                mock(MesKingdeeProductionMaterialListSyncService.class);
        ErpKingdeeSyncRuntimeService runtimeService = mock(ErpKingdeeSyncRuntimeService.class);
        cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult result =
                cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 1, 1, 1, 0);
        when(syncService.syncAllWithUpdates(91L)).thenReturn(result);
        when(runtimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class)))
                .thenAnswer(invocation -> invocation.<ErpKingdeeSyncTask>getArgument(1).run(
                        ErpKingdeeSyncContext.builder().runId(91L)
                                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST)
                                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                                .windowEnd(LocalDateTime.of(2026, 6, 12, 9, 0))
                                .build()));
        KingdeeProductionMaterialListSyncJob job = new KingdeeProductionMaterialListSyncJob(syncService, runtimeService);

        String output = job.execute(ErpKingdeeFullSyncHandler.FULL_SYNC_JOB_PARAM);

        assertTrue(output.contains("full sync"));
        ArgumentCaptor<ErpKingdeeSyncCommand> commandCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncCommand.class);
        verify(runtimeService).executeSync(commandCaptor.capture(), any(ErpKingdeeSyncTask.class));
        assertTrue(commandCaptor.getValue().isPageTransactions());
        assertTrue(output.contains("updated=1"));
        verify(syncService).syncAllWithUpdates(91L);
        verify(syncService, never()).syncModifiedBetween(any(), any());
    }

    @Test
    void resumeFullUpdateReusesRunAndOriginalWatermark() {
        assertResumeMode("FULL_UPDATE", true);
    }

    @Test
    void resumeWindowSkipUsesOriginalWindowWithoutWatermark() {
        assertResumeMode("WINDOW_SKIP", false);
    }

    private void assertResumeMode(String mode, boolean update) {
        var sync = mock(MesKingdeeProductionMaterialListSyncService.class);
        var runtime = mock(ErpKingdeeSyncRuntimeService.class);
        var checkpoints = mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService.class);
        var job = new KingdeeProductionMaterialListSyncJob(sync, runtime);
        org.springframework.test.util.ReflectionTestUtils.setField(job, "checkpointService", checkpoints);
        when(checkpoints.get(91L)).thenReturn(cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO
                .builder().mode(mode).build());
        var start = LocalDateTime.of(2026, 11, 20, 8, 0);
        var end = LocalDateTime.of(2026, 11, 29, 9, 0);
        var result = cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 2, 3, 4, 0);
        if (update) when(sync.syncAllWithUpdates(91L)).thenReturn(result);
        else when(sync.syncAllSkipExisting(91L, start, end)).thenReturn(result);
        when(runtime.executeSync(any(), any())).thenAnswer(invocation -> {
            var command = invocation.<ErpKingdeeSyncCommand>getArgument(0);
            assertEquals(91L, command.getResumeRunId());
            assertEquals(ErpKingdeeSyncTriggerTypeEnum.FULL, command.getTriggerType());
            assertEquals(ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST, command.getSyncType());
            assertTrue(command.isPageTransactions());
            var saved = invocation.<ErpKingdeeSyncTask>getArgument(1).run(ErpKingdeeSyncContext.builder()
                    .runId(91L).windowStart(start).windowEnd(end).build());
            assertEquals(update ? end : null, saved.getWatermarkTime());
            assertEquals(2, saved.getCreatedCount());
            return saved;
        });
        job.execute("RESUME_SYNC|91");
        verify(runtime).executeSync(any(), any());
        if (update) verify(sync).syncAllWithUpdates(91L);
        else verify(sync).syncAllSkipExisting(91L, start, end);
        verify(sync, never()).syncModifiedBetween(any(), any());
    }

    @Test
    void invalidResumeIdsAndUnknownModeNeverStartRuntime() {
        var sync = mock(MesKingdeeProductionMaterialListSyncService.class);
        var runtime = mock(ErpKingdeeSyncRuntimeService.class);
        var checkpoints = mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService.class);
        var job = new KingdeeProductionMaterialListSyncJob(sync, runtime);
        org.springframework.test.util.ReflectionTestUtils.setField(job, "checkpointService", checkpoints);
        for (String id : new String[]{"", "0", "-1", "+1", "01", "abc", "9223372036854775808"}) {
            Assertions.assertThrows(IllegalArgumentException.class, () -> job.execute("RESUME_SYNC|" + id));
        }
        when(checkpoints.get(91L)).thenReturn(cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO
                .builder().mode("UNKNOWN").build());
        Assertions.assertThrows(IllegalArgumentException.class, () -> job.executeResume(91L));
        org.mockito.Mockito.verifyNoInteractions(runtime, sync);
    }

    @Test
    void initialWindowIsFixedAtDatabaseSecondPrecision() {
        var sync = mock(MesKingdeeProductionMaterialListSyncService.class);
        var runtime = mock(ErpKingdeeSyncRuntimeService.class);
        var job = new KingdeeProductionMaterialListSyncJob(sync, runtime);
        var start = LocalDateTime.of(2026, 11, 20, 8, 0, 0, 123456789);
        var end = LocalDateTime.of(2026, 11, 29, 9, 0, 0, 987654321);
        when(sync.syncAllSkipExisting(91L, start.withNano(0), end.withNano(0))).thenReturn(
                cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 0, 0, 0, 0));
        when(runtime.executeSync(any(), any())).thenAnswer(invocation -> {
            var command = invocation.<ErpKingdeeSyncCommand>getArgument(0);
            assertEquals(start.withNano(0), command.getInitialWindowStart());
            assertEquals(end.withNano(0), command.getWindowEnd());
            return invocation.<ErpKingdeeSyncTask>getArgument(1).run(ErpKingdeeSyncContext.builder()
                    .runId(91L).windowStart(command.getInitialWindowStart()).windowEnd(command.getWindowEnd()).build());
        });
        job.executeFullSync(start, end);
        verify(sync).syncAllSkipExisting(91L, start.withNano(0), end.withNano(0));
    }


    @Test void automaticResumeRequiresOriginalWindowAndKeepsAutomaticTrigger() {
        var sync = mock(MesKingdeeProductionMaterialListSyncService.class);
        var runtime = mock(ErpKingdeeSyncRuntimeService.class);
        var checkpoints = mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService.class);
        var job = new KingdeeProductionMaterialListSyncJob(sync, runtime);
        org.springframework.test.util.ReflectionTestUtils.setField(job, "checkpointService", checkpoints);
        when(checkpoints.get(91L)).thenReturn(cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO
                .builder().mode("AUTO_UPDATE").build());
        var end = LocalDateTime.of(2026, 12, 27, 0, 0);
        var start = end.minusDays(1);
        when(sync.syncAutomaticWindow(91L, start, end)).thenReturn(
                cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult.success(null, 1, 1, 0, 0));
        when(runtime.executeSync(any(), any())).thenAnswer(invocation -> {
            var command = invocation.<ErpKingdeeSyncCommand>getArgument(0);
            assertEquals(91L, command.getResumeRunId());
            assertEquals(ErpKingdeeSyncTriggerTypeEnum.AUTO, command.getTriggerType());
            var result = invocation.<ErpKingdeeSyncTask>getArgument(1).run(ErpKingdeeSyncContext.builder()
                    .runId(91L).triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                    .windowStart(start).windowEnd(end).build());
            assertEquals(end, result.getWatermarkTime());
            return result;
        });
        job.execute("RESUME_SYNC|91");
        verify(sync).syncAutomaticWindow(91L, start, end);
        verify(sync, never()).syncModifiedBetween(any(), any());
    }
}
