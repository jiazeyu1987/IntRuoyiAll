package cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder;

import org.junit.jupiter.api.Test;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.session.Configuration;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListPageReqVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class MesKingdeeProductionMaterialListMapperXmlTest {

    private static final Path MAPPER_XML = Path.of("src", "main", "resources", "mapper", "pro", "workorder",
            "MesKingdeeProductionMaterialListMapper.xml");

    @Test
    void groupPage_shouldAggregateOrderSummariesOnceAndKeepTenantScope() throws IOException {
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"WO-A、WO-Z\"}]");
        BoundSql bound = groupSql(request, MesKingdeeProductionMaterialListMapper.groupFilters(request));
        String sql = bound.getSql();
        assertEquals(1, occurrences(sql, "JSON_ARRAYAGG"), sql);
        assertTrue(sql.contains("PARTITION BY i.source_bill_no, i.tenant_id"), sql);
        assertTrue(sql.contains("MIN(first_line.id)"), sql);
        assertTrue(sql.contains("ordered.position_in_bill = 1"), sql);
        assertTrue(sql.contains("CONCAT(CHAR(34), ', ', CHAR(34)), '、'"), sql);
        assertTrue(sql.replaceAll("\\s+", " ").contains("order_summaries.production_order_summary AS productionOrderSummary"), sql);
        assertFalse(sql.contains("NOT EXISTS"), sql);
        assertFalse(sql.contains("i.source_bill_no=summary.source_bill_no"), sql);
        assertFalse(sql.contains("summary.production_order_summary"), sql);
        String scoped = tenantInterceptor().parserSingle(sql, null);
        for (String alias : new String[]{"base", "i", "first_line"}) {
            assertTrue(scoped.contains(alias + ".tenant_id = 186"), scoped);
        }
        Files.createDirectories(Path.of("target", "erp-material-query"));
        Files.writeString(Path.of("target", "erp-material-query", "default.sql"), scoped, StandardCharsets.UTF_8);
    }

    @Test
    void groupPage_exactCodeAndSummaryColumnFilter_shouldRenderTogether() throws IOException {
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        request.setSyncCode("881PPBOM00000440");
        request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"881MO099824、WO-Z\"}]");
        BoundSql bound = groupSql(request, MesKingdeeProductionMaterialListMapper.groupFilters(request));
        assertEquals(3, bound.getParameterMappings().size());
        assertTrue(bound.getSql().contains("base.source_bill_no = ?"));
        assertTrue(bound.getSql().contains("first_line.source_bill_no = ?"));
        assertFalse(bound.getSql().contains("summary.production_order_summary"));
        assertEquals(1, occurrences(bound.getSql(), "JSON_ARRAYAGG"), bound.getSql());
        assertTrue(bound.getSql().contains("CONCAT(COALESCE(order_summaries.production_order_summary, ''), ' ', COALESCE(order_summaries.production_order_summary, '无'), ' ', summary.production_order_count)"));
        String scoped = tenantInterceptor().parserSingle(bound.getSql(), null);
        assertTrue(scoped.replaceAll("\\s+", "").contains("JSON_ARRAYAGG(i.production_order_no)"), scoped);
        Files.createDirectories(Path.of("target", "erp-material-query"));
        Files.writeString(Path.of("target", "erp-material-query", "filtered.sql"), scoped, StandardCharsets.UTF_8);
    }

    @Test
    void defaultPageAndOrderFragment_shouldAvoidAllSummaryWindowsAndRedundantBillMatching() throws IOException {
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        String defaultSql = groupSql(request, MesKingdeeProductionMaterialListMapper.groupFilters(request)).getSql();
        assertFalse(defaultSql.contains("JSON_ARRAYAGG"), defaultSql);
        assertFalse(defaultSql.contains("EXISTS"), defaultSql);
        assertFalse(defaultSql.contains("matched_bills"), defaultSql);
        assertFalse(defaultSql.contains("order_summaries"), defaultSql);
        request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"881MO103610\"}]");
        var filters = MesKingdeeProductionMaterialListMapper.groupFilters(request);
        assertFalse(MesKingdeeProductionMaterialListMapper.filtersProductionOrderSummary(filters));
        var bound = groupSql(request, filters);
        String sql = tenantInterceptor().parserSingle(bound.getSql(), null);
        assertFalse(sql.contains("JSON_ARRAYAGG"), sql);
        assertTrue(sql.contains("SELECT DISTINCT candidate_bill.tenant_id, candidate_bill.source_bill_no"), sql);
        assertTrue(sql.contains("order_candidates INNER JOIN mes_kingdee_production_material_list base"), sql);
        assertTrue(sql.contains("candidate_bill.tenant_id = 186"), sql);
        assertTrue(sql.contains("HAVING"), sql);
        assertTrue(sql.contains("MAX(CASE WHEN LOWER(base.production_order_no) LIKE ? THEN 1 ELSE 0 END) = 1"), sql);
        assertFalse(sql.contains("COUNT(DISTINCT"), sql);
        assertTrue(sql.contains("COUNT(*) OVER () AS matchedBillCount"), sql);
        assertEquals(2, bound.getParameterMappings().size());
        for (String statement : List.of("selectGroupCount", "selectGroupPage")) {
            var parameters = Map.of("reqVO", request, "ew", filters,
                    "billFilters", MesKingdeeProductionMaterialListMapper.groupBillFilters(request));
            String scoped = tenantInterceptor().parserSingle(mapperSql(statement, parameters).getSql(), null);
            assertFalse(scoped.contains("JSON_ARRAYAGG"), scoped);
            if (statement.equals("selectGroupCount")) {
                assertFalse(scoped.contains("production_order_count"), scoped);
                assertFalse(scoped.contains("MAX(base.source_modify_time)"), scoped);
            }
        }
    }

    @Test
    void groupPage_countShouldKeepSummaryFiltersAndRemoveUnusedSummaryJoin() throws IOException {
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        var pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        String unfiltered = tenantInterceptor().parserSingle(groupSql(request, new QueryWrapper<>()).getSql(), null);
        String plainCount = pagination.autoCountSql(new Page<>(1, 20), unfiltered);
        assertFalse(plainCount.contains("JSON_ARRAYAGG"), plainCount);
        assertTrue(plainCount.contains("GROUP BY base.source_bill_no, base.tenant_id"), plainCount);

        request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"WO-A、WO-Z\"}]");
        String filtered = tenantInterceptor().parserSingle(groupSql(request,
                MesKingdeeProductionMaterialListMapper.groupFilters(request)).getSql(), null);
        String filteredCount = pagination.autoCountSql(new Page<>(1, 20), filtered);
        assertEquals(1, occurrences(filteredCount, "JSON_ARRAYAGG"), filteredCount);
        assertTrue(filteredCount.contains("order_summaries.production_order_summary"), filteredCount);
        assertTrue(filteredCount.contains("LIKE ? ESCAPE '!'"), filteredCount);
        assertFalse(filteredCount.contains("earlier.id"), filteredCount);
    }

    private static int occurrences(String sql, String expression) {
        return (sql.length() - sql.replace(expression, "").length()) / expression.length();
    }

    @Test
    void groupPage_shouldKeepWholeBillTotalsSummaryCountAndPagesWithinTenant() throws Exception {
        try (var fixture = new GroupFixture()) {
            fixture.insert(1, 186, "BILL-A", "WO-Z", "P-Z", "A-Z", 0, 12);
            fixture.insert(2, 186, "BILL-A", "WO-A", "P-A", "A-A", 0, 11);
            fixture.insert(3, 186, "BILL-A", "WO-A", "P-A", "A-A2", 0, 10);
            fixture.insert(4, 186, "BILL-A", "", "P-E", "A-EMPTY", 0, 10);
            fixture.insert(5, 186, "BILL-A", null, "P-N", "A-NULL", 0, 10);
            fixture.insert(6, 186, "BILL-A", "WO-DELETED", "P-D", "A-DELETED", 1, 23);
            fixture.insert(7, 999, "BILL-A", "WO-SECRET", "P-S", "A-SECRET", 0, 23);
            fixture.insert(8, 186, "BILL-B", "WO-B", "P-B", "B-1", 0, 11);
            fixture.insert(9, 186, "BILL-EMPTY", "", "P-E", "E-1", 0, 10);
            fixture.insert(10, 186, "BILL-EMPTY", null, "P-E", "E-2", 0, 10);
            fixture.insert(11, 999, "BILL-FOREIGN", "WO-FOREIGN", "P-F", "F-1", 0, 23);

            var request = new MesKingdeeProductionMaterialListPageReqVO();
            var first = fixture.page(request, 1, 1);
            assertEquals(3, first.total());
            assertEquals(List.of(new GroupRow("BILL-A", 5, 2, "WO-A、WO-Z")), first.rows());
            var second = fixture.page(request, 2, 1);
            assertEquals(3, second.total());
            assertEquals("BILL-B", second.rows().get(0).bill());

            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"WO-A、WO-Z\"}]");
            assertEquals(new GroupPage(1, first.rows()), fixture.page(request, 1, 20));
            request.setSyncCode("BILL-A");
            assertEquals(new GroupPage(1, first.rows()), fixture.page(request, 1, 20));
            request.setSyncCode(null);
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"eq\",\"value\":\"WO-A\"}]");
            assertEquals(0, fixture.page(request, 1, 20).total(), "汇总列仍按完整显示文本比较，不能改成单个订单相等");
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"eq\",\"value\":\"WO-A、WO-Z WO-A、WO-Z 2\"}]");
            assertEquals(new GroupPage(1, first.rows()), fixture.page(request, 1, 20));
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"无 0\"}]");
            assertEquals(new GroupPage(1, List.of(new GroupRow("BILL-EMPTY", 2, 0, null))),
                    fixture.page(request, 1, 20));
        }
    }

    @Test
    void groupPage_shouldKeepLegacySameRowMatchingAndIndependentCollectionFilters() throws Exception {
        try (var fixture = new GroupFixture()) {
            fixture.insert(1, 186, "BILL-A", "WO-A", "P-A", "CHILD-A", 0, 12);
            fixture.insert(2, 186, "BILL-A", "WO-Z", "P-Z", "CHILD-Z", 0, 11);
            fixture.insert(3, 999, "BILL-A", "WO-A", "P-A", "CHILD-Z", 0, 12);
            var request = new MesKingdeeProductionMaterialListPageReqVO();
            request.setChildMaterialCode("CHILD-Z");
            var wholeBill = new GroupPage(1, List.of(new GroupRow("BILL-A", 2, 2, "WO-A、WO-Z")));
            assertEquals(wholeBill, fixture.page(request, 1, 20));
            request.setProductionOrderNo("WO-A");
            assertEquals(0, fixture.page(request, 1, 20).total(), "旧查询条件必须仍在同一条明细上同时命中");
            request.setProductionOrderNo(null);
            request.setChildMaterialCode(null);
            request.setListFilters("[{\"key\":\"productCode\",\"operator\":\"eq\",\"value\":\"P-A\"},"
                    + "{\"key\":\"childMaterialCode\",\"operator\":\"in\",\"value\":[\"CHILD-Z\"]}]");
            assertEquals(wholeBill, fixture.page(request, 1, 20));
        }
    }

    @Test
    void groupPage_shouldKeepLongSummariesAndEscapeContainsWildcards() throws Exception {
        try (var fixture = new GroupFixture()) {
            for (int index = 0; index < 180; index++) {
                fixture.insert(index + 1, 186, "BILL-LONG", "ORDER-" + String.format("%04d", index),
                        "P", "CHILD-" + index, 0, 12);
            }
            fixture.insert(1000, 186, "BILL-LITERAL", "ORDER%_!", "P", "LITERAL", 0, 11);
            fixture.insert(1001, 186, "BILL-OTHER", "ORDER-OTHER", "P", "OTHER", 0, 10);
            var request = new MesKingdeeProductionMaterialListPageReqVO();
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"ORDER-0179\"}]");
            var result = fixture.page(request, 1, 20);
            assertEquals(1, result.total());
            var row = result.rows().get(0);
            assertEquals(180, row.lineCount());
            assertEquals(180, row.orderCount());
            assertTrue(row.summary().length() > 1024);
            assertTrue(row.summary().endsWith("ORDER-0179"));
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"%_!\"}]");
            assertEquals(new GroupPage(1, List.of(new GroupRow("BILL-LITERAL", 1, 1, "ORDER%_!"))),
                    fixture.page(request, 1, 20));
        }
    }

    @Test
    void orderFragments_shouldMatchDifferentOrdersAndPreserveNumericAndSeparatorSemantics() throws Exception {
        try (var fixture = new GroupFixture()) {
            fixture.insert(1, 186, "BILL-A", "881MO103610", "P", "A1", 0, 12);
            fixture.insert(2, 186, "BILL-A", "WO-Z", "P", "A2", 0, 11);
            fixture.insert(3, 186, "BILL-B", "881MO103610", "P", "B1", 0, 10);
            fixture.insert(4, 999, "BILL-B", "WO-Z", "P", "FOREIGN", 0, 11);
            fixture.insert(5, 186, "BILL-B", "WO-Z", "P", "DELETED", 1, 11);
            var request = new MesKingdeeProductionMaterialListPageReqVO();
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"881mo103610\"},"
                    + "{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"WO-Z\"}]");
            var expected = new GroupPage(1, List.of(new GroupRow("BILL-A", 2, 2, "881MO103610、WO-Z")));
            assertEquals(expected, fixture.page(request, 1, 20));
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"881MO103610\"},"
                    + "{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\" 2\"}]");
            assertEquals(expected, fixture.page(request, 1, 20));
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"2\"}]");
            assertEquals(expected, fixture.page(request, 1, 20), "纯数字必须保留摘要尾部订单计数的匹配");
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"610、WO\"}]");
            assertEquals(expected, fixture.page(request, 1, 20), "含分隔符的跨订单匹配必须保留完整摘要");
        }
    }

    @Test
    void groupFilters_shouldRejectMalformedFiltersAndUnsupportedOperatorsBeforeQuery() {
        for (String invalid : List.of("{}", "null", "[{}]", "[] []",
                "[{\"key\":\"productionOrderSummary\",\"operator\":\"notContains\",\"value\":\"WO-A\"}]",
                "[{\"key\":\"unknown\",\"operator\":\"contains\",\"value\":\"WO-A\"}]")) {
            var request = new MesKingdeeProductionMaterialListPageReqVO();
            request.setListFilters(invalid);
            org.junit.jupiter.api.Assertions.assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> MesKingdeeProductionMaterialListMapper.groupQueryFilters(request), invalid);
        }
    }

    @Test
    void candidateBillMatch_shouldRecheckActiveRowsAndKeepOutOfRangeTotal() throws Exception {
        try (var fixture = new GroupFixture()) {
            fixture.insert(1, 186, "BILL-YES", "881MO103610", "P", "A", 0, 12);
            fixture.insert(2, 186, "BILL-YES", "OTHER", "P", "B", 0, 11);
            fixture.insert(3, 186, "BILL-DELETED-MATCH", "881MO103610", "P", "C", 1, 12);
            fixture.insert(4, 186, "BILL-DELETED-MATCH", "OTHER", "P", "D", 0, 12);
            fixture.insert(5, 999, "BILL-FOREIGN", "881MO103610", "P", "E", 0, 12);
            var request = new MesKingdeeProductionMaterialListPageReqVO();
            request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"881MO103610\"}]");
            var result = fixture.page(request, 1, 20);
            assertEquals(1, result.total());
            assertEquals("BILL-YES", result.rows().get(0).bill());
            assertEquals(2, result.rows().get(0).lineCount());
            assertEquals(new GroupPage(1, List.of()), fixture.page(request, 2, 20));
            request.setListFilters(null);
            assertEquals(new GroupPage(2, List.of()), fixture.page(request, 3, 20));
        }
    }

    private record GroupRow(String bill, long lineCount, long orderCount, String summary) { }
    private record GroupPage(long total, List<GroupRow> rows) { }

    /**
     * H2 emits compact JSON and limits CAST AS CHAR to one character. These two
     * test-only adaptations bridge string formatting, while all joins, windows,
     * filters, tenant predicates and the production pagination count stay intact.
     * MySQL's original JSON conversion is also asserted in the rendered SQL tests.
     */
    public static String unquoteH2Summary(String value) throws Exception {
        if (value == null) return null;
        var parts = new ObjectMapper().readTree("[" + value + "]");
        var strings = new ArrayList<String>();
        parts.forEach(part -> strings.add(part.asText()));
        return String.join("、", strings);
    }

    private static final class GroupFixture implements AutoCloseable {
        private final Connection connection;

        GroupFixture() throws Exception {
            connection = DriverManager.getConnection("jdbc:h2:mem:material_group_" + java.util.UUID.randomUUID()
                    + ";MODE=MySQL;DATABASE_TO_UPPER=false", "sa", "");
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE ALIAS JSON_UNQUOTE FOR '" + MesKingdeeProductionMaterialListMapperXmlTest.class.getName()
                        + ".unquoteH2Summary'");
                statement.execute("""
                        CREATE TABLE mes_kingdee_production_material_list (
                            id BIGINT PRIMARY KEY, tenant_id BIGINT, source_bill_no VARCHAR(64), deleted INT,
                            production_order_no VARCHAR(64), product_code VARCHAR(64), child_material_code VARCHAR(64),
                            child_material_name VARCHAR(64), source_modify_time TIMESTAMP, last_sync_time TIMESTAMP,
                            source_form_id VARCHAR(64), create_time TIMESTAMP)
                        """);
            }
        }

        void insert(long id, long tenant, String bill, String order, String product, String child, int deleted,
                    int hour) throws Exception {
            try (var statement = connection.prepareStatement("INSERT INTO mes_kingdee_production_material_list VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PRD_PPBOM', NULL)")) {
                statement.setLong(1, id);
                statement.setLong(2, tenant);
                statement.setString(3, bill);
                statement.setInt(4, deleted);
                statement.setString(5, order);
                statement.setString(6, product);
                statement.setString(7, child);
                statement.setString(8, child);
                var time = java.time.LocalDateTime.of(2026, 12, 27, hour, 0);
                statement.setObject(9, time);
                statement.setObject(10, time.plusMinutes(1));
                statement.executeUpdate();
            }
        }

        GroupPage page(MesKingdeeProductionMaterialListPageReqVO request, int page, int size) throws Exception {
            var filters = MesKingdeeProductionMaterialListMapper.groupFilters(request);
            var parameters = Map.of("reqVO", request, "ew", filters,
                    "billFilters", MesKingdeeProductionMaterialListMapper.groupBillFilters(request));
            var bound = mapperSql("selectGroupPage", parameters);
            String sql = tenantInterceptor().parserSingle(bound.getSql(), null)
                    .replaceAll("(?i)AS CHAR\\)", "AS VARCHAR)");
            var countBound = mapperSql("selectGroupCount", parameters);
            String countSql = tenantInterceptor().parserSingle(countBound.getSql(), null)
                    .replaceAll("(?i)AS CHAR\\)", "AS VARCHAR)");
            long total = 0;
            var rows = new ArrayList<GroupRow>();
            try (var statement = prepare(sql + " LIMIT " + size + " OFFSET " + (page - 1) * size, bound, parameters);
                 var result = statement.executeQuery()) {
                while (result.next()) {
                    total = result.getLong("matchedBillCount");
                    rows.add(new GroupRow(result.getString("sourceBillNo"), result.getLong("lineCount"),
                            result.getLong("productionOrderCount"), result.getString("productionOrderSummary")));
                }
            }
            if (rows.isEmpty() && page > 1) {
                try (var statement = prepare(countSql, countBound, parameters); var result = statement.executeQuery()) {
                    result.next();
                    total = result.getLong(1);
                }
            }
            if (!MesKingdeeProductionMaterialListMapper.filtersProductionOrderSummary(filters) && !rows.isEmpty()) {
                var summaryParameters = Map.of("sourceBillNos", rows.stream().map(GroupRow::bill).toList());
                var summaryBound = mapperSql("selectGroupProductionOrders", summaryParameters);
                String summarySql = tenantInterceptor().parserSingle(summaryBound.getSql(), null);
                assertFalse(summarySql.contains("JSON_ARRAYAGG"), summarySql);
                assertTrue(summarySql.contains("first_line.source_bill_no IN"), summarySql);
                var summaries = new java.util.HashMap<String, java.util.StringJoiner>();
                var orderCounts = new java.util.HashMap<String, Long>();
                try (var statement = prepare(summarySql, summaryBound, summaryParameters);
                     var result = statement.executeQuery()) {
                    while (result.next()) {
                        summaries.computeIfAbsent(result.getString(1), ignored -> new java.util.StringJoiner("、"))
                                .add(result.getString(2));
                        orderCounts.merge(result.getString(1), 1L, Long::sum);
                    }
                }
                rows.replaceAll(row -> new GroupRow(row.bill(), row.lineCount(), orderCounts.getOrDefault(row.bill(), 0L),
                        summaries.containsKey(row.bill()) ? summaries.get(row.bill()).toString() : null));
            }
            return new GroupPage(total, rows);
        }

        private PreparedStatement prepare(String sql, BoundSql bound, Map<String, ?> parameters) throws Exception {
            var statement = connection.prepareStatement(sql);
            var values = new Configuration().newMetaObject(parameters);
            int index = 1;
            for (var parameter : bound.getParameterMappings()) {
                String property = parameter.getProperty();
                statement.setObject(index++, bound.hasAdditionalParameter(property)
                        ? bound.getAdditionalParameter(property) : values.getValue(property));
            }
            return statement;
        }

        @Override
        public void close() throws Exception {
            connection.close();
        }
    }

    private static BoundSql groupSql(MesKingdeeProductionMaterialListPageReqVO request,
                                     QueryWrapper<Object> filters) throws IOException {
        return mapperSql("selectGroupPage", Map.of("reqVO", request, "ew", filters,
                "billFilters", MesKingdeeProductionMaterialListMapper.groupBillFilters(request)));
    }

    private static BoundSql mapperSql(String statement, Map<String, ?> parameters) throws IOException {
        Configuration configuration = new Configuration();
        try (var input = Files.newInputStream(MAPPER_XML)) {
            new XMLMapperBuilder(input, configuration, MAPPER_XML.toString(), configuration.getSqlFragments()).parse();
        }
        return configuration.getMappedStatement(MesKingdeeProductionMaterialListMapper.class.getName()
                + "." + statement).getBoundSql(parameters);
    }

    private static TenantLineInnerInterceptor tenantInterceptor() {
        return new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                return new LongValue(186);
            }
        });
    }

    @Test
    void refreshWorkOrderLinks_shouldPassRuntimeTenantSqlParser() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "refreshWorkOrderLinks", "update")
                .replaceAll("<update[^>]*>|</update>", "")
                .replace("#{tenantId}", "?").replace("&lt;", "<").replace("&gt;", ">");
        var interceptor = new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                return new LongValue(186);
            }
        });
        String scoped = interceptor.parserMulti(sql, null);
        assertTrue(scoped.contains("CAST(w.code AS BINARY)"), scoped);
        assertTrue(scoped.contains("m.tenant_id = 186"), scoped);
        assertTrue(scoped.contains("w.tenant_id = ? AND w.deleted = 0"), scoped);
        assertTrue(scoped.contains("WHERE tenant_id = ? AND deleted = 0 GROUP BY"), scoped);
    }

    @Test
    void selectGroupPage_shouldFilterMatchedBillsButAggregateWholeBill() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "selectGroupPage");
        String sharedSql = selectSql(mapperXml, "GroupPageQuery", "sql");

        assertTrue(sharedSql.contains("COUNT(*) AS line_count"),
                "分组主表必须按整单聚合全部子项数量");
        assertTrue(sharedSql.contains("MAX(base.source_modify_time) AS source_modify_time"),
                "分组主表必须按整单聚合 ERP 修改时间");
        assertTrue(sharedSql.contains("MAX(base.last_sync_time) AS last_sync_time"),
                "分组主表必须按整单聚合最后同步时间");
        String billRowsSql = selectSql(mapperXml, "BillRows", "sql");
        assertTrue(billRowsSql.contains("SELECT DISTINCT matched.source_bill_no, matched.tenant_id"),
                "分组主表必须先按命中明细筛选入选单据");
        assertTrue(billRowsSql.contains("matched_bills.source_bill_no = base.source_bill_no"),
                "命中过滤必须先筛整单再汇总全部子项");
        assertTrue(selectSql(mapperXml, "MatchedBillFilters", "sql")
                        .contains("matched.child_material_code LIKE CONCAT('%', #{reqVO.childMaterialCode}, '%')"),
                "子项编码筛选必须作用于命中明细");
        assertTrue(selectSql(mapperXml, "MatchedBillFilters", "sql")
                        .contains("matched.child_material_name LIKE CONCAT('%', #{reqVO.childMaterialName}, '%')"),
                "子项名称筛选必须作用于命中明细");
        assertTrue(sharedSql.contains("MAX(CASE WHEN base.source_form_id = 'LOCAL_MANUAL' THEN base.create_time ELSE base.source_modify_time END) AS sort_time"),
                "手工新建按创建时间排序，ERP 单据按修改时间排序");
        assertTrue(sql.contains("ORDER BY summary.sort_time DESC, summary.last_sync_time DESC, summary.source_bill_no DESC"),
                "分组主表排序必须稳定");
    }

    @Test
    void selectGroupList_shouldReuseSameWholeBillSemantics() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "selectGroupList");

        assertTrue(sql.contains("<include refid=\"GroupPageQuery\"><property name=\"includeSummary\" value=\"true\"/></include>"),
                "不分页分组列表必须复用同一套整单聚合语义");
    }

    private static String selectSql(String mapperXml, String selectId) {
        return selectSql(mapperXml, selectId, "select");
    }

    private static String selectSql(String mapperXml, String selectId, String tagName) {
        Pattern pattern = Pattern.compile("<" + tagName + " id=\"" + selectId + "\"[\\s\\S]*?</" + tagName + ">");
        Matcher matcher = pattern.matcher(mapperXml);
        assertTrue(matcher.find(), "Mapper XML 缺少 " + tagName + ": " + selectId);
        return matcher.group();
    }

}
