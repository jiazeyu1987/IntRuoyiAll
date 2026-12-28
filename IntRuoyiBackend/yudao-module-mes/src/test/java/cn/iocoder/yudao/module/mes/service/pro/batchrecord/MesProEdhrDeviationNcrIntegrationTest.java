package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationNcrCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetailService;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import cn.hutool.crypto.digest.DigestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class MesProEdhrDeviationNcrIntegrationTest {

    private static final cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner SIGNER =
            new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(71L, "SYSTEM_USER", 501L, 501L,
                    "46bcfeb1-bd42-4536-973f-51a73ce8ed80", 1L, "ncr-test-request");

    @Mock private MesProEdhrNonconformanceReviewMapper reviewMapper;
    @Mock private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Mock private MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    @Mock private MesProProcessPoolEventMapper processPoolEventMapper;
    @Mock private MesProEdhrWorkTaskMapper workTaskMapper;
    @Mock private MesProEdhrWorkTaskService workTaskService;
    @Mock private MesMarketReleaseAccess marketReleaseAccess;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProBatchRecordExecutionSignatureService signatureService;
    @Mock private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Mock private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Mock private MesProEdhrOperationAuditService operationAuditService;
    @Mock private MesTeamLeaderActiveOrderDetailService activeOrderDetailService;
    @Mock private FileMapper fileMapper;
    @Mock private MesProEdhrDeviationMapper deviationMapper;

    @Mock private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService unifiedAudit;
    @Mock private cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService workflowSignatureLocks;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewCounterMapper reviewCounterMapper;
    private MesProEdhrNonconformanceReviewServiceImpl service;

    @BeforeEach
    void setUp() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(71L);
        service = new MesProEdhrNonconformanceReviewServiceImpl();
        ReflectionTestUtils.setField(service, "workTaskService", workTaskService);
        ReflectionTestUtils.setField(service, "deviationReviewTaskService", org.mockito.Mockito.mock(MesProEdhrDeviationReviewTaskService.class));
        ReflectionTestUtils.setField(service, "marketReleaseAccess", marketReleaseAccess);
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        ReflectionTestUtils.setField(service, "reviewCounterMapper", reviewCounterMapper);
        lenient().when(reviewCounterMapper.selectByTenantIdForUpdate(71L)).thenReturn(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewCounterDO()
                        .setTenantId(71L).setCurrentSerial(1L));
        ReflectionTestUtils.setField(service, "unifiedAudit", unifiedAudit);
        ReflectionTestUtils.setField(service, "workflowSignatureLocks", workflowSignatureLocks);
        lenient().when(signatureService.authenticateNonconformance(eq(501L), any(), any())).thenReturn(SIGNER);
        ReflectionTestUtils.setField(service, "reviewMapper", reviewMapper);
        ReflectionTestUtils.setField(service, "batchExecutionMapper", batchExecutionMapper);
        ReflectionTestUtils.setField(service, "releaseApplicationMapper", releaseApplicationMapper);
        ReflectionTestUtils.setField(service, "processPoolEventMapper", processPoolEventMapper);
        ReflectionTestUtils.setField(service, "workTaskMapper", workTaskMapper);
        ReflectionTestUtils.setField(service, "workOrderMapper", workOrderMapper);
        ReflectionTestUtils.setField(service, "signatureService", signatureService);
        ReflectionTestUtils.setField(service, "batchExecutionOriginMapper", batchExecutionOriginMapper);
        ReflectionTestUtils.setField(service, "pqcInspectionTaskMapper", pqcInspectionTaskMapper);
        ReflectionTestUtils.setField(service, "operationAuditService", operationAuditService);
        ReflectionTestUtils.setField(service, "activeOrderDetailService", activeOrderDetailService);
        ReflectionTestUtils.setField(service, "fileMapper", fileMapper);
        ReflectionTestUtils.setField(service, "deviationMapper", deviationMapper);
    }

    @org.junit.jupiter.api.AfterEach
    void clearTenant() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void productionOrderCriticalDeviationTransfersWithSignatureFreezeAndAtomicClose() {
        var orders = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper.class);
        ReflectionTestUtils.setField(service, "activeOrderMapper", orders);
        var order = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO()
                .setId(6001L).setWorkOrderId(8001L).setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE");
        order.setTenantId(71L);
        when(orders.selectByIdForUpdate(6001L)).thenReturn(order);
        when(workOrderMapper.selectByIdForUpdate(8001L)).thenReturn(new MesProWorkOrderDO()
                .setId(8001L).setCode("WO-8001").setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(any(), eq(true))).thenReturn(1);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 3001L))
                .thenReturn(critical(3001L).setBatchExecutionId(null).setActiveOrderId(6001L));
        when(reviewMapper.insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any())).thenAnswer(call -> {
            call.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(7001L); return 1;
        });
        when(signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(eq(501L), eq(7001L), any(), any(), any())).thenReturn(99001L);
        when(reviewMapper.attachCreateSignature(eq(71L), eq(7001L), eq(99001L), any(), eq(501L))).thenReturn(1);
        when(deviationMapper.closeToNonconformance(eq(71L), org.mockito.ArgumentMatchers.isNull(), eq(6001L),
                eq(List.of(3001L)), eq(7001L), any())).thenReturn(1);
        var result = service.createCriticalDeviationReview(501L, request("order-ncr")
                .setBatchExecutionId(null).setActiveOrderId(6001L).setDeviationIds(List.of(3001L)));
        assertEquals(6001L, result.getActiveOrderId());
        assertNull(result.getBatchExecutionId());
        assertEquals(99001L, result.getQaCreateSignatureId());
        verify(workOrderMapper).updateTemporaryFrozenByIds(any(), eq(true));
        verify(batchExecutionMapper, never()).updateById(org.mockito.ArgumentMatchers.<MesProEdhrBatchExecutionDO>any());
        verify(workTaskService).completeDeviationTask(eq(3001L), eq(MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_RECEIVE), any());
    }

    @Test
    void productionTransferRejectsDeviationFromDifferentOrder() {
        var orders = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper.class);
        ReflectionTestUtils.setField(service, "activeOrderMapper", orders);
        var order = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO()
                .setId(6001L).setWorkOrderId(8001L).setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE");
        order.setTenantId(71L);
        when(orders.selectByIdForUpdate(6001L)).thenReturn(order);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 3001L))
                .thenReturn(critical(3001L).setBatchExecutionId(null).setActiveOrderId(6002L));
        assertThrows(ServiceException.class, () -> service.createCriticalDeviationReview(501L,
                request("wrong-order").setBatchExecutionId(null).setActiveOrderId(6001L).setDeviationIds(List.of(3001L))));
        verify(signatureService, never()).recordAuthenticatedNonconformanceReviewCreateSignature(any(), any(), any(), any(), any());
    }

    @Test
    void authenticationAndWorkflowLocksPrecedeBusinessLocks() {
        assertThrows(ServiceException.class, () -> service.createCriticalDeviationReview(501L, request("lock-order")));
        var order = org.mockito.Mockito.inOrder(signatureService, workflowSignatureLocks, batchExecutionMapper);
        order.verify(signatureService).authenticateNonconformance(eq(501L), any(), any());
        order.verify(workflowSignatureLocks).acquire(501L);
        order.verify(batchExecutionMapper).selectByIdForUpdate(9001L);
    }

    @Test
    void qaCanTransferMultipleOpenCriticalDeviationsBeforePqcPush() {
        stubBatchAndWorkOrder();
        when(reviewMapper.selectByTenantAndIdempotencyKeyForUpdate(any(), eq("ncr-1"))).thenReturn(null);
        when(reviewMapper.selectPendingByBatchExecutionId(9001L)).thenReturn(null);
        when(reviewMapper.insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any())).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(7001L);
            return 1;
        });
        when(signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                eq(501L), eq(7001L), any(), any(), any())).thenReturn(8101L);
        when(reviewMapper.attachCreateSignature(any(), eq(7001L), eq(8101L), eq("QA电子签名#8101"), eq(501L)))
                .thenReturn(1);
        when(batchExecutionMapper.updateById(org.mockito.ArgumentMatchers.<MesProEdhrBatchExecutionDO>any()))
                .thenReturn(1);
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3001L))).thenReturn(critical(3001L));
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3002L))).thenReturn(critical(3002L));
        when(deviationMapper.closeToNonconformance(any(), eq(9001L), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.<java.util.Collection<Long>>any(), eq(7001L), any())).thenReturn(2);

        var result = service.createCriticalDeviationReview(501L, request("ncr-1").setSignaturePassword("  signature  "));

        assertEquals(7001L, result.getId());
        verify(signatureService).recordAuthenticatedNonconformanceReviewCreateSignature(
                eq(501L), eq(7001L), eq(SIGNER), any(), any());
        verify(signatureService).authenticateNonconformance(eq(501L), eq("  signature  "), any());
        verify(deviationMapper).closeToNonconformance(any(), eq(9001L), org.mockito.ArgumentMatchers.isNull(), eq(List.of(3001L, 3002L)), eq(7001L), any());
        for (Long deviationId : List.of(3001L, 3002L)) {
            verify(workTaskService).completeDeviationTask(deviationId,
                    MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_RECEIVE, "偏差已转不合格评审#7001");
            verify(workTaskService).completeDeviationTask(deviationId,
                    MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_CORRECT, "偏差已转不合格评审#7001");
        }
        verify(batchExecutionMapper).updateById(org.mockito.ArgumentMatchers.<MesProEdhrBatchExecutionDO>any());
        var audit = ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(audit.capture());
        JSONObject metadata = JSON.parseObject(audit.getValue().getMetadataJson());
        // Transferred deviation IDs are source evidence, never uploaded review materials.
        assertNull(metadata.getString("reviewMaterialsJson"));
        assertEquals(List.of(3001L, 3002L), metadata.getJSONArray("sourceDeviationIds").toJavaList(Long.class));
    }

    @Test
    void missingFormalActiveOrderRejectsTransferBeforeAnyBusinessWrites() {
        stubBatchAndWorkOrder();
        when(batchExecutionOriginMapper.selectListByBatchExecutionId(9001L)).thenReturn(List.of());
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3001L))).thenReturn(critical(3001L));
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3002L))).thenReturn(critical(3002L));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.createCriticalDeviationReview(501L, request("missing-origin")));

        assertEquals(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID.getCode(),
                error.getCode());
        verify(reviewMapper, never()).insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any());
        verify(batchExecutionMapper, never()).updateById(org.mockito.ArgumentMatchers.<MesProEdhrBatchExecutionDO>any());
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
        verify(deviationMapper, never()).closeToNonconformance(any(), any(), any(), anyCollection(), any(), any());
        verify(signatureService, never()).recordAuthenticatedNonconformanceReviewCreateSignature(any(), any(), any(), any(), any());
        verifyNoInteractions(operationAuditService);
    }

    @Test
    void qaCanTransferSingleCriticalDeviationWithFormalActiveOrderOrigin() {
        stubBatchAndWorkOrder();
        when(reviewMapper.selectByTenantAndIdempotencyKeyForUpdate(any(), eq("ncr-formal-active-origin"))).thenReturn(null);
        when(reviewMapper.selectPendingByBatchExecutionId(9001L)).thenReturn(null);
        when(reviewMapper.insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any())).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(7006L);
            return 1;
        });
        when(signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                eq(501L), eq(7006L), eq(SIGNER), any(), any())).thenReturn(8106L);
        when(reviewMapper.attachCreateSignature(any(), eq(7006L), eq(8106L), eq("QA电子签名#8106"), eq(501L)))
                .thenReturn(1);
        when(batchExecutionMapper.updateById(org.mockito.ArgumentMatchers.<MesProEdhrBatchExecutionDO>any()))
                .thenReturn(1);
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3001L))).thenReturn(critical(3001L));
        when(deviationMapper.closeToNonconformance(any(), eq(9001L), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.<java.util.Collection<Long>>any(), eq(7006L), any())).thenReturn(1);

        var result = service.createCriticalDeviationReview(501L,
                request("ncr-formal-active-origin").setDeviationIds(List.of(3001L)));

        assertEquals(7006L, result.getId());
        assertEquals(6001L, result.getActiveOrderId());
        verify(deviationMapper).closeToNonconformance(any(), eq(9001L), org.mockito.ArgumentMatchers.isNull(), eq(List.of(3001L)), eq(7006L), any());
    }

    @Test
    void mixedBatchOrNormalDeviationIsRejectedAsWholeSet() {
        stubBatchAndWorkOrder();
        when(reviewMapper.selectByTenantAndIdempotencyKeyForUpdate(any(), eq("ncr-2"))).thenReturn(null);
        when(reviewMapper.selectPendingByBatchExecutionId(9001L)).thenReturn(null);
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3001L))).thenReturn(critical(3001L));
        lenient().when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3002L))).thenReturn(
                critical(3002L).setBatchExecutionId(9002L));

        assertThrows(ServiceException.class,
                () -> service.createCriticalDeviationReview(501L, request("ncr-2")));
        verify(reviewMapper, never()).insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any());
        verify(signatureService, never()).recordAuthenticatedNonconformanceReviewCreateSignature(any(), any(), any(), any(), any());
        verify(deviationMapper, never()).closeToNonconformance(any(), any(), any(),
                org.mockito.ArgumentMatchers.<java.util.Collection<Long>>any(), any(), any());
    }

    @Test
    void emptyOrAlreadyClosedDeviationIsRejected() {
        MesProEdhrDeviationNcrCreateReqVO empty = request("ncr-3").setDeviationIds(List.of());
        assertThrows(ServiceException.class, () -> service.createCriticalDeviationReview(501L, empty));
        verifyNoInteractions(batchExecutionMapper, deviationMapper, signatureService);
    }

    @Test
    void pendingReviewRejectsSecondRequestAndLeavesNewDeviationOpen() {
        stubBatchAndWorkOrder();
        MesProEdhrNonconformanceReviewDO pending = new MesProEdhrNonconformanceReviewDO().setId(7002L);
        when(reviewMapper.selectPendingByBatchExecutionId(9001L)).thenReturn(pending);

        assertThrows(ServiceException.class,
                () -> service.createCriticalDeviationReview(501L, request("ncr-4")));
        verify(deviationMapper, never()).selectByTenantAndIdForUpdate(any(), any());
        verify(deviationMapper, never()).closeToNonconformance(any(), any(), any(),
                org.mockito.ArgumentMatchers.<java.util.Collection<Long>>any(), any(), any());
    }

    @Test
    void sameIdempotencyKeyReplaysExistingReviewWithoutNewSignature() {
        stubBatchAndWorkOrder();
        stubExistingTransfer(request("ncr-5"), null);

        var result = service.createCriticalDeviationReview(501L, request("ncr-5"));

        assertEquals(7003L, result.getId());
        verifyNoInteractions(deviationMapper, signatureService);
        verify(reviewMapper, never()).insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(value = {
            "1,NULL,NULL,true", "1,NULL,2026-10-07T08:00:00,false",
            "1,2026-10-07T08:00:00,NULL,false", "1,2026-10-07T08:00:00,2026-10-07T08:00:00,true",
            "1,2026-10-07T08:00:00,2026-10-07T08:00:01,false",
            "2,NULL,NULL,true", "2,NULL,2026-10-07T08:00:00,false",
            "2,2026-10-07T08:00:00,NULL,false", "2,2026-10-07T08:00:00,2026-10-07T08:00:00,true",
            "2,2026-10-07T08:00:00,2026-10-07T08:00:01,false"}, nullValues = "NULL")
    void singleAndMultipleDeviationTransferRetryRequiresOriginalCompletionTime(
            int count, String stored, String requested, boolean accepted) {
        stubBatchAndWorkOrder();
        var command = request("ncr-time").setDeviationIds(count == 1 ? List.of(3001L) : List.of(3001L, 3002L));
        stubExistingTransfer(command, stored == null ? null : java.time.LocalDateTime.parse(stored));
        var servlet = new org.springframework.mock.web.MockHttpServletRequest();
        if (requested != null) servlet.addHeader(
                cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.HEADER, requested);
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(servlet));

        if (accepted) assertEquals(7003L, service.createCriticalDeviationReview(501L, command).getId());
        else assertEquals(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_IDEMPOTENCY_CONFLICT.getCode(),
                assertThrows(ServiceException.class, () -> service.createCriticalDeviationReview(501L, command)).getCode());
        verifyNoInteractions(deviationMapper, signatureService);
        verify(reviewMapper, never()).insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any());
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
        verify(unifiedAudit, never()).append(any());
    }

    private void stubExistingTransfer(MesProEdhrDeviationNcrCreateReqVO request, java.time.LocalDateTime time) {
        String payload = payloadHash(request);
        var review = new MesProEdhrNonconformanceReviewDO().setId(7003L).setReviewCode("BHGSP-202610-00000003")
                .setBatchExecutionId(9001L).setSourceType("DEVIATION").setQaCreateSignatureId(8103L)
                .setQaUserId(501L).setIdempotencyKey(request.getIdempotencyKey()).setPayloadHash(payload);
        when(reviewMapper.selectByTenantAndIdempotencyKeyForUpdate(any(), eq(request.getIdempotencyKey())))
                .thenReturn(review);
        when(reviewMapper.selectByTenantAndIdempotencyKey(any(), eq(request.getIdempotencyKey()))).thenReturn(review);
        JSONObject aggregate = new JSONObject(true);
        aggregate.put("reviewId", review.getId());
        aggregate.put("reviewCode", review.getReviewCode());
        aggregate.put("batchExecutionId", review.getBatchExecutionId());
        aggregate.put("deviationIds", request.getDeviationIds());
        aggregate.put("payloadHash", payload);
        String hash = DigestUtil.sha256Hex(JSON.toJSONString(aggregate));
        String action = "NONCONFORMANCE_REVIEW_CREATE";
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action,
                null, null, null, null, null, null, null, "EDHR_NONCONFORMANCE_REVIEW", review.getId(),
                "eDHR不合格评审创建", action, null, null, hash, null);
        String canonical = MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(
                subject, action, request.getNonconformanceReason());
        var record = cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO.builder()
                .id(8103L).moduleCode("MES").actionCode(action).subjectType("MES_BATCH_RECORD")
                .subjectId(subject).subjectVersion(MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject))
                .actorId(501L).reason(request.getNonconformanceReason()).canonicalContentJson(canonical)
                .authenticationMethod("SESSION_PLUS_PASSWORD").signedAt(java.time.LocalDateTime.of(2026, 10, 7, 8, 59))
                .businessOccurredAt(time).contentHash(DigestUtil.sha256Hex(canonical))
                .evidenceHash("fixture-evidence").verificationStatus("VALID").build();
        record.setTenantId(71L);
        var rows = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper.class);
        lenient().when(rows.selectById(8103L)).thenReturn(record);
        var persistedQuery = new cn.iocoder.yudao.module.signature.service.ElectronicSignatureQueryServiceImpl();
        ReflectionTestUtils.setField(persistedQuery, "signatureRecordMapper", rows);
        var query = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService.class);
        lenient().when(query.getById(8103L)).thenAnswer(call -> persistedQuery.getById(8103L));
        lenient().when(query.verifyEvidence(8103L)).thenReturn(
                new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO(8103L, "VALID",
                        record.getContentHash(), record.getContentHash(), "fixture-evidence", "fixture-evidence", "SHA-256", null,
                        "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND",
                        "CONSISTENT", List.of(), java.time.LocalDateTime.of(2026, 10, 7, 9, 0), "V1"));
        cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(service, query, 71L);
    }

    @Test
    void idempotencyPayloadConflictIsRejected() {
        stubBatchAndWorkOrder();
        MesProEdhrNonconformanceReviewDO existing = new MesProEdhrNonconformanceReviewDO()
                .setId(7004L).setIdempotencyKey("ncr-6").setPayloadHash("different");
        when(reviewMapper.selectByTenantAndIdempotencyKeyForUpdate(any(), eq("ncr-6"))).thenReturn(existing);
        when(reviewMapper.selectByTenantAndIdempotencyKey(any(), eq("ncr-6"))).thenReturn(existing);

        assertThrows(ServiceException.class,
                () -> service.createCriticalDeviationReview(501L, request("ncr-6")));
        verifyNoInteractions(deviationMapper, signatureService);
    }

    @Test
    void discoveredReplayThatDisappearsDoesNotAuthenticateWhileHoldingLocks() {
        stubBatchAndWorkOrder();
        when(reviewMapper.selectByTenantAndIdempotencyKey(71L, "ncr-disappeared"))
                .thenReturn(new MesProEdhrNonconformanceReviewDO().setId(7004L));
        assertEquals(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_IDEMPOTENCY_CONFLICT.getCode(),
                assertThrows(ServiceException.class, () -> service.createCriticalDeviationReview(501L, request("ncr-disappeared"))).getCode());
        verifyNoInteractions(signatureService, deviationMapper);
        verify(reviewMapper, never()).insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any());
    }

    @Test
    void signatureFailureStopsFreezeAndDeviationClose() {
        stubBatchAndWorkOrder();
        when(reviewMapper.selectByTenantAndIdempotencyKeyForUpdate(any(), eq("ncr-7"))).thenReturn(null);
        when(reviewMapper.selectPendingByBatchExecutionId(9001L)).thenReturn(null);
        when(reviewMapper.insert(org.mockito.ArgumentMatchers.<MesProEdhrNonconformanceReviewDO>any())).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(7005L);
            return 1;
        });
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3001L))).thenReturn(critical(3001L));
        when(deviationMapper.selectByTenantAndIdForUpdate(any(), eq(3002L))).thenReturn(critical(3002L));
        when(signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                any(), any(), any(), any(), any())).thenThrow(new IllegalStateException("signature failed"));

        assertThrows(IllegalStateException.class,
                () -> service.createCriticalDeviationReview(501L, request("ncr-7")));
        verify(batchExecutionMapper, never()).updateById(org.mockito.ArgumentMatchers.<MesProEdhrBatchExecutionDO>any());
        verify(deviationMapper, never()).closeToNonconformance(any(), any(), any(),
                org.mockito.ArgumentMatchers.<java.util.Collection<Long>>any(), any(), any());
    }

    private void stubBatchAndWorkOrder() {
        lenient().when(batchExecutionMapper.selectByIdForUpdate(9001L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(9001L).setBatchExecutionCode("BE-9001").setBatchCode("B-9001")
                .setWorkOrderId(8001L).setWorkOrderCode("WO-8001").setStatus(1));
        lenient().when(batchExecutionOriginMapper.selectListByBatchExecutionId(9001L)).thenReturn(List.of(
                new MesProEdhrBatchExecutionOriginDO().setBatchExecutionId(9001L).setActiveOrderId(6001L)));
        lenient().when(workOrderMapper.selectByIdForUpdate(8001L)).thenReturn(new MesProWorkOrderDO()
                .setId(8001L).setTemporaryFrozen(false));
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(any(), eq(true))).thenReturn(1);
        lenient().when(reviewMapper.selectFreezeLifecycleByWorkOrderId(8001L)).thenReturn(List.of());
    }

    private MesProEdhrDeviationDO critical(Long id) {
        return new MesProEdhrDeviationDO().setId(id).setBatchExecutionId(9001L)
                .setLevel("CRITICAL").setStatus("OPEN");
    }

    private MesProEdhrDeviationNcrCreateReqVO request(String idempotencyKey) {
        return new MesProEdhrDeviationNcrCreateReqVO().setQaReviewerUserId(502L)
                .setBatchExecutionId(9001L).setDeviationIds(List.of(3001L, 3002L))
                .setNonconformanceReason("关键偏差影响批次，需要立即评审")
                .setRemark("QA转审").setSignaturePassword("signature")
                .setIdempotencyKey(idempotencyKey);
    }

    private String payloadHash(MesProEdhrDeviationNcrCreateReqVO request) {
        JSONObject payload = new JSONObject(true);
        payload.put("sourceType", MesProEdhrNonconformanceReviewService.SOURCE_TYPE_DEVIATION);
        payload.put("qaReviewerUserId", request.getQaReviewerUserId());
        payload.put("batchExecutionId", request.getBatchExecutionId());
        payload.put("deviationIds", request.getDeviationIds());
        payload.put("nonconformanceReason", request.getNonconformanceReason());
        payload.put("remark", request.getRemark());
        return DigestUtil.sha256Hex(JSON.toJSONString(payload));
    }
}
