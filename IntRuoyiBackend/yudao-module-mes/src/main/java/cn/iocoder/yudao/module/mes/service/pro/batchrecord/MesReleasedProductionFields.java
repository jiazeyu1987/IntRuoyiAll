package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import org.springframework.stereotype.Component;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import lombok.RequiredArgsConstructor;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import java.util.function.Consumer;

/** Corrections affect this batch's detached production view only. */
@Component
@RequiredArgsConstructor
public class MesReleasedProductionFields implements MesReleasedCorrectionFieldProvider {
    private final JdbcTemplate jdbc;
    public List<MesReleasedCorrectionField> fields(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        List<MesReleasedCorrectionField> fields = new ArrayList<>();
        for (var process : safe(view.getProcesses())) for (var submission : safe(process.getSubmissions())) {
            String group = "生产 / " + process.getProcessName() + " / 提交" + submission.getEventId();
            String prefix = JsonUtils.toJsonString(Arrays.asList("production", process.getRouteProcessId(), submission.getEventId()));
            submission.setCurrentOutputQuantity(submission.getOriginalOutputQuantity());
            submission.setCurrentLossQuantity(submission.getOriginalLossQuantity());
            long owners = jdbc.queryForObject("SELECT COUNT(DISTINCT active_order_id) FROM mes_pro_process_pool_report_allocation WHERE tenant_id=? AND event_id=? AND lifecycle_status='CURRENT' AND deleted=0", Long.class, TenantContextHolder.getRequiredTenantId(), submission.getEventId());
            String blocked = owners != 1 || submission.getSubmittedQuantity() == null || submission.getOriginalOutputQuantity() == null || submission.getSubmittedQuantity().compareTo(submission.getOriginalOutputQuantity()) != 0
                    ? "该生产事件存在跨订单分配或数量来源不完整，不能安全重算本批次数量" : null;
            var reasons = jdbc.queryForList("SELECT id,reason_code,reason_name,enabled FROM mes_pro_process_pool_defect_reason WHERE tenant_id=? AND route_process_id=? AND reason_type='LOSS' AND deleted=0", TenantContextHolder.getRequiredTenantId(), process.getRouteProcessId());
            reasons.add(new HashMap<>(Map.of("id", -1L, "reason_code", "SYSTEM_OTHER_LOSS", "reason_name", "其他损耗", "enabled", true)));
            var options = reasons.stream().filter(r -> Boolean.TRUE.equals(r.get("enabled")) || (r.get("enabled") instanceof Number n && n.intValue() == 1)).map(r -> new MesReleasedCorrectionField.Option(((Number) r.get("id")).longValue(), (String) r.get("reason_name"))).toList();
            Map<String,Object> original = new LinkedHashMap<>();
            original.put("outputQuantity", submission.getOriginalOutputQuantity());
            original.put("lossDetails", safe(submission.getLossDetails()).stream().map(l -> {
                Map<String,Object> row = new LinkedHashMap<>();
                row.put("reasonId", l.getReasonId()); row.put("quantity", l.getQuantity());
                row.put("reasonCode", l.getReasonCode()); row.put("reasonName", l.getReasonName());
                return row;
            }).toList());
            original.put("materials", safe(submission.getMaterials()).stream().map(m -> Map.of("materialId", m.getMaterialId(), "outputQuantity", m.getOutputQuantity(), "lossQuantity", m.getLossQuantity())).toList());
            fields.add(new MesReleasedCorrectionField(JsonUtils.toJsonString(prefix + ":quantities"), group, "生产数量、物料产量及损耗明细", "production_quantities", original, options, blocked, true, "生产数量发生更正，需重新评估原放行结论", value -> {
                validateQuantities(value, original, options);
                for (Object raw : (List<?>) ((Map<?,?>) value).get("lossDetails")) {
                    @SuppressWarnings("unchecked") Map<String,Object> row = (Map<String,Object>) raw;
                    var reason = reasons.stream().filter(r -> identifier(r.get("id")) == identifier(row.get("reasonId"))).findFirst().orElseThrow();
                    row.put("reasonCode", reason.get("reason_code"));
                    row.put("reasonName", reason.get("reason_name"));
                }
            }, value -> {
                Map<?,?> payload = (Map<?,?>) value;
                BigDecimal output = decimal(payload.get("outputQuantity"));
                submission.setCurrentOutputQuantity(output).setSubmittedQuantity(output);
                List<MesTeamLeaderActiveOrderDetailRespVO.LossDetail> losses = new ArrayList<>();
                for (Object raw : (List<?>) payload.get("lossDetails")) {
                    Map<?,?> row = (Map<?,?>) raw;
                    long id = identifier(row.get("reasonId"));
                    losses.add(new MesTeamLeaderActiveOrderDetailRespVO.LossDetail().setReasonId(id).setReasonCode((String) row.get("reasonCode")).setReasonName((String) row.get("reasonName")).setQuantity(decimal(row.get("quantity"))));
                }
                submission.setLossDetails(losses).setCurrentLossQuantity(losses.stream().map(l -> l.getQuantity()).reduce(BigDecimal.ZERO, BigDecimal::add));
                for (Object raw : (List<?>) payload.get("materials")) {
                    Map<?,?> row = (Map<?,?>) raw;
                    var material = submission.getMaterials().stream().filter(m -> m.getMaterialId().equals(identifier(row.get("materialId")))).findFirst().orElseThrow();
                    material.setOutputQuantity(decimal(row.get("outputQuantity"))).setLossQuantity(decimal(row.get("lossQuantity")));
                }
                recalculate(process);
            }));
            for (var confirmation : safe(submission.getClearanceConfirmations()))
                fields.add(flag(group, prefix + ":confirmation:" + confirmation.getKey(), confirmation.getLabel(), confirmation.getConfirmed(), v -> confirmation.setConfirmed((Boolean) v)));
            for (var device : safe(submission.getDevices())) {
                deviceField(fields, group, prefix, process.getProcessId(), device);
                fields.add(flag(group, prefix + ":metering:" + device.getDeviceId(), device.getDeviceName() + "计量有效", device.getInMeteringValidityPeriod(), v -> device.setInMeteringValidityPeriod((Boolean) v)));
            }
            for (var material : safe(submission.getMaterials())) {
                String materialKey = prefix + ":material:" + material.getMaterialId();
                for (var confirmation : safe(material.getClearanceConfirmations()))
                    fields.add(flag(group, materialKey + ":confirmation:" + confirmation.getKey(), material.getMaterialName() + " · " + confirmation.getLabel(), confirmation.getConfirmed(), v -> confirmation.setConfirmed((Boolean) v)));
                for (var device : safe(material.getDevices())) {
                    deviceField(fields, group, materialKey, process.getProcessId(), device);
                    fields.add(flag(group, materialKey + ":metering:" + device.getDeviceId(), material.getMaterialName() + " · " + device.getDeviceName() + "计量有效", device.getInMeteringValidityPeriod(), v -> device.setInMeteringValidityPeriod((Boolean) v)));
                }
            }
        }
        return fields;
    }
    private void deviceField(List<MesReleasedCorrectionField> fields, String group, String prefix, Long processId,
            MesTeamLeaderActiveOrderDetailRespVO.SubmissionDeviceDetail device) {
        Long originalId = device.getDeviceId();
        var choices = jdbc.queryForList("SELECT DISTINCT d.id,d.device_code,d.device_name,d.enabled AS device_enabled,p.enabled AS process_enabled FROM mes_pro_process_pool_team_device d JOIN mes_pro_process_pool_team_process_device p ON p.device_id=d.id AND p.tenant_id=d.tenant_id WHERE d.tenant_id=? AND p.process_id=? AND d.deleted=0 AND p.deleted=0", TenantContextHolder.getRequiredTenantId(), processId);
        var options = choices.stream().filter(row -> enabled(row.get("device_enabled")) && enabled(row.get("process_enabled"))).map(row -> new MesReleasedCorrectionField.Option(deviceSnapshot(row.get("id"), row.get("device_code"), row.get("device_name")), row.get("device_code") + " · " + row.get("device_name"))).toList();
        String blocked = null;
        fields.add(new MesReleasedCorrectionField(JsonUtils.toJsonString(prefix + ":device:" + originalId), group, "实际使用设备 · " + device.getDeviceName(), "select", deviceSnapshot(originalId, device.getDeviceCode(), device.getDeviceName()), options, blocked, true, "实际使用设备发生变化，需评估原放行结论", value -> {
            if (options.stream().noneMatch(option -> Objects.equals(option.value(), value))) throw new ServiceException(400, "设备不属于当前工序正式配置");
        }, value -> {
            if (!(value instanceof String snapshot)) throw new ServiceException(409, "设备更正缺少已签署快照");
            Map<?,?> row = JsonUtils.parseObject(snapshot, Map.class);
            device.setDeviceId(identifier(row.get("id"))).setDeviceCode((String) row.get("code")).setDeviceName((String) row.get("name"));
        }));
    }
    static void validateQuantities(Object value, Map<String,Object> original, List<MesReleasedCorrectionField.Option> options) {
        if (!(value instanceof Map<?,?> payload) || !payload.keySet().equals(Set.of("outputQuantity", "lossDetails", "materials"))) throw new ServiceException(400, "生产数量结构无效");
        BigDecimal output = decimal(payload.get("outputQuantity"));
        if (output.signum() <= 0) throw new ServiceException(400, "完成数量必须大于零");
        if (!(payload.get("lossDetails") instanceof List<?> losses) || !(payload.get("materials") instanceof List<?> materials)) throw new ServiceException(400, "物料和损耗明细必须为列表");
        Set<Long> reasonIds = new HashSet<>();
        BigDecimal lossTotal = BigDecimal.ZERO;
        for (Object raw : losses) {
            if (!(raw instanceof Map<?,?> row) || !(row.keySet().equals(Set.of("reasonId", "quantity")) || row.keySet().equals(Set.of("reasonId", "quantity", "reasonCode", "reasonName")))) throw new ServiceException(400, "损耗明细结构无效");
            long id = identifier(row.get("reasonId"));
            if (!reasonIds.add(id) || options.stream().noneMatch(o -> ((Number)o.value()).longValue() == id)) throw new ServiceException(400, "损耗原因重复或不在正式工序配置内");
            BigDecimal quantity = decimal(row.get("quantity"));
            if (quantity.signum() < 0) throw new ServiceException(400, "损耗不能为负数");
            lossTotal = lossTotal.add(quantity);
        }
        Set<Long> expected = new HashSet<>();
        for (Object raw : (List<?>) original.get("materials")) expected.add(identifier(((Map<?,?>)raw).get("materialId")));
        Set<Long> actual = new HashSet<>();
        BigDecimal materialLoss = BigDecimal.ZERO;
        BigDecimal progress = null;
        for (Object raw : materials) {
            if (!(raw instanceof Map<?,?> row) || !row.keySet().equals(Set.of("materialId", "outputQuantity", "lossQuantity"))) throw new ServiceException(400, "物料数量结构无效");
            if (!actual.add(identifier(row.get("materialId")))) throw new ServiceException(400, "物料重复");
            BigDecimal materialOutput = decimal(row.get("outputQuantity"));
            if (materialOutput.signum() <= 0) throw new ServiceException(400, "物料产量必须大于零");
            progress = progress == null ? materialOutput : progress.min(materialOutput);
            BigDecimal loss = decimal(row.get("lossQuantity"));
            if (loss.signum() < 0) throw new ServiceException(400, "物料损耗不能为负数");
            materialLoss = materialLoss.add(loss);
        }
        if (progress != null && progress.compareTo(output) != 0) throw new ServiceException(400, "生产完成数量须等于各物料产量最小值");
        if (!expected.equals(actual)) throw new ServiceException(400, "必须保留原生产物料集合");
        if (!materials.isEmpty() && materialLoss.compareTo(lossTotal) != 0) throw new ServiceException(400, "物料损耗合计须与损耗明细合计一致");
    }
    static String deviceSnapshot(Object id, Object code, Object name) {
        Map<String,Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", id); snapshot.put("code", code); snapshot.put("name", name);
        return JsonUtils.toJsonString(snapshot);
    }
    static boolean enabled(Object value) { return Boolean.TRUE.equals(value) || value instanceof Number n && n.intValue() == 1; }
    // JSON clients keep BIGINT identifiers as strings to preserve all 64 bits.
    static long identifier(Object value) {
        if (!(value instanceof Number || value instanceof String)) throw new ServiceException(400, "标识必须是整数");
        try { return Long.parseLong(value.toString()); }
        catch (NumberFormatException ex) { throw new ServiceException(400, "标识不在有效整数范围内"); }
    }
    static BigDecimal decimal(Object value) {
        if (!(value instanceof Number)) throw new ServiceException(400, "数量必须为数字");
        try { return new BigDecimal(value.toString()); } catch (NumberFormatException e) { throw new ServiceException(400, "数量格式无效"); }
    }
    static <T> List<T> safe(List<T> values) { return values == null ? List.of() : values; }
    static void recalculate(MesTeamLeaderActiveOrderDetailRespVO.ProcessDetail process) {
        BigDecimal total = safe(process.getSubmissions()).stream().map(s -> s.getSubmittedQuantity() == null ? BigDecimal.ZERO : s.getSubmittedQuantity()).reduce(BigDecimal.ZERO, BigDecimal::add);
        process.setSubmittedQuantity(total);
        if (process.getRequiredQuantity() != null) {
            BigDecimal over = total.subtract(process.getRequiredQuantity()).max(BigDecimal.ZERO);
            process.setOverageQuantity(over).setQuantityConflict(over.signum() > 0);
        }
    }
    private MesReleasedCorrectionField flag(String group, String identity, String label, Boolean original, Consumer<Object> apply) {
        return new MesReleasedCorrectionField(JsonUtils.toJsonString(identity), group, label, "boolean", original,
            List.of(), null, true, "生产确认项发生更正，需评估原放行结论", value -> {
                if (!(value instanceof Boolean)) throw new ServiceException(400, "确认项必须为布尔值");
            }, apply);
    }
}
