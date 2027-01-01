package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProductionSubmitContext;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackErrorCodeConstants.PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED;

/** 只按本次签名会话中的订单快照识别工序，名称相同也按位置区分。 */
record MesInternalProcessSelection(int sequence, String name, int count) {

    static MesInternalProcessSelection resolveForSubmission(MesFrontlineProductionSubmitContext context,
                                                            Integer sequence, MesInternalReportingSettingService setting) {
        String json = context.productionConfigSnapshotJson();
        if (sequence == null && (json == null || !json.contains("internalProcessMapping"))) return null;
        if (!setting.isEnabled()) {
            // 不能把切换前选中的中间工序误记成对外产量。
            if (sequence != null) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "内部工序报工已关闭，请刷新后重新报工");
            }
            return null;
        }
        return resolve(context, sequence);
    }

    static MesInternalProcessSelection resolve(MesFrontlineProductionSubmitContext context, Integer sequence) {
        String json = context.productionConfigSnapshotJson();
        var mapping = json == null ? null : JsonUtils.parseTree(json).get("internalProcessMapping");
        if (mapping == null || "TIME".equals(mapping.path("mode").asText())) {
            if (sequence != null) {
                throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "当前工序未配置内部计件报工");
            }
            return null;
        }
        var names = mapping.path("names");
        if (!"PIECE".equals(mapping.path("mode").asText()) || !names.isArray() || names.isEmpty()) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "内部计件工序配置缺失");
        }
        if (sequence == null || sequence < 1 || sequence > names.size()) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "请选择当前订单的内部工序");
        }
        var name = names.get(sequence - 1);
        if (!name.isTextual() || name.textValue().isBlank()) {
            throw exception(PRO_FRONTLINE_FEEDBACK_SUBMIT_CONTEXT_REQUIRED, "内部工序名称缺失");
        }
        return new MesInternalProcessSelection(sequence, name.textValue(), names.size());
    }

    boolean contributesOutput() {
        return sequence == count;
    }
}
