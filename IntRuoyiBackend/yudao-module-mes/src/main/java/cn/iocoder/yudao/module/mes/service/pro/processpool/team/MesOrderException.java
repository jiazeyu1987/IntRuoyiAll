package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A server-observed fact at completion, not a waiver or a release decision. */
public record MesOrderException(String code, String message,
                                @JsonInclude(JsonInclude.Include.NON_NULL) String completionId) {
    public MesOrderException(String code, String message) {
        this(code, message, null);
    }

    public static final String PICK_LIST_MISSING = "PICK_LIST_MISSING";
    public static final String PRODUCTION_INCOMPLETE = "PRODUCTION_INCOMPLETE";
    public static final String PRODUCTION_ZERO_CONFIRMED = "PRODUCTION_ZERO_CONFIRMED";
    public static final String PQC_INCOMPLETE = "PQC_INCOMPLETE";

    public MesOrderException {
        if (code == null || code.isBlank() || message == null || message.isBlank()) {
            throw new IllegalArgumentException("订单异常缺少类型或说明");
        }
    }

    /** 预览、提交和回填使用相同的记录标识和零值表述，不从数量推断复核状态。 */
    public static MesOrderException zeroQuantity(MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                                 MesProcessPoolOrderProcessCompletionDO completion) {
        if (completion.getId() == null || completion.getConfirmedQuantity() == null
                || completion.getConfirmedQuantity().signum() != 0) {
            throw new IllegalArgumentException("零数量异常需要原始确认数量为 0 的生产完成记录及其 ID");
        }
        String name = snapshot.getProcessNameSnapshot();
        String label = name == null || name.isBlank() ? "" : "“" + name + "”";
        return new MesOrderException(PRODUCTION_ZERO_CONFIRMED, "工序" + label + "（节点 "
                + snapshot.getRouteProcessId() + "，工序 ID " + snapshot.getProcessId() + "）的生产完成记录 #"
                + completion.getId() + "：原始确认数量为 0，待核实。", completion.getId().toString());
    }

    /** 使用持久化记录 ID 关联异常，不依赖界面文案或工序名称。 */
    public boolean identifiesZero(Long id) {
        return id != null && PRODUCTION_ZERO_CONFIRMED.equals(code) && id.toString().equals(completionId);
    }

    /** 批次审计与活跃订单证据必须保留回执中的记录标识，否则追溯校验无法匹配。 */
    public Map<String, String> snapshotFields() {
        return completionId == null ? Map.of("code", code, "message", message)
                : Map.of("code", code, "message", message, "completionId", completionId);
    }

    public static List<MesOrderException> fromSnapshot(String formalSourceSnapshotJson) {
        var snapshot = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(formalSourceSnapshotJson);
        if (!snapshot.isObject()) throw new IllegalArgumentException("完工来源快照格式错误");
        var rows = snapshot.get("orderExceptions");
        // Receipts created before exception capture have no such property.
        if (rows == null) return List.of();
        if (!rows.isArray()) throw new IllegalArgumentException("完工异常清单格式错误");
        List<MesOrderException> result = new ArrayList<>();
        for (var row : rows) {
            result.add(new MesOrderException(row.path("code").textValue(), row.path("message").textValue(),
                    row.path("completionId").textValue()));
        }
        return List.copyOf(result);
    }

    public static boolean confirmedIncomplete(String formalSourceSnapshotJson, String code) {
        if ((!PRODUCTION_INCOMPLETE.equals(code) && !PQC_INCOMPLETE.equals(code))
                || formalSourceSnapshotJson == null || formalSourceSnapshotJson.isBlank()) return false;
        var snapshot = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(formalSourceSnapshotJson);
        var confirmed = snapshot.path("confirmIncompleteProgress");
        return confirmed.isBoolean() && confirmed.booleanValue()
                && fromSnapshot(formalSourceSnapshotJson).stream().anyMatch(row -> code.equals(row.code()));
    }

    public static boolean hasMissingPickList(String formalSourceSnapshotJson) {
        return fromSnapshot(formalSourceSnapshotJson).stream().anyMatch(row -> PICK_LIST_MISSING.equals(row.code()));
    }
}
