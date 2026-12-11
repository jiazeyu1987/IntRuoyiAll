package cn.iocoder.yudao.module.mes.service.pro.diagnostics;

import cn.iocoder.yudao.module.bpm.approval.content.ApprovalReviewDiagnostics;

/** Explicit, typed checkpoints. Direct unproxied unit calls have no diagnostic scope. */
public final class MesWorkflowDiagnostics {
    static final ThreadLocal<ApprovalReviewDiagnostics> CURRENT = new ThreadLocal<>();
    private MesWorkflowDiagnostics() {}

    // Call at the method-body entry, after Spring has entered its transaction advice.
    // Registering in the outer aspect would miss transactions created by the service.
    public static void transaction() {
        var diagnostic = CURRENT.get();
        if (diagnostic != null) diagnostic.observeTransaction();
    }

    public static void stage(String name) {
        var diagnostic = CURRENT.get();
        if (diagnostic != null) diagnostic.stage(name);
    }

    public static void reference(String name, Number value) {
        var diagnostic = CURRENT.get();
        if (diagnostic != null) diagnostic.businessReference(name, value);
    }

    public static void state(String name, String value) {
        var diagnostic = CURRENT.get();
        if (diagnostic != null) diagnostic.businessState(name, value);
    }

    static void result(Object result) {
        if (result instanceof cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewRespVO value) {
            reference("reviewId", value.getId());
            reference("activeOrderId", value.getActiveOrderId());
            reference("workOrderId", value.getWorkOrderId());
            reference("batchExecutionId", value.getBatchExecutionId());
            reference("sourceId", value.getSourceId());
            state("reviewStatus", value.getReviewStatus());
            state("disposition", value.getDisposition());
        }
        if (result instanceof cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationRespVO value) {
            reference("deviationId", value.getId());
            reference("activeOrderId", value.getActiveOrderId());
            reference("batchExecutionId", value.getBatchExecutionId());
            reference("nonconformanceReviewId", value.getNonconformanceReviewId());
            state("status", value.getStatus());
            state("level", value.getLevel());
            reference("version", value.getVersion());
        }
        if (result instanceof cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationHandlingRespVO value) {
            reference("deviationId", value.getDeviationId());
            reference("contentVersion", value.getContentVersion());
            state("correctiveStatus", value.getCorrectiveStatus());
            state("verificationResult", value.getVerificationResult());
        }
        if (result instanceof cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderAddResult value) {
            reference("activeOrderId", value.getActiveOrderId());
            reference("workOrderId", value.getWorkOrderId());
        }
        if (result instanceof cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionResult value) {
            reference("activeOrderId", value.getActiveOrderId());
            reference("completionReceiptId", value.getCompletionReceiptId());
            reference("activeOrderVersion", value.getActiveOrderVersion());
            state("flow6ReceiptStatus", value.getFlow6ReceiptStatus());
            state("batchRecordStatus", value.getBatchRecordStatus());
            state("processInspectionStatus", value.getProcessInspectionStatus());
            state("lossReportStatus", value.getLossReportStatus());
        }
        if (result instanceof cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseApplicationResult value) {
            reference("applicationId", value.getApplicationId());
            reference("activeOrderId", value.getActiveOrderId());
            reference("workOrderId", value.getWorkOrderId());
            reference("batchExecutionId", value.getBatchExecutionId());
            reference("pqcReleaseWorkTaskId", value.getPqcReleaseWorkTaskId());
            state("status", value.getStatus());
            reference("version", value.getVersion());
        }
        if (result instanceof cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseDecisionResult value) {
            reference("applicationId", value.getApplicationId());
            reference("pqcReleaseWorkTaskId", value.getPqcReleaseWorkTaskId());
            reference("batchExecutionId", value.getBatchExecutionId());
            reference("signatureId", value.getSignatureId());
            state("decision", value.getDecision());
            state("status", value.getStatus());
            reference("version", value.getVersion());
        }
        if (result instanceof cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitRespVO value) {
            reference("feedbackId", value.getFeedbackId());
            reference("processPoolEventId", value.getProcessPoolEventId());
            state("parameterAuditStatus", value.getParameterAuditStatus());
        }
    }
}
