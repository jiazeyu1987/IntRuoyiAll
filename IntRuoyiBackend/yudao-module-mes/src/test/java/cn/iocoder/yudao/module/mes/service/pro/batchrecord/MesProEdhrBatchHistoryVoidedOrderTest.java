package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesEdhrVoidedOrderHistoryMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrTraceSearchSql;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.mapping.*;
import org.apache.ibatis.scripting.defaults.DefaultParameterHandler;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.junit.jupiter.api.Test;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MesProEdhrBatchHistoryVoidedOrderTest {
    @Test void includesPreApplicationVoidAndExcludesOtherTenantsPendingReworkDeletedAndExistingBatches() throws Exception {
        try (var c = database()) {
            assertEquals(List.of(10L, 1L), query(c, new EdhrBatchExecutionPageReqVO(), 20L, true, 0));
            assertEquals(List.of(10L), query(c, new EdhrBatchExecutionPageReqVO(), 20L, true, 0, 1));
            assertEquals(List.of(1L), query(c, new EdhrBatchExecutionPageReqVO(), 20L, true, 1, 1));
        }
    }

    @Test void joinedDateRangeMatchesPreBatchVoidsWithoutRequiringRelease() throws Exception {
        try (var c = database(); var statement = c.createStatement()) {
            statement.execute("UPDATE mes_pro_process_pool_active_order SET joined_at='2026-12-20 23:59:59.999' WHERE id=1");
            var request = new EdhrBatchExecutionPageReqVO();
            var day = java.time.LocalDate.of(2026, 12, 20);
            request.setJoinedDateRange(new java.time.LocalDate[]{day, day});
            assertEquals(List.of(1L), query(c, request, 20L, true, 0, 1));
            request.setReleaseApprovedTime(new java.time.LocalDateTime[]{day.atStartOfDay(), day.plusDays(1).atStartOfDay()});
            assertEquals(List.of(), query(c, request, 20L, true, 0));
        }
    }

    @Test void permissionsAndFiltersApplyBeforePaging() throws Exception {
        try (var c = database()) {
            assertEquals(List.of(10L, 1L), query(c, new EdhrBatchExecutionPageReqVO(), 20L, false, 0));
            assertEquals(List.of(10L, 1L), query(c, new EdhrBatchExecutionPageReqVO(), 30L, false, 0));
            assertEquals(List.of(), query(c, new EdhrBatchExecutionPageReqVO(), 99L, false, 0));
            var request = new EdhrBatchExecutionPageReqVO(); request.setWorkOrderCode("072484");
            assertEquals(List.of(1L), query(c, request, 20L, true, 0));
            request.setProductName("unknown");
            assertEquals(List.of(), query(c, request, 20L, true, 0));
            request.setProductName(null); request.setReleasedOnly(true);
            assertEquals(List.of(), query(c, request, 20L, true, 0));
        }
    }

    @Test void exactIncomingLotBuildsItsOwnBoundParameterWithoutFuzzyLot() {
        var request = new EdhrBatchExecutionPageReqVO();
        request.setExactMaterialLot("LOT-1");
        var query = new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>();
        MesProEdhrTraceSearchSql.applyActiveOrder(query, request, new MesProEdhrTraceSearchScope(Set.of()));
        assertTrue(query.getSqlSegment().contains("m.lot_number="));
        assertEquals(List.of("LOT-1"), new ArrayList<>(query.getParamNameValuePairs().values()));
        assertFalse(query.getSqlSegment().contains("LOWER(m.lot_number)"));
    }

    @Test void orderSpecificationQuantityAndExactBatchApplyTogetherBeforePaging() throws Exception {
        try (var c = database()) {
            var request = new EdhrBatchExecutionPageReqVO();
            request.setMaterialSpecification("A-10");
            request.setOrderQuantity(new java.math.BigDecimal("12.500"));
            request.setExactBatchCode("LOT");
            assertEquals(List.of(1L), query(c, request, 20L, true, 0));
            request.setOrderQuantity(new java.math.BigDecimal("12"));
            assertEquals(List.of(), query(c, request, 20L, true, 0));
            request.setOrderQuantity(new java.math.BigDecimal("12.5"));
            request.setExactBatchCode("LO");
            assertEquals(List.of(), query(c, request, 20L, true, 0));
        }
    }

    @Test void mapperCountAndProjectionPreserveReviewAndCycleIdentity() throws Exception {
        try (var c = database()) {
            var config = new MybatisConfiguration();
            config.setMapUnderscoreToCamelCase(true);
            config.setEnvironment(new Environment("test", new org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory(),
                    new org.apache.ibatis.datasource.unpooled.UnpooledDataSource("org.h2.Driver", c.getMetaData().getURL(), "sa", "")));
            config.addMapper(MesEdhrVoidedOrderHistoryMapper.class);
            try (var session = new com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder().build(config).openSession()) {
                var mapper = session.getMapper(MesEdhrVoidedOrderHistoryMapper.class);
                var query = MesEdhrVoidedOrderHistoryService.buildQuery(new EdhrBatchExecutionPageReqVO(), 20L, true);
                assertEquals(2, mapper.count(1L, query));
                var rows = mapper.page(1L, query, 1, 1);
                assertEquals(1, rows.size());
                var row = rows.get(0);
                assertEquals(1L, row.getId());
                assertEquals(1L, row.getActiveOrderId());
                assertEquals("NCR-1", row.getRecordCode());
                assertEquals("881MO072484", row.getWorkOrderCode());
                assertEquals("Pump", row.getProductName());
                assertEquals(60, row.getStatus());
                assertNotNull(row.getStartedAt());
                assertNull(row.getBatchExecutionCode());
            }
        }
    }

    @Test void directCycleTraceUsesSameTenantAndEvidenceWithoutInventingBatchOrigins() {
        var request = new EdhrBatchExecutionPageReqVO();
        request.setTraceMaterial("material"); request.setTraceMaterialLot("lot"); request.setTracePerson("QA");
        var query = new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>();
        MesProEdhrTraceSearchSql.applyActiveOrder(query, request, new MesProEdhrTraceSearchScope(Set.of(30L)));
        var sql = query.getSqlSegment();
        assertTrue(sql.contains("o.id=r.active_order_id"));
        assertTrue(sql.contains("o.work_order_id=r.work_order_id"));
        assertTrue(sql.contains("k.active_order_id=o.id"));
        assertTrue(sql.contains("k.tenant_id=r.tenant_id"));
        assertTrue(sql.contains("r.qa_user_id IN"));
        assertFalse(sql.contains("mes_pro_edhr_batch_execution_origin"));
        assertFalse(sql.contains("completion_backfill_receipt_id"));
    }

    private Connection database() throws Exception {
        var c = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        var s = c.createStatement();
        s.execute("CREATE TABLE mes_pro_edhr_nonconformance_review(id BIGINT,tenant_id BIGINT,active_order_id BIGINT,work_order_id BIGINT,batch_execution_id BIGINT,deleted INT,review_status VARCHAR,disposition VARCHAR,work_order_code VARCHAR,batch_code VARCHAR,qa_reviewer_user_id BIGINT,qa_user_id BIGINT)");
        s.execute("CREATE TABLE mes_pro_process_pool_active_order(id BIGINT,tenant_id BIGINT,work_order_id BIGINT,leader_user_id BIGINT,deleted INT)");
        s.execute("CREATE TABLE mes_pro_work_order(id BIGINT,tenant_id BIGINT,product_id BIGINT,deleted INT)");
        s.execute("CREATE TABLE mes_md_item(id BIGINT,tenant_id BIGINT,name VARCHAR,deleted INT)");
        s.execute("CREATE TABLE mes_pro_edhr_batch_execution_origin(tenant_id BIGINT,active_order_id BIGINT,deleted INT)");
        for (int id=1; id<=10; id++) {
            int tenant = id==2 ? 2 : 1;
            s.execute("INSERT INTO mes_pro_process_pool_active_order VALUES("+id+","+tenant+","+id+",20,0)");
            s.execute("INSERT INTO mes_pro_work_order VALUES("+id+","+tenant+",1,0)");
            String status = id==3 ? "pending_review" : "closed";
            String disposition = id==4 ? "rework" : "void";
            String batchId = id==5 ? "100" : "NULL";
            String code = id==1 ? "881MO072484" : "WO-"+id;
            s.execute("INSERT INTO mes_pro_edhr_nonconformance_review VALUES("+id+","+tenant+","+id+","+id+","+batchId+","+(id==6?1:0)+",'"+status+"','"+disposition+"','"+code+"','LOT',30,30)");
        }
        s.execute("ALTER TABLE mes_pro_work_order ADD material_specification VARCHAR");
        s.execute("ALTER TABLE mes_pro_work_order ADD quantity DECIMAL(18,4)");
        s.execute("UPDATE mes_pro_work_order SET material_specification='A-10',quantity=12.5 WHERE id=1");
        s.execute("ALTER TABLE mes_pro_edhr_nonconformance_review ADD review_code VARCHAR");
        s.execute("ALTER TABLE mes_pro_edhr_nonconformance_review ADD create_time TIMESTAMP");
        s.execute("ALTER TABLE mes_pro_edhr_nonconformance_review ADD update_time TIMESTAMP");
        s.execute("ALTER TABLE mes_pro_process_pool_active_order ADD joined_at TIMESTAMP");
        s.execute("UPDATE mes_pro_edhr_nonconformance_review SET review_code=CONCAT('NCR-',id)");
        s.execute("UPDATE mes_pro_process_pool_active_order SET joined_at='2026-12-03 08:00:00'");
        s.execute("INSERT INTO mes_md_item VALUES(1,1,'Pump',0),(1,2,'Other',0)");
        s.execute("INSERT INTO mes_pro_edhr_batch_execution_origin VALUES(1,7,0),(2,1,0),(1,1,1)");
        s.execute("UPDATE mes_pro_process_pool_active_order SET deleted=1 WHERE id=8");
        s.execute("UPDATE mes_pro_edhr_nonconformance_review SET active_order_id=10,work_order_id=10 WHERE id=9");
        return c;
    }

    private List<Long> query(Connection c, EdhrBatchExecutionPageReqVO request, Long actor, boolean overview, long offset) throws Exception {
        return query(c, request, actor, overview, offset, 20);
    }
    private List<Long> query(Connection c, EdhrBatchExecutionPageReqVO request, Long actor, boolean overview, long offset, int limit) throws Exception {
        var wrapper = MesEdhrVoidedOrderHistoryService.buildQuery(request, actor, overview);
        var params = Map.of("tenantId", 1L, "ew", wrapper);
        var config = new MybatisConfiguration();
        String script = "<script>SELECT r.id" + MesEdhrVoidedOrderHistoryMapper.FROM
                + "ORDER BY r.id DESC LIMIT " + limit + " OFFSET " + offset + "</script>";
        var source = new XMLLanguageDriver().createSqlSource(config, script, Map.class);
        var bound = source.getBoundSql(params);
        var mapped = new MappedStatement.Builder(config, "voidHistory", source, SqlCommandType.SELECT).build();
        try (var statement = c.prepareStatement(bound.getSql())) {
            new DefaultParameterHandler(mapped, params, bound).setParameters(statement);
            var result = statement.executeQuery();
            List<Long> ids = new ArrayList<>(); while(result.next()) ids.add(result.getLong(1));
            return ids;
        }
    }
}
