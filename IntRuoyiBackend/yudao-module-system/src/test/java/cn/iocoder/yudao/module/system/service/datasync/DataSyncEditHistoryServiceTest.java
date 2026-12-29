package cn.iocoder.yudao.module.system.service.datasync;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.controller.admin.datasync.DataSyncEditHistoryController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DataSyncEditHistoryServiceTest {

    @Configuration
    @EnableTransactionManagement
    @EnableMethodSecurity
    static class Config {}

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final SecurityFrameworkService permissions = mock(SecurityFrameworkService.class);
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private DataSyncEditHistoryService history;

    @BeforeEach
    void setup() throws Exception {
        var db = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(db);
        String sql = Files.readString(Path.of("../sql/mysql/20261229_erp_data_manual_edit_history.sql"));
        jdbc.execute(sql.substring(sql.indexOf("CREATE TABLE"), sql.indexOf(" ENGINE=")));
        var manager = new DataSourceTransactionManager(db);
        tx = new TransactionTemplate(manager);
        context.registerBean(JdbcTemplate.class, () -> jdbc);
        context.registerBean(DataSourceTransactionManager.class, () -> manager);
        context.registerBean("ss", SecurityFrameworkService.class, () -> permissions);
        context.register(Config.class, DataSyncEditHistoryService.class, DataSyncEditHistoryController.class);
        context.refresh();
        history = context.getBean(DataSyncEditHistoryService.class);
        login(13L);
    }

    private void login(Long tenant) {
        TenantContextHolder.setTenantId(tenant);
        LoginUser user = new LoginUser().setId(9007199254740993L).setTenantId(tenant)
                .setInfo(Map.of(LoginUser.INFO_KEY_NICKNAME, "操作员甲"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
        context.close();
        jdbc.execute("SHUTDOWN");
    }

    @Test
    void storesOnlyChangedFieldsIncludingExactDetailValuesAndNulls() {
        var line = new HashMap<String, Object>();
        line.put("id", 9007199254740995L);
        line.put("actualQuantity", new BigDecimal("123456789012345.012300"));
        line.put("lotNumber", "L-A");
        var updated = new HashMap<>(line);
        updated.put("actualQuantity", BigDecimal.ZERO);
        updated.put("lotNumber", null);
        tx.executeWithoutResult(s -> history.record("pick", "45",
                Map.of("items", List.of(line), "description", "原值", "price", new BigDecimal("1.00")),
                Map.of("items", List.of(updated), "description", "", "price", BigDecimal.ONE)));
        var entry = history.getPage("pick", "45", new PageParam()).getList().get(0);
        assertEquals("9007199254740993", entry.operatorId());
        assertEquals("操作员甲", entry.operatorName());
        assertNotNull(entry.createTime());
        assertEquals(3, entry.changes().size());
        assertTrue(entry.changes().contains(new DataSyncEditHistoryService.Change(null, "description", "原值", "")));
        assertTrue(entry.changes().contains(new DataSyncEditHistoryService.Change(
                "9007199254740995", "actualQuantity", "123456789012345.0123", "0")));
        assertTrue(entry.changes().contains(new DataSyncEditHistoryService.Change(
                "9007199254740995", "lotNumber", "L-A", null)));
    }

    @Test
    void readsNewestFirstScopedToTenantResourceAndBill() {
        tx.executeWithoutResult(s -> {
            history.record("material", "单-001", Map.of("a", 1), Map.of("a", 2));
            history.record("material", "单-001", Map.of("a", 2), Map.of("a", 3));
            history.record("material", "单-002", Map.of("a", 3), Map.of("a", 4));
        });
        var page = new PageParam().setPageSize(1);
        var first = history.getPage("material", "单-001", page);
        assertEquals(2L, first.getTotal());
        assertEquals("3", first.getList().get(0).changes().get(0).after());
        assertEquals("2", history.getPage("material", "单-001", page.setPageNo(2))
                .getList().get(0).changes().get(0).after());
        assertEquals(0L, history.getPage("bom", "单-001", new PageParam()).getTotal());
        login(14L);
        assertEquals(0L, history.getPage("material", "单-001", new PageParam()).getTotal());
        TenantContextHolder.setTenantId(13L);
        assertThrows(AccessDeniedException.class, () -> history.getPage("material", "单-001", page));
    }

    @Test
    void controllerEnforcesPermissionOfRequestedTab() {
        var controller = context.getBean(DataSyncEditHistoryController.class);
        when(permissions.hasPermission("erp:data-bom:operate")).thenReturn(true);
        assertEquals(0L, controller.getPage("bom", "1", new PageParam()).getData().getTotal());
        assertThrows(AccessDeniedException.class, () -> controller.getPage("stock", "1", new PageParam()));
        assertThrows(ServiceException.class, () -> history.permissionFor("other"));
    }

    @Test
    void rejectsDetachedNoOpAndMismatchedEdits() {
        assertThrows(IllegalTransactionStateException.class,
                () -> history.record("stock", "1", Map.of("count", 1), Map.of("count", 2)));
        assertThrows(ServiceException.class, () -> tx.executeWithoutResult(s ->
                history.record("stock", "1", Map.of("count", 1), Map.of("count", 1))));
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s ->
                history.record("pick", "1", Map.of("items", List.of(Map.of("id", 1))),
                        Map.of("items", List.of(Map.of("id", 2))))));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM system_data_sync_edit_history", Integer.class));
    }

    @Test
    void rollsBackBusinessAndAuditTogetherOnEitherFailure() {
        jdbc.execute("CREATE TABLE business (id int PRIMARY KEY)");
        assertThrows(DataAccessException.class, () -> tx.executeWithoutResult(s -> {
            jdbc.update("INSERT INTO business VALUES (1)");
            history.record("inventory", null, Map.of("quantity", 1), Map.of("quantity", 2));
        }));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM business", Integer.class));
        assertThrows(DataAccessException.class, () -> tx.executeWithoutResult(s -> {
            history.record("inventory", "1", Map.of("quantity", 1), Map.of("quantity", 2));
            jdbc.update("INSERT INTO business VALUES (1), (1)");
        }));
        assertEquals(0L, history.getPage("inventory", "1", new PageParam()).getTotal());
    }
}
