package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.feedback.MesProFeedbackService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** Read only: signatures are joined by the persisted feedback source, never by quantity or time. */
@RestController
@RequestMapping("/mes/pro/feedback/trace")
@RequiredArgsConstructor
public class MesProFeedbackTraceController {
    private final MesProFeedbackService feedbackService;
    private final MesProProcessPoolEventMapper events;
    private final MesProductionSignatureEvidenceService productionEvidence;
    private final ElectronicSignatureVerifiedFactService verifiedFacts;

    public record SignatureTrace(Long eventId, Long signatureId, Long signerId, String identityDomain, String signerName,
                                 LocalDateTime signedAt, LocalDateTime completedAt, String meaning, String evidenceHash) {}

    @GetMapping("/signatures")
    @PreAuthorize("@ss.hasPermission('mes:pro-feedback:query') and @ss.hasPermission('mes:pro-batch-record-execution:signature-query')")
    public CommonResult<List<SignatureTrace>> signatures(@RequestParam("feedbackId") Long feedbackId) {
        var feedback = feedbackService.getFeedback(feedbackId);
        if (feedback == null) throw invalidParamException("报工记录不存在或已删除");
        var rows = events.selectFormalProductionByFeedbackIds(TenantContextHolder.getRequiredTenantId(), List.of(feedbackId));
        var result = rows.stream().map(event -> {
            if (!Objects.equals(feedback.getWorkOrderId(), event.getWorkOrderId())
                    || !Objects.equals(feedback.getProcessId(), event.getProcessId()))
                throw invalidParamException("报工与正式提交记录的工单或工序关联不一致");
            if (Boolean.TRUE.equals(event.getSimulated()) || event.getSimulationStage() != null
                    || event.getSimulationRunId() != null)
                throw invalidParamException("模拟提交不能作为正式签名证据");
            if (event.getSignatureId() == null || !productionEvidence.isValidForEvent(event))
                throw invalidParamException("报工提交签名未通过正式关联核验");
            var fact = verifiedFacts.requireVerifiedFact(event.getSignatureId());
            var identity = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesSignatureContentProtocol
                    .parseVerifiedContent(fact, TenantContextHolder.getRequiredTenantId()).identity();
            return new SignatureTrace(event.getId(), event.getSignatureId(), identity.signerId(), identity.domain(), identity.displayName(),
                    fact.signedAt(), fact.completedAt(), fact.meaningLabel(), fact.evidenceHash());
        }).toList();
        return CommonResult.success(result);
    }
}
