package cn.iocoder.yudao.module.signature.service;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.bpm.approval.service.signature.BpmApprovalSignatureSubjectAdapter;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesWorkOrderAbnormalSignatureAdapter;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.showroom.dal.dataobject.workflow.ShowroomChangeRequestDO;
import cn.iocoder.yudao.module.showroom.dal.mysql.workflow.ShowroomChangeRequestMapper;
import cn.iocoder.yudao.module.showroom.workflow.service.ShowroomSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.dto.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.mockito.Mockito.*;

/** One test per distinct signed representation. No simulated workflow steps count as page evidence. */
class CrossModuleSignatureExportTest extends SignatureExportDatabase {
    private static SignatureActionDefinition definition(ElectronicSignatureSubjectAdapter adapter, String action) {
        return adapter.supportedActions().stream().filter(a -> a.actionCode().equals(action)).findFirst().orElseThrow();
    }

    private static SignatureSubjectSnapshot subject(ElectronicSignatureSubjectAdapter adapter, String action,
                                                    String id, String version, String reason) {
        return adapter.loadAndAuthorize(new SignatureSubjectCommand(99L, adapter.moduleCode(), action,
                definition(adapter, action).subjectType(), id, version, reason));
    }

    private String mes(String action, long execution, String source, Long linked, String title, String decision,
                       boolean withTime, boolean employee, Expected expected) throws Exception {
        var adapter = new MesBatchRecordSignatureSubjectAdapter();
        var challenge = Set.of("FIELD_CHANGE", "PQC_PATROL_ROUND_CORRECTION").contains(action) ? HASH : null;
        var subjectId = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(execution, action,
                null, null, null, null, null, null, null, source, linked, title, decision,
                execution == 17L ? 2L : null, execution == 17L ? HASH : null, HASH, challenge);
        String reason = expected.opinion() == null ? action : expected.opinion();
        if (Set.of("APPROVE", "PQC_RELEASE").contains(action)) {
            subjectId = MesBatchRecordSignatureSubjectAdapter.withOpinionSource(subjectId, expected.opinion());
        }
        return roundtrip(definition(adapter, action), subject(adapter, action, subjectId,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId), reason),
                reason, withTime ? COMPLETED : null, employee, expected);
    }

    @ParameterizedTest
    @CsvSource({"SUBMIT,FILL_TASK,,true", "SUBMIT,,,false", "FORM_REVIEW,,,true", "REVIEW_APPROVE,,,true",
            "APPROVE,,,true", "REJECT,,,false", "ARCHIVE_SEAL,EXECUTION_ARCHIVE,PDF,true",
            "ARCHIVE_SEAL,EXECUTION_ARCHIVE,EXCEL,false", "FIELD_CHANGE,,,true"})
    void formExecutionUsesTenantBoundCode(String action, String source, String title, boolean withTime) throws Exception {
        mes(action, 17, source, source == null ? null : 54L, title, action, withTime, false,
                new Expected("BATCH_RECORD", CODE, 17L, title == null ? "" : title, REASON));
    }

    @ParameterizedTest
    @CsvSource({"RECORD_CHANGE_REQUEST,17", "RECORD_CHANGE_REQUEST,0", "APPROVE,17", "APPROVE,0",
            "REJECT,17", "REJECT,0"})
    void recordChangeKeepsExecutionAndWholeBatchSeparate(String action, long execution) throws Exception {
        var expected = execution == 0 ? new Expected("MES", "53", 53L, "RC-003", REASON)
                : new Expected("BATCH_RECORD", CODE, execution, "RC-003", REASON);
        mes(action, execution, "RECORD_CHANGE", 53L, "RC-003", action, true, false, expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"BATCH_VOID_REQUEST", "SPECIAL_NODE_SKIP", "ROUTE_FORM_OPTIONAL_SKIP",
            "QUALITY_REJECT", "MARKET_RELEASE_REJECT", "NONCONFORMANCE_REJECT"})
    void batchActionDoesNotBorrowExecutionCode(String action) throws Exception {
        var label = definition(new MesBatchRecordSignatureSubjectAdapter(), action).meaningLabel();
        mes(action, 17, action.equals("BATCH_VOID_REQUEST") ? "EDHR_BATCH_VOID" : "EDHR_BATCH", 17L,
                label, action, true, false, new Expected("MES", "17", 17L, label, REASON));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void productionKeepsEmployeeAndAccountDistinct(boolean employee) throws Exception {
        var context = new MesProductionSubmitSignatureContext(41L, 42L, 43L, "own-request");
        mes("PRODUCTION_SUBMIT", 0, MesProductionSubmitSignatureContext.SOURCE_TYPE, 41L, context.sourceName(),
                null, true, employee, new Expected("MES", "41", 41L, "生产报工", REASON));
    }

    @ParameterizedTest
    @CsvSource({"MES_PQC_INSPECTION_TASK,PQC检验任务", "MES_PQC_PROCESS_SUBMISSION,PQC检验工序"})
    void pqcTaskAndProcessHaveIndependentSubjects(String source, String name) throws Exception {
        mes("PQC_SUBMIT", 0, source, 49L, name, "PQC_SUBMIT", true, false,
                new Expected("MES", "49", 49L, name, REASON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"FIELD_CHANGE", "PQC_PATROL_ROUND_CORRECTION"})
    void correctionDoesNotExposeEncodedSubjectAsAnOrder(String action) throws Exception {
        String id = mes(action, 0, null, null, null, null, true, false,
                new Expected("MES", null, null, action.equals("FIELD_CHANGE") ? "现场记录更正" : "巡检轮次更正", REASON));
        requireValidEvidenceForExport(id);
    }

    @ParameterizedTest
    @CsvSource({"APPROVED,false", "REJECTED,false", "APPROVED,true", "REJECTED,true"})
    void teamReviewDisplaysDecisionWithoutInternalPayload(String decision, boolean corrected) throws Exception {
        var title = new MesTeamLeaderReviewSignatureContext(58L, decision, HASH,
                corrected ? 4L : null, corrected ? 8L : null, corrected ? 10L : null).sourceName();
        String expected = (corrected ? "更正后" : "") + (decision.equals("APPROVED") ? "组长复核通过" : "组长复核驳回");
        mes("TEAM_LEADER_REVIEW", 0, MesTeamLeaderReviewSignatureContext.SOURCE_TYPE, 58L, title,
                decision, true, false, new Expected("MES", "58", 58L, expected, REASON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVED", "REJECTED"})
    void initialTeamReviewWithExplicitNullLinksIsNotCorrected(String decision) throws Exception {
        String title = """
                {"eventId":58,"reviewStatus":"%s","payloadHash":"%s",
                 "revisionId":null,"revisionSignatureId":null,"supersededReviewId":null}
                """.formatted(decision, HASH).replace("\n", "");
        String expected = decision.equals("APPROVED") ? "组长复核通过" : "组长复核驳回";
        mes("TEAM_LEADER_REVIEW", 0, MesTeamLeaderReviewSignatureContext.SOURCE_TYPE, 58L, title,
                decision, true, false, new Expected("MES", "58", 58L, expected, REASON));
    }

    @ParameterizedTest
    @CsvSource({"APPROVED,组长复核通过", "REJECTED,组长复核驳回", ",生产报工组长复核", "CLOSE,生产组长结束误报整改"})
    void legacyTeamReviewDoesNotInventCorrectionLinks(String decision, String expected) throws Exception {
        var title = "CLOSE".equals(decision) ? "生产组长结束误报整改" : "生产报工组长复核";
        String id = mes("TEAM_LEADER_REVIEW", 0, MesTeamLeaderReviewSignatureContext.SOURCE_TYPE, 58L, title,
                decision, true, false, new Expected("MES", "58", 58L, expected, REASON));
        assertStoredSignature(id, expected, title);
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVED", "REJECTED"})
    void correctionReviewKeepsTheOriginalRejectionAndEvidence(String correctedDecision) throws Exception {
        var original = new MesTeamLeaderReviewSignatureContext(58L, "REJECTED", HASH, null, null, null);
        String originalId = mes("TEAM_LEADER_REVIEW", 0, MesTeamLeaderReviewSignatureContext.SOURCE_TYPE,
                58L, original.sourceName(), "REJECTED", true, false,
                new Expected("MES", "58", 58L, "组长复核驳回", REASON));
        var corrected = new MesTeamLeaderReviewSignatureContext(58L, correctedDecision, HASH, 4L, 8L, 10L);
        String correctedName = correctedDecision.equals("APPROVED") ? "更正后组长复核通过" : "更正后组长复核驳回";
        String correctedId = mes("TEAM_LEADER_REVIEW", 0, MesTeamLeaderReviewSignatureContext.SOURCE_TYPE,
                58L, corrected.sourceName(), correctedDecision, true, false,
                new Expected("MES", "58", 58L, correctedName, REASON));
        assertStoredSignature(originalId, "组长复核驳回", original.sourceName());
        assertStoredSignature(correctedId, correctedName, corrected.sourceName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEVIATION_INITIATION", "DEVIATION_HANDLING_PREPARE", "DEVIATION_HANDLING_VERIFY",
            "DEVIATION_HANDLING_DEPARTMENT", "DEVIATION_HANDLING_QA", "DEVIATION_HANDLING_QUALITY",
            "DEVIATION_HANDLING_MANAGEMENT", "NONCONFORMANCE_REVIEW_CREATE", "QA_DISPOSITION"})
    void deviationAndReviewUseOwnIds(String action) throws Exception {
        String source = switch (action) {
            case "DEVIATION_INITIATION" -> "EDHR_DEVIATION";
            case "NONCONFORMANCE_REVIEW_CREATE", "QA_DISPOSITION" -> "EDHR_NONCONFORMANCE_REVIEW";
            default -> "EDHR_DEVIATION_HANDLING";
        };
        String label = definition(new MesBatchRecordSignatureSubjectAdapter(), action).meaningLabel();
        mes(action, 0, source, 71L, label, action, true, false, new Expected("MES", "71", 71L, label, REASON));
    }

    @ParameterizedTest
    @CsvSource({"RELEASE_SUBMIT,EDHR_RELEASE_TRANSACTION", "PQC_RELEASE,PQC_RELEASE_APPLICATION",
            "MARKET_RELEASE,EDHR_MARKET_RELEASE"})
    void releaseKeepsBatchAndOpinion(String action, String source) throws Exception {
        String label = definition(new MesBatchRecordSignatureSubjectAdapter(), action).meaningLabel();
        mes(action, 17, source, 72L, label, action, true, false, new Expected("MES", "17", 17L, label, REASON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVE", "PQC_RELEASE"})
    void systemReasonIsNotAnOpinion(String action) throws Exception {
        boolean pqc = action.equals("PQC_RELEASE");
        mes(action, 17, pqc ? "PQC_RELEASE_APPLICATION" : null, pqc ? 72L : null,
                pqc ? "PQC生产放行" : null, action, false, false,
                new Expected(pqc ? "MES" : "BATCH_RECORD", pqc ? "17" : CODE, 17L, pqc ? "PQC生产放行" : "", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PQC", "MARKET"})
    void rehearsalIsLabelledAndKeepsTheEnteredOpinion(String stage) throws Exception {
        var definition = MesReleaseRehearsalService.Stage.valueOf(stage).signatureAction();
        var item = new MesReleaseRehearsalService.Item(87L, "11", "17", "WO-91", "LT-24", 2, List.of(), null, null);
        var body = Map.of("rehearsalOnly", true, "stage", stage, "application", item,
                "batchExecutionId", "17", "inspectionRequired", false, "approvalOpinion", REASON);
        var subject = new SignatureSubjectSnapshot(definition.subjectType(), "87", "2", JsonUtils.toJsonString(body),
                null, null, null, null, null, null, null);
        roundtrip(definition, subject, definition.meaningLabel(), COMPLETED, false,
                new Expected("MES", "WO-91", 87L, definition.meaningLabel(), REASON));
    }

    @Test
    void workOrderUsesAbnormalIdentity() throws Exception {
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        var issues = mock(MesProcessPoolWorkOrderAbnormalMapper.class);
        var order = MesProcessPoolActiveOrderDO.builder().id(93L).workOrderId(24L).leaderUserId(99L)
                .activeStatus("ACTIVE").businessStatus("ACTIVE").version(5).build();
        order.setTenantId(1L);
        var open = MesProcessPoolWorkOrderAbnormalDO.builder().id(94L).workOrderId(24L)
                .abnormalDescription("需核对").reporterUserId(81L).reportedAt(COMPLETED).reportStatus("OPEN").build();
        open.setTenantId(1L);
        when(orders.selectByIdForUpdate(93L)).thenReturn(order);
        when(issues.selectLatestOpenForUpdate(1L, 24L)).thenReturn(open);
        var adapter = new MesWorkOrderAbnormalSignatureAdapter(orders, issues);
        String action = "CLOSE_WORK_ORDER_ABNORMAL";
        roundtrip(definition(adapter, action), subject(adapter, action, "93:94", null, REASON), REASON,
                COMPLETED, false, new Expected("MES_WORK_ORDER", null, 94L, "工单异常处置", REASON));
    }

    @ParameterizedTest
    @CsvSource({"SUPERVISOR,APPROVE", "SUPERVISOR,REJECT", "PUBLICITY,APPROVE", "PUBLICITY,REJECT"})
    void showroomKeepsStageAndDecision(String stage, String action) throws Exception {
        var requests = mock(ShowroomChangeRequestMapper.class);
        when(requests.selectForSignature(17L)).thenReturn(ShowroomChangeRequestDO.builder().id(17L)
                .status(stage.equals("SUPERVISOR") ? "PENDING_SUPERVISOR_REVIEW" : "PENDING_GAOXIN_APPROVAL")
                .moduleCode("展陈").requestType("修改").submittedAt(COMPLETED).targetId(4L).targetRevisionId(7L).build());
        var adapter = new ShowroomSignatureSubjectAdapter(requests);
        String id = roundtrip(definition(adapter, action), subject(adapter, action, "17", stage, REASON), REASON,
                action.equals("APPROVE") ? COMPLETED : null, false,
                new Expected("SHOWROOM", "SHOWROOM-17", 17L, "展陈 / 修改", REASON));
        if (action.equals("APPROVE")) requireValidEvidenceForExport(id);
    }

    @ParameterizedTest
    @CsvSource({"APPROVE,false,false", "REJECT,false,false", "APPROVE,true,false", "REJECT,true,false", "APPROVE,false,true"})
    void approvalKeepsTaskAndRoundWithoutUsingBusinessKey(String action, boolean delegated, boolean standalone) throws Exception {
        var adapter = new BpmApprovalSignatureSubjectAdapter();
        var data = String.join("\n", "BPM", standalone ? "POLICY" : "NATIVE", "t1", "private-key-field",
                standalone ? "" : "pr1", HASH, delegated ? "round-2" : "", "");
        var subjectId = Base64.getUrlEncoder().withoutPadding().encodeToString(data.getBytes(StandardCharsets.UTF_8));
        var snapshot = subject(adapter, action, subjectId, null, REASON);
        roundtrip(definition(adapter, action), snapshot, REASON, delegated ? COMPLETED : null, false,
                new Expected("BPM", null, null, standalone ? "审批任务（未记录业务名称）" : "申请审核 · 部门审批", REASON));
    }

    @Test
    void marketCenterUsesFrozenApprovalContent() throws Exception {
        var action = BpmApprovalSignatureSubjectAdapter.centerAction("APPROVE");
        var snapshot = new SignatureSubjectSnapshot(action.subjectType(), "RELEASE:48", "3", """
                {"approvalContent":{"identity":{"ownerCode":"EDHR"},"workTask":{"batchExecutionId":"17"},
                 "finalization":{"origin":{"activeOrderId":"91"}},"release":{"batch":{"batchCode":"LOT-07"}}},
                 "action":"APPROVE","reason":"正式放行"}""", null, null, null, null, null, null, null);
        roundtrip(action, snapshot, "正式放行", COMPLETED, false,
                new Expected("BPM", "LOT-07", 91L, "eDHR上市放行", "正式放行"));
    }
}
