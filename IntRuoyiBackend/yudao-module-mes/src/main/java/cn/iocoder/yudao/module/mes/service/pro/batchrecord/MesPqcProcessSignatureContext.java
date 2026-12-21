package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import com.alibaba.fastjson.JSONObject;

import java.util.List;
import java.util.Objects;

/** 一次工序签名覆盖的正式任务及各自的提交内容摘要。顺序与提交回执一致。 */
public record MesPqcProcessSignatureContext(Long activeOrderId, Long regulationVersionId, Long qaProcessId,
                                             List<Member> tasks) {
    public static final String SOURCE_TYPE = "MES_PQC_PROCESS_SUBMISSION";
    public record Member(Long taskId, String contentHash) {}

    public MesPqcProcessSignatureContext {
        tasks = List.copyOf(tasks);
        if (activeOrderId == null || activeOrderId <= 0 || regulationVersionId == null || regulationVersionId <= 0
                || qaProcessId == null || qaProcessId <= 0 || tasks.size() < 2
                || tasks.stream().anyMatch(m -> m.taskId() == null || m.taskId() <= 0
                    || m.contentHash() == null || !m.contentHash().matches("[0-9a-f]{64}"))
                || tasks.stream().map(Member::taskId).distinct().count() != tasks.size()) {
            throw new IllegalArgumentException("工序签名的任务范围无效");
        }
    }

    public String digest() {
        return DigestUtil.sha256Hex(JsonUtils.toJsonString(this));
    }

    public static MesPqcProcessSignatureContext fromSnapshot(String snapshot) {
        var json = JSONObject.parseObject(snapshot);
        return json == null || !json.containsKey("pqcProcessScope") ? null
                : Objects.requireNonNull(JsonUtils.parseObject(json.getString("pqcProcessScope"),
                    MesPqcProcessSignatureContext.class));
    }

    public boolean covers(MesProProcessPoolEventDO event) {
        return "PQC_INSPECTION".equals(event.getEventType())
                && "MES_PQC_INSPECTION_TASK".equals(event.getFeedbackSourceType())
                && qaProcessId.equals(event.getQaProcessId())
                && tasks.stream().anyMatch(m -> m.taskId().equals(event.getFeedbackSourceId()));
    }

    public static boolean matchesEvidence(MesProProcessPoolEventDO event, Long orderId, JSONObject content) {
        var scope = fromSnapshot(event.getSignatureSnapshot());
        return scope != null && scope.covers(event) && scope.activeOrderId().equals(orderId)
                && scope.qaProcessId().equals(content.getLong("reviewSourceId"))
                && scope.digest().equals(content.getString("cellValuesHash"));
    }
}
