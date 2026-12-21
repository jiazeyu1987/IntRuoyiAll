package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.biz.system.logger.dto.OperateLogCreateReqDTO;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesLeaderEntrySettingController;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesLeaderEntrySettingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesLeaderEntrySettingMapper.Setting;
import cn.iocoder.yudao.module.system.service.logger.OperateLogService;
import jakarta.validation.Validation;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesLeaderEntrySettingServiceTest {
    private final MesPackagingLeaderAccess packaging = mock(MesPackagingLeaderAccess.class);
    private final OperateLogService logs = mock(OperateLogService.class);

    @AfterEach void clear() {
        TenantContextHolder.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test void actualMapperKeepsBothRolesAndTenantsIndependentAndAuditsChanges() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:entry-" + java.util.UUID.randomUUID() + ";MODE=MySQL");
        var config = new Configuration(new Environment("entry", new JdbcTransactionFactory(), source));
        config.addMapper(MesLeaderEntrySettingMapper.class);
        try (var session = new SqlSessionFactoryBuilder().build(config).openSession();
             var statement = session.getConnection().createStatement();
             var login = mockStatic(SecurityFrameworkUtils.class)) {
            statement.execute("""
                    CREATE TABLE system_tenant(id BIGINT PRIMARY KEY, deleted INT, updater VARCHAR, update_time TIMESTAMP,
                      production_leader_entry_signature_required BIT NOT NULL DEFAULT 1,
                      packaging_leader_entry_signature_required BIT NOT NULL DEFAULT 1)
                    """);
            statement.execute("INSERT INTO system_tenant(id, deleted) VALUES (7,0),(8,0),(9,1)");
            var service = new MesLeaderEntrySettingService(session.getMapper(MesLeaderEntrySettingMapper.class), packaging, logs);
            var controller = new MesLeaderEntrySettingController(service);
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(42L);
            var request = new MockHttpServletRequest("PUT", "/mes/pro/process-pool/team-leader/production-entry/setting");
            request.addHeader("User-Agent", "unit-test");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            TenantContextHolder.setTenantId(7L);
            assertEquals(new Setting(true, true), controller.get().getCheckedData());
            for (boolean production : new boolean[]{false, true}) {
                assertTrue(controller.update(new MesLeaderEntrySettingController.UpdateRequest(production, !production)).getCheckedData());
                assertEquals(new Setting(production, !production), service.get());
                for (boolean isPackaging : new boolean[]{false, true}) {
                    when(packaging.isPackagingLeader(42L)).thenReturn(isPackaging);
                    var policy = controller.currentPolicy().getCheckedData();
                    assertEquals(isPackaging, policy.packagingLeader());
                    assertEquals(isPackaging ? !production : production, policy.signatureRequired());
                }
            }
            TenantContextHolder.setTenantId(8L);
            assertEquals(new Setting(true, true), service.get());
            TenantContextHolder.setTenantId(9L);
            assertThrows(IllegalStateException.class, service::currentPolicy);
            assertThrows(IllegalStateException.class, () -> service.update(false, false));
            var audit = ArgumentCaptor.forClass(OperateLogCreateReqDTO.class);
            verify(logs, times(2)).createOperateLog(audit.capture());
            assertEquals(7L, audit.getValue().getBizId());
            assertEquals(42L, audit.getValue().getUserId());
            assertTrue(audit.getValue().getAction().contains("生产班长开启，包装组长关闭"));
        }
    }

    @Test void incompleteSettingsAndMissingActorsNeverGrantEntry() {
        var mapper = mock(MesLeaderEntrySettingMapper.class);
        var service = new MesLeaderEntrySettingService(mapper, packaging, logs);
        TenantContextHolder.setTenantId(7L);
        when(mapper.get(7L)).thenReturn(new Setting(null, false), new Setting(false, null), new Setting(false, false));
        assertThrows(IllegalStateException.class, service::currentPolicy);
        assertThrows(IllegalStateException.class, service::currentPolicy);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(null);
            assertThrows(NullPointerException.class, service::currentPolicy);
        }
        verifyNoInteractions(packaging, logs);
    }

    @Test void adminAndWorkbenchPermissionsAreSeparateAndBothSwitchesAreRequired() throws Exception {
        var controller = MesLeaderEntrySettingController.class;
        assertEquals("@ss.hasPermission('infra:config:query')", controller.getMethod("get").getAnnotation(PreAuthorize.class).value());
        assertEquals("@ss.hasPermission('infra:config:update')", controller.getMethod("update",
                MesLeaderEntrySettingController.UpdateRequest.class).getAnnotation(PreAuthorize.class).value());
        assertEquals("@ss.hasPermission('mes:pro-process-pool-team-leader:query')",
                controller.getMethod("currentPolicy").getAnnotation(PreAuthorize.class).value());
        try (var validators = Validation.buildDefaultValidatorFactory()) {
            var validator = validators.getValidator();
            assertEquals(2, validator.validate(new MesLeaderEntrySettingController.UpdateRequest(null, null)).size());
            assertTrue(validator.validate(new MesLeaderEntrySettingController.UpdateRequest(false, false)).isEmpty());
        }
    }
}
