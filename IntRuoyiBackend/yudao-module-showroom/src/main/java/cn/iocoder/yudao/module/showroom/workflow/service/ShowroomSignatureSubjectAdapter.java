package cn.iocoder.yudao.module.showroom.workflow.service;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomChangeRequestMapper;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.dto.SignatureActionDefinition;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectSnapshot;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Set;

@Component
public class ShowroomSignatureSubjectAdapter implements ElectronicSignatureSubjectAdapter {
    static final String MODULE = "SHOWROOM";
    static final String TYPE = "SHOWROOM_CHANGE_REQUEST";
    private final ShowroomChangeRequestMapper requests;

    public ShowroomSignatureSubjectAdapter(ShowroomChangeRequestMapper requests) {
        this.requests = requests;
    }

    @Override
    public String moduleCode() { return MODULE; }

    @Override
    public Set<SignatureActionDefinition> supportedActions() {
        return Set.of(new SignatureActionDefinition(MODULE, "APPROVE", TYPE, "APPROVE", "展厅审批通过", "showroom-v1"),
                new SignatureActionDefinition(MODULE, "REJECT", TYPE, "REJECT", "展厅审批驳回", "showroom-v1"));
    }

    @Override
    public boolean isReasonRequired(String action, String type) {
        return !"APPROVE".equals(action);
    }

    @Override
    public SignatureSubjectSnapshot loadAndAuthorize(SignatureSubjectCommand command) {
        var request = requests.selectForSignature(Long.valueOf(command.subjectId()));
        var stage = command.expectedSubjectVersion();
        var expectedStatus = switch (stage) {
            case "SUPERVISOR" -> "PENDING_SUPERVISOR_REVIEW";
            case "PUBLICITY" -> "PENDING_GAOXIN_APPROVAL";
            default -> throw new IllegalStateException("SHOWROOM_APPROVAL_STAGE_INVALID");
        };
        if (request == null || !expectedStatus.equals(request.getStatus())) {
            throw new IllegalStateException("SHOWROOM_APPROVAL_STAGE_CHANGED");
        }
        var body = new LinkedHashMap<String, Object>();
        body.put("changeRequestId", command.subjectId());
        body.put("approvalStage", stage);
        body.put("action", command.actionCode());
        body.put("moduleCode", request.getModuleCode());
        body.put("requestType", request.getRequestType());
        body.put("targetId", request.getTargetId());
        body.put("targetRevisionId", request.getTargetRevisionId());
        body.put("submittedAt", request.getSubmittedAt());
        return new SignatureSubjectSnapshot(TYPE, command.subjectId(), stage, JsonUtils.toJsonString(body),
                null, null, null, request.getProcessInstanceId(), null, stage, null);
    }
}
