package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MesReleasedFormCellValidationTest {
    private final MesProBatchRecordExecutionFieldAuditServiceImpl service = new MesProBatchRecordExecutionFieldAuditServiceImpl();
    private String snapshot(String type, String constraints) {
        return "{\"fields\":[{\"fieldPath\":\"form.value\",\"fieldKey\":\"value\",\"rowIndex\":0,\"columnIndex\":1,\"valueType\":\"" + type + "\",\"required\":true,\"component\":\"input-text\",\"constraints\":" + constraints + "}]}";
    }
    @Test void queriesFormalCellsAndExcludesSignatureFormulaAndSlots() {
        var ds = new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:releasedcells;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE mes_pro_edhr_batch_execution(id bigint,tenant_id bigint,deleted int,route_snapshot_json varchar)");
        jdbc.execute("CREATE TABLE mes_pro_batch_record_execution(id bigint,tenant_id bigint,batch_execution_id bigint,deleted int,execution_snapshot_json varchar,cell_values_json varchar)");
        jdbc.execute("CREATE TABLE mes_pro_edhr_batch_execution_task(execution_id bigint,tenant_id bigint,batch_execution_id bigint,node_type varchar,batch_record_report_id varchar,batch_record_definition_id bigint,batch_record_version_id bigint,route_process_id bigint,process_name varchar,deleted int)");
        String route = "{\"configSnapshots\":{\"batchUseConfigs\":[{\"routeProcessId\":7,\"batchRecordReports\":[{\"batchRecordReportId\":\"R\",\"batchRecordDefinitionId\":8,\"batchRecordVersionId\":9}]}]}}";
        String frozen = "{\"fields\":[{\"fieldKey\":\"manual\",\"fieldPath\":\"manual\",\"rowIndex\":0,\"columnIndex\":0,\"valueType\":\"STRING\"},{\"fieldKey\":\"sign\",\"rowIndex\":0,\"columnIndex\":1,\"valueType\":\"SIGNATURE\",\"component\":\"signature\"},{\"fieldKey\":\"calc\",\"rowIndex\":0,\"columnIndex\":2,\"valueType\":\"NUMBER\"}],\"layout\":{\"rows\":{\"0\":{\"cells\":{\"0\":{\"fillForm\":{\"field\":\"manual\"}},\"1\":{\"fillForm\":{\"field\":\"sign\"}},\"2\":{\"fillForm\":{\"field\":\"calc\"},\"text\":\"=1+1\"}}}}}}";
        jdbc.update("INSERT INTO mes_pro_edhr_batch_execution VALUES(1,1,0,?)",route);
        jdbc.update("INSERT INTO mes_pro_batch_record_execution VALUES(10,1,1,0,?, '[]')",frozen);
        jdbc.update("INSERT INTO mes_pro_edhr_batch_execution_task VALUES(10,1,1,'ROUTE_FORM','R',8,9,7,'工序',0)");
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            var provider = new MesReleasedFormCellFields(jdbc,service);
            var view = new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO();
            var fields = provider.fields(1L,view);
            assertEquals(1, fields.size());
            fields.get(0).apply().accept("corrected");
            assertEquals("corrected",view.getReleasedFormCorrections().get("10:0:0"));
            jdbc.update("UPDATE mes_pro_edhr_batch_execution SET route_snapshot_json=?",route.replace("batchRecordReports","formBindings"));
            assertTrue(provider.fields(1L,view).isEmpty());
            assertEquals("[]", jdbc.queryForObject("SELECT cell_values_json FROM mes_pro_batch_record_execution",String.class));
        } finally { cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear(); }
    }
    @Test void frozenBindingNeverUsesFormSlots() throws Exception {
        String formal = "{\"configSnapshots\":{\"batchUseConfigs\":[{\"routeProcessId\":7,\"batchRecordReports\":[{\"batchRecordReportId\":\"R\",\"batchRecordDefinitionId\":8,\"batchRecordVersionId\":9}]}]}}";
        assertTrue(MesReleasedFormCellFields.formalBinding(formal,7,"R",8,9));
        assertFalse(MesReleasedFormCellFields.formalBinding(formal.replace("batchRecordReports","formBindings"),7,"R",8,9));
        assertFalse(MesReleasedFormCellFields.formalBinding(formal,7,"R",8,10));
    }
    @Test void reusesFrozenNumberBoundsAndTypeChecks() {
        String frozen = snapshot("NUMBER", "{\"min\":1,\"max\":5}");
        assertDoesNotThrow(() -> service.validateReleasedCellValue(frozen,"form.value","value",0,1,3));
        assertThrows(RuntimeException.class, () -> service.validateReleasedCellValue(frozen,"form.value","value",0,1,6));
        assertThrows(RuntimeException.class, () -> service.validateReleasedCellValue(frozen,"form.value","value",0,1,"3"));
    }
    @Test void excludesSignatureAndUndeclaredCells() {
        assertThrows(RuntimeException.class, () -> service.validateReleasedCellValue(snapshot("SIGNATURE","{}"),"form.value","value",0,1,"signed"));
        assertThrows(RuntimeException.class, () -> service.validateReleasedCellValue(snapshot("STRING","{}"),"form.value","other",0,1,"text"));
    }
    @Test void reusesFrozenStringAndDateConstraints() {
        assertThrows(RuntimeException.class, () -> service.validateReleasedCellValue(snapshot("STRING","{\"maxLength\":2}"),"form.value","value",0,1,"long"));
        assertThrows(RuntimeException.class, () -> service.validateReleasedCellValue(snapshot("DATE","{}"),"form.value","value",0,1,"invalid-date"));
    }
}
