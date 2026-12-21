package cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder;

import cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo.MesProScheduleOrderAdmissionDiffPageReqVO;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.RowBounds;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.sql.DriverManager;
import java.util.Set;
import java.util.HashSet;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import static org.junit.jupiter.api.Assertions.*;

class MesProAdmissionListQueryTest {
    @Test
    void browserProductColumnRestrictsCandidateProductsEvenAlongsideAdmissionStatus() {
        var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
        request.setListFilters("[{\"key\":\"productCode\",\"operator\":\"contains\",\"value\":\"YXN%_\"},"
                + "{\"key\":\"admissionStatus\",\"operator\":\"eq\",\"value\":\"阻断\"}]");
        var base = MesProAdmissionListQuery.baseFilter(request);
        var sql = bind(MesProAdmissionListQuery.products(), Map.of("tenantId", 1L, "base", base));
        assertTrue(sql.contains("q.product_code"));
        assertTrue(sql.contains("ESCAPE '!'"));
        assertTrue(base.getParamNameValuePairs().containsValue("%yxn!%!_%"));
        var derived = MesProAdmissionListQuery.filter(request).getSqlSegment();
        assertTrue(derived.contains("q.admission_status"));
        assertFalse(derived.contains("q.product_code"));
    }

    @Test
    void productCodeCountAndPageUseOnlyWorkOrdersAndProducts() {
        var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
        request.setProductCode("YXN.002");
        Map<String, Object> params = Map.of("tenantId", 1L, "base", MesProAdmissionListQuery.baseFilter(request),
                "req", request, "offset", 20L);
        String count = bind(MesProAdmissionListQuery.basicCount(), params);
        String page = bind(MesProAdmissionListQuery.basicPage(), params);
        assertEquals(count.substring(count.indexOf(" FROM (")).trim(),
                page.substring(page.indexOf(" FROM ("), page.indexOf(" ORDER BY")).trim());
        assertTrue(page.contains("q.product_code LIKE ?"));
        assertTrue(page.contains("LIMIT ? OFFSET ?"));
        assertFalse(page.contains("mes_pro_route"));
        assertFalse(page.contains("mes_kingdee"));
        request.setPageSize(-1);
        assertFalse(bind(MesProAdmissionListQuery.basicPage(), params).contains("LIMIT"));
    }

    @Test
    void candidateProductsPreserveWorkOrderShortCircuitWithoutLoadingWorkOrders() {
        var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
        request.setWorkOrderCode("MO-1");
        request.setProductSpecification("spec");
        var base = MesProAdmissionListQuery.baseFilter(request);
        String sql = bind(MesProAdmissionListQuery.products(), Map.of("tenantId", 1L, "base", base));
        assertTrue(sql.startsWith("SELECT DISTINCT q.product_id"));
        assertTrue(sql.contains("q.base_reason_code IS NULL"));
        assertTrue(sql.indexOf("x.temporary_frozen=1") < sql.indexOf("x.blocking_schedule_order_id IS NOT NULL"));
        assertTrue(sql.indexOf("x.blocking_schedule_order_id IS NOT NULL") < sql.indexOf("x.route_binding_count=0"));
        assertFalse(sql.contains("mes_kingdee_production_order_sync_record"));
        assertFalse(sql.contains("formal_erp_identity"));
        assertTrue(sql.contains("a.active_status IN ('ACTIVE','REMOVED')"));
        assertTrue(sql.contains("COALESCE(a.simulated,0)=0"));
        assertTrue(sql.contains("q.product_specification LIKE ?"));
        assertFalse(sql.contains("MO-1"));
        assertFalse(sql.contains("EXISTS("));
        assertFalse(sql.contains("ORDER BY so.id DESC LIMIT 1"));
        assertTrue(sql.contains("MAX(so.id) AS blocking_schedule_order_id"));
        assertTrue(sql.indexOf("q.product_specification LIKE ?") < sql.indexOf("LEFT JOIN (SELECT tenant_id,item_id"));
    }

