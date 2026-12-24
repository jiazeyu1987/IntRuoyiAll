package cn.iocoder.yudao.server.profileworkbench;
import cn.iocoder.yudao.module.system.api.workbench.index.ProjectionExportSupport;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Parses current production XML and evaluates actual fixed OGNL bindings, without a connection. */
public class ProjectionS4ExportSqlTest {
    public static String jsonExtract(String json,String path) {
        var value=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(json).at("/"+path.substring(2));
        return value.isMissingNode()?null:value.toString();
    }
    public static String jsonUnquote(String value) { return value==null?null:cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(value).asText(); }
    private Path backend() {
        Path path=Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while(path!=null){if(Files.isDirectory(path.resolve("IntRuoyiBackend")))return path.resolve("IntRuoyiBackend");if(path.getFileName().toString().equals("IntRuoyiBackend"))return path;path=path.getParent();}
        throw new IllegalStateException("Current repository production XML missing");
    }
    private String sql(String module,String mapper,String method) throws Exception {
        Path path=backend().resolve("yudao-module-"+module+"/src/main/resources/mapper/profileworkbench/"+mapper+".xml");
        Configuration configuration=new Configuration();
        if ("mes".equals(module)) for (Path dependency:java.util.List.of(
                backend().resolve("yudao-module-system/src/main/resources/mapper/profileworkbench/WorkbenchQuerySql.xml"),
                path.resolveSibling("MesWorkbenchTodoMapper.xml"))) {
            try(var input=Files.newInputStream(dependency)){new XMLMapperBuilder(input,configuration,dependency.toString(),configuration.getSqlFragments()).parse();}
        }
        try(var input=Files.newInputStream(path)){new XMLMapperBuilder(input,configuration,path.toString(),configuration.getSqlFragments()).parse();}
        var statement=configuration.getMappedStatement("cn.iocoder.yudao.module."+module+".workbench."+mapper+"."+method);
        var bound=statement.getBoundSql(Map.of("q",ProjectionExportSupport.query(2),"deviation",false));
        assertNotNull(statement.getTimeout());assertEquals(10,statement.getTimeout());
        assertTrue(bound.getParameterMappings().stream().allMatch(p->java.util.Set.of("q.tenantId","deviation").contains(p.getProperty())));
        String sql=bound.getSql().replaceAll("\\s+"," ");assertFalse(sql.contains("${"));
        assertFalse(sql.contains("system_profile_workbench_task_visibility"));assertFalse(sql.contains("LIMIT"));return sql;
    }
    @Test void edhrFullExportRetainsParentStateGatesAndAllExactAudienceFacts() throws Exception {
        String sql=sql("mes","MesProjectionExportMapper","exportEdhr");
        assertTrue(sql.contains("status IN ('TODO','OVERDUE')"));assertTrue(sql.contains("mes_pro_edhr_batch_execution"));
        assertTrue(sql.contains("candidate_user_snapshot"));assertTrue(sql.contains("assignee_user_id AS owner_user_id"));
        assertTrue(sql.contains("'DEVIATION_RECEIVE','DEVIATION_CORRECT','DEVIATION_VERIFY','DEVIATION_SIGN','DEVIATION_APPROVE','DEVIATION_CLOSE'"));
        assertTrue(sql.contains("TRIM(mes_pro_edhr_work_task.reason)"), "projected deviation tasks must retain their exact responsibility description");
        assertFalse(sql.contains("FIND_IN_SET"));assertFalse(sql.contains("assignee_user_id = ?"));
    }
    @Test void dccFullExportsKeepFormalRecipientAndTrainingRoots() throws Exception {
        String distribution=sql("dcc","DccProjectionExportMapper","exportDistribution");
        String training=sql("dcc","DccProjectionExportMapper","exportTraining");
        assertTrue(distribution.contains("p.acknowledged_at IS NULL"));assertTrue(distribution.contains("distribution_medium = 'PUBLIC_FOLDER'"));
        assertTrue(distribution.contains("f.status IN ('ACTIVE','SUPERSEDED','OBSOLETE')"));
        for(String sql:new String[]{distribution,training}){assertTrue(sql.contains("p.user_id AS owner_user_id"));assertFalse(sql.contains("p.user_id = ?"));assertTrue(sql.contains("p.tenant_id = ? AND p.deleted = 0"));}
        assertTrue(training.contains("p.required_view_seconds ELSE 600"));assertTrue(training.contains("p.acknowledged_at IS NULL"));
    }

