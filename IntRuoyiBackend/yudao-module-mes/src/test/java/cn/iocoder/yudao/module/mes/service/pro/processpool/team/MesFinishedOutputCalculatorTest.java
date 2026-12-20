package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFinishedOutputCalculator.Candidate;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFinishedOutputCalculator.Result;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFinishedOutputCalculator.calculate;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFinishedOutputCalculator.candidates;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesFinishedOutputCalculatorTest {
    private final MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder()
            .id(10L).workOrderId(30L).routeId(40L).routeVersionId(70L).build();
    private final MesProcessPoolActiveOrderProcessSnapshotDO selected = snapshot(1L, "包装", """
            {"outputMaterialIds":[501,502],"outputMaterialQuantityFactors":{"501":3,"502":1}}
            """);

    @Test
    void candidatesUseOnlyEffectiveFrozenOutputsOfThisCycleAndNeverGuessLastProcess() {
        var rows = List.of(selected, snapshot(2L, "复包", "{\"outputMaterialIds\":[\"501\"]}"),
                snapshot(3L, "未选规格", "{\"outputCandidateMaterialIds\":[501,502],\"outputMaterialIds\":[502]}"),
                snapshot(4L, "旧周期", "{\"outputMaterialIds\":[501]}").setActiveOrderId(9L),
                snapshot(5L, "配置损坏", "{"), snapshot(6L, "错误编号", "{\"outputMaterialIds\":[501.1]}"),
                snapshot(7L, "末道", "{\"outputMaterialIds\":[]}"));
        assertEquals(List.of(new Candidate(1L, "包装"), new Candidate(2L, "复包")), candidates(order, 501L, rows));
        assertEquals(List.of(), candidates(order, 999L, rows));
        assertUnconfirmed(calculate(order, 501L, 3L, rows, List.of(allocation(1, "10").setRouteProcessId(103L)),
                List.of(event(1, "10", "30")), List.of(approved(1))));
    }

    @Test
    void clearedSelectionStaysUnconfirmedEvenWithOneCandidateAndApprovedOutput() {
        Result result = calculate(order, 501L, null, List.of(selected), List.of(allocation(1, "10")),
                List.of(event(1, "10", "30")), List.of(approved(1)));
        assertNull(result.snapshotId());
        assertUnconfirmed(result);
    }

    @Test
    void sumsOnlySelectedNodeAndCurrentApprovedSharesWithoutConvertingOrDeductingLoss() {
        var second = snapshot(2L, "复包", "{\"outputMaterialIds\":[501]}");
        var shared = event(1, "10", "25.125").setWorkOrderId(88L).setRouteId(89L).setRouteProcessId(90L);
        var rows = List.of(allocation(1, "4"), allocation(2, "2"),
                allocation(1, "6").setActiveOrderId(9L), allocation(3, "10").setRouteProcessId(102L),
                allocation(4, "10").setReviewId(null), allocation(5, "10").setLifecycleStatus("SUPERSEDED"),
                allocation(6, "10"), allocation(7, "10"));
        Result result = calculate(order, 501L, 1L, List.of(selected, second), rows,
                List.of(shared, event(2, "2", "8"), event(3, "10", "100"), event(4, "10", "100")),
                List.of(approved(1), approved(2), approved(3), approved(4),
                        approved(6).setReviewStatus("REJECTED"), approved(7).setLeaderType("PQC")));
        // 25.125 × 4/10 + 8；顶层产量、另一规格、系数和损耗都不改变实产。
        assertEquals(new Result(1L, 501L, new BigDecimal("18.050000"), null), result);
    }

    @Test
    void requiresApprovalBoundToTheActualEventAndDoesNotTreatMissingEvidenceAsZero() {
        var row = allocation(1, "10");
        var event = event(1, "10", "0");
        assertUnconfirmed(single(row, event, approved(1).setEventId(2L)));
        assertUnconfirmed(single(row, event, approved(1).setReviewSignatureId(null)));
        assertUnconfirmed(single(row, event.setProcessId(999L), approved(1)));
        assertUnconfirmed(single(row.setReviewId(null), event(1, "10", "12"), approved(1)));
        assertEquals(new Result(1L, 501L, new BigDecimal("0.000000"), null),
                single(allocation(1, "10"), event(1, "10", "0"), approved(1)));
    }

    @Test
    void ambiguousAllocationOrEventNeverDoublesTheProduct() {
        var row = allocation(1, "4");
        var event = event(1, "10", "20");
        for (var duplicate : List.of(row, allocation(1, "4").setId(999L))) {
            assertUnconfirmed(calculate(order, 501L, 1L, List.of(selected), List.of(row, duplicate),
                    List.of(event), List.of(approved(1))));
        }
        assertUnconfirmed(calculate(order, 501L, 1L, List.of(selected), List.of(row),
                List.of(event, event), List.of(approved(1))));
        assertUnconfirmed(single(allocation(1, "11"), event, approved(1)));
    }

    @Test
    void missingInvalidOrRepeatedTargetDetailCannotProduceAPartialTotal() {
        for (String raw : List.of("{", "{\"outputQuantity\":8}", "{\"materialDetails\":[{\"materialId\":502}]}",
                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":\"bad\"}]}",
                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":-1}]}",
                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":1},{\"materialId\":501,\"outputQuantity\":2}]}")) {
            assertUnconfirmed(calculate(order, 501L, 1L, List.of(selected), List.of(allocation(1, "1"), allocation(2, "1")),
                    List.of(event(1, "1", "8"), event(2, "1", "2").setRawPayload(raw)), List.of(approved(1), approved(2))));
        }
    }

    @Test
    void exactProductShareDoesNotRoundTheIntermediateRatioOrTheFinalQuantity() {
        var row = allocation(1, "1");
        assertEquals(new BigDecimal("0.000001"), single(row, event(1, "3", "0.000003"), approved(1)).quantity());
        assertUnconfirmed(single(row, event(1, "3", "1"), approved(1)));
        assertUnconfirmed(single(row, event(1, "1", "1.0000001"), approved(1)));
        assertUnconfirmed(single(row, event(1, "1", "1000000000000000000"), approved(1)));
    }

    @Test
    void rawPoolMustAgreeWithManagementSummaryBeforeSplitting() {
        var row = allocation(1, "1");
        assertUnconfirmed(single(row, event(1, "2", "8").setReportOutputQuantity(BigDecimal.ONE), approved(1)));
        assertUnconfirmed(single(row, event(1, "1", "8").setRawPayload("""
                {"materialDetails":[{"materialId":501,"outputQuantity":8}]}
                """), approved(1)));
        assertUnconfirmed(single(row, event(1, "1", "\"1e2147483647\""), approved(1)));
        assertEquals(new BigDecimal("4.000000"), single(row, event(1, "2.00", "8")
                .setReportOutputQuantity(BigDecimal.valueOf(2)), approved(1)).quantity());
    }

    @Test
    void missingNameDoesNotTurnMultipleCandidatesIntoAnAutomaticChoice() {
        var unnamed = snapshot(2L, " ", "{\"outputMaterialIds\":[501]}");
        assertTrue(candidates(order, 501L, List.of(selected, unnamed)).isEmpty());
        assertEquals("9007199254740993", cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(new Candidate(9007199254740993L, "包装")))
                .get("snapshotId").textValue());
    }

    @Test
    void zeroPoolCountsOnlyAnExplicitlyOwnedMaterialRemainder() {
        var event = event(1, "0", "1").setRawPayload("""
                {"activeOrderId":10,"activeOrderProcess":{"activeOrderId":10,"routeProcessId":101,
                 "processId":7,"activeOrderProcessSnapshotId":1},"outputQuantity":0,
                 "materialDetails":[{"materialId":501,"outputQuantity":1}]}
                """);
        var row = allocation(1, "0").setAllocationMode("FRONTLINE_SELECTED");
        assertEquals(new BigDecimal("1.000000"), single(row, event, approved(1)).quantity());
        assertUnconfirmed(single(row.setAllocationMode("MANUAL"), event, approved(1)));
    }

    @Test
    void unrelatedRuntimeFailuresAreNotTranslatedToMissingData() {
        var broken = new MesProProcessPoolEventDO() {
            @Override public String getRawPayload() { throw new IllegalStateException("报工读取异常"); }
        };
        broken.setId(1L).setProcessId(7L).setEventType("PRODUCTION_SUBMIT");
        assertThrows(IllegalStateException.class, () -> single(allocation(1, "1"), broken, approved(1)));
    }

    private Result single(MesProcessPoolReportAllocationDO row, MesProProcessPoolEventDO event,
                          MesProcessPoolSubmissionReviewDO review) {
        return calculate(order, 501L, 1L, List.of(selected), List.of(row), List.of(event), List.of(review));
    }

    private static void assertUnconfirmed(Result result) {
        assertEquals(501L, result.productId());
        assertNull(result.quantity());
        assertNotNull(result.reason());
        assertFalse(result.reason().isBlank());
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO snapshot(long id, String name, String config) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder().id(id).activeOrderId(10L).workOrderId(30L)
                .routeId(40L).routeVersionId(70L).routeProcessId(100 + id).processId(7L)
                .processNameSnapshot(name).productionConfigSnapshotJson(config).build();
    }

    private static MesProcessPoolReportAllocationDO allocation(long eventId, String quantity) {
        return MesProcessPoolReportAllocationDO.builder().id(200 + eventId).eventId(eventId).reviewId(300 + eventId)
                .activeOrderId(10L).workOrderId(30L).routeProcessId(101L).processId(7L).lifecycleStatus("CURRENT")
                .allocatedQuantity(new BigDecimal(quantity)).build();
    }

    private static MesProProcessPoolEventDO event(long id, String pool, String quantity) {
        return MesProProcessPoolEventDO.builder().id(id).eventType("PRODUCTION_SUBMIT").workOrderId(30L)
                .routeId(40L).routeProcessId(101L).processId(7L).reportOutputQuantity(new BigDecimal(pool))
                .rawPayload("""
                        {"outputQuantity":%s,"lossQuantity":2,"materialDetails":[
                         {"materialId":501,"outputQuantity":%s,"lossQuantity":2},{"materialId":502,"outputQuantity":80}]}
                        """.formatted(pool, quantity)).build();
    }

    private static MesProcessPoolSubmissionReviewDO approved(long eventId) {
        return MesProcessPoolSubmissionReviewDO.builder().id(300 + eventId).eventId(eventId)
                .leaderType("PRODUCTION").reviewStatus("APPROVED").reviewedAt(LocalDateTime.of(2026, 12, 1, 8, 0))
                .leaderUserId(8L).reviewSignatureId(9L).reviewSignatureUserId(8L).reviewSignatureSnapshotJson("{}").build();
    }
}
