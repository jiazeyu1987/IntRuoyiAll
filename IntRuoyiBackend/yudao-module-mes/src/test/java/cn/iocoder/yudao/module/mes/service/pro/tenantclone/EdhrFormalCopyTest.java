package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner.Destination;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.*;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.*;
import static org.junit.jupiter.api.Assertions.*;

class EdhrFormalCopyTest {
    private static final String BATCH="""
            {"routeProcessId":12,"batchRecordReports":[{"routeBindingId":15,"batchRecordReportId":"abc-009",
            "batchRecordDefinitionId":21,"batchRecordVersionId":22,"permissionScopeId":31,"reportId":"abc-009",
            "reportCode":"EBR_old","recordCategory":"BATCH_RECORD","formSlotType":"MAIN","reportSort":1}],
            "formBindings":[{"routeBindingId":16,"formTemplateId":40,"lastPublishedTemplateVersionId":42,
            "lastPublishedTemplateVersionNo":"V2","formBindingKey":"slot-A","formTemplateName":"损耗",
            "candidateSourceType":"USERS","candidateSourceIds":[2125979368110449833],"formSlotType":"LOSS_REPORT",
            "recordCategory":"INTERNAL_RECORD","reportSort":2}]}
            """;
    private final JdbcTemplate db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()
            +";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","sa",""));
    private final EdhrSourceTables source=new EdhrSourceTables(db,7);
    private final EdhrStaticReports reports=new EdhrStaticReports(db,7);
    private final EdhrForms forms=new EdhrForms();

    private void table(String name,String fields) {
        db.execute("CREATE TABLE "+name+"(id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT DEFAULT 7, deleted INT DEFAULT 0,"+fields+")");
    }
    private void setup() {
        table(EdhrForms.STEP,"route_id bigint,process_id bigint");
        db.update("INSERT INTO "+EdhrForms.STEP+"(id,route_id,process_id) VALUES(12,11,5)");
        table(EdhrForms.BINDING,"""
                route_id bigint default 11,route_process_id bigint default 12,route_flow_process_config_id bigint default 13,
                use_type varchar default 'BATCH',instance_scope varchar default 'PROCESS',recordbook_enabled boolean default true,
                batch_record_report_id varchar, batch_record_definition_id bigint,batch_record_version_id bigint,permission_scope_id bigint,
                form_template_id bigint,last_published_template_version_id bigint,last_published_template_version_no varchar,
                form_binding_key varchar,global_sync_key varchar,required_condition_json varchar,candidate_source_type varchar,candidate_source_ids varchar,form_slot_type varchar,
                record_category varchar,report_sort int,record_category_snapshot_hash varchar,slot_config_snapshot_hash varchar
                """);
        db.update("INSERT INTO "+EdhrForms.BINDING+"(id,batch_record_report_id,batch_record_definition_id,batch_record_version_id,permission_scope_id,form_slot_type,record_category,report_sort) VALUES(15,'abc-009',21,22,31,'MAIN','BATCH_RECORD',1)");
        db.update("INSERT INTO "+EdhrForms.BINDING+"(id,form_template_id,last_published_template_version_id,last_published_template_version_no,form_binding_key,candidate_source_type,candidate_source_ids,form_slot_type,record_category,report_sort) VALUES(16,40,42,'V2','slot-A','USERS','2125979368110449833','LOSS_REPORT','INTERNAL_RECORD',2)");
        table(EdhrRules.PERMISSION,"route_process_id bigint,batch_record_report_id varchar,batch_record_definition_id bigint,batch_record_version_id bigint,candidate_source_type varchar,candidate_source_ids varchar,enabled boolean");
        table(EdhrRules.TASK,"route_process_id bigint,scope_type varchar,scope_id bigint,assignee_user_id bigint,review_user_id bigint,candidate_source_type varchar,candidate_source_id bigint,due_minutes int");
        String common="scope_type varchar,scope_id bigint,route_process_id bigint,route_id bigint,batch_record_definition_id bigint,batch_record_version_id bigint,target_report_id varchar,source_type varchar,template_snapshot_hash varchar";
        table(EdhrRules.LINK,common+",source_report_id varchar,source_field_code varchar,source_cell_key varchar");
        table(EdhrRules.REPEAT,common+",records_json varchar,mappings_json varchar");
        table(EdhrForms.DEFINITION,"current_version_id bigint");
        db.update("INSERT INTO "+EdhrForms.DEFINITION+"(id,current_version_id) VALUES(21,22)");
        table(EdhrForms.VERSION,"definition_id bigint,status varchar,child_form_member_count int,route_id bigint");
        db.update("INSERT INTO "+EdhrForms.VERSION+"(id,definition_id,status,child_form_member_count,route_id) VALUES(22,21,'APPROVED',0,11)");
        table(EdhrForms.REPORT,"batch_record_definition_id bigint,batch_record_version_id bigint,report_id varchar,report_code varchar,report_category_id varchar,sample_key varchar,source_file_sha256 varchar,route_key varchar");
        db.update("INSERT INTO "+EdhrForms.REPORT+"(id,batch_record_definition_id,batch_record_version_id,report_id,report_code,report_category_id,sample_key) VALUES(25,21,22,'abc-009','EBR_old','cat','original')");
        table(EdhrForms.SCOPE,"object_type varchar,object_id varchar,status varchar");
        db.update("INSERT INTO "+EdhrForms.SCOPE+"(id,object_type,object_id,status) VALUES(31,'ROUTE_PROCESS_BATCH_RECORD','12|abc-009','ENABLED')");
        table(EdhrForms.RULE,"scope_id bigint,subject_type varchar,subject_id bigint,ability varchar,decision varchar,status varchar");
        db.update("INSERT INTO "+EdhrForms.RULE+"(id,scope_id,subject_type,subject_id,ability,decision,status) VALUES(32,31,'ROLE',33,'FILL','ALLOW','ENABLED')");
        table("bpm_business_approval_policy","data_domain varchar,system_code varchar,object_type varchar,action_code varchar,object_state varchar,policy_mode varchar,process_definition_key varchar,effect_executor_code varchar,form_policy_type varchar,form_slots_json varchar,status varchar,remark varchar,creator varchar,updater varchar");
        table(EdhrForms.TEMPLATE,"template_id bigint,version_no varchar,template_name varchar,status varchar,source_file_content varchar,batch_record_report_id varchar,recognized_schema_json varchar,jimu_schema_json varchar");
        db.update("INSERT INTO "+EdhrForms.TEMPLATE+"(id,template_id,version_no,template_name,status,source_file_content,recognized_schema_json,jimu_schema_json) VALUES(42,40,'V2','损耗','PUBLISHED','AGE=','[{}]','{\"rows\":[]}')");
        db.execute("CREATE TABLE jimu_report_category(id varchar primary key,name varchar,parent_id varchar,iz_leaf int,source_type varchar,create_by varchar,update_by varchar,tenant_id varchar,del_flag int,sort_no int)");
        db.update("INSERT INTO jimu_report_category(id,parent_id,tenant_id,del_flag) VALUES('cat','0','7',0)");
        db.execute("CREATE TABLE jimu_report_db(jimu_report_id varchar)");
        db.execute("CREATE TABLE jimu_report(id varchar primary key,code varchar unique,name varchar,note varchar,status varchar,type varchar,json_str varchar,create_by varchar,update_by varchar,del_flag int,template int,view_count int,css_str varchar,tenant_id varchar,update_count int,submit_form int,is_multi_sheet int)");
        db.update("INSERT INTO jimu_report(id,code,type,json_str,tenant_id,del_flag) VALUES('abc-009','EBR_old','cat','{\"rows\":[{}]}','7',0)");
    }
    private void collect() {
        collect(BATCH,Set.of(12L));
    }
    private void collect(String json,Set<Long> steps) {
        collect(json,steps,Set.of(11L));
    }
    private void collect(String json,Set<Long> steps,Set<Long> routes) {
        forms.read(parse(json));
        forms.collect(source,reports,11,List.of(Map.of("id",13L,"use_type","BATCH","route_process_id",12L)),steps,routes);
        forms.validateHistoricalScopes(source.find(EdhrForms.BINDING,"route_flow_process_config_id=13"));
        forms.collectPolicies(source,19);
        var dependencies=new HashMap<String,Set<Long>>();
        for (var table:source.tables) dependencies.put(table.name(),EdhrSourceGraph.refs(table.rows(),"id"));
        dependencies.put(EdhrForms.STEP,steps);
        dependencies.put(EdhrForms.ROUTE,routes);
        dependencies.put("system_role",Set.of(33L));
        dependencies.put("system_users",Set.of(2125979368110449833L));
        dependencies.put("system_dept",Set.of(34L));
        dependencies.put(EdhrProduction.DEVICE,Set.of(35L));
        dependencies.put(EdhrInspections.PROCESS,Set.of(36L));
        dependencies.put("mes_md_item",Set.of(37L));
        var rules=new EdhrSourceTables(db,7);
        dependencies.put(EdhrRules.ROUTE_VERSION,Set.of(19L));
        var plan=new EdhrRules(rules,reports,source.find(EdhrForms.REPORT,"1=1"));
        plan.registerSlots(source.tables.stream().filter(t -> t.name().equals(EdhrForms.BINDING)).findFirst().orElseThrow().rows(),
                List.of(Map.of("route_id",11L,"id",19L)));
        plan.collect(routes,dependencies);
        source.tables.addAll(rules.tables);
    }
    private EdhrRowCopy copy() {
        var ids=new EdhrRowCopy(db,7,new Destination(8,Map.of(EdhrForms.ROUTE,Map.of(11L,111L,18L,118L),EdhrForms.STEP,Map.of(12L,112L,14L,114L),
                EdhrForms.CONFIG,Map.of(13L,113L),EdhrRules.ROUTE_VERSION,Map.of(19L,119L),"system_dept",Map.of(34L,134L),EdhrProduction.DEVICE,Map.of(35L,135L),
                EdhrInspections.PROCESS,Map.of(36L,136L),"mes_md_item",Map.of(37L,137L),"system_role",Map.of(33L,133L),"system_users",Map.of(2125979368110449833L,2125979368110449933L))),5);
        reports.insert(8,5);
        for (var t:source.tables) if (!t.rows().isEmpty()) ids.write(t,t.rows().get(0).keySet().stream().filter(k -> !k.equals("id")).toList());
        var tables=new HashMap<String,EdhrSourceGraph.Table>();
        for (var table:source.tables) tables.put(table.name(),table);
        EdhrForms.link(db,ids,8,tables.get(EdhrForms.DEFINITION).rows(),tables.get(EdhrForms.TEMPLATE).rows());
        forms.copyPolicies(db,ids,7,8,5,119);
        return ids;
    }
    @Test void copiesBothKindsWithSeparateIdentitiesAndRebuildsPermissionAndHashes() {
        setup(); collect();
        var ids=copy();
        var root=parse(BATCH); forms.remapConfig(root,ids);
        var report=root.at("/batchRecordReports/0"); var slot=root.at("/formBindings/0");
        var jimu=db.queryForMap("SELECT * FROM jimu_report WHERE tenant_id='8'");
        assertNotEquals("abc-009",jimu.get("id")); assertNotEquals("cat",jimu.get("type"));
        assertEquals(jimu.get("id"),report.get("batchRecordReportId").asText());
        assertEquals(jimu.get("code"),report.get("reportCode").asText());
        assertEquals("112|"+jimu.get("id"),db.queryForObject("SELECT object_id FROM "+EdhrForms.SCOPE+" WHERE tenant_id=8",String.class));
        assertEquals(133,db.queryForObject("SELECT subject_id FROM "+EdhrForms.RULE+" WHERE tenant_id=8",Long.class));
        assertEquals(ids.get(EdhrForms.VERSION,22),db.queryForObject("SELECT current_version_id FROM "+EdhrForms.DEFINITION+" WHERE tenant_id=8",Long.class));
        assertEquals(ids.get(EdhrForms.TEMPLATE,42),id(slot,"formTemplateId"));
        assertEquals(2125979368110449933L,slot.at("/candidateSourceIds/0").longValue());
        assertFalse(slot.has("batchRecordReportId")); assertFalse(report.has("formTemplateId"));
        for (var node:List.of(slot,report)) {
            var binding=db.queryForMap("SELECT * FROM "+EdhrForms.BINDING+" WHERE tenant_id=8 AND id=?",id(node,"routeBindingId"));
            assertEquals(binding.get("record_category_snapshot_hash"),node.get("recordCategorySnapshotHash").asText());
            assertEquals(binding.get("slot_config_snapshot_hash"),node.get("slotConfigSnapshotHash").asText());
            assertNotEquals(binding.get("record_category_snapshot_hash"),binding.get("slot_config_snapshot_hash"));
        }
        assertEquals(DigestUtil.sha256Hex("111|112|"+jimu.get("id")+"|BATCH_RECORD||true|"+ids.get(EdhrForms.SCOPE,31)+"|1"),report.get("recordCategorySnapshotHash").asText());
        assertEquals("abc-009",db.queryForObject("SELECT id FROM jimu_report WHERE tenant_id='7'",String.class));
    }
    @Test void textBindingIdsStillRequireExactProjectionAndCopyIndependentRecordsAndSlots() {
        setup();
        String json=BATCH.replaceAll("(Id\":)(\\d+)","$1\"$2\"")
                .replace("\"routeProcessId\":\"12\"","\"routeProcessId\":12")
                .replace("[2125979368110449833]","[\"2125979368110449833\"]");
        collect(json,Set.of(12L));
        var ids=copy();
        var root=parse(json);
        forms.remapConfig(root,ids);
        var report=root.at("/batchRecordReports/0");
        var slot=root.at("/formBindings/0");
        assertEquals(ids.get(EdhrForms.BINDING,15),id(report,"routeBindingId"));
        assertEquals(ids.get(EdhrForms.DEFINITION,21),id(report,"batchRecordDefinitionId"));
        assertEquals(ids.get(EdhrForms.VERSION,22),id(report,"batchRecordVersionId"));
        assertEquals(ids.get(EdhrForms.SCOPE,31),id(report,"permissionScopeId"));
        assertEquals(ids.get(EdhrForms.BINDING,16),id(slot,"routeBindingId"));
        assertEquals(ids.get(EdhrForms.TEMPLATE,42),id(slot,"formTemplateId"));
        assertEquals(2125979368110449933L,slot.at("/candidateSourceIds/0").longValue());
        assertFalse(slot.has("batchRecordReportId"));
        assertFalse(report.has("formTemplateId"));
    }
    @Test void numericTextCannotSubstituteAnotherFrozenVersion() {
        setup();
        String json=BATCH.replace("\"batchRecordVersionId\":22","\"batchRecordVersionId\":\"23\"");
        var error=assertThrows(ErpOperationRejectedException.class,() -> collect(json,Set.of(12L)));
        assertTrue(error.getMessage().contains("batchRecordVersionId"));
    }
    @Test void standardReportRootIsRecreatedOnlyForTenantOwnedReports() {
        setup();
        db.update("UPDATE jimu_report_category SET name='电子批记录',tenant_id='9',source_type='report',create_by='other',sort_no=42");
        collect();
        copy();
        var category=db.queryForMap("SELECT * FROM jimu_report_category WHERE tenant_id='8'");
        assertEquals("电子批记录",category.get("name"));
        assertEquals("5",category.get("create_by"));
        assertNotEquals("cat",category.get("id"));
        assertEquals(category.get("id"),db.queryForObject("SELECT type FROM jimu_report WHERE tenant_id='8'",String.class));
        assertEquals("other",db.queryForObject("SELECT create_by FROM jimu_report_category WHERE id='cat'",String.class));
    }
    @Test void otherTenantsCustomRootIsNeverCopied() {
        setup();
        db.update("UPDATE jimu_report_category SET name='业务私有分类',tenant_id='9',source_type='report'");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("分类缺失"));
    }
    @Test void deletedRootIsNotRecreated() {
        setup();
        db.update("UPDATE jimu_report_category SET name='电子批记录',source_type='report',del_flag=1");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("分类缺失"));
    }
    @Test void standardRootNeverMakesAnotherTenantsReportAvailable() {
        setup();
        db.update("UPDATE jimu_report_category SET name='电子批记录',tenant_id='9',source_type='report'");
        db.update("UPDATE jimu_report SET tenant_id='9'");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("缺少有效报表"));
    }
    @Test void sharedVersionKeepsItsOwnSelectedRouteAndOneReport() {
        setup();
        db.update("UPDATE "+EdhrForms.VERSION+" SET route_id=18");
        collect(BATCH,Set.of(12L),Set.of(11L,18L));
        var meta=source.one(EdhrForms.REPORT,"id=25");
        String id=reports.report("abc-009");
        reports.collect(meta);
        assertEquals(id,reports.report("abc-009"));
        copy();
        assertEquals(118L,new EdhrSourceTables(db,8).one(EdhrForms.VERSION,"1=1").get("route_id"));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM jimu_report WHERE tenant_id='8'",Integer.class));
        meta.put("id",26L);
        assertThrows(ErpOperationRejectedException.class,() -> reports.collect(meta));
    }
    @Test void versionOutsideSelectionIsNotReassignedToBindingRoute() {
        setup();
        db.update("UPDATE "+EdhrForms.VERSION+" SET route_id=18");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("范围外"));
    }
    @Test void ruleCandidatesAndDeadlineKeepTheirOriginalScopeAndState() {
        setup();
        db.update("INSERT INTO "+EdhrRules.PERMISSION+"(route_process_id,batch_record_report_id,batch_record_definition_id,batch_record_version_id,candidate_source_type,candidate_source_ids,enabled) VALUES"+
                "(0,'abc-009',21,22,'ROLE','33',false),(12,'abc-009',21,22,'USERS','2125979368110449833',true)");
        db.update("INSERT INTO "+EdhrRules.TASK+"(scope_type,scope_id,route_process_id,candidate_source_type,candidate_source_id,due_minutes) VALUES"+
                "('ROUTE',11,null,'ROLE_GROUP',33,10),('ROUTE_PROCESS',12,12,'DEPT_GROUP',34,20),('ROUTE_DEADLINE',11,null,null,null,30)");
        collect();
        var ids=copy();
        var target=new EdhrSourceTables(db,8);
        var form=target.one(EdhrRules.PERMISSION,"route_process_id=0 AND enabled=false");
        assertEquals("133",form.get("candidate_source_ids"));
        assertEquals(ids.get(EdhrForms.VERSION,22),form.get("batch_record_version_id"));
        assertEquals(reports.report("abc-009"),form.get("batch_record_report_id"));
        assertEquals("2125979368110449933",target.one(EdhrRules.PERMISSION,"route_process_id=112").get("candidate_source_ids"));
        assertEquals(133L,target.one(EdhrRules.TASK,"scope_id=111 AND scope_type='ROUTE'").get("candidate_source_id"));
        assertEquals(134L,target.one(EdhrRules.TASK,"scope_id=112 AND route_process_id=112").get("candidate_source_id"));
        assertEquals(30,target.one(EdhrRules.TASK,"scope_type='ROUTE_DEADLINE' AND scope_id=111").get("due_minutes"));
    }

    @Test void unknownCandidateCannotTurnIntoUser() {
        setup();
        db.update("INSERT INTO "+EdhrRules.TASK+"(scope_type,scope_id,candidate_source_type,candidate_source_id) VALUES('ROUTE',11,'USER_GROUP',33)");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("候选来源"));
    }

    @Test void reportSetTemplateAndSharedStepUseTheirOwnIds() {
        setup();
        db.update("UPDATE "+EdhrForms.REPORT+" SET source_file_sha256='file',route_key='route'");
        db.update("UPDATE "+EdhrForms.SCOPE+" SET object_id='14|abc-009'");
        db.update("INSERT INTO "+EdhrRules.LINK+"(scope_type,scope_id,target_report_id,source_type,source_report_id,source_cell_key) VALUES"+
                "('REPORT_SET',25,'abc-009','BATCH_RECORD_CELL','abc-009','A1'),"+
                "('FORM_TEMPLATE_VERSION',42,'FORMTPL:42','PRODUCTION_LOSS','PRODUCTION_LOSS','SUMMARY|loss')");
        collect(BATCH,Set.of(12L,14L),Set.of(11L,18L));
        var ids=copy();
        var target=new EdhrSourceTables(db,8);
        var set=target.one(EdhrRules.LINK,"scope_type='REPORT_SET'");
        assertEquals(ids.get(EdhrForms.REPORT,25),set.get("scope_id"));
        assertEquals(reports.report("abc-009"),set.get("source_report_id"));
        assertEquals(reports.report("abc-009"),set.get("target_report_id"));
        var slot=target.one(EdhrRules.LINK,"scope_type='FORM_TEMPLATE_VERSION'");
        assertEquals(ids.get(EdhrForms.TEMPLATE,42),slot.get("scope_id"));
        assertEquals("FORMTPL:"+slot.get("scope_id"),slot.get("target_report_id"));
        assertEquals("PRODUCTION_LOSS",slot.get("source_report_id"));
        assertEquals("114|"+reports.report("abc-009"),target.one(EdhrForms.SCOPE,"1=1").get("object_id"));
    }

    private static final String LAYOUT=DigestUtil.sha256Hex("{\"rows\":{}}");

    private void virtual(String type,String field,String cell,String part) {
        db.update("INSERT INTO "+EdhrRules.LINK+"(scope_type,scope_id,route_process_id,route_id,batch_record_definition_id,batch_record_version_id,target_report_id,source_type,source_report_id,source_field_code,source_cell_key,template_snapshot_hash)"+
                " VALUES('ROUTE_VERSION',22,12,11,21,22,'abc-009',?,?,?,?,?)",type,type,field,cell,DigestUtil.sha256Hex(type+":"+part+"|"+LAYOUT));
    }

    @Test void rewritesEmbeddedDeviceMaterialAndQaKeysAndHashes() {
        setup();
        db.update("UPDATE jimu_report SET json_str='{\"rows\":{}}'");
        virtual("PROCESS_POOL_REPORT","temp@device:35","temp@device:35","temp@device:35");
        virtual("PRODUCTION_PICK_LIST","material.37.qty","material.37.qty","material.37.qty");
        virtual("PQC_AGGREGATE_DETAIL","result","QA_PROCESS:36|result","QA_PROCESS:36|result");
        String records="[{\"recordSequence\":1}]",mappings="[{\"sourceType\":\"PROCESS_POOL_REPORT\",\"sourceFieldCode\":\"temp@device:35\"}]";
        db.update("INSERT INTO "+EdhrRules.REPEAT+"(scope_type,scope_id,route_process_id,route_id,batch_record_definition_id,batch_record_version_id,target_report_id,source_type,records_json,mappings_json,template_snapshot_hash)"+
                " VALUES('ROUTE_VERSION',22,12,11,21,22,'abc-009','PROCESS_POOL_REPORT',?,?,?)",records,mappings,DigestUtil.sha256Hex(LAYOUT+"|"+records+"|"+mappings));
        collect();
        var ids=copy();
        var target=new EdhrSourceTables(db,8);
        for (var entry:Map.of("PROCESS_POOL_REPORT","temp@device:135","PRODUCTION_PICK_LIST","material.137.qty","PQC_AGGREGATE_DETAIL","QA_PROCESS:136|result").entrySet()) {
            var rule=target.one(EdhrRules.LINK,"source_type=?",entry.getKey());
            assertEquals(entry.getValue(),rule.get("source_cell_key"));
            assertEquals(DigestUtil.sha256Hex(entry.getKey()+":"+entry.getValue()+"|"+LAYOUT),rule.get("template_snapshot_hash"));
        }
        var repeat=target.one(EdhrRules.REPEAT,"route_process_id=112 AND route_id=111");
        assertEquals(ids.get(EdhrForms.VERSION,22),repeat.get("scope_id"));
        assertEquals(reports.report("abc-009"),repeat.get("target_report_id"));
        assertEquals(mappings.replace(":35",":135"),repeat.get("mappings_json"));
        assertEquals(DigestUtil.sha256Hex(LAYOUT+"|"+records+"|"+repeat.get("mappings_json")),repeat.get("template_snapshot_hash"));
        assertEquals(mappings,source.one(EdhrRules.REPEAT,"1=1").get("mappings_json"));
    }

    @Test void staleLayoutIsRejectedBeforeInsertion() {
        setup();
        db.update("UPDATE jimu_report SET json_str='{\"rows\":{}}'");
        virtual("PROCESS_POOL_REPORT","temp@device:35","temp@device:35","stale");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("摘要"));
    }

    @Test void originalSlotPolicyAndLossConditionFollowTheClonedVersionNotDcc() {
        setup();
        db.update("UPDATE "+EdhrForms.TEMPLATE+" SET batch_record_report_id='FORMTPL:42'");
        db.update("UPDATE "+EdhrForms.BINDING+" SET global_sync_key='GFB_200_1',required_condition_json='{\"type\": \"HAS_ACTUAL_LOSS\"}' WHERE id=16");
        String config=BATCH.replace("\"formBindingKey\":\"slot-A\"","\"formBindingKey\":\"slot-A\",\"globalSyncKey\":\"GFB_200_1\","
                +"\"requiredConditionJson\":\"{\\\"type\\\":\\\"HAS_ACTUAL_LOSS\\\"}\"");
        String slots="[{\"slotCode\":\"EDHR_ROUTE_FORM\",\"required\":false,\"templateVersionRef\":{\"templateCode\":\"40\",\"versionId\":42}}]";
        db.update("INSERT INTO bpm_business_approval_policy(tenant_id,data_domain,system_code,object_type,action_code,object_state,policy_mode,effect_executor_code,form_policy_type,form_slots_json,status) "+
                "VALUES(7,'MES','MES','EDHR_ROUTE_FORM','EDHR_RF_19_slot-A','ACTIVE','DIRECT','MES_EDHR_ROUTE_FORM_FILL','REQUIRED',?,'PUBLISHED')",slots);
        db.update("INSERT INTO bpm_business_approval_policy(tenant_id,system_code,status) VALUES(8,'DCC','PUBLISHED')");
        db.update("INSERT INTO "+EdhrRules.PERMISSION+"(route_process_id,batch_record_report_id,batch_record_version_id,candidate_source_type,candidate_source_ids,enabled) VALUES"+
                "(12,'slot-A',19,'USERS','2125979368110449833',true)");
        collect(config,Set.of(12L));
        var ids=copy();
        var target=new EdhrSourceTables(db,8);
        var fillRule=target.one(EdhrRules.PERMISSION,"route_process_id=112 AND batch_record_report_id='slot-A'");
        assertEquals(119L,fillRule.get("batch_record_version_id"));
        assertEquals("2125979368110449933",fillRule.get("candidate_source_ids"));
        long template=ids.get(EdhrForms.TEMPLATE,42);
        var policy=target.one("bpm_business_approval_policy","action_code='EDHR_RF_119_slot-A'");
        var ref=tree((String)policy.get("form_slots_json")).at("/0/templateVersionRef");
        assertEquals(template,ref.get("versionId").longValue());
        assertEquals(Long.toString(template),ref.get("templateCode").textValue());
        assertEquals("FORMTPL:"+template,target.one(EdhrForms.TEMPLATE,"1=1").get("batch_record_report_id"));
        assertEquals("AGE=",target.one(EdhrForms.TEMPLATE,"1=1").get("source_file_content"));
        assertEquals("GFB_200_1",target.one(EdhrForms.BINDING,"form_binding_key='slot-A'").get("global_sync_key"));
        assertEquals(slots,source.one("bpm_business_approval_policy","1=1").get("form_slots_json"));
        assertEquals(1,target.find("bpm_business_approval_policy","system_code='DCC'").size());
    }

    @Test void invalidTemplateDataCannotProduceAnApparentlyUsableSlot() {
        setup();
        db.update("UPDATE "+EdhrForms.TEMPLATE+" SET source_file_content='broken!'");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("Base64"));
    }

    @Test void noSourceSlotPolicyIsNotAnImplicitApproval() {
        setup();
        collect();
        copy();
        assertTrue(new EdhrSourceTables(db,8).find("bpm_business_approval_policy","1=1").isEmpty());
    }

    @Test void rejectsIncompletePublishedRepeatRows() {
        setup();
        db.update("INSERT INTO mes_pro_batch_record_repeat_row_group(batch_record_version_id) VALUES(22)");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("重复行规则"));
    }
    @Test void republishedStepRetainsOnlyItsFrozenPermission() {
        setup();
        db.update("INSERT INTO "+EdhrForms.STEP+"(id,route_id,process_id,deleted) VALUES(10,11,5,1)");
        db.update("UPDATE "+EdhrForms.SCOPE+" SET object_id='10|abc-009'");
        db.update("UPDATE "+EdhrForms.RULE+" SET decision='DENY'");
        collect();
        var ids=copy();
        var target=new EdhrSourceTables(db,8);
        assertEquals("112|"+reports.report("abc-009"),target.one(EdhrForms.SCOPE,"1=1").get("object_id"));
        assertEquals("DENY",target.one(EdhrForms.RULE,"scope_id=?",ids.get(EdhrForms.SCOPE,31)).get("decision"));
        assertEquals("10|abc-009",source.one(EdhrForms.SCOPE,"id=31").get("object_id"));
    }
    @Test void sharedReportUsesItsOriginalSelectedRouteNotTheFirstReferringRoute() {
        setup();
        db.update("INSERT INTO "+EdhrForms.STEP+"(id,route_id,process_id,deleted) VALUES(10,18,5,1),(14,18,5,0)");
        db.update("UPDATE "+EdhrForms.SCOPE+" SET object_id='10|abc-009'");
        forms.read(parse(BATCH));
        forms.collect(source,reports,11,List.of(Map.of("id",13L,"use_type","BATCH","route_process_id",12L)),
                Set.of(12L,14L),Set.of(11L,18L));
        var bindings=source.find(EdhrForms.BINDING,"1=1");
        assertThrows(ErpOperationRejectedException.class,() -> forms.validateHistoricalScopes(bindings));
        bindings.add(Map.of("route_process_id",14L,"permission_scope_id",31L,"batch_record_report_id","abc-009"));
        forms.validateHistoricalScopes(bindings);
        copy();
        assertEquals("114|"+reports.report("abc-009"),new EdhrSourceTables(db,8).one(EdhrForms.SCOPE,"1=1").get("object_id"));
    }
    @Test void rejectsUnprovenHistoricalScopeIdentity() {
        setup();
        db.update("INSERT INTO "+EdhrForms.STEP+"(id,tenant_id,route_id,process_id,deleted) VALUES"+
                "(8,8,11,5,1),(9,7,18,5,1),(10,7,11,6,1),(14,7,11,6,0),(15,7,11,5,1),(16,7,11,5,0)");
        for (String object:List.of("8|abc-009","9|abc-009","10|abc-009","15|abc-009","15|wrong")) {
            db.update("UPDATE "+EdhrForms.SCOPE+" SET object_id=?",object);
            var attempt=new EdhrForms();
            attempt.read(parse(BATCH));
            assertTrue(assertThrows(ErpOperationRejectedException.class,() -> {
                attempt.collect(
                    new EdhrSourceTables(db,7),new EdhrStaticReports(db,7),11,
                    List.of(Map.of("id",13L,"use_type","BATCH","route_process_id",12L)),Set.of(12L,14L,16L),Set.of(11L));
                attempt.validateHistoricalScopes(source.find(EdhrForms.BINDING,"1=1"));
            }).getMessage().contains("权限范围"),object);
        }
    }
    @Test void rejectsDanglingAuthorityBeforeAnyInsert() {
        setup(); db.update("UPDATE "+EdhrForms.SCOPE+" SET object_id='999|abc-009'");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("权限范围引用的工序或报表无法映射"));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM jimu_report WHERE tenant_id='8'",Integer.class));
    }
    @Test void onlyCurrentProcessConfigBindingsBelongToTheProductionRoute() {
        setup();
        db.update("INSERT INTO "+EdhrForms.BINDING+"(id,route_flow_process_config_id) VALUES(17,999)");
        collect();
        var bindings=source.tables.stream().filter(t -> t.name().equals(EdhrForms.BINDING)).findFirst().orElseThrow();
        assertEquals(Set.of(15L,16L),EdhrSourceGraph.refs(bindings.rows(),"id"));
    }
    @Test void frozenEntryWithNoCurrentConfigMustStillBlock() {
        setup();
        db.update("UPDATE "+EdhrForms.BINDING+" SET route_flow_process_config_id=999 WHERE id=15");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("数量"));
    }
    @Test void unpublishedDraftAndDisabledScopeStayUnusable() {
        setup();
        db.update("UPDATE "+EdhrForms.DEFINITION+" SET current_version_id=null");
        db.update("UPDATE "+EdhrForms.VERSION+" SET status='DRAFT'");
        db.update("UPDATE "+EdhrForms.SCOPE+" SET status='DISABLED', object_id='14|abc-009'");
        db.update("UPDATE "+EdhrForms.RULE+" SET decision='DENY'");
        collect(BATCH,Set.of(12L,14L));
        var ids=copy();
        var target=new EdhrSourceTables(db,8);
        assertNull(target.one(EdhrForms.DEFINITION,"1=1").get("current_version_id"));
        assertEquals("DRAFT",target.one(EdhrForms.VERSION,"id=?",ids.get(EdhrForms.VERSION,22)).get("status"));
        assertEquals("114|"+reports.report("abc-009"),target.one(EdhrForms.SCOPE,"status='DISABLED'").get("object_id"));
        assertEquals("DENY",target.one(EdhrForms.RULE,"1=1").get("decision"));
    }
    @Test void noScopeOrCandidateIsNotAnImplicitGrant() {
        setup();
        db.update("UPDATE "+EdhrForms.BINDING+" SET permission_scope_id=null,candidate_source_type=null,candidate_source_ids=null");
        String json=BATCH.replace("\"permissionScopeId\":31,","")
                .replace("\"candidateSourceType\":\"USERS\",\"candidateSourceIds\":[2125979368110449833],","");
        collect(json,Set.of(12L));
        var ids=copy();
        var root=parse(json);
        forms.remapConfig(root,ids);
        assertFalse(root.at("/batchRecordReports/0").has("permissionScopeId"));
        assertFalse(root.at("/formBindings/0").has("candidateSourceIds"));
        var target=new EdhrSourceTables(db,8);
        assertTrue(target.find(EdhrForms.RULE,"1=1").isEmpty());
        assertTrue(target.find(EdhrForms.SCOPE,"1=1").isEmpty());
        assertEquals(2,target.find(EdhrForms.BINDING,"permission_scope_id IS NULL AND candidate_source_ids IS NULL").size());
    }
    @Test void currentPointerIsNotReplacedByBoundVersion() {
        setup();
        db.update("INSERT INTO "+EdhrForms.VERSION+"(id,definition_id,status,child_form_member_count,route_id) VALUES(23,21,'APPROVED',0,11)");
        db.update("UPDATE "+EdhrForms.DEFINITION+" SET current_version_id=23");
        collect();
        var ids=copy();
        var target=new EdhrSourceTables(db,8);
        assertEquals(ids.get(EdhrForms.VERSION,23),target.one(EdhrForms.DEFINITION,"1=1").get("current_version_id"));
        assertEquals(ids.get(EdhrForms.VERSION,22),target.one(EdhrForms.BINDING,"form_slot_type='MAIN'").get("batch_record_version_id"));
    }
    @Test void wrongDefinitionStillFails() {
        setup();
        db.update("UPDATE "+EdhrForms.VERSION+" SET definition_id=999");
        assertThrows(ErpOperationRejectedException.class,this::collect);
    }
    @Test void rejectsDynamicContent() {
        assertThrows(ErpOperationRejectedException.class,() -> EdhrStaticReports.checkStatic(parse("{\"nested\":[{\"apiUrl\":\"external\"}]}")));
    }
    @Test void invalidDeviceGroupValueFailsBeforeFastjsonConversion() {
        var steps=tree("""
                [{"routeProcessId":12,"processId":5,"deviceSelectionGroups":[{"deviceIds":[4,"04"]}],
                "lossReasons":[],"parameterRules":[]}]
                """);
        var error=assertThrows(ErpOperationRejectedException.class,() -> new EdhrProduction(steps));
        assertTrue(error.getMessage().contains("工序 12.deviceSelectionGroups[0].deviceIds[1]"));
    }
    @Test void deviceSnapshotAndParameterFingerprintFollowTheMappedProcess() {
        checkDeviceMapping("4");
        checkDeviceMapping("\"4\"");
    }
    private void checkDeviceMapping(String device) {
        String p="[{\"parameterCode\":\"P01\",\"parameterName\":\"温度\",\"standardText\":\"25\",\"valueType\":\"INTEGER\",\"sort\":1}]";
        String old=MesProCraftParameters.fingerprint(5L,JSON.parseArray(p));
        var steps=tree("""
                [{"routeProcessId":12,"processId":5,"craftId":"2125979368110449833","craftDeviceIds":[4],"craftFingerprint":"%s",
                "deviceSelectionGroups":[{"deviceIds":[4]}],"lossReasons":[],"parameterRules":[{"deviceId":4,"processId":5,
                "routeProcessId":12,"parameterCode":"P01","parameterName":"温度","standardText":"25","valueType":"INTEGER","sort":1}]}]
                """.formatted(old).replace("[4]","["+device+"]").replace("\"deviceId\":4","\"deviceId\":"+device));
        var plan=new EdhrProduction(steps);
        Ids ids=(table,id) -> id+100;
        String raw="{\"4\":{\"deviceId\":"+device+",\"deviceCode\":\"C4\",\"deviceName\":\"设备\"}}";
        assertEquals(104,parse(plan.identities(raw,DigestUtil.sha256Hex(raw),ids)).at("/104/deviceId").longValue());
        assertThrows(ErpOperationRejectedException.class,() -> plan.identities(raw,"stale",ids));
        assertThrows(ErpOperationRejectedException.class,() -> plan.identities("{}",DigestUtil.sha256Hex("{}"),ids));
        remapProcessIdentities(steps,ids);
        plan.remapResources(steps,ids);
        assertEquals("2125979368110449933",steps.at("/0/craftId").asText());
        assertEquals(104,steps.at("/0/parameterRules/0/deviceId").longValue());
        assertEquals(104,steps.at("/0/deviceSelectionGroups/0/deviceIds/0").longValue());
        assertEquals(104,steps.at("/0/craftDeviceIds/0").longValue());
        assertEquals(112,steps.at("/0/parameterRules/0/routeProcessId").longValue());
        assertEquals(MesProCraftParameters.fingerprint(105L,JSON.parseArray(p)),steps.at("/0/craftFingerprint").asText());
    }
    @Test void unionDeduplicatesOnlyIdenticalSourceKeysAndKeepsPerRouteTransform() {
        var a=new EdhrSourceGraph.Table("rows",List.of(Map.of("id",1L)),Map.of(),Set.of(),Set.of("tag"),(r,i) -> Map.of("tag","A"));
        var b=new EdhrSourceGraph.Table("rows",List.of(Map.of("id",1L),Map.of("id",2L)),Map.of(),Set.of(),Set.of("tag"),(r,i) -> Map.of("tag","B"));
        var union=EdhrPlan.merge(List.of(a,b));
        assertEquals(2,union.rows().size());
        assertEquals("B",union.values(union.rows().get(1),(t,id) -> id).get("tag"));
        assertThrows(ErpOperationRejectedException.class,() -> EdhrPlan.merge(List.of(a,new EdhrSourceGraph.Table("rows",List.of(),Map.of(),Set.of()))));
    }
}
