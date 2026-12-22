package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class MesReleaseAffectedStateLockTest {
    @AfterEach void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test void onlyWorkOrderSnapshotsLockProductionTasks() throws SQLException {
        TenantContextHolder.setTenantId(71L);
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        var statement = mock(PreparedStatement.class);
        var metadata = mock(DatabaseMetaData.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getDriverName()).thenReturn("MySQL Connector/J");
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.getConnection()).thenReturn(connection);
        when(statement.getParameterMetaData()).thenReturn(mock(ParameterMetaData.class));
        when(statement.executeQuery()).thenReturn(mock(ResultSet.class));
        var collector = new MesReleaseAffectedStateCollector(source);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));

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
