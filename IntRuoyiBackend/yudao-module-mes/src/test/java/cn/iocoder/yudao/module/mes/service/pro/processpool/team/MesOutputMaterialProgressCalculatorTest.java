package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MesOutputMaterialProgressCalculatorTest {

    @Test
    void correctedMaterialIdentityCannotBeRoundedOrTruncatedDuringReview() {
        var frozen = snapshot(10L, 30L, """
                {"outputMaterialIds":["2121333283992751767"],"outputMaterialQuantityFactors":{"2121333283992751767":1}}
                """);
        var event = productionSubmit(401L, 30L, "100", "{}");
        java.util.function.Function<String, BigDecimal> progress = id -> {
            event.setRawPayload("""
                    {"outputQuantity":100,"materialDetails":[{"materialId":%s,"outputQuantity":100}]}
                    """.formatted(id));
            return MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(activeOrder(10L, 30L),
                    frozen, List.of(event), List.of(allocation(201L, 10L, 30L, 401L, "100")));
        };
        assertEquals(BigDecimal.valueOf(100).setScale(6), progress.apply("\"2121333283992751767\""));
        assertEquals(BigDecimal.valueOf(100).setScale(6), progress.apply("2121333283992751767"));
        for (String id : List.of("2121333283992751767.5", "20568077357702303383", "\"02121333283992751767\"",
                "\"2121333283992751768\"")) {
            assertThrows(ServiceException.class, () -> progress.apply(id));
        }
    }

    @Test
    void partialAllocationCapsWholeEventMaterialDetails() {
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L),
                snapshot(10L, 30L, "{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":{\"501\":1}}"),
                List.of(productionSubmit(401L, 30L,
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100}]}")),
                List.of(allocation(201L, 10L, 30L, 401L, "40")));

        assertEquals(BigDecimal.valueOf(40).setScale(6), progress);
    }

    @Test
    void currentOrderProgressIgnoresOtherOrderAllocationQuantityForSameEvent() {
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L),
                snapshot(10L, 30L, "{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":{\"501\":1}}"),
                List.of(productionSubmit(401L, 30L,
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100}]}")),
                List.of(
                        allocation(201L, 10L, 30L, 401L, "40"),
                        allocation(202L, 11L, 31L, 401L, "60")));

        assertEquals(BigDecimal.valueOf(40).setScale(6), progress);
    }

    @Test
    void crossWorkOrderAllocationUsesSourceEventAndTargetAllocation() {
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(11L, 31L),
                snapshot(11L, 31L, "{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":{\"501\":1}}"),
                List.of(productionSubmit(401L, 30L,
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100}]}")),
                List.of(allocation(202L, 11L, 31L, 401L, "60")));

        assertEquals(BigDecimal.valueOf(60).setScale(6), progress);
    }

    @Test
    void allOutputsUseMinimumAfterPartialAllocation() {
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L),
                snapshot(10L, 30L, "{\"outputMaterialIds\":[501,502],\"outputMaterialQuantityFactors\":{\"501\":1,\"502\":1}}"),
                List.of(productionSubmit(401L, 30L,
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100},"
                                + "{\"materialId\":502,\"outputQuantity\":80}]}")),
                List.of(allocation(201L, 10L, 30L, 401L, "40")));

        assertEquals(BigDecimal.valueOf(32).setScale(6), progress);
    }

    @Test
    void multiOutputSplitAllocationsUseMinimumAcrossRequiredOutputs() {
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L),
                snapshot(10L, 30L, "{\"outputMaterialIds\":[501,502],\"outputMaterialQuantityFactors\":{\"501\":1,\"502\":1}}"),
                List.of(
                        productionSubmit(401L, 30L, "100",
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100},{\"materialId\":502,\"outputQuantity\":0}]}"),
                        productionSubmit(402L, 30L, "100",
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":0},{\"materialId\":502,\"outputQuantity\":100}]}")),
                List.of(
                        allocation(201L, 10L, 30L, 401L, "80"),
                        allocation(202L, 10L, 30L, 402L, "40")));

        assertEquals(BigDecimal.valueOf(40).setScale(6), progress);
    }

    @Test
    void explicitlyMarkedHistoricalRouteAllowsSplitDetailsAndUsesHistoricalUnitRule() {
        var snapshot = legacyOutputSnapshot(10L, 30L,
                "{\"outputMaterialIds\":[501,502]}", 402L);
        var events = List.of(
                productionSubmit(401L, 30L, "50",
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50}]}"),
                productionSubmit(402L, 30L, "50",
                        "{\"materialDetails\":[{\"materialId\":502,\"outputQuantity\":50}]}"));
        var allocations = List.of(allocation(201L, 10L, 30L, 401L, "50"),
                allocation(202L, 10L, 30L, 402L, "50"));

        assertEquals(BigDecimal.valueOf(50).setScale(6),
                MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                        activeOrder(10L, 30L), snapshot, events, allocations));
    }

    @Test
    void historicalApprovedProgressTreatsUncoveredOutputAsZero() {
        var snapshot = legacyOutputSnapshot(10L, 30L,
                "{\"outputMaterialIds\":[501,502]}", 401L);

        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L), snapshot,
                List.of(productionSubmit(401L, 30L, "50",
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50}]}")),
                List.of(allocation(201L, 10L, 30L, 401L, "50")));

        assertEquals(BigDecimal.ZERO.setScale(6), progress);
    }

    @Test
    void missingFactorsWithoutExplicitHistoricalMarkerStillFails() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                        activeOrder(10L, 30L), snapshot(10L, 30L,
                                "{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":null}"),
                        List.of(productionSubmit(401L, 30L,
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50}]}")),
                        List.of(allocation(201L, 10L, 30L, 401L, "50"))));

        assertEquals(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode(), ex.getCode());
        assertEquals("活跃订单完成缺少正式三类回填来源：activeOrderId=10，blocker=PRODUCTION_OUTPUT_MATERIAL_QUANTITY_FACTORS",
                ex.getMessage());
    }

    @Test
    void historicalZeroOutputIsValidCoverageAndReportsZeroProgress() {
        var snapshot = legacyOutputSnapshot(10L, 30L,
                "{\"outputMaterialIds\":[501,502]}", 402L);
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L), snapshot,
                List.of(productionSubmit(401L, 30L, "50",
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50},"
                                + "{\"materialId\":502,\"outputQuantity\":0}]}")),
                List.of(allocation(201L, 10L, 30L, 401L, "50")));

        assertEquals(BigDecimal.ZERO.setScale(6), progress);
    }

    @Test
    void eventAfterHistoricalWatermarkMustContainEveryOutput() {
        var snapshot = legacyOutputSnapshot(10L, 30L,
                "{\"outputMaterialIds\":[501,502]}", 401L);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                        activeOrder(10L, 30L), snapshot,
                        List.of(productionSubmit(402L, 30L, "50",
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50}]}")),
                        List.of(allocation(201L, 10L, 30L, 402L, "50"))));

        assertEquals(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode(), ex.getCode());
        assertEquals("活跃订单完成缺少正式三类回填来源：activeOrderId=10，blocker=PRODUCTION_OUTPUT_MATERIAL_COMPLETENESS",
                ex.getMessage());
    }

    @Test
    void historicalMarkerRejectsExplicitNullFactorFieldAndInvalidSnapshotHash() {
        var explicitNull = legacyOutputSnapshot(10L, 30L,
                "{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":null}", 401L);
        var badHash = legacyOutputSnapshot(10L, 30L,
                "{\"outputMaterialIds\":[501]}", 401L).setProductionConfigSnapshotSha256("wrong");

        assertThrows(ServiceException.class, () -> MesOutputMaterialProgressCalculator
                .calculateConservativeProcessProgress(activeOrder(10L, 30L), explicitNull,
                        List.of(productionSubmit(401L, 30L,
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50}]}")),
                        List.of(allocation(201L, 10L, 30L, 401L, "50"))));
        assertThrows(ServiceException.class, () -> MesOutputMaterialProgressCalculator
                .calculateConservativeProcessProgress(activeOrder(10L, 30L), badHash,
                        List.of(productionSubmit(401L, 30L,
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50}]}")),
                        List.of(allocation(201L, 10L, 30L, 401L, "50"))));
    }

    @Test
    void splitAndCombinedOutputSubmissionsReturnSameConservativeProgress() {
        BigDecimal splitProgress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L),
                snapshot(10L, 30L, "{\"outputMaterialIds\":[501,502],\"outputMaterialQuantityFactors\":{\"501\":1,\"502\":1}}"),
                List.of(
                        productionSubmit(401L, 30L, "50",
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50},{\"materialId\":502,\"outputQuantity\":0}]}"),
                        productionSubmit(402L, 30L, "50",
                                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":0},{\"materialId\":502,\"outputQuantity\":50}]}")),
                List.of(
                        allocation(201L, 10L, 30L, 401L, "50"),
                        allocation(202L, 10L, 30L, 402L, "50")));
        BigDecimal combinedProgress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L),
                snapshot(10L, 30L, "{\"outputMaterialIds\":[501,502],\"outputMaterialQuantityFactors\":{\"501\":1,\"502\":1}}"),
                List.of(productionSubmit(403L, 30L, "50",
                        "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50},"
                                + "{\"materialId\":502,\"outputQuantity\":50}]}")),
                List.of(allocation(203L, 10L, 30L, 403L, "50")));

        assertEquals(BigDecimal.valueOf(50).setScale(6), splitProgress);
        assertEquals(splitProgress, combinedProgress);
    }

    @Test
    void emptyOutputMaterialIdsUseFormalAllocationProgressWithoutMaterialDetails() {
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L),
                snapshot(10L, 30L, "{\"outputMaterialIds\":[]}"),
                List.of(productionSubmit(401L, 30L, "{}")),
                List.of(allocation(201L, 10L, 30L, 401L, "40")));

        assertEquals(BigDecimal.valueOf(40).setScale(6), progress);
    }

    @Test
    void missingOutputMaterialIdsStillFailsFast() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                        activeOrder(10L, 30L),
                        snapshot(10L, 30L, "{\"inputMaterialIds\":[]}"),
                        List.of(productionSubmit(401L, 30L, "{}")),
                        List.of(allocation(201L, 10L, 30L, 401L, "40"))));

        assertEquals(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode(), ex.getCode());
        assertEquals("活跃订单完成缺少正式三类回填来源：activeOrderId=10，blocker=PRODUCTION_OUTPUT_MATERIAL_IDS_REQUIRED",
                ex.getMessage());
    }

    @Test
    void progressUsesMinimumButCapacityUsesMaximumAfterDividingByFactors() {
        var order = activeOrder(10L, 30L);
        var snapshot = snapshotWithoutFixtureFactors(10L, 30L,
                "{\"outputMaterialIds\":[501,502,503],"
                        + "\"outputMaterialQuantityFactors\":{\"501\":2,\"502\":1,\"503\":3}}");
        var events = List.of(productionSubmit(401L, 30L, "500",
                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":1000},"
                        + "{\"materialId\":502,\"outputQuantity\":400},"
                        + "{\"materialId\":503,\"outputQuantity\":1200}]}"));
        var allocations = List.of(allocation(201L, 10L, 30L, 401L, "500"));
        BigDecimal progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                order, snapshot, events, allocations);

        assertEquals(BigDecimal.valueOf(400).setScale(6), progress);
        assertEquals(BigDecimal.valueOf(500).setScale(6), MesOutputMaterialProgressCalculator.calculateMaximumProcessQuantity(
                order, snapshot, events, List.of(allocation(201L, 10L, 30L, 401L, "500"))));
        var materialTotals = MesOutputMaterialProgressCalculator.cumulativeOutputQuantities(
                order, snapshot, events, allocations);
        assertEquals(0, materialTotals.get(501L).compareTo(new BigDecimal("1000")));
        assertEquals(0, materialTotals.get(502L).compareTo(new BigDecimal("400")));
        assertEquals(0, materialTotals.get(503L).compareTo(new BigDecimal("1200")));
    }

    private static final String GAUGES = """
            {"outputMaterialIds":[501,502],"outputMaterialQuantityFactors":{"501":1,"502":1}}
            """;

    private MesKingdeeProductionMaterialListDO required(String code) {
        return MesKingdeeProductionMaterialListDO.builder().workOrderId(30L).sourceBillNo("BOM-1")
                .childMaterialCode(code).requiredQuantity(new BigDecimal("2020")).build();
    }

    private String freeze(boolean recalculate, MesKingdeeProductionMaterialListDO... rows) {
        var config = JSON.parseObject(GAUGES);
        MesOutputCompletionRule.freezeSelection(config, 100L, 30L, "清洁工序", List.of(
                MesMdItemDO.builder().id(501L).code("A001.02.033.106").build(),
                MesMdItemDO.builder().id(502L).code("A001.02.033.107").build()), List.of(rows));
        if (recalculate) config.put("outputRuleRecalculated", true);
        return config.toJSONString();
    }

    private BigDecimal approvedGaugeOutput(String config, String details, int total) {
        return MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(activeOrder(10L, 30L),
                snapshot(10L, 30L, config), List.of(productionSubmit(401L, 30L, String.valueOf(total),
                        "{\"materialDetails\":[" + details + "]}")),
                List.of(allocation(201L, 10L, 30L, 401L, String.valueOf(total))));
    }

    @Test
    void reportedChoiceUsesEitherGaugeButNeverAddsDifferentSpecifications() {
        var rule = JSON.parseObject(GAUGES);
        rule.put("outputCompletionMode", "REPORT_ANY");
        String config = rule.toJSONString();
        String first = """
                {"materialId":501,"outputQuantity":1220},{"materialId":502,"outputQuantity":0}
                """;
        String second = """
                {"materialId":501,"outputQuantity":0},{"materialId":502,"outputQuantity":1220}
                """;
        assertEquals(0, approvedGaugeOutput(GAUGES, first, 1220).signum());
        assertEquals(new BigDecimal("1220.000000"), approvedGaugeOutput(config, first, 1220));
        assertEquals(new BigDecimal("1220.000000"), approvedGaugeOutput(config, second, 1220));
        rule.getJSONObject("outputMaterialQuantityFactors").put("502", 2);
        var events = List.of(productionSubmit(401L, 30L, "610", "{\"materialDetails\":[" + first.replace("1220", "610") + "]}"),
                productionSubmit(402L, 30L, "610", "{\"materialDetails\":[" + second + "]}"));
        var allocations = List.of(allocation(201L, 10L, 30L, 401L, "610"), allocation(202L, 10L, 30L, 402L, "610"));
        assertEquals(new BigDecimal("610.000000"), MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                activeOrder(10L, 30L), snapshot(10L, 30L, rule.toJSONString()), events, allocations));
        assertThrows(ServiceException.class, () -> MesOutputCompletionRule.mode("REPORT_ANY", 1));
    }

    @Test
    void approvedOrder881MO102723RecalculatesFromThreeToFourOfFourteenWithoutChangingTheReport() {
        String signed = """
                {"materialId":501,"outputQuantity":2020},{"materialId":502,"outputQuantity":0}
                """;
        var ratios = new java.util.ArrayList<>(java.util.Collections.nCopies(14, BigDecimal.ZERO));
        for (int i = 0; i < 3; i++) ratios.set(i, BigDecimal.ONE);
        for (boolean recalculate : List.of(false, true)) {
            String config = recalculate ? freeze(true, required("A001.02.033.106")) : GAUGES;
            BigDecimal qty = approvedGaugeOutput(config, signed, 2020);
            ratios.set(3, MesOutputMaterialProgressCalculator.processCompletionRatio(qty, BigDecimal.valueOf(2020)));
            assertEquals(recalculate ? "28.571428" : "21.428571",
                    MesOutputMaterialProgressCalculator.productionProgressPercent(ratios).toPlainString());
        }
    }

    @Test
    void groupedCompletionRequiresEveryChosenOutputAdjustedByItsOwnFactor() {
        String config = """
                {"routeProcessId":101,"processId":1,"inputMaterialIds":[],"outputMaterialIds":[501,503],
                 "outputMaterialGroups":[{"mode":"ALL","materialIds":[501]},{"mode":"ANY","materialIds":[502,503]}],
                 "outputGroupMaterialCodes":{"501":"M501","502":"M502","503":"M503"},
                 "materialGroupVersionId":70,"materialGroupWorkOrderId":30,
                 "materialGroupSelections":{"70:101:outputMaterialGroups:1":{"materialId":503}},
                 "outputMaterialQuantityFactors":{"501":1,"503":2}}
                """;
        var frozen = snapshot(10L, 30L, config).setRouteVersionId(70L)
                .setProductionConfigSnapshotSha256(MesDeviceSelectionSnapshotCodec.sha256(config));
        java.util.function.Function<String, BigDecimal> progress = details ->
                MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(activeOrder(10L, 30L), frozen,
                        List.of(productionSubmit(401L, 30L, "100", "{materialDetails:[" + details + "]}")),
                        List.of(allocation(201L, 10L, 30L, 401L, "100")));
        String first = "{materialId:501,outputQuantity:100}";
        assertEquals("75.000000", progress.apply(first + ",{materialId:503,outputQuantity:150}").toPlainString());
        assertEquals("100.000000", progress.apply(first + ",{materialId:503,outputQuantity:200}").toPlainString());
        assertThrows(ServiceException.class, () -> progress.apply(first));
        assertThrows(ServiceException.class, () -> progress.apply(first + ",{materialId:502,outputQuantity:200}"));
    }

    @Test
    void onlyThePlannedSpecificationCountsAndWrongSpecCannotBeApproved() {
        String selected30 = freeze(false, required("A001.02.033.106"),
                required("A001.02.033.107").setRequiredQuantity(BigDecimal.ZERO));
        String selected40 = freeze(false, required("A001.02.033.107"));
        String half30 = "{\"materialId\":501,\"outputQuantity\":1010}";
        String full40 = "{\"materialId\":502,\"outputQuantity\":2020}";
        assertEquals("1010.000000", approvedGaugeOutput(selected30, half30, 1010).toPlainString());
        assertEquals("2020.000000", approvedGaugeOutput(selected40, full40, 2020).toPlainString());
        assertThrows(ServiceException.class, () -> approvedGaugeOutput(selected30, full40, 2020));
        assertThrows(ServiceException.class, () -> approvedGaugeOutput(freeze(true, required("A001.02.033.106")),
                half30 + "," + full40, 2020));
    }

    @Test
    void anyRequiresExactlyOneBillMatchAndValidConfiguration() {
        assertThrows(ServiceException.class, () -> freeze(false));
        assertThrows(ServiceException.class, () -> freeze(false, required("OTHER")));
        assertThrows(ServiceException.class, () -> freeze(false, required("A001.02.033.106"), required("A001.02.033.107")));
        assertThrows(ServiceException.class, () -> freeze(false, required("A001.02.033.106").setWorkOrderId(31L)));
        assertThrows(ServiceException.class, () -> freeze(false, required("A001.02.033.106").setChildMaterialId(502L)));
        assertThrows(ServiceException.class, () -> MesOutputCompletionRule.mode("ANY", 1));
        assertThrows(ServiceException.class, () -> MesOutputCompletionRule.mode("MAX", 2));
        assertEquals("ALL", MesOutputCompletionRule.mode(null, 2));
    }

    private MesProcessPoolActiveOrderDO activeOrder(Long activeOrderId, Long workOrderId) {
        return MesProcessPoolActiveOrderDO.builder()
                .id(activeOrderId)
                .workOrderId(workOrderId)
                .routeId(40L)
                .build();
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO snapshot(Long activeOrderId, Long workOrderId,
                                                                String productionConfigSnapshotJson) {
        return snapshotWithoutFixtureFactors(activeOrderId, workOrderId, productionConfigSnapshotJson);
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO snapshotWithoutFixtureFactors(Long activeOrderId,
                                                                                     Long workOrderId,
                                                                                     String productionConfigSnapshotJson) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .activeOrderId(activeOrderId)
                .workOrderId(workOrderId)
                .routeId(40L)
                .routeProcessId(101L)
                .processId(1L)
                .plannedQuantitySnapshot(BigDecimal.valueOf(100))
                .productionConfigSnapshotJson(productionConfigSnapshotJson)
                .build();
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO legacyOutputSnapshot(Long activeOrderId, Long workOrderId,
                                                                             String config, Long lastEventId) {
        return snapshot(activeOrderId, workOrderId, config)
                .setProductionConfigMigrationSource("ROUTE_VERSION")
                .setProductionConfigSnapshotSha256(MesDeviceSelectionSnapshotCodec.sha256(config))
                .setOutputV1LastEventId(lastEventId);
    }

    private MesProProcessPoolEventDO productionSubmit(Long eventId, Long workOrderId, String rawPayload) {
        return productionSubmit(eventId, workOrderId, "100", rawPayload);
    }

    private MesProProcessPoolEventDO productionSubmit(Long eventId, Long workOrderId,
                                                      String productionQuantity, String rawPayload) {
        com.alibaba.fastjson.JSONObject payload = com.alibaba.fastjson.JSON.parseObject(rawPayload);
        payload.put("outputQuantity", new BigDecimal(productionQuantity));
        return MesProProcessPoolEventDO.builder()
                .id(eventId)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .workOrderId(workOrderId)
                .routeId(40L)
                .routeProcessId(101L)
                .processId(1L)
                .reportOutputQuantity(new BigDecimal(productionQuantity))
                .rawPayload(payload.toJSONString())
                .build();
    }

    private MesProcessPoolReportAllocationDO allocation(Long allocationId, Long activeOrderId, Long workOrderId,
                                                        Long eventId, String allocatedQuantity) {
        return MesProcessPoolReportAllocationDO.builder()
                .id(allocationId)
                .eventId(eventId)
                .activeOrderId(activeOrderId)
                .workOrderId(workOrderId)
                .routeProcessId(101L)
                .processId(1L)
                .allocatedQuantity(new BigDecimal(allocatedQuantity))
                .build();
    }
}
