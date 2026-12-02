package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncRunDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncWatermarkDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncRunMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncWatermarkMapper;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncRunStatusEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpKingdeeSyncRuntimeServiceImplTest {

    @Mock
    private ErpKingdeeSyncWatermarkMapper watermarkMapper;
    @Mock
    private ErpKingdeeSyncRunMapper runMapper;

    @Mock
    private ErpKingdeeSyncCancellation cancellation;

    @Mock
    private cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock sourceLock;

    private ErpKingdeeSyncRuntimeServiceImpl runtimeService;

    @BeforeEach
    void setUp() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""), ErpKingdeeSyncRunDO.class);
        org.mockito.Mockito.lenient().when(runMapper.update(any(), any())).thenReturn(1);
        runtimeService = new ErpKingdeeSyncRuntimeServiceImpl(
                new ErpKingdeeSyncRuntimeTransactionService(watermarkMapper, runMapper), cancellation, sourceLock);
    }

    @Test
    void pageSyncRunsInsideNotSupportedScopeWithSuspendedCallerTransaction() {
        var dataSource = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:erp_not_supported;DB_CLOSE_DELAY=-1", "sa", "");
        var manager = new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource);
        var outer = new org.springframework.transaction.support.TransactionTemplate(manager);
        var suspended = new org.springframework.transaction.support.TransactionTemplate(manager);
        suspended.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        var command = buildCommand();
        command.setPageTransactions(true);
        command.setTargetCode("MO-001");
        outer.executeWithoutResult(outerStatus -> {
            suspended.executeWithoutResult(status -> {
                org.junit.jupiter.api.Assertions.assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
                org.junit.jupiter.api.Assertions.assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive());
                var result = runtimeService.executeSync(command,
                        context -> ErpKingdeeSyncRunResult.success(null, 1, 0, 0, 0));
                assertEquals(1, result.getCreatedCount());
            });
            org.junit.jupiter.api.Assertions.assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
        });
        org.mockito.Mockito.verifyNoInteractions(watermarkMapper);
    }

    @Test
    void pageSyncStillRejectsAnActualTransactionBeforeLockingOrWriting() {
        var manager = new org.springframework.jdbc.datasource.DataSourceTransactionManager(
                new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:erp_active_tx", "sa", ""));
        var transaction = new org.springframework.transaction.support.TransactionTemplate(manager);
        var command = buildCommand();
        command.setPageTransactions(true);
        transaction.executeWithoutResult(status -> assertThrows(IllegalStateException.class,
                () -> runtimeService.executeSync(command, context -> {
                    org.junit.jupiter.api.Assertions.fail("Must not start sync inside an actual transaction");
                    return null;
                })));
        org.mockito.Mockito.verifyNoInteractions(sourceLock, cancellation, runMapper, watermarkMapper);
    }

    @Test
    void handlerFractionalWatermarkCannotRoundForwardInDatabase() {
        var command = buildCommand();
        var end = LocalDateTime.of(2026, 11, 29, 2, 0, 0, 800_000_000);
        command.setWindowEnd(end);
        var result = runtimeService.executeSync(command,
                context -> ErpKingdeeSyncRunResult.success(end, 0, 0, 0, 0));
        assertEquals(end.withNano(0), result.getWatermarkTime());
        var saved = ArgumentCaptor.forClass(ErpKingdeeSyncWatermarkDO.class);
        verify(watermarkMapper).insert(saved.capture());
        assertEquals(end.withNano(0), saved.getValue().getLastSuccessTime());
    }

    @Test
    void fractionalWindowEndIsTruncatedBeforeQueryAndWatermarkPersistence() {
        var command = buildCommand();
        var end = LocalDateTime.of(2026, 11, 29, 2, 0, 0, 800_000_000);
        command.setWindowEnd(end);
        runtimeService.executeSync(command, context -> {
            assertEquals(end.withNano(0), context.getWindowEnd());
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(), 0, 0, 0, 0);
        });
        var saved = ArgumentCaptor.forClass(ErpKingdeeSyncWatermarkDO.class);
        verify(watermarkMapper).insert(saved.capture());
        assertEquals(end.withNano(0), saved.getValue().getLastSuccessTime());
        var run = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).insert(run.capture());
        assertEquals(end.withNano(0), run.getValue().getWindowEndTime());
    }

    @Test
    void identifiedOrderFailureRecordsContextAndZeroCommittedCountsWithoutAdvancingWatermark() {
        var failure = new ErpKingdeeOrderSyncFailure("PurchaseOrder", "10001", "PO-1", "更新已有订单", 12,
                new IllegalStateException("入库数量不一致"));
        assertSame(failure, assertThrows(ErpKingdeeOrderSyncFailure.class, () -> runtimeService.executeSync(
                buildCommand(), context -> { throw failure; })));
        var update = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).update(update.capture(), any());
        assertEquals(ErpKingdeeSyncRunStatusEnum.FAILED.getStatus(), update.getValue().getStatus());
        assertEquals(0, update.getValue().getCreatedCount());
        assertEquals(0, update.getValue().getUpdatedCount());
        assertEquals(1, update.getValue().getFailedCount());
        org.junit.jupiter.api.Assertions.assertTrue(update.getValue().getFailureMessage().contains("FID=10001, billNo=PO-1"));
        org.junit.jupiter.api.Assertions.assertTrue(update.getValue().getFailureMessage().contains("step=更新已有订单, fetched=12"));
        verify(watermarkMapper, never()).insert(any(ErpKingdeeSyncWatermarkDO.class));
        verify(watermarkMapper, never()).updateById(any(ErpKingdeeSyncWatermarkDO.class));
    }

    @Test
    void targetedSyncPersistsCodeAndFinalCountsWithoutReadingOrAdvancingWatermark() {
        var command = buildCommand();
        command.setTargetCode("881MO104106");
        runtimeService.executeSync(command, context -> {
            assertEquals("881MO104106", context.getTargetCode());
            org.junit.jupiter.api.Assertions.assertNull(context.getWindowStart());
            return ErpKingdeeSyncRunResult.success(null, 1, 2, 0, 0);
        });
        var inserted = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        var updated = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).insert(inserted.capture());
        verify(runMapper).update(updated.capture(), any());
        assertEquals("881MO104106", inserted.getValue().getTargetCode());
        assertNotNull(inserted.getValue().getStartedAt());
        assertEquals(20, updated.getValue().getStatus());
        assertEquals(1, updated.getValue().getCreatedCount());
        assertEquals(2, updated.getValue().getUpdatedCount());
        assertNotNull(updated.getValue().getEndedAt());
        org.mockito.Mockito.verifyNoInteractions(watermarkMapper);
    }

    @Test
    void targetedFailureKeepsTraceAndOriginalExceptionWithNoCommittedCounts() {
        var command = buildCommand();
        command.setTargetCode("881MO104106");
        var failure = new IllegalStateException("ERP连接失败");
        assertSame(failure, assertThrows(IllegalStateException.class, () -> runtimeService.executeSync(
                command, context -> { throw failure; })));
        var inserted = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        var updated = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).insert(inserted.capture());
        verify(runMapper).update(updated.capture(), any());
        assertEquals("881MO104106", inserted.getValue().getTargetCode());
        assertEquals(30, updated.getValue().getStatus());
        // Connection failures do not invent a bad source record or overwrite durable progress.
        org.junit.jupiter.api.Assertions.assertNull(updated.getValue().getFailedCount());
        org.junit.jupiter.api.Assertions.assertNull(updated.getValue().getCreatedCount());
        assertEquals("ERP连接失败", updated.getValue().getFailureMessage());
        assertNotNull(updated.getValue().getEndedAt());
        org.mockito.Mockito.verifyNoInteractions(watermarkMapper);
    }

    @Test
    void targetedSyncRejectsAttemptToAdvanceWatermark() {
        var command = buildCommand();
        command.setTargetCode("881MO104106");
        assertThrows(IllegalStateException.class, () -> runtimeService.executeSync(command,
                context -> ErpKingdeeSyncRunResult.success(LocalDateTime.now(), 1, 0, 0, 0)));
        org.mockito.Mockito.verifyNoInteractions(watermarkMapper);
    }

    @Test
    void executeSync_rejectsWhenSameTypeIsAlreadyRunning() {
        when(runMapper.selectRunningBySyncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType()))
                .thenReturn(new ErpKingdeeSyncRunDO());

        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> runtimeService.executeSync(
                buildCommand(),
                context -> ErpKingdeeSyncRunResult.success(context.getWindowEnd(), 1, 0, 0, 0)));

        assertEquals("Kingdee sync task already running: PRODUCTION_ORDER", exception.getMessage());
        verify(runMapper, never()).insert(any(ErpKingdeeSyncRunDO.class));
        verify(watermarkMapper, never()).insert(any(ErpKingdeeSyncWatermarkDO.class));
    }

    @Test
    void executeSync_advancesWatermarkOnlyAfterSuccess() {
        LocalDateTime previousWatermark = LocalDateTime.of(2026, 6, 12, 1, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 2, 0);
        ErpKingdeeSyncWatermarkDO watermark = new ErpKingdeeSyncWatermarkDO();
        watermark.setId(11L);
        watermark.setSyncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType());
        watermark.setLastSuccessTime(previousWatermark);
        when(watermarkMapper.selectBySyncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType())).thenReturn(watermark);

        ErpKingdeeSyncRunResult result = runtimeService.executeSync(
                buildCommand(windowEnd),
                context -> {
                    assertEquals(previousWatermark, context.getWindowStart());
                    assertEquals(windowEnd, context.getWindowEnd());
                    assertEquals(false, context.isInitialSync());
                    return ErpKingdeeSyncRunResult.success(windowEnd, 2, 3, 1, 0);
                });

        assertEquals(2, result.getCreatedCount());
        assertEquals(3, result.getUpdatedCount());
        ArgumentCaptor<ErpKingdeeSyncRunDO> runInsertCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).insert(runInsertCaptor.capture());
        assertEquals(ErpKingdeeSyncRunStatusEnum.RUNNING.getStatus(), runInsertCaptor.getValue().getStatus());
        assertEquals(previousWatermark, runInsertCaptor.getValue().getWindowStartTime());
        assertEquals(windowEnd, runInsertCaptor.getValue().getWindowEndTime());

        ArgumentCaptor<ErpKingdeeSyncWatermarkDO> watermarkUpdateCaptor =
                ArgumentCaptor.forClass(ErpKingdeeSyncWatermarkDO.class);
        verify(watermarkMapper).updateById(watermarkUpdateCaptor.capture());
        assertEquals(11L, watermarkUpdateCaptor.getValue().getId());
        assertEquals(windowEnd, watermarkUpdateCaptor.getValue().getLastSuccessTime());

        ArgumentCaptor<ErpKingdeeSyncRunDO> runUpdateCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).update(runUpdateCaptor.capture(), any());
        assertEquals(ErpKingdeeSyncRunStatusEnum.SUCCESS.getStatus(), runUpdateCaptor.getValue().getStatus());
        assertEquals(2, runUpdateCaptor.getValue().getCreatedCount());
        assertEquals(3, runUpdateCaptor.getValue().getUpdatedCount());
        assertEquals(1, runUpdateCaptor.getValue().getSkippedCount());
        assertNotNull(runUpdateCaptor.getValue().getEndedAt());
    }

    @Test
    void executeSync_initializesIncrementalWindowWhenWatermarkMissing() {
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 12, 2, 0);
        when(watermarkMapper.selectBySyncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType())).thenReturn(null);

        ErpKingdeeSyncRunResult result = runtimeService.executeSync(
                buildCommand(windowEnd),
                context -> {
                    assertEquals(LocalDateTime.of(1970, 1, 1, 0, 0), context.getWindowStart());
                    assertEquals(windowEnd, context.getWindowEnd());
                    assertEquals(true, context.isInitialSync());
                    return ErpKingdeeSyncRunResult.success(windowEnd, 0, 0, 0, 0);
                });

        assertEquals(0, result.getCreatedCount());
        ArgumentCaptor<ErpKingdeeSyncRunDO> runInsertCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).insert(runInsertCaptor.capture());
        assertEquals(LocalDateTime.of(1970, 1, 1, 0, 0), runInsertCaptor.getValue().getWindowStartTime());
        assertEquals(windowEnd, runInsertCaptor.getValue().getWindowEndTime());

        ArgumentCaptor<ErpKingdeeSyncWatermarkDO> watermarkInsertCaptor =
                ArgumentCaptor.forClass(ErpKingdeeSyncWatermarkDO.class);
        verify(watermarkMapper).insert(watermarkInsertCaptor.capture());
        assertEquals(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType(), watermarkInsertCaptor.getValue().getSyncType());
        assertEquals(windowEnd, watermarkInsertCaptor.getValue().getLastSuccessTime());
    }

    @Test
    void executeSync_usesRequestedInitialWindowWhenWatermarkMissing() {
        LocalDateTime windowStart = LocalDateTime.of(2025, 6, 24, 0, 0);
        LocalDateTime windowEnd = LocalDateTime.of(2026, 6, 24, 9, 30);
        when(watermarkMapper.selectBySyncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType())).thenReturn(null);

        runtimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.MANUAL)
                .initialWindowStart(windowStart)
                .windowEnd(windowEnd)
                .build(), context -> {
            assertEquals(windowStart, context.getWindowStart());
            assertEquals(windowEnd, context.getWindowEnd());
            assertEquals(true, context.isInitialSync());
            return ErpKingdeeSyncRunResult.success(windowEnd, 0, 0, 0, 0);
        });

        ArgumentCaptor<ErpKingdeeSyncRunDO> runInsertCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).insert(runInsertCaptor.capture());
        assertEquals(windowStart, runInsertCaptor.getValue().getWindowStartTime());
        assertEquals(windowEnd, runInsertCaptor.getValue().getWindowEndTime());
    }

    @Test
    void executeSync_recordsFailureAndKeepsWatermark() {
        RuntimeException failure = new RuntimeException("Kingdee API timeout");
        when(watermarkMapper.selectBySyncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType())).thenReturn(null);

        RuntimeException thrown = assertThrows(RuntimeException.class, () -> runtimeService.executeSync(
                buildCommand(),
                context -> {
                    throw failure;
                }));

        assertSame(failure, thrown);
        verify(watermarkMapper, never()).insert(any(ErpKingdeeSyncWatermarkDO.class));
        verify(watermarkMapper, never()).updateById(any(ErpKingdeeSyncWatermarkDO.class));
        ArgumentCaptor<ErpKingdeeSyncRunDO> runUpdateCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).update(runUpdateCaptor.capture(), any());
        assertEquals(ErpKingdeeSyncRunStatusEnum.FAILED.getStatus(), runUpdateCaptor.getValue().getStatus());
        assertEquals("Kingdee API timeout", runUpdateCaptor.getValue().getFailureMessage());
    }

    @Test
    void executeSync_truncatesLongFailureMessageToDatabaseColumnLimit() {
        String longMessage = "金蝶同步失败：".repeat(200);
        when(watermarkMapper.selectBySyncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType())).thenReturn(null);

        assertThrows(RuntimeException.class, () -> runtimeService.executeSync(
                buildCommand(),
                context -> {
                    throw new RuntimeException(longMessage);
                }));

        ArgumentCaptor<ErpKingdeeSyncRunDO> runUpdateCaptor = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).update(runUpdateCaptor.capture(), any());
        assertEquals(ErpKingdeeSyncRunStatusEnum.FAILED.getStatus(), runUpdateCaptor.getValue().getStatus());
        assertEquals(1000, runUpdateCaptor.getValue().getFailureMessage().length());
        assertEquals(longMessage.substring(0, 1000), runUpdateCaptor.getValue().getFailureMessage());
    }

    @Test
    void cancellationNeverAdvancesWatermarkAndReleasesExecutionOwnership() {
        org.mockito.Mockito.doThrow(new java.util.concurrent.CancellationException("stop"))
                .when(cancellation).check(any());
        when(cancellation.isRequested(any())).thenReturn(true);
        assertThrows(java.util.concurrent.CancellationException.class, () -> runtimeService.executeSync(
                buildCommand(), context -> ErpKingdeeSyncRunResult.success(context.getWindowEnd(), 1, 0, 0, 0)));
        verify(watermarkMapper, never()).insert(any(ErpKingdeeSyncWatermarkDO.class));
        verify(watermarkMapper, never()).updateById(any(ErpKingdeeSyncWatermarkDO.class));
        verify(cancellation).unregister(any());
        verify(cancellation).unlock(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER.getType());
    }

    @Test
    void resultContainingFailuresCannotAdvanceWatermarkOrReportSuccess() {
        assertThrows(IllegalStateException.class, () -> runtimeService.executeSync(buildCommand(),
                context -> ErpKingdeeSyncRunResult.success(context.getWindowEnd(), 2, 0, 0, 1)));
        verify(watermarkMapper, never()).insert(any(ErpKingdeeSyncWatermarkDO.class));
        verify(watermarkMapper, never()).updateById(any(ErpKingdeeSyncWatermarkDO.class));
        ArgumentCaptor<ErpKingdeeSyncRunDO> update = ArgumentCaptor.forClass(ErpKingdeeSyncRunDO.class);
        verify(runMapper).update(update.capture(), any());
        assertEquals(ErpKingdeeSyncRunStatusEnum.FAILED.getStatus(), update.getValue().getStatus());
    }
    @Test
    void stopBetweenCancellationCheckAndFinalizeRejectsSuccess() {
        var service = new ErpKingdeeSyncRuntimeTransactionService(watermarkMapper, runMapper);
        when(runMapper.update(any(), any())).thenReturn(0);
        var execution = service.start(buildCommand());
        assertThrows(java.util.concurrent.CancellationException.class, () -> service.complete(execution,
                ErpKingdeeSyncRunResult.success(null, 1, 0, 0, 0)));
    }
    private static ErpKingdeeSyncCommand buildCommand() {
        return buildCommand(LocalDateTime.of(2026, 6, 12, 2, 0));
    }

    private static ErpKingdeeSyncCommand buildCommand(LocalDateTime windowEnd) {
        return ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_ORDER)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .windowEnd(windowEnd)
                .build();
    }

}
