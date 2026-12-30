package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/** Released corrections are batch-specific versions, never mutations of shared signed evidence. */
@Service @RequiredArgsConstructor
public class MesReleasedRecordCorrectionService {
    private final JdbcTemplate jdbc;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProEdhrReleaseTransactionMapper releases;
    private final MesProEdhrBatchActiveOrderDetailService details;
    private final MesMarketReleaseAccess access;
    private final MesProBatchRecordExecutionSignatureService signatures;
    private final List<MesReleasedCorrectionFieldProvider> providers;

    public record Change(@NotNull @Positive Long batchId, @NotNull @Pattern(regexp="[0-9a-f]{64}") String fieldKey,
                         @NotNull @Min(0) Integer revision, @NotNull Object value,
                         @NotBlank @Size(max=512) String reason, @NotBlank String password) {}
    public record Entry(int revision, Object beforeValue, Object afterValue, String reason,
                        String actorName, LocalDateTime signedAt, Long signatureId, LocalDateTime completedAt) {}
    public record FieldView(String fieldKey, String identity, String group, String label, String type,
                            Object originalValue, Object currentValue, List<MesReleasedCorrectionField.Option> options,
                            String blockedReason, boolean reviewRequired, String reviewReason, int revision,
                            List<Entry> history) {}
    private record Revision(String identity, boolean reviewRequired, String reviewReason, Entry entry) {}
    public static String key(String identity) { return DigestUtil.sha256Hex(identity); }

    @Transactional(readOnly=true)
    public List<FieldView> list(Long batchId) {
        access.requireReadable(batchId);
        var view = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(details.getReadableDetail(batchId));
        return present(batchId, view);
    }

    @Transactional(readOnly=true)
    public List<FieldView> present(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        access.requireReadable(batchId);
        var release = releases.selectByBatchExecutionId(batchId);
        boolean released = release != null && "RELEASED".equals(release.getReleaseStatus());
        var history = history(batchId);
        if (!released && history.isEmpty()) return List.of();
        var batch = batches.selectById(batchId);
        String blocked = !released || batch == null || !MesReleasedParameterService.allowsCorrection(batch.getStatus())
                ? "当前批记录未上市放行、已冻结、已驳回或已作废，仅可查看更正历史" : null;
        var fields = fields(batchId, view);
        var parameterFields = MesReleasedParameterService.fields(view);
        var result = new ArrayList<FieldView>();
        boolean pendingReview = false;
        for (var item : fields.entrySet()) {
            String id = item.getKey(); var field = item.getValue();
            var rows = history.remove(id);
            List<Entry> entries = rows == null ? List.of() : rows.stream().map(Revision::entry).toList();
            Object current = entries.isEmpty() ? field.originalValue() : entries.get(entries.size()-1).afterValue();
            if (!entries.isEmpty()) {
                for (var row : rows) if (!JsonUtils.parseTree(row.identity()).equals(JsonUtils.parseTree(field.identity())))
                    throw new ServiceException(409, "更正历史与字段身份不一致，请核对原始记录");
                field.apply().accept(current);
            }
            var parameterField = parameterFields.get(id);
            if (parameterField != null) {
                var parameter = parameterField.param();
                parameter.setCorrectionKey(blocked == null ? id : null);
                parameter.setCorrectionHistory(entries.stream().map(e -> new MesReleasedParameterService.Entry(e.revision(),
                        e.beforeValue() == null ? null : e.beforeValue().toString(), e.afterValue().toString(),e.reason(),e.actorName(),e.signedAt(),e.signatureId(),e.completedAt())).toList());
            }
            boolean review = rows != null && rows.stream().anyMatch(Revision::reviewRequired);
            pendingReview |= review;
            result.add(new FieldView(id,field.identity(),field.group(),field.label(),field.type(),field.originalValue(),current,
                    field.options() == null ? List.of() : field.options(), blocked != null ? blocked : field.blockedReason(),
                    review || field.reviewRequired(),field.reviewReason(),entries.size(),entries));
        }
        if (!history.isEmpty()) throw new ServiceException(409, "更正历史无法关联到原始批记录字段，请核对记录");
        view.setReleasedCorrectionReviewRequired(pendingReview);
        view.setReleasedCorrections(result);
        return result;
    }

