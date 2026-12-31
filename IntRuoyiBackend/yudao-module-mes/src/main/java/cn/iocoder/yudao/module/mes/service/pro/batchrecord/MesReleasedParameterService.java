package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO.SubmissionDeviceParameterDetail;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MesReleasedParameterService {
    private final JdbcTemplate jdbc;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProEdhrReleaseTransactionMapper releases;
    private final MesProEdhrBatchActiveOrderDetailService details;
    private final MesMarketReleaseAccess access;
    private final MesProBatchRecordExecutionSignatureService signatures;

    public record Change(@NotNull @Positive Long batchId, @Pattern(regexp="[0-9a-f]{64}") @NotNull String fieldKey,
                         @NotNull @Min(0) Integer revision, @Size(max=512) @NotBlank String value,
                         @Size(max=512) @NotBlank String reason, @NotBlank String password) {}
    public record Entry(int revision, String beforeValue, String afterValue, String reason,
                        String actorName, LocalDateTime signedAt, Long signatureId, LocalDateTime completedAt) {}
    record Field(String identity, String group, SubmissionDeviceParameterDetail param) {}

    // Attach revisions only to the returned view, never to the signed source or a shared production event.
    public void present(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        var release = releases.selectByBatchExecutionId(batchId);
        boolean released = release != null && MesProEdhrReleaseServiceImpl.STATUS_RELEASED.equals(release.getReleaseStatus());
        var history = history(batchId);
        if (!released && history.isEmpty()) return;
        var fields = fields(view);
        var batch = batches.selectById(batchId);
        boolean editable = released && batch != null && allowsCorrection(batch.getStatus());
        for (var entry : fields.entrySet()) {
            var p = entry.getValue().param();
            var rows = history.remove(entry.getKey());
            if (editable) p.setCorrectionKey(entry.getKey());
            if (rows != null) p.setCorrectionHistory(rows);
        }
        if (!history.isEmpty()) throw new ServiceException(409, "更正历史无法关联到原始参数，请核对批记录");
    }

    // 保留无对应签名的修订行并明确报错，不能把它误认为未填写完成时间。
    static final String SIGNATURE_JOIN = """
            LEFT JOIN system_electronic_signature s ON s.id=r.signature_id AND s.tenant_id=r.tenant_id
            AND s.deleted=0 AND s.actor_id=r.actor_id AND s.module_code='MES' AND s.action_code='FIELD_CHANGE'
            """;

    static LocalDateTime signedAt(java.sql.ResultSet rs) throws java.sql.SQLException {
        var time = rs.getTimestamp("signed_at");
        if (time == null) throw new ServiceException(409, "更正历史缺少对应的电子签名，请核对原始记录");
        return time.toLocalDateTime();
    }

    static LocalDateTime completedAt(java.sql.ResultSet rs) throws java.sql.SQLException {
        return cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.completedAt(
                rs.getObject("business_occurred_at", LocalDateTime.class), signedAt(rs));
    }

    private Map<String,List<Entry>> history(Long batchId) {
        Map<String,List<Entry>> history = new HashMap<>();
        jdbc.query("SELECT r.field_key,r.revision,r.before_value,r.after_value,r.reason,r.actor_name,s.signed_at,"
                + "r.signature_id,s.business_occurred_at FROM mes_released_parameter_revision r " + SIGNATURE_JOIN
                + " WHERE r.tenant_id=? AND r.batch_id=? ORDER BY r.field_key,r.revision",
                rs -> { history.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(
                    new Entry(rs.getInt(2), rs.getString(3), rs.getString(4), rs.getString(5),
                            rs.getString(6), signedAt(rs), rs.getLong("signature_id"), completedAt(rs))); },
                TenantContextHolder.getRequiredTenantId(), batchId);
        return history;
    }

    static boolean allowsCorrection(Integer status) {
        return status != null && status != MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_VOIDED
                && status != MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN
                && status != MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_REJECTED;
    }

    static Map<String,Field> fields(MesTeamLeaderActiveOrderDetailRespVO view) {
        Map<String,Field> fields = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (var proc : view.getProcesses()) for (var submission : proc.getSubmissions()) {
            String group = "生产设备参数 / " + proc.getProcessName() + " / 提交" + submission.getEventId();
            for (var p : submission.getDeviceParameters())
                add(fields, ambiguous, group, proc.getRouteProcessId(), submission.getEventId(), null, p);
            for (var material : submission.getMaterials()) for (var p : material.getDeviceParameters())
                add(fields, ambiguous, group + " / " + material.getMaterialName(), proc.getRouteProcessId(), submission.getEventId(), material.getMaterialId(), p);
        }
        fields.keySet().removeAll(ambiguous);
        return fields;
    }

    private static void add(Map<String,Field> fields, Set<String> ambiguous, String group, Long process, Long event, Long material, SubmissionDeviceParameterDetail p) {
        String identity = JsonUtils.toJsonString(Arrays.asList(process,event,material,p.getDeviceId(),p.getDeviceCode(),p.getParameterCode()));
        String key = DigestUtil.sha256Hex(identity);
        Field existing = fields.putIfAbsent(key, new Field(identity, group, p));
        if (existing != null) {
            String reason = "原始记录中有重复的设备参数，无法唯一识别更正对象";
            existing.param().setCorrectionBlockedReason(reason);
            p.setCorrectionBlockedReason(reason);
            ambiguous.add(key);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void change(Change change) {
        long tenant = TenantContextHolder.getRequiredTenantId();
        long batchId = change.batchId();
        access.requireWritable(batchId);
        var batch = batches.selectByTenantIdAndIdForUpdate(tenant, batchId);
        var release = releases.selectByBatchExecutionId(batchId);
        if (batch == null || !allowsCorrection(batch.getStatus()) || release == null
                || !MesProEdhrReleaseServiceImpl.STATUS_RELEASED.equals(release.getReleaseStatus()))
            throw new ServiceException(409, "只能更正已上市放行且未冻结、未作废的批记录");
        var field = fields(MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(details.getReadableDetail(batchId))).get(change.fieldKey());
        if (field == null) throw new ServiceException(400, "当前批记录没有该设备参数");
        var entries = history(batchId).getOrDefault(change.fieldKey(), List.of());
        Entry last = entries.isEmpty() ? null : entries.get(entries.size()-1);
        int revision = last == null ? 0 : last.revision();
        if (revision != change.revision()) throw new ServiceException(409, "参数已由他人更正，请刷新后核对");
        var p = field.param();
        String before = last == null ? original(p) : last.afterValue();
        String after = change.value().trim();
        validateValue(p, before, after);
        String reason = change.reason().trim();
        String challenge = DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(
                "RELEASED_PARAMETER", tenant, batchId, release.getId(), field.identity(), revision, before, after, reason)));
        var signature = signatures.recordFieldChangeSignature(new MesProBatchRecordExecutionFieldAuditSignatureCommand()
                .setExecutionId(0L).setReasonCategory("RELEASED_PARAMETER").setReasonText(reason)
                .setPassword(change.password()).setSignatureChallengeHash(challenge));
        jdbc.update("INSERT INTO mes_released_parameter_revision (tenant_id,batch_id,field_key,revision,field_identity,"
                + "release_id,before_value,after_value,reason,actor_id,actor_name,signed_at,signature_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                tenant,batchId,change.fieldKey(),revision+1,field.identity(),release.getId(),before,after,reason,
                signature.getActorId(),signature.getActorName(),signature.getSignedAt(),signature.getSignatureId());
    }

    static String original(SubmissionDeviceParameterDetail p) {
        if (p.getTextValue() != null && !p.getTextValue().isBlank()) return p.getTextValue();
        return p.getValue() == null ? null : p.getValue().toPlainString();
    }

    static void validateValue(SubmissionDeviceParameterDetail p, String before, String after) {
        if (p.getValue() != null || p.getLowerLimit() != null || p.getUpperLimit() != null) {
            try {
                BigDecimal number = new BigDecimal(after);
                if (before != null && number.compareTo(new BigDecimal(before)) == 0)
                    throw new ServiceException(400, "参数值没有变化");
            } catch (NumberFormatException ex) { throw new ServiceException(400, "该设备参数需要填写数值"); }
        }
        if (Objects.equals(before, after)) throw new ServiceException(400, "参数值没有变化");
    }
}
