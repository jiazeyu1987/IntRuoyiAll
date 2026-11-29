package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.module.erp.dal.dataobject.sync.*;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.*;
import cn.iocoder.yudao.module.erp.enums.sync.*;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.LocalDateTime;
import java.util.concurrent.CancellationException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpKingdeeSyncItemTransactionTest {
    EmbeddedDatabase db;
    AnnotationConfigApplicationContext beans;
    JdbcTemplate sql;
    ErpKingdeeSyncItemExecutor executor;
    ErpKingdeeSyncRuntimeService runtime;
    boolean rejectProgress;
    final LocalDateTime end = LocalDateTime.of(2026, 11, 29, 0, 0);

    @BeforeEach void open() {
        db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        sql = new JdbcTemplate(db);
        sql.execute("create table business (code varchar primary key)");
        sql.execute("create table progress (created int, failed int, status int)");
        sql.execute("insert into progress values (0,0,10)");
        sql.execute("create table failures (source varchar, reason varchar)");
        sql.execute("create table watermark (cutoff timestamp)");
        var runs = mock(ErpKingdeeSyncRunMapper.class);
        var marks = mock(ErpKingdeeSyncWatermarkMapper.class);
        var failures = mock(ErpKingdeeSyncFailureMapper.class);
        when(runs.insert(any(ErpKingdeeSyncRunDO.class))).thenAnswer(c -> {
            ((ErpKingdeeSyncRunDO)c.getArgument(0)).setId(1L); return 1;
        });
        when(runs.selectById(1L)).thenAnswer(c -> ErpKingdeeSyncRunDO.builder()
                .id(1L).status(10).syncType("SALE_ORDER").build());
        when(runs.addProgress(anyLong(), anyInt(), anyInt(), anyInt(), anyInt())).thenAnswer(c -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            if (rejectProgress) throw new CancellationException("run ended");
            return sql.update("update progress set created=created+?, failed=failed+?", c.getArgument(1, Integer.class), c.getArgument(4, Integer.class));
        });
        when(runs.update(any(), any())).thenAnswer(c -> {
            ErpKingdeeSyncRunDO row = c.getArgument(0);
            if (row.getCreatedCount() != null) sql.update("update progress set created=?", row.getCreatedCount());
            if (row.getFailedCount() != null) sql.update("update progress set failed=?", row.getFailedCount());
            return sql.update("update progress set status=?", row.getStatus());
        });
        when(failures.insert(any(ErpKingdeeSyncFailureDO.class))).thenAnswer(c -> {
            ErpKingdeeSyncFailureDO row = c.getArgument(0);
            return sql.update("insert into failures values (?,?)", row.getSourceId(), row.getReason());
        });
        when(marks.insert(any(ErpKingdeeSyncWatermarkDO.class))).thenAnswer(c -> {
            ErpKingdeeSyncWatermarkDO row = c.getArgument(0);
            return sql.update("insert into watermark values (?)", row.getLastSuccessTime());
        });
        beans = new AnnotationConfigApplicationContext();
        beans.registerBean(cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceFingerprint.class,
                () -> mock(cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceFingerprint.class));
        beans.registerBean(ErpKingdeeSyncCheckpointService.class,
                () -> mock(ErpKingdeeSyncCheckpointService.class));
        beans.registerBean(cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncCheckpointMapper.class,
                () -> mock(cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncCheckpointMapper.class));
        beans.register(ErpKingdeePagedSyncTransactionTest.Transactions.class);
        beans.registerBean(DataSourceTransactionManager.class, () -> new DataSourceTransactionManager(db));
        beans.registerBean(ErpKingdeeSyncFailureMapper.class, () -> failures);
        beans.registerBean(ErpKingdeeSyncRuntimeTransactionService.class,
                () -> new ErpKingdeeSyncRuntimeTransactionService(marks, runs));
        beans.registerBean(ErpKingdeeSyncItemExecutor.class);
        beans.refresh();
        executor = beans.getBean(ErpKingdeeSyncItemExecutor.class);
        runtime = new ErpKingdeeSyncRuntimeServiceImpl(beans.getBean(ErpKingdeeSyncRuntimeTransactionService.class),
                mock(ErpKingdeeSyncCancellation.class), mock(ErpKingdeeSourceLock.class));
    }
    @AfterEach void close() { ErpKingdeeOrderSyncContext.clear(); beans.close(); db.shutdown(); }
    ErpKingdeeSyncCommand command() {
        return ErpKingdeeSyncCommand.builder().syncType(ErpKingdeeSyncTypeEnum.SALE_ORDER)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).windowEnd(end).pageTransactions(true).build();
    }
    void item(String code, RuntimeException failure) {
        executor.execute(code, code, "write", () -> {
            sql.update("insert into business values (?)", code);
            if (failure != null) throw failure;
            return code;
        }, value -> ErpKingdeeSyncRunResult.success(end, 1, 0, 0, 0));
    }
    int count(String table) { return sql.queryForObject("select count(*) from " + table, Integer.class); }

    @Test void badMiddleEntityRollsBackButNeighborsAndFailureCommitWithoutWatermark() {
        assertThrows(ErpKingdeeSyncPartialFailure.class, () -> runtime.executeSync(command(), context -> {
            item("A", null); item("B", new ErpKingdeeSyncDataException("bad B")); item("C", null);
            return ErpKingdeeSyncRunResult.success(end, 2, 0, 0, 0);
        }));
        assertEquals(java.util.List.of("A", "C"), sql.queryForList("select code from business order by code", String.class));
        assertEquals(2, sql.queryForObject("select created from progress", Integer.class));
        assertEquals(1, sql.queryForObject("select failed from progress", Integer.class));
        assertEquals(30, sql.queryForObject("select status from progress", Integer.class));
        assertEquals("B", sql.queryForObject("select source from failures", String.class));
        assertEquals(0, count("watermark"));
        assertNull(ErpKingdeeOrderSyncContext.getRunId());
    }
    @Test void successKeepsCommittedEntityCountsInsteadOfApproximateTaskTotals() {
        runtime.executeSync(command(), context -> {
            item("A", null);
            item("C", null);
            return ErpKingdeeSyncRunResult.success(end, 999, 0, 0, 0);
        });
        assertEquals(java.util.List.of("A", "C"), sql.queryForList("select code from business order by code", String.class));
        assertEquals(2, sql.queryForObject("select created from progress", Integer.class));
        assertEquals(0, sql.queryForObject("select failed from progress", Integer.class));
        assertEquals(20, sql.queryForObject("select status from progress", Integer.class));
        assertEquals(1, count("watermark"));
        assertEquals(end, sql.queryForObject("select cutoff from watermark", java.sql.Timestamp.class).toLocalDateTime());
        assertEquals(0, count("failures"));
        assertNull(ErpKingdeeOrderSyncContext.getRunId());
    }

    @Test void failedProgressRollsBackBusinessAndStopsBeforeNextEntity() {
        rejectProgress = true;
        assertThrows(CancellationException.class, () -> runtime.executeSync(command(), context -> {
            item("A", null); item("C", null); return ErpKingdeeSyncRunResult.success(end, 2, 0, 0, 0);
        }));
        assertEquals(0, count("business")); assertEquals(0, count("failures")); assertEquals(0, count("watermark"));
    }
    @Test void fatalCauseOverridesDataWrapperAndStopsLoop() {
        for (RuntimeException fatal : java.util.List.of(
                new org.springframework.jdbc.CannotGetJdbcConnectionException("offline"),
                new cn.iocoder.yudao.framework.common.exception.ServiceException(401, "authentication"),
                new CancellationException("cancelled"))) {
            sql.update("delete from business");
            sql.update("update progress set created=0, failed=0, status=10");
            RuntimeException wrapped = new ErpKingdeeSyncDataException("bad record", fatal);
            assertFalse(ErpKingdeeSyncFailures.isRecordFailure(wrapped));
            assertSame(wrapped, assertThrows(RuntimeException.class, () -> runtime.executeSync(command(), context -> {
                item("A", null); item("B", wrapped); item("C", null); return ErpKingdeeSyncRunResult.success(end, 1, 0, 0, 0);
            })));
            assertEquals(java.util.List.of("A"), sql.queryForList("select code from business", String.class));
            assertEquals(1, sql.queryForObject("select created from progress", Integer.class));
            assertEquals(30, sql.queryForObject("select status from progress", Integer.class));
            assertEquals(0, count("failures")); assertEquals(0, count("watermark"));
        }
    }
    @Test void rejectWithoutRunContextFailsExplicitly() {
        assertThrows(IllegalStateException.class, () -> executor.rejectRead("B", "B", "read",
                new ErpKingdeeSyncDataException("bad B")));
        assertEquals(0, count("failures"));
    }
}
