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
        table(EdhrForms.BINDING,"""
                route_id bigint default 11,route_process_id bigint default 12,route_flow_process_config_id bigint default 13,
                use_type varchar default 'BATCH',instance_scope varchar default 'PROCESS',recordbook_enabled boolean default true,
                batch_record_report_id varchar, batch_record_definition_id bigint,batch_record_version_id bigint,permission_scope_id bigint,
                form_template_id bigint,last_published_template_version_id bigint,last_published_template_version_no varchar,
                form_binding_key varchar,candidate_source_type varchar,candidate_source_ids varchar,form_slot_type varchar,
                record_category varchar,report_sort int,record_category_snapshot_hash varchar,slot_config_snapshot_hash varchar
                """);
        db.update("INSERT INTO "+EdhrForms.BINDING+"(id,batch_record_report_id,batch_record_definition_id,batch_record_version_id,permission_scope_id,form_slot_type,record_category,report_sort) VALUES(15,'abc-009',21,22,31,'MAIN','BATCH_RECORD',1)");
        db.update("INSERT INTO "+EdhrForms.BINDING+"(id,form_template_id,last_published_template_version_id,last_published_template_version_no,form_binding_key,candidate_source_type,candidate_source_ids,form_slot_type,record_category,report_sort) VALUES(16,40,42,'V2','slot-A','USERS','2125979368110449833','LOSS_REPORT','INTERNAL_RECORD',2)");
        for (String t:List.of("mes_pro_edhr_process_form_permission_rule","mes_pro_edhr_work_task_assignment_rule",
                "mes_pro_batch_record_cell_link_rule","mes_pro_batch_record_repeat_row_group"))
            table(t,"route_process_id bigint,route_id bigint,batch_record_definition_id bigint,batch_record_version_id bigint");
        table(EdhrForms.DEFINITION,"current_version_id bigint");
        db.update("INSERT INTO "+EdhrForms.DEFINITION+"(id,current_version_id) VALUES(21,22)");
        table(EdhrForms.VERSION,"definition_id bigint,status varchar,child_form_member_count int,route_id bigint");
        db.update("INSERT INTO "+EdhrForms.VERSION+"(id,definition_id,status,child_form_member_count,route_id) VALUES(22,21,'APPROVED',0,11)");
        table(EdhrForms.REPORT,"batch_record_definition_id bigint,batch_record_version_id bigint,report_id varchar,report_code varchar,report_category_id varchar,sample_key varchar");
        db.update("INSERT INTO "+EdhrForms.REPORT+"(id,batch_record_definition_id,batch_record_version_id,report_id,report_code,report_category_id,sample_key) VALUES(25,21,22,'abc-009','EBR_old','cat','original')");
        table(EdhrForms.SCOPE,"object_type varchar,object_id varchar,status varchar");
        db.update("INSERT INTO "+EdhrForms.SCOPE+"(id,object_type,object_id,status) VALUES(31,'ROUTE_PROCESS_BATCH_RECORD','12|abc-009','ENABLED')");
        table(EdhrForms.RULE,"scope_id bigint,subject_type varchar,subject_id bigint,ability varchar,decision varchar,status varchar");
        db.update("INSERT INTO "+EdhrForms.RULE+"(id,scope_id,subject_type,subject_id,ability,decision,status) VALUES(32,31,'ROLE',33,'FILL','ALLOW','ENABLED')");
        table(EdhrForms.TEMPLATE,"template_id bigint,version_no varchar,template_name varchar,status varchar,source_file_content varbinary,recognized_schema_json varchar,jimu_schema_json varchar");
        db.update("INSERT INTO "+EdhrForms.TEMPLATE+"(id,template_id,version_no,template_name,status,source_file_content,recognized_schema_json,jimu_schema_json) VALUES(42,40,'V2','损耗','PUBLISHED',X'0061','[{}]','{\"rows\":[]}')");
        db.execute("CREATE TABLE jimu_report_category(id varchar primary key,name varchar,parent_id varchar,iz_leaf int,source_type varchar,create_by varchar,update_by varchar,tenant_id varchar,del_flag int,sort_no int)");
        db.update("INSERT INTO jimu_report_category(id,parent_id,tenant_id,del_flag) VALUES('cat','0','7',0)");
        db.execute("CREATE TABLE jimu_report_db(jimu_report_id varchar)");
        db.execute("CREATE TABLE jimu_report(id varchar primary key,code varchar unique,name varchar,note varchar,status varchar,type varchar,json_str varchar,create_by varchar,update_by varchar,del_flag int,template int,view_count int,css_str varchar,tenant_id varchar,update_count int,submit_form int,is_multi_sheet int)");
        db.update("INSERT INTO jimu_report(id,code,type,json_str,tenant_id,del_flag) VALUES('abc-009','EBR_old','cat','{\"rows\":[{}]}','7',0)");
    }
    private void collect() {
        forms.read(parse(BATCH));
        forms.collect(source,reports,11,List.of(Map.of("id",13L,"use_type","BATCH","route_process_id",12L)),Set.of(12L));
    }
    @Test void copiesBothKindsWithSeparateIdentitiesAndRebuildsPermissionAndHashes() {
        setup(); collect();
        var ids=new EdhrRowCopy(db,7,new Destination(8,Map.of(EdhrForms.ROUTE,Map.of(11L,111L),EdhrForms.STEP,Map.of(12L,112L),
                EdhrForms.CONFIG,Map.of(13L,113L),"system_role",Map.of(33L,133L),"system_users",Map.of(2125979368110449833L,2125979368110449933L))),5);
        reports.insert(8,5);
        for (var t:source.tables) ids.write(t,t.rows().get(0).keySet().stream().filter(k -> !k.equals("id")).toList());
        forms.link(db,ids,8,new HashSet<>());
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
    @Test void doesNotDropPublishedRepeatRows() {
        setup();
        db.update("INSERT INTO mes_pro_batch_record_repeat_row_group(batch_record_version_id) VALUES(22)");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("重复行规则"));
    }
    @Test void rejectsDanglingAuthorityBeforeAnyInsert() {
        setup(); db.update("UPDATE "+EdhrForms.SCOPE+" SET object_id='999|abc-009'");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("权限范围与正式绑定"));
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
    @Test void rejectsDynamicContentAndMissingApproval() {
        setup(); db.update("UPDATE "+EdhrForms.VERSION+" SET status='DRAFT'");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("当前已批准"));
        assertThrows(ErpOperationRejectedException.class,() -> EdhrStaticReports.checkStatic(parse("{\"nested\":[{\"apiUrl\":\"external\"}]}")));
    }
    @Test void deviceSnapshotAndParameterFingerprintFollowTheMappedProcess() {
        String p="[{\"parameterCode\":\"P01\",\"parameterName\":\"温度\",\"standardText\":\"25\",\"valueType\":\"INTEGER\",\"sort\":1}]";
        String old=MesProCraftParameters.fingerprint(5L,JSON.parseArray(p));
        var steps=tree("""
                [{"routeProcessId":12,"processId":5,"craftId":"2125979368110449833","craftDeviceIds":[4],"craftFingerprint":"%s",
                "deviceSelectionGroups":[{"deviceIds":[4]}],"lossReasons":[],"parameterRules":[{"deviceId":4,"processId":5,
                "routeProcessId":12,"parameterCode":"P01","parameterName":"温度","standardText":"25","valueType":"INTEGER","sort":1}]}]
                """.formatted(old));
        var plan=new EdhrProduction(steps);
        Ids ids=(table,id) -> id+100;
        String raw="{\"4\":{\"deviceId\":4,\"deviceCode\":\"C4\",\"deviceName\":\"设备\"}}";
        assertEquals(104,parse(plan.identities(raw,DigestUtil.sha256Hex(raw),ids)).at("/104/deviceId").longValue());
        assertThrows(ErpOperationRejectedException.class,() -> plan.identities(raw,"stale",ids));
        assertThrows(ErpOperationRejectedException.class,() -> plan.identities("{}",DigestUtil.sha256Hex("{}"),ids));
        plan.remapSteps(steps,ids);
        assertEquals("2125979368110449933",steps.at("/0/craftId").asText());
        assertEquals(104,steps.at("/0/parameterRules/0/deviceId").longValue());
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