    @Test void handoffExportRetainsCandidateAudienceAndExpiresOnCompletionOrCycleClosure() throws Exception {
        String sql=sql("mes","MesProjectionExportMapper","exportHandoff");
        assertTrue(sql.contains("h.candidate_user_snapshot"));assertFalse(sql.contains("FIND_IN_SET"));
        assertTrue(sql.contains("h.status='TODO' AND h.notification_only=0"));
        for(String type:java.util.List.of("PRODUCTION_HANDOFF","PRODUCTION_REVIEW","PRODUCTION_RETURN","PQC_HANDOFF","PQC_REVIEW","PQC_RETURN","QA_DECISION_HANDOFF","QA_REVIEW"))assertTrue(sql.contains("'"+type+"'"),type);
        assertTrue(sql.contains("CAST(ao.active_status AS BINARY) = CAST('ACTIVE' AS BINARY)"));
        assertTrue(sql.contains("ao.tenant_id=h.tenant_id"));assertTrue(sql.contains("CONCAT('EDHR_WORK_TASK:handoff:',h.id)"));
    }

    @Test void handoffCurrentTodoAppearsAndCompletionVoidOrClosedCycleDisappears() throws Exception {
        String sql=sql("mes","MesProjectionExportMapper","exportHandoff");
        try(var db=java.sql.DriverManager.getConnection("jdbc:h2:mem:handoff_workbench;MODE=MySQL;DB_CLOSE_DELAY=-1")) {
            try(var st=db.createStatement()) {
                st.execute("CREATE ALIAS JSON_EXTRACT FOR '"+getClass().getName()+".jsonExtract'");
                st.execute("CREATE ALIAS JSON_UNQUOTE FOR '"+getClass().getName()+".jsonUnquote'");
                st.execute("CREATE TABLE mes_pqc_inspection_task(id BIGINT, tenant_id BIGINT, deleted INT, qa_process_id BIGINT, regulation_version_id BIGINT, task_status VARCHAR(20),active_order_id BIGINT,work_order_id BIGINT,inspection_group_no INT,round_no INT,business_date DATE,submitted_event_id BIGINT,superseded INT NOT NULL DEFAULT 0)");
                st.execute("CREATE TABLE mes_qa_inspection_regulation_process(id BIGINT, tenant_id BIGINT, deleted INT, regulation_version_id BIGINT)");
                st.execute("INSERT INTO mes_pqc_inspection_task VALUES(33,2,0,44,55,'PENDING',90,80,1,1,'2026-12-16',NULL,0)");
                st.execute("CREATE TABLE mes_active_order_handoff_task(id BIGINT,tenant_id BIGINT,deleted INT,task_type VARCHAR(40),status VARCHAR(20),notification_only INT,active_order_id BIGINT,reason VARCHAR(100),create_time TIMESTAMP,action_url VARCHAR(100),candidate_user_snapshot VARCHAR(100),responsibility_snapshot_json VARCHAR(100),work_order_id BIGINT,source_type VARCHAR(60),source_id BIGINT)");
                st.execute("CREATE TABLE mes_pro_process_pool_active_order(id BIGINT,tenant_id BIGINT,deleted INT,active_status VARCHAR(20),work_order_id BIGINT,business_status VARCHAR(20),joined_at TIMESTAMP,release_decision_id BIGINT,released_at TIMESTAMP)");
                st.execute("INSERT INTO mes_pro_process_pool_active_order VALUES(90,2,0,'ACTIVE',80,'ACTIVE','2026-12-16 15:00:00',NULL,NULL)");
                st.execute("INSERT INTO mes_active_order_handoff_task VALUES(77,2,0,'QA_DECISION_HANDOFF','TODO',0,90,'rework：处理',CURRENT_TIMESTAMP,'/formal','3,4','{\"pqcTaskId\":33}',80,'PQC_INSPECTION_TASK',33)");
                st.execute("CREATE TABLE mes_pro_process_pool_event(id BIGINT,tenant_id BIGINT,deleted INT,work_order_id BIGINT,event_type VARCHAR,feedback_source_type VARCHAR,feedback_source_id BIGINT)");
                st.execute("CREATE TABLE mes_pro_process_pool_active_order_release_application(tenant_id BIGINT,active_order_id BIGINT,release_transaction_id BIGINT,deleted INT)");
                st.execute("CREATE TABLE mes_pro_edhr_release_transaction(id BIGINT,tenant_id BIGINT,release_status VARCHAR,deleted INT)");
                st.execute("INSERT INTO mes_pro_process_pool_event VALUES(176,2,0,80,'PQC_INSPECTION','MES_PQC_INSPECTION_TASK',33)");
                for(String type:java.util.List.of("PRODUCTION_HANDOFF","PRODUCTION_REVIEW","PRODUCTION_RETURN","PQC_HANDOFF","PQC_REVIEW","QA_DECISION_HANDOFF","QA_REVIEW")) {
                    st.execute("UPDATE mes_active_order_handoff_task SET task_type='"+type+"'");
                    assertEquals(java.util.Set.of("PRODUCTION_REVIEW","PQC_REVIEW","PQC_HANDOFF").contains(type) ? 0 : 1,handoffRows(db,sql),type);
                }
                st.execute("UPDATE mes_active_order_handoff_task SET task_type='PQC_RETURN', source_type='PROCESS_POOL_EVENT',source_id=176");
                st.execute("UPDATE mes_pqc_inspection_task SET submitted_event_id=176,task_status='SUBMITTED'");
                assertEquals(1,handoffRows(db,sql));
                st.execute("UPDATE mes_pqc_inspection_task SET superseded=1");
                assertEquals(0,handoffRows(db,sql));
                st.execute("UPDATE mes_pqc_inspection_task SET superseded=0");
                st.execute("UPDATE mes_pqc_inspection_task SET round_no=2");
                assertEquals(0,handoffRows(db,sql));
                st.execute("UPDATE mes_pqc_inspection_task SET round_no=1,submitted_event_id=NULL,task_status='PENDING'");
                st.execute("UPDATE mes_active_order_handoff_task SET source_type='PQC_INSPECTION_TASK',source_id=33");
                for(String type:java.util.List.of("PQC_HANDOFF","PRODUCTION_HANDOFF")) {
                    st.execute("UPDATE mes_active_order_handoff_task SET task_type='"+type+"', responsibility_snapshot_json='{\"activeOrderJoin\":true,\"pqcTaskId\":33}'");
                    assertEquals(type.equals("PRODUCTION_HANDOFF") ? 1 : 0,handoffRows(db,sql),type);
                }
                st.execute("UPDATE mes_pro_process_pool_active_order SET business_status='COMPLETED'");
                assertEquals(0,handoffRows(db,sql));
                st.execute("UPDATE mes_active_order_handoff_task SET task_type='QA_DECISION_HANDOFF'");
                assertEquals(1,handoffRows(db,sql));
                st.execute("UPDATE mes_active_order_handoff_task SET task_type='PQC_HANDOFF'");
                st.execute("UPDATE mes_pro_process_pool_active_order SET business_status='ACTIVE'");
                st.execute("UPDATE mes_pqc_inspection_task SET task_status='DONE'");assertEquals(0,handoffRows(db,sql));
                st.execute("UPDATE mes_active_order_handoff_task SET task_type='QA_REVIEW'");assertEquals(1,handoffRows(db,sql));
                st.execute("UPDATE mes_active_order_handoff_task SET status='DONE'");assertEquals(0,handoffRows(db,sql));
                st.execute("UPDATE mes_active_order_handoff_task SET status='TODO',notification_only=1");assertEquals(0,handoffRows(db,sql));
                st.execute("UPDATE mes_active_order_handoff_task SET notification_only=0");
                st.execute("UPDATE mes_pro_process_pool_active_order SET active_status='CLOSED'");assertEquals(0,handoffRows(db,sql));
            }
        }
    }
    private int handoffRows(java.sql.Connection db,String sql) throws Exception {
        // H2 cannot execute MySQL's display-only CONVERT(... USING utf8mb4).
        // Execute the unchanged production FROM/WHERE to verify visibility and audience facts.
        String visibilitySql="SELECT CONCAT('handoff:',h.id) AS business_id,h.candidate_user_snapshot "+sql.substring(sql.indexOf("FROM mes_active_order_handoff_task h"));
        try(var query=db.prepareStatement(visibilitySql.replace(" AS BINARY)"," AS VARBINARY)"))) {query.setLong(1,2);try(var rows=query.executeQuery()) {int count=0;while(rows.next()){assertEquals("handoff:77",rows.getString("business_id"));assertEquals("3,4",rows.getString("candidate_user_snapshot"));count++;}return count;}}
    }
}
