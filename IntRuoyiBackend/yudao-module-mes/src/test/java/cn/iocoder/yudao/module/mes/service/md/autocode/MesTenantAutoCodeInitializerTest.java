package cn.iocoder.yudao.module.mes.service.md.autocode;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.tenant.TenantCreatedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class MesTenantAutoCodeInitializerTest {
    private JdbcTemplate jdbc;
    private AnnotationConfigApplicationContext context;
    private TransactionTemplate transaction;

    @Configuration
    @EnableTransactionManagement
    static class TransactionConfiguration { }

    @BeforeEach void setup() {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE system_tenant (id bigint PRIMARY KEY)");
        jdbc.execute("INSERT INTO system_tenant VALUES (186)");
        jdbc.execute("CREATE TABLE mes_md_auto_code_rule (id bigint AUTO_INCREMENT PRIMARY KEY,tenant_id bigint,"
                + "project_id bigint,code varchar(64),name varchar(128),max_length int,padded int,status int,deleted int DEFAULT 0)");
        jdbc.execute("CREATE TABLE mes_md_auto_code_part (tenant_id bigint,rule_id bigint,sort int,type int,length int,"
                + "fix_character varchar(64),serial_start_no int,serial_step int,cycle_flag int)");
        context = new AnnotationConfigApplicationContext();
        context.register(TransactionConfiguration.class);
        context.registerBean(JdbcTemplate.class, () -> jdbc);
        context.registerBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource));
        context.register(MesTenantAutoCodeInitializer.class);
        context.refresh();
        transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        TenantContextHolder.setTenantId(186L);
    }

    @AfterEach void close() {
        TenantContextHolder.clear();
        context.close();
    }

    private void initialize() {
        transaction.executeWithoutResult(status -> context.publishEvent(new TenantCreatedEvent(186L)));
    }

    @Test void newTenantHasCompleteRulesAndCanConstructTaskAndFeedbackNumbers() {
        initialize();
        assertEquals(47, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_rule WHERE tenant_id=186", Integer.class));
        assertEquals(94, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_part WHERE tenant_id=186", Integer.class));
        assertEquals("PT-0001", firstNumber("PRO_TASK_CODE"));
        assertEquals("FB-000001", firstNumber("PRO_FEEDBACK_CODE"));
        assertEquals("WS-000001", firstNumber("MD_WORKSTATION_CODE"));
        assertEquals("SN-000001", firstNumber("WM_SN_CODE"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_rule WHERE project_id IS NOT NULL"
                + " OR code IN ('PRO_ROUTE_CODE','PRO_PROCESS_GX_CODE') OR status<>0 OR padded<>0", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_part WHERE cycle_flag<>0"
                + " OR (type=4 AND (serial_start_no<>1 OR serial_step<>1))", Integer.class));
    }

    private String firstNumber(String code) {
        var parts = jdbc.queryForList("SELECT p.* FROM mes_md_auto_code_part p JOIN mes_md_auto_code_rule r"
                + " ON r.id=p.rule_id AND r.tenant_id=p.tenant_id WHERE r.tenant_id=186 AND r.code=? ORDER BY p.sort", code);
        assertEquals(2, parts.size());
        return parts.get(0).get("FIX_CHARACTER")
                + String.format("%0" + parts.get(1).get("LENGTH") + "d", parts.get(1).get("SERIAL_START_NO"));
    }

    @Test void repeatedInitializationPreservesCustomRulesAndOtherTenant() {
        initialize();
        jdbc.update("UPDATE mes_md_auto_code_part SET fix_character='CUSTOM-' WHERE sort=1 AND rule_id="
                + "(SELECT id FROM mes_md_auto_code_rule WHERE tenant_id=186 AND code='PRO_TASK_CODE')");
        jdbc.update("UPDATE mes_md_auto_code_part SET serial_start_no=777,serial_step=3 WHERE sort=2 AND rule_id="
                + "(SELECT id FROM mes_md_auto_code_rule WHERE tenant_id=186 AND code='PRO_TASK_CODE')");
        jdbc.update("INSERT INTO mes_md_auto_code_rule (tenant_id,code,name) VALUES (1,'PRO_TASK_CODE','Other tenant')");
        var rules = jdbc.queryForList("SELECT * FROM mes_md_auto_code_rule ORDER BY id");
        var parts = jdbc.queryForList("SELECT * FROM mes_md_auto_code_part ORDER BY rule_id,sort");
        initialize();
        assertEquals(rules, jdbc.queryForList("SELECT * FROM mes_md_auto_code_rule ORDER BY id"));
        assertEquals(parts, jdbc.queryForList("SELECT * FROM mes_md_auto_code_part ORDER BY rule_id,sort"));
    }

    @Test void oneRuleFailureRollsBackTenantAndAllRulesThroughActualEventListener() {
        jdbc.execute("ALTER TABLE mes_md_auto_code_rule ADD CONSTRAINT reject_sn CHECK (code<>'WM_SN_CODE')");
        TenantContextHolder.setTenantId(187L);
        assertThrows(RuntimeException.class, () -> transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO system_tenant VALUES (187)");
            context.publishEvent(new TenantCreatedEvent(187L));
        }));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant WHERE id=187", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_rule", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_part", Integer.class));
    }

    @Test void mismatchedTenantCannotInitializeAnotherTenant() {
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(
                status -> context.publishEvent(new TenantCreatedEvent(1L))));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_rule", Integer.class));
    }

    @Test void initializationRequiresTenantCreationTransaction() {
        assertThrows(IllegalTransactionStateException.class, () -> context.publishEvent(new TenantCreatedEvent(186L)));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_rule", Integer.class));
    }

    @Test void duplicateExistingRuleFailsWithoutCreatingRemainingRules() {
        jdbc.update("INSERT INTO mes_md_auto_code_rule (tenant_id,code) VALUES (186,'PRO_TASK_CODE'),(186,'PRO_TASK_CODE')");
        assertThrows(IllegalStateException.class, this::initialize);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_rule", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_md_auto_code_part", Integer.class));
    }

    @Test void catalogCoversCurrentFrontendAndBackendCallers() throws Exception {
        Path root = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (root != null && !Files.isDirectory(root.resolve("IntRuoyiFronted"))) root = root.getParent();
        assertNotNull(root, "Repository root is required for caller coverage");
        Set<String> required = new HashSet<>();
        Pattern frontend = Pattern.compile("generateAutoCode\\(\\s*(?:MesAutoCodeRuleCode\\.(\\w+)|'([^']+)')");
        try (var files = Files.walk(root.resolve("IntRuoyiFronted/src/views/mes"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".vue") || p.toString().endsWith(".ts")).toList()) {
                var matcher = frontend.matcher(Files.readString(file));
                while (matcher.find()) required.add(matcher.group(1) == null ? matcher.group(2) : matcher.group(1));
            }
        }
        Pattern backend = Pattern.compile("generateAutoCode\\(\\s*(?:MesMdAutoCodeRuleCodeEnum\\.(\\w+)|\"([^\"]+)\")");
        try (var files = Files.walk(root.resolve("IntRuoyiBackend/yudao-module-mes/src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                var matcher = backend.matcher(Files.readString(file));
                while (matcher.find()) required.add(matcher.group(1) == null ? matcher.group(2) : matcher.group(1));
            }
        }
        assertFalse(required.isEmpty());
        var codes = MesTenantAutoCodeCatalog.RULES.stream().map(MesTenantAutoCodeCatalog.Rule::code).collect(Collectors.toSet());
        required.removeAll(codes);
        assertTrue(required.isEmpty(), "Missing caller rules: " + required);
        assertEquals(MesTenantAutoCodeCatalog.RULES.size(), codes.size());
        assertEquals(codes.size(), MesTenantAutoCodeCatalog.RULES.stream().map(MesTenantAutoCodeCatalog.Rule::prefix).distinct().count());
    }
}
