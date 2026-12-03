package cn.iocoder.yudao.module.system.service.permission;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO;
import cn.iocoder.yudao.module.system.controller.admin.logger.vo.operatelog.OperateLogPageReqVO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMapper;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.system.service.logger.OperateLogServiceImpl;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.util.*;
import java.sql.Connection;
import java.util.function.Consumer;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.*;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Real Spring transactions, permission rows, ordinary log query and receipt SQL; no GxP writer or policy. */
@Import({PermissionServiceImpl.class, PermissionCommandProtocol.class, OperateLogServiceImpl.class, PermissionReceiptPersistenceTest.ProbeConfiguration.class})
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:permission_operate_log;MODE=MYSQL;DATABASE_TO_UPPER=false;NON_KEYWORDS=value;")
class PermissionReceiptPersistenceTest extends BaseDbUnitTest {
    enum Operation { ROLE_MENU, USER_ROLE, DATA_SCOPE }
    @Resource PermissionServiceImpl service;
    @Resource OperateLogServiceImpl logs;
    @Resource javax.sql.DataSource dataSource;
    @Resource RoleMapper roleMapper;
    @MockitoBean RoleService roles;
    @MockitoBean MenuService menus;
    @MockitoBean DeptService departments;
    @MockitoBean AdminUserService users;
    @MockitoBean SystemEntitlementService entitlements;
    @MockitoBean TenantCommonMenuService commonMenuService;
    @MockitoBean TemporaryRoleGrantService temporaryRoles;
    @MockitoBean ApprovalAuthorityApi authority;
    @Resource SqlProbe probe;
    private JdbcTemplate db;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach void fixture() {
        probe.clear();
        db = new JdbcTemplate(dataSource);
        db.execute("CREATE TABLE IF NOT EXISTS system_permission_command_receipt ("
                + "id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, operation_id VARCHAR(96) NOT NULL,"
                + "subject_id VARCHAR(128) NOT NULL, source_key VARBINARY(1024) NOT NULL,"
                + "source_key_sha256 BINARY(32) NOT NULL, source_payload_hash BINARY(32) NOT NULL,"
                + "identity_json VARCHAR(8192) NOT NULL, source_json CLOB NOT NULL,"
                + "operate_log_id BIGINT NULL, result_json VARCHAR(1024) NOT NULL, created_at_utc TIMESTAMP(3) NOT NULL,"
                + "UNIQUE(tenant_id,operation_id,source_key_sha256), UNIQUE(tenant_id,operate_log_id))");
        db.update("DELETE FROM system_permission_command_receipt");
        db.update("INSERT INTO system_tenant(id,name,contact_name,contact_mobile,status,websites,package_id,expire_time,account_count) VALUES(1,'fixture','fixture','123',0,'fixture',1,CURRENT_TIMESTAMP,10)");
        db.update("INSERT INTO system_role(id,name,code,sort,status,type,tenant_id) VALUES(12,'管理者代表','fixture',1,0,2,1)");
        db.update("INSERT INTO system_users(id,username,canonical_username,nickname,tenant_id) VALUES(12,'xujianhai','xujianhai','徐建海',1)");
        login(1L);
        when(authority.lockTenantApprovalAuthority(anyLong())).thenAnswer(i -> new ApprovalAuthorityRevisionDTO(i.getArgument(0), 1L));
        when(temporaryRoles.getActiveRoleIdsByUserId(any(), any())).thenReturn(Set.of());
        when(roles.getRole(12L)).thenAnswer(i -> roleMapper.selectById(12L));
        doAnswer(i -> {
            var role = roleMapper.selectById(12L);
            role.setDataScope(i.getArgument(1)); role.setDataScopeDeptIds(i.getArgument(2));
            assertEquals(1, roleMapper.updateById(role)); return null;
        }).when(roles).updateRoleDataScope(eq(12L), anyInt(), anySet());
    }
    private void login(Long tenant) {
        TenantContextHolder.setTenantId(tenant);
        LoginUser actor = new LoginUser(); actor.setId(1001L); actor.setTenantId(tenant);
        actor.setInfo(Map.of("username", "fixture.admin", LoginUser.INFO_KEY_NICKNAME, "Fixture"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor, null));
    }
    @AfterEach void cleanup() {
        db.execute("ALTER TABLE system_permission_command_receipt DROP CONSTRAINT IF EXISTS reject_receipt");
        db.execute("ALTER TABLE system_operate_log DROP CONSTRAINT IF EXISTS reject_permission_log");
        db.update("DELETE FROM system_permission_command_receipt");
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
    }
    private void invoke(Operation op, String reason, String key) {
        switch (op) {
            case ROLE_MENU -> service.assignRoleMenu(12L, Set.of(2L), reason, key);
            case USER_ROLE -> service.assignUserRole(12L, Set.of(2L), reason, key);
            case DATA_SCOPE -> service.assignRoleDataScope(12L, 2, Set.of(2L), reason, key);
        }
    }
    private long count(String table) { return db.queryForObject("SELECT COUNT(*) FROM " + table, Long.class); }
    private Object business(Operation op) {
        return switch (op) {
            case ROLE_MENU -> db.queryForList("SELECT menu_id FROM system_role_menu WHERE role_id=12");
            case USER_ROLE -> db.queryForList("SELECT role_id FROM system_user_role WHERE user_id=12");
            case DATA_SCOPE -> db.queryForMap("SELECT data_scope,data_scope_dept_ids FROM system_role WHERE id=12");
        };
    }
    @ParameterizedTest @EnumSource(Operation.class)
    void commitsQueryableOrdinaryLogWithoutAuditAndReplaysOnce(Operation op) throws Exception {
        try (var mode = mockStatic(GxpAuditDevelopmentMode.class)) {
            mode.when(GxpAuditDevelopmentMode::disabled).thenThrow(new AssertionError("Permission must not read audit mode"));
            invoke(op, "权限调整", "commit-key");
            invoke(op, "权限调整", "commit-key");
            mode.verifyNoInteractions();
        }
        assertEquals(1, count("system_operate_log"));
        assertEquals(1, count("system_permission_command_receipt"));
        assertEquals(0, count("gxp_audit_event"));
        assertEquals(0, count("gxp_audit_policy_activation"));
        var query = new OperateLogPageReqVO(); query.setType("权限分配"); query.setBizId(12L);
        var page = logs.getOperateLogPage(query);
        assertEquals(1, page.getTotal());
        var log = page.getList().get(0);
        assertTrue(log.getSuccess()); assertEquals(1001L, log.getUserId());
        var detail = json.readTree(log.getExtra());
        assertEquals("权限调整", detail.path("reason").asText());
        assertTrue(detail.has("before")); assertTrue(detail.has("after"));
        assertEquals(log.getId(), db.queryForObject("SELECT operate_log_id FROM system_permission_command_receipt", Long.class));
        var previous = business(op);
        assertThrows(IllegalStateException.class, () -> invoke(op, "different input", "commit-key"));
        assertEquals(previous, business(op)); assertEquals(1, count("system_operate_log"));
    }
    @ParameterizedTest @EnumSource(Operation.class)
    void logFailureRollsBackPermissionChanges(Operation op) {
        var previous = business(op);
        db.execute("ALTER TABLE system_operate_log ADD CONSTRAINT reject_permission_log CHECK (type <> '权限分配')");
        assertThrows(RuntimeException.class, () -> invoke(op, "reason", "log-failure"));
        assertEquals(previous, business(op));
        assertEquals(0, count("system_permission_command_receipt")); assertEquals(0, count("system_operate_log"));
    }
    @ParameterizedTest @EnumSource(Operation.class)
    void receiptFailureRollsBackBothLogAndPermissionChanges(Operation op) {
        var previous = business(op);
        db.execute("ALTER TABLE system_permission_command_receipt ADD CONSTRAINT reject_receipt CHECK (id < 0)");
        assertThrows(RuntimeException.class, () -> invoke(op, "reason", "receipt-failure"));
        assertEquals(previous, business(op));
        assertEquals(0, count("system_permission_command_receipt")); assertEquals(0, count("system_operate_log"));
    }
    @Test void removalIsLoggedWithBeforeAfterAndDelta() throws Exception {
        invoke(Operation.USER_ROLE, "分配", "assign");
        service.assignUserRole(12L, Set.of(), "解除", "remove");
        var query = new OperateLogPageReqVO(); query.setType("权限分配"); query.setAction("解除 1 项");
        var result = logs.getOperateLogPage(query);
        assertEquals(1, result.getTotal());
        var detail = json.readTree(result.getList().get(0).getExtra());
        assertEquals("2", detail.path("removedIds").get(0).asText());
        assertEquals(0, detail.path("after").path("roleIds").size());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM system_user_role WHERE deleted=false", Long.class));
    }
    @Test void largeMenuSnapshotRemainsCompleteAndQueryable() throws Exception {
        Set<Long> ids = new TreeSet<>(); for (long i = 1; i <= 600; i++) ids.add(i);
        service.assignRoleMenu(12L, ids, "完整菜单权限", "large-menu");
        var query = new OperateLogPageReqVO(); query.setType("权限分配");
        var result = logs.getOperateLogPage(query);
        var extra = result.getList().get(0).getExtra();
        assertTrue(extra.length() > 2000);
        assertEquals(600, json.readTree(extra).path("after").path("menuIds").size());
    }
    @Test void otherTenantCannotQueryPermissionLog() {
        invoke(Operation.USER_ROLE, "reason", "tenant-query");
        login(2L);
        var query = new OperateLogPageReqVO(); query.setType("权限分配");
        assertEquals(0, logs.getOperateLogPage(query).getTotal());
    }
    static final class ProbeState {
        int writes;
        int eventAttempts;
        int receiptAttempts;
        Consumer<Connection> atEvent;
        Consumer<Connection> atReceipt;
        RuntimeException eventFailure;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProbeConfiguration {
        @Bean SqlProbe permissionReceiptSqlProbe(com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor plugin) {
            new cn.iocoder.yudao.framework.tenant.config.YudaoTenantAutoConfiguration()
                    .tenantLineInnerInterceptor(new cn.iocoder.yudao.framework.tenant.config.TenantProperties(), plugin);
            return new SqlProbe();
        }
    }

