package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.dcc.controller.admin.productcatalog.DccProductCatalogDirectoryController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query.DccRegistrationCertificateQueryController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCatalogSelectionService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificatePageQuery;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateQueryServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateDirectoryAccessTest {
    private static final String READ = "dcc:registration-certificate:query-current";
    private static final String PROJECT = "dcc:project-code:query";
    private static final String MANAGER = "dcc_registration_certificate_approver";
    private static final String ADMIN = "dcc_project_code_admin";
    private static final Class<?> QUERY = DccRegistrationCertificateQueryController.class;
    private static final Class<?> EXPORT = DccRegistrationCertificateQueryServiceImpl.class;
    private static final Class<?> EDIT = DccProductCatalogDirectoryController.class;

    private boolean allowed(Class<?> owner, String method, Set<String> roles, Set<String> permissions, Long directory) {
        var security = mock(SecurityFrameworkService.class);
        when(security.hasPermission(anyString())).thenAnswer(call ->
                permissions.contains("*:*:*") || permissions.contains(call.getArgument(0, String.class)));
        when(security.hasAnyRoles(any(String[].class))).thenAnswer(call ->
                Arrays.stream(call.getArguments()).anyMatch(roles::contains));
        var expression = Arrays.stream(owner.getMethods()).filter(m -> m.getName().equals(method))
                .findFirst().orElseThrow().getAnnotation(PreAuthorize.class).value();
        var context = new StandardEvaluationContext();
        context.setBeanResolver((ctx, name) -> {
            assertEquals("ss", name);
            return security;
        });
        context.setVariable("p2", DccRegistrationCertificatePageQuery.builder().directoryId(directory).build());
        return Boolean.TRUE.equals(new SpelExpressionParser().parseExpression(expression).getValue(context));
    }

    @Test void onlyExplicitDirectoryRolesCanReadAndFilterExport() {
        for (String role : List.of(MANAGER, ADMIN, "tenant_admin", "super_admin")) {
            var roles = Set.of(role, "other");
            assertTrue(allowed(QUERY, "getCatalogPage", roles, Set.of(READ), 0L));
            assertTrue(allowed(EXPORT, "getExportRows", roles, Set.of(READ), 23L));
            assertFalse(allowed(QUERY, "getCatalogPage", roles, Set.of(PROJECT), 0L));
            assertFalse(allowed(EXPORT, "getExportRows", roles, Set.of(PROJECT), 0L));
        }
    }

    @Test void wildcardAndProjectQueryDoNotGrantDirectoryOrBreakOrdinaryList() {
        for (String role : List.of("doc_control", "dcc_project_leader",
                "dcc_registration_certificate_upload", "dcc_project_viewer", "REGISTRATION_CERTIFICATE_ADMIN")) {
            var roles = Set.of(role);
            for (var permissions : List.of(Set.of(READ, PROJECT), Set.of("*:*:*"))) {
                assertTrue(allowed(QUERY, "getPage", roles, permissions, null));
                assertFalse(allowed(QUERY, "getCatalogPage", roles, permissions, 0L));
                assertFalse(allowed(EXPORT, "getExportRows", roles, permissions, 0L));
                assertFalse(allowed(EXPORT, "getExportRows", roles, permissions, 17L));
                assertTrue(allowed(EXPORT, "getExportRows", roles, permissions, null));
            }
        }
    }

    @Test void readingDoesNotGrantManagementAndHiddenUsersCannotPreviewOrWrite() {
        for (String method : List.of("create", "update", "order", "impact", "delete")) {
            String action = "dcc:project-code:" + switch (method) {
                case "create", "delete" -> method;
                default -> "update";
            };
            assertFalse(allowed(EDIT, method, Set.of(MANAGER), Set.of(READ, PROJECT), null));
            assertFalse(allowed(EDIT, method, Set.of(MANAGER), Set.of(READ, action), null));
            assertTrue(allowed(EDIT, method, Set.of("tenant_admin"), Set.of("*:*:*"), null));
            assertFalse(allowed(EDIT, method, Set.of("tenant_admin"), Set.of(READ), null));
            assertTrue(allowed(EDIT, method, Set.of(ADMIN), Set.of(READ, PROJECT, action), null));
        }
    }

    @Test void linkedDetailsContainOnlyRequestedActiveProductsFromThisTenant() {
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:registration_directory_access;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("CREATE TABLE dcc_product_catalog_node(tenant_id BIGINT,id BIGINT,parent_id BIGINT,depth INT,name VARCHAR,product_sequence VARCHAR)");
        jdbc.execute("CREATE TABLE dcc_product_catalog(tenant_id BIGINT,id BIGINT,directory_node_id BIGINT,product_code VARCHAR,deleted INT)");
        jdbc.execute("INSERT INTO dcc_product_catalog_node VALUES (1,1,0,1,'来源',null),(1,2,1,2,'一级',null),(1,3,2,3,'二级',null),(1,4,3,4,'产品','01'),(2,4,3,4,'别的租户','02')");
        jdbc.execute("INSERT INTO dcc_product_catalog VALUES (1,7,4,'0007',0),(1,8,4,'0008',0),(1,9,4,'0009',1),(2,7,4,'2007',0)");
        var service = new DccRegistrationCertificateCatalogSelectionService(jdbc);
        var expected = new DccRegistrationCertificateCatalogSelectionService.Detail(7L, "来源", "一级", "二级", "01", "产品", "0007");
        assertEquals(List.of(expected), service.details(1L, List.of(7L,9L,10L)));
        assertTrue(service.details(1L, List.of()).isEmpty());

        jdbc.execute("""
                INSERT INTO dcc_product_catalog_node VALUES
                  (1,5,1,4,'直接挂来源','02'),(1,6,2,4,'无二级','03'),
                  (1,7,1,3,'直挂二级',null),(1,8,7,4,'无一级','04'),
                  (1,9,90,4,'跨租户','05'),(2,90,0,1,'其他来源',null),
                  (1,10,99,4,'断链','06'),(1,11,4,4,'同级父节点','07')
                """);
        jdbc.execute("""
                INSERT INTO dcc_product_catalog VALUES
                  (1,10,5,'0010',0),(1,11,6,'0011',0),(1,12,8,'0012',0),
                  (1,13,9,'0013',0),(1,14,10,'0014',0),(1,15,11,'0015',0)
                """);
        var historical = service.details(1L, List.of(10L, 11L, 12L, 13L, 14L, 15L));
        assertEquals(3, historical.size());
        assertEquals(Set.of(
                new DccRegistrationCertificateCatalogSelectionService.Detail(10L, "来源", null, null, "02", "直接挂来源", "0010"),
                new DccRegistrationCertificateCatalogSelectionService.Detail(11L, "来源", "一级", null, "03", "无二级", "0011"),
                new DccRegistrationCertificateCatalogSelectionService.Detail(12L, "来源", null, "直挂二级", "04", "无一级", "0012")),
                Set.copyOf(historical));
    }
}
