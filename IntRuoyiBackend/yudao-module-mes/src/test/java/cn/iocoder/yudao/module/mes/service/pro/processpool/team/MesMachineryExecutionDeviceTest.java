package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.mes.controller.admin.dv.machinery.MesMachineryExecutionDeviceController;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteFlowConfigServiceImpl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MesMachineryExecutionDeviceTest {
    private JdbcTemplate db;
    private MesTeamLeaderRuntimeConfigService service;
    private MesProRouteFlowConfigServiceImpl routes;

    @BeforeEach
    void init() throws Exception {
        TenantContextHolder.setTenantId(1L);
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000", "sa", "");
        db = new JdbcTemplate(source);
        db.execute("CREATE TABLE mes_dv_machinery(id bigint primary key, tenant_id bigint, code varchar(64), "
                + "name varchar(128), status int, deleted int default 0)");
        String common = "id bigint auto_increment primary key, tenant_id bigint not null, leader_user_id bigint, "
                + "create_time timestamp, update_time timestamp, creator varchar, updater varchar, deleted int default 0, ";
        db.execute("CREATE TABLE mes_pro_process_pool_team_device(" + common
                + "device_code varchar(64), device_name varchar(128), device_status varchar(32), enabled boolean, "
                + "status_changed_at timestamp, unique(tenant_id,leader_user_id,device_code,deleted))");
        db.execute("CREATE TABLE mes_pro_process_pool_team_maintenance_audit(" + common
                + "operator_user_id bigint, action_type varchar, target_type varchar, target_id bigint, result_status varchar, "
                + "change_summary varchar, before_snapshot varchar, after_snapshot varchar, audit_time timestamp)");
        db.update("INSERT INTO mes_dv_machinery VALUES (188,1,'A05219','光固机',2,0),(189,2,'A05219','光固机',2,0)");
        var config = new MybatisConfiguration();
        var plugin = new MybatisPlusInterceptor();
        plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setConfiguration(config);
        factory.setPlugins(plugin);
        factory.setGlobalConfig(new GlobalConfig().setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO)));
        var session = new SqlSessionTemplate(factory.getObject());
        config.addMapper(MesProcessPoolTeamDeviceMapper.class);
        config.addMapper(MesProcessPoolTeamMaintenanceAuditMapper.class);
        var devices = session.getMapper(MesProcessPoolTeamDeviceMapper.class);
        var target = new MesTeamLeaderRuntimeConfigServiceImpl(null, null, null, null, devices, null, null, null,
                null, session.getMapper(MesProcessPoolTeamMaintenanceAuditMapper.class), null, null);
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(source),
                new AnnotationTransactionAttributeSource()));
        service = (MesTeamLeaderRuntimeConfigService) proxy.getProxy();
        routes = new MesProRouteFlowConfigServiceImpl();
        ReflectionTestUtils.setField(routes, "teamDeviceMapper", devices);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
        db.execute("SHUTDOWN");
    }

    @Test
    void fromLedgerToRouteOptionsWithoutDuplicatingOrReassigning() throws Exception {
        var controller = new MesMachineryExecutionDeviceController(service);
        var request = new MesMachineryExecutionDeviceController.LinkRequest(188L, "A05219", "光固机");
        assertEquals("@ss.hasPermission('mes:dv-machinery:update')", controller.getClass()
                .getMethod("link", request.getClass()).getAnnotation(PreAuthorize.class).value());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(51L), null, List.of()));
        assertTrue(routes.getRouteDeviceOptions().isEmpty());
        var result = controller.link(request).getData();
        assertTrue(result.created());
        var second = link(52L);
        assertFalse(second.created());
        assertEquals(result.deviceId(), second.deviceId());
        assertEquals(1, service.listDevices(51L, true).size());
        assertTrue(service.listDevices(52L, true).isEmpty());
        var options = routes.getRouteDeviceOptions();
        assertEquals(1, options.size());
        assertEquals(result.deviceId(), options.get(0).getDeviceId());
        assertEquals("A05219", options.get(0).getDeviceCode());
        assertEquals("光固机", options.get(0).getDeviceName());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_team_maintenance_audit "
                + "WHERE operator_user_id=51 AND tenant_id=1 AND action_type='CREATE_TEAM_DEVICE' AND target_id=?",
                Integer.class, result.deviceId()));
        assertThrows(ServiceException.class, () -> service.createDevice(MesTeamDeviceSaveReqBO.builder()
                .leaderUserId(52L).deviceCode("A05219").deviceName("光固机").deviceStatus("ENABLED").build()));
        TenantContextHolder.setTenantId(2L);
        assertTrue(routes.getRouteDeviceOptions().isEmpty());
        assertThrows(ServiceException.class, () -> link(52L));
        assertTrue(service.linkMachinery(189L, "A05219", "光固机", 52L).created());
    }

    @ParameterizedTest
    @ValueSource(strings = {"status=1", "status=3", "status=null", "deleted=1", "name='已更名'", "code='已换号'"})
    void rejectsIneligibleOrStaleLedger(String change) {
        db.update("UPDATE mes_dv_machinery SET " + change + " WHERE id=188");
        assertThrows(ServiceException.class, () -> link(51L));
        assertEquals(0, countDevices());
    }

    @ParameterizedTest
    @ValueSource(strings = {"enabled=false", "device_status='REPAIRING'", "device_name='不同名称'"})
    void neverRepairsOrOverwritesExistingDevice(String change) {
        link(51L);
        db.update("UPDATE mes_pro_process_pool_team_device SET " + change);
        assertThrows(ServiceException.class, () -> link(52L));
        assertEquals(1, countDevices());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_team_device WHERE " + change, Integer.class));
    }

    @Test
    void rejectsAmbiguousIdentity() {
        link(51L);
        db.update("INSERT INTO mes_pro_process_pool_team_device(tenant_id,leader_user_id,device_code) VALUES(1,52,'A05219')");
        assertThrows(ServiceException.class, () -> link(53L));
        assertEquals(2, countDevices());
    }

    @Test
    void failedAuditRollsBackDevice() {
        db.execute("ALTER TABLE mes_pro_process_pool_team_maintenance_audit ADD CHECK(operator_user_id <> 51)");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> link(51L));
        assertEquals(0, countDevices());
    }

    @Test
    void concurrentOperatorsCreateExactlyOneDevice() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CyclicBarrier(2);
            var results = List.of(51L, 52L).stream().map(actor -> pool.submit(() -> {
                TenantContextHolder.setTenantId(1L);
                try {
                    start.await(5, TimeUnit.SECONDS);
                    return link(actor);
                } finally {
                    TenantContextHolder.clear();
                }
            })).toList();
            var first = results.get(0).get(10, TimeUnit.SECONDS);
            var second = results.get(1).get(10, TimeUnit.SECONDS);
            assertEquals(first.deviceId(), second.deviceId());
            assertNotEquals(first.created(), second.created());
            assertEquals(1, countDevices());
        } finally {
            pool.shutdownNow();
        }
    }

    private MesTeamLeaderRuntimeConfigService.ExecutionDeviceLink link(Long actor) {
        return service.linkMachinery(188L, "A05219", "光固机", actor);
    }

    private int countDevices() {
        return db.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_team_device", Integer.class);
    }
}
