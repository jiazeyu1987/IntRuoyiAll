package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import java.util.*;

/** Formal ROUTE_FORM cell corrections; formBindings are intentionally excluded. */
@Component @RequiredArgsConstructor
public class MesReleasedFormCellFields implements MesReleasedCorrectionFieldProvider {
    private final JdbcTemplate jdbc;
    private final MesProBatchRecordExecutionFieldAuditServiceImpl validator;
    public List<MesReleasedCorrectionField> fields(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        List<MesReleasedCorrectionField> result = new ArrayList<>();
        long tenant = TenantContextHolder.getRequiredTenantId();
        jdbc.query("SELECT e.id,e.execution_snapshot_json,e.cell_values_json,t.process_name,t.batch_record_report_id,t.batch_record_definition_id,t.batch_record_version_id,b.route_snapshot_json,t.route_process_id FROM mes_pro_batch_record_execution e JOIN mes_pro_edhr_batch_execution_task t ON t.execution_id=e.id AND t.tenant_id=e.tenant_id AND t.batch_execution_id=e.batch_execution_id JOIN mes_pro_edhr_batch_execution b ON b.id=e.batch_execution_id AND b.tenant_id=e.tenant_id AND b.deleted=0 WHERE e.tenant_id=? AND e.batch_execution_id=? AND t.node_type='ROUTE_FORM' AND t.batch_record_report_id IS NOT NULL AND t.batch_record_definition_id IS NOT NULL AND t.batch_record_version_id IS NOT NULL AND e.deleted=0 AND t.deleted=0", rs -> {
            try { if (formalBinding(rs.getString(8), rs.getLong(9), rs.getString(5), rs.getLong(6), rs.getLong(7))) extract(result, rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), view); }
            catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException("正式批记录模板快照无法解析", ex); }
        }, tenant, batchId);
        return result;
    }
    static boolean formalBinding(String route, long routeProcess, String report, long definition, long version) throws com.fasterxml.jackson.core.JsonProcessingException {
        var configs = JsonUtils.getObjectMapper().readTree(route).path("configSnapshots").path("batchUseConfigs");
        if (!configs.isArray()) throw new ServiceException(409,"批次缺少冻结工序绑定配置");
        for (var process : configs) {
            if (process.path("routeProcessId").asLong() != routeProcess) continue;
            for (var binding : process.path("batchRecordReports"))
                if (report.equals(binding.path("batchRecordReportId").asText()) && definition == binding.path("batchRecordDefinitionId").asLong() && version == binding.path("batchRecordVersionId").asLong()) return true;
        }
        return false;
    }
    private void extract(List<MesReleasedCorrectionField> out, long executionId, String snapshot, String values, String processName, MesTeamLeaderActiveOrderDetailRespVO view) throws com.fasterxml.jackson.core.JsonProcessingException {
        var root = JsonUtils.getObjectMapper().readTree(snapshot); var cells = JsonUtils.getObjectMapper().readTree(values);
        if (!root.path("fields").isArray() || !cells.isArray()) throw new ServiceException(409, "正式批记录缺少字段或单元格快照");
        Map<String,com.fasterxml.jackson.databind.JsonNode> current = new HashMap<>(); for (var c: cells) current.put(c.path("rowIndex").asInt()+":"+c.path("columnIndex").asInt(), c.get("value"));
        for (var f: root.path("fields")) {
            String component=f.path("component").asText("");
            int row=f.path("rowIndex").asInt(), col=f.path("columnIndex").asInt(); String key=executionId+":"+row+":"+col;
            var cell = root.path("layout").path("rows").path(String.valueOf(row)).path("cells").path(String.valueOf(col));
            var fill = cell.path("fillForm");
            if (!fill.path("field").asText().equals(f.path("fieldKey").asText()) || !fill.hasNonNull("field")) continue;
            if ("signature".equalsIgnoreCase(component) || !Set.of("STRING","NUMBER","BOOLEAN","DATE","DATETIME").contains(f.path("valueType").asText()) || f.path("readonly").asBoolean() || f.path("disabled").asBoolean() || fill.path("readonly").asBoolean() || fill.path("disabled").asBoolean() || cell.hasNonNull("formula") || cell.path("text").asText().startsWith("=") || cell.hasNonNull("dataSource")) continue;
            var valueNode = current.containsKey(row+":"+col) ? current.get(row+":"+col) : f.has("defaultValue") ? f.get("defaultValue") : f.get("value");
            Object original = JsonUtils.getObjectMapper().convertValue(valueNode, Object.class);
            List<MesReleasedCorrectionField.Option> options = new ArrayList<>();
            for (var option : f.path("options")) {
                var optionValue = option.isObject() ? option.get("value") : option;
                if (optionValue == null || !optionValue.isValueNode()) throw new ServiceException(409,"冻结表单选项缺少有效值");
                options.add(new MesReleasedCorrectionField.Option(JsonUtils.getObjectMapper().convertValue(optionValue,Object.class),option.isObject() ? option.path("label").asText(optionValue.asText()) : option.asText()));
            }
            String type=!options.isEmpty() ? "select" : switch(f.path("valueType").asText()) { case "NUMBER" -> "number"; case "BOOLEAN" -> "boolean"; case "DATE","DATETIME" -> "text"; default -> "text"; };
            out.add(new MesReleasedCorrectionField(JsonUtils.toJsonString(key), "批记录 / "+processName+" / 执行"+executionId, f.path("label").asText(f.path("fieldKey").asText()), type, original, options, null, true, "正式批记录单元格发生更正，需重新评估原放行结论", v -> {
                validator.validateReleasedCellValue(snapshot, f.path("fieldPath").asText(), f.path("fieldKey").asText(), row, col, v);
                if (!options.isEmpty() && options.stream().noneMatch(o -> Objects.equals(o.value(),v))) throw new ServiceException(400,"请选择正式模板冻结的选项");
            }, v -> view.getReleasedFormCorrections().put(key,v)));
        }
    }
}
