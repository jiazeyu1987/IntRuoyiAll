package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateQueryMapper.SqlProvider;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificatePageQuery;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateListCombinationSqlTest {
    @Test void indexedArraysBindThroughTheRealSpringRequestBinder() {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addParameter("combinedFilters[certificateType][0]", "CE");
        request.addParameter("combinedFilters[certificateType][1]", "FDA");
        request.addParameter("combinedFilters[customerHeld][0]", "false");
        request.addParameter("combinedFilters[firstApprovalDateStart][0]", "2021-02-03");
        request.addParameter("combinedFilters[firstApprovalDateEnd][0]", "2021-04-05");
        request.addParameter("sortField", "firstApprovalDate");
        request.addParameter("sortOrder", "desc");
        var target = new cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query.vo.DccRegistrationCertificatePageReqVO();
        var binder = new org.springframework.web.bind.ServletRequestDataBinder(target);
        binder.bind(request);
        assertFalse(binder.getBindingResult().hasErrors());
        assertEquals(List.of("CE", "FDA"), target.toQuery().getCombinedFilters().get("certificateType"));
        assertEquals(List.of("false"), target.toQuery().getCombinedFilters().get("customerHeld"));
        assertEquals(List.of("2021-02-03"), target.toQuery().getCombinedFilters().get("firstApprovalDateStart"));
        assertEquals(List.of("2021-04-05"), target.toQuery().getCombinedFilters().get("firstApprovalDateEnd"));
        assertEquals("firstApprovalDate", target.toQuery().getSortField());
        assertEquals("desc", target.toQuery().getSortOrder());
    }

    @Test void combinedCeQuerySurvivesTheActualTenantSqlParser() {
        for (Class<?> entity : List.of(
            cn.iocoder.yudao.module.dcc.dal.dataobject.productcatalog.DccProductCatalogDO.class,
            cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.class,
            cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectProductRelationDO.class,
            cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectProductCreateRequestDO.class,
            cn.iocoder.yudao.module.dcc.dal.dataobject.relation.DccDataRelationDO.class,
            cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO.class,
            cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO.class,
            cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO.class)) {
            com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "combined-list"), entity);
        }
        var handler = new cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor(new cn.iocoder.yudao.framework.tenant.config.TenantProperties());
        var interceptor = new com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor(handler);
        var previous = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId();
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            String sql = sql(DccRegistrationCertificatePageQuery.builder().combinedFilters(Map.of("ceCertificateNo", List.of("CE-2"))).build());
            String rewritten = interceptor.parserSingle(sql, null);
            assertFalse(rewritten.contains("ce.tenant_id"));
            assertTrue(rewritten.contains("cte_max_recursion_depth"));
            assertDoesNotThrow(() -> net.sf.jsqlparser.parser.CCJSqlParserUtil.parse(rewritten));

            var catalog = new XMLLanguageDriver().createSqlSource(new Configuration(), SqlProvider.selectCatalogMatches(), Map.class);
            var query = DccRegistrationCertificatePageQuery.builder().directoryId(0L)
                    .combinedFilters(Map.of("classification", List.of("CE|Class IIa", "FDA|Class II"),
                            "ceCertificateNo", List.of("CE-2"), "catalogProductCode", List.of("0313140101")))
                    .sortField("catalogProductCode").sortOrder("asc").build();
            var catalogSql = catalog.getBoundSql(Map.of("tenantId", 1L, "companyIds", List.of(10L), "query", query))
                    .getSql().replaceAll("\\s+", " ");
            String catalogRewritten = interceptor.parserSingle(catalogSql, null);
            assertTrue(catalogRewritten.contains("product.tenant_id = 1"));
            assertTrue(catalogRewritten.contains("rel.tenant_id = c.tenant_id"));
            assertFalse(catalogRewritten.contains("ce.tenant_id"));
            assertDoesNotThrow(() -> net.sf.jsqlparser.parser.CCJSqlParserUtil.parse(catalogRewritten));
        } finally {
            if (previous == null) cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
            else cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(previous);
        }
    }
    private String sql(DccRegistrationCertificatePageQuery query) {
        var source = new XMLLanguageDriver().createSqlSource(new Configuration(), SqlProvider.selectPage(), Map.class);
        return source.getBoundSql(Map.of("tenantId", 1L, "companyIds", List.of(), "query", query, "limit", 10, "offset", 10)).getSql().replaceAll("\\s+", " ");
    }
    private int expiryOrderStart(String page) {
        int order = page.lastIndexOf(" ORDER BY CASE WHEN ");
        assertTrue(order > page.indexOf(" WHERE c.tenant_id"), "Missing page ORDER BY");
        int rankEnd = page.indexOf(" < ? THEN 1 ELSE 0 END ASC", order);
        assertTrue(rankEnd > order, "Expected expired certificates last");
        String rank = page.substring(order, rankEnd);
        assertTrue(rank.contains("'$.certificateType'"));
        assertTrue(rank.contains("IN ('DOMESTIC', 'CE')"));
        assertTrue(rank.contains("'$.expiryDate'"));
        return order;
    }
    @Test void everySortRanksExpiredLastAndUsesStableTieBreakersBeforePaging() {
        for (String key : SqlProvider.currentExpressions().keySet()) for (String direction : List.of("asc", "desc")) {
            String sql = sql(DccRegistrationCertificatePageQuery.builder().businessDate(LocalDate.of(2026,12,21)).sortField(key).sortOrder(direction).build());
            String tail = sql.substring(expiryOrderStart(sql));
            if ("productName".equals(key)) {
                assertDisplayNameSort(tail, direction, ", c.id ASC, v.id ASC LIMIT ? OFFSET ?");
            } else {
                assertTrue(tail.contains("v.create_time DESC, v.id DESC"), key);
                assertTrue(tail.indexOf("v.id DESC") < tail.indexOf("LIMIT"), key);
            }
            assertFalse(tail.contains("update_time"), key);
        }
    }
    private void assertDisplayNameSort(String tail, String direction, String suffix) {
        int firstLine = tail.lastIndexOf("COALESCE(CASE WHEN ");
        assertTrue(firstLine > 0, tail);
        String sort = tail.substring(firstLine).trim();
        assertTrue(sort.contains("IN ('CE','FDA')"), sort);
        assertTrue(sort.contains("'$.productNameEn'"), sort);
        assertTrue(sort.endsWith("TRIM(s.product_name)) " + direction + suffix), sort);
        assertFalse(tail.contains("v.create_time"), tail);
    }

    @Test void catalogProductNameTiesUseCatalogIdAfterCertificateAndVersion() {
        var source = new XMLLanguageDriver().createSqlSource(new Configuration(), SqlProvider.selectCatalogMatches(), Map.class);
        for (String direction : List.of("asc", "desc")) {
            var query = DccRegistrationCertificatePageQuery.builder().businessDate(LocalDate.of(2026, 12, 21))
                    .sortField("productName").sortOrder(direction).build();
            String sql = source.getBoundSql(Map.of("tenantId", 1L, "companyIds", List.of(), "query", query))
                    .getSql().replaceAll("\\s+", " ");
            assertDisplayNameSort(sql.substring(expiryOrderStart(sql)), direction, ", c.id ASC, v.id ASC, product.id ASC");
        }
    }

    @Test void pairedClassesAndIndependentNumbersBindWithoutJoiningRows() {
        String sql = sql(DccRegistrationCertificatePageQuery.builder().combinedFilters(Map.of(
            "certificateType",List.of("CE","FDA"), "classification",List.of("CE|Class I","FDA|Class I"),
            "ceCertificateNo",List.of("A' OR 1=1"), "kpNumber",List.of("K123"),
            "listingDateStart",List.of("2026-12-21"),"listingDateEnd",List.of("2026-12-21"))).build());
        assertTrue(sql.contains("CONCAT(JSON_UNQUOTE"));
        assertTrue(sql.contains("EXISTS (WITH RECURSIVE ce"));
        assertFalse(sql.contains("JSON_TABLE"));
        assertFalse(sql.contains("A' OR 1=1"));
        assertTrue(sql.contains("END >= CAST(? AS DATE)"), sql);
        assertTrue(sql.contains("END <= CAST(? AS DATE)"), sql);
    }
    @Test void countAndPageUseIdenticalFilters() {
        var query = DccRegistrationCertificatePageQuery.builder().combinedFilters(Map.of("ownerCompanyId",List.of("1","2"),"customerHeld",List.of("false"),
                "classification",List.of("CE|Class Is","FDA|Class II"))).build();
        String page = sql(query);
        var source = new XMLLanguageDriver().createSqlSource(new Configuration(), SqlProvider.countPage(), Map.class);
        String count = source.getBoundSql(Map.of("tenantId",1L,"query",query)).getSql().replaceAll("\\s+"," ");
        assertEquals(page.substring(page.indexOf(" WHERE c.tenant_id"), expiryOrderStart(page)).trim(),
                count.substring(count.indexOf(" WHERE c.tenant_id")).trim());
    }
}