    @Intercepts(@Signature(type = Executor.class, method = "update", args = {MappedStatement.class, Object.class}))
    static class SqlProbe implements Interceptor {
        private final ThreadLocal<ProbeState> active = new ThreadLocal<>();
        ProbeState arm(Consumer<Connection> atEvent, Consumer<Connection> atReceipt, RuntimeException eventFailure) {
            ProbeState state = new ProbeState(); state.atEvent = atEvent;
            state.atReceipt = atReceipt; state.eventFailure = eventFailure;
            active.set(state); return state;
        }
        void clear() { active.remove(); }
        @Override public Object intercept(Invocation invocation) throws Throwable {
            ProbeState state = active.get();
            if (state != null) {
                state.writes++;
                String id = ((MappedStatement) invocation.getArgs()[0]).getId();
                if (id.equals(cn.iocoder.yudao.module.system.dal.mysql.logger.OperateLogMapper.class.getName() + ".insert")) {
                    state.eventAttempts++;
                    if (state.atEvent != null) state.atEvent.accept(((Executor) invocation.getTarget()).getTransaction().getConnection());
                    if (state.eventFailure != null) throw state.eventFailure;
                }
                if (id.equals(cn.iocoder.yudao.module.system.dal.mysql.permission.PermissionCommandReceiptMapper.class.getName() + ".insert")) {
                    state.receiptAttempts++;
                    if (state.atReceipt != null) state.atReceipt.accept(((Executor) invocation.getTarget()).getTransaction().getConnection());
                }
            }
            return invocation.proceed();
        }
    }
}
