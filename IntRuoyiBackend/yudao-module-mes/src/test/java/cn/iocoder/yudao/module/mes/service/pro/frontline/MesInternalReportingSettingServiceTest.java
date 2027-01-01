package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesInternalReportingSettingMapper;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class MesInternalReportingSettingServiceTest {
    @Test
    void defaultsOffAndChangesOnlyTheCurrentTenant() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:internal-" + java.util.UUID.randomUUID() + ";MODE=MySQL");
        var config = new Configuration(new Environment("setting", new JdbcTransactionFactory(), source));
        config.addMapper(MesInternalReportingSettingMapper.class);
        try (var session = new SqlSessionFactoryBuilder().build(config).openSession();
             var statement = session.getConnection().createStatement();
             var login = mockStatic(SecurityFrameworkUtils.class)) {
            statement.execute("""
                    CREATE TABLE system_tenant(id BIGINT PRIMARY KEY, deleted INT, updater VARCHAR, update_time TIMESTAMP,
                      internal_process_reporting_enabled BIT NOT NULL DEFAULT 0)
                    """);
            statement.execute("INSERT INTO system_tenant(id, deleted) VALUES (7,0),(8,0),(9,1)");
            var service = new MesInternalReportingSettingService(session.getMapper(MesInternalReportingSettingMapper.class));
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(42L);
            TenantContextHolder.setTenantId(7L);
            assertFalse(service.isEnabled());
            service.update(true);
            assertTrue(service.isEnabled());
            TenantContextHolder.setTenantId(8L);
            assertFalse(service.isEnabled());
            TenantContextHolder.setTenantId(9L);
            assertThrows(IllegalStateException.class, service::isEnabled);
            assertThrows(IllegalStateException.class, () -> service.update(true));
            TenantContextHolder.setTenantId(7L);
            service.update(false);
            assertFalse(service.isEnabled());
        } finally {
            TenantContextHolder.clear();
        }
    }
}
