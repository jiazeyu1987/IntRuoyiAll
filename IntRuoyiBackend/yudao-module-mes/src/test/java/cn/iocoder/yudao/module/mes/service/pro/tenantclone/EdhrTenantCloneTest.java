package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner.Destination;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class EdhrTenantCloneTest {
    private final MesProRouteSnapshotCanonicalizer canonical = new MesProRouteSnapshotCanonicalizer();
    private static final String ROUTE = """
            {"routeId":11,"id":11,"routeVersionId":10,"configSnapshots":{
              "flowGraph":{"routeId":11,"nodes":[{"routeProcessId":12,"processId":13,"sopFileUrl":null,"workstationId":14}]},
              "products":{"15":{"routeId":11,"itemId":15}},
              "routeStartProductionLeaders":[{"candidateSourceType":"USERS","candidateSourceIds":[16],"productionLineId":11}],
              "scheduleConfigs":{"12":{"id":17,"routeVersionId":10,"routeProcessId":12,"creator":"16"}},
              "batchUseConfigs":[{"routeProcessId":12,"batchRecordBindingSnapshotExplicit":true,
                "batchRecordReports":[],"formBindings":[],"outputMaterialIds":[2125979368110449833],
                "outputMaterialQuantityFactors":{"2125979368110449833":3.125}}]}}
            """;
    private static final String QA = "{\"regulationId\":20,\"dccProjectCodeId\":21}";

    private EdhrRecipe parse(String route) {
        return new EdhrRecipe(canonical,11,route,canonical.sha256(route),QA);
    }

    @Test void remapsPublishedIdsIncludingNumericKeysWithoutRounding() throws Exception {
        var recipe = parse(ROUTE);
        EdhrRecipe.Ids ids = (table,id) -> id + 100;
        var published = recipe.publish(ids,122,Map.of(12L,117L));
        assertTrue(canonical.validate(111L,published.json()).ready());
        assertEquals(canonical.sha256(published.json()),published.digest());
        var json = new ObjectMapper();
        var root = json.readTree(published.json());
        assertEquals(122,root.path("routeVersionId").asLong());
        var configs = root.path("configSnapshots");
        assertEquals(115,configs.at("/products/115/itemId").asInt());
        assertEquals(117,configs.at("/scheduleConfigs/112/id").asLong());
        assertEquals("116",configs.at("/scheduleConfigs/112/creator").asText());
        assertEquals(116,configs.at("/routeStartProductionLeaders/0/candidateSourceIds/0").asLong());
        assertEquals(2125979368110449933L,configs.at("/batchUseConfigs/0/outputMaterialIds/0").asLong());
        assertEquals("3.125",configs.at("/batchUseConfigs/0/outputMaterialQuantityFactors/2125979368110449933").asText());
        assertEquals(121,json.readTree(recipe.qa(ids)).path("dccProjectCodeId").asInt());
        assertEquals(published,recipe.publish(ids,122,Map.of(12L,117L)));
    }

    @Test void activeVersionRequiresBothArraysButNotTheDraftEditorFlag() {
        String active=ROUTE.replace("\"batchRecordBindingSnapshotExplicit\":true,", "");
        assertNotEquals(ROUTE,active);
        assertEquals(0,parse(active).forms.records());
        assertEquals(0,parse(active).forms.slots());
        assertThrows(ErpOperationRejectedException.class,() -> parse(active.replace("formBindings","missingSlots")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(active.replace("batchRecordReports","missingReports")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(active.replace("\"batchRecordReports\":[]",
                "\"batchRecordReports\":[],\"reportId\":\"legacy-only\"")));
    }

    @Test void refusesMissingOrUnsupportedDependenciesRatherThanDroppingBindings() {
        for (String field : List.of("batchRecordReports","formBindings")) {
            String changed = ROUTE.replace(field + "\":[]",field + "\":[{\"reportId\":22}]");
            assertThrows(ErpOperationRejectedException.class,() -> parse(changed));
        }
        assertThrows(ErpOperationRejectedException.class,() -> parse(ROUTE.replace("[16]","[]")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(ROUTE.replace("formBindings","unbound")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(ROUTE.replace("batchRecordReports","notExplicit")));
        assertThrows(ErpOperationRejectedException.class,() -> new EdhrRecipe(canonical,11,ROUTE,"stale",QA));
        assertThrows(ErpOperationRejectedException.class,() -> parse(ROUTE).publish((table,id) -> id,122,Map.of()));
    }

    @Test void sharedMachineryAndQaStaySeparateFromTeamDeviceIds() throws Exception {
        String route=ROUTE.replace("\"configSnapshots\":{","\"configSnapshots\":{\"sharedSourceSnapshots\":{\"DEVICE:91\":{\"id\":91,\"workshopId\":4,\"machineryTypeId\":5}},");
        String qa="""
                {"processes":[{"items":[{"equipmentOptions":[{"equipmentId":91}]},
                 {"equipmentOptions":{"$ref":"$.processes[0].items[0].equipmentOptions"}}]}]}
                """;
        var recipe=new EdhrRecipe(canonical,11,route,canonical.sha256(route),qa);
        EdhrRecipe.Ids ids=(table,id) -> table.equals("mes_dv_machinery")?id+300:id+100;
        var published=EdhrRecipe.parse(recipe.publish(ids,122,Map.of(12L,117L)).json());
        assertEquals(391,published.at("/configSnapshots/sharedSourceSnapshots/DEVICE:391/id").longValue());
        assertEquals(104,published.at("/configSnapshots/sharedSourceSnapshots/DEVICE:391/workshopId").longValue());
        var inspection=EdhrRecipe.parse(recipe.qa(ids));
        assertEquals(391,inspection.at("/processes/0/items/0/equipmentOptions/0/equipmentId").longValue());
        assertEquals("$.processes[0].items[0].equipmentOptions",inspection.at("/processes/0/items/1/equipmentOptions/$ref").asText());
        assertThrows(ErpOperationRejectedException.class,() -> new EdhrRecipe(canonical,11,route,canonical.sha256(route),qa.replace("items[0]","items[8]")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(route.replace("DEVICE:91","DEVICE:92")));
    }

    @Test void tenantLibrariesArePreservedButExtraBusinessProjectsStillFailVerification() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        var db = new JdbcTemplate(ds);
        db.execute("CREATE TABLE dcc_project_code(id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT, library_scope VARCHAR(32), deleted INT)");
        db.update("INSERT INTO dcc_project_code(tenant_id,library_scope,deleted) VALUES(1,'PROJECT',0),(2,'QMS',0),(2,'GENERAL',0)");
        var source = db.queryForList("SELECT * FROM dcc_project_code WHERE tenant_id=1");
        var projects = new EdhrSourceGraph.Table("dcc_project_code", source, Map.of(), Set.of());
        var fields = List.of("tenant_id", "library_scope", "deleted");
        var destination = new Destination(2, Map.of());
        new EdhrRowCopy(db, 1, destination, 7).write(projects, fields);
        assertEquals(List.of("GENERAL", "PROJECT", "QMS"), db.queryForList(
                "SELECT library_scope FROM dcc_project_code WHERE tenant_id=2 ORDER BY library_scope", String.class));
        assertThrows(ErpOperationRejectedException.class, () -> new EdhrRowCopy(db, 1, destination, 7).write(projects, fields));
    }

    @Test void generatedIdsAreUsedAndAnUnresolvedReferenceRollsBackEarlierInserts() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        var db = new JdbcTemplate(ds);
        db.execute("CREATE TABLE step(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,leader_id BIGINT,deleted INT)");
        db.update("INSERT INTO step(id,tenant_id,leader_id,deleted) VALUES(10,1,40,0)");
        var rows = db.queryForList("SELECT * FROM step WHERE tenant_id=1");
        var table = new EdhrSourceGraph.Table("step",rows,Map.of("leader_id","system_users"),Set.of());
        var copy = new EdhrRowCopy(db,1,new Destination(2,Map.of("system_users",Map.of(40L,50L))),7);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        assertThrows(ErpOperationRejectedException.class,() -> tx.executeWithoutResult(status -> {
            copy.write(table,List.of("tenant_id","leader_id","deleted"));
            long id = copy.get("step",10L);
            assertNotEquals(10L,id);
            assertEquals(50L,db.queryForObject("SELECT leader_id FROM step WHERE tenant_id=2 AND id=?",Long.class,id));
            copy.get("step",99);
        }));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM step WHERE tenant_id=2",Integer.class));
        assertEquals(40L,db.queryForObject("SELECT leader_id FROM step WHERE tenant_id=1",Long.class));
    }
}
