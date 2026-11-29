package cn.iocoder.yudao.module.erp.job.production;

import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionReplenishmentListService;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionReplenishmentListSyncResult;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncContext;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncTask;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KingdeeProductionReplenishmentListSyncJobTest {

    @Test
    void execute_shouldDispatchExplicitFullParameterToFullSync() {
        ErpKingdeeProductionReplenishmentListService replenishmentListService =
                mock(ErpKingdeeProductionReplenishmentListService.class);
        ErpKingdeeSyncRuntimeService runtimeService = mock(ErpKingdeeSyncRuntimeService.class);
        ErpKingdeeProductionReplenishmentListSyncResult result =
                new ErpKingdeeProductionReplenishmentListSyncResult();
        result.addCreated();
        result.addSkipped("FID-OLD");
        when(replenishmentListService.syncCheckpoint(eq(21L), any(LocalDateTime.class), any(LocalDateTime.class), eq(false)))
                .thenReturn(result);
        when(runtimeService.executeSync(any(ErpKingdeeSyncCommand.class), any(ErpKingdeeSyncTask.class)))
                .thenAnswer(invocation -> invocation.<ErpKingdeeSyncTask>getArgument(1).run(
                        ErpKingdeeSyncContext.builder().runId(21L)
                                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_REPLENISHMENT_LIST)
                                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                                .windowStart(invocation.<ErpKingdeeSyncCommand>getArgument(0).getInitialWindowStart())
                                .windowEnd(invocation.<ErpKingdeeSyncCommand>getArgument(0).getWindowEnd())
                                .build()));
        KingdeeProductionReplenishmentListSyncJob job =
                new KingdeeProductionReplenishmentListSyncJob(replenishmentListService, runtimeService);

        String output = job.execute(ErpKingdeeFullSyncHandler.FULL_SYNC_JOB_PARAM);

        assertTrue(output.contains("full sync"));
        verify(replenishmentListService).syncCheckpoint(eq(21L), any(LocalDateTime.class), any(LocalDateTime.class), eq(false));
        org.mockito.ArgumentCaptor<ErpKingdeeSyncCommand> commandCaptor =
                org.mockito.ArgumentCaptor.forClass(ErpKingdeeSyncCommand.class);
        verify(runtimeService).executeSync(commandCaptor.capture(), any(ErpKingdeeSyncTask.class));
        assertTrue(commandCaptor.getValue().isForceInitialWindowStart());
        assertTrue(commandCaptor.getValue().getInitialWindowStart()
                .equals(LocalDateTime.of(1970, 1, 1, 0, 0)));
        verify(replenishmentListService, never()).syncModifiedBetween(any(), any());
    }

    @Test
    void resumeRestoresTheOriginalWindowAndSkipMode() {
        var service = mock(ErpKingdeeProductionReplenishmentListService.class);
        var runtime = mock(ErpKingdeeSyncRuntimeService.class);
        var checkpoints = mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService.class);
        var checkpoint = new cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO();
        checkpoint.setMode("WINDOW_SKIP");
        when(checkpoints.get(21L)).thenReturn(checkpoint);
        var start = LocalDateTime.of(2026, 10, 1, 0, 0);
        var end = start.plusDays(7);
        when(service.syncCheckpoint(21L, start, end, true)).thenReturn(new ErpKingdeeProductionReplenishmentListSyncResult());
        when(runtime.executeSync(any(), any())).thenAnswer(invocation -> {
            ErpKingdeeSyncCommand command = invocation.getArgument(0);
            org.junit.jupiter.api.Assertions.assertEquals(Long.valueOf(21L), command.getResumeRunId());
            return invocation.<ErpKingdeeSyncTask>getArgument(1).run(
                    ErpKingdeeSyncContext.builder().runId(21L).windowStart(start).windowEnd(end).build());
        });
        var job = new KingdeeProductionReplenishmentListSyncJob(service, runtime);
        org.springframework.test.util.ReflectionTestUtils.setField(job, "checkpointService", checkpoints);
        job.execute("RESUME_SYNC|21");
        verify(service).syncCheckpoint(21L, start, end, true);
    }
}
