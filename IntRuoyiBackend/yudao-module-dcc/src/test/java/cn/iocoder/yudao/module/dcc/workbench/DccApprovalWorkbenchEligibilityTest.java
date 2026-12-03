package cn.iocoder.yudao.module.dcc.workbench;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.nio.file.*;
import java.sql.Connection;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class DccApprovalWorkbenchEligibilityTest {
    private JdbcTemplate jdbc;private Connection fixture;private Configuration configuration;
    private Map<String,Object> p;
    private static final String SQL="cn.iocoder.yudao.module.dcc.workbench.DccApprovalWorkbenchMapper.";
    @BeforeEach void setup() throws Exception {
        var ds=new DriverManagerDataSource("jdbc:h2:mem:dcc_workbench_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_UPPER=false","sa","");
        fixture=ds.getConnection();jdbc=new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE ACT_RU_TASK(ID_ VARCHAR,PROC_INST_ID_ VARCHAR,PROC_DEF_ID_ VARCHAR,TENANT_ID_ VARCHAR,NAME_ VARCHAR,ASSIGNEE_ VARCHAR,SUSPENSION_STATE_ INT,CREATE_TIME_ TIMESTAMP,DUE_DATE_ TIMESTAMP,TASK_DEF_KEY_ VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_HI_PROCINST(PROC_INST_ID_ VARCHAR,TENANT_ID_ VARCHAR,BUSINESS_KEY_ VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_RE_PROCDEF(ID_ VARCHAR,KEY_ VARCHAR,TENANT_ID_ VARCHAR)");
        jdbc.execute("CREATE TABLE bpm_approval_process_ownership(id BIGINT,tenant_id BIGINT,process_instance_id VARCHAR,projection_code VARCHAR,authority_type VARCHAR,authority_id VARCHAR,authority_version VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_RU_IDENTITYLINK(TASK_ID_ VARCHAR,TYPE_ VARCHAR,USER_ID_ VARCHAR,GROUP_ID_ VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_ID_MEMBERSHIP(USER_ID_ VARCHAR,GROUP_ID_ VARCHAR)");
        jdbc.execute("CREATE TABLE dcc_registration_certificate_bpm_binding(tenant_id BIGINT,bpm_process_instance_id VARCHAR,deleted INT,request_id BIGINT,business_key VARCHAR,status VARCHAR)");
        jdbc.execute("CREATE TABLE dcc_registration_certificate_access_request(tenant_id BIGINT,id BIGINT,bpm_process_instance_id VARCHAR,deleted INT,status VARCHAR,request_type VARCHAR)");
        jdbc.execute("CREATE TABLE bpm_approval_selected_candidate(tenant_id BIGINT,process_instance_id VARCHAR,user_id BIGINT,selection_kind VARCHAR)");
        jdbc.execute("CREATE TABLE bpm_form_action_instance(id BIGINT,tenant_id BIGINT,deleted INT,instance_code VARCHAR,bpm_process_instance_id VARCHAR,system_code VARCHAR,object_type VARCHAR,action_code VARCHAR,object_id VARCHAR,object_version VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_RU_VARIABLE(PROC_INST_ID_ VARCHAR,TASK_ID_ VARCHAR,NAME_ VARCHAR,TEXT_ VARCHAR)");
        jdbc.execute("CREATE TABLE dcc_controlled_file(id BIGINT,tenant_id BIGINT,deleted INT,process_instance_id VARCHAR,process_definition_key VARCHAR,process_type VARCHAR,version_no VARCHAR,status VARCHAR,title VARCHAR,file_number VARCHAR)");
        jdbc.update("INSERT INTO ACT_RU_TASK VALUES('task','process','definition','1','批准',NULL,1,CURRENT_TIMESTAMP,NULL,'MATRIX_APPROVAL')");
        jdbc.update("INSERT INTO ACT_HI_PROCINST VALUES('process','1','448')");
        jdbc.update("INSERT INTO ACT_RE_PROCDEF VALUES('definition','dcc-external-file-review','1')");
        jdbc.update("INSERT INTO bpm_approval_process_ownership VALUES(1,1,'process','DCC_TASK','CONTROLLED_FILE','448','A/1')");
        jdbc.update("INSERT INTO ACT_RU_IDENTITYLINK VALUES('task','candidate','99',NULL)");
        jdbc.update("INSERT INTO dcc_controlled_file VALUES(448,1,0,'process','dcc-external-file-review','EXTERNAL_REVIEW','A/1','PENDING_MATRIX_APPROVAL','真实外来文件','EXT-448')");
        p=new HashMap<>();p.put("tenant",1L);p.put("tenantText","1");p.put("userId",99L);p.put("userText","99");p.put("done",false);p.put("global",false);p.put("projection","DCC_TASK");p.put("candidateGroups",List.of());p.put("keyword",null);p.put("registrationUpload",false);p.put("registrationDownload",false);
        configuration=new Configuration();
        for(String resource:List.of("../yudao-module-system/src/main/resources/mapper/profileworkbench/WorkbenchQuerySql.xml","../yudao-module-bpm/src/main/resources/mapper/approval/ApprovalFlowableTaskQueryMapper.xml","src/main/resources/mapper/profileworkbench/DccApprovalWorkbenchMapper.xml")) {
            try(var in=Files.newInputStream(Path.of(resource))){new XMLMapperBuilder(in,configuration,resource,configuration.getSqlFragments()).parse();}
        }
    }
    @AfterEach void close() throws Exception {fixture.close();}
    private long count(String id) {
        var bound=configuration.getMappedStatement(SQL+id).getBoundSql(p);
        String sql=bound.getSql().replace(" AS BINARY)"," AS VARBINARY)").replace(" AS CHAR)"," AS VARCHAR)").replace(" AS UNSIGNED)"," AS BIGINT)")
            .replaceAll("CONVERT\\(([^)]+) USING utf8mb4\\) COLLATE utf8mb4_(bin|unicode_ci)","$1");
        Object[] args=bound.getParameterMappings().stream().map(m->bound.hasAdditionalParameter(m.getProperty())?bound.getAdditionalParameter(m.getProperty()):SystemMetaObject.forObject(p).getValue(m.getProperty())).toArray();
        if("rows".equals(id))return jdbc.queryForList(sql,args).size();
        return jdbc.queryForObject(sql,Long.class,args);
    }
    @Test void unclaimedCandidateIsVisibleAndNonCandidateIsNot() {
        assertEquals(0,count("countBrokenDomain"));assertEquals(1,count("rows"));
        p.put("userId",100L);p.put("userText","100");assertEquals(0,count("rows"));
    }
    @Test void groupCandidateUsesTheSameEngineCandidateGroups() {
        jdbc.update("UPDATE ACT_RU_IDENTITYLINK SET USER_ID_=NULL,GROUP_ID_='group-1'");
        assertEquals(0,count("rows"));p.put("candidateGroups",List.of("group-1"));assertEquals(1,count("rows"));
    }
    @Test void claimedByAnotherPersonAndFinishedTasksDisappear() {
        jdbc.update("UPDATE ACT_RU_TASK SET ASSIGNEE_='100'");assertEquals(0,count("rows"));
        jdbc.update("UPDATE ACT_RU_TASK SET ASSIGNEE_='99'");assertEquals(1,count("rows"));
        jdbc.update("DELETE FROM ACT_RU_TASK");assertEquals(0,count("rows"));
    }
    @Test void exactTenantFileInstanceVersionAndExternalTypeAreRequired() {
        for(String mutation:List.of("tenant_id=2","process_instance_id='other'","version_no='A/2'","process_type='UPLOAD'")) {
            jdbc.update("UPDATE dcc_controlled_file SET "+mutation);assertEquals(1,count("countBrokenDomain"));assertEquals(0,count("rows"));
            jdbc.update("UPDATE dcc_controlled_file SET tenant_id=1,process_instance_id='process',version_no='A/1',process_type='EXTERNAL_REVIEW'");
        }
        jdbc.update("UPDATE ACT_HI_PROCINST SET BUSINESS_KEY_='449'");assertEquals(1,count("countBrokenDomain"));assertEquals(0,count("rows"));
    }
    @Test void formalObsoleteUsesItsOwnFormIdentityAndPreservesOriginalUploadBpm() {
        for(String key:List.of("dcc-controlled-file-obsolete","dcc-controlled-file-obsolete-approval")) {
            jdbc.update("UPDATE ACT_RE_PROCDEF SET KEY_=?",key);
            jdbc.update("UPDATE ACT_HI_PROCINST SET BUSINESS_KEY_='FORM_ACTION:FA-1'");
            jdbc.update("UPDATE bpm_approval_process_ownership SET projection_code='NATIVE_FORM',authority_type='FORM_ACTION',authority_id='77'");
            jdbc.update("UPDATE dcc_controlled_file SET process_instance_id='old-upload',process_definition_key='dcc-controlled-file-upload',process_type='UPLOAD'");
            jdbc.update("DELETE FROM bpm_form_action_instance");jdbc.update("DELETE FROM ACT_RU_VARIABLE");
            jdbc.update("INSERT INTO bpm_form_action_instance VALUES(77,1,0,'FA-1','process','DCC','CONTROLLED_FILE','OBSOLETE','448','A/1')");
            jdbc.update("INSERT INTO ACT_RU_VARIABLE VALUES('process',NULL,'objectId','448'),('process',NULL,'objectType','CONTROLLED_FILE'),('process',NULL,'systemCode','DCC'),('process',NULL,'actionCode','OBSOLETE'),('process',NULL,'objectVersion','A/1')");
            assertEquals(0,count("countBrokenDomain"));assertEquals(1,count("rows"));
            jdbc.update("UPDATE ACT_RU_VARIABLE SET TEXT_='449' WHERE NAME_='objectId'");assertEquals(1,count("countBrokenDomain"));assertEquals(0,count("rows"));
            jdbc.update("UPDATE ACT_RU_VARIABLE SET TEXT_='448' WHERE NAME_='objectId'");
            for(String name:List.of("systemCode","actionCode","objectVersion")) {
                jdbc.update("UPDATE ACT_RU_VARIABLE SET TEXT_='conflict' WHERE NAME_=?",name);
                assertEquals(1,count("countBrokenDomain"));assertEquals(0,count("rows"));
                jdbc.update("UPDATE ACT_RU_VARIABLE SET TEXT_=? WHERE NAME_=?",Map.of("systemCode","DCC","actionCode","OBSOLETE","objectVersion","A/1").get(name),name);
            }
            jdbc.update("UPDATE bpm_form_action_instance SET object_type='OTHER'");assertEquals(1,count("countBrokenDomain"));assertEquals(0,count("rows"));
        }
    }
    @Test void ordinaryUploadAndRevisionRemainVisibleUnderTheirActualDefinition() {
        for(String key:List.of("dcc-controlled-file-upload","dcc-controlled-file-revision")) {
            jdbc.update("UPDATE ACT_RE_PROCDEF SET KEY_=?",key);jdbc.update("UPDATE dcc_controlled_file SET process_type='UPLOAD',process_definition_key=?",key);
            assertEquals(0,count("countBrokenDomain"));assertEquals(1,count("rows"));
        }
    }
}
