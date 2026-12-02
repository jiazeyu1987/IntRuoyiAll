package cn.iocoder.yudao.module.system.service.permission;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.TenantCommonMenuMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import javax.sql.DataSource;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Isolated MySQL 8 schema only: applies the actual migration, uses actual MyBatis SQL and transactions. */
@EnabledIfEnvironmentVariable(named="TENANT_COMMON_MYSQL_URL",matches=".+/tenant_common_test.*")
class TenantCommonMenuMysqlTest {
    static AnnotationConfigApplicationContext context;
    static JdbcTemplate db;
    static TenantCommonMenuService service;
    static TenantCommonMenuMapper mapper;
    static PermissionCommandProtocol protocol;

    @BeforeAll static void connect() throws Exception {
        context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("protocol",mock(PermissionCommandProtocol.class));
        context.register(Config.class);
        context.refresh();
        db = new JdbcTemplate(context.getBean(DataSource.class));
        assertEquals("tenant_common_test",db.queryForObject("SELECT DATABASE()",String.class));
        for (String table : List.of("system_tenant_common_menu","system_menu","system_users","system_tenant","system_tenant_package"))
            db.execute("DROP TABLE IF EXISTS " + table);
        db.execute("CREATE TABLE system_menu (id BIGINT PRIMARY KEY,parent_id BIGINT,permission VARCHAR(200),status INT,deleted BIT)");
        db.execute("CREATE TABLE system_users (id BIGINT PRIMARY KEY,tenant_id BIGINT,status INT,deleted BIT)");
        db.execute("CREATE TABLE system_tenant (id BIGINT PRIMARY KEY,package_id BIGINT,status INT,deleted BIT,expire_time DATETIME)");
        db.execute("CREATE TABLE system_tenant_package (id BIGINT PRIMARY KEY,menu_ids JSON,status INT,deleted BIT)");
        db.execute(Files.readString(Path.of("../sql/mysql/20261202_system_tenant_common_menu.sql")));
        mapper=context.getBean(TenantCommonMenuMapper.class);
        service=context.getBean(TenantCommonMenuService.class);
        protocol=context.getBean(PermissionCommandProtocol.class);
    }
    @BeforeEach void seed() {
        for (String table:List.of("system_tenant_common_menu","system_menu","system_users","system_tenant","system_tenant_package"))
            db.update("DELETE FROM "+table);
        db.update("INSERT INTO system_menu VALUES (1200,0,'',0,0),(1207,1200,'',0,0),(1221,1200,'bpm:task:query',0,0)");
        db.update("INSERT INTO system_users VALUES (10,176,0,0),(11,176,0,0),(12,177,0,0)");
        db.update("INSERT INTO system_tenant VALUES (176,1,0,0,DATE_ADD(NOW(), INTERVAL 1 DAY)),(177,1,0,0,DATE_ADD(NOW(), INTERVAL 1 DAY))");
        db.update("INSERT INTO system_tenant_package VALUES (1,JSON_ARRAY(1200,1207,1221),0,0)");
        TenantContextHolder.setTenantId(176L);
        var actor=new LoginUser();actor.setId(10L);actor.setTenantId(176L);actor.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor,null));
        reset(protocol);
        when(protocol.begin(anyString(),eq(176L),anyString(),anyString(),anyMap())).thenReturn(
                new PermissionCommandProtocol.Command(null,"key","reason",false,176L,false));
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }
    @AfterAll static void close() { if(context!=null) context.close(); }

    @Test void everyoneAutomaticallyInheritsButAnotherTenantDoesNot() {
        assertTrue(service.effective(10L).isEmpty());
        service.assign(Set.of(1200L,1207L,1221L),"open","key");
        assertEquals(Set.of(1200L,1207L,1221L),mapper.configured(176L));
        for(long user:List.of(10L,11L)) assertEquals(3,service.effective(user).size());
        assertTrue(service.effective(12L).isEmpty());
        assertTrue(mapper.effective(177L,12L).isEmpty());
        assertTrue(mapper.effective(177L,10L).isEmpty());
    }

    @Test void revokedPackageAndDisabledAncestorStopBackendGrants() {
        service.assign(Set.of(1221L),"open","key");
        assertEquals("bpm:task:query",service.effective(10L).get(0).getPermission());
        db.update("UPDATE system_menu SET status=1 WHERE id=1200");
        assertTrue(service.effective(10L).isEmpty());
        db.update("UPDATE system_menu SET status=0 WHERE id=1200");
        db.update("UPDATE system_tenant_package SET menu_ids=JSON_ARRAY(1221)");
        assertTrue(service.effective(10L).isEmpty());
        db.update("UPDATE system_tenant_package SET menu_ids=JSON_ARRAY(1200)");
        assertTrue(service.effective(10L).isEmpty());
    }

    @Test void disabledUserAndExpiredTenantDoNotInherit() {
        service.assign(Set.of(1221L),"open","key");
        db.update("UPDATE system_users SET status=1 WHERE id=10");
        assertTrue(service.effective(10L).isEmpty());
        assertEquals(1,service.effective(11L).size());
        db.update("UPDATE system_tenant SET expire_time=DATE_SUB(NOW(), INTERVAL 1 DAY) WHERE id=176");
        assertTrue(service.effective(11L).isEmpty());
    }

    @Test void clearAndAuditFailureAreAtomic() {
        service.assign(Set.of(1200L,1207L),"open","key");
        doThrow(new IllegalStateException("audit unavailable")).when(protocol).finish(any(),anyMap(),anyMap());
        assertThrows(IllegalStateException.class,()->service.assign(Set.of(1221L),"replace","key2"));
        assertEquals(Set.of(1200L,1207L),mapper.configured(176L));
        reset(protocol);
        when(protocol.begin(anyString(),eq(176L),anyString(),anyString(),anyMap())).thenReturn(
                new PermissionCommandProtocol.Command(null,"key","reason",false,176L,false));
        service.assign(Set.of(),"clear","key3");
        assertTrue(mapper.configured(176L).isEmpty());
        assertTrue(service.effective(10L).isEmpty());
    }

    @Configuration @EnableTransactionManagement
    @Import(TenantCommonMenuService.class)
    static class Config {
        @Bean DataSource source() {
            return new DriverManagerDataSource(System.getenv("TENANT_COMMON_MYSQL_URL"),"root","");
        }
        @Bean PlatformTransactionManager transactions(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean SqlSessionFactory factory(DataSource ds) throws Exception {
            var config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);
            config.addMapper(TenantCommonMenuMapper.class);
            var plugin=new MybatisPlusInterceptor();
            plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
                public Expression getTenantId() { return new LongValue(TenantContextHolder.getRequiredTenantId()); }
                public boolean ignoreTable(String table) { return !"system_tenant_common_menu".equals(table); }
            }));
            var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);
            factory.setConfiguration(config);factory.setPlugins(plugin);
            return factory.getObject();
        }
        @Bean TenantCommonMenuMapper mapper(SqlSessionFactory factory) {
            return new SqlSessionTemplate(factory).getMapper(TenantCommonMenuMapper.class);
        }
        @Bean ApprovalAuthorityApi authority() {
            var api=mock(ApprovalAuthorityApi.class);
            when(api.lockTenantApprovalAuthority(176L)).thenReturn(new ApprovalAuthorityRevisionDTO(176L,1L));
            return api;
        }
        @Bean MenuService menus() {
            var service=mock(MenuService.class);
            when(service.getMenuListByTenant(any())).thenReturn(List.of(
                new MenuDO().setId(1200L),new MenuDO().setId(1207L),new MenuDO().setId(1221L)));
            when(service.filterDisableMenus(anyList())).thenAnswer(call->call.getArgument(0));
            return service;
        }
    }
}
