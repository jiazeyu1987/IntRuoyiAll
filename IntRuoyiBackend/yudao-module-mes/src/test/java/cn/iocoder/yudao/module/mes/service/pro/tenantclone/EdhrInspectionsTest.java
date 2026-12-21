package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner.Destination;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrInspections.*;
import static org.junit.jupiter.api.Assertions.*;

class EdhrInspectionsTest {
    private final JdbcTemplate db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()
            +";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","sa",""));
    private final EdhrSourceTables source=new EdhrSourceTables(db,7);
    private final Set<Long> machines=new TreeSet<>();
    private void table(String name,String fields) {
        db.execute("CREATE TABLE "+name+"(id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT DEFAULT 7, deleted INT DEFAULT 0,"+fields+")");
    }
    @BeforeEach void setup() {
        table(QA,"owner_module varchar,dcc_project_code_id bigint,current_version_id bigint");
        table(VERSION,"regulation_id bigint,lifecycle_status varchar,snapshot_json varchar");
        table(PROCESS,"regulation_version_id bigint");
        table(ITEM,"regulation_version_id bigint,qa_process_id bigint");
        table(SET,"set_code varchar,set_status varchar,current_version_id bigint");
        table(SET_VERSION,"set_id bigint,lifecycle_status varchar");
        table(MEMBER,"set_version_id bigint,sort int,regulation_id bigint,regulation_version_id bigint");
        table(BINDING,"product_dcc_project_code_id bigint,binding_status varchar,scope_code varchar,common_regulation_set_id bigint,"
                +"common_regulation_set_version_id bigint,regulation_id bigint,regulation_version_id bigint,idempotency_key varchar");
        db.update("INSERT INTO "+QA+"(id,owner_module,dcc_project_code_id,current_version_id) VALUES (1,'MES_QA',70,10),(2,'MES_QA_COMMON',null,21),(3,'MES_QA_COMMON',null,30)");
        db.update("INSERT INTO "+VERSION+"(id,regulation_id,lifecycle_status,snapshot_json) VALUES "
                +"(10,1,'PUBLISHED','{\"regulationId\":1,\"dccProjectCodeId\":70,\"commonRegulationVersionIds\":[20,30]}'),"
                +"(20,2,'RETIRED','{\"regulationId\":2,\"processes\":[{\"items\":[{\"equipmentOptions\":[{\"equipmentId\":50}]}]}]}'),"
                +"(21,2,'PUBLISHED','{\"regulationId\":2}'),(30,3,'PUBLISHED','{\"regulationId\":3}')");
        for (long version:List.of(10L,20L,21L,30L)) {
            db.update("INSERT INTO "+PROCESS+"(id,regulation_version_id) VALUES(?,?)",100+version,version);
            db.update("INSERT INTO "+ITEM+"(regulation_version_id,qa_process_id) VALUES(?,?)",version,100+version);
        }
        db.update("INSERT INTO "+SET+"(id,set_code,set_status,current_version_id) VALUES (4,'QA-COMMON-PROJECT-70','ENABLED',40)");
        db.update("INSERT INTO "+SET_VERSION+"(id,set_id,lifecycle_status) VALUES (40,4,'PUBLISHED')");
        db.update("INSERT INTO "+MEMBER+"(set_version_id,sort,regulation_id,regulation_version_id) VALUES (40,20,3,30),(40,10,2,20)");
        db.update("INSERT INTO "+BINDING+"(product_dcc_project_code_id,binding_status,scope_code,common_regulation_set_id,common_regulation_set_version_id,regulation_id,regulation_version_id,idempotency_key) "
                +"VALUES (70,'ENABLED','COMMON_PACKAGING',4,40,2,20,'old'),(70,'DISABLED','COMMON_PACKAGING',4,40,2,21,'history')");
    }
    private void collect() {
        var plan=new EdhrInspections(source,Set.of(70L),machines);
        plan.collect(source);
    }
    @Test void missingInspectionPlanLeavesEmptyTablesEvenWhenLinking() {
        new EdhrInspections(source,Set.of(71L),machines).collect(source);
        for (var table:source.tables) assertTrue(table.rows().isEmpty());
        copy();
    }
    @Test void draftWithoutCurrentVersionOrChecksStaysUnpublished() {
        db.update("INSERT INTO "+QA+"(id,owner_module,dcc_project_code_id) VALUES(5,'MES_QA',71)");
        db.update("INSERT INTO "+VERSION+"(id,regulation_id,lifecycle_status) VALUES(50,5,'DRAFT')");
        new EdhrInspections(source,Set.of(71L),machines).collect(source);
        var ids=copy();
        var copy=new EdhrSourceTables(db,8);
        assertNull(copy.one(QA,"dcc_project_code_id=72").get("current_version_id"));
        assertNull(copy.one(VERSION,"regulation_id=? AND lifecycle_status='DRAFT'",ids.get(QA,5)).get("snapshot_json"));
        assertTrue(copy.find(ITEM,"1=1").isEmpty());
    }
    private EdhrRowCopy copy() {
        var ids=new EdhrRowCopy(db,7,new Destination(8,Map.of("dcc_project_code",Map.of(70L,71L,71L,72L),EdhrRecipe.MACHINE,Map.of(50L,51L))),5);
        Map<String,EdhrSourceGraph.Table> tables=new LinkedHashMap<>();
        for (var t:source.tables) {
            tables.put(t.name(),t);
            if (!t.rows().isEmpty()) ids.write(t,t.rows().get(0).keySet().stream().filter(k -> !k.equals("id")).toList());
        }
        EdhrInspections.validate(source.tables,ids);
        EdhrInspections.link(db,tables,ids,8);
        return ids;
    }
    @Test void frozenAndCurrentVersionsRemainDistinctAfterCopy() {
        collect();
        assertEquals(Set.of(50L),machines);
        var ids=copy();
        var copy=new EdhrSourceTables(db,8);
        var product=EdhrRecipe.parse((String)copy.one(VERSION,"id=?",ids.get(VERSION,10)).get("snapshot_json"));
        assertEquals(71,product.get("dccProjectCodeId").asLong());
        assertEquals(ids.get(VERSION,20),product.at("/commonRegulationVersionIds/0").asLong());
        assertEquals(ids.get(VERSION,30),product.at("/commonRegulationVersionIds/1").asLong());
        var retired=EdhrRecipe.parse((String)copy.one(VERSION,"id=? AND lifecycle_status='RETIRED'",ids.get(VERSION,20)).get("snapshot_json"));
        assertEquals(51,retired.at("/processes/0/items/0/equipmentOptions/0/equipmentId").asLong());
        assertEquals(ids.get(VERSION,21),copy.one(QA,"id=?",ids.get(QA,2)).get("current_version_id"));
        assertEquals(ids.get(SET_VERSION,40),copy.one(SET,"set_code='QA-COMMON-PROJECT-71'").get("current_version_id"));
        var binding=copy.one(BINDING,"product_dcc_project_code_id=71");
        assertEquals(ids.get(VERSION,20),binding.get("regulation_version_id"));
        assertNull(binding.get("idempotency_key"));
        assertEquals(2,copy.find(MEMBER,"set_version_id=?",ids.get(SET_VERSION,40)).size());
        assertEquals(21L,source.one(QA,"id=2").get("current_version_id"));
    }
    @Test void rejectsVersionReordering() {
        db.update("UPDATE "+MEMBER+" SET sort=5 WHERE regulation_id=3");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("顺序"));
    }
    @Test void anotherTenantCannotSupplyTheCurrentVersion() {
        db.update("UPDATE "+VERSION+" SET tenant_id=9 WHERE id=21");
        assertThrows(ErpOperationRejectedException.class,this::collect);
    }
    @Test void rejectsCrossVersionProcess() {
        db.update("UPDATE "+ITEM+" SET qa_process_id=121 WHERE regulation_version_id=20");
        assertTrue(assertThrows(ErpOperationRejectedException.class,this::collect).getMessage().contains("同一版本"));
    }
}
