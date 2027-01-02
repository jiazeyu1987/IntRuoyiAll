package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDetailReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrOperationAuditEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderActiveOrderEventPartyReadDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderActiveOrderDetailReadDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterialService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
// Verification DTOs are consumer-port fixtures, not evidence of the creation-audit algorithm.
class MesTeamLeaderActiveOrderDetailServiceImplTest {
    @Test
    void pqcOrderContextKeepsAllocationSeparateFromOriginalOutputAndChecksEveryOrder() {
        var submitted = row(1L, 21L, 31L, "组装", "10", 41L, "4", "甲", null, "2026-01-01T10:00:00")
                .setBatchCode("B1").setProductSpecification("S1").setWorkOrderQuantity(BigDecimal.TEN)
                .setOriginalPayloadJson("""
                        {"outputQuantity":8,"lossQuantity":0,"deviceParameterReadings":[
                          {"deviceId":1,"parameterCode":"TEMP","value":0,"unit":"℃"}]}
                        """);
        var unstarted = row(2L, 22L, 32L, "包装", "10", null, null, null, null, null);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(submitted, unstarted));
        var context = service.getPqcOrderContext(8101L, 9001L);
        assertEquals("B1", context.batchCode());
        assertEquals("S1", context.productSpecification());
        assertEquals(BigDecimal.TEN, context.workOrderQuantity());
        assertEquals(BigDecimal.ZERO, context.processes().get(1).getSubmittedQuantity());
        var process = context.processes().get(0);
        assertEquals(new BigDecimal("4"), process.getSubmittedQuantity());
        var submission = process.getSubmissions().get(0);
        assertEquals(new BigDecimal("8"), submission.getOriginalOutputQuantity());
        assertEquals(BigDecimal.ZERO, submission.getDeviceParameters().get(0).getValue());
        assertNull(submission.getOriginalBusinessIdentityJson());
        assertNull(submission.getSubmitterSignature());
        unstarted.setActiveOrderId(8102L);
        assertThrows(ServiceException.class, () -> service.getPqcOrderContext(8101L, 9001L));
        unstarted.setActiveOrderId(8101L).setWorkOrderId(9002L);
        assertThrows(ServiceException.class, () -> service.getPqcOrderContext(8101L, 9001L));
    }

    @Test
    void pqcProductionContextCarriesPersistedSubmissionAndReviewSignaturesWithTheirOwnTimes() {
        var submittedAt = LocalDateTime.parse("2026-12-30T10:00:00");
        var completedAt = submittedAt.minusHours(1);
        var reviewCompletedAt = submittedAt.plusMinutes(10);
        var reviewSignedAt = submittedAt.plusMinutes(11);
        var submitted = row(1L, 21L, 31L, "组装", "10", 41L, "4", "当前姓名", "复核人", submittedAt.toString())
                .setReviewerSignatureId(20041L).setReviewerSignedAt(reviewSignedAt)
                .setReviewerBusinessOccurredAt(reviewCompletedAt);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(submitted));
        when(timelineReadMapper.selectSignaturesByEventIds(List.of(41L))).thenReturn(List.of(
                new cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineSignatureReadDO()
                        .setEventId(41L).setSignatureId(10041L).setSignerName("冻结签名人").setSignatureType("SUBMISSION")
                        .setCompletedAt(completedAt).setSignedAt(submittedAt.minusSeconds(1)),
                new cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineSignatureReadDO()
                        .setEventId(41L).setSignatureId(20041L).setSignatureType("REVIEW")
                        .setSignedAt(reviewSignedAt).setCompletedAt(reviewCompletedAt)));

        var submission = service.getPqcOrderContext(8101L, 9001L).processes().get(0).getSubmissions().get(0);

        assertEquals(10041L, submission.getSubmitterSignature().getSignatureId());
        assertEquals("冻结签名人", submission.getSubmitterSignature().getSignerName());
        assertEquals(completedAt, submission.getSubmitterSignature().getCompletedAt());
        assertEquals(20041L, submission.getReviewerSignature().getSignatureId());
        assertEquals(reviewSignedAt, submission.getReviewerSignature().getSignedAt());
        assertEquals(reviewCompletedAt, submission.getReviewerSignature().getCompletedAt());
        assertNull(submission.getOriginalBusinessIdentityJson());
        verify(marketReleaseAccess).requireActiveOrderReadable(8101L);
        org.mockito.Mockito.verifyNoInteractions(submissionSignatureIdentityReader);
    }

    @Test
    void submissionLossDetailsUseTheSubmittedSnapshotWithoutResolvingLiveConfiguration() {
        var row = new MesTeamLeaderActiveOrderDetailReadDO();
        row.setOriginalPayloadJson("{\"lossDetails\":[{\"reasonId\":\"2000000000000000001\",\"reasonCode\":\"SHYY-001\",\"reasonName\":\"调机损耗\",\"quantity\":2},{\"reasonId\":82,\"reasonCode\":\"SHYY-002\",\"reasonName\":\"裁切损耗\",\"quantity\":3}]}");
        List<MesTeamLeaderActiveOrderDetail.LossDetail> losses = org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(MesTeamLeaderActiveOrderDetailServiceImpl.class, "resolveSubmissionLossDetails", row, 8101L);
        assertEquals(2, losses.size());
        assertEquals(2000000000000000001L, losses.get(0).getReasonId());
        assertEquals("调机损耗", losses.get(0).getReasonName());
        assertEquals(new BigDecimal("5"), losses.stream().map(MesTeamLeaderActiveOrderDetail.LossDetail::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        row.setOriginalPayloadJson("{}");
        List<?> legacy = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "resolveSubmissionLossDetails", row, 8101L);
        assertEquals(List.of(), legacy);
        row.setOriginalPayloadJson("{\"lossDetails\":[{\"reasonId\":82,\"reasonCode\":\"SHYY-002\",\"reasonName\":\"裁切损耗\",\"quantity\":-1}]}");
        assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "resolveSubmissionLossDetails", row, 8101L));
    }

    @Mock private MesPackagingLeaderAccess packagingAccess;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper timelineReadMapper;
    @Mock private MesTeamLeaderActiveOrderReleaseLossSourceReader formalLossSourceReader;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper formalLossReceiptMapper;
    @Test void formalLossDetailReadsTheSamePortAndShowsPendingWithoutApproval() {
        var order = MesProcessPoolActiveOrderDO.builder().id(10L).workOrderId(20L).routeId(30L).routeVersionId(31L).build();
        order.setTenantId(1L);
        var row = new MesTeamLeaderActiveOrderDetailReadDO().setSnapshotId(501L).setRouteProcessId(301L).setProcessId(401L);
        var detail = new MesTeamLeaderActiveOrderDetail();
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "attachFormalLossSummary", detail, order, List.of(row));
        assertEquals("PENDING", detail.getFormalLossSummary().getStatus());
        var captor = org.mockito.ArgumentCaptor.forClass(MesTeamLeaderActiveOrderReleaseLossReportPlanCommand.class);
        verify(formalLossSourceReader).readOnly(captor.capture());
        assertEquals(1L, captor.getValue().getTenantId());
        assertEquals(10L, captor.getValue().getActiveOrderId());
        assertEquals(31L, captor.getValue().getProcessSnapshots().get(0).getRouteVersionId());
        assertEquals(501L, captor.getValue().getProcessSnapshots().get(0).getId());
    }

    @Test void completedLossDetailUsesFrozenReceiptAndRejectsForeignRouteVersion() {
        var order = MesProcessPoolActiveOrderDO.builder().id(10L).workOrderId(20L).routeId(30L).routeVersionId(31L).build();
        order.setTenantId(1L);
        var receipt = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO()
                .setActiveOrderId(10L).setWorkOrderId(20L).setRouteId(30L).setRouteVersionId(31L)
                .setReceiptStatus("BACKFILL_SUCCEEDED").setHasActualLoss(false).setLossQuantity(BigDecimal.ZERO)
                .setLossConditionFactsJson("[{\"processId\":401,\"lossQuantity\":0,\"status\":\"NO_LOSS\"}]");
        receipt.setTenantId(1L);
        when(formalLossReceiptMapper.selectByActiveOrderId(10L)).thenReturn(receipt);
        var detail = new MesTeamLeaderActiveOrderDetail();
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "attachFormalLossSummary", detail, order, List.of());
        assertEquals("HISTORICAL_FROZEN", detail.getFormalLossSummary().getStatus());
        verify(formalLossSourceReader, never()).readOnly(any());
        receipt.setRouteVersionId(32L);
        assertThrows(IllegalStateException.class, () -> org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "attachFormalLossSummary", detail, order, List.of()));
    }

    @Test
    void replenishmentGroupingCountsEachSourceLineOnce() {
        var material = new MesMdItemDO().setId(100L).setCode("TEST-MATERIAL");
        var header = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO
                .builder().id(200L).sourceBillNo("TEST-REPLENISHMENT").build();
        var first = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO
                .builder().id(301L).productionReplenishmentListId(200L)
                .materialNumber("TEST-MATERIAL").materialName("测试物料").lotNumber("LOT-A")
                .requestedQuantity(BigDecimal.ONE).actualQuantity(BigDecimal.ONE)
                .baseActualQuantity(BigDecimal.ONE).build();
        var second = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO
                .builder().id(302L).productionReplenishmentListId(200L)
                .materialNumber("TEST-MATERIAL").materialName("测试物料").lotNumber("LOT-B")
                .requestedQuantity(new BigDecimal("3")).actualQuantity(new BigDecimal("2"))
                .baseActualQuantity(new BigDecimal("4")).build();
        for (var items : List.of(List.of(first), List.of(first, second))) {
            java.util.Map<String, List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail>> grouped =
                    org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                            "groupSupplementMaterials", 8101L, items, java.util.Map.of(200L, header),
                            java.util.Map.of("TEST-MATERIAL", material));
            var result = grouped.get("TEST-MATERIAL").get(0);
            assertEquals(items.size() == 1 ? BigDecimal.ONE : new BigDecimal("4"), result.getRequestedQuantity());
            assertEquals(items.size() == 1 ? BigDecimal.ONE : new BigDecimal("3"), result.getActualQuantity());
            assertEquals(items.size() == 1 ? BigDecimal.ONE : new BigDecimal("5"), result.getBaseActualQuantity());
            assertEquals(items.stream().map(item -> item.getId()).toList(), result.getSourceReplenishmentListItemIds());
            assertEquals(items.stream().map(item -> item.getLotNumber()).toList(), result.getBatchCodes());
        }
    }

    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper workTaskMapper;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @org.junit.jupiter.api.AfterEach void clearPqcTenant() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
    }

    @ParameterizedTest @ValueSource(strings = {"VALID", "MISMATCH", "INCOMPLETE"})
    void v2PqcSummaryKeepsVerifiedProtocolAndReadDiagnosticStatus(String status) throws Exception {
        var evidence = MesActiveOrderSignatureEvidenceServiceTest.v2PqcEvidence(pqcEvidence("正式放行意见", false));
        stubPqc(evidence);
        when(signatureQueryService.verifyEvidence(7701L)).thenReturn(MesActiveOrderSignatureEvidenceServiceTest.v2PqcVerification(evidence, status));
        var purposeType = Class.forName(MesTeamLeaderActiveOrderDetailServiceImpl.class.getName()+"$PqcSignaturePurpose");
        Object purpose = java.util.Arrays.stream(purposeType.getEnumConstants()).filter(v->v.toString().equals("READ_PROJECTION")).findFirst().orElseThrow();
        var detail = pqcDetail();
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "attachPqcProductionRelease", detail, pqcApplication(), purpose);
        var projection = detail.getPqcProductionRelease().getSignature();
        // A missing audit dimension is incomplete. A conflicting dimension is a mismatch.
        assertEquals(status, projection.getVerification().verificationStatus());
        assertEquals("VALID".equals(status) ? "签署时正式姓名" : "签时姓名未核验", projection.getSignerName());
    }

    @Test
    void v2PqcSummaryRejectsInconsistentOverallVerificationStatus() throws Exception {
        var evidence = MesActiveOrderSignatureEvidenceServiceTest.v2PqcEvidence(pqcEvidence("正式放行意见", false));
        stubPqc(evidence);
        var diagnostic = MesActiveOrderSignatureEvidenceServiceTest.v2PqcVerification(evidence, "INCOMPLETE");
        var json = (com.fasterxml.jackson.databind.node.ObjectNode) cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(diagnostic));
        assertEquals("MISSING", diagnostic.auditBindingStatus());
        json.put("verificationStatus", "MISMATCH");
        when(signatureQueryService.verifyEvidence(7701L)).thenReturn(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(json.toString(), ElectronicSignatureVerificationDTO.class));
        var purposeType = Class.forName(MesTeamLeaderActiveOrderDetailServiceImpl.class.getName() + "$PqcSignaturePurpose");
        Object purpose = java.util.Arrays.stream(purposeType.getEnumConstants())
                .filter(v -> v.toString().equals("READ_PROJECTION")).findFirst().orElseThrow();
        assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "attachPqcProductionRelease", pqcDetail(), pqcApplication(), purpose));
    }

    @ParameterizedTest @NullSource
    @ValueSource(strings = {"PQC_RELEASE", "APPROVE", "首行\n次行\r\n制表\t引号\"路径\\"})
    void pqcSummaryAcceptsExplicitSourceAndKeepsExactSignedContent(String opinion) {
        var application = pqcApplication();
        var evidence = pqcEvidence(opinion, false);
        var detail = pqcDetail();
        stubPqc(evidence);
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "attachPqcProductionRelease", detail, application, formalPqcPurpose());
        assertEquals(evidence.signedAt(), detail.getPqcProductionRelease().getSignature().getSignedAt());
        assertEquals(evidence.id(), detail.getPqcProductionRelease().getSignature().getSignatureId());
        assertEquals("未记录", detail.getPqcProductionRelease().getSignature().getSignerName());
        org.mockito.Mockito.verifyNoInteractions(adminUserService);
        assertEquals(opinion, MesBatchRecordSignatureSubjectAdapter.verifiedUserOpinion(evidence.subjectId(), "PQC_RELEASE", evidence.reason()));
        assertEquals(opinion == null ? "SYSTEM" : "USER", JSON.parseObject(evidence.canonicalContentJson()).getString("opinionSource"));
    }

    @Test void pqcSummaryRejectsForeignActorReceiptTaskTenantAndHashes() {
        var evidence = pqcEvidence("PQC_RELEASE", false);
        var application = pqcApplication();
        stubPqc(evidence);
        application.setPqcDecidedBy(399L);
        assertThrows(RuntimeException.class, () -> attachPqc(application));
        application.setPqcDecidedBy(3001L).setDossierSummaryJson(application.getDossierSummaryJson().replace("7701", "7702"));
        assertThrows(RuntimeException.class, () -> attachPqc(application));
        var finalApplication = pqcApplication();
        finalApplication.setTenantId(2L);
        assertThrows(RuntimeException.class, () -> attachPqc(finalApplication));
        finalApplication.setTenantId(1L);
        when(workTaskMapper.selectOne(org.mockito.ArgumentMatchers.any())).thenReturn(pqcTask().setBusinessScopeId(8802L));
        assertThrows(RuntimeException.class, () -> attachPqc(finalApplication));
        when(workTaskMapper.selectOne(org.mockito.ArgumentMatchers.any())).thenReturn(pqcTask());
        when(signatureQueryService.verifyEvidence(7701L)).thenReturn(pqcVerification(evidence, "VALID", "MISMATCH", "CONSISTENT", "CONSISTENT"));
        assertThrows(RuntimeException.class, () -> attachPqc(finalApplication));
    }

    @Test void pqcSummaryDoesNotAcceptDigestOnlyValidWithMissingAuditOrTime() {
        var evidence = pqcEvidence(null, false);
        stubPqc(evidence);
        for (var dimensions : List.of(new String[]{"MISSING", "CONSISTENT"}, new String[]{"CONSISTENT", "MISSING"})) {
            when(signatureQueryService.verifyEvidence(7701L)).thenReturn(pqcVerification(evidence, "INCOMPLETE", "CONSISTENT", dimensions[0], dimensions[1]));
            assertThrows(RuntimeException.class, () -> attachPqc(pqcApplication()));
            when(signatureQueryService.verifyEvidence(7701L)).thenReturn(pqcVerification(evidence, "VALID", "CONSISTENT", dimensions[0], dimensions[1]));
            assertThrows(RuntimeException.class, () -> attachPqc(pqcApplication()));
        }
    }

    @Test void pqcSummaryRejectsUnknownSourceAndCanonicalOrStoredHashMismatch() {
        var evidence = pqcEvidence("PQC_RELEASE", false);
        stubPqc(evidence);
        for (String field : List.of("subjectVersion", "canonicalContentJson", "contentHash", "evidenceHash")) {
            var json = (com.fasterxml.jackson.databind.node.ObjectNode) cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                    cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(evidence));
            json.put(field, field.equals("canonicalContentJson") ? "{}" : "foreign");
            when(signatureQueryService.getById(7701L)).thenReturn(cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(json.toString(), ElectronicSignatureEvidenceDTO.class));
            assertThrows(RuntimeException.class, () -> attachPqc(pqcApplication()), field);
        }
        String raw = new String(java.util.Base64.getUrlDecoder().decode(evidence.subjectId()), java.nio.charset.StandardCharsets.UTF_8);
        String subject = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                raw.replace("MES_OPINION_SOURCE_V1:USER", "MES_OPINION_SOURCE_V2:USER").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var json = (com.fasterxml.jackson.databind.node.ObjectNode) cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(evidence));
        json.put("subjectId", subject); json.put("subjectVersion", MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject));
        when(signatureQueryService.getById(7701L)).thenReturn(cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(json.toString(), ElectronicSignatureEvidenceDTO.class));
        assertThrows(RuntimeException.class, () -> attachPqc(pqcApplication()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"RENAMED", "DELETED", "DISABLED", "UNAVAILABLE"})
    void ordinaryV1MissingNameRemainsUnrecordedRegardlessOfCurrentDirectory(String directoryState) {
        var evidence = pqcEvidence("历史意见", true);
        stubPqc(evidence);
        if (directoryState.equals("DELETED")) {
            lenient().doReturn(null).when(adminUserService).getUser(3001L);
        } else if (!directoryState.equals("UNAVAILABLE")) {
            lenient().doReturn(new AdminUserDO().setId(3001L)
                    .setNickname("当前新名").setStatus(directoryState.equals("DISABLED") ? 1 : 0)).when(adminUserService).getUser(3001L);
        }
        var detail = pqcDetail();
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "attachPqcProductionRelease", detail, pqcApplication(), formalPqcPurpose());
        assertEquals("未记录", detail.getPqcProductionRelease().getSignature().getSignerName());
        org.mockito.Mockito.verifyNoInteractions(adminUserService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"RENAMED", "DELETED", "DISABLED", "UNAVAILABLE"})
    void systemUserV1SnapshotKeepsSignedNameRegardlessOfCurrentDirectory(String directoryState) {
        var evidence = withSystemUserSnapshot(pqcEvidence("历史意见", true));
        stubPqc(evidence);
        if (directoryState.equals("DELETED")) lenient().doReturn(null).when(adminUserService).getUser(3001L);
        else if (!directoryState.equals("UNAVAILABLE")) lenient().doReturn(new AdminUserDO().setId(3001L)
                .setNickname("当前新名").setStatus(directoryState.equals("DISABLED") ? 1 : 0)).when(adminUserService).getUser(3001L);
        var detail = pqcDetail();
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "attachPqcProductionRelease", detail, pqcApplication(), formalPqcPurpose());
        assertEquals("签署时正式姓名", detail.getPqcProductionRelease().getSignature().getSignerName());
        org.mockito.Mockito.verifyNoInteractions(adminUserService);
    }

    static ElectronicSignatureEvidenceDTO withSystemUserSnapshot(ElectronicSignatureEvidenceDTO original) {
        var content = (com.fasterxml.jackson.databind.node.ObjectNode) cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(original.canonicalContentJson());
        content.set("signatureIdentity", cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                        "domain", "SYSTEM_USER", "signerId", original.actorId(), "operatorId", 3001L,
                        "tenantId", 1L, "displayName", "签署时正式姓名"))));
        return new ElectronicSignatureEvidenceDTO(original.id(), original.moduleCode(), original.actionCode(), original.subjectType(),
                original.subjectId(), original.subjectVersion(), original.actorId(), original.meaningCode(), original.meaningLabel(),
                original.reason(), original.signedAt(), original.timeEvidenceId(), "SESSION_PLUS_SELECTED_USER_PASSWORD",
                original.contentHash(), original.evidenceHash(), original.algorithm(), original.keyVersion(), original.policyVersion(),
                original.verificationStatus(), original.processInstanceId(), original.taskId(), original.nodeCode(), original.nodeOrder(),
                content.toString(), original.beforeContentJson(), original.afterContentJson(), original.fieldDiffJson(),
                "签署时正式姓名", original.timeZone(), original.businessOccurredAt(), original.evidenceFormatVersion());
    }

    private static Object formalPqcPurpose() {
        try {
            Class<?> type = Class.forName(MesTeamLeaderActiveOrderDetailServiceImpl.class.getName() + "$PqcSignaturePurpose");
            return java.util.Arrays.stream(type.getEnumConstants()).filter(value -> value.toString().equals("FORMAL_CONSUMPTION"))
                    .findFirst().orElseThrow();
        } catch (ClassNotFoundException ex) { throw new AssertionError(ex); }
    }
    private void attachPqc(MesProcessPoolActiveOrderReleaseApplicationDO application) {
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "attachPqcProductionRelease", pqcDetail(), application, formalPqcPurpose());
    }
    private void stubPqc(ElectronicSignatureEvidenceDTO evidence) {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "workTaskMapper", workTaskMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "batchExecutionMapper", batchExecutionMapper);
        when(signatureQueryService.getById(7701L)).thenReturn(evidence);
        lenient().when(signatureQueryService.verifyEvidence(7701L)).thenReturn(pqcVerification(evidence, "VALID", "CONSISTENT", "CONSISTENT", "CONSISTENT"));
        lenient().when(workTaskMapper.selectOne(org.mockito.ArgumentMatchers.any())).thenReturn(pqcTask());
        lenient().when(batchExecutionMapper.selectOne(org.mockito.ArgumentMatchers.any())).thenReturn(pqcBatch());
        lenient().when(adminUserService.getUser(3001L)).thenThrow(new IllegalStateException("当前目录不可用"));
    }
    static MesTeamLeaderActiveOrderDetail pqcDetail() {
        return new MesTeamLeaderActiveOrderDetail().setActiveOrderId(8101L).setWorkOrderId(9001L)
                .setPqcProductionRelease(new MesTeamLeaderActiveOrderDetail.PqcProductionReleaseSummary()
                        .setSignature(new MesTeamLeaderActiveOrderDetail.SignatureDetail().setSignatureId(7701L).setSignerName("PQC组长")));
    }
    static MesProcessPoolActiveOrderReleaseApplicationDO pqcApplication() {
        var application = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(8801L).setActiveOrderId(8101L)
                .setWorkOrderId(9001L).setBatchExecutionId(9901L).setPqcReleaseWorkTaskId(8803L)
                .setPqcDecision("APPROVE").setPqcDecidedBy(3001L).setPqcDecidedAt(LocalDateTime.of(2026, 9, 18, 21, 23))
                .setApplicationStatus("REPORT_UPLOAD_PENDING").setDossierSummaryJson(JSON.toJSONString(java.util.Map.of(
                        "applicationId", 8801L, "pqcReleaseWorkTaskId", 8803L, "batchExecutionId", 9901L,
                        "decidedBy", 3001L, "decision", "APPROVE", "signatureId", 7701L)));
        application.setTenantId(1L);
        return application;
    }
    static cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO pqcTask() {
        return new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO().setId(8803L)
                .setTaskType("PQC_PRODUCTION_RELEASE").setBusinessScopeType("RELEASE_APPLICATION").setBusinessScopeId(8801L)
                .setBatchExecutionId(9901L).setWorkOrderId(9001L).setStatus("DONE").setReason("APPROVE")
                .setCompletedAt(LocalDateTime.of(2026, 9, 18, 21, 23));
    }
    static cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO pqcBatch() {
        return new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO()
                .setId(9901L).setWorkOrderId(9001L).setTenantId(1L);
    }
    static ElectronicSignatureEvidenceDTO pqcEvidence(String opinion, boolean legacy) {
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(9901L, "PQC_RELEASE", null, null,
                null, null, null, null, null, "PQC_RELEASE_APPLICATION", 8801L, "PQC生产放行", "PQC_RELEASE", null, null, null, null);
        if (!legacy) subject = MesBatchRecordSignatureSubjectAdapter.withOpinionSource(subject, opinion);
        String reason = opinion == null ? "PQC_RELEASE" : opinion;
        String version = MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject);
        String content = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(
                new cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand(3001L, "MES", "PQC_RELEASE", "MES_BATCH_RECORD", subject, version, reason)).canonicalContentJson();
        return new ElectronicSignatureEvidenceDTO(7701L, "MES", "PQC_RELEASE", "MES_BATCH_RECORD", subject, version, 3001L,
                "PQC_RELEASE", "PQC生产放行", reason, LocalDateTime.of(2026, 9, 18, 21, 22, 52),
                "SERVER_CLOCK:2026-09-18T21:22:52", "SESSION_PLUS_PASSWORD", "content", "evidence", "SHA-256", "v1", "p1", "VALID",
                null, null, null, null, content, null, null, null, "PQC组长", "Asia/Shanghai", null, "V1");
    }
    static ElectronicSignatureVerificationDTO pqcVerification(ElectronicSignatureEvidenceDTO evidence, String overall, String digest, String time, String audit) {
        return new ElectronicSignatureVerificationDTO(evidence.id(), overall, evidence.contentHash(), evidence.contentHash(),
                evidence.evidenceHash(), evidence.evidenceHash(), evidence.algorithm(), evidence.keyVersion(),
                "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", digest, time, "SERVER_CLOCK", "NOT_BOUND", audit,
                overall.equals("VALID") ? List.of() : List.of("CONSUMER_PORT_FAILURE_FIXTURE"), LocalDateTime.now(), "V1");
    }

    @Test
    void deviationSourcesDoNotMasqueradeAsReviewMaterialFiles() {
        var metadata = JSON.parseObject("{\"sourceDeviationIds\":[3001,3002]}");
        assertNull(org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "reviewMaterialFileIdOf", metadata));
        metadata.put("reviewMaterialsJson", "{\"activeMaterials\":[{\"fileId\":8001}]}");
        Long materialId = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "reviewMaterialFileIdOf", metadata);
        assertEquals(8001L, materialId);
    }

    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper;
    @Mock
    private MesProcessPoolActiveOrderPickListBindingMapper bindingMapper;
    @Mock
    private MesProcessPoolActiveOrderPickListBindingItemMapper bindingItemMapper;

    @Mock
    private ErpKingdeeProductionPickListMapper pickListMapper;
    @Mock
    private ErpKingdeeProductionPickListItemMapper pickListItemMapper;

    @Test
    void completedDetailReadsBatchesFromCompletionSnapshot() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "MAT-A", "物料A", "S1", "INPUT", null,
                        List.of(), null, null, null, List.of(), List.of(), List.of(), null)));
        String seed = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":11,"pickListId":21,"sourceBillNo":"LL-21"},
                                     {"id":12,"pickListId":22,"sourceBillNo":"LL-22"}],
                 "pickListBindingItems":{"11":[{"pickListItemId":31,"materialNumber":"MAT-A","lotNumber":"LOT-A","requestedQuantity":6,"actualQuantity":5,"baseActualQuantity":5}],
                                         "12":[{"pickListItemId":32,"materialNumber":"MAT-A","lotNumber":"LOT-B","requestedQuantity":4,"actualQuantity":4,"baseActualQuantity":4}]}}
                """;
        var backfill = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO.builder()
                .id(71L).activeOrderId(8101L).workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS")
                .sourceSnapshotHash("completion-hash")
                .payloadJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                        "type", "BATCH_RECORD", "status", "SUCCESS", "sourceSnapshotHash", "completion-hash",
                        "formalSourceSnapshot", seed))).build();
        lenient().when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(backfill);

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);
        var material = detail.getProcesses().get(0).getInputMaterials().get(0);
        assertEquals(List.of("LOT-A", "LOT-B"), material.getBatchCodes());
        assertEquals(List.of("LL-21", "LL-22"), material.getSourcePickListNos());
        assertEquals(List.of(21L, 22L), material.getSourcePickListIds());
        assertEquals(List.of(31L, 32L), material.getSourcePickListItemIds());
        assertEquals(new BigDecimal("9"), material.getActualQuantity());
        assertEquals("completion-hash", material.getSourceSnapshotHash());
        assertNull(material.getSourceMatchWarning());
        assertEquals(1, detail.getInputMaterialUsages().size());
        assertEquals(List.of("LOT-A", "LOT-B"),
                detail.getInputMaterialUsages().get(0).getBatchCodes());
    }

    @Test
    void historicalAndCurrentPickDocumentsSumFrozenLinesWithoutMixingBillsOrProcessTotals() {
        var order = MesProcessPoolActiveOrderDO.builder().id(8101L).leaderUserId(3001L)
                .workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build();
        when(activeOrderMapper.selectById(8101L)).thenReturn(order);
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(order);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "中包装", "66", null, null, null, null, null)));
        var inputs = List.of(new MesFrontlineProcessMaterial(3101L, "BOX", "中盒", "S1", "INPUT", null,
                List.of(), null, null, null, List.of(), List.of(), List.of(), null));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(inputs);
        when(processMaterialService.listArchivedFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(inputs);
        String seed = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":11,"pickListId":21,"sourceBillNo":"881SOUT00270476"},
                                     {"id":12,"pickListId":22,"sourceBillNo":"881SOUT00270924"},
                                     {"id":13,"pickListId":23,"sourceBillNo":"881SOUT00270928"}],
                 "pickListBindingItems":{"11":[
                    {"pickListItemId":31,"materialNumber":"SLEEVE","lotNumber":"25357A0","unitName":" 个 ","actualQuantity":13},
                    {"pickListItemId":32,"materialNumber":"SLEEVE","lotNumber":"253570","unitName":"个","actualQuantity":53},
                    {"pickListItemId":33,"materialNumber":"GAUGE","lotNumber":"YJS-SX260109","actualQuantity":10},
                    {"pickListItemId":34,"materialNumber":"GAUGE","lotNumber":"YJS260302","actualQuantity":56}],
                 "12":[{"pickListItemId":35,"materialNumber":"BOX","lotNumber":"XJC260211","actualQuantity":10},
                       {"pickListItemId":36,"materialNumber":"CARTON","lotNumber":"XJC2512198","actualQuantity":2},
                       {"pickListItemId":37,"materialNumber":"CARTON","lotNumber":"XJC260306","actualQuantity":1}],
                 "13":[{"pickListItemId":38,"materialNumber":"BOX","lotNumber":"XJC260324","actualQuantity":4},
                       {"pickListItemId":39,"materialNumber":"TAPE","lotNumber":"LOT","unitName":"米","actualQuantity":0.25},
                       {"pickListItemId":40,"materialNumber":"TAPE","lotNumber":"LOT","actualQuantity":0.25}]}}
                """;
        String payload = JsonUtils.toJsonString(java.util.Map.of("type", "BATCH_RECORD", "status", "SUCCESS",
                "sourceSnapshotHash", "completion-hash", "formalSourceSnapshot", seed));
        var backfill = MesProcessPoolActiveOrderCompletionBackfillDO.builder().id(71L).activeOrderId(8101L)
                .workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS")
                .sourceSnapshotHash("completion-hash").payloadJson(payload).build();
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(backfill);

        for (var detail : List.of(service.getDetail(3001L, 8101L), service.getFormalDetail(8101L),
                service.getArchivedFormalDetail(8101L))) {
            var view = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(detail);
            assertTrue(detail.isCompletionPickSnapshotPresent());
            assertNull(view.getReviewPickTrace());
            var materials = view.getInputMaterialUsages();
            var sleeve = materials.get(0).getSourcePickListDocuments().get(0);
            assertEquals(new BigDecimal("53"), materials.get(0).getActualQuantity()); // 生产用料清单口径不变
            assertEquals(new BigDecimal("66"), sleeve.getActualQuantity());
            assertEquals(List.of(31L, 32L), sleeve.getSourcePickListItemIds());
            assertEquals(List.of("253570", "25357A0"), sleeve.getBatchCodes());
            assertEquals(new BigDecimal("66"), materials.get(1).getSourcePickListDocuments().get(0).getActualQuantity());
            var boxes = materials.get(2).getSourcePickListDocuments();
            assertEquals(2, boxes.size());
            assertEquals("881SOUT00270924", boxes.get(0).getBillNo());
            assertEquals(List.of(35L), boxes.get(0).getSourcePickListItemIds());
            assertEquals(List.of("XJC260211"), boxes.get(0).getBatchCodes());
            assertEquals(BigDecimal.TEN, boxes.get(0).getActualQuantity());
            assertEquals("881SOUT00270928", boxes.get(1).getBillNo());
            assertEquals(List.of(38L), boxes.get(1).getSourcePickListItemIds());
            assertEquals(List.of("XJC260324"), boxes.get(1).getBatchCodes());
            assertEquals(new BigDecimal("4"), boxes.get(1).getActualQuantity());
            assertEquals(new BigDecimal("3"), materials.get(3).getSourcePickListDocuments().get(0).getActualQuantity());
            var tape = materials.get(4).getSourcePickListDocuments().get(0);
            assertEquals(List.of("LOT"), tape.getBatchCodes());
            assertEquals(List.of(39L, 40L), tape.getSourcePickListItemIds());
            assertEquals(new BigDecimal("0.50"), tape.getActualQuantity());
            var process = view.getProcesses().get(0).getInputMaterials().get(0);
            assertEquals(new BigDecimal("14"), process.getActualQuantity());
            assertEquals(boxes, process.getSourcePickListDocuments());
            assertEquals("completion-hash", process.getSourceSnapshotHash());
            assertEquals(payload, backfill.getPayloadJson());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "31,TAPE,米,订单级输入物料来源重复,领料明细 ID 31",
            "31,CARTON,个,订单级输入物料来源重复,LL-21/TAPE 与 LL-21/CARTON",
            "30,CARTON,个,订单级输入物料来源重复,LL-20/BOX 与 LL-21/CARTON",
            "33,TAPE,卷,同单同物料实发计量单位冲突,LL-21/TAPE，米 与 卷"
    })
    void rejectsAmbiguousFrozenIssueBeforeSummingOrProjectingProcesses(long id, String code, String unit,
                                                                     String reason, String context) {
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "包装", "66", null, null, null, null, null)));
        String seed = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":10,"pickListId":20,"sourceBillNo":"LL-20"},
                                     {"id":11,"pickListId":21,"sourceBillNo":"LL-21"}],
                 "pickListBindingItems":{"10":[
                    {"pickListItemId":30,"materialNumber":"BOX","lotNumber":"X","actualQuantity":1}],
                 "11":[{"pickListItemId":31,"materialNumber":"TAPE","lotNumber":"A","unitName":"米","actualQuantity":1},
                       {"pickListItemId":32,"materialNumber":"TAPE","lotNumber":"B","unitName":"  ","actualQuantity":2},
                       {"pickListItemId":%d,"materialNumber":"%s","lotNumber":"C","unitName":"%s","actualQuantity":3}]}}
                """.formatted(id, code, unit);
        String payload = JsonUtils.toJsonString(java.util.Map.of("type", "BATCH_RECORD", "status", "SUCCESS",
                "sourceSnapshotHash", "completion-hash", "formalSourceSnapshot", seed));
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(
                MesProcessPoolActiveOrderCompletionBackfillDO.builder().id(71L).activeOrderId(8101L)
                        .workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS")
                        .sourceSnapshotHash("completion-hash").payloadJson(payload).build());
        var error = assertThrows(ServiceException.class, () -> service.getArchivedFormalDetail(8101L));
        assertTrue(error.getMessage().contains(reason), error.getMessage());
        assertTrue(error.getMessage().contains(context), error.getMessage());
        verify(pickListMapper, never()).selectBatchIds(anyList());
        verify(pickListItemMapper, never()).selectListByPickListIds(anyList());
    }

    @Test
    void completedDetailWarnsOnUnmatchedMaterialAndPreservesActualIssueEvidence() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "A006.011.2003", "物料A", "S1", "INPUT", null,
                        List.of(), null, null, null, List.of(), List.of(), List.of(), null)));
        String seed = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":11,"pickListId":21,"sourceBillNo":"LL-21"},
                                     {"id":12,"pickListId":22,"sourceBillNo":"LL-22"}],
                 "pickListBindingItems":{"11":[{"pickListItemId":31,"materialNumber":"MAT-A","lotNumber":"LOT-A","requestedQuantity":6,"actualQuantity":5,"baseActualQuantity":5}],
                                         "12":[{"pickListItemId":32,"materialNumber":"MAT-A","lotNumber":"LOT-B","requestedQuantity":4,"actualQuantity":4,"baseActualQuantity":4}]}}
                """;
        var backfill = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO.builder()
                .id(71L).activeOrderId(8101L).workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS")
                .sourceSnapshotHash("completion-hash")
                .payloadJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                        "type", "BATCH_RECORD", "status", "SUCCESS", "sourceSnapshotHash", "completion-hash",
                        "formalSourceSnapshot", seed))).build();
        lenient().when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(backfill);

        var activeOrder = activeOrderMapper.selectById(8101L);
        var frozenMaterials = processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L);
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(activeOrder);
        when(processMaterialService.listArchivedFrozenMaterials(8101L, 9201L, 5001L, 6001L))
                .thenReturn(frozenMaterials);
        for (var detail : List.of(service.getDetail(3001L, 8101L), service.getFormalDetail(8101L),
                service.getArchivedFormalDetail(8101L))) {
            var material = detail.getProcesses().get(0).getInputMaterials().get(0);
            assertEquals("A006.011.2003", material.getMaterialCode());
            assertEquals("冻结工艺输入物料 A006.011.2003 未匹配正式领料记录，请核对用料。",
                    material.getSourceMatchWarning());
            assertTrue(material.getBatchCodes().isEmpty());
            assertTrue(material.getSourcePickListIds().isEmpty());
            assertTrue(material.getSourcePickListItemIds().isEmpty());
            assertNull(material.getActualQuantity());
            assertNull(material.getSourceSnapshotHash());
            var actualIssue = detail.getInputMaterialUsages().get(0);
            assertEquals("MAT-A", actualIssue.getMaterialCode());
            assertEquals(List.of("LOT-A", "LOT-B"), actualIssue.getBatchCodes());
            assertEquals(List.of(31L, 32L), actualIssue.getSourcePickListItemIds());
            assertNull(actualIssue.getSourceMatchWarning());
        }

        backfill.setPayloadJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                "type", "BATCH_RECORD", "status", "SUCCESS", "sourceSnapshotHash", "completion-hash",
                "formalSourceSnapshot", seed.replace("\"actualQuantity\":5", "\"actualQuantity\":null"))));
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.getDetail(3001L, 8101L));
        assertTrue(error.getMessage().contains("订单级输入物料来源缺少批号、来源身份或实发数量"));
    }

    @Test
    void completedDetailSeparatesRouteOutputConfigurationFromSameCodeFormalIssues() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5002L, 6002L, "粗洗", "100", null, null, null, null, null),
                row(9102L, 5001L, 6001L, "组装", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "A006.011.2003", "物料A", "S1", "INPUT", null,
                        List.of(), null, null, null, List.of(), List.of(), List.of(), null)));
        String seed = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":11,"pickListId":21,"sourceBillNo":"LL-21"},
                                     {"id":12,"pickListId":22,"sourceBillNo":"LL-22"}],
                 "pickListBindingItems":{"11":[{"pickListItemId":31,"materialNumber":"MAT-A","lotNumber":"LOT-A","requestedQuantity":6,"actualQuantity":5,"baseActualQuantity":5}],
                                         "12":[{"pickListItemId":32,"materialNumber":"MAT-A","lotNumber":"LOT-B","requestedQuantity":4,"actualQuantity":4,"baseActualQuantity":4}]}}
                """;
        var backfill = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO.builder()
                .id(71L).activeOrderId(8101L).workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS")
                .sourceSnapshotHash("completion-hash")
                .payloadJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                        "type", "BATCH_RECORD", "status", "SUCCESS", "sourceSnapshotHash", "completion-hash",
                        "formalSourceSnapshot", seed))).build();
        lenient().when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(backfill);

        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5002L, 6002L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "A006.011.2003", "三通旋塞-Ⅰ", "S1", "OUTPUT", null,
                        List.of(), null, null, null, List.of(), List.of(), List.of(), null)));
        var detail = service.getDetail(3001L, 8101L);
        var material = detail.getProcesses().get(1).getInputMaterials().get(0);
        assertEquals("A006.011.2003", material.getMaterialCode());
        assertEquals(List.of(), material.getSourcePickListIds());
        assertEquals(List.of(), material.getBatchCodes());
        assertNull(material.getActualQuantity());
        assertNull(material.getSourceSnapshotHash());
        assertNull(material.getSourceMatchWarning());
        assertEquals(List.of("粗洗"), material.getRouteOutputProcessNames());
        assertEquals("MAT-A", detail.getInputMaterialUsages().get(0).getMaterialCode());
        assertEquals(List.of("LOT-A", "LOT-B"), detail.getInputMaterialUsages().get(0).getBatchCodes());

        backfill.setPayloadJson(JsonUtils.toJsonString(java.util.Map.of(
                "type", "BATCH_RECORD", "status", "SUCCESS", "sourceSnapshotHash", "completion-hash",
                "formalSourceSnapshot", seed.replace("\"MAT-A\"", "\"A006.011.2003\""))));
        var sameCodeDetail = service.getDetail(3001L, 8101L);
        var sameCodeInput = sameCodeDetail.getProcesses().get(1).getInputMaterials().get(0);
        assertEquals(List.of("粗洗"), sameCodeInput.getRouteOutputProcessNames());
        assertEquals(List.of("LOT-A", "LOT-B"), sameCodeInput.getBatchCodes());
        assertEquals(List.of(31L, 32L), sameCodeInput.getSourcePickListItemIds());
        assertEquals(new BigDecimal("9"), sameCodeInput.getActualQuantity());
        assertNull(sameCodeInput.getSourceMatchWarning());
        var view = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(sameCodeDetail);
        assertEquals(List.of("粗洗"), view.getProcesses().get(1).getInputMaterials().get(0).getRouteOutputProcessNames());
    }

    @Test
    void archivedReleaseDetailAcceptsFrozenRouteOutputAsInputWithoutInventingPickEvidence() {
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5002L, 6002L, "粗洗", "100", null, null, null, null, null),
                row(9102L, 5001L, 6001L, "组装", "100", null, null, null, null, null)));
        when(processMaterialService.listArchivedFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "A006.011.2003", "物料A", "S1", "INPUT", null,
                        List.of(), null, null, null, List.of(), List.of(), List.of(), null)));
        String seed = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":11,"pickListId":21,"sourceBillNo":"LL-21"},
                                     {"id":12,"pickListId":22,"sourceBillNo":"LL-22"}],
                 "pickListBindingItems":{"11":[{"pickListItemId":31,"materialNumber":"MAT-A","lotNumber":"LOT-A","requestedQuantity":6,"actualQuantity":5,"baseActualQuantity":5}],
                                         "12":[{"pickListItemId":32,"materialNumber":"MAT-A","lotNumber":"LOT-B","requestedQuantity":4,"actualQuantity":4,"baseActualQuantity":4}]}}
                """;
        var backfill = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO.builder()
                .id(71L).activeOrderId(8101L).workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS")
                .sourceSnapshotHash("completion-hash")
                .payloadJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                        "type", "BATCH_RECORD", "status", "SUCCESS", "sourceSnapshotHash", "completion-hash",
                        "formalSourceSnapshot", seed))).build();
        lenient().when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(backfill);

        when(processMaterialService.listArchivedFrozenMaterials(8101L, 9201L, 5002L, 6002L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "A006.011.2003", "三通旋塞-Ⅰ", "S1", "OUTPUT", null,
                        List.of(), null, null, null, List.of(), List.of(), List.of(), null)));
        var detail = service.getArchivedFormalDetail(8101L);
        var material = detail.getProcesses().get(1).getInputMaterials().get(0);
        assertEquals("A006.011.2003", material.getMaterialCode());
        assertEquals(List.of(), material.getSourcePickListIds());
        assertEquals(List.of(), material.getBatchCodes());
        assertNull(material.getActualQuantity());
        assertNull(material.getSourceSnapshotHash());
        assertEquals("MAT-A", detail.getInputMaterialUsages().get(0).getMaterialCode());
        assertEquals(List.of("LOT-A", "LOT-B"), detail.getInputMaterialUsages().get(0).getBatchCodes());
    }

    @Test
    void activeDetailDoesNotReadPickListBatchesBeforeCompletionBackfill() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "MAT-A", "物料A", "S1", "INPUT", null,
                        List.of(), null, null, null, List.of(), List.of(), List.of(), null)));
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        lenient().when(bindingMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProcessPoolActiveOrderPickListBindingDO.builder()
                        .id(7001L).activeOrderId(8101L).workOrderId(9001L).pickListId(8001L)
                        .sourceBillNo("REAL-PICK-001").sourceSnapshotHash("binding-hash").build()));
        lenient().when(bindingItemMapper.selectListByBindingId(7001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderPickListBindingItemDO.builder()
                        .id(9101L).bindingId(7001L).pickListItemId(9201L).materialNumber("MAT-A")
                        .lotNumber("LOT-REAL-001").requestedQuantity(new BigDecimal("6"))
                        .actualQuantity(new BigDecimal("5")).baseActualQuantity(new BigDecimal("5")).build()));

        var material = service.getDetail(3001L, 8101L).getProcesses().get(0).getInputMaterials().get(0);

        assertEquals(List.of(), material.getBatchCodes());
        assertEquals(List.of(), material.getSourcePickListNos());
        assertEquals(List.of(), material.getSourcePickListIds());
        assertEquals(List.of(), material.getSourcePickListItemIds());
        assertNull(material.getActualQuantity());
        assertNull(material.getRequestedQuantity());
        assertNull(material.getSourceSnapshotHash());
    }

    @Test
    void activeDetailDoesNotExposeOrderInputMaterialUsagesBeforeCompletionBackfill() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        lenient().when(bindingMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProcessPoolActiveOrderPickListBindingDO.builder()
                        .id(7001L).activeOrderId(8101L).workOrderId(9001L).pickListId(8001L)
                        .sourceBillNo("REAL-PICK-001").sourceSnapshotHash("binding-hash").build()));
        lenient().when(bindingItemMapper.selectListByBindingId(7001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderPickListBindingItemDO.builder()
                        .id(9101L).bindingId(7001L).pickListItemId(9201L).materialNumber("MAT-PML-001")
                        .materialName("用料清单物料").materialSpecification("S1").lotNumber("LOT-LOW")
                        .requestedQuantity(new BigDecimal("6")).actualQuantity(new BigDecimal("5"))
                        .baseActualQuantity(new BigDecimal("5")).build(),
                MesProcessPoolActiveOrderPickListBindingItemDO.builder()
                        .id(9102L).bindingId(7001L).pickListItemId(9202L).materialNumber("MAT-PML-001")
                        .materialName("用料清单物料").materialSpecification("S1").lotNumber("LOT-HIGH")
                        .requestedQuantity(new BigDecimal("8")).actualQuantity(new BigDecimal("7"))
                        .baseActualQuantity(new BigDecimal("7")).build()));

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        assertEquals(0, detail.getProcesses().get(0).getInputMaterials().size());
        assertEquals(false, detail.isCompletionPickSnapshotPresent());
        assertNull(detail.getReviewPickTrace());
        assertEquals(0, detail.getInputMaterialUsages().size());
    }

    @Test
    void formalDetailIncludesPqcReleaseSignatureFromTheSameActiveOrderFact() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(releaseApplicationMapper.selectLatestByActiveOrderId(8101L)).thenReturn(pqcApplication());
        stubPqc(pqcEvidence("历史意见", true));

        MesTeamLeaderActiveOrderDetail detail = service.getFormalDetail(8101L);

        assertEquals("已生产放行", detail.getPqcProductionRelease().getStatusLabel());
        assertEquals(7701L, detail.getPqcProductionRelease().getSignature().getSignatureId());
        assertEquals("未记录", detail.getPqcProductionRelease().getSignature().getSignerName());
        org.mockito.Mockito.verifyNoInteractions(adminUserService);
    }

    @Test void readDetailKeepsIncompleteSignatureWhileFormalConsumptionRejectsIt() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(releaseApplicationMapper.selectLatestByActiveOrderId(8101L)).thenReturn(pqcApplication());
        var evidence = withSystemUserSnapshot(pqcEvidence("历史意见", true));
        stubPqc(evidence);
        when(signatureQueryService.verifyEvidence(7701L)).thenReturn(pqcVerification(evidence, "INCOMPLETE", "CONSISTENT", "CONSISTENT", "MISSING"));
        var signature = service.getDetail(3001L, 8101L).getPqcProductionRelease().getSignature();
        assertEquals(7701L, signature.getSignatureId());
        assertEquals("INCOMPLETE", signature.getVerification().verificationStatus());
        assertEquals("UNVERIFIED_SNAPSHOT", signature.getSignerNameStatus());
        assertEquals("签时姓名未核验", signature.getSignerName());
        assertThrows(RuntimeException.class, () -> service.getFormalDetail(8101L));
        org.mockito.Mockito.verifyNoInteractions(adminUserService);
    }

    @Test
    void releaseReadsMappedLotsFromTheArchivedOrderAndReportsTheLineWithoutALot() {
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        var rules = cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements.frozen(
                com.alibaba.fastjson.JSON.parseObject("""
                    {"routeProcessId":21,"inputReplacements":[{"productCode":"P","inputIds":["11"],"materialCode":"B"}]}
                    """));
        var original = new MesFrontlineProcessMaterial(11L, "A", "原物料", "S1",
                MesFrontlineProcessMaterial.ROLE_INPUT, null, List.of(), null, null, null,
                List.of(), List.of(), List.of(), null, null, null, "A", "件", rules);
        when(processMaterialService.listArchivedFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of(original));
        String frozen = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "mappedInputLots":[{"node":21,"input":11,"pickItemIds":[2201,2202]}],
                 "pickListBindings":[{"id":11,"pickListId":2101,"sourceBillNo":"L1"}],
                 "pickListBindingItems":{"11":[
                   {"pickListItemId":2201,"sourceLineKey":"E1","materialNumber":"B","lotNumber":"LOT-01","actualQuantity":6,"unitName":"件"},
                   {"pickListItemId":2202,"sourceLineKey":"E2","materialNumber":"B","actualQuantity":4,"unitName":"件"}]}}
                """;
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(
                MesProcessPoolActiveOrderCompletionBackfillDO.builder().id(71L).activeOrderId(8101L)
                        .workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS").sourceSnapshotHash("hash")
                        .payloadJson(JsonUtils.toJsonString(java.util.Map.of("type", "BATCH_RECORD", "status", "SUCCESS",
                                "sourceSnapshotHash","hash", "formalSourceSnapshot", frozen))).build());
        var detail = service.getArchivedFormalDetail(8101L);
        assertEquals(1, detail.getInputMaterialUsages().size());
        assertEquals("B", detail.getInputMaterialUsages().get(0).getMaterialCode());
        var input = detail.getProcesses().get(0).getInputMaterials().get(0);
        assertEquals("A", input.getMaterialCode());
        assertEquals(List.of("LOT-01"), input.getBatchCodes());
        assertEquals(BigDecimal.TEN, input.getActualQuantity());
        assertEquals(2, input.getReplacements().get(0).picks().size());
        var picks = input.getReplacements().get(0).picks();
        assertEquals("ML.B.B-LOT-01", picks.get(0).mappedLotNumber());
        assertNull(picks.get(1).mappedLotNumber());
        assertEquals("B 领料单缺少批号", input.getSourceMatchWarning());
    }

    @Test
    void aDirectAndAReplacementInputCannotBothClaimTheSamePick() {
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        var rules = cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements.frozen(
                com.alibaba.fastjson.JSON.parseObject("""
                    {"inputReplacements":[{"productCode":"P","inputIds":["11"],"materialCode":"B"}],
                     "ambiguousReplacementCodes":["B"]}
                    """));
        var original = new MesFrontlineProcessMaterial(11L, "A", "原物料", "S1",
                MesFrontlineProcessMaterial.ROLE_INPUT, null, List.of(), null, null, null,
                List.of(), List.of(), List.of(), null, null, null, "A", "件", rules);
        var direct = new MesFrontlineProcessMaterial(12L, "B", "直接领用", "S2",
                MesFrontlineProcessMaterial.ROLE_INPUT, null, List.of(), null, null, null,
                List.of(), List.of(), List.of(), null, null, null, "A", "件");
        when(processMaterialService.listArchivedFrozenMaterials(8101L, 9201L, 5001L, 6001L))
                .thenReturn(List.of(original, direct));
        String frozen = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":11,"pickListId":2101,"sourceBillNo":"L1"}],
                 "pickListBindingItems":{"11":[
                   {"pickListItemId":2201,"sourceLineKey":"E1","materialNumber":"B","lotNumber":"LOT-01","actualQuantity":6,"unitName":"件"}]}}
                """;
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(
                MesProcessPoolActiveOrderCompletionBackfillDO.builder().id(71L).activeOrderId(8101L)
                        .workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS").sourceSnapshotHash("hash")
                        .payloadJson(JsonUtils.toJsonString(java.util.Map.of("type", "BATCH_RECORD", "status", "SUCCESS",
                                "sourceSnapshotHash","hash", "formalSourceSnapshot", frozen))).build());
        var detail = service.getArchivedFormalDetail(8101L);
        assertEquals(List.of("LOT-01"), detail.getInputMaterialUsages().get(0).getBatchCodes());
        var inputs = detail.getProcesses().get(0).getInputMaterials();
        assertEquals(2, inputs.size());
        for (var input : inputs) {
            assertEquals("物料 B 去向待核对", input.getSourceMatchWarning());
            assertTrue(input.getBatchCodes().isEmpty());
            assertTrue(input.getSourcePickListItemIds().isEmpty());
        }
    }

    @Test
    void archivedFormalDetailReadsClosedOrArchivedSourceOrder() {
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listArchivedFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);

        MesTeamLeaderActiveOrderDetail detail = service.getArchivedFormalDetail(8101L);

        assertEquals(8101L, detail.getActiveOrderId());
        assertEquals("881MO090889", detail.getWorkOrderCode());
    }

    private void stubValidQaProcess() {
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(MesQaInspectionRegulationProcessDO.builder()
                .id(5101L).regulationVersionId(5201L).processName("粗洗检验").sort(1).build()));
    }

    @Test
    void qaConcessionIsShownSeparatelyWithoutChangingTheOriginalPqcReview() {
        stubSignatureProjection();
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        var submitted = signaturePqcTask(4101L, 8869L);
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(submitted));
        stubValidQaProcess();
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(8869L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO().setEventId(8869L).setSubmitterName("首检员")));
        when(concessionProgressResolver.closedDispositionsByTaskId(any(), any()))
                .thenReturn(java.util.Map.of(4101L, "concession_release"));

        var projection = service.getArchivedFormalDetail(8101L).getPqcSubmissions().get(0);
        assertTrue(projection.getQaConcessionClosed());
        assertEquals("concession_release", projection.getQaClosedDisposition());
        assertEquals("SUBMITTED", projection.getTaskStatus());
        assertEquals(List.of("PENDING"), projection.getReviewStatuses());
        assertTrue(projection.getReviewerSignatures().isEmpty());
    }

    @Test
    void archivedDetailUsesCommonPackagingOrderWithoutReassigningSourceEvents() {
        stubSignatureProjection();
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        var large = signaturePqcTask(4101L, 8869L).setQaProcessId(5102L).setRegulationVersionId(5202L);
        var small = signaturePqcTask(4102L, 8872L).setQaProcessId(5103L).setRegulationVersionId(5203L);
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(large, small));
        var original = MesQaInspectionRegulationProcessDO.builder().id(5103L)
                .regulationVersionId(5203L).processName("美联初包装过程检验规程").sort(1).build();
        when(qaProcessMapper.selectBatchIds(List.of(5102L, 5103L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder().id(5102L)
                        .regulationVersionId(5202L).processName("大中包装过程检验规程").sort(1).build(), original));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(8869L, 8872L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO().setEventId(8869L).setSubmitterName("中大包装检验员"),
                new MesTeamLeaderActiveOrderEventPartyReadDO().setEventId(8872L).setSubmitterName("小包装检验员")));

        var rows = service.getArchivedFormalDetail(8101L).getPqcSubmissions();
        assertEquals(2, rows.size());
        assertEquals("小包装", rows.get(0).getQaProcessName());
        assertEquals(1, rows.get(0).getQaProcessSort());
        assertEquals(5103L, rows.get(0).getQaProcessId());
        assertEquals(List.of(8872L), rows.get(0).getSubmittedEventIds());
        assertEquals("中大包装", rows.get(1).getQaProcessName());
        assertEquals(2, rows.get(1).getQaProcessSort());
        assertEquals(List.of(8869L), rows.get(1).getSubmittedEventIds());
        assertEquals("美联初包装过程检验规程", original.getProcessName());
    }

    @Test
    void archivedDetailKeepsConfirmedFirstAndPatrolForTheSameQaItem() {
        stubSignatureProjection();
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        var first = signaturePqcTask(4101L, 8869L).setQaItemCode("APPEARANCE")
                .setInspectionType("FIRST").setInspectionRuleKey("FIRST")
                .setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED);
        var sampling = cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(
                BigDecimal.ONE, "I", new BigDecimal("0.4"));
        var patrol = signaturePqcTask(4102L, 8872L).setQaItemCode("APPEARANCE")
                .setInspectionType("PATROL").setInspectionRuleKey("PATROL")
                .setInspectionSamplingPlanJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                        java.util.Map.of("APPEARANCE", sampling)))
                .setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED);
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(first, patrol));
        stubValidQaProcess();
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(8869L, 8872L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO().setEventId(8869L).setSubmitterName("首检员"),
                new MesTeamLeaderActiveOrderEventPartyReadDO().setEventId(8872L).setSubmitterName("巡检员")));

        var submissions = service.getArchivedFormalDetail(8101L).getPqcSubmissions();

        assertEquals(2, submissions.size());
        assertTrue(submissions.stream().allMatch(item -> "APPEARANCE".equals(item.getQaItemCode())));
        assertEquals("FIRST", submissions.get(0).getInspectionType());
        assertEquals(List.of(8869L), submissions.get(0).getSubmittedEventIds());
        assertEquals("PATROL", submissions.get(1).getInspectionType());
        assertEquals(List.of(8872L), submissions.get(1).getSubmittedEventIds());
    }

    @Test
    void archivedDetailReportsInvalidQaSourceInsteadOfMissingProductionTarget() {
        stubSignatureProjection();
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        stubValidQaProcess();
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(signaturePqcTask(4101L, null)
                .setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_PENDING).setInspectionRuleKey(" ")));

        var error = assertThrows(ServiceException.class, () -> service.getArchivedFormalDetail(8101L));
        assertEquals(ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID.getCode(), error.getCode());
    }

    @ParameterizedTest
    @ValueSource(longs = {17001L, 27001L, 37001L})
    void signatureProjectionVerifiesOnlyItsFormalProductionSource(Long signatureId) {
        stubSignatureProjection();
        var first = row(9101L, 5001L, 6001L, "粗洗", "100", 7001L, "10", "员工甲", "组长甲", "2026-08-13T08:10:00")
                .setReviewerSignatureId(27001L);
        var unrelated = row(9101L, 5001L, 6001L, "粗洗", "100", 7002L, "10", "员工乙", "组长甲", "2026-08-13T09:10:00");
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(first, unrelated));
        if (signatureId == 37001L) when(eventRevisionMapper.selectBySignatureId(signatureId)).thenReturn(
                new MesProProcessPoolEventRevisionDO().setEventId(7001L).setRevisionStatus(MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE));
        var detail = service.getArchivedSignatureDetail(8101L, signatureId);
        assertEquals(List.of(7001L), detail.getProcesses().get(0).getSubmissions().stream()
                .map(MesTeamLeaderActiveOrderDetail.SubmissionDetail::getEventId).toList());
        org.mockito.Mockito.verify(submissionSignatureIdentityReader).read(17001L, 7001L, 8101L, "PRODUCTION_SUBMIT");
        org.mockito.Mockito.verify(submissionSignatureIdentityReader, org.mockito.Mockito.never())
                .read(17002L, 7002L, 8101L, "PRODUCTION_SUBMIT");
    }

    @ParameterizedTest
    @ValueSource(longs = {18869L, 28869L, 38869L})
    void signatureProjectionKeepsExactPqcTaskEventAndCorrectionMembership(Long signatureId) {
        stubSignatureProjection();
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                signaturePqcTask(4101L, 8869L), signaturePqcTask(4102L, 8872L),
                signaturePqcTask(4103L, null).setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_PENDING)));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(8869L, 8872L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO().setEventId(8869L).setSubmitterName("PQC甲")
                        .setSubmitterSignatureId(18869L).setReviewerSignatureId(28869L).setReviewerName("PQC组长"),
                new MesTeamLeaderActiveOrderEventPartyReadDO().setEventId(8872L).setSubmitterName("PQC乙")
                        .setSubmitterSignatureId(18872L).setReviewerSignatureId(28872L).setReviewerName("PQC组长")));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(MesQaInspectionRegulationProcessDO.builder()
                .id(5101L).regulationVersionId(5201L).processName("粗洗检验").processCode("QA1").sort(1).build()));
        if (signatureId == 38869L) when(eventRevisionMapper.selectBySignatureId(signatureId)).thenReturn(
                new MesProProcessPoolEventRevisionDO().setEventId(8869L).setRevisionStatus(MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE));
        var detail = service.getArchivedSignatureDetail(8101L, signatureId);
        var submissions = detail.getPqcSubmissions();
        assertEquals(1, submissions.size());
        assertEquals(List.of(4101L), submissions.get(0).getPqcTaskIds());
        assertEquals(List.of(8869L), submissions.get(0).getSubmittedEventIds());
        var review = submissions.get(0).getReviewerSignatures().get(0);
        assertEquals(28869L, review.getSignatureId());
        assertEquals("FORM_REVIEW", review.getRole());
        org.mockito.Mockito.verify(eventMapper).selectBatchIds(List.of(8869L));
        org.mockito.Mockito.verify(eventRevisionMapper).selectList(any(cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX.class));
        org.mockito.Mockito.verify(eventRevisionMapper, org.mockito.Mockito.never()).selectListByEventId(anyLong());
        org.mockito.Mockito.verify(submissionSignatureIdentityReader).read(18869L, 8869L, 8101L, "PQC_SUBMIT");
        org.mockito.Mockito.verify(submissionSignatureIdentityReader, org.mockito.Mockito.never())
                .read(18872L, 8872L, 8101L, "PQC_SUBMIT");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3})
    void ncrSignatureProjectionKeepsCreationFactWithOnlyUnsubmittedPqcTasks(int pendingTaskCount) {
        stubSignatureProjection();
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(
                java.util.stream.IntStream.range(0, pendingTaskCount)
                        .mapToObj(index -> signaturePqcTask(4101L + index, null)
                                .setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                                .setActualInspectionQuantity(null))
                        .toList());
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProEdhrOperationAuditEventDO.builder()
                        .id(8801L).objectType("NONCONFORMANCE_REVIEW").objectId("144")
                        .operationType("NONCONFORMANCE_REVIEW_CREATE").actionName("创建不合格评审")
                        .actorUserId(3001L).actorUsername("发起人").resultStatus("SUCCESS")
                        .afterSummaryHash("ncr-create-fixture-snapshot")
                        .metadataJson("{\"activeOrderId\":8101,\"signatureId\":67256}")
                        .occurredAt(LocalDateTime.of(2026, 11, 29, 12, 44)).build()));

        var detail = service.getArchivedSignatureDetail(8101L, 67256L);

        assertTrue(detail.getPqcSubmissions().isEmpty());
        assertTrue(detail.getProcesses().get(0).getSubmissions().isEmpty());
        assertEquals(1, detail.getOperationFacts().size());
        var fact = detail.getOperationFacts().get(0);
        assertEquals("NONCONFORMANCE_REVIEW_CREATE", fact.getOperationType());
        assertEquals(67256L, fact.getSignatureId());
        assertEquals(3001L, fact.getActorUserId());
        org.mockito.Mockito.verify(detailReadMapper, org.mockito.Mockito.never())
                .selectEventPartiesByEventIds(anyList());
        org.mockito.Mockito.verify(eventMapper, org.mockito.Mockito.never()).selectBatchIds(anyList());
        org.mockito.Mockito.verify(signatureQueryService).getById(67256L);
    }

    @Test
    void foreignCorrectionCannotCreateOrderMembershipAndTargetValidationIsNotSkipped() {
        stubSignatureProjection();
        var row = row(9101L, 5001L, 6001L, "粗洗", "100", 7001L, "10", "员工甲", null, "2026-08-13T08:10:00");
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(row));
        when(eventRevisionMapper.selectBySignatureId(37001L)).thenReturn(new MesProProcessPoolEventRevisionDO()
                .setEventId(99999L).setRevisionStatus(MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE));
        assertEquals(0, service.getArchivedSignatureDetail(8101L, 37001L).getProcesses().get(0).getSubmissions().size());
        org.mockito.Mockito.verifyNoInteractions(submissionSignatureIdentityReader);
        when(submissionSignatureIdentityReader.read(17001L, 7001L, 8101L, "PRODUCTION_SUBMIT"))
                .thenThrow(new IllegalStateException("target signature invalid"));
        assertThrows(IllegalStateException.class, () -> service.getArchivedSignatureDetail(8101L, 17001L));
    }

    private void stubSignatureProjection() {
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).qaRegulationVersionId(5201L).activeStatus("CLOSED").build());
    }

    private static MesPqcInspectionTaskDO signaturePqcTask(Long id, Long eventId) {
        return MesPqcInspectionTaskDO.builder().id(id).activeOrderId(8101L)
                .inspectionType("FINAL").qaItemCode("").inspectionItemPlanJson("{\"APPEARANCE\":1}")
                .plannedInspectionQuantity(1).inspectionRuleKey("FINAL").roundNo(1)
                .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED).actualInspectionQuantity(1)
                .qaProcessId(5101L).regulationVersionId(5201L).submittedEventId(eventId).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"REJECTED", "PENDING", "APPROVED"})
    void productionRejectionTraceSurvivesCorrectionWithoutRestoringAnAllocation(String stage) {
        var order = MesProcessPoolActiveOrderDO.builder().id(8101L).leaderUserId(3001L)
                .workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build();
        order.setTenantId(1L);
        when(activeOrderMapper.selectById(8101L)).thenReturn(order);
        boolean corrected = !"REJECTED".equals(stage);
        boolean approved = "APPROVED".equals(stage);
        var submitted = LocalDateTime.parse("2026-08-13T08:10:00");
        String initial = """
                {"activeOrderId":8101,"activeOrderProcess":{"activeOrderId":8101,"activeOrderProcessSnapshotId":"9101",
                 "routeProcessId":"5001","processId":6001},"outputQuantity":17,"lossQuantity":0}
                """;
        String changed = initial.replace("\"lossQuantity\":0", "\"lossQuantity\":1");
        var event = MesProProcessPoolEventDO.builder().id(7001L).eventType("PRODUCTION_SUBMIT")
                .workOrderId(9001L).routeId(9201L).routeProcessId(5001L).processId(6001L)
                .actualEmployeeId(3001L).signatureId(17001L).serverSubmitTime(submitted)
                .rawPayload(corrected ? changed : initial).build();
        event.setTenantId(1L);
        when(detailReadMapper.selectRejectedProductionTrace(1L, 8101L, 9001L, 9201L)).thenReturn(List.of(event));
        var rejected = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO()
                .setId(7001L).setEventId(7001L).setLeaderType("PRODUCTION").setLeaderUserId(3002L)
                .setReviewSignatureId(26001L).setReviewSignatureUserId(3002L).setReviewStatus("REJECTED").setReviewedAt(submitted.plusMinutes(1))
                .setReviewRemark("补记弹簧损耗");
        rejected.setTenantId(1L);
        when(businessReviewMapper.selectById(7001L)).thenReturn(rejected);
        var rejectedSignature = MesRejectedReviewActorNamesTest.evidence(26001L, 7001L, 3002L, "驳回复核组长", true);
        when(signatureQueryService.getById(26001L)).thenReturn(rejectedSignature);
        when(signatureQueryService.verifyEvidence(26001L)).thenReturn(MesRejectedReviewActorNamesTest.verification(rejectedSignature));
        var accepted = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO()
                .setId(7002L).setEventId(7001L).setLeaderType("PRODUCTION").setLeaderUserId(3003L)
                .setReviewSignatureId(27001L).setReviewStatus("APPROVED").setReviewedAt(submitted.plusMinutes(3));
        accepted.setTenantId(1L);
        when(businessReviewMapper.selectListByEventId(7001L)).thenReturn(approved ? List.of(rejected, accepted) : List.of(rejected));
        if (corrected) {
            var change = MesProProcessPoolEventRevisionDO.builder().id(7001L).eventId(7001L)
                    .workOrderId(9001L).routeId(9201L).routeProcessId(5001L).processId(6001L)
                    .beforePayload(initial).afterPayload(changed).revisionStatus("EFFECTIVE").changeReason("补正损耗")
                    .modifiedByUserId(3004L).revisionSignatureUserId(3004L).serverRevisionTime(submitted.plusMinutes(2)).build();
            change.setTenantId(1L);
            when(eventRevisionMapper.selectListByEventId(7001L)).thenReturn(List.of(change));
            when(correctionSignatureEvidenceReader.read(event, change)).thenReturn(
                    new MesCorrectionSignatureEvidenceReader.Verified(null, null, "原补正操作人", List.of()));
        }
        var process = approved ? row(9101L, 5001L, 6001L, "粗洗", "100", 7001L, "17", "甲", "组长", submitted.toString())
                .setOriginalPayloadJson(changed).setReviewerSignatureId(27001L).setReviewStatus("APPROVED")
                : row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(process));

        var detail = service.getDetail(3001L, 8101L);
        var facts = detail.getOperationFacts();
        assertEquals(approved ? 4 : corrected ? 3 : 2, facts.size());
        assertEquals(approved ? 1 : 0, detail.getProcesses().get(0).getSubmissionCount());
        assertEquals(approved ? new BigDecimal("17") : BigDecimal.ZERO, detail.getProcesses().get(0).getSubmittedQuantity());
        assertTrue(facts.stream().allMatch(f -> f.getSignatureId() == null && f.getSignedAt() == null));
        var original = facts.get(facts.size() - 1);
        assertEquals("提交生产记录：粗洗（产出 17，损耗 0）", original.getOperationName());
        assertEquals(submitted, original.getOccurredAt());
        assertEquals(3001L, original.getActorUserId());
        var rejection = facts.get(facts.size() - 2);
        assertEquals("驳回生产记录：粗洗", rejection.getOperationName());
        assertEquals("REJECTED", rejection.getResultStatus());
        assertEquals("补记弹簧损耗", rejection.getReviewOpinion());
        assertEquals(submitted.plusMinutes(1), rejection.getOccurredAt());
        assertEquals(3002L, rejection.getActorUserId());
        assertEquals("驳回复核组长", rejection.getActorName());
        if (corrected) {
            var correction = facts.get(facts.size() - 3);
            assertEquals("补正生产记录：粗洗（产出 17，损耗 1）", correction.getOperationName());
            assertEquals(3004L, correction.getActorUserId());
            assertEquals("原补正操作人", correction.getActorName());
            assertEquals("补正损耗", correction.getReviewOpinion());
        }
        if (approved) {
            assertEquals("SUCCESS", facts.get(0).getResultStatus());
            assertEquals(3003L, facts.get(0).getActorUserId());
            assertEquals("甲", original.getActorName());
        }
    }

    @Test
    void rejectedProductionTraceIsNotAnArchivedSignatureBinding() {
        stubSignatureProjection();
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        var detail = service.getArchivedSignatureDetail(8101L, 26001L);
        assertTrue(detail.getOperationFacts().isEmpty());
        assertTrue(detail.getProcesses().get(0).getSubmissions().isEmpty());
        org.mockito.Mockito.verify(detailReadMapper, org.mockito.Mockito.never())
                .selectRejectedProductionTrace(any(), any(), any(), any());
    }

    @Test
    void activeOrderOperationsShouldAppearInFormalFactChain() throws Exception {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProEdhrOperationAuditEventDO.builder()
                        .id(8801L)
                        .objectType("ACTIVE_ORDER")
                        .objectId("8101")
                        .operationType("BATCH_REWORK")
                        .actionName("批次返工")
                        .actorUserId(3001L)
                        .actorUsername("生产组长甲")
                        .resultStatus("SUCCESS")
                        .afterSummaryHash("snapshot-1")
                        .metadataJson("{\"activeOrderId\":8101,\"signatureId\":7701}")
                        .occurredAt(LocalDateTime.of(2026, 9, 18, 22, 10))
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getFormalDetail(8101L);
        var getter = MesTeamLeaderActiveOrderDetail.class.getMethod("getOperationFacts");
        List<?> facts = (List<?>) getter.invoke(detail);

        assertEquals(1, facts.size());
        Object fact = facts.get(0);
        assertEquals("BATCH_REWORK", fact.getClass().getMethod("getOperationType").invoke(fact));
        assertEquals("ACTIVE_ORDER", fact.getClass().getMethod("getSourceType").invoke(fact));
        assertEquals("8101", fact.getClass().getMethod("getSourceId").invoke(fact));
        assertEquals(7701L, fact.getClass().getMethod("getSignatureId").invoke(fact));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DOSSIER_ASSIGN", "DOSSIER_REASSIGN", "DOSSIER_COMPLETE"})
    void dossierResponsibilityEventsAppearWithoutInventingStateOrNameSnapshots(String operation) {
        var event = dossierEvent(operation);
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(event));
        List<MesTeamLeaderActiveOrderDetail.OperationFact> facts = org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "resolveOperationFacts", 8101L);
        assertEquals(1, facts.size());
        assertEquals(operation, facts.get(0).getOperationType());
        assertEquals(3001L, facts.get(0).getActorUserId());
        assertEquals("用户ID：3001", facts.get(0).getActorName());
        assertNull(facts.get(0).getSourceSnapshotHash());
        org.mockito.Mockito.verifyNoInteractions(adminUserService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"hash", "task", "order", "category", "attachment", "assignee", "operation"})
    void dossierFactRejectsIncompleteOrConflictingResponsibilityEvidence(String invalid) {
        var event = dossierEvent("DOSSIER_COMPLETE");
        switch (invalid) {
            case "hash" -> event.setAuditHash(null);
            case "task" -> event.setWorkTaskId(null);
            case "order" -> event.setObjectId("8102");
            case "category" -> event.setMetadataJson(event.getMetadataJson().replace("OTHER_FILE", "UNKNOWN"));
            case "attachment" -> event.setMetadataJson(event.getMetadataJson().replace("\"attachmentId\":91", "\"attachmentId\":null"));
            case "assignee" -> event.setActorUserId(3002L);
            case "operation" -> event.setOperationType("BATCH_REWORK");
        }
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(event));
        assertThrows(IllegalStateException.class, () -> org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "resolveOperationFacts", 8101L));
    }

    @Test
    void productionStateFactStillRequiresItsStateSnapshot() {
        var event = dossierEvent("BATCH_REWORK").setObjectType("ACTIVE_ORDER").setActorUsername("生产组长甲");
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(event));
        assertThrows(IllegalStateException.class, () -> org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "resolveOperationFacts", 8101L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DOSSIER_UPLOAD", "DOSSIER_DELETE"})
    void dossierFileFactsUseTheSnapshotForTheRecordedOperation(String operation) {
        var event = dossierEvent(operation).setObjectType("ACTIVE_ORDER_DOSSIER_FILE")
                .setObjectId("91").setActorUsername("资料上传人")
                .setBeforeSummaryHash("DOSSIER_DELETE".equals(operation) ? "b".repeat(64) : null)
                .setAfterSummaryHash("DOSSIER_UPLOAD".equals(operation) ? "a".repeat(64) : null);
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(event));
        List<MesTeamLeaderActiveOrderDetail.OperationFact> facts = org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "resolveOperationFacts", 8101L);
        assertEquals(1, facts.size());
        assertEquals(operation, facts.get(0).getOperationType());
        assertEquals("91", facts.get(0).getSourceId());
        assertEquals("DOSSIER_DELETE".equals(operation) ? "b".repeat(64) : "a".repeat(64),
                facts.get(0).getSourceSnapshotHash());
    }

    @ParameterizedTest
    @ValueSource(strings = {"missingBefore", "wrongOrder", "wrongObject", "uploadWithoutAfter"})
    void dossierDeletionDoesNotBypassSnapshotOrOrderValidation(String invalid) {
        var event = dossierEvent("DOSSIER_DELETE").setObjectType("ACTIVE_ORDER_DOSSIER_FILE")
                .setObjectId("91").setActorUsername("资料上传人").setBeforeSummaryHash("b".repeat(64));
        switch (invalid) {
            case "missingBefore" -> event.setBeforeSummaryHash(null).setAfterSummaryHash("a".repeat(64));
            case "wrongOrder" -> event.setMetadataJson(event.getMetadataJson().replace("8101", "8102"));
            case "wrongObject" -> event.setObjectType("ACTIVE_ORDER");
            case "uploadWithoutAfter" -> event.setOperationType("DOSSIER_UPLOAD");
        }
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(event));
        assertThrows(IllegalStateException.class, () -> org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "resolveOperationFacts", 8101L));
    }

    private MesProEdhrOperationAuditEventDO dossierEvent(String operation) {
        return MesProEdhrOperationAuditEventDO.builder().id(8802L).objectType("ACTIVE_ORDER_DOSSIER")
                .objectId("8101").workTaskId(81L).operationType(operation).actionName("资料责任操作")
                .actorUserId(3001L).resultStatus("SUCCESS").auditHash("a".repeat(64))
                .metadataJson("{\"activeOrderId\":8101,\"categoryKey\":\"OTHER_FILE\",\"assigneeUserId\":3001,\"attachmentId\":91}")
                .occurredAt(LocalDateTime.of(2026, 11, 5, 2, 20)).build();
    }

    @Test
    void marketReleaseOperationFactReadsSignatureIdFromReleaseTransaction() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProEdhrOperationAuditEventDO.builder()
                        .id(8802L).batchExecutionId(9001L)
                        .objectType("PRODUCTION_RELEASE_APPLICATION").objectId("7501")
                        .operationType("BATCH_RECORD_RELEASE_APPROVED").actionName("批记录上市放行")
                        .actorUserId(3001L).actorUsername("生产组长甲").resultStatus("SUCCESS")
                        .afterSummaryHash("snapshot-release")
                        .metadataJson("{\"activeOrderId\":8101,\"releaseTransactionId\":7601,\"signatureId\":1}")
                        .occurredAt(LocalDateTime.of(2026, 9, 18, 22, 30)).build()));
        when(releaseTransactionMapper.selectByBatchExecutionId(9001L)).thenReturn(
                MesProEdhrReleaseTransactionDO.builder().id(7601L)
                        .batchExecutionId(9001L).approvalSignatureId(7702L).build());

        var facts = service.getFormalDetail(8101L).getOperationFacts();

        assertEquals(1, facts.size());
        assertEquals(7702L, facts.get(0).getSignatureId());
    }

    @Test
    void marketReleaseOperationFactResolvesFormalTransactionForLegacyAuditMetadata() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProEdhrOperationAuditEventDO.builder()
                        .id(8803L)
                        .batchExecutionId(9001L)
                        .objectType("PRODUCTION_RELEASE_APPLICATION")
                        .objectId("7501")
                        .operationType("BATCH_RECORD_RELEASE_APPROVED")
                        .actionName("批记录上市放行")
                        .actorUserId(3001L)
                        .actorUsername("生产组长甲")
                        .resultStatus("SUCCESS")
                        .afterSummaryHash("snapshot-release")
                        .metadataJson("{\"activeOrderId\":8101,\"signatureId\":1}")
                        .occurredAt(LocalDateTime.of(2026, 9, 18, 22, 30))
                        .build()));
        when(releaseTransactionMapper.selectByBatchExecutionId(9001L)).thenReturn(
                MesProEdhrReleaseTransactionDO.builder().id(7601L)
                        .batchExecutionId(9001L).approvalSignatureId(7702L).build());

        var facts = service.getFormalDetail(8101L).getOperationFacts();

        assertEquals(1, facts.size());
        assertEquals(7702L, facts.get(0).getSignatureId());
    }

    @Test
    void marketReleaseOperationFactRejectsConflictingMetadataTransactionId() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(operationAuditEventMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProEdhrOperationAuditEventDO.builder()
                        .id(8804L)
                        .batchExecutionId(9001L)
                        .objectType("PRODUCTION_RELEASE_APPLICATION")
                        .objectId("7501")
                        .operationType("BATCH_RECORD_RELEASE_APPROVED")
                        .actionName("批记录上市放行")
                        .actorUserId(3001L)
                        .actorUsername("生产组长甲")
                        .resultStatus("SUCCESS")
                        .afterSummaryHash("snapshot-release")
                        .metadataJson("{\"activeOrderId\":8101,\"releaseTransactionId\":7602}")
                        .occurredAt(LocalDateTime.of(2026, 9, 18, 22, 30))
                        .build()));
        when(releaseTransactionMapper.selectByBatchExecutionId(9001L)).thenReturn(
                MesProEdhrReleaseTransactionDO.builder().id(7601L)
                        .batchExecutionId(9001L).approvalSignatureId(7702L).build());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.getFormalDetail(8101L));

        assertEquals("ACTIVE_ORDER_MARKET_RELEASE_TRANSACTION_ID_MISMATCH", error.getMessage());
    }

    @Test
    void activeOrderMaintenanceOperationsShouldAppearInFormalFactChain() throws Exception {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("CLOSED").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(adminUserService.getUser(3001L)).thenReturn(new AdminUserDO().setId(3001L).setNickname("生产组长甲"));
        when(maintenanceAuditMapper.selectSuccessfulListByActiveOrderId(8101L)).thenReturn(List.of(
                MesProcessPoolTeamMaintenanceAuditDO.builder()
                        .id(9901L)
                        .operatorUserId(3001L)
                        .actionType("APPLY_ACTIVE_ORDER_VERSION_UPGRADE")
                        .targetType("ACTIVE_ORDER")
                        .targetId(8101L)
                        .resultStatus("SUCCESS")
                        .changeSummary("活跃订单版本升级审批通过后重启")
                        .auditTime(LocalDateTime.of(2026, 9, 18, 22, 20))
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getFormalDetail(8101L);
        var getter = MesTeamLeaderActiveOrderDetail.class.getMethod("getOperationFacts");
        List<?> facts = (List<?>) getter.invoke(detail);

        assertEquals(1, facts.size());
        Object fact = facts.get(0);
        assertEquals("APPLY_ACTIVE_ORDER_VERSION_UPGRADE",
                fact.getClass().getMethod("getOperationType").invoke(fact));
        assertEquals("ACTIVE_ORDER", fact.getClass().getMethod("getSourceType").invoke(fact));
        assertEquals("8101", fact.getClass().getMethod("getSourceId").invoke(fact));
        assertEquals(3001L, fact.getClass().getMethod("getActorUserId").invoke(fact));
    }

    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    @Mock
    private MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;
    @Mock
    private MesProEdhrOperationAuditEventMapper operationAuditEventMapper;
    @Mock
    private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Mock
    private MesProcessPoolTeamMaintenanceAuditMapper maintenanceAuditMapper;
    @Mock
    private MesProcessPoolActiveOrderDetailReadMapper detailReadMapper;
    @Mock
    private MesFrontlineProcessMaterialService processMaterialService;
    @Mock
    private MesPqcInspectionTaskMapper pqcTaskMapper;
    @Mock private cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver concessionProgressResolver;
    @Mock
    private MesPqcProcessInspectionAggregateDetailMapper pqcAggregateDetailMapper;
    @Mock
    private MesQaInspectionRegulationProcessMapper qaProcessMapper;
    @Mock
    private ErpKingdeeProductionReplenishmentListItemMapper replenishmentListItemMapper;
    @Mock
    private ErpKingdeeProductionReplenishmentListMapper replenishmentListMapper;
    @Mock
    private MesMdItemMapper itemMapper;
    @Mock
    private MesProProcessPoolEventMapper eventMapper;
    @Mock
    private MesProProcessPoolEventRevisionMapper eventRevisionMapper;
    @Mock
    private MesCorrectionSignatureEvidenceReader correctionSignatureEvidenceReader;
    @Mock
    private ElectronicSignatureQueryService signatureQueryService;
    @Mock
    private AdminUserService adminUserService;
    @Mock private MesActiveOrderReplenishmentBindingService replenishmentBindings;
    @Mock private MesLocalTestRunSourceGuard localSources;
    @Mock private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesMarketReleaseAccess marketReleaseAccess;

    @InjectMocks
    private MesTeamLeaderActiveOrderDetailServiceImpl service;

    @Test
    void supplementMasterDataUsesOneBatchReadForDistinctCodes() {
        var first = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO.builder()
                .materialNumber("A").build();
        var second = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO.builder()
                .materialNumber("B").build();
        when(itemMapper.selectListByCodes(any())).thenReturn(List.of(
                MesMdItemDO.builder().id(1L).code("A").build(),
                MesMdItemDO.builder().id(2L).code("B").build()));
        java.util.Map<String, MesMdItemDO> result = org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "loadMaterialByCode", 8101L, List.of(first, second, first));
        assertEquals(2, result.size());
        verify(itemMapper).selectListByCodes(java.util.Set.of("A", "B"));
        verify(itemMapper, never()).selectByCode(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MISSING", "NO_ID", "NO_CODE", "VALID"})
    void supplementDisplayKeepsSourceFactsWhenMasterDataIsMissingOrIncomplete(String state) {
        String code = "A002.09.001.113017";
        var supplement = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO.builder()
                .id(1L).productionReplenishmentListId(11L).materialNumber(code).materialName("补料名称")
                .materialSpecification("补料规格").lotNumber("LOT-A")
                .requestedQuantity(new BigDecimal("12")).actualQuantity(new BigDecimal("10"))
                .baseActualQuantity(new BigDecimal("20")).build();
        if (!"MISSING".equals(state)) {
            when(itemMapper.selectListByCodes(any())).thenReturn(List.of(MesMdItemDO.builder()
                    .id("NO_ID".equals(state) ? null : 101L)
                    .code("NO_CODE".equals(state) ? " " : code).build()));
        }
        java.util.Map<String, MesMdItemDO> materials = org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(service, "loadMaterialByCode", 8101L, List.of(supplement));
        var header = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO.builder()
                .id(11L).sourceBillNo("BL-11").build();
        java.util.Map<String, List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail>> grouped =
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "groupSupplementMaterials",
                        8101L, List.of(supplement), java.util.Map.of(11L, header), materials);
        var result = grouped.get(code).get(0);
        assertEquals("VALID".equals(state) ? 101L : null, result.getMaterialId());
        assertEquals(code, result.getMaterialCode());
        assertEquals("补料名称", result.getMaterialName());
        assertEquals("补料规格", result.getMaterialSpecification());
        assertEquals(List.of("LOT-A"), result.getBatchCodes());
        assertEquals(new BigDecimal("12"), result.getRequestedQuantity());
        assertEquals(new BigDecimal("10"), result.getActualQuantity());
        assertEquals(new BigDecimal("20"), result.getBaseActualQuantity());
        assertEquals(List.of(11L), result.getSourceReplenishmentListIds());
        assertEquals(List.of("BL-11"), result.getSourceReplenishmentListNos());
        assertEquals(List.of(1L), result.getSourceReplenishmentListItemIds());
    }

    @Mock private MesSubmissionSignatureIdentityReader submissionSignatureIdentityReader;

    @Test
    void supplementQuantitiesCountEachSourceRowOnceAndKeepBillsSeparate() {
        var first = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO.builder()
                .id(1L).productionReplenishmentListId(11L).materialNumber("LABEL").materialName("小标签")
                .lotNumber("LOT-A").requestedQuantity(new BigDecimal("379"))
                .actualQuantity(new BigDecimal("300")).baseActualQuantity(new BigDecimal("600")).build();
        var second = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO.builder()
                .id(2L).productionReplenishmentListId(11L).materialNumber("LABEL").materialName("小标签")
                .lotNumber("LOT-B").requestedQuantity(new BigDecimal("21"))
                .actualQuantity(new BigDecimal("10")).baseActualQuantity(new BigDecimal("20")).build();
        var otherBill = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO.builder()
                .id(3L).productionReplenishmentListId(12L).materialNumber("LABEL").materialName("小标签")
                .lotNumber("LOT-A").requestedQuantity(new BigDecimal("5"))
                .actualQuantity(new BigDecimal("4")).baseActualQuantity(new BigDecimal("8")).build();
        var firstHeader = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO.builder()
                .id(11L).sourceBillNo("BL-11").build();
        var secondHeader = cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO.builder()
                .id(12L).sourceBillNo("BL-12").build();
        java.util.Map<String, List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail>> grouped =
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "groupSupplementMaterials", 8101L,
                        List.of(first, second, otherBill), java.util.Map.of(11L, firstHeader, 12L, secondHeader),
                        java.util.Map.of("LABEL", new MesMdItemDO().setId(7L).setCode("LABEL")));
        var details = grouped.get("LABEL");
        assertEquals(2, details.size());
        assertEquals(new BigDecimal("400"), details.get(0).getRequestedQuantity());
        assertEquals(new BigDecimal("310"), details.get(0).getActualQuantity());
        assertEquals(new BigDecimal("620"), details.get(0).getBaseActualQuantity());
        assertEquals(List.of(1L, 2L), details.get(0).getSourceReplenishmentListItemIds());
        assertEquals(List.of("LOT-A", "LOT-B"), details.get(0).getBatchCodes());
        assertEquals(List.of("BL-11"), details.get(0).getSourceReplenishmentListNos());
        assertEquals(new BigDecimal("5"), details.get(1).getRequestedQuantity());
        assertEquals(new BigDecimal("4"), details.get(1).getActualQuantity());
        assertEquals(new BigDecimal("8"), details.get(1).getBaseActualQuantity());
        assertEquals(List.of(3L), details.get(1).getSourceReplenishmentListItemIds());
        assertEquals(List.of("BL-12"), details.get(1).getSourceReplenishmentListNos());
    }
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper businessReviewMapper;

    @BeforeEach void verifiedPortFixture() { cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(service, signatureQueryService, 1L); }
    private final MesInternalProductionReview internalReview = org.mockito.Mockito.mock(MesInternalProductionReview.class);

    @BeforeEach
    void setUp() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "internalReview", internalReview);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "concessionProgressResolver", concessionProgressResolver);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "formalLossSourceReader", formalLossSourceReader);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "formalLossReceiptMapper", formalLossReceiptMapper);
        lenient().when(formalLossSourceReader.readOnly(any())).thenReturn(
                new MesTeamLeaderActiveOrderReleaseLossSourceReadResult().setProcessSources(List.of())
                        .setBlockers(List.of(new MesTeamLeaderActiveOrderReleaseBlocker()
                                .setBlockerType("LOSS_SOURCE_NOT_FORMED").setReason("本测试未形成批准来源"))));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "packagingAccess", packagingAccess);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "marketReleaseAccess", marketReleaseAccess);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "timelineReadMapper", timelineReadMapper);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "businessReviewMapper", businessReviewMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "correctionSignatureEvidenceReader", correctionSignatureEvidenceReader);
        // These detail tests exercise the real business identity projection. Supply
        // its independently read event/review records as well as the existing row DTOs.
        lenient().when(eventMapper.selectById(anyLong())).thenAnswer(invocation -> {
            Long eventId = invocation.getArgument(0);
            var event = defaultPqcEvent(eventId);
            event.setTenantId(1L);
            event.setActualEmployeeId(3001L);
            event.setDeviceAccountId(3001L);
            event.setServerSubmitTime(LocalDateTime.parse("2026-08-13T08:10:00"));
            event.setSignatureId(eventId + 10000L);
            event.setEventIdempotencyKey("fixture-original-" + eventId);
            var original = detailReadMapper.selectByActiveOrderId(8101L).stream()
                    .filter(row -> eventId.equals(row.getEventId())).findFirst();
            if (original.isPresent()) {
                var row = original.get();
                event.setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT);
                event.setRouteProcessId(row.getRouteProcessId());
                event.setProcessId(row.getProcessId());
                event.setRawPayload(row.getOriginalPayloadJson() == null
                        ? "{\"activeOrderId\":8101,\"signatureIdentityDomain\":\"SYSTEM_USER\"}"
                        : row.getOriginalPayloadJson());
            } else {
                event.setFeedbackSourceType("MES_PQC_INSPECTION_TASK");
                event.setFeedbackSourceId(4101L);
            }
            return event;
        });
        lenient().when(businessReviewMapper.selectListByEventId(anyLong())).thenAnswer(invocation -> {
            Long eventId = invocation.getArgument(0);
            var review = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO()
                    .setId(eventId + 30000L).setEventId(eventId).setReviewSignatureId(eventId + 20000L)
                    .setLeaderUserId(3001L).setLeaderType(eventId < 7100L ? "PRODUCTION" : "PQC")
                    .setReviewStatus("APPROVED").setReviewedAt(LocalDateTime.parse("2026-08-13T08:20:00"));
            review.setTenantId(1L);
            return List.of(review);
        });
        lenient().when(submissionSignatureIdentityReader.read(anyLong(), anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.anyString())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            String name = id == 17001L ? "甲" : id == 17002L ? "乙" : "冻结签名者B";
            return new MesTeamLeaderActiveOrderDetail.SignatureDetail().setSignatureId(id)
                    .setSignerName(name).setRole(invocation.getArgument(3))
                    .setSignedAt(id == 17001L ? LocalDateTime.parse("2026-08-13T08:10:00") : LocalDateTime.parse("2026-08-13T15:20:00"));
        });
        lenient().when(pickListMapper.selectBatchIds(anyList())).thenAnswer(invocation ->
                ((List<Long>) invocation.getArgument(0)).stream()
                        .map(id -> cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO.builder()
                                .id(id).sourceBillNo("LL-" + id).documentStatus("已审核").build())
                        .toList());
        lenient().when(pickListItemMapper.selectListByPickListIds(anyList())).thenReturn(List.of());
        lenient().when(replenishmentListItemMapper.selectListByProductionOrderNo("881MO090889"))
                .thenReturn(List.of());
        lenient().when(eventMapper.selectBatchIds(anyList())).thenAnswer(invocation -> {
            List<Long> eventIds = invocation.getArgument(0);
            return eventIds.stream()
                    .map(MesTeamLeaderActiveOrderDetailServiceImplTest::defaultPqcEvent)
                    .toList();
        });
        lenient().when(eventRevisionMapper.selectListByEventId(anyLong())).thenReturn(List.of());
    }

    @Test
    void originalOrderShowsAllInternalSubmissionsWhileFormalQuantitiesOnlyUseActualAllocations() {
        var active = MesProcessPoolActiveOrderDO.builder().id(8101L).leaderUserId(3001L)
                .workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build();
        when(activeOrderMapper.selectById(8101L)).thenReturn(active);
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(active);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L,5001L,6001L,"组装Ⅲ","1000",7003L,"970","李四",null,"2026-08-13T08:10:00"),
                row(9102L,5002L,6001L,"组装Ⅲ","1000",null,null,null,null,null)));
        var events = new java.util.ArrayList<MesProProcessPoolEventDO>();
        var names = List.of("压活塞", "套外套", "目测二代异物", "点胶二代压力泵");
        for (int i = 0; i < names.size(); i++) {
            var event = MesProProcessPoolEventDO.builder().id(7000L + i).routeProcessId(5001L).processId(6001L)
                    .eventType(i == 3 ? "PRODUCTION_SUBMIT" : "INTERNAL_SUBMIT")
                    .feedbackSourceId(900L + i).signatureId(17000L + i).actualEmployeeId(310L + i)
                    .serverSubmitTime(java.time.LocalDateTime.parse("2026-08-13T08:10:00").plusMinutes(i))
                    .rawPayload(com.alibaba.fastjson.JSON.toJSONString(java.util.Map.of(
                            "outputQuantity", 1000 - i * 10, "lossQuantity", i,
                            "inputLosses", i == 0 ? List.of(java.util.Map.of("materialName", "测试件",
                                    "quantity", 2, "unitName", "支")) : List.of(),
                            "inputLossReasons", i == 0 ? List.of(java.util.Map.of("reasonId", -1,
                                    "reasonName", "其他损耗")) : List.of(), "internalProcess",
                            java.util.Map.of("sequence", i + 1, "name", names.get(i), "count", 4)))).build();
            events.add(event);
            when(submissionSignatureIdentityReader.readInternalSource(event, 8101L))
                    .thenReturn(new MesTeamLeaderActiveOrderDetail.SignatureDetail().setSignerName("报工人" + i)
                            .setSignatureId(event.getSignatureId()));
        }
        when(eventMapper.selectInternalSubmissions(8101L, 9001L, 9201L)).thenReturn(events);
        for (var detail : List.of(service.getDetail(3001L,8101L), service.getArchivedFormalDetail(8101L))) {
            var process = detail.getProcesses().get(0);
            assertEquals(0, new BigDecimal("970").compareTo(process.getSubmittedQuantity()));
            assertEquals(1, process.getSubmissionCount());
            var trace = process.getInternalSubmissions();
            assertEquals(names, trace.stream().map(item -> item.name()).toList());
            assertEquals("报工人0", trace.get(0).signerName());
            assertEquals(BigDecimal.ZERO, trace.get(0).lossQuantity());
            assertEquals(BigDecimal.valueOf(2), trace.get(0).inputLosses().get(0).quantity());
            assertEquals("其他损耗", trace.get(0).inputLossReasons().get(0).reasonName());
            assertTrue(trace.get(3).inputLosses().isEmpty());
            assertEquals(17003L, trace.get(3).signatureId());
            assertEquals(BigDecimal.valueOf(3), trace.get(3).lossQuantity());
            assertTrue(detail.getProcesses().get(1).getInternalSubmissions().isEmpty());
        }
        assertTrue(service.getFormalDetail(8101L).getProcesses().get(0).getInternalSubmissions().isEmpty());
        var original = service.getDetail(3001L, 8101L).getProcesses().get(0);
        assertEquals(4, original.getInternalSubmissions().size());
        assertEquals("PENDING", original.getInternalSubmissions().get(0).reviewStatus());
        assertEquals(0, new BigDecimal("970").compareTo(original.getSubmittedQuantity()));
        org.mockito.Mockito.verify(eventMapper, org.mockito.Mockito.times(3)).selectInternalSubmissions(8101L, 9001L, 9201L);
    }

    @Test
    void currentAndArchivedDetailsKeepActualPersonnelSeparateFromFrozenSignerDisplay() {
        var active = MesProcessPoolActiveOrderDO.builder().id(8101L).leaderUserId(3001L)
                .workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build();
        when(activeOrderMapper.selectById(8101L)).thenReturn(active);
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(active);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L,5001L,6001L,"粗洗","100",7003L,"1","名单更新后的B",null,"2026-08-13T08:10:00")));
        for (var detail : List.of(service.getDetail(3001L,8101L), service.getArchivedFormalDetail(8101L))) {
            var submission = detail.getProcesses().get(0).getSubmissions().get(0);
            assertEquals("名单更新后的B",submission.getSubmitterName());
            assertEquals("冻结签名者B",submission.getSubmitterSignature().getSignerName());
        }
        org.mockito.Mockito.verify(submissionSignatureIdentityReader,org.mockito.Mockito.times(2))
                .read(17003L,7003L,8101L,"PRODUCTION_SUBMIT");
    }

    @Test
    void productionFormKeepsEachSignersCompletionSeparateFromSigningAndSubmission() {
        var submitted = LocalDateTime.parse("2026-12-30T17:54:12");
        var productionTime = LocalDateTime.parse("2026-12-29T23:59:00");
        var reviewTime = LocalDateTime.parse("2026-12-30T16:25:00");
        var productionSigned = submitted.minusSeconds(1);
        var reviewSigned = submitted.plusSeconds(31);
        var production = row(9101L, 5001L, 6001L, "硅化", "100", 7001L, "1", "甲", "乙", submitted.toString())
                .setReviewerSignatureId(27001L).setReviewerSignedAt(reviewSigned)
                .setReviewerBusinessOccurredAt(reviewTime);
        var signer = new MesTeamLeaderActiveOrderDetail.SignatureDetail()
                .setSignatureId(17001L).setSignerName("甲").setRole("PRODUCTION_SUBMIT")
                .setBusinessOccurredAt(productionTime).setSignedAt(productionSigned);
        when(submissionSignatureIdentityReader.read(17001L, 7001L, 8101L, "PRODUCTION_SUBMIT")).thenReturn(signer);
        var process = readProductionQuantityFixture(production);
        var detail = new MesTeamLeaderActiveOrderDetail().setProcesses(List.of(process));
        var response = cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team
                .MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(detail).getProcesses().get(0).getSubmissions().get(0);
        assertEquals(productionTime, response.getSubmitterSignature().getCompletedAt());
        assertEquals(reviewTime, response.getReviewerSignature().getCompletedAt());
        assertEquals(productionSigned, response.getSubmitterSignature().getSignedAt());
        assertEquals(reviewSigned, response.getReviewerSignature().getSignedAt());
        assertEquals(submitted, response.getSubmittedAt());
    }

    @Test
    void currentAndArchivedDetailsPreserveExplicitNonFormalSimulationDisplay() {
        var active = MesProcessPoolActiveOrderDO.builder().id(8101L).leaderUserId(3001L)
                .workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build();
        when(activeOrderMapper.selectById(8101L)).thenReturn(active);
        when(activeOrderMapper.selectByIdIgnoreDeleted(8101L)).thenReturn(active);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L,5001L,6001L,"粗洗","100",7003L,"1","模拟组长","模拟复核人","2026-08-13T08:10:00")
                        .setReviewerSignatureId(27003L).setReviewerSimulated(true)
                        .setReviewerSignedAt(LocalDateTime.parse("2026-08-13T08:12:00"))));
        when(submissionSignatureIdentityReader.read(17003L,7003L,8101L,"PRODUCTION_SUBMIT"))
                .thenReturn(new MesTeamLeaderActiveOrderDetail.SignatureDetail().setSignerName("模拟组长（模拟）")
                        .setRole("SIMULATION_SESSION").setSignedAt(LocalDateTime.parse("2026-08-13T08:10:00")));
        for (var detail : List.of(service.getDetail(3001L,8101L),service.getArchivedFormalDetail(8101L))) {
            var signature=detail.getProcesses().get(0).getSubmissions().get(0).getSubmitterSignature();
            assertEquals("模拟组长（模拟）",signature.getSignerName());
            assertEquals("SIMULATION_SESSION",signature.getRole());assertNull(signature.getSignatureId());
            var review = detail.getProcesses().get(0).getSubmissions().get(0).getReviewerSignature();
            assertEquals("模拟复核人（模拟）", review.getSignerName());
            assertEquals("SIMULATION_SESSION", review.getRole());
            assertEquals(LocalDateTime.parse("2026-08-13T08:12:00"), review.getSignedAt());
            assertNull(review.getSignatureId());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"25,1,25", "26,0,22", "26,0,4", "1,1,1"})
    void productionDisplayKeepsOriginalQuantitiesSeparateFromCurrentOrderAllocation(String values) {
        String[] quantities = values.split(",");
        var productionRow = row(9101L, 5001L, 6001L, "粗洗", "100", 7001L,
                quantities[2], "张三", null, "2026-08-13T08:10:00");
        productionRow.setOriginalPayloadJson("{\"outputQuantity\":" + quantities[0]
                + ",\"lossQuantity\":" + quantities[1] + ",\"materialDetails\":[]}");
        var process = readProductionQuantityFixture(productionRow);
        var submission = process.getSubmissions().get(0);
        assertEquals(new BigDecimal(quantities[0]), submission.getOriginalOutputQuantity());
        assertEquals(new BigDecimal(quantities[1]), submission.getOriginalLossQuantity());
        assertEquals(new BigDecimal(quantities[2]), submission.getSubmittedQuantity());
        assertEquals(new BigDecimal(quantities[2]), process.getSubmittedQuantity());
        assertEquals(List.of(), submission.getMaterials());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"APPROVED", "PENDING", "REJECTED"})
    void productionDisplayAndResponseDoNotReplaceOriginalQuantitiesWithMaterialDetails(String reviewStatus) {
        var productionRow = row(9101L, 5001L, 6001L, "粗洗", "100", 7001L,
                "22", "张三", null, "2026-08-13T08:10:00");
        productionRow.setReviewStatus(reviewStatus);
        productionRow.setOriginalPayloadJson("""
                {"outputQuantity":25,"lossQuantity":1,
                 "lossDetails":[{"reasonId":-1,"reasonCode":"SYSTEM_OTHER_LOSS","reasonName":"其他损耗","quantity":1}],
                 "materialDetails":[
                   {"materialId":1,"materialCode":"A","materialName":"物料A","outputQuantity":99,"lossQuantity":9},
                   {"materialId":2,"materialCode":"B","materialName":"物料B","outputQuantity":88,"lossQuantity":8}]}
                """);
        var process = readProductionQuantityFixture(productionRow);
        var submission = process.getSubmissions().get(0);
        cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO.SubmissionDetail response =
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                        cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController.class,
                        "toActiveOrderSubmissionDetailRespVO", submission);
        assertEquals(1, process.getSubmissionCount());
        assertEquals(new BigDecimal("22"), process.getSubmittedQuantity());
        assertEquals(new BigDecimal("25"), response.getOriginalOutputQuantity());
        assertEquals(new BigDecimal("1"), response.getOriginalLossQuantity());
        assertEquals(new BigDecimal("22"), response.getSubmittedQuantity());
        assertEquals(reviewStatus, response.getReviewStatus());
        assertEquals(new BigDecimal("1"), response.getLossDetails().get(0).getQuantity());
        assertEquals(2, response.getMaterials().size());
        assertEquals(new BigDecimal("99"), response.getMaterials().get(0).getOutputQuantity());
        assertEquals(new BigDecimal("9"), response.getMaterials().get(0).getLossQuantity());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "{}", "{\"outputQuantity\":25}", "{\"lossQuantity\":1}",
            "{\"rawPayload\":{\"outputQuantity\":25,\"lossQuantity\":1}}"})
    void productionDisplayRejectsMissingFormalQuantitiesInsteadOfFillingZero(String payload) {
        var productionRow = row(9101L, 5001L, 6001L, "粗洗", "100", 7001L,
                "25", "张三", null, "2026-08-13T08:10:00");
        productionRow.setOriginalPayloadJson(payload);
        assertThrows(ServiceException.class, () -> readProductionQuantityFixture(productionRow));
    }

    private static MesTeamLeaderActiveOrderDetailReadDO signedLossRecord() {
        return row(9101L, 5001L, 6001L, "粗洗", "100", 7001L, "0", "张三", null, "2026-08-13T08:10:00")
                .setAllocationMode("FRONTLINE_LOSS")
                .setOriginalPayloadJson("""
                        {"activeOrderId":8101,"activeOrderProcess":{"activeOrderId":8101,
                         "activeOrderProcessSnapshotId":9101,"routeProcessId":5001,"processId":6001},
                         "outputQuantity":0,"lossQuantity":2,"hasActualLoss":true,"materialDetails":[]}
                        """);
    }

    @Test
    void signedLossOnlyAppearsInLeaderDetailAndPqcContextWithoutIncreasingOutput() {
        var loss = signedLossRecord();
        var process = readProductionQuantityFixture(loss);
        assertEquals(BigDecimal.ZERO, process.getSubmittedQuantity());
        assertEquals(new BigDecimal("2"), process.getSubmissions().get(0).getOriginalLossQuantity());
        var regular = row(9101L, 5001L, 6001L, "粗洗", "100", 7002L, "100", "张三", null, "2026-08-13T09:00:00");
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(loss, regular));
        var inspected = service.getPqcOrderContext(8101L, 9001L).processes().get(0);
        assertEquals(new BigDecimal("100"), inspected.getSubmittedQuantity());
        assertEquals(2, inspected.getSubmissions().size());
        assertEquals(new BigDecimal("2"), inspected.getSubmissions().get(0).getOriginalLossQuantity());
    }

    @ParameterizedTest
    @ValueSource(strings = {"mode", "signature", "snapshot", "quantity", "loss", "output", "owner"})
    void rejectsInvalidLossOnlyDetail(String invalid) {
        var record = signedLossRecord();
        switch (invalid) {
            case "mode" -> record.setAllocationMode("FRONTLINE_SELECTED");
            case "signature" -> record.setSubmitterSignatureId(null);
            case "snapshot" -> record.setSnapshotId(9102L);
            case "quantity" -> record.setSubmittedQuantity(BigDecimal.ONE);
            case "loss" -> record.setOriginalPayloadJson(record.getOriginalPayloadJson().replace("\"lossQuantity\":2", "\"lossQuantity\":0"));
            case "output" -> record.setOriginalPayloadJson(record.getOriginalPayloadJson().replace("\"outputQuantity\":0", "\"outputQuantity\":1"));
            case "owner" -> record.setOriginalPayloadJson(record.getOriginalPayloadJson().replace("8101", "8102"));
        }
        assertThrows(ServiceException.class, () -> readProductionQuantityFixture(record));
    }

    private MesTeamLeaderActiveOrderDetail.ProcessDetail readProductionQuantityFixture(
            MesTeamLeaderActiveOrderDetailReadDO productionRow) {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L)
                .qaRegulationVersionId(5201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(productionRow));
        lenient().when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L))
                .thenReturn(List.of());
        return service.getDetail(3001L, 8101L).getProcesses().get(0);
    }

    @Test
    void shouldGroupMultipleEmployeesAndSubmissionsByFormalProcessSnapshot() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100.000000", 7001L, "30", "张三", "生产组长甲",
                        "2026-08-13T08:10:00"),
                row(9101L, 5001L, 6001L, "粗洗", "100.000000", 7002L, "40", "李四", null,
                        "2026-08-13T09:20:00"),
                row(9102L, 5002L, 6002L, "精洗", "100.000000", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5002L, 6002L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of());
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of());

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        assertEquals(8101L, detail.getActiveOrderId());
        assertEquals("881MO090889", detail.getWorkOrderCode());
        assertEquals("球囊扩张压力泵工艺路线", detail.getRouteName());
        assertEquals(2, detail.getProcesses().size());
        MesTeamLeaderActiveOrderDetail.ProcessDetail roughWash = detail.getProcesses().get(0);
        assertEquals(new BigDecimal("100.000000"), roughWash.getRequiredQuantity());
        assertEquals(Boolean.TRUE, roughWash.getKeyFlag());
        assertEquals(new BigDecimal("70"), roughWash.getSubmittedQuantity());
        assertEquals(2, roughWash.getSubmissionCount());
        assertEquals("张三", roughWash.getSubmissions().get(0).getSubmitterName());
        assertEquals("生产组长甲", roughWash.getSubmissions().get(0).getReviewerName());
        assertEquals("李四", roughWash.getSubmissions().get(1).getSubmitterName());
        assertNull(roughWash.getSubmissions().get(1).getReviewerName());
        assertEquals(0, detail.getProcesses().get(1).getSubmissionCount());
        assertEquals(List.of(), detail.getProcesses().get(1).getSubmissions());
    }

    @Test
    void shouldExposeInputMaterialBatchesAndPqcSubmissionDetailsByProcess() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .routeVersionId(9301L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100.000000", 7001L, "30", "张三", "生产组长甲",
                        "2026-08-13T08:10:00")));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of(
                new MesFrontlineProcessMaterial(3101L, "MAT-A", "物料A", "S1",
                        MesFrontlineProcessMaterial.ROLE_INPUT, null, List.of(), null,
                        null, null, List.of(), List.of(), List.of(), null),
                new MesFrontlineProcessMaterial(3102L, "OUT-A", "产出A", "S2",
                        MesFrontlineProcessMaterial.ROLE_OUTPUT, null, List.of(), null,
                        null, null, List.of(), List.of(), List.of(), null)));
        // ERP 批号和逐单数量来自完工回填，工序配置本身不含领料明细。
        String frozen = """
                {"activeOrderBinding":{"id":8101,"workOrderId":9001},
                 "pickListBindings":[{"id":11,"pickListId":2101,"sourceBillNo":"SIM-SOUT-001"},
                                     {"id":12,"pickListId":2102,"sourceBillNo":"SIM-SOUT-002"}],
                 "pickListBindingItems":{"11":[{"pickListItemId":2201,"materialNumber":"MAT-A","lotNumber":"LOT-01","requestedQuantity":6,"actualQuantity":5,"baseActualQuantity":5}],
                                         "12":[{"pickListItemId":2202,"materialNumber":"MAT-A","lotNumber":"LOT-02","requestedQuantity":4,"actualQuantity":4,"baseActualQuantity":4}]}}
                """;
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(
                MesProcessPoolActiveOrderCompletionBackfillDO.builder().id(71L).activeOrderId(8101L)
                        .workOrderId(9001L).backfillType("BATCH_RECORD").status("SUCCESS").sourceSnapshotHash("hash-pick-list")
                        .payloadJson(JsonUtils.toJsonString(java.util.Map.of("type", "BATCH_RECORD", "status", "SUCCESS",
                                "sourceSnapshotHash", "hash-pick-list", "formalSourceSnapshot", frozen))).build());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder()
                        .id(4101L)
                        .activeOrderId(8101L)
                        .inspectionType("FIRST")
                        .qaItemCode("").inspectionItemPlanJson("{\"WIDTH\":2}").plannedInspectionQuantity(2)
                        .inspectionRuleKey("FIRST")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                        .actualInspectionQuantity(2)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(7101L)
                        .build()));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder()
                        .id(5101L)
                        .regulationVersionId(5201L)
                        .processCode("QA-粗洗")
                        .processName("粗洗检验")
                        .sort(1)
                        .build()));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(7101L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(7101L)
                        .setProductionEventId(7001L)
                        .setSubmitterName("PQC王五")
                        .setReviewerName("PQC主管甲")));
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4201L)
                        .pqcTaskId(4101L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("WIDTH")
                        .itemName("宽度")
                        .measuredValue("12.3")
                        .itemResult("12.3")
                        .judgement("PASS")
                        .selectedEquipmentNumber("EQ-001")
                        .standardText("10-15")
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        MesTeamLeaderActiveOrderDetail.ProcessDetail process = detail.getProcesses().get(0);
        assertEquals(1, process.getInputMaterials().size());
        assertEquals("MAT-A", process.getInputMaterials().get(0).getMaterialCode());
        assertEquals(List.of("LOT-01", "LOT-02"), process.getInputMaterials().get(0).getBatchCodes());
        assertEquals(List.of(2101L, 2102L), process.getInputMaterials().get(0).getSourcePickListIds());
        assertEquals(List.of("SIM-SOUT-001", "SIM-SOUT-002"),
                process.getInputMaterials().get(0).getSourcePickListNos());
        var documents = process.getInputMaterials().get(0).getSourcePickListDocuments();
        assertEquals(List.of("LOT-01"), documents.get(0).getBatchCodes());
        assertEquals(List.of("LOT-02"), documents.get(1).getBatchCodes());
        assertEquals(new BigDecimal("5"), documents.get(0).getActualQuantity());
        assertEquals(new BigDecimal("4"), documents.get(1).getActualQuantity());
        assertEquals(1, detail.getPqcSubmissions().size());
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail pqcSubmission = detail.getPqcSubmissions().get(0);
        assertEquals(4101L, pqcSubmission.getPqcTaskId());
        assertEquals(7101L, pqcSubmission.getSubmittedEventId());
        assertEquals(7001L, pqcSubmission.getProductionEventId());
        assertEquals(List.of(7001L), pqcSubmission.getProductionEventIds());
        assertEquals("PQC王五", pqcSubmission.getSubmitterName());
        assertEquals("PQC主管甲", pqcSubmission.getReviewerName());
        assertEquals(1, pqcSubmission.getProcessInspectionItems().size());
        assertEquals("WIDTH", pqcSubmission.getProcessInspectionItems().get(0).getItemCode());
        assertEquals("EQ-001", pqcSubmission.getProcessInspectionItems().get(0).getSelectedEquipmentNumber());
    }

    @Test
    void shouldSeparateOriginalSubmittedItemsFromCurrentProcessInspectionItems() throws Exception {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .routeVersionId(9301L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100.000000", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder()
                        .id(4101L)
                        .activeOrderId(8101L)
                        .inspectionType("FIRST")
                        .qaItemCode("")
                        .inspectionItemPlanJson("{\"WIDTH\":2}")
                        .plannedInspectionQuantity(2)
                        .inspectionRuleKey("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 13))
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                        .actualInspectionQuantity(2)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(7101L)
                        .build()));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder()
                        .id(5101L)
                        .regulationVersionId(5201L)
                        .processCode("QA-粗洗")
                        .processName("粗洗检验")
                        .sort(1)
                        .build()));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(7101L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(7101L)
                        .setProductionEventId(7001L)
                        .setSubmitterName("PQC王五")
                        .setReviewerName("PQC主管甲")));
        when(eventMapper.selectBatchIds(List.of(7101L))).thenReturn(List.of(
                MesProProcessPoolEventDO.builder()
                        .id(7101L)
                        .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .rawPayload("""
                                {"pqcItemDetails":[{"itemCode":"WIDTH","itemName":"宽度","inspectionMethod":"卡尺","standardText":"10-15","sampleValues":["15.5"],"judgement":"FAIL","selectedEquipmentName":"游标卡尺","selectedEquipmentNumber":"EQ-NEW"}]}
                                """)
                        .build()));
        when(eventRevisionMapper.selectList(any(cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX.class))).thenReturn(List.of(
                MesProProcessPoolEventRevisionDO.builder()
                        .id(9001L)
                        .eventId(7101L)
                        .beforePayload("""
                                {"actualInspectionQuantity":13,"scrapQuantity":1,"pqcItemDetails":[{"itemCode":"WIDTH","itemName":"宽度","inspectionMethod":"卡尺","standardText":"10-15","sampleValues":["12.3"],"judgement":"PASS","selectedEquipmentName":"游标卡尺","selectedEquipmentNumber":"EQ-OLD"}]}
                                """)
                        .afterPayload("""
                                {"pqcItemDetails":[{"itemCode":"WIDTH","itemName":"宽度","inspectionMethod":"卡尺","standardText":"10-15","sampleValues":["15.5"],"judgement":"FAIL","selectedEquipmentName":"游标卡尺","selectedEquipmentNumber":"EQ-NEW"}]}
                                """)
                        .serverRevisionTime(LocalDateTime.parse("2026-08-13T10:00:00"))
                        .revisionStatus(MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE)
                        .build()));
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4201L)
                        .pqcTaskId(4101L)
                        .activeOrderId(8101L)
                        .sampleNo(1)
                        .itemCode("WIDTH")
                        .itemName("宽度")
                        .measuredValue("99.9")
                        .itemResult("99.9")
                        .judgement("FAIL")
                        .selectedEquipmentName("当前设备")
                        .selectedEquipmentNumber("EQ-CURRENT")
                        .standardText("10-15")
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail submission =
                detail.getPqcSubmissions().get(0);
        assertEquals("12.3", submission.getSubmittedItems().get(0).getMeasuredValue());
        assertEquals("EQ-OLD", submission.getSubmittedItems().get(0).getSelectedEquipmentNumber());
        assertEquals("99.9", submission.getProcessInspectionItems().get(0).getMeasuredValue());
        assertEquals("EQ-CURRENT", submission.getProcessInspectionItems().get(0).getSelectedEquipmentNumber());
        assertEquals(13, submission.getClass().getMethod("getSubmittedInspectionQuantity").invoke(submission));
        assertEquals(1, submission.getClass().getMethod("getSubmittedScrapQuantity").invoke(submission));
        assertEquals(2, submission.getActualInspectionQuantity());
    }

    @Test
    void shouldJudgeEachDistinctOriginalNumericSampleUsingSnapshotLimits() {
        var items = parseSubmittedItems("""
                {"itemCode":"WIDTH","resultType":"NUMERIC","standardLowerLimit":10,
                 "standardUpperLimit":15,"standardPrecision":1,"sampleValues":["12.3","15.5","12.3"],
                 "judgement":"SUCCESS"}
                """);
        assertEquals(List.of("SUCCESS", "FAILURE", "SUCCESS"),
                items.stream().map(MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail::getJudgement).toList());
    }

    @Test
    void shouldJudgeEachDistinctOriginalBooleanSample() {
        var items = parseSubmittedItems("""
                {"itemCode":"APPEARANCE","resultType":"BOOLEAN",
                 "sampleValues":["合格","不合格"],"judgement":"SUCCESS"}
                """);
        assertEquals(List.of("SUCCESS", "FAILURE"),
                items.stream().map(MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail::getJudgement).toList());
    }

    @Test
    void shouldPreserveSnapshotJudgementForIdenticalValues() {
        var items = parseSubmittedItems("""
                {"itemCode":"APPEARANCE","sampleValues":["OK","OK"],"judgement":"PASS"}
                """);
        assertEquals(List.of("PASS", "PASS"),
                items.stream().map(MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail::getJudgement).toList());
    }

    @Test
    void shouldRejectDistinctNumericSamplesWithoutSnapshotLimits() {
        assertThrows(ServiceException.class, () -> parseSubmittedItems("""
                {"itemCode":"WIDTH","resultType":"NUMERIC",
                 "sampleValues":["12.3","15.5"],"judgement":"SUCCESS"}
                """));
    }

    @Test
    void shouldSerializePqcBusinessDateAsIsoStringEvenWithTimestampDatesEnabled() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                .enable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        var response = new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo
                .MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionDetail()
                .setBusinessDate(LocalDate.of(2026, 9, 17));
        assertEquals("2026-09-17", mapper.readTree(mapper.writeValueAsString(response))
                .get("businessDate").asText());
    }

    private static List<MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail> parseSubmittedItems(String json) {
        java.util.Map<?, ?> item = cn.iocoder.yudao.framework.common.util.json.JsonUtils
                .parseObject(json, java.util.Map.class);
        return org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                MesTeamLeaderActiveOrderDetailServiceImpl.class, "resolvePqcSubmittedItemDetails", List.of(item), 8101L);
    }

    @Test
    void shouldCollapseStage1PqcSubmissionCopiesAcrossProductionProcesses() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .routeVersionId(9301L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .simulated(Boolean.TRUE)
                .simulationStage("STAGE1")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100.000000", null, null, null, null, null),
                row(9102L, 5002L, 6002L, "精洗", "100.000000", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5002L, 6002L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder()
                        .id(4101L)
                        .activeOrderId(8101L)
                        .inspectionType("FIRST")
                        .qaItemCode("")
                        .inspectionItemPlanJson("{\"WIDTH\":2}")
                        .plannedInspectionQuantity(2)
                        .inspectionRuleKey("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 13))
                        .shiftCode("FIRST")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                        .actualInspectionQuantity(2)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(7101L)
                        .build(),
                MesPqcInspectionTaskDO.builder()
                        .id(4102L)
                        .activeOrderId(8101L)
                        .inspectionType("FIRST")
                        .qaItemCode("")
                        .inspectionItemPlanJson("{\"WIDTH\":2}")
                        .plannedInspectionQuantity(2)
                        .inspectionRuleKey("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 13))
                        .shiftCode("FIRST")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                        .actualInspectionQuantity(2)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(7102L)
                        .build()));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder()
                        .id(5101L)
                        .regulationVersionId(5201L)
                        .processCode("PQC-通用")
                        .processName("过程检验")
                        .sort(1)
                        .build()));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(7101L, 7102L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(7101L)
                        .setProductionEventId(7001L)
                        .setSubmitterName("PQC管理员")
                        .setReviewerName("PQC管理员")
                        .setReviewerSimulated(true).setReviewerSignatureId(27101L)
                        .setReviewerSignedAt(LocalDateTime.parse("2026-08-13T08:14:00")),
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(7102L)
                        .setProductionEventId(7002L)
                        .setSubmitterName("PQC管理员")
                        .setReviewerName("PQC管理员")));
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4201L)
                        .pqcTaskId(4101L)
                        .activeOrderId(8101L)
                        .sampleNo(1)
                        .itemCode("WIDTH")
                        .itemName("宽度")
                        .measuredValue("12.3")
                        .itemResult("12.3")
                        .judgement("PASS")
                        .build(),
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4202L)
                        .pqcTaskId(4102L)
                        .activeOrderId(8101L)
                        .sampleNo(1)
                        .itemCode("WIDTH")
                        .itemName("宽度")
                        .measuredValue("12.3")
                        .itemResult("12.3")
                        .judgement("PASS")
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        int pqcSubmissionCount = detail.getPqcSubmissions().size();
        assertEquals(1, pqcSubmissionCount);
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail submission =
                detail.getPqcSubmissions().get(0);
        assertEquals(4101L, submission.getPqcTaskId());
        assertEquals("FIRST", submission.getInspectionRuleKey());
        assertEquals("", submission.getQaItemCode());
        assertEquals("WIDTH", submission.getProcessInspectionItems().get(0).getItemCode());
        assertEquals(List.of(7101L), submission.getSubmittedEventIds());
        assertEquals(1, submission.getReviewerSignatures().size());
        var review = submission.getReviewerSignatures().get(0);
        assertEquals("PQC管理员（模拟）", review.getSignerName());
        assertEquals("SIMULATION_SESSION", review.getRole());
        assertEquals(LocalDateTime.parse("2026-08-13T08:14:00"), review.getSignedAt());
        assertNull(review.getSignatureId());
        assertEquals(1, submission.getProcessInspectionItems().size());
    }

    @Test
    void shouldExposeMaterialDeviceMeteringValidityFromOriginalPayload() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        MesTeamLeaderActiveOrderDetailReadDO productionRow = row(9101L, 5001L, 6001L, "粗洗",
                "10.000000", 7001L, "10", "张三", "生产组长甲", "2026-08-13T08:10:00");
        productionRow.setOriginalPayloadJson("""
                {
                  "outputQuantity": 10,
                  "lossQuantity": 0,
                  "materialDetails": [
                    {
                      "materialId": 3102,
                      "materialCode": "OUT-A",
                      "materialName": "产出A",
                      "outputQuantity": 10,
                      "lossQuantity": 0,
                      "clearanceConfirmations": [
                        { "key": "workplace", "label": "清场", "confirmed": true },
                        { "key": "material", "label": "物料", "confirmed": true },
                        { "key": "cleaning", "label": "清洁", "confirmed": true }
                      ],
                      "selectedDevices": [
                        {
                          "deviceId": 980009,
                          "deviceCode": "B09393",
                          "deviceName": "超声波清洗机",
                          "inMeteringValidityPeriod": false
                        }
                      ],
                      "deviceParameterReadings": [
                        {
                          "deviceId": 980009,
                          "deviceCode": "B09393",
                          "deviceName": "超声波清洗机",
                          "parameterCode": "TEMP",
                          "parameterName": "清洗温度",
                          "unit": "℃",
                          "value": 45,
                          "textValue": "45",
                          "lowerLimit": 20,
                          "upperLimit": 30,
                          "parameterStatus": "ABOVE_UPPER"
                        }
                      ]
                    }
                  ]
                }
                """);
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(productionRow));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of());
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of());

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail material =
                detail.getProcesses().get(0).getSubmissions().get(0).getMaterials().get(0);
        assertEquals("OUT-A", material.getMaterialCode());
        assertEquals(1, material.getDevices().size());
        assertEquals("B09393", material.getDevices().get(0).getDeviceCode());
        assertEquals(Boolean.FALSE, material.getDevices().get(0).getInMeteringValidityPeriod());
        assertEquals(3, material.getClearanceConfirmations().size());
        assertEquals("workplace", material.getClearanceConfirmations().get(0).getKey());
        assertEquals(Boolean.TRUE, material.getClearanceConfirmations().get(0).getConfirmed());
        assertEquals(1, material.getDeviceParameters().size());
        assertEquals("TEMP", material.getDeviceParameters().get(0).getParameterCode());
        assertEquals(new BigDecimal("20"), material.getDeviceParameters().get(0).getLowerLimit());
        assertEquals(new BigDecimal("30"), material.getDeviceParameters().get(0).getUpperLimit());
        assertEquals("ABOVE_UPPER", material.getDeviceParameters().get(0).getParameterStatus());
    }

    @Test
    void orderDetailRejectsPqcItemOutsideFrozenPlan() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        stubValidQaProcess();
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(signaturePqcTask(4101L, null)
                .setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_PENDING).setQaItemCode("CLEAN")));
        var error = assertThrows(ServiceException.class, () -> service.getDetail(3001L, 8101L));
        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID.getCode(),
                error.getCode());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldKeepFinalInspectionTasksSeparatedByOriginalEventAndFrozenItemPlan(boolean perItem) {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100.000000", 7001L, "100", "张三", "生产组长甲",
                        "2026-08-13T08:10:00")));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder()
                        .id(4101L)
                        .activeOrderId(8101L)
                        .inspectionType("FINAL")
                        .qaItemCode(perItem ? "APPEARANCE" : "").inspectionItemPlanJson("{\"APPEARANCE\":3}").plannedInspectionQuantity(3)
                        .inspectionRuleKey("FINAL")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                        .actualInspectionQuantity(3)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(8869L)
                        .build(),
                MesPqcInspectionTaskDO.builder()
                        .id(4102L)
                        .activeOrderId(8101L)
                        .inspectionType("FINAL")
                        .qaItemCode(perItem ? "CLEAN" : "").inspectionItemPlanJson("{\"CLEAN\":3}").plannedInspectionQuantity(3)
                        .inspectionRuleKey("FINAL")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                        .actualInspectionQuantity(3)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(8872L)
                        .build()));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder()
                        .id(5101L)
                        .regulationVersionId(5201L)
                        .processCode("QA-粗洗")
                        .processName("粗洗检验")
                        .sort(1)
                        .build()));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(8869L, 8872L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(8869L)
                        .setProductionEventId(7001L)
                        .setSubmitterName("PQC王五")
                        .setReviewerName("PQC主管甲"),
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(8872L)
                        .setProductionEventId(7002L)
                        .setSubmitterName("PQC赵六")
                        .setReviewerName("PQC主管甲")));
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4201L)
                        .pqcTaskId(4101L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("APPEARANCE")
                        .itemName("外观")
                        .judgement("PASS")
                        .build(),
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4202L)
                        .pqcTaskId(4102L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("CLEAN")
                        .itemName("清洁度")
                        .judgement("PASS")
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        MesTeamLeaderActiveOrderDetail.ProcessDetail process = detail.getProcesses().get(0);
        assertEquals(2, detail.getPqcSubmissions().size());
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail appearance = detail.getPqcSubmissions().get(0);
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail clean = detail.getPqcSubmissions().get(1);
        assertEquals("FINAL", appearance.getInspectionType());
        assertEquals("FINAL", appearance.getInspectionRuleKey());
        assertEquals(perItem ? "APPEARANCE" : "", appearance.getQaItemCode());
        assertEquals(List.of(8869L), appearance.getSubmittedEventIds());
        assertEquals(List.of(7001L), appearance.getProductionEventIds());
        assertEquals("PQC王五", appearance.getSubmitterName());
        assertEquals(1, appearance.getProcessInspectionItems().size());
        assertEquals("APPEARANCE", appearance.getProcessInspectionItems().get(0).getItemCode());
        assertEquals("FINAL", clean.getInspectionType());
        assertEquals("FINAL", clean.getInspectionRuleKey());
        assertEquals(perItem ? "CLEAN" : "", clean.getQaItemCode());
        assertEquals(List.of(8872L), clean.getSubmittedEventIds());
        assertEquals(List.of(7002L), clean.getProductionEventIds());
        assertEquals("PQC赵六", clean.getSubmitterName());
        assertEquals(1, clean.getProcessInspectionItems().size());
        assertEquals("CLEAN", clean.getProcessInspectionItems().get(0).getItemCode());
    }

    @Test
    void shouldKeepPatrolAmAndPmAsSeparatePqcSubmissionBlocks() {
        String frozenSampling = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(
                "APPEARANCE", cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(BigDecimal.ONE, "I", new BigDecimal("0.4"))));
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "清洗", "1.000000", 7001L, "1", "张三", "生产组长甲",
                        "2026-08-13T08:10:00")));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder()
                        .id(4101L)
                        .activeOrderId(8101L)
                        .inspectionType("PATROL")
                        .qaItemCode("").inspectionItemPlanJson("{\"APPEARANCE\":1}").plannedInspectionQuantity(1)
                        .inspectionSamplingPlanJson(frozenSampling)
                        .inspectionRuleKey("PATROL_AM")
                        .shiftCode("AM")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                        .actualInspectionQuantity(1)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(10287L)
                        .build(),
                MesPqcInspectionTaskDO.builder()
                        .id(4102L)
                        .activeOrderId(8101L)
                        .inspectionType("PATROL")
                        .qaItemCode("").inspectionItemPlanJson("{\"APPEARANCE\":1}").plannedInspectionQuantity(1)
                        .inspectionSamplingPlanJson(frozenSampling)
                        .inspectionRuleKey("PATROL_PM")
                        .shiftCode("PM")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                        .actualInspectionQuantity(1)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(10288L)
                        .build()));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder()
                        .id(5101L)
                        .regulationVersionId(5201L)
                        .processCode("PQC-清洗")
                        .processName("清洗")
                        .sort(1)
                        .build()));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(10287L, 10288L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(10287L)
                        .setProductionEventId(7001L)
                        .setSubmitterName("PQC管理员")
                        .setReviewerName("PQC管理员"),
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(10288L)
                        .setProductionEventId(7002L)
                        .setSubmitterName("PQC管理员")
                        .setReviewerName("PQC管理员")));
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4201L)
                        .pqcTaskId(4101L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("APPEARANCE")
                        .itemName("外观")
                        .judgement("PASS")
                        .build(),
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4202L)
                        .pqcTaskId(4102L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("APPEARANCE")
                        .itemName("外观")
                        .judgement("PASS")
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        MesTeamLeaderActiveOrderDetail.ProcessDetail process = detail.getProcesses().get(0);
        assertEquals(2, detail.getPqcSubmissions().size());
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail am = detail.getPqcSubmissions().get(0);
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail pm = detail.getPqcSubmissions().get(1);
        assertEquals("PATROL_AM", am.getInspectionRuleKey());
        assertEquals(List.of(10287L), am.getSubmittedEventIds());
        assertEquals(List.of(7001L), am.getProductionEventIds());
        assertEquals("PATROL_PM", pm.getInspectionRuleKey());
        assertEquals(List.of(10288L), pm.getSubmittedEventIds());
        assertEquals(List.of(7002L), pm.getProductionEventIds());
    }

    @Test
    void shouldRejectLegacyPatrolTasksWithoutFrozenMatrixEvidence() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "清洗", "100.000000", 7001L, "100", "张三", "生产组长甲",
                        "2026-08-13T08:10:00")));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder()
                        .id(4101L)
                        .activeOrderId(8101L)
                        .inspectionType("PATROL")
                        .qaItemCode("").inspectionItemPlanJson("{\"APPEARANCE\":1}").plannedInspectionQuantity(1)
                        .inspectionRuleKey("PATROL_AM")
                        .shiftCode("AM")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                        .actualInspectionQuantity(1)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(10287L)
                        .build(),
                MesPqcInspectionTaskDO.builder()
                        .id(4102L)
                        .activeOrderId(8101L)
                        .inspectionType("PATROL")
                        .qaItemCode("").inspectionItemPlanJson("{\"APPEARANCE\":1}").plannedInspectionQuantity(1)
                        .inspectionRuleKey("PATROL_PM")
                        .shiftCode("PM")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                        .actualInspectionQuantity(1)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(10288L)
                        .build()));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder()
                        .id(5101L)
                        .regulationVersionId(5201L)
                        .processCode("PQC-清洗")
                        .processName("清洗")
                        .sort(1)
                        .build()));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(10287L, 10288L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(10287L)
                        .setProductionEventId(7001L)
                        .setSubmitterName("PQC管理员")
                        .setReviewerName("PQC管理员"),
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(10288L)
                        .setProductionEventId(7002L)
                        .setSubmitterName("PQC管理员")
                        .setReviewerName("PQC管理员")));
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4201L)
                        .pqcTaskId(4101L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("APPEARANCE")
                        .itemName("外观")
                        .judgement("PASS")
                        .build(),
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4202L)
                        .pqcTaskId(4102L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("APPEARANCE")
                        .itemName("外观")
                        .judgement("PASS")
                        .build()));

        var error = assertThrows(ServiceException.class, () -> service.getDetail(3001L, 8101L));
        assertEquals(ErrorCodeConstants.PRO_PQC_SAMPLING_EVIDENCE_REQUIRED.getCode(), error.getCode());
    }

    @Test
    void shouldKeepSamePqcScrapItemRowsSeparatedBySubmittedAndProductionEvent() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .qaRegulationVersionId(5201L)
                .activeStatus("ACTIVE")
                .build());
        MesTeamLeaderActiveOrderDetailReadDO firstProduction = row(9101L, 5001L, 6001L, "清洗",
                "100.000000", 7001L, "40", "甲", "生产组长甲", "2026-08-13T08:10:00")
                .setSubmitterSignatureId(17001L)
                .setSubmitterSignedAt(LocalDateTime.parse("2026-08-13T08:10:00"));
        MesTeamLeaderActiveOrderDetailReadDO secondProduction = row(9101L, 5001L, 6001L, "清洗",
                "100.000000", 7002L, "60", "乙", "生产组长甲", "2026-08-13T15:20:00")
                .setSubmitterSignatureId(17002L)
                .setSubmitterSignedAt(LocalDateTime.parse("2026-08-13T15:20:00"));
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(firstProduction, secondProduction));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder()
                        .id(4101L)
                        .activeOrderId(8101L)
                        .inspectionType("FINAL")
                        .qaItemCode("").inspectionItemPlanJson("{\"APPEARANCE\":1}").plannedInspectionQuantity(1)
                        .inspectionRuleKey("FINAL")
                        .businessDate(LocalDate.of(2026, 8, 13))
                        .shiftCode("AM")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                        .actualInspectionQuantity(1)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(7101L)
                        .build(),
                MesPqcInspectionTaskDO.builder()
                        .id(4102L)
                        .activeOrderId(8101L)
                        .inspectionType("FINAL")
                        .qaItemCode("").inspectionItemPlanJson("{\"APPEARANCE\":1}").plannedInspectionQuantity(1)
                        .inspectionRuleKey("FINAL")
                        .businessDate(LocalDate.of(2026, 8, 13))
                        .shiftCode("PM")
                        .roundNo(1)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                        .actualInspectionQuantity(1)
                        .qaProcessId(5101L)
                        .regulationVersionId(5201L)
                        .submittedEventId(7102L)
                        .build()));
        when(qaProcessMapper.selectBatchIds(List.of(5101L))).thenReturn(List.of(
                MesQaInspectionRegulationProcessDO.builder()
                        .id(5101L)
                        .regulationVersionId(5201L)
                        .processCode("PQC-清洗")
                        .processName("清洗")
                        .sort(1)
                        .build()));
        when(detailReadMapper.selectEventPartiesByEventIds(List.of(7101L, 7102L))).thenReturn(List.of(
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(7101L)
                        .setProductionEventId(7001L)
                        .setSubmitterName("PQC王五")
                        .setReviewerName("PQC主管甲")
                        .setScrapQuantity(2),
                new MesTeamLeaderActiveOrderEventPartyReadDO()
                        .setEventId(7102L)
                        .setProductionEventId(7002L)
                        .setSubmitterName("PQC赵六")
                        .setReviewerName("PQC主管甲")
                        .setScrapQuantity(3)));
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4201L)
                        .pqcTaskId(4101L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("APPEARANCE")
                        .itemName("外观")
                        .judgement("FAIL")
                        .build(),
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(4202L)
                        .pqcTaskId(4102L)
                        .activeOrderId(8101L)
                        .routeProcessId(5001L)
                        .processId(6001L)
                        .sampleNo(1)
                        .itemCode("APPEARANCE")
                        .itemName("外观")
                        .judgement("FAIL")
                        .build()));

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        MesTeamLeaderActiveOrderDetail.ProcessDetail process = detail.getProcesses().get(0);
        assertEquals(2, detail.getPqcSubmissions().size());
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail firstScrap = detail.getPqcSubmissions().get(0);
        MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail secondScrap = detail.getPqcSubmissions().get(1);
        assertEquals(List.of(7101L), firstScrap.getSubmittedEventIds());
        assertEquals(List.of(7001L), firstScrap.getProductionEventIds());
        assertEquals(List.of(), firstScrap.getProductionSubmitterSignatures());
        var firstProductionSignature = process.getSubmissions().stream()
                .filter(submission -> submission.getEventId().equals(7001L)).findFirst().orElseThrow().getSubmitterSignature();
        assertEquals(17001L, firstProductionSignature.getSignatureId());
        assertEquals("甲", firstProductionSignature.getSignerName());
        assertEquals(LocalDateTime.parse("2026-08-13T08:10:00"),
                firstProductionSignature.getSignedAt());
        assertEquals(2, firstScrap.getScrapQuantity());
        assertEquals("PQC王五", firstScrap.getSubmitterName());
        assertEquals(List.of(7102L), secondScrap.getSubmittedEventIds());
        assertEquals(List.of(7002L), secondScrap.getProductionEventIds());
        assertEquals(List.of(), secondScrap.getProductionSubmitterSignatures());
        var secondProductionSignature = process.getSubmissions().stream()
                .filter(submission -> submission.getEventId().equals(7002L)).findFirst().orElseThrow().getSubmitterSignature();
        assertEquals(17002L, secondProductionSignature.getSignatureId());
        assertEquals("乙", secondProductionSignature.getSignerName());
        assertEquals(LocalDateTime.parse("2026-08-13T15:20:00"),
                secondProductionSignature.getSignedAt());
        assertEquals(3, secondScrap.getScrapQuantity());
        assertEquals("PQC赵六", secondScrap.getSubmitterName());
    }

    @Test
    void shouldMarkAllSubmissionsOfOverrunProcessAsQuantityConflict() throws Exception {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(9201L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "1500.000000", 7001L, "1000", "张三", "生产组长甲",
                        "2026-08-19T16:52:08"),
                row(9101L, 5001L, 6001L, "粗洗", "1500.000000", 7002L, "2000", "李四", "生产组长甲",
                        "2026-08-19T16:53:03")));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(pqcTaskMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of());
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of());

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        MesTeamLeaderActiveOrderDetail.ProcessDetail process = detail.getProcesses().get(0);
        assertEquals(Boolean.TRUE, invokeBoolean(process, "getQuantityConflict"));
        assertEquals(0, new BigDecimal("1500").compareTo(invokeBigDecimal(process, "getOverageQuantity")));
        for (MesTeamLeaderActiveOrderDetail.SubmissionDetail submission : process.getSubmissions()) {
            assertEquals(Boolean.TRUE, invokeBoolean(submission, "getQuantityConflict"));
        }
    }

    @Test
    void shouldRejectActiveOrderOutsideCurrentLeaderOrRemovedOrder() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3002L)
                .activeStatus("ACTIVE")
                .build());

        ServiceException error = assertThrows(ServiceException.class, () -> service.getDetail(3001L, 8101L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS.getCode(), error.getCode());
    }

    @Test
    void activeOrderDetailExposesCurrentStatusForReleaseApplication() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(releaseApplicationMapper.selectLatestByActiveOrderId(8101L)).thenReturn(
                MesProcessPoolActiveOrderReleaseApplicationDO.builder()
                        .id(7101L)
                        .activeOrderId(8101L)
                        .workOrderId(9001L)
                        .applicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING)
                        .build());

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        assertEquals(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, detail.getActiveOrderStatus().getStatus());
        assertEquals("待上市放行", detail.getActiveOrderStatus().getStatusLabel());
    }

    @Test
    void activeOrderDetailShowsVoidedWhenRejectedReleaseReviewClosedAsVoid() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L).leaderUserId(3001L).workOrderId(9001L).routeId(9201L).activeStatus("ACTIVE").build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of(
                row(9101L, 5001L, 6001L, "粗洗", "100", null, null, null, null, null)));
        when(processMaterialService.listFrozenMaterials(8101L, 9201L, 5001L, 6001L)).thenReturn(List.of());
        when(backfillMapper.selectByActiveOrderAndType(8101L, "BATCH_RECORD")).thenReturn(null);
        when(releaseApplicationMapper.selectLatestByActiveOrderId(8101L)).thenReturn(
                MesProcessPoolActiveOrderReleaseApplicationDO.builder()
                        .id(7101L)
                        .activeOrderId(8101L)
                        .workOrderId(9001L)
                        .applicationStatus(MesReleaseFlowStatus.PQC_RELEASE_REJECTED)
                        .build());
        when(nonconformanceReviewMapper.selectLatestBySource("PQC_RELEASE", 7101L)).thenReturn(
                MesProEdhrNonconformanceReviewDO.builder()
                        .id(7201L)
                        .sourceType("PQC_RELEASE")
                        .sourceId(7101L)
                        .activeOrderId(8101L)
                        .reviewStatus("closed")
                        .disposition("void")
                        .build());

        MesTeamLeaderActiveOrderDetail detail = service.getDetail(3001L, 8101L);

        assertEquals("VOIDED", detail.getActiveOrderStatus().getStatus());
        assertEquals("已作废", detail.getActiveOrderStatus().getStatusLabel());
    }

    @Test
    void shouldFailWhenFormalProcessSnapshotsAreMissing() {
        when(activeOrderMapper.selectById(8101L)).thenReturn(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .activeStatus("ACTIVE")
                .build());
        when(detailReadMapper.selectByActiveOrderId(8101L)).thenReturn(List.of());

        ServiceException error = assertThrows(ServiceException.class, () -> service.getDetail(3001L, 8101L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED.getCode(), error.getCode());
    }


    @Test
    void ordinaryOrderDoesNotReadAnyReworkSource() {
        var normal = MesProcessPoolActiveOrderDO.builder().id(420L).build();
        assertNull(org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "resolveReworkSource", normal));
        org.mockito.Mockito.verifyNoInteractions(activeOrderMapper, nonconformanceReviewMapper, signatureQueryService);
    }

    @Test
    void partialReworkReferenceIsAnErrorInsteadOfAnOrdinaryOrder() {
        var current = MesProcessPoolActiveOrderDO.builder().id(420L).reworkSourceActiveOrderId(419L).build();
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "resolveReworkSource", current));
        assertEquals("REWORK_DETAIL_FORMAL_LINK_REQUIRED", error.getMessage());
    }

    @Test
    void exactFormalSourceReviewAndQaEvidenceAreProjectedWithoutWorkOrderLookup() {
        var current = reworkFixture();
        MesTeamLeaderActiveOrderDetail.ReworkSourceDetail source =
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "resolveReworkSource", current);
        assertEquals(420L, source.getCurrentActiveOrderId()); assertEquals(419L, source.getSourceActiveOrderId());
        assertEquals(90L, source.getReviewId()); assertEquals(9908090345L, source.getQaUserId());
        assertEquals(29026L, source.getQaSignature().getSignatureId());
        assertEquals("VALID", source.getQaSignatureVerification().verificationStatus());
        assertNull(source.getQaSignature().getSignerName(), "A verified account signature without a name snapshot must retain its actual absence");
        org.mockito.Mockito.verify(activeOrderMapper).selectByIdIgnoreDeleted(419L);
        org.mockito.Mockito.verify(nonconformanceReviewMapper).selectById(90L);
    }

    @Test
    void sameWorkOrderCannotReplaceTheFormalSourceOrCrossTenantReview() {
        var current = reworkFixture();
        var wrong = MesProEdhrNonconformanceReviewDO.builder().id(90L).activeOrderId(418L).workOrderId(990274L)
                .reviewStatus("closed").disposition("rework").qaUserId(9908090345L).closedAt(LocalDateTime.now()).build();
        wrong.setTenantId(1L); when(nonconformanceReviewMapper.selectById(90L)).thenReturn(wrong);
        assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "resolveReworkSource", current));
        wrong.setActiveOrderId(419L).setTenantId(2L);
        assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "resolveReworkSource", current));
    }

    @Test
    void mutatedQaDecisionContentOrEvidenceHashCannotAppearVerified() {
        var current = reworkFixture();
        var review = nonconformanceReviewMapper.selectById(90L);
        review.setReviewOpinion("被修改的意见");
        IllegalStateException snapshotError = assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "resolveReworkSource", current));
        assertEquals("REWORK_DETAIL_QA_SNAPSHOT_MISMATCH", snapshotError.getMessage());
        review.setReviewOpinion("确认返工");
        when(signatureQueryService.verifyEvidence(29026L)).thenReturn(new ElectronicSignatureVerificationDTO(
                29026L, "VALID", "content", "content", "evidence", "different", "SHA256", "v1",
                "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "MISMATCH", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND", "CONSISTENT",
                List.of("CONSUMER_PORT_EVIDENCE_MISMATCH_FIXTURE"), LocalDateTime.now(), "V1"));
        IllegalStateException hashError = assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "resolveReworkSource", current));
        assertEquals("REWORK_DETAIL_QA_EVIDENCE_MISMATCH", hashError.getMessage());
    }


    @Test
    void softDeletedReworkedSourceUsesTheDedicatedHistoricalMapper() {
        reworkFixture();
        var source = activeOrderMapper.selectByIdIgnoreDeleted(419L);
        source.setRouteId(9201L).setVersion(0); source.setDeleted(true);
        when(detailReadMapper.selectArchivedReworkByActiveOrderId(419L,1L)).thenReturn(List.of(
                row(9101L,5001L,6001L,"清洗","100",null,null,null,null,null)
                        .setActiveOrderId(419L).setWorkOrderId(990274L)));
        when(processMaterialService.listArchivedFrozenMaterials(419L,9201L,5001L,6001L)).thenReturn(List.of());
        var detail = service.getArchivedFormalDetail(419L);
        assertEquals(419L,detail.getActiveOrderId()); assertEquals(1,detail.getProcesses().size());
        org.mockito.Mockito.verify(detailReadMapper).selectArchivedReworkByActiveOrderId(419L,1L);
        org.mockito.Mockito.verify(detailReadMapper,org.mockito.Mockito.never()).selectByActiveOrderId(419L);
        org.mockito.Mockito.verifyNoInteractions(signatureQueryService);
    }

    @Test
    void canonicalReviewAndAggregateCannotBeSubstitutedDespiteSelfConsistentHashes() {
        var current = reworkFixture(); var good = signatureQueryService.getById(29026L);
        for(String field : List.of("reviewSourceId","cellValuesHash")) {
            var wrong = JSON.parseObject(good.canonicalContentJson()); wrong.put(field,"wrong");
            when(signatureQueryService.getById(29026L)).thenReturn(copyReworkSignature(good,good.actorId(),wrong.toJSONString()));
            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
            assertEquals("REWORK_DETAIL_QA_CANONICAL_MISMATCH",error.getMessage());
        }
    }

    @Test
    void verifiedSystemUserIdentityMustBelongToTheFormalQaSignerAndTenant() {
        var current = reworkFixture(); var good = signatureQueryService.getById(29026L);
        var content = JSON.parseObject(good.canonicalContentJson());
        content.put("signatureIdentity",new java.util.LinkedHashMap<>(java.util.Map.of("domain","SYSTEM_USER","tenantId",1L,"signerId",9908090345L,
                "operatorId",9908090345L,"displayName","QA测试人员")));
        when(signatureQueryService.getById(29026L)).thenReturn(copyReworkSignature(good,good.actorId(),content.toJSONString()));
        MesTeamLeaderActiveOrderDetail.ReworkSourceDetail valid =
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current);
        assertEquals(29026L,valid.getQaSignature().getSignatureId());
        content.getJSONObject("signatureIdentity").put("tenantId",2L);
        when(signatureQueryService.getById(29026L)).thenReturn(copyReworkSignature(good,good.actorId(),content.toJSONString()));
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
        assertEquals("REWORK_DETAIL_QA_IDENTITY_MISMATCH",error.getMessage());
    }

    @Test
    void wrongQaActorAndCalculatedContentHashFailBeforeProjection() {
        var current = reworkFixture(); var good = signatureQueryService.getById(29026L);
        when(signatureQueryService.getById(29026L)).thenReturn(copyReworkSignature(good,9908090346L,good.canonicalContentJson()));
        IllegalStateException actorError = assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
        assertEquals("REWORK_DETAIL_QA_SIGNATURE_MISMATCH",actorError.getMessage());
        when(signatureQueryService.getById(29026L)).thenReturn(good);
        when(signatureQueryService.verifyEvidence(29026L)).thenReturn(new ElectronicSignatureVerificationDTO(
                29026L,"VALID","content","different","evidence","evidence","SHA256","v1",
                "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "MISMATCH", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND", "CONSISTENT",
                List.of("CONSUMER_PORT_CONTENT_MISMATCH_FIXTURE"), LocalDateTime.now(), "V1"));
        IllegalStateException hashError = assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
        assertEquals("REWORK_DETAIL_QA_EVIDENCE_MISMATCH",hashError.getMessage());
    }

    @Test
    void pendingVoidAndForeignSourceOrdersAreNeverPresentedAsReworkLineage() {
        var current = reworkFixture(); var review = nonconformanceReviewMapper.selectById(90L);
        review.setReviewStatus("pending_review");
        assertThrows(IllegalStateException.class,() -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
        review.setReviewStatus("closed").setDisposition("void");
        assertThrows(IllegalStateException.class,() -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
        review.setDisposition("rework"); var source = activeOrderMapper.selectByIdIgnoreDeleted(419L);
        source.setWorkOrderId(990275L);
        assertThrows(IllegalStateException.class,() -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
        source.setWorkOrderId(990274L); source.setTenantId(2L);
        assertThrows(IllegalStateException.class,() -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,"resolveReworkSource",current));
    }

    private ElectronicSignatureEvidenceDTO copyReworkSignature(ElectronicSignatureEvidenceDTO s,Long actor,String canonical) {
        return new ElectronicSignatureEvidenceDTO(s.id(),s.moduleCode(),s.actionCode(),s.subjectType(),s.subjectId(),s.subjectVersion(),
                actor,s.meaningCode(),s.meaningLabel(),s.reason(),s.signedAt(),s.timeEvidenceId(),s.authenticationMethod(),
                s.contentHash(),s.evidenceHash(),s.algorithm(),s.keyVersion(),s.policyVersion(),s.verificationStatus(),
                s.processInstanceId(),s.taskId(),s.nodeCode(),s.nodeOrder(),canonical,s.beforeContentJson(),s.afterContentJson(),
                s.fieldDiffJson(),JSON.parseObject(canonical).containsKey("signatureIdentity")
                        ? JSON.parseObject(canonical).getJSONObject("signatureIdentity").getString("displayName") : null,s.timeZone(), s.businessOccurredAt(), s.evidenceFormatVersion());
    }

    private MesProcessPoolActiveOrderDO reworkFixture() {
        var at = LocalDateTime.of(2026, 10, 5, 18, 0);
        var current = MesProcessPoolActiveOrderDO.builder().id(420L).workOrderId(990274L)
                .reworkSourceActiveOrderId(419L).reworkReviewId(90L).build(); current.setTenantId(1L);
        var source = MesProcessPoolActiveOrderDO.builder().id(419L).workOrderId(990274L)
                .activeStatus("REMOVED").businessStatus("REWORKED").build(); source.setTenantId(1L);
        var review = MesProEdhrNonconformanceReviewDO.builder().id(90L).reviewCode("NCR-90")
                .sourceType("ACTIVE_ORDER").sourceId(419L).activeOrderId(419L).workOrderId(990274L)
                .reviewStatus("closed").disposition("rework").qaUserId(9908090345L)
                .closedAt(at).nonconformanceReason("需要返工").reviewOpinion("确认返工").build(); review.setTenantId(1L);
        String aggregate = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrQaDispositionAggregateHash.build(
                review, "rework", null, null, null, review.getReviewOpinion(), review.getQaUserId());
        review.setTraceSnapshotJson("{\"reviewId\":90,\"sourceType\":\"ACTIVE_ORDER\",\"sourceId\":419,"
                + "\"qaUserId\":9908090345,\"disposition\":\"rework\",\"qaSignatureSnapshotJson\":{"
                + "\"reviewId\":90,\"qaUserId\":9908090345,\"signatureId\":29026,"
                + "\"actionType\":\"QA_DISPOSITION\",\"disposition\":\"rework\",\"aggregateHash\":\"" + aggregate + "\"}}");
        String action = MesProBatchRecordExecutionSignatureService.ACTION_QA_DISPOSITION;
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action,
                null, null, null, null, null, null, null, "EDHR_NONCONFORMANCE_REVIEW", 90L,
                "eDHR不合格评审处置", action, null, null, aggregate, null);
        when(activeOrderMapper.selectByIdIgnoreDeleted(419L)).thenReturn(source);
        lenient().when(nonconformanceReviewMapper.selectById(90L)).thenReturn(review);
        String canonical = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(
                new cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand(9908090345L,"MES",action,"MES_BATCH_RECORD",
                        subject,cn.hutool.crypto.digest.DigestUtil.sha256Hex(subject),"确认返工")).canonicalContentJson();
        lenient().when(signatureQueryService.getById(29026L)).thenReturn(new ElectronicSignatureEvidenceDTO(
                29026L, "MES", action, "MES_BATCH_RECORD", subject, cn.hutool.crypto.digest.DigestUtil.sha256Hex(subject),
                9908090345L, action, "QA处置", "确认返工", at, "time", "PASSWORD", "content", "evidence",
                "SHA256", "v1", "v1", "VALID", null, null, null, null, canonical, null, null, null, null));
        lenient().when(signatureQueryService.verifyEvidence(29026L)).thenReturn(new ElectronicSignatureVerificationDTO(
                29026L, "VALID", "content", "content", "evidence", "evidence", "SHA256", "v1",
                "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND", "CONSISTENT",
                List.of(), LocalDateTime.now(), "V1"));
        return current;
    }

    private static MesTeamLeaderActiveOrderDetailReadDO row(Long snapshotId,
                                                              Long routeProcessId,
                                                              Long processId,
                                                             String processName,
                                                             String requiredQuantity,
                                                             Long eventId,
                                                             String submittedQuantity,
                                                             String submitterName,
                                                             String reviewerName,
                                                             String submittedAt) {
        LocalDateTime parsedSubmittedAt = submittedAt == null ? null : LocalDateTime.parse(submittedAt);
        return new MesTeamLeaderActiveOrderDetailReadDO()
                .setSnapshotId(snapshotId)
                .setActiveOrderId(8101L)
                .setWorkOrderId(9001L)
                .setWorkOrderCode("881MO090889")
                .setRouteName("球囊扩张压力泵工艺路线")
                .setRouteProcessId(routeProcessId)
                .setProcessId(processId)
                .setProcessCode("P-" + processId)
                .setProcessName(processName)
                .setKeyFlag(true)
                .setRequiredQuantity(new BigDecimal(requiredQuantity))
                .setEventId(eventId)
                .setSubmittedQuantity(submittedQuantity == null ? null : new BigDecimal(submittedQuantity))
                .setOriginalPayloadJson(eventId == null ? null : "{\"outputQuantity\":" + submittedQuantity + ",\"lossQuantity\":0}")
                .setSubmitterName(submitterName)
                .setReviewerName(reviewerName)
                .setSubmittedAt(parsedSubmittedAt)
                .setSubmitterSignatureId(eventId == null ? null : eventId + 10000)
                .setSubmitterSignedAt(parsedSubmittedAt);
    }

    private static MesProProcessPoolEventDO defaultPqcEvent(Long eventId) {
        return MesProProcessPoolEventDO.builder()
                .id(eventId)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .rawPayload("""
                        {"actualInspectionQuantity":1,"scrapQuantity":0,"pqcItemDetails":[{"itemCode":"AUTO","itemName":"自动项目","sampleValues":["AUTO"],"judgement":"PASS"}]}
                        """)
                .build();
    }

    private static Boolean invokeBoolean(Object target, String methodName) throws Exception {
        Method method = target.getClass().getMethod(methodName);
        return (Boolean) method.invoke(target);
    }

    private static BigDecimal invokeBigDecimal(Object target, String methodName) throws Exception {
        Method method = target.getClass().getMethod(methodName);
        return (BigDecimal) method.invoke(target);
    }
}
