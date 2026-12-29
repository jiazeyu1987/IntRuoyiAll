package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDetailReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderActiveOrderDetailReadDO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesRejectedProductionOperationFactsTest {
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 20, 23, 4, 13);
    private final MesProcessPoolActiveOrderDetailReadMapper details = mock(MesProcessPoolActiveOrderDetailReadMapper.class);
    private final MesProcessPoolSubmissionReviewMapper reviews = mock(MesProcessPoolSubmissionReviewMapper.class);
    private final MesProProcessPoolEventRevisionMapper revisions = mock(MesProProcessPoolEventRevisionMapper.class);
    private final MesCorrectionSignatureEvidenceReader corrections = mock(MesCorrectionSignatureEvidenceReader.class);
    private final MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder()
            .id(81L).workOrderId(90L).routeId(92L).build();
    private final MesTeamLeaderActiveOrderDetailReadDO process = new MesTeamLeaderActiveOrderDetailReadDO()
            .setSnapshotId(91L).setActiveOrderId(81L).setWorkOrderId(90L)
            .setRouteProcessId(50L).setProcessId(60L).setProcessName("粗洗");
    private final MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder().id(70L).eventType("PRODUCTION_SUBMIT")
            .workOrderId(90L).routeId(92L).routeProcessId(50L).processId(60L)
            .actualEmployeeId(30L).serverSubmitTime(START).signatureId(170L).rawPayload(payload(0)).build();

    @BeforeEach void setUp() {
        order.setTenantId(1L);
        event.setTenantId(1L);
        when(details.selectRejectedProductionTrace(1L, 81L, 90L, 92L)).thenReturn(List.of(event));
        when(reviews.selectListByEventId(70L)).thenReturn(List.of(rejection(1)));
    }

    @Test void repeatedReturnsKeepEachReviewAndEachEffectiveCorrectionOnce() {
        event.setRawPayload(payload(2)).setSignatureSnapshot(JsonUtils.toJsonString(Map.of(
                "signatureId", "170", "actorId", 30, "canonicalContentJson", JsonUtils.toJsonString(Map.of(
                        "signatureIdentity", Map.of("signerId", "30", "tenantId", "1", "displayName", "提交时姓名"))))));
        when(reviews.selectListByEventId(70L)).thenReturn(List.of(rejection(1), rejection(2)));
        when(revisions.selectListByEventId(70L)).thenReturn(List.of(change(2), change(1), change(3).setRevisionStatus("VOID")));
        var facts = MesActiveOrderExecutionOperationFacts.project(new MesTeamLeaderActiveOrderDetail(), read());
        assertEquals(5, facts.size());
        assertEquals("提交时姓名", facts.get(0).getActorName());
        assertEquals("本人补正签名", facts.get(3).getActorName());
        assertEquals("提交生产记录：粗洗（产出 17，损耗 0）", facts.get(0).getOperationName());
        assertEquals(List.of("退回1", "退回2"), facts.stream().filter(f -> "REJECTED".equals(f.getResultStatus()))
                .map(MesTeamLeaderActiveOrderDetail.OperationFact::getReviewOpinion).toList());
        assertEquals(List.of("补正生产记录：粗洗（产出 17，损耗 1）", "补正生产记录：粗洗（产出 17，损耗 2）"),
                facts.stream().filter(f -> "PRODUCTION_CORRECTION".equals(f.getOperationType()))
                        .map(MesTeamLeaderActiveOrderDetail.OperationFact::getOperationName).toList());
    }

    @Test void returnedOnLeaderTerminalKeepsOperatorAndSignerSeparate() {
        var change = change(1).setModifiedByUserId(31L).setRevisionSignatureUserId(30L);
        String delegated = payload(1).replace("{\"activeOrderId\":\"81\"", """
                {"signatureIdentityDomain":"SYSTEM_USER","productionCorrectionOperatorId":31,
                 "productionCorrectionSignerId":30,"supersededReviewId":2,"activeOrderId":"81"
                """);
        event.setRawPayload(delegated).setSignatureUserId(30L);
        change.setAfterPayload(delegated).setServerRevisionTime(START.plusMinutes(4));
        var withdrawal = rejection(2).setSupersededReviewId(1L);
        when(reviews.selectListByEventId(70L)).thenReturn(List.of(rejection(1).setReviewStatus("APPROVED"), withdrawal));
        when(revisions.selectListByEventId(70L)).thenReturn(List.of(change));
        var facts = read();
        assertEquals("撤回生产报工批准：粗洗", facts.get(2).getOperationName());
        assertEquals("原组长", facts.get(3).getActorName());
        assertEquals(31L, facts.get(3).getActorUserId());
        assertTrue(facts.get(3).getOperationName().contains("签署人：本人补正签名"));
        withdrawal.setLeaderUserId(32L);
        assertThrows(IllegalStateException.class, this::read);
    }

    @ParameterizedTest @ValueSource(strings = {"order", "snapshot", "routeProcess", "tenant", "revision", "actor"})
    void foreignEvidenceCannotEnterTheCurrentCycle(String mismatch) {
        var change = change(1);
        event.setRawPayload(payload(1));
        switch (mismatch) {
            case "order" -> change.setBeforePayload(payload(0).replace("81", "82"));
            case "snapshot" -> change.setBeforePayload(payload(0).replace("91", "93"));
            case "routeProcess" -> change.setAfterPayload(payload(1).replace("50", "51"));
            case "tenant" -> event.setTenantId(2L);
            case "revision" -> change.setEventId(71L);
            case "actor" -> event.setSignatureSnapshot(JsonUtils.toJsonString(Map.of("signatureId", 170,
                    "canonicalContentJson", JsonUtils.toJsonString(Map.of("signatureIdentity",
                            Map.of("signerId", 31, "tenantId", 1, "displayName", "其他人"))))));
        }
        when(revisions.selectListByEventId(70L)).thenReturn(List.of(change));
        assertThrows(IllegalStateException.class, this::read);
    }

    @Test void simulatedProductionNeverAddsFormalTrace() {
        event.setTemplateType("SIMULATED_PRODUCTION_SUBMIT");
        assertTrue(read().isEmpty());
        verifyNoInteractions(revisions);
    }

    private List<MesTeamLeaderActiveOrderDetail.OperationFact> read() {
        when(corrections.read(eq(event), any())).thenReturn(
                new MesCorrectionSignatureEvidenceReader.Verified(null, null, "本人补正签名", List.of()));
        return MesRejectedProductionOperationFacts.read(order, List.of(process), details, reviews, revisions,
                corrections, review -> "原组长");
    }

    private static String payload(int loss) {
        return """
                {"activeOrderId":"81","activeOrderProcess":{"activeOrderId":81,"activeOrderProcessSnapshotId":91,
                 "routeProcessId":"50","processId":"60"},"outputQuantity":17,"lossQuantity":%d}
                """.formatted(loss);
    }

    private static MesProcessPoolSubmissionReviewDO rejection(long round) {
        var row = MesProcessPoolSubmissionReviewDO.builder().id(round).eventId(70L).reviewStatus("REJECTED")
                .leaderType("PRODUCTION").leaderUserId(31L).reviewRemark("退回" + round)
                .reviewedAt(START.plusMinutes(2 * round - 1)).build();
        row.setTenantId(1L);
        return row;
    }

    private static MesProProcessPoolEventRevisionDO change(int round) {
        var row = MesProProcessPoolEventRevisionDO.builder().id((long) round).eventId(70L).workOrderId(90L)
                .routeId(92L).routeProcessId(50L).processId(60L).revisionStatus("EFFECTIVE")
                .serverRevisionTime(START.plusMinutes(2L * round)).modifiedByUserId(30L).revisionSignatureUserId(30L)
                .beforePayload(payload(round - 1)).afterPayload(payload(round)).build();
        row.setTenantId(1L);
        return row;
    }
}
