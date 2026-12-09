package cn.iocoder.yudao.module.mes.approval;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.*;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskQueryContext;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesFeedbackApprovalQueryMapper;
import org.junit.jupiter.api.Test;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesFeedbackApprovalSqlFixtureTest {
    @Test void countAndListShareFormalSourceAndPermissionMembership() throws Exception {
        TenantContextHolder.setTenantId(7L);
        try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL")) {
            try (var ddl = db.createStatement()) {
                ddl.execute("CREATE TABLE mes_pro_feedback(id BIGINT,tenant_id BIGINT,deleted BOOLEAN,status INT,approve_user_id BIGINT,feedback_user_id BIGINT)");
                ddl.execute("CREATE TABLE mes_pro_process_pool_event(id BIGINT,tenant_id BIGINT,deleted INT,feedback_source_type VARCHAR,feedback_source_id BIGINT,event_type VARCHAR)");
                // 1 legacy; 2 formal; 3 deleted event; 4 foreign event; 5 another approver;
                // 6 deleted feedback; 7 foreign feedback; 8 other source; 9 other event; 10 not TODO.
                ddl.execute("INSERT INTO mes_pro_feedback VALUES (1,7,FALSE,2,100,200),(2,7,FALSE,2,100,200),(3,7,FALSE,2,100,200),(4,7,FALSE,2,100,200),(5,7,FALSE,2,101,200),(6,7,TRUE,2,100,200),(7,8,FALSE,2,100,200),(8,7,FALSE,2,100,200),(9,7,FALSE,2,100,200),(10,7,FALSE,3,100,200)");
                ddl.execute("INSERT INTO mes_pro_process_pool_event VALUES (20,7,0,'MES_PRO_FEEDBACK',2,'PRODUCTION_SUBMIT'),(30,7,1,'MES_PRO_FEEDBACK',3,'PRODUCTION_SUBMIT'),(40,8,0,'MES_PRO_FEEDBACK',4,'PRODUCTION_SUBMIT'),(80,7,0,'OTHER',8,'PRODUCTION_SUBMIT'),(90,7,0,'MES_PRO_FEEDBACK',9,'PQC_INSPECTION')");
            }
            var context = ApprovalTaskQueryContext.of(100L, ApprovalTaskViewType.TODO,
                    ApprovalModuleCode.MES_FEEDBACK, null, 1, 10);
            assertEquals(List.of(1L,3L,4L,8L,9L), execute(db, "window", context));
            assertEquals(List.of(5L), execute(db, "count", context));
            context.setGlobalView(true);
            assertEquals(List.of(1L,3L,4L,5L,8L,9L), execute(db, "window", context));
            assertEquals(List.of(6L), execute(db, "count", context));
        } finally { TenantContextHolder.clear(); }
    }

    private List<Long> execute(Connection db, String method, ApprovalTaskQueryContext context) throws Exception {
        var mapper = mock(MesFeedbackApprovalQueryMapper.class, CALLS_REAL_METHODS);
        var query = mapper.query(context);
        if (method.equals("window")) query.last("ORDER BY f.id");
        var configuration = new org.apache.ibatis.session.Configuration();
        configuration.addMapper(MesFeedbackApprovalQueryMapper.class);
        var mapped = configuration.getMappedStatement(MesFeedbackApprovalQueryMapper.class.getName() + "." + method);
        var parameters = Map.of("ew", query);
        var bound = mapped.getBoundSql(parameters);
        try (var statement = db.prepareStatement(bound.getSql())) {
            new org.apache.ibatis.scripting.defaults.DefaultParameterHandler(mapped, parameters, bound).setParameters(statement);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<Long>();
                while (rows.next()) result.add(rows.getLong(1));
                return result;
            }
        }
    }
}
