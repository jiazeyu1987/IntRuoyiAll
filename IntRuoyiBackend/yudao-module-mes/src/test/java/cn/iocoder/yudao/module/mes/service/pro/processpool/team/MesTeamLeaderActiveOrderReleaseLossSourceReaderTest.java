package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterialService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderActiveOrderReleaseLossSourceReaderTest {


    private static final Long ACTIVE_ORDER_ID = 8101L;
    private static final Long WORK_ORDER_ID = 9001L;
    private static final Long ROUTE_ID = 7001L;
    private static final Long ROUTE_VERSION_ID = 7002L;
    private static final Long ROUTE_PROCESS_ID = 5001L;
    private static final Long PROCESS_ID = 6001L;

    @Mock
    private MesProProcessPoolEventMapper eventMapper;
    @Mock
    private MesProFeedbackMapper feedbackMapper;
    @Mock
    private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock
    private MesProcessPoolSubmissionReviewMapper reviewMapper;

    private MesTeamLeaderActiveOrderReleaseLossSourceReader reader;

    @Mock private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService signatureEvidenceService;

    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper revisionMapper;

    private static String payload(long owner, String quantity, String details) {
        return "{\"activeOrderId\":" + owner + ",\"activeOrderProcess\":{\"activeOrderProcessSnapshotId\":4101},"
                + "\"lossQuantity\":" + quantity + ",\"lossDetails\":" + details
                + ",\"hasActualLoss\":" + !"0".equals(quantity) + ",\"zeroLossConfirmed\":" + "0".equals(quantity)
                + ",\"lossDecision\":\"" + ("0".equals(quantity) ? "NO_LOSS" : "REQUIRED") + "\"}";
    }

    private static String lossPayload(long owner) {
        return payload(owner, "2.5", "[{\"reasonId\":8301,\"reasonCode\":\"LOSS-001\",\"reasonName\":\"正常损耗\",\"quantity\":2.5}]");
    }

    @BeforeEach
    void setUp() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "reader-unit"),
                MesProcessPoolSubmissionReviewDO.class);
        reader = new MesTeamLeaderActiveOrderReleaseLossSourceReaderImpl(eventMapper, feedbackMapper, allocationMapper, reviewMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(reader, "productionSignatureEvidenceService", signatureEvidenceService);
        org.springframework.test.util.ReflectionTestUtils.setField(reader, "revisionMapper", revisionMapper);
        org.mockito.Mockito.lenient().when(signatureEvidenceService.isValidForEvent(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.lenient().when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(event(lossPayload(ACTIVE_ORDER_ID))));
        org.mockito.Mockito.lenient().when(allocationMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(allocation()));
        org.mockito.Mockito.lenient().when(feedbackMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(feedback()));
        org.mockito.Mockito.lenient().when(reviewMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(review()));
    }

    @Test void onlyVerifiedLegacyStageOneZeroLossMayBeReviewedAtCompletion() {
        var payload = new java.util.LinkedHashMap<String, Object>();
        payload.put("simulated", true);
        payload.put("simulationStage", "STAGE1");
        payload.put("simulationRunId", "run-01");
        payload.put("source", "active-order-simulate-completion");
        payload.put("activeOrderId", ACTIVE_ORDER_ID);
        payload.put("routeProcessId", ROUTE_PROCESS_ID);
        payload.put("processId", PROCESS_ID);
        payload.put("outputQuantity", new BigDecimal("100"));
        payload.put("lossQuantity", BigDecimal.ZERO);
        payload.put("lossDetails", List.of());
        String raw = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(payload);
        var event = event(raw).setSimulated(true).setSimulationStage("STAGE1").setSimulationRunId("run-01")
                .setTemplateType("SIMULATED_PRODUCTION_SUBMIT").setActualEmployeeId(3001L).setSignatureUserId(3001L);
        event.setTenantId(1L);
        var allocation = allocation().setSimulated(true).setSimulationStage("STAGE1").setSimulationRunId("run-01");
        allocation.setTenantId(1L);
        var review = review().setSimulated(true).setSimulationStage("STAGE1").setSimulationRunId("run-01")
                .setReviewSignatureSnapshotJson("""
                        {"simulated":true,"simulationStage":"STAGE1","simulationRunId":"run-01","actorId":3001,
                        "signatureId":1201,"processPoolEventId":1001,"objectId":1001,"actionType":"TEAM_LEADER_REVIEW",
                        "eventType":"PRODUCTION_SUBMIT","leaderType":"PRODUCTION","reviewStatus":"APPROVED"}
                        """);
        review.setTenantId(1L);
        var feedback = feedback(5101L, BigDecimal.ZERO).setChannel("ACTIVE_ORDER_SIMULATION").setFeedbackUserId(3001L)
                .setLaborScrapQuantity(BigDecimal.ZERO).setMaterialScrapQuantity(BigDecimal.ZERO)
                .setStatus(MesProFeedbackStatusEnum.FINISHED.getStatus());
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(event));
        when(allocationMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(allocation));
        when(feedbackMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(feedback));
        when(reviewMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(review));
        assertTrue(reader.readOnly(command()).getProcessSources().isEmpty());
        assertTrue(reader.read(command()).getProcessSources().isEmpty());
        var request = command().setCompletionCheck(true);
        var preview = MesCompletionLossCheck.inspect(reader.readOnly(request), request.getProcessSnapshots());
        assertTrue(preview.blockers().isEmpty(), () -> preview.blockers().toString());
        assertEquals(MesCompletionLossCheck.LEGACY_SIMULATION, preview.warning().code());
        assertTrue(preview.reviewKey().matches("[a-f0-9]{64}"));
        var locked = reader.read(request);
        assertEquals(preview, MesCompletionLossCheck.inspect(locked, request.getProcessSnapshots()));
        assertEquals(false, locked.getProcessSources().get(0).getZeroLossConfirmed());
        assertEquals(raw, event.getRawPayload());
        review.setSimulationRunId("other");
        assertTrue(reader.read(request).getProcessSources().isEmpty());
        review.setSimulationRunId("run-01");
        feedback.setUnqualifiedQuantity(BigDecimal.ONE);
        assertTrue(reader.read(request).getProcessSources().isEmpty());
        feedback.setUnqualifiedQuantity(BigDecimal.ZERO).setOtherScrapQuantity(BigDecimal.ONE);
        assertTrue(reader.read(request).getProcessSources().isEmpty());
        feedback.setOtherScrapQuantity(BigDecimal.ZERO);
        event.setRawPayload(raw.replace("5001", "5002"));
        assertEquals(1, reader.readOnly(request).getBlockers().size());
        event.setRawPayload(raw).setSimulated(false);
        assertTrue(reader.read(request).getProcessSources().isEmpty());
        event.setSimulated(true);
        when(signatureEvidenceService.isValidForEvent(event)).thenReturn(false);
        assertTrue(reader.read(request).getProcessSources().isEmpty());
    }

    @Test void invalidEvidenceIsLocatedInPreviewButDoesNotMaskOtherErrorsOrChangeSubmission() {
        var request = command().setCompletionCheck(true);
        var invalid = cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService.EVIDENCE_INVALID);
        when(signatureEvidenceService.isValidForEvent(org.mockito.ArgumentMatchers.any()))
                .thenThrow(invalid).thenThrow(invalid).thenThrow(new IllegalStateException("query failed"));
        var check = MesCompletionLossCheck.inspect(reader.readOnly(request), request.getProcessSnapshots());
        assertEquals(1, check.blockers().size());
        assertTrue(check.blockers().get(0).message().contains("1001"));
        assertTrue(check.blockers().get(0).message().contains(invalid.getCode().toString()));
        org.junit.jupiter.api.Assertions.assertSame(invalid, org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, () -> reader.read(request)));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> reader.readOnly(request));
    }

    @Test void approvedProductionLossNeedsNoReplenishment() {
        var result = reader.read(command());
        assertTrue(result.getBlockers().isEmpty(), () -> result.getBlockers().toString());
        assertEquals(0, new BigDecimal("2.5").compareTo(result.getProcessSources().get(0).getFormalLossQuantity()));
        assertTrue(result.getProcessSources().get(0).getReplenishmentSources().isEmpty());
    }

    @Test void unreviewedExtraCannotAddLossOrDisplaceApprovedLoss() {
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(event(lossPayload(ACTIVE_ORDER_ID)), event(1002L, 5102L, lossPayload(ACTIVE_ORDER_ID))));
        when(allocationMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(allocation(), allocation(1002L, 7102L, null)));
        when(reviewMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(review())).thenReturn(List.of());
        var result = reader.read(command().setPendingEventIds(java.util.Set.of(1002L)));
        assertTrue(result.getBlockers().isEmpty(), () -> result.getBlockers().toString());
        assertEquals(1, result.getProcessSources().size());
        assertEquals(1001L, result.getProcessSources().get(0).getEvent().getId());
        assertEquals(0, new BigDecimal("2.5").compareTo(result.getProcessSources().get(0).getFormalLossQuantity()));
    }

    @Test void originalLossStaysAfterAllOutputMovesAway() {
        when(allocationMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());
        var result = reader.read(command());
        assertTrue(result.getBlockers().isEmpty(), () -> result.getBlockers().toString());
        assertEquals(null, result.getProcessSources().get(0).getAllocation());
        assertEquals(0, new BigDecimal("2.5").compareTo(result.getProcessSources().get(0).getFormalLossQuantity()));
    }

    @Test void externalOutputDoesNotTransferLoss() {
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(event(lossPayload(9999L))));
        var result = reader.read(command());
        assertTrue(result.getBlockers().isEmpty());
        assertEquals(BigDecimal.ZERO, result.getProcessSources().get(0).getFormalLossQuantity());
    }

    @Test void missingSignedLossIsNotZero() {
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(event("{\"activeOrderId\":8101,\"activeOrderProcess\":{\"activeOrderProcessSnapshotId\":4101}}")));
        assertTrue(reader.read(command()).getBlockers().stream().anyMatch(b -> "LOSS_SOURCE_INVALID".equals(b.getBlockerType())));
    }

    @Test void returnedReviewDoesNotEstablishLoss() {
        when(allocationMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());
        when(reviewMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(review().setReviewStatus("RETURNED")));
        var result = reader.read(command());
        assertTrue(result.getProcessSources().isEmpty());
        assertTrue(result.getBlockers().stream().anyMatch(b -> "LOSS_SOURCE_NOT_FORMED".equals(b.getBlockerType())));
    }

    @Test void separatesWorkOrderLocksFromOtherAllocatedEventIds() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "loss-events"),
                MesProProcessPoolEventDO.class);
        var sql = new java.util.ArrayList<String>();
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenAnswer(invocation -> {
                    com.baomidou.mybatisplus.core.conditions.Wrapper<?> wrapper = invocation.getArgument(0);
                    sql.add(wrapper.getSqlSegment());
                    return sql.size() % 2 == 1 ? List.of() : List.of(event(lossPayload(ACTIVE_ORDER_ID)));
                });
        assertEquals(1, reader.read(command()).getProcessSources().size());
        assertEquals(1, reader.readOnly(command()).getProcessSources().size());
        assertEquals(4, sql.size());
        for (int i = 0; i < sql.size(); i++) {
            String statement = sql.get(i);
            assertTrue(!statement.contains(" OR "), statement);
            assertEquals(i % 2 == 0, statement.contains("work_order_id"), statement);
            assertEquals(i % 2 == 1, statement.contains("id IN"), statement);
            assertEquals(i < 2, statement.contains("FOR UPDATE NOWAIT"), statement);
            if (i >= 2) assertTrue(!statement.contains("FOR UPDATE"), statement);
            assertTrue(statement.contains("tenant_id") && statement.contains("event_type"), statement);
        }
    }

    @Test void concurrentReleaseAbortsOnceWithoutRetryOrFalseSuccess() {
        var locked = new org.springframework.dao.CannotAcquireLockException("lock");
        var busy = new org.springframework.jdbc.UncategorizedSQLException("query", "select",
                new java.sql.SQLException("NOWAIT", "HY000", 3572));
        var broken = new org.springframework.dao.DataIntegrityViolationException("other");
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenThrow(locked, busy, broken);
        for (var cause : List.of(locked, busy)) {
            var error = org.junit.jupiter.api.Assertions.assertThrows(
                    cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> reader.read(command()));
            assertEquals(409, error.getCode());
            assertEquals(cause, error.getCause());
        }
        assertEquals(broken, org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class, () -> reader.read(command())));
    }

    @Test void readOnlyDoesNotRequireCompletionBatch() {
        var result = reader.readOnly(command().setBatchCode(null).setProductId(null).setSourceSnapshotHash(null));
        assertTrue(result.getBlockers().isEmpty());
        assertEquals(MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE, result.getDeterminationMode());
        org.mockito.Mockito.verify(reviewMapper).selectList(org.mockito.ArgumentMatchers.argThat(
                wrapper -> !wrapper.getSqlSegment().contains("FOR UPDATE")));
    }

    @Test void changedRevisionMustBeApprovedBeforeCounting() {
        when(revisionMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder().id(77L).build()));
        assertTrue(reader.read(command()).getProcessSources().isEmpty());
    }

    @Test void anotherActiveCycleOnSameWorkOrderIsExcludedWithoutOutputAllocation() {
        when(allocationMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(event(lossPayload(9999L))));
        assertTrue(reader.read(command()).getProcessSources().isEmpty());
    }

    @Test void unsignedCorrectionIsReportedByReadOnly() {
        when(revisionMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder().id(77L).build()));
        var result = reader.readOnly(command());
        assertTrue(result.getProcessSources().isEmpty());
        assertTrue(result.getBlockers().stream().anyMatch(b -> "LOSS_SOURCE_INVALID".equals(b.getBlockerType())));
    }

    @Test void originalApprovingLeaderSignedZeroLossCorrectionNeedsNoSecondReview() {
        String corrected = payload(ACTIVE_ORDER_ID, "0", "[]");
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(event(corrected)));
        when(feedbackMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(feedback().setUnqualifiedQuantity(BigDecimal.ZERO)));
        when(revisionMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(leaderCorrection(corrected)));
        for (var result : List.of(reader.read(command()), reader.readOnly(command()))) {
            assertTrue(result.getBlockers().isEmpty(), () -> result.getBlockers().toString());
            assertEquals(1, result.getProcessSources().size());
            assertEquals(BigDecimal.ZERO, result.getProcessSources().get(0).getFormalLossQuantity());
            assertEquals(7201L, result.getProcessSources().get(0).getReview().getId());
            assertEquals(null, result.getProcessSources().get(0).getReview().getSourceRevisionId());
        }
    }

    @Test void correctionByAnotherSignerStillRequiresReviewOfThatRevision() {
        when(revisionMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(leaderCorrection(lossPayload(ACTIVE_ORDER_ID)).setRevisionSignatureUserId(9999L)));
        assertTrue(reader.read(command()).getProcessSources().isEmpty());
    }

    @Test void leaderCorrectionCannotHideMismatchedCurrentPayload() {
        when(revisionMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(leaderCorrection(payload(ACTIVE_ORDER_ID, "0", "[]"))));
        assertTrue(reader.read(command()).getProcessSources().isEmpty());
        assertTrue(reader.readOnly(command()).getProcessSources().isEmpty());
    }

    @Test void leaderCorrectionCannotHideMissingCorrectionSignature() {
        when(revisionMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(leaderCorrection(lossPayload(ACTIVE_ORDER_ID)).setRevisionSignatureId(null)));
        assertTrue(reader.read(command()).getProcessSources().isEmpty());
    }

    private static cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO leaderCorrection(String after) {
        return cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder()
                .id(12L).eventId(1001L).revisionStatus("EFFECTIVE")
                .afterPayload(after).revisionSignatureId(4693L).revisionSignatureUserId(3001L)
                .revisionSignatureSnapshot("{\"signedAt\":\"2026-08-01T10:00:00\"}")
                .serverRevisionTime(LocalDateTime.of(2026, 8, 1, 10, 0)).build();
    }

    @Test void malformedOtherCycleAndOldSnapshotDoNotBlockCurrentSource() {
        when(eventMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(event(lossPayload(ACTIVE_ORDER_ID)), event(1002L, 5101L, "not-json"),
                        event(1003L, 5101L, lossPayload(9999L)),
                        event(1004L, 5101L, lossPayload(ACTIVE_ORDER_ID).replace("4101", "4100"))));
        var result = reader.read(command());
        assertTrue(result.getBlockers().isEmpty(), () -> result.getBlockers().toString());
        assertEquals(1, result.getProcessSources().size());
    }

    @Test void currentAllocationMustReferenceSelectedReview() {
        when(reviewMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(review().setId(999L)));
        var result = reader.read(command());
        assertTrue(result.getProcessSources().isEmpty());
        assertTrue(result.getBlockers().stream().anyMatch(b -> "LOSS_SOURCE_INVALID".equals(b.getBlockerType())));
    }

    @Test void foreignSnapshotTenantIsRejected() {
        var request = command();
        request.getProcessSnapshots().get(0).setTenantId(2L);
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> reader.read(request));
    }

    @Test void foreignSnapshotCycleAndRouteVersionAreRejected() {
        var request = command();
        request.getProcessSnapshots().get(0).setActiveOrderId(999L);
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> reader.read(request));
        var other = command();
        other.getProcessSnapshots().get(0).setRouteVersionId(999L);
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> reader.read(other));
    }

    @Test void ownedSignedLossMustAgreeWithFormalFeedbackLoss() {
        when(feedbackMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(feedback().setUnqualifiedQuantity(BigDecimal.ONE)));
        var result = reader.read(command());
        assertTrue(result.getProcessSources().isEmpty());
        assertTrue(result.getBlockers().stream().anyMatch(b -> "LOSS_SOURCE_INVALID".equals(b.getBlockerType())
                && "lossDetails".equals(b.getFieldCode())));
    }

    @Test void currentSignedCorrectionApprovedForSameRevisionCountsOnce() {
        var currentPayload = lossPayload(ACTIVE_ORDER_ID);
        var revision = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder()
                .id(77L).eventId(1001L)
                .revisionStatus(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE)
                .afterPayload(currentPayload)
                .revisionSignatureId(1177L).revisionSignatureUserId(2101L)
                .revisionSignatureSnapshot("{\"signedAt\":\"2026-08-01T10:00:00\"}")
                .serverRevisionTime(LocalDateTime.of(2026, 8, 1, 10, 0)).build();
        when(revisionMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(revision));
        when(reviewMapper.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(review().setSourceRevisionId(77L)));
        var result = reader.read(command());
        assertTrue(result.getBlockers().isEmpty(), () -> result.getBlockers().toString());
        assertEquals(1, result.getProcessSources().size());
        assertEquals(77L, result.getProcessSources().get(0).getReview().getSourceRevisionId());
        assertEquals(0, new BigDecimal("2.5").compareTo(result.getProcessSources().stream()
                .map(MesTeamLeaderActiveOrderReleaseLossSourceReadResult.ProcessLossSource::getFormalLossQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private static MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command() {
        var request = new MesTeamLeaderActiveOrderReleaseLossReportPlanCommand()
                .setTenantId(1L)
                .setActiveOrderId(ACTIVE_ORDER_ID)
                .setWorkOrderId(WORK_ORDER_ID)
                .setRouteId(ROUTE_ID)
                .setRouteVersionId(ROUTE_VERSION_ID)
                .setProductId(3101L)
                .setBatchCode("BATCH-9001")
                .setSourceSnapshotHash("AO_RELEASE_SOURCE_V1:loss-source")
                .setProcessSnapshots(List.of(MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                        .id(4101L)
                        .activeOrderId(ACTIVE_ORDER_ID)
                        .workOrderId(WORK_ORDER_ID)
                        .routeId(ROUTE_ID)
                        .routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(ROUTE_PROCESS_ID)
                        .processId(PROCESS_ID)
                        .build()));
        request.getProcessSnapshots().get(0).setTenantId(1L);
        return request;
    }

    private static MesProProcessPoolEventDO event(String payload) {
        return event(1001L, 5101L, payload);
    }

    private static MesProProcessPoolEventDO event(Long id, String payload) {
        return event(id, 5101L, payload);
    }

    private static MesProProcessPoolEventDO event(Long id, Long feedbackSourceId, String payload) {
        return MesProProcessPoolEventDO.builder()
                .id(id)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .routeProcessId(ROUTE_PROCESS_ID)
                .processId(PROCESS_ID)
                .actualEmployeeId(2101L)
                .feedbackSourceType("MES_PRO_FEEDBACK")
                .feedbackSourceId(feedbackSourceId)
                .rawPayload(payload)
                .serverSubmitTime(LocalDateTime.of(2026, 8, 1, 8, 30))
                .signatureId(1101L)
                .signatureUserId(2101L)
                .signatureSnapshot("{\"signedAt\":\"2026-08-01T08:30:00\"}")
                .build();
    }

    private static MesProFeedbackDO feedback() {
        return feedback(5101L, new BigDecimal("2.500"));
    }

    private static MesProFeedbackDO feedback(Long id, BigDecimal unqualifiedQuantity) {
        return MesProFeedbackDO.builder()
                .id(id)
                .code("FB-" + id)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .processId(PROCESS_ID)
                .feedbackTime(LocalDateTime.of(2026, 8, 1, 8, 30))
                .feedbackQuantity(new BigDecimal("100.000"))
                .qualifiedQuantity(new BigDecimal("100.000").subtract(unqualifiedQuantity))
                .unqualifiedQuantity(unqualifiedQuantity)
                .laborScrapQuantity(new BigDecimal("1.000"))
                .materialScrapQuantity(new BigDecimal("1.500"))
                .otherScrapQuantity(BigDecimal.ZERO)
                .lossReasonId(8301L)
                .lossReasonCodeSnapshot("LOSS-001")
                .lossReasonNameSnapshot("正常损耗")
                .feedbackUserId(2101L)
                .approveUserId(3001L)
                .status(MesProFeedbackStatusEnum.APPROVING.getStatus())
                .build();
    }

    private static MesProcessPoolReportAllocationDO allocation() {
        return allocation(1001L, 7101L, 7201L);
    }

    private static MesProcessPoolReportAllocationDO allocation(Long eventId, Long allocationId, Long reviewId) {
        return MesProcessPoolReportAllocationDO.builder()
                .id(allocationId)
                .eventId(eventId)
                .reviewId(reviewId)
                .leaderUserId(3001L)
                .activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeProcessId(ROUTE_PROCESS_ID)
                .processId(PROCESS_ID)
                .allocatedQuantity(new BigDecimal("100.000"))
                .allocationMode(MesProcessPoolReportAllocationDO.MODE_FIFO)
                .confirmedAt(LocalDateTime.of(2026, 8, 1, 9, 0))
                .build();
    }

    private static MesProcessPoolSubmissionReviewDO review() {
        return review(1001L, 7201L);
    }

    private static MesProcessPoolSubmissionReviewDO review(Long eventId, Long reviewId) {
        return MesProcessPoolSubmissionReviewDO.builder()
                .id(reviewId)
                .eventId(eventId)
                .leaderUserId(3001L)
                .leaderType("PRODUCTION")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                .reviewedAt(LocalDateTime.of(2026, 8, 1, 9, 0))
                .reviewSignatureId(1201L)
                .reviewSignatureUserId(3001L)
                .reviewSignatureSnapshotJson("{\"signedAt\":\"2026-08-01T09:00:00\"}")
                .build();
    }
}
