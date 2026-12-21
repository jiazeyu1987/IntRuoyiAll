package cn.iocoder.yudao.module.system.controller.admin.user;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class OperationPreferenceControllerTest {
    @Test
    void writesAndResetsAreLimitedToLoginAndVisitTenantAndCurrentAccount() {
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:operation_pref;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("""
                CREATE TABLE system_operation_preference (
                  tenant_id bigint, login_tenant_id bigint, user_id bigint, pref_key varchar(180), pref_value text,
                  primary key(tenant_id,login_tenant_id,user_id,pref_key))
                """);
        OperationPreferenceController api = new OperationPreferenceController(jdbc);
        LoginUser user = new LoginUser();
        user.setTenantId(11L);
        user.setId(1L);
        TenantContextHolder.setTenantId(12L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            api.save(new OperationPreferenceController.Setting("inspection.range", "前"));
            api.save(new OperationPreferenceController.Setting("inspection.range", "后"));
            api.save(new OperationPreferenceController.Setting("config.qaTab", "ranges"));
            assertEquals("后", api.list().getData().get("inspection.range"));
            user.setId(2L);
            assertTrue(api.list().getData().isEmpty());
            api.save(new OperationPreferenceController.Setting("inspection.range", "中"));
            user.setId(1L);
            user.setTenantId(10L);
            assertTrue(api.list().getData().isEmpty());
            user.setTenantId(11L);
            TenantContextHolder.setTenantId(13L);
            assertTrue(api.list().getData().isEmpty());
            TenantContextHolder.setTenantId(12L);
            api.reset("inspection");
            assertEquals(Map.of("config.qaTab", "ranges"), api.list().getData());
            api.save(new OperationPreferenceController.Setting("enabled", "false"));
            api.reset("all");
            assertEquals(Map.of("enabled", "false"), api.list().getData());
            user.setId(2L);
            assertEquals(Map.of("inspection.range", "中"), api.list().getData());
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void invalidKeysAndOversizedSettingsAreRejected() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new OperationPreferenceController.Setting("list.size.a%3Apage", "20")).isEmpty());
            for (String key : new String[]{"inspection.position", "production.order", "leader.orderDetail",
                    "record.traceTab", "config.routeStart", "list.sort.activeOrders", "list.filters.mes.pro.scheduleOrder.main",
                    "list.filters.mes.processPool.teamLeader.activeOrders", "list.filters.mes.pro.route.main.admin-layout-v1"}) {
                assertTrue(validator.validate(new OperationPreferenceController.Setting(key, "test")).isEmpty(), key);
            }
            for (String key : new String[]{"other.user", "inspection.result", "production.quantity", "record.password",
                    "enabled", "list.size.invalid", "list.filters.unlisted"}) {
                assertFalse(validator.validate(new OperationPreferenceController.Setting(key, "abc")).isEmpty(), key);
            }
            assertFalse(validator.validate(new OperationPreferenceController.Setting("inspection.range", "a".repeat(12001))).isEmpty());
        }
    }
}
