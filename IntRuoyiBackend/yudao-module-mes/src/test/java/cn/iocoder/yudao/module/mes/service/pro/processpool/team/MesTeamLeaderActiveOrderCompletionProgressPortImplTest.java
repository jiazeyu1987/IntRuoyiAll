package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderActiveOrderCompletionProgressPortImplTest {

    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper;
    @Mock
    private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock
    private MesProcessPoolOrderProcessCompletionMapper completionMapper;
    @Mock
    private MesPqcInspectionTaskMapper taskMapper;
    @Mock
    private MesProProcessPoolEventMapper eventMapper;

    @Mock
    private MesProcessPoolSubmissionReviewMapper reviewMapper;

    @Mock
    private MesTeamLeaderActiveOrderCompletionBackfillPort backfillPort;

    private MesTeamLeaderActiveOrderCompletionProgressPortImpl port;

    @BeforeEach
    void setUp() {
        port = new MesTeamLeaderActiveOrderCompletionProgressPortImpl(snapshotMapper, allocationMapper, taskMapper,
                eventMapper, org.mockito.Mockito.mock(MesOrderExceptionInspector.class));
        org.springframework.test.util.ReflectionTestUtils.setField(port, "reviewMapper", reviewMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "completionMapper", completionMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "backfillPort", backfillPort);
        org.mockito.Mockito.lenient().when(reviewMapper.selectListByIdsForUpdate(org.mockito.ArgumentMatchers.anyList()))
                .thenAnswer(invocation -> invocation.<List<Long>>getArgument(0).stream()
                        .map(id -> MesProcessPoolSubmissionReviewDO.builder().id(id).eventId(id - 1000)
                                .leaderType("PRODUCTION").reviewedAt(java.time.LocalDateTime.now())
                                .reviewSignatureId(51L).reviewSignatureUserId(20L).reviewSignatureSnapshotJson("{}")
                                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED).build()).toList());
        { org.springframework.test.util.ReflectionTestUtils.setField(port, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        org.springframework.test.util.ReflectionTestUtils.setField(port, "pqcCoverageService",
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(port, "concessionProgressResolver",
                new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver(
                        org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper.class)));
    }

    @Test
    void previewChecksLossWithoutLockAndNamesAffectedProcess() {
        var reader = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderReleaseLossSourceReader.class);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "lossReader", reader);
        var snapshot = snapshotWithOutputMaterials(101L, 10, 501L).setProcessNameSnapshot("粗洗");
        when(snapshotMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(snapshot));
        when(allocationMapper.selectListByActiveOrderIds(List.of(10L))).thenReturn(List.of());
        when(taskMapper.selectEffectiveListByActiveOrderId(10L)).thenReturn(List.of(task(301L, 901L)));
        when(reader.readOnly(org.mockito.ArgumentMatchers.argThat(cmd -> cmd.isCompletionCheck()
                && cmd.getActiveOrderId().equals(10L) && cmd.getProcessSnapshots().equals(List.of(snapshot)))))
                .thenReturn(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult().setBlockers(List.of(
                        new MesTeamLeaderActiveOrderReleaseBlocker().setBlockerType("LOSS_SOURCE_INVALID")
                                .setRouteProcessId(101L).setProcessId(1L).setObjectId("401").setObjectType("PRODUCTION_EVENT")
                                .setReason("缺少归属").setSuggestion("请核对报工"))));
        var production = List.of(new MesOrderException("PRODUCTION_COMPLETION", "工序“粗洗”：缺少组长复核确认记录"));
        var order = order();
        when(backfillPort.previewProductionBlockers(org.mockito.ArgumentMatchers.same(order),
                org.mockito.ArgumentMatchers.eq(List.of(snapshot)), org.mockito.ArgumentMatchers.eq(List.of()),
                org.mockito.ArgumentMatchers.eq(List.of()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(production);
        var preview = port.preview(20L, order);
        assertEquals(production, preview.getProductionBlockers());
        assertEquals(1, preview.getLossBlockers().size());
        assertEquals("粗洗（PRODUCTION_EVENT #401）：缺少归属。请核对报工", preview.getLossBlockers().get(0).message());
        org.mockito.Mockito.verify(reader, org.mockito.Mockito.never()).read(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void previewAndSubmissionReportEachMatchingZeroRecordWithoutInferringApproval() {
        var snapshot = snapshotWithOutputMaterials(101L, 10, 501L).setProcessNameSnapshot("粗洗")
                .setPublishedRouteProcessId(102L);
        var pending = zeroRecord(701L);
        var reviewed = zeroRecord(702L).setLastReviewId(801L).setConfirmedQuantity(BigDecimal.ZERO);
        var records = List.of(pending, reviewed, zeroRecord(703L).setWorkOrderId(31L),
                zeroRecord(704L).setRouteProcessId(102L), zeroRecord(705L).setProcessId(2L),
                zeroRecord(706L).setConfirmedQuantity(BigDecimal.ONE), zeroRecord(707L).setConfirmedQuantity(null));
        var reader = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderReleaseLossSourceReader.class);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "lossReader", reader);
        when(reader.readOnly(org.mockito.ArgumentMatchers.any())).thenReturn(
                new MesTeamLeaderActiveOrderReleaseLossSourceReadResult().setBlockers(List.of()).setProcessSources(List.of()));
        when(snapshotMapper.selectListByActiveOrderId(10L)).thenReturn(List.of(snapshot));
        when(completionMapper.selectListByWorkOrderIds(List.of(30L))).thenReturn(records);

        var preview = port.preview(20L, order());
        verify(completionMapper).selectListByWorkOrderIds(List.of(30L));
        verifyNoMoreInteractions(completionMapper);
        var expected = List.of(MesOrderException.zeroQuantity(snapshot, pending), MesOrderException.zeroQuantity(snapshot, reviewed));
        assertEquals(expected, preview.getOrderExceptions());
        assertEquals(new MesOrderException(MesOrderException.PRODUCTION_ZERO_CONFIRMED,
                "工序“粗洗”（节点 101，工序 ID 1）的生产完成记录 #701：原始确认数量为 0，待核实。", "701"), expected.get(0));

        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(snapshot));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(records);
        var submission = port.read(20L, order());
        verify(completionMapper).selectListByWorkOrderIdsForUpdate(List.of(30L));
        verifyNoMoreInteractions(completionMapper);
        assertEquals(expected, submission.getOrderExceptions());
        assertEquals(0, submission.getProductionProgressPercent().signum());
    }

    @Test
    void calculatedZeroDoesNotCreateARecordAndFailedReadsAreNotEmptyLists() {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshotWithOutputMaterials(101L, 10, 501L)));
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L)))
                .thenReturn(List.of()).thenReturn(null).thenReturn(List.of(zeroRecord(null)));

        var empty = port.read(20L, order());
        assertEquals(0, empty.getProductionProgressPercent().signum());
        assertEquals(List.of(), empty.getOrderExceptions());
        assertThrows(ServiceException.class, () -> port.read(20L, order()));
        assertThrows(ServiceException.class, () -> port.read(20L, order()));
    }

    private static MesProcessPoolOrderProcessCompletionDO zeroRecord(Long id) {
        return MesProcessPoolOrderProcessCompletionDO.builder().id(id).workOrderId(30L)
                .routeProcessId(101L).processId(1L).confirmedQuantity(new BigDecimal("0.000000")).build();
    }

    @Test
    void completionProgressCountsExplicitConcessionWithoutConfirmingTask() {
        readsLockedFormalSourcesAndReturnsDualHundred();
        var task = MesPqcInspectionTaskDO.builder().id(301L).activeOrderId(10L).workOrderId(30L)
                .routeId(40L).routeVersionId(41L).qaProcessId(901L).regulationVersionId(9902L)
                .submittedEventId(601L).taskStatus("SUBMITTED").build();
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task));
        var concessions = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver.class);
        when(concessions.completedTaskIds(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(java.util.Set.of(301L));
        org.springframework.test.util.ReflectionTestUtils.setField(port, "concessionProgressResolver", concessions);
        var result = port.read(20L, order());
        assertEquals(new BigDecimal("100.000000"), result.getInspectionProgressPercent());
        assertEquals(java.util.Set.of(301L), result.getConcessionTaskIds());
        assertEquals("SUBMITTED", task.getTaskStatus());
    }

    @Test
    void missingRequiredFinalKeepsInspectionProgressBelowHundred() {
        readsLockedFormalSourcesAndReturnsDualHundred();
        var coverage = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService.class);
        org.mockito.Mockito.when(coverage.missingExpectedPqcTaskIdentities(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyList()))
            .thenReturn(List.of("末检未创建"));
        org.springframework.test.util.ReflectionTestUtils.setField(port, "pqcCoverageService", coverage);
        assertEquals(new BigDecimal("50.000000"), port.read(20L, order()).getInspectionProgressPercent());
    }

    @Test
    void readsLockedFormalSourcesAndReturnsDualHundred() {
        MesProcessPoolActiveOrderDO order = order();
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshotWithOutputMaterials(101L, 10, 501L)));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(401L).reviewId(1401L).allocatedQuantity(BigDecimal.TEN).build()));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder().id(301L).activeOrderId(10L).workOrderId(30L)
                        .routeId(40L).routeVersionId(41L).qaProcessId(901L).regulationVersionId(9902L)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED).build()));
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(
                productionSubmit(401L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":10}]}")));

        MesTeamLeaderActiveOrderCompletionProgress progress = port.read(20L, order);

        assertEquals(BigDecimal.valueOf(100).setScale(6), progress.getProductionProgressPercent());
        assertEquals(BigDecimal.valueOf(100).setScale(6), progress.getInspectionProgressPercent());
        org.mockito.Mockito.verify(snapshotMapper).selectListByActiveOrderIdForUpdate(10L);
        org.mockito.Mockito.verify(allocationMapper).selectListByActiveOrderIdForUpdate(10L);
        org.mockito.Mockito.verify(taskMapper).selectEffectiveListByActiveOrderIdForUpdate(10L);
    }

    @Test
    void submittedQuantityOnlyCountsAfterLeaderApproval() {
        var allocation = MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                .routeProcessId(101L).processId(1L).eventId(401L).allocatedQuantity(BigDecimal.TEN).build();
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshotWithOutputMaterials(101L, 10, 501L)));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(allocation));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(301L, 901L)));
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(List.of(401L))).thenReturn(List.of(
                productionSubmit(401L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":10}]}")));

        assertEquals(new BigDecimal("0.000000"), port.read(20L, order()).getProductionProgressPercent());
        allocation.setReviewId(1401L);
        var review = MesProcessPoolSubmissionReviewDO.builder().id(1401L).eventId(401L)
                .leaderType("PRODUCTION").reviewedAt(java.time.LocalDateTime.now())
                .reviewSignatureId(51L).reviewSignatureUserId(20L).reviewSignatureSnapshotJson("{}")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_REJECTED).build();
        when(reviewMapper.selectListByIdsForUpdate(List.of(1401L))).thenReturn(List.of(review));
        assertEquals(false, port.read(20L, order()).isDoubleComplete());
        review.setReviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED);
        assertEquals(true, port.read(20L, order()).isDoubleComplete());
        review.setLeaderType("PQC");
        assertEquals(false, port.read(20L, order()).isDoubleComplete());
        review.setLeaderType("PRODUCTION").setReviewSignatureId(null);
        assertEquals(false, port.read(20L, order()).isDoubleComplete());
        review.setReviewSignatureId(51L);
        review.setEventId(999L);
        assertEquals(false, port.read(20L, order()).isDoubleComplete());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"50,5.000000", "100,10.000000", "200,10.000000"})
    void completionGateUsesSamePartialProgressAcrossTenProcesses(String quantity, String expected) {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(java.util.stream.LongStream.rangeClosed(101, 110)
                        .mapToObj(id -> snapshotWithOutputMaterials(id, 100, 501L)).toList());
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(401L).reviewId(1401L)
                        .allocatedQuantity(new BigDecimal(quantity)).build()));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(301L, 901L)));
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(List.of(401L))).thenReturn(List.of(
                productionSubmit(401L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":" + quantity + "}]}")));
        var result = port.read(20L, order());
        assertEquals(new BigDecimal(expected), result.getProductionProgressPercent());
        assertEquals(false, result.isDoubleComplete());
    }

    @Test
    void nearCompleteProductionCannotRoundUpToHundred() {
        var ratios = new java.util.ArrayList<BigDecimal>(java.util.Collections.nCopies(9, BigDecimal.ONE));
        ratios.add(MesOutputMaterialProgressCalculator.processCompletionRatio(
                new BigDecimal("99.999999"), new BigDecimal("100")));
        var percent = MesOutputMaterialProgressCalculator.productionProgressPercent(ratios);
        assertEquals(new BigDecimal("99.999999"), percent);
        assertEquals(false, new MesTeamLeaderActiveOrderCompletionProgress()
                .setProductionProgressPercent(percent).setInspectionProgressPercent(new BigDecimal("100"))
                .isDoubleComplete());
        assertEquals(new BigDecimal("100.000000"), MesOutputMaterialProgressCalculator.productionProgressPercent(
                java.util.Collections.nCopies(10, BigDecimal.ONE)));
    }

    @Test
    void incompleteProductionCannotPassGate() {
        MesProcessPoolActiveOrderDO order = order();
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshotWithOutputMaterials(101L, 10, 501L)));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(401L).reviewId(1401L).allocatedQuantity(BigDecimal.ONE).build()));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder().id(301L).activeOrderId(10L).workOrderId(30L)
                        .routeId(40L).routeVersionId(41L).qaProcessId(901L).regulationVersionId(9902L)
                        .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED).build()));
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(
                productionSubmit(401L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":1}]}")));

        assertEquals(false, port.read(20L, order).isDoubleComplete());
    }

    @Test
    void splitOutputMaterialsDoNotAccumulateAsProcessProgress() {
        MesProcessPoolActiveOrderDO order = order();
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshotWithOutputMaterials(101L, 100, 501L, 502L)));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(401L).reviewId(1401L)
                        .allocatedQuantity(BigDecimal.valueOf(50)).build(),
                MesProcessPoolReportAllocationDO.builder().id(202L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(402L).reviewId(1402L)
                        .allocatedQuantity(BigDecimal.valueOf(50)).build()));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(301L, 101L)));
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(
                productionSubmit(401L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":50},"
                        + "{\"materialId\":502,\"outputQuantity\":0}]}"),
                productionSubmit(402L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":0},"
                        + "{\"materialId\":502,\"outputQuantity\":50}]}")));

        MesTeamLeaderActiveOrderCompletionProgress progress = port.read(20L, order);

        assertEquals(new BigDecimal("50.000000"), progress.getProductionProgressPercent());
        assertEquals(BigDecimal.valueOf(100).setScale(6), progress.getInspectionProgressPercent());
    }

    @Test
    void allOutputMaterialsMustReachTargetBeforeProcessIsComplete() {
        MesProcessPoolActiveOrderDO order = order();
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshotWithOutputMaterials(101L, 100, 501L, 502L)));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(401L).reviewId(1401L)
                        .allocatedQuantity(BigDecimal.valueOf(100)).build(),
                MesProcessPoolReportAllocationDO.builder().id(202L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(402L).reviewId(1402L)
                        .allocatedQuantity(BigDecimal.valueOf(100)).build()), List.of(
                MesProcessPoolReportAllocationDO.builder().id(203L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(403L).reviewId(1403L)
                        .allocatedQuantity(BigDecimal.valueOf(100)).build(),
                MesProcessPoolReportAllocationDO.builder().id(204L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(404L).reviewId(1404L)
                        .allocatedQuantity(BigDecimal.valueOf(100)).build()));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(301L, 101L)));
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(
                productionSubmit(401L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":60},{\"materialId\":502,\"outputQuantity\":0}]}").setReportOutputQuantity(BigDecimal.valueOf(100)),
                productionSubmit(402L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":0},{\"materialId\":502,\"outputQuantity\":100}]}").setReportOutputQuantity(BigDecimal.valueOf(100))));

        assertEquals(new BigDecimal("60.000000"), port.read(20L, order).getProductionProgressPercent());

        when(eventMapper.selectProductionSubmitsByIdsForUpdate(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(
                productionSubmit(403L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100},{\"materialId\":502,\"outputQuantity\":0}]}").setReportOutputQuantity(BigDecimal.valueOf(100)),
                productionSubmit(404L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":0},{\"materialId\":502,\"outputQuantity\":100}]}").setReportOutputQuantity(BigDecimal.valueOf(100))));

        assertEquals(BigDecimal.valueOf(100).setScale(6), port.read(20L, order).getProductionProgressPercent());
    }
    @Test
    void pqcTasksMustUseFrozenQaIdentityWithoutProductionIdentity() {
        MesProcessPoolActiveOrderDO order = order();
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                snapshotWithOutputMaterials(101L, 10, 501L), snapshotWithOutputMaterials(102L, 10, 501L)));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(401L).reviewId(1401L).allocatedQuantity(BigDecimal.TEN).build(),
                MesProcessPoolReportAllocationDO.builder().id(202L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(102L).processId(1L).eventId(402L).reviewId(1402L).allocatedQuantity(BigDecimal.TEN).build()));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                task(301L, 101L), task(302L, 999L).setQaProcessId(null)));
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(
                productionSubmit(401L, 101L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":10}]}"),
                productionSubmit(402L, 102L, "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":10}]}")));

        assertThrows(RuntimeException.class, () -> port.read(20L, order));
    }

    @Test
    void allocatedSourceOrderEventCanCompleteTheTargetOrder() {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(List.of(snapshotWithOutputMaterials(101L, 60, 501L)));
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder().id(201L).activeOrderId(10L).workOrderId(30L)
                        .routeProcessId(101L).processId(1L).eventId(401L).reviewId(1401L)
                        .allocatedQuantity(BigDecimal.valueOf(60)).build()));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(301L, 101L)));
        var source = productionSubmit(401L, 101L,
                "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100}]}").setWorkOrderId(29L);
        org.mockito.Mockito.lenient().when(eventMapper.selectProductionSubmitsByIdsForUpdate(List.of(401L)))
                .thenReturn(List.of(source));

        assertEquals(BigDecimal.valueOf(100).setScale(6), port.read(20L, order()).getProductionProgressPercent());
        assertEquals(29L, source.getWorkOrderId());
    }

    @Test
    void missingFormalSnapshotFailsFast() {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(anyLong())).thenReturn(List.of());
        assertThrows(RuntimeException.class, () -> port.read(20L, order()));
    }

    @Test
    void twentyOneConfirmedQaStagesReachHundredWithoutProductionMultiplication() {
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L))
                .thenReturn(java.util.stream.LongStream.rangeClosed(101, 115)
                        .mapToObj(id -> snapshotWithOutputMaterials(id, 10, 501L)).toList());
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(List.of());
        var tasks = java.util.stream.IntStream.range(0, 21)
                .mapToObj(i -> task(300L + i, 900L + i / 3)).toList();
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(tasks);
        tasks.get(20).setTaskStatus("SUBMITTED");
        var incomplete = port.read(20L, order());
        org.junit.jupiter.api.Assertions.assertTrue(incomplete.getInspectionProgressPercent().compareTo(BigDecimal.valueOf(100)) < 0);
        tasks.get(20).setTaskStatus("CONFIRMED");
        var result = port.read(20L, order());
        assertEquals(BigDecimal.valueOf(100).setScale(6), result.getInspectionProgressPercent());
        org.junit.jupiter.api.Assertions.assertFalse(result.isDoubleComplete());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"13,92.307692", "15,93.333333"})
    void orderListSelectionRecalculatesApprovedQuantityAndRemovesZeroException(int processCount, String beforePercent) {
        var snapshots = java.util.stream.LongStream.range(101, 101 + processCount)
                .mapToObj(id -> snapshotWithOutputMaterials(id, 100, 501L)).toList();
        var clean = snapshots.get(0).setProcessNameSnapshot("清洁工序");
        var config = com.alibaba.fastjson.JSON.parseObject("""
                {"routeProcessId":101,"processId":1,"inputMaterialIds":[],"outputMaterialIds":[501,502],
                 "outputMaterialQuantityFactors":{"501":2,"502":1}}
                """);
        clean.setProductionConfigSnapshotJson(config.toJSONString());
        var allocations = snapshots.stream().map(p -> MesProcessPoolReportAllocationDO.builder()
                .id(p.getRouteProcessId() + 100).activeOrderId(10L).workOrderId(30L)
                .routeProcessId(p.getRouteProcessId()).processId(1L).eventId(p.getRouteProcessId() + 300)
                .reviewId(p.getRouteProcessId() + 1300).allocatedQuantity(new BigDecimal("100")).build()).toList();
        var events = snapshots.stream().map(p -> productionSubmit(p.getRouteProcessId() + 300, p.getRouteProcessId(),
                p == clean ? "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":200},{\"materialId\":502,\"outputQuantity\":0}]}"
                        : "{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100}]}")
                .setReportOutputQuantity(new BigDecimal("100"))).toList();
        var completion = zeroRecord(701L).setCompletionStatus("IN_PROGRESS");
        when(snapshotMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(snapshots);
        when(allocationMapper.selectListByActiveOrderIdForUpdate(10L)).thenReturn(allocations);
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(org.mockito.ArgumentMatchers.anyList())).thenReturn(events);
        when(completionMapper.selectListByWorkOrderIdsForUpdate(List.of(30L))).thenReturn(List.of(completion));
        when(taskMapper.selectEffectiveListByActiveOrderIdForUpdate(10L)).thenReturn(List.of(task(301L, 901L)));
        var before = port.read(20L, order());
        assertEquals(new BigDecimal(beforePercent), before.getProductionProgressPercent());
        assertEquals(1, before.getOrderExceptions().size());
        org.junit.jupiter.api.Assertions.assertFalse(before.isDoubleComplete());

        var rule = com.alibaba.fastjson.JSON.parseObject(config.toJSONString());
        rule.put("outputMaterialGroups", com.alibaba.fastjson.JSON.parseArray("[{\"mode\":\"ORDER_LIST\",\"materialIds\":[501,502]}]"));
        cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups.freeze(rule, config, 41L, 30L, "清洁工序",
                new java.util.LinkedHashMap<>(), null,
                ids -> List.of(cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO.builder().id(501L).code("30").build(),
                        cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO.builder().id(502L).code("40").build()),
                () -> List.of(cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO.builder()
                        .workOrderId(30L).sourceBillNo("BOM-1").childMaterialId(501L).childMaterialCode("30")
                        .requiredQuantity(new BigDecimal("200")).build()));
        config.put("outputRuleRecalculated", true);
        clean.setProductionConfigSnapshotJson(config.toJSONString())
                .setProductionConfigSnapshotSha256(MesDeviceSelectionSnapshotCodec.sha256(config.toJSONString()));
        var completionService = new MesTeamLeaderOrderProcessCompletionService(allocationMapper,
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper.class),
                completionMapper, org.mockito.Mockito.mock(MesTeamLeaderOrderProcessTargetService.class), snapshotMapper,
                eventMapper, org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper.class));
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(30L, 101L, 1L)).thenReturn(completion);
        when(completionMapper.updateById(completion)).thenReturn(1);
        completionService.recalculateApprovedOutput(order(), clean, events, allocations);
        var after = port.read(20L, order());
        assertEquals(new BigDecimal("100.000000"), completion.getConfirmedQuantity());
        assertEquals("COMPLETED", completion.getCompletionStatus());
        assertEquals(new BigDecimal("100.000000"), after.getProductionProgressPercent());
        assertEquals(List.of(), after.getOrderExceptions());
        org.junit.jupiter.api.Assertions.assertTrue(after.isDoubleComplete());
        assertEquals(0, com.alibaba.fastjson.JSON.parseObject(events.get(0).getRawPayload())
                .getJSONArray("materialDetails").getJSONObject(1).getBigDecimal("outputQuantity").signum());
    }

    private MesProcessPoolActiveOrderDO order() {
        return MesProcessPoolActiveOrderDO.builder().id(10L).leaderUserId(20L).workOrderId(30L)
                .routeId(40L).routeVersionId(41L).activeStatus("ACTIVE").version(2).build();
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO snapshot(Long routeProcessId, int target) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder().id(101L).activeOrderId(10L).workOrderId(30L)
                .routeId(40L).routeVersionId(41L).routeProcessId(routeProcessId).processId(1L)
                .erpFixedQuantitySnapshot(BigDecimal.valueOf(target)).productionQuantityFactorSnapshot(BigDecimal.ONE)
                .plannedQuantitySnapshot(BigDecimal.valueOf(target)).build();
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO snapshotWithOutputMaterials(
            Long routeProcessId, int target, Long... materialIds) {
        var config = new com.alibaba.fastjson.JSONObject();
        config.put("outputMaterialIds", materialIds);
        config.put("outputMaterialQuantityFactors", java.util.Arrays.stream(materialIds)
                .collect(java.util.stream.Collectors.toMap(String::valueOf, id -> BigDecimal.ONE)));
        return snapshot(routeProcessId, target).setProductionConfigSnapshotJson(config.toJSONString());
    }

    private MesPqcInspectionTaskDO task(Long id, Long routeProcessId) {
        return MesPqcInspectionTaskDO.builder().id(id).activeOrderId(10L).workOrderId(30L)
                .routeId(40L).routeVersionId(41L).qaProcessId(routeProcessId).regulationVersionId(9902L)
                .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED).build();
    }

    private MesProProcessPoolEventDO productionSubmit(Long id, Long routeProcessId, String rawPayload) {
        return MesProProcessPoolEventDO.builder()
                .id(id)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .workOrderId(30L)
                .routeId(40L)
                .routeProcessId(routeProcessId)
                .processId(1L)
                .rawPayload(rawPayload)
                .reportOutputQuantity(com.alibaba.fastjson.JSON.parseObject(rawPayload).getJSONArray("materialDetails")
                        .stream().map(detail -> ((com.alibaba.fastjson.JSONObject) detail).getBigDecimal("outputQuantity"))
                        .max(BigDecimal::compareTo).orElseThrow())
                .build();
    }
}