    private LinkedHashMap<String,MesReleasedCorrectionField> fields(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        var fields = new LinkedHashMap<String,MesReleasedCorrectionField>();
        // These identities deliberately match the original equipment history.
        for (var pair : MesReleasedParameterService.fields(view).entrySet()) {
            var original = pair.getValue(); var parameter = original.param();
            String value = MesReleasedParameterService.original(parameter);
            var field = new MesReleasedCorrectionField(original.identity(), original.group(), parameter.getDeviceName() + " · " + parameter.getParameterName(),
                    parameter.getValue()!=null || parameter.getLowerLimit()!=null || parameter.getUpperLimit()!=null ? "number" : "text",
                    value,List.of(),null,true,"生产设备参数已更正，需要重新评估原放行结论", candidate -> {
                        if (!(candidate instanceof String || candidate instanceof Number) || candidate.toString().isBlank() || candidate.toString().length()>512)
                            throw new ServiceException(400,"参数值必须为非空文字或数值，最多512字");
                        MesReleasedParameterService.validateValue(parameter, null, candidate.toString().trim());
                    }, candidate -> {
                        // The response keeps the signed reading intact; present attaches the actual revision history below.
                        parameter.setCorrectionKey(pair.getKey());
                    });
            fields.put(pair.getKey(), field);
        }
        for (var provider : providers) for (var field : provider.fields(batchId, view)) {
            String id = key(field.identity());
            if (fields.putIfAbsent(id,field)!=null) throw new ServiceException(409,"原始批记录存在重复字段身份，不能猜测更正对象");
        }
        return fields;
    }

    private Map<String,List<Revision>> history(Long batchId) {
        long tenant = TenantContextHolder.getRequiredTenantId();
        Map<String,List<Revision>> history = new LinkedHashMap<>();
        // Original equipment revisions are raw strings, new record revisions are explicit JSON; neither is guessed.
        String columns = "SELECT r.field_key,r.field_identity,r.revision,r.before_value,r.after_value,r.reason,"
                + "r.actor_name,s.signed_at,r.signature_id,s.business_occurred_at ";
        jdbc.query(columns + "FROM mes_released_parameter_revision r " + MesReleasedParameterService.SIGNATURE_JOIN
                + " WHERE r.tenant_id=? AND r.batch_id=? ORDER BY r.field_key,r.revision",
                rs -> {var entries = history.computeIfAbsent(rs.getString(1), k -> new ArrayList<>());
                    if (rs.getInt(3) != entries.size()+1) throw new ServiceException(409,"更正版本不连续，请核对历史");
                    entries.add(new Revision(rs.getString(2),true,
                        "设备参数更正需要重新评估",new Entry(rs.getInt(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),MesReleasedParameterService.signedAt(rs),
                            rs.getLong("signature_id"), MesReleasedParameterService.completedAt(rs))));},tenant,batchId);
        jdbc.query(columns + ",r.review_required,r.review_reason FROM mes_released_record_revision r "
                + MesReleasedParameterService.SIGNATURE_JOIN
                + " WHERE r.tenant_id=? AND r.batch_id=? AND r.field_key<>? ORDER BY r.field_key,r.revision",
                rs -> {var entries = history.computeIfAbsent(rs.getString(1), k -> new ArrayList<>());
                    int revision = rs.getInt(3);
                    if (revision != entries.size()+1) throw new ServiceException(409,"更正版本不连续，请核对历史");
                    entries.add(new Revision(rs.getString(2),rs.getBoolean("review_required"),rs.getString("review_reason"),new Entry(revision,
                            JsonUtils.parseObject(rs.getString(4),Object.class),JsonUtils.parseObject(rs.getString(5),Object.class),
                            rs.getString(6),rs.getString(7),MesReleasedParameterService.signedAt(rs),
                            rs.getLong("signature_id"), MesReleasedParameterService.completedAt(rs))));},tenant,batchId,
                        key("{\"scope\":\"basic\",\"field\":\"udiControlDocumentNo\"}"));
        return history;
    }

    @Transactional(rollbackFor=Exception.class)
    public MesProEdhrBatchExecutionDO requireWritableBatch(Long batchId) {
        access.requireWritable(batchId);
        var batch = batches.selectByTenantIdAndIdForUpdate(TenantContextHolder.getRequiredTenantId(),batchId);
        var release = releases.selectByBatchExecutionId(batchId);
        if (batch==null || !MesReleasedParameterService.allowsCorrection(batch.getStatus()) || release==null || !"RELEASED".equals(release.getReleaseStatus()))
            throw new ServiceException(409,"只能更正已上市放行且未冻结、未作废、未驳回的批记录");
        return batch;
    }

