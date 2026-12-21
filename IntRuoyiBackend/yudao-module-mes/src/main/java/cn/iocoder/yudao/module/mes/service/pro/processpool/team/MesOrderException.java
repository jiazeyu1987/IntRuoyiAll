package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import java.util.ArrayList;
import java.util.List;

/** A server-observed fact at completion, not a waiver or a release decision. */
public record MesOrderException(String code, String message) {
    public static final String PICK_LIST_MISSING = "PICK_LIST_MISSING";
    public static final String PRODUCTION_INCOMPLETE = "PRODUCTION_INCOMPLETE";
    public static final String PQC_INCOMPLETE = "PQC_INCOMPLETE";

    public MesOrderException {
        if (code == null || code.isBlank() || message == null || message.isBlank()) {
            throw new IllegalArgumentException("订单异常缺少类型或说明");
        }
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
            result.add(new MesOrderException(row.path("code").textValue(), row.path("message").textValue()));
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