    @Test
    void setBasedEvidencePreservesRemovedReentryFeedbackActiveAndTenantBoundaries() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:admission-set-evidence;MODE=MySQL;DB_CLOSE_DELAY=0")) {
            var statement = connection.createStatement();
            statement.execute("CREATE TABLE mes_pro_work_order(id BIGINT,tenant_id BIGINT,deleted INT,product_id BIGINT,status INT,temporary_frozen INT)");
            statement.execute("CREATE TABLE mes_md_item(id BIGINT,tenant_id BIGINT,deleted INT,code VARCHAR,name VARCHAR,specification VARCHAR)");
            statement.execute("CREATE TABLE mes_pro_work_order_route_pin(tenant_id BIGINT,work_order_id BIGINT,item_id BIGINT,route_id BIGINT,route_version_id BIGINT)");
            statement.execute("CREATE TABLE mes_pro_route_product(tenant_id BIGINT,item_id BIGINT,deleted INT)");
            statement.execute("CREATE TABLE mes_pro_schedule_order(id BIGINT,tenant_id BIGINT,deleted INT,work_order_id BIGINT,removed_from_schedule INT,reentry_blocked INT)");
            statement.execute("CREATE TABLE mes_pro_feedback(tenant_id BIGINT,deleted INT,schedule_order_id BIGINT,status INT)");
            statement.execute("CREATE TABLE mes_pro_process_pool_active_order(tenant_id BIGINT,deleted INT,work_order_id BIGINT,active_status VARCHAR,simulated INT)");
            for (int id = 1; id <= 10; id++) {
                statement.execute("INSERT INTO mes_pro_work_order VALUES(" + id + ",1,0," + id + "," + MesProWorkOrderStatusEnum.CONFIRMED.getStatus() + ",0)");
                statement.execute("INSERT INTO mes_pro_route_product VALUES(1," + id + ",0)");
            }
            // Removed alone permits reentry; all four real blocking evidence types retain it in the pool.
            statement.execute("INSERT INTO mes_pro_schedule_order VALUES(1,1,0,1,1,0),(2,1,0,2,1,0),(3,1,0,3,1,0),(4,1,0,4,1,0),(5,1,0,5,1,1),(6,1,1,6,0,0),(7,1,0,7,1,0),(9,1,0,9,NULL,0),(10,1,0,10,1,0)");
            int feedbackStatus = MesProFeedbackStatusEnum.FINISHED.getStatus();
            statement.execute("INSERT INTO mes_pro_feedback VALUES(1,0,2," + feedbackStatus + "),(1,0,2," + feedbackStatus + "),(2,0,7," + feedbackStatus + "),(1,1,10," + feedbackStatus + ")");
            statement.execute("INSERT INTO mes_pro_process_pool_active_order VALUES(1,0,3,'ACTIVE',1),(1,0,4,'ACTIVE',0),(1,0,4,'REMOVED',NULL),(1,0,8,'ACTIVE',0),(2,0,7,'ACTIVE',0),(1,1,10,'ACTIVE',0)");
            var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
            var parameters = Map.<String, Object>of("tenantId", 1L, "base", MesProAdmissionListQuery.baseFilter(request));
            var configuration = new Configuration();
            var bound = new XMLLanguageDriver().createSqlSource(configuration, MesProAdmissionListQuery.products(), Map.class).getBoundSql(parameters);
            try (var prepared = connection.prepareStatement(bound.getSql())) {
                for (int index = 0; index < bound.getParameterMappings().size(); index++) {
                    prepared.setObject(index + 1, configuration.newMetaObject(parameters).getValue(bound.getParameterMappings().get(index).getProperty()));
                }
                Set<Long> products = new HashSet<>();
                try (var rows = prepared.executeQuery()) {
                    while (rows.next()) products.add(rows.getLong(1));
                }
                // An orphan active order still does not block without a schedule order, matching the original subquery.
                assertEquals(Set.of(1L, 3L, 6L, 7L, 8L, 10L), products);
            }
        }
    }

    @Test
    void summaryAndPageApplySameDisplayConditionsToBoundRealTimeOutcomes() {
        var request = new MesProScheduleOrderAdmissionDiffPageReqVO();
        request.setListFilters("[{\"key\":\"analysis\",\"operator\":\"eq\",\"value\":\"可加入\"},"
                + "{\"key\":\"admissionStatus\",\"operator\":\"contains\",\"value\":\"可入池\"},"
                + "{\"key\":\"message\",\"operator\":\"contains\",\"value\":\"缺路线\"}]");
        var parameters = new HashMap<String, Object>();
        parameters.put("tenantId", 1L);
        parameters.put("base", MesProAdmissionListQuery.baseFilter(request));
        parameters.put("ew", MesProAdmissionListQuery.filter(request));
        parameters.put("baseOutcomes", MesProAdmissionListQuery.BASE_OUTCOMES);
        parameters.put("routeOutcomes", List.of(new MesProAdmissionListQuery.Outcome(21L,"READY_TO_ADMIT","PASS","READY_TO_ADMIT","生产工单可加入排产工单池","排产员",true)));
        parameters.put("req", request);
        parameters.put("offset", 30L);
        String summary = bind(MesProAdmissionListQuery.summary(), parameters);
        String page = bind(MesProAdmissionListQuery.page(), parameters);
        assertEquals(summary.substring(summary.indexOf(" FROM (")).trim(),
                page.substring(page.indexOf(" FROM ("), page.lastIndexOf(" ORDER BY q.temporary_frozen")).trim());
        assertTrue(page.contains("UNION ALL"));
        assertTrue(page.contains("ro.product_id<=>b.product_id"));
        assertTrue(page.contains("LIMIT ? OFFSET ?"));
        assertFalse(summary.contains("LIMIT ? OFFSET ?"));
        request.setPageSize(-1);
        assertFalse(bind(MesProAdmissionListQuery.page(), parameters).contains("LIMIT ? OFFSET ?"));
    }

    private static String bind(String source, Map<String, Object> parameters) {
        var configuration = new Configuration();
        var sqlSource = new XMLLanguageDriver().createSqlSource(configuration, source, Map.class);
        var sql = sqlSource.getBoundSql(parameters);
        sql.getParameterMappings().forEach(parameter -> {
            if (parameter.getProperty().startsWith("__frch_")) {
                assertTrue(sql.hasAdditionalParameter(parameter.getProperty()));
            } else assertNotNull(configuration.newMetaObject(parameters).getValue(parameter.getProperty()));
        });
        try {
            var interceptor = new TenantLineInnerInterceptor(new TenantLineHandler() {
                @Override public Expression getTenantId() { return new LongValue(1); }
            });
            var statement = new MappedStatement.Builder(configuration, "admission.query", sqlSource, SqlCommandType.SELECT).build();
            // Exercise the actual MyBatis-Plus tenant rewrite, including derived UNION dimensions.
            var rewritten = new org.apache.ibatis.mapping.BoundSql(configuration, sql.getSql(), sql.getParameterMappings(), parameters);
            interceptor.beforeQuery(null, statement, parameters, RowBounds.DEFAULT, null, rewritten);
            assertNotNull(CCJSqlParserUtil.parse(rewritten.getSql()));
        } catch (Exception exception) { throw new AssertionError("Tenant SQL rewrite failed", exception); }
        return sql.getSql().trim();
    }
}