    @Transactional(rollbackFor=Exception.class)
    public void change(Change change) {
        long tenant = TenantContextHolder.getRequiredTenantId();
        requireWritableBatch(change.batchId());
        var view = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(details.getReadableDetail(change.batchId()));
        var fields = fields(change.batchId(),view);
        var field = fields.get(change.fieldKey());
        if (field==null) throw new ServiceException(400,"当前批记录没有该人工填写字段");
        if (field.blockedReason()!=null) throw new ServiceException(409,field.blockedReason());
        var allHistory = history(change.batchId());
        for (var item : allHistory.entrySet()) {
            var original = fields.get(item.getKey());
            if (original == null) throw new ServiceException(409,"更正历史无法关联到原始批记录字段，请核对记录");
            for (var row : item.getValue()) if (!JsonUtils.parseTree(row.identity()).equals(JsonUtils.parseTree(original.identity())))
                throw new ServiceException(409,"更正历史与字段身份不一致，请核对原始记录");
        }
        var rows = allHistory.getOrDefault(change.fieldKey(),List.of());
        if (rows.size()!=change.revision()) throw new ServiceException(409,"内容已被更正，请刷新后核对最新版本");
        Object before = rows.isEmpty() ? field.originalValue() : rows.get(rows.size()-1).entry().afterValue();
        String submittedJson = JsonUtils.toJsonString(change.value());
        if (submittedJson.length()>262144) throw new ServiceException(400,"更正内容超过允许大小");
        Object after = change.value() instanceof String text ? text.trim() : JsonUtils.parseObject(submittedJson,Object.class);
        // Replay existing versions into a detached view before cross-field validation.
        for (var item : fields.entrySet()) {
            var previous = allHistory.get(item.getKey());
            if (previous != null && !previous.isEmpty()) item.getValue().apply().accept(previous.get(previous.size()-1).entry().afterValue());
        }
        field.validate().accept(after);
        String afterJson = JsonUtils.toJsonString(after);
        if (afterJson.length()>262144) throw new ServiceException(400,"更正内容超过允许大小");
        if (equalValue(before,after) || "number".equals(field.type()) && before != null
                && new BigDecimal(before.toString()).compareTo(new BigDecimal(after.toString())) == 0)
            throw new ServiceException(400,"填写内容没有变化");
        String reason = change.reason().trim();
        if (reason.isBlank() || reason.length()>512) throw new ServiceException(400,"请填写不超过512字的更正原因");
        var release = releases.selectByBatchExecutionId(change.batchId());
        String challenge = DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList("RELEASED_RECORD",tenant,change.batchId(),release.getId(),
                field.identity(),change.revision(),before,after,reason,field.reviewRequired(),field.reviewReason())));
        var signature = signatures.recordFieldChangeSignature(new MesProBatchRecordExecutionFieldAuditSignatureCommand()
                .setExecutionId(0L).setReasonCategory("RELEASED_RECORD").setReasonText(reason).setPassword(change.password()).setSignatureChallengeHash(challenge));
        if (signature==null || signature.getSignatureId()==null || signature.getActorId()==null || signature.getSignedAt()==null)
            throw new IllegalStateException("更正签名结果缺少必要凭证");
        jdbc.update("INSERT INTO mes_released_record_revision (tenant_id,batch_id,field_key,revision,field_identity,release_id,before_value,after_value,reason,actor_id,actor_name,signed_at,signature_id,review_required,review_reason) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                tenant,change.batchId(),change.fieldKey(),rows.size()+1,field.identity(),release.getId(),JsonUtils.toJsonString(before),afterJson,reason,
                signature.getActorId(),signature.getActorName(),signature.getSignedAt(),signature.getSignatureId(),field.reviewRequired(),field.reviewReason());
    }
    private static boolean equalValue(Object left,Object right) {
        if (left instanceof Map<?,?> a && right instanceof Map<?,?> b)
            return a.keySet().equals(b.keySet()) && a.keySet().stream().allMatch(k -> equalValue(a.get(k),b.get(k)));
        if (left instanceof List<?> a && right instanceof List<?> b) {
            if (a.size()!=b.size()) return false;
            for (int i=0;i<a.size();i++) if (!equalValue(a.get(i),b.get(i))) return false;
            return true;
        }
        if (left instanceof Number || right instanceof Number) {
            try { return new BigDecimal(String.valueOf(left)).compareTo(new BigDecimal(String.valueOf(right)))==0; }
            catch (NumberFormatException ex) { return Objects.equals(left,right); }
        }
        return Objects.equals(left,right);
    }
}
