package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTransactionRollbackException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class MesReleaseAffectedStateLockTest {
    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private MesReleaseAffectedStateCollector collector;
    private TransactionTemplate tx;

    @AfterEach void clearTenant() {
        TenantContextHolder.clear();
    }

    @BeforeEach void setUp() throws SQLException {
        TenantContextHolder.setTenantId(71L);
        var source = mock(DataSource.class);
        var metadata = mock(DatabaseMetaData.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getDriverName()).thenReturn("MySQL Connector/J");
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.getConnection()).thenReturn(connection);
        when(statement.getParameterMetaData()).thenReturn(mock(ParameterMetaData.class));
        when(statement.executeQuery()).thenReturn(mock(ResultSet.class));
        collector = new MesReleaseAffectedStateCollector(source);
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
    }

    @Test void marketReleaseLocksOnlyIndividualTaskScopesInFixedOrder() throws SQLException {
        tx.executeWithoutResult(status -> collector.capture(94L, 433L, 101L, 1201479L, false));

        var sql = ArgumentCaptor.forClass(String.class);
        verify(connection, atLeastOnce()).prepareStatement(sql.capture());
        var taskLocks = sql.getAllValues().stream()
                .filter(query -> query.contains(" FROM mes_pro_edhr_work_task "))
                .map(query -> query.substring(query.indexOf(" WHERE "))).toList();
        String scope = " WHERE tenant_id = ? AND deleted = FALSE AND ";
        assertEquals(List.of(
                scope + "batch_execution_id = ? ORDER BY id FOR UPDATE",
                scope + "business_scope_type = 'RELEASE_APPLICATION' AND business_scope_id = ? ORDER BY id FOR UPDATE",
                scope + "business_scope_type = 'RELEASE_TRANSACTION' AND business_scope_id = ? ORDER BY id FOR UPDATE"
        ), taskLocks);
    }

    @Test void priorToBatchCreationNoWorkTaskRangesAreLocked() throws SQLException {
        var before = tx.execute(status -> collector.capture(null, null, null, null, true));
        assertEquals(List.of(), before.get("workTasks"));
        verify(connection, never()).prepareStatement(contains(" FROM mes_pro_edhr_work_task "));
    }

    @Test void releaseDoesNotScanOtherBatchAuditRowsForUpdate() throws SQLException {
        tx.setIsolationLevel(Connection.TRANSACTION_READ_COMMITTED);
        var before = tx.execute(status -> collector.capture(null, null, null, null, true));
        assertEquals(List.of(), before.get("operationAudits"));
        verify(connection, never()).prepareStatement(contains(" FROM mes_pro_edhr_operation_audit_event "));
        var after = tx.execute(status -> collector.capture(94L, 433L, null, null, true));
        assertEquals(List.of(), after.get("operationAudits"));
        verify(connection).prepareStatement("SELECT id FROM mes_pro_edhr_operation_audit_event"
                + " WHERE tenant_id = ? AND deleted = FALSE AND batch_execution_id = ? ORDER BY id");
        verify(connection, never()).prepareStatement(contains(" FROM mes_pro_edhr_operation_audit_event"
                + " WHERE tenant_id = ? AND deleted = FALSE AND batch_execution_id = ? ORDER BY id FOR UPDATE"));
    }

    @Test void auditLockFailureIsReportedAsConflictAndRollsBack() throws SQLException {
        tx.setIsolationLevel(Connection.TRANSACTION_READ_COMMITTED);
        var idStatement = mock(PreparedStatement.class);
        var idRows = mock(ResultSet.class);
        when(connection.prepareStatement(startsWith("SELECT id FROM mes_pro_edhr_operation_audit_event ")))
                .thenReturn(idStatement);
        when(idStatement.executeQuery()).thenReturn(idRows);
        var meta = mock(java.sql.ResultSetMetaData.class);
        when(idRows.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(1);
        when(idRows.next()).thenReturn(true, false);
        when(idRows.getLong(1)).thenReturn(1234L);
        var failedLock = mock(PreparedStatement.class);
        when(connection.prepareStatement(contains(" FROM mes_pro_edhr_operation_audit_event"
                + " WHERE tenant_id = ? AND deleted = FALSE AND batch_execution_id = ? AND id IN (?) ORDER BY id FOR UPDATE")))
                .thenReturn(failedLock);
        var deadlock = new SQLTransactionRollbackException("Deadlock", "40001", 1213);
        when(failedLock.executeQuery()).thenThrow(deadlock);
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> tx.executeWithoutResult(status -> collector.capture(94L, 433L, null, null, true)));
        assertEquals(409, error.getCode());
        assertSame(deadlock, error.getCause().getCause());
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test void taskLockFailureRollsBackWithoutRetryOrPartialAudit() throws SQLException {
        var failedLock = mock(PreparedStatement.class);
        when(connection.prepareStatement(contains(" FROM mes_pro_edhr_work_task "))).thenReturn(failedLock);
        var deadlock = new SQLTransactionRollbackException("Deadlock", "40001", 1213);
        when(failedLock.executeQuery()).thenThrow(deadlock);

        var error = assertThrows(DataAccessException.class, () ->
                tx.executeWithoutResult(status -> collector.capture(94L, 433L, 101L, 1201479L, false)));
        assertSame(deadlock, error.getRootCause());
        verify(failedLock).executeQuery();
        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection, never()).prepareStatement(contains(" FROM mes_pro_work_order "));
    }

    @Test void onlyWorkOrderSnapshotsLockProductionTasks() throws SQLException {

        var pqc = tx.execute(status -> collector.capture(94L, 94L, null, null, false));
        assertEquals(List.of(), pqc.get("workOrders"));
        assertEquals(List.of(), pqc.get("productionTasks"));
        verify(connection, never()).prepareStatement(contains(" FROM mes_pro_work_order "));
        verify(connection, never()).prepareStatement(contains(" FROM mes_pro_task "));
        verify(connection).prepareStatement(contains(" FROM mes_pro_process_pool_active_order_release_application "));

        tx.executeWithoutResult(status -> collector.capture(94L, 94L, 101L, 1201479L, false));
        verify(connection).prepareStatement(contains(" FROM mes_pro_work_order WHERE tenant_id = ? AND deleted = FALSE AND id = ? ORDER BY id FOR UPDATE"));
        verify(connection).prepareStatement(contains(" FROM mes_pro_task WHERE tenant_id = ? AND deleted = FALSE AND work_order_id = ? ORDER BY id FOR UPDATE"));
    }
}
