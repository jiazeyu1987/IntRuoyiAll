package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderActiveOrderDetailReadDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackPayloadReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineProcessPoolContextReqVO;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackPayloadSplitter;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class MesFormalLossMaterialUnitTest {
    @Test void sharedDetailResponseKeepsFrozenUnitsAndSignedMaterialReasonsThroughJsonTransport() throws Exception {
        var row = new MesTeamLeaderActiveOrderDetailReadDO();
        row.setOriginalPayloadJson("""
            {"materialDetails":[{"materialId":31,"materialCode":"A","materialName":"杠杆",
            "outputQuantity":415,"lossQuantity":1,"lossDetails":[{"reasonId":81,"reasonCode":"R1",
            "reasonName":"调机损耗","quantity":1}]}]}
            """);
        List<MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail> materials = ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "resolveSubmissionMaterials", row, 8101L);
        var materialUsage = usage("支", "支");
        var process = new MesTeamLeaderActiveOrderDetail.ProcessDetail().setRouteProcessId(10L).setProcessId(20L)
                .setInputMaterials(List.of(materialUsage))
                .setSubmissions(List.of(new MesTeamLeaderActiveOrderDetail.SubmissionDetail()
                        .setEventId(2123251871389360001L).setMaterials(materials)));
        var summary = new MesFormalProductionLossSummary().setStatus("FROZEN").setSources(List.of(
                new MesFormalProductionLossSummary.Source().setRouteProcessId(10L).setProcessId(20L)
                        .setEventId("2123251871389360001").setLossQuantity(BigDecimal.ONE)
                        .setLossDetails(List.of(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail()
                                .setReasonId(81L).setReasonCode("R1").setReasonName("调机损耗").setQuantity(BigDecimal.ONE)))));
        var bo = new MesTeamLeaderActiveOrderDetail().setInputMaterialUsages(List.of(materialUsage))
                .setProcesses(List.of(process)).setFormalLossSummary(summary);
        // Release, batch history and leader detail call this same explicit response conversion.
        var response = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(bo);
        assertEquals("支", response.getInputMaterialUsages().get(0).getUnitName());
        assertFalse(response.getInputMaterialUsages().get(0).getUnitConflict());
        assertEquals("支", response.getProcesses().get(0).getInputMaterials().get(0).getUnitName());
        var signedLoss = response.getProcesses().get(0).getSubmissions().get(0).getMaterials().get(0).getLossDetails().get(0);
        assertEquals(81L, signedLoss.getReasonId());
        assertEquals("R1", signedLoss.getReasonCode());
        assertEquals("调机损耗", signedLoss.getReasonName());
        assertEquals(BigDecimal.ONE, signedLoss.getQuantity());
        var json = JSON.parseObject(JSON.toJSONString(response));
        assertEquals("支", json.getJSONArray("inputMaterialUsages").getJSONObject(0).getString("unitName"));
        var submissionJson = json.getJSONArray("processes").getJSONObject(0)
                .getJSONArray("submissions").getJSONObject(0);
        assertEquals("2123251871389360001", submissionJson.getString("eventId"));
        assertEquals("R1", submissionJson.getJSONArray("materials").getJSONObject(0)
                .getJSONArray("lossDetails").getJSONObject(0).getString("reasonCode"));
        assertEquals("2123251871389360001", json.getJSONObject("formalLossSummary")
                .getJSONArray("sources").getJSONObject(0).getString("eventId"));
        materialUsage.setUnitName(null).setUnitConflict(true);
        var conflict = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(bo).getInputMaterialUsages().get(0);
        assertNull(conflict.getUnitName());
        assertTrue(conflict.getUnitConflict());
    }

    @Test void signedMaterialReasonsRemainAttachedToTheirOwnMaterial() {
        var row = new MesTeamLeaderActiveOrderDetailReadDO();
        row.setOriginalPayloadJson("""
            {"materialDetails":[{"materialId":31,"materialCode":"A","materialName":"杠杆",
            "outputQuantity":415,"lossQuantity":1,"lossDetails":[{"reasonId":81,"reasonCode":"R1",
            "reasonName":"调机损耗","quantity":1}]}]}
            """);
        List<MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail> materials = ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "resolveSubmissionMaterials", row, 8101L);
        assertEquals("A", materials.get(0).getMaterialCode());
        assertEquals("调机损耗", materials.get(0).getLossDetails().get(0).getReasonName());
        assertEquals("1", materials.get(0).getLossDetails().get(0).getQuantity().toPlainString());
    }

    @Test void materialUnitComesOnlyFromTheFrozenIssuesAndMissingValuesAreNotInferred() throws Exception {
        var one = usage("米", "米");
        assertEquals("米", one.getUnitName());
        assertFalse(one.getUnitConflict());
        assertNull(usage("米", null).getUnitName());
        var conflict = usage("支", "米");
        assertNull(conflict.getUnitName());
        assertTrue(conflict.getUnitConflict());
        assertNull(usage(null, null).getUnitName());
    }

    @Test void signedProductLossKeepsItsUnitThroughSharedResponseAndJson() {
        for (String processName : List.of("硅化Ⅰ工序", "检测工序", "单包装工序")) {
            JSONObject payload = productPayload("{\"outputMaterialIds\":[]}");
            String original = payload.toJSONString();
            String unit = productUnit(payload);
            assertEquals("支", unit);
            List<MesTeamLeaderActiveOrderDetail.LossDetail> losses = ReflectionTestUtils.invokeMethod(
                    MesTeamLeaderActiveOrderDetailServiceImpl.class, "resolveSubmissionLossDetails",
                    payload.get("lossDetails"), 8101L);
            var bo = new MesTeamLeaderActiveOrderDetail().setProcesses(List.of(
                    new MesTeamLeaderActiveOrderDetail.ProcessDetail().setProcessName(processName)
                            .setSubmissions(List.of(new MesTeamLeaderActiveOrderDetail.SubmissionDetail()
                                    .setEventId(12345L).setOriginalLossQuantity(BigDecimal.ONE)
                                    .setProductLossQuantityUnit(unit).setLossDetails(losses)))));
            var response = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(bo);
            var submission = response.getProcesses().get(0).getSubmissions().get(0);
            assertEquals("支", submission.getProductLossQuantityUnit());
            assertEquals(BigDecimal.ONE, submission.getOriginalLossQuantity());
            assertEquals("其他损耗", submission.getLossDetails().get(0).getReasonName());
            assertEquals("支", JSON.parseObject(JSON.toJSONString(response)).getJSONArray("processes")
                    .getJSONObject(0).getJSONArray("submissions").getJSONObject(0).getString("productLossQuantityUnit"));
            assertEquals(original, payload.toJSONString());
        }
    }

    @Test void missingMaterialOrFrozenContextNeverBecomesProductLoss() {
        assertNull(productUnit(productPayload("{\"outputMaterialIds\":[31]}")));
        assertNull(productUnit(productPayload("{}")));
        var payload = productPayload("{\"outputMaterialIds\":[]}");
        payload.remove("materialDetails");
        assertNull(productUnit(payload));
        payload = productPayload("{\"outputMaterialIds\":[]}");
        payload.put("materialDetails", List.of(java.util.Map.of("materialId", 31)));
        assertNull(productUnit(payload));
        payload = productPayload("{\"outputMaterialIds\":[]}");
        payload.remove("productionSubmitContext");
        assertNull(productUnit(payload));
        payload = productPayload("{\"outputMaterialIds\":[]}");
        payload.getJSONObject("productionSubmitContext").put("productionConfigSnapshotSha256", "changed");
        assertNull(productUnit(payload));
        for (String field : List.of("activeOrderId", "routeProcessId", "processId",
                "activeOrderProcessSnapshotId")) {
            payload = productPayload("{\"outputMaterialIds\":[]}");
            payload.getJSONObject("activeOrderProcess").put(field, 99999L);
            assertNull(productUnit(payload), field);
        }
        payload = productPayload("{\"outputMaterialIds\":[]}");
        payload.getJSONObject("productionSubmitContext").put("activeOrderProcessSnapshotId", 99999L);
        assertNull(productUnit(payload));
    }

    @Test void inProcessReadsOnlyDisplayedMaterialUnitsOnceAndKeepsTheProjectionThroughResponse() {
        var inspector = org.mockito.Mockito.mock(MesFormalProductionPickListSourceResolver.class);
        var service = lossUnitService(inspector);
        var order = lossUnitOrder();
        var detail = materialLossDetail();
        org.mockito.Mockito.when(inspector.inspectForCompletion(order, false)).thenReturn(
                new MesFormalProductionPickListSourceResolver.CompletionSources("ORDER", List.of(pickUnitSource("支", "支")), List.of()));
        var result = lossUnitResult(service, order, detail, false);
        assertEquals("CURRENT_PICK", result.source());
        assertEquals("AVAILABLE", result.status());
        assertEquals(List.of(new MesTeamLeaderActiveOrderDetail.MaterialLossUnit("A", "支", false)), result.units());
        org.mockito.Mockito.verify(inspector).inspectForCompletion(order, false);
        org.mockito.Mockito.verifyNoMoreInteractions(inspector);
        detail.setMaterialLossUnitSource(result);
        var response = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(detail);
        var json = JSON.parseObject(JSON.toJSONString(response)).getJSONObject("materialLossUnitSource");
        assertEquals("CURRENT_PICK", json.getString("source"));
        assertEquals("支", json.getJSONArray("units").getJSONObject(0).getString("unitName"));
        assertEquals(1, json.getJSONArray("units").size());
        assertFalse(json.toJSONString().contains("UNRELATED"));
        assertTrue(detail.getInputMaterialUsages().isEmpty());
    }

    @Test void repeatedLossReasonMatchesMaterialTotalOnceAndLeavesMissingUnitUnverified() {
        var inspector = org.mockito.Mockito.mock(MesFormalProductionPickListSourceResolver.class);
        var service = lossUnitService(inspector);
        var order = lossUnitOrder();
        var detail = materialLossDetail();
        var submission = detail.getProcesses().get(0).getSubmissions().get(0);
        var first = submission.getMaterials().get(0);
        submission.setMaterials(List.of(first, new MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail()
                .setMaterialCode("B").setLossDetails(first.getLossDetails())));
        var source = detail.getFormalLossSummary().getSources().get(0);
        var reason = source.getLossDetails().get(0);
        source.setLossDetails(List.of(reason, reason));
        org.mockito.Mockito.when(inspector.inspectForCompletion(order, false)).thenReturn(
                new MesFormalProductionPickListSourceResolver.CompletionSources("ORDER", List.of(pickUnitSource("支", "支")), List.of()));
        var result = lossUnitResult(service, order, detail, false);
        assertEquals("UNVERIFIED", result.status());
        assertEquals(List.of(new MesTeamLeaderActiveOrderDetail.MaterialLossUnit("A", "支", false),
                new MesTeamLeaderActiveOrderDetail.MaterialLossUnit("B", null, false)), result.units());
        source.setLossDetails(List.of(reason, reason, reason));
        assertNull(lossUnitResult(service, order, detail, false));
        org.mockito.Mockito.verify(inspector).inspectForCompletion(order, false);
    }

    @Test void completedAndHistoricalReadsNeverConsultCurrentIssues() {
        var inspector = org.mockito.Mockito.mock(MesFormalProductionPickListSourceResolver.class);
        var service = lossUnitService(inspector);
        var order = lossUnitOrder();
        var detail = materialLossDetail().setCompletionPickSnapshotPresent(true).setInputMaterialUsages(List.of(
                new MesTeamLeaderActiveOrderDetail.InputMaterialDetail().setMaterialCode("A").setUnitName("米")));
        var frozen = lossUnitResult(service, order, detail, false);
        assertEquals("COMPLETION_FROZEN", frozen.source());
        assertEquals("米", frozen.units().get(0).unitName());
        detail.setCompletionPickSnapshotPresent(false);
        assertEquals("UNVERIFIED", lossUnitResult(service, order, detail, true).source());
        order.setBusinessStatus("COMPLETED");
        assertEquals("UNVERIFIED", lossUnitResult(service, order, detail, false).source());
        org.mockito.Mockito.verifyNoInteractions(inspector);
    }

    @Test void legalPickIssuesStayVisibleWhileIdentityAndTechnicalFailuresPropagate() {
        var inspector = org.mockito.Mockito.mock(MesFormalProductionPickListSourceResolver.class);
        var service = lossUnitService(inspector);
        var order = lossUnitOrder();
        var detail = materialLossDetail();
        org.mockito.Mockito.when(inspector.inspectForCompletion(order, false)).thenReturn(
                new MesFormalProductionPickListSourceResolver.CompletionSources("ORDER", List.of(), List.of(
                        new MesOrderException("PICK_LIST_UNAPPROVED", "领料单SECRET未审核"))));
        var issue = lossUnitResult(service, order, detail, false);
        assertEquals("UNVERIFIED", issue.status());
        assertTrue(issue.message().contains("未审核"));
        assertFalse(issue.message().contains("SECRET"));
        assertTrue(issue.units().isEmpty());
        var identityFailure = new MesFormalProductionPickListSourceException("FORMAL_PICK_LIST_ITEM_IDENTITY_INVALID");
        org.mockito.Mockito.when(inspector.inspectForCompletion(order, false)).thenThrow(identityFailure);
        assertSame(identityFailure, assertThrows(MesFormalProductionPickListSourceException.class,
                () -> lossUnitResult(service, order, detail, false)));
        var technicalFailure = new IllegalStateException("source read failed");
        org.mockito.Mockito.doThrow(technicalFailure).when(inspector).inspectForCompletion(order, false);
        assertSame(technicalFailure, assertThrows(IllegalStateException.class,
                () -> lossUnitResult(service, order, detail, false)));
    }

    @Test void currentUnitConflictsAndMissingUnitsAreNotInferredAndUnmatchedLossesDoNotReadIssues() {
        var source = pickUnitSource("支", "米");
        MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource conflict = ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "currentPickLossUnits", java.util.Set.of("A"), List.of(source));
        assertEquals("UNVERIFIED", conflict.status());
        assertNull(conflict.units().get(0).unitName());
        assertTrue(conflict.units().get(0).unitConflict());
        MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource missing = ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "currentPickLossUnits", java.util.Set.of("A"), List.of(pickUnitSource("支", null)));
        assertNull(missing.units().get(0).unitName());
        var inspector = org.mockito.Mockito.mock(MesFormalProductionPickListSourceResolver.class);
        var detail = materialLossDetail();
        detail.getFormalLossSummary().getSources().get(0).getLossDetails().get(0).setQuantity(new BigDecimal("2"));
        assertNull(lossUnitResult(lossUnitService(inspector), lossUnitOrder(), detail, false));
        org.mockito.Mockito.verifyNoInteractions(inspector);
    }

    @Test void currentManualRegistrationRetainsItsOwnBusinessUnit() {
        var selected = new OrderPickSelection(1, "MANUAL", 901L, "MES-ML-901", null, null, 9001L,
                java.time.LocalDateTime.of(2026, 12, 27, 10, 0), "ORDER",
                List.of(new OrderPickSelection.Line(902L, null, "A", "物料A", null, "盒", "LOT", BigDecimal.ONE)));
        MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource result = ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "currentPickLossUnits", java.util.Set.of("A"), List.of(selected.source()));
        assertEquals("AVAILABLE", result.status());
        assertEquals("盒", result.units().get(0).unitName());
    }

    private MesTeamLeaderActiveOrderDetailServiceImpl lossUnitService(MesFormalProductionPickListSourceResolver inspector) {
        var service = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderDetailServiceImpl.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service, "lossUnitPickSources", inspector);
        return service;
    }

    private cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO lossUnitOrder() {
        return new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO()
                .setId(8101L).setWorkOrderId(8201L).setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE");
    }

    private MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource lossUnitResult(MesTeamLeaderActiveOrderDetailServiceImpl service,
            cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO order,
            MesTeamLeaderActiveOrderDetail detail, boolean archived) {
        return ReflectionTestUtils.invokeMethod(service, "resolveMaterialLossUnitSource", order, detail, archived);
    }

    private MesTeamLeaderActiveOrderDetail materialLossDetail() {
        var loss = new MesTeamLeaderActiveOrderDetail.LossDetail().setReasonId(81L).setReasonCode("R1")
                .setReasonName("其他损耗").setQuantity(BigDecimal.ONE);
        return new MesTeamLeaderActiveOrderDetail().setProcesses(List.of(
                new MesTeamLeaderActiveOrderDetail.ProcessDetail().setRouteProcessId(10L).setProcessId(20L)
                        .setSubmissions(List.of(new MesTeamLeaderActiveOrderDetail.SubmissionDetail().setEventId(12345L)
                                .setMaterials(List.of(new MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail()
                                        .setMaterialCode("A").setLossDetails(List.of(loss))))))))
                .setFormalLossSummary(new MesFormalProductionLossSummary().setStatus("LIVE").setSources(List.of(
                        new MesFormalProductionLossSummary.Source().setRouteProcessId(10L).setProcessId(20L).setEventId("12345")
                                .setLossDetails(List.of(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail()
                                        .setReasonId(81L).setReasonCode("R1").setReasonName("其他损耗").setQuantity(BigDecimal.ONE))))));
    }

    private MesFormalProductionPickListSourceResolver.Source pickUnitSource(String first, String second) {
        var itemA = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO.builder()
                .materialNumber("A").unitName(first).build();
        var itemB = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO.builder()
                .materialNumber("A").unitName(second).build();
        var unrelated = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO.builder()
                .materialNumber("UNRELATED").unitName("张").build();
        return new MesFormalProductionPickListSourceResolver.Source(null, List.of(itemA, itemB, unrelated), "source-hash");
    }

    private JSONObject productPayload(String config) {
        // The frontend supplies the frozen context unchanged. The real splitter replaces
        // activeOrderProcess, so the test must consume its persisted shape, not a hand-written event.
        var raw = new java.util.LinkedHashMap<String, Object>();
        raw.put("productionSubmitContext", java.util.Map.of("activeOrderProcessSnapshotId", 8301L,
                "productionConfigSnapshotJson", config,
                "productionConfigSnapshotSha256", MesDeviceSelectionSnapshotCodec.sha256(config)));
        raw.put("activeOrderProcess", java.util.Map.of("activeOrderId", 8101L, "workOrderId", 8201L,
                "activeOrderProcessSnapshotId", 8301L, "routeProcessId", 10L, "processId", 20L));
        var loss = new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO()
                .setReasonId(81L).setReasonCode("R1").setReasonName("其他损耗").setQuantity(BigDecimal.ONE);
        var request = new MesProFrontlineFeedbackSubmitReqVO()
                .setActualEmployeeId(9001L).setRawPayload(raw).setMaterialDetails(List.of())
                .setFeedbackPayload(new MesProFrontlineFeedbackPayloadReqVO()
                        .setWorkOrderId(8201L).setRouteId(30L).setProcessId(20L)
                        .setActiveOrderProcessSnapshotId(8301L)
                        .setOutputQuantity(new BigDecimal("20023")).setLossQuantity(BigDecimal.ONE)
                        .setLossDetails(List.of(loss)))
                .setProcessPoolContext(new MesProFrontlineProcessPoolContextReqVO()
                        .setActiveOrderId(8101L).setWorkOrderId(8201L).setRouteId(30L)
                        .setRouteProcessId(10L).setProcessId(20L).setTemplateType("PRODUCTION_SIMPLE"));
        var event = new MesProFrontlineFeedbackPayloadSplitter()
                .split(request, 9001L, java.time.LocalDateTime.of(2026, 12, 27, 10, 0))
                .getProcessPoolEventPayload();
        JSONObject payload = JSON.parseObject(JSON.toJSONString(event.getRawPayload()));
        assertFalse(payload.getJSONObject("activeOrderProcess").containsKey("workOrderId"));
        assertEquals(8301L, payload.getJSONObject("activeOrderProcess").getLong("activeOrderProcessSnapshotId"));
        assertEquals(8301L, payload.getJSONObject("productionSubmitContext").getLong("activeOrderProcessSnapshotId"));
        assertEquals(config, payload.getJSONObject("productionSubmitContext").getString("productionConfigSnapshotJson"));
        return payload;
    }

    private String productUnit(JSONObject payload) {
        var row = new MesTeamLeaderActiveOrderDetailReadDO().setActiveOrderId(8101L).setWorkOrderId(8201L)
                .setRouteProcessId(10L).setProcessId(20L).setSnapshotId(8301L);
        return ReflectionTestUtils.invokeMethod(MesTeamLeaderActiveOrderDetailServiceImpl.class,
                "resolveProductLossQuantityUnit", payload, row, 8101L);
    }

    private MesTeamLeaderActiveOrderDetail.InputMaterialDetail usage(String first, String second) throws Exception {
        var type = Class.forName(MesTeamLeaderActiveOrderDetailServiceImpl.class.getName() + "$InputMaterialUsageAccumulator");
        var constructor = type.getDeclaredConstructor(String.class);
        constructor.setAccessible(true);
        var value = constructor.newInstance("A");
        for (int index = 0; index < 2; index++) {
            JSONObject header = JSON.parseObject("{\"sourceBillNo\":\"P" + index + "\",\"pickListId\":" + (index + 1) + "}");
            JSONObject item = JSON.parseObject("{\"lotNumber\":\"LOT\",\"actualQuantity\":1}");
            item.put("unitName", index == 0 ? first : second);
            ReflectionTestUtils.invokeMethod(value, "add", 8101L, header, (long) index + 10, item, "frozen-hash");
        }
        return ReflectionTestUtils.invokeMethod(value, "toDetail");
    }
}
