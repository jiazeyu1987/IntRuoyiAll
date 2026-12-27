package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.json.databind.NumberSerializer;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDefectReasonDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDefectReasonMapper;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.Map;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionSignatureIdentityReader;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesFrontlineReturnCorrectionServiceTest {
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void correctionReadsVerifiedOriginalV1UnitsOnly() {
        var f = new Fixture();
        f.event.setRouteProcessId(301L);
        f.event.setProcessId(302L);
        f.event.setRawPayload("""
                {"activeOrderId":413,"activeOrderProcess":{"activeOrderId":413,"routeProcessId":301,
                "processId":302,"activeOrderProcessSnapshotId":303},"materialDetails":[{"materialId":501}]}
                """);
        String config = "{\"outputMaterialIds\":[501]}";
        var snapshot = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO()
                .setId(303L).setActiveOrderId(413L).setRouteId(920001L).setWorkOrderId(990274L)
                .setRouteProcessId(301L).setProcessId(302L).setRouteVersionId(1L)
                .setProductionConfigSnapshotJson(config).setProductionConfigMigrationSource("ROUTE_VERSION")
                .setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(config))
                .setOutputV1LastEventId(120L);
        snapshot.setTenantId(1L);
        var mapper = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper.class);
        when(mapper.selectById(303L)).thenReturn(snapshot);
        var resolver = new MesProcessPoolProductionOutputQuantityResolver();
        org.springframework.test.util.ReflectionTestUtils.setField(resolver, "snapshotMapper", mapper);
        assertEquals(java.util.Map.of(501L, java.math.BigDecimal.ONE), resolver.requireOutputMaterialFactors(f.event));
        snapshot.setProductionConfigSnapshotSha256("changed");
        assertThrows(ServiceException.class, () -> resolver.requireOutputMaterialFactors(f.event));
        snapshot.setOutputV1LastEventId(null);
        assertThrows(ServiceException.class, () -> resolver.requireOutputMaterialFactors(f.event));
    }

    @Test void ownSystemSignerCanCorrectExactRejectedRound() {
        Fixture f = new Fixture();
        var context = f.service.requireOwnReturned(176L, 413L, 91L, 0L, 342L, "PRODUCTION");
        assertEquals(91L, context.review().getId());
        assertEquals(413L, context.activeOrderId());
        assertEquals("1900000000000000001", context.returnTaskId());
        verify(f.productionEvidence).isValidForEvent(f.event);
        verify(f.handoff).findOwnReturn(176L, 91L, 342L);
        verifyNoInteractions(f.pqcReader);
        var ordered=inOrder(f.activeOrders,f.events,f.reviews,f.revisions);
        ordered.verify(f.activeOrders).selectByIdForUpdate(413L);
        ordered.verify(f.events).selectByIdForUpdate(176L);
        ordered.verify(f.reviews).selectLatestByEventIdForUpdate(176L);
        ordered.verify(f.revisions).selectListByEventIdForUpdate(176L);
    }

    @Test void detailAcquiresTheWriterLedgerBeforeAnyActiveOrEventRowLock() {
        Fixture f=new Fixture();
        f.event.setSignatureUserId(343L);
        assertThrows(ServiceException.class,()->f.service.getOwnReturned(176L,413L,91L,0L,342L,"PRODUCTION"));
        var ordered=inOrder(f.audit,f.activeOrders,f.events);
        ordered.verify(f.audit).acquireLedgerLock();
        ordered.verify(f.activeOrders).selectByIdForUpdate(413L);
        ordered.verify(f.events).selectByIdForUpdate(176L);
        verify(f.handoff,never()).completeReturnAndScheduleReview(anyLong(),anyLong(),anyLong(),anyLong());
    }

    @Test void listAcquiresTheWriterLedgerBeforePendingTaskReadAndRowLocks() {
        Fixture f=new Fixture();
        f.event.setSignatureUserId(343L);
        var pending=new MesActiveOrderHandoffTaskDO().setId(1900000000000000001L)
                .setActiveOrderId(413L).setWorkOrderId(990274L).setSourceType("PROCESS_POOL_EVENT")
                .setSourceId(176L).setRoundId(91L);
        when(f.handoff.listOwnReturnTasks(342L,"PRODUCTION")).thenReturn(List.of(pending));
        assertThrows(ServiceException.class,()->f.service.listOwnReturned(342L,"PRODUCTION"));
        var ordered=inOrder(f.audit,f.handoff,f.activeOrders,f.events);
        ordered.verify(f.audit).acquireLedgerLock();
        ordered.verify(f.handoff).listOwnReturnTasks(342L,"PRODUCTION");
        ordered.verify(f.activeOrders).selectByIdForUpdate(413L);
        ordered.verify(f.events).selectByIdForUpdate(176L);
        verify(f.handoff,never()).completeReturnAndScheduleReview(anyLong(),anyLong(),anyLong(),anyLong());
    }

    @Test void failedLedgerCannotAcquireBusinessRowLocksOrReadAFalseSuccess() {
        Fixture f=new Fixture();
        doThrow(new IllegalStateException("ledger unavailable")).when(f.audit).acquireLedgerLock();
        assertThrows(IllegalStateException.class,()->f.service.listOwnReturned(342L,"PRODUCTION"));
        assertThrows(IllegalStateException.class,()->f.service.getOwnReturned(176L,413L,91L,0L,342L,"PRODUCTION"));
        verifyNoInteractions(f.activeOrders,f.events,f.handoff);
    }

    @ParameterizedTest @ValueSource(strings={"otherSigner","employeeDomain","tenant","eventType",
            "oldCycle","wrongCycle","businessClosed","latestApproved","wrongReview","reviewTenant",
            "reviewType","sourceSignature","sourceDomain","sourceActor","simulated","staleRevision"})
    void invalidOwnershipOrRoundIsRejectedBeforeHandoffCompletion(String defect) {
        Fixture f = new Fixture();
        Long cycle = 413L, review = 91L, revision = 0L;
        switch (defect) {
            case "otherSigner" -> f.event.setSignatureUserId(343L);
            case "employeeDomain" -> f.event.setRawPayload("{\"activeOrderId\":413,\"signatureIdentityDomain\":\"MES_EMPLOYEE_PROFILE\"}");
            case "tenant" -> f.event.setTenantId(2L);
            case "eventType" -> f.event.setEventType("PQC_INSPECTION");
            case "oldCycle" -> f.active.setActiveStatus("REMOVED");
            case "wrongCycle" -> cycle = 414L;
            case "businessClosed" -> f.active.setBusinessStatus("RELEASED");
            case "latestApproved" -> f.review.setReviewStatus("APPROVED");
            case "wrongReview" -> review = 90L;
            case "reviewTenant" -> f.review.setTenantId(2L);
            case "reviewType" -> f.review.setLeaderType("PQC");
            case "sourceSignature" -> when(f.productionEvidence.isValidForEvent(f.event)).thenReturn(false);
            case "sourceDomain" -> f.evidence = evidence("MES_EMPLOYEE_PROFILE",342L);
            case "sourceActor" -> f.evidence = evidence("SYSTEM_USER",343L);
            case "simulated" -> f.event.setSimulated(true);
            case "staleRevision" -> revision = 99L;
            default -> throw new IllegalArgumentException(defect);
        }
        Long requestCycle=cycle, requestReview=review, requestRevision=revision;
        assertThrows(ServiceException.class, () -> f.service.requireOwnReturned(
                176L,requestCycle,requestReview,requestRevision,342L,"PRODUCTION"));
        verify(f.handoff, never()).completeReturnAndScheduleReview(anyLong(),anyLong(),anyLong(),anyLong());
    }

    @Test void releasedOrderAndFrozenWorkOrderFailBeforeCorrection() {
        Fixture released=new Fixture();
        when(released.releaseState.findReleasedActiveOrderIdsForUpdate(List.of(413L))).thenReturn(Set.of(413L));
        assertThrows(ServiceException.class,()->released.service.requireOwnReturned(176L,413L,91L,0L,342L,"PRODUCTION"));
        Fixture frozen=new Fixture();
        doThrow(new IllegalStateException("frozen")).when(frozen.nonconformance)
                .ensureWorkOrderNotFrozen(990274L,"本人退回更正");
        assertThrows(IllegalStateException.class,()->frozen.service.requireOwnReturned(176L,413L,91L,0L,342L,"PRODUCTION"));
    }

    @Test void missingRealReturnTaskDoesNotBecomeNavigationOnlySuccess() {
        Fixture f=new Fixture();
        when(f.handoff.findOwnReturn(176L,91L,342L)).thenThrow(new IllegalStateException("return task missing"));
        assertThrows(IllegalStateException.class,()->f.service.requireOwnReturned(176L,413L,91L,0L,342L,"PRODUCTION"));
    }

    @ParameterizedTest @ValueSource(strings={"missing","missingId","tenant","cycle","workOrder"})
    void returnTaskMustMatchTheLockedOriginalContext(String defect) {
        Fixture f=new Fixture();
        var pending=new MesActiveOrderHandoffTaskDO().setId(1900000000000000001L).setActiveOrderId(413L).setWorkOrderId(990274L);
        pending.setTenantId(1L);
        if("missingId".equals(defect))pending.setId(null);
        if("tenant".equals(defect))pending.setTenantId(2L);
        if("cycle".equals(defect))pending.setActiveOrderId(412L);
        if("workOrder".equals(defect))pending.setWorkOrderId(990275L);
        when(f.handoff.findOwnReturn(176L,91L,342L)).thenReturn("missing".equals(defect)?null:pending);
        assertThrows(ServiceException.class,()->f.service.requireOwnReturned(176L,413L,91L,0L,342L,"PRODUCTION"));
    }

    @Test void pqcOwnReturnRequiresTheFormalBoundTaskAndPqcSourceSignature() {
        Fixture f=new Fixture();
        f.event.setEventType("PQC_INSPECTION").setFeedbackSourceType("MES_PQC_INSPECTION_TASK")
                .setFeedbackSourceId(51L).setQaProcessId(61L);
        f.review.setLeaderType("PQC");
        f.evidence=evidence("SYSTEM_USER",342L,"PQC_SUBMIT");
        var task=MesPqcInspectionTaskDO.builder().id(51L).activeOrderId(413L).workOrderId(990274L)
                .routeId(920001L).qaProcessId(61L).submittedEventId(176L).build();task.setTenantId(1L);
        when(f.tasks.selectByIdForUpdate(51L)).thenReturn(task);
        when(f.pqcReader.read(11L,176L,413L,"PQC_SUBMIT")).thenReturn(new MesTeamLeaderActiveOrderDetail.SignatureDetail());
        assertEquals(91L,f.service.requireOwnReturned(176L,413L,91L,0L,342L,"PQC").review().getId());
        verifyNoInteractions(f.productionEvidence);
        task.setActiveOrderId(412L);
        assertThrows(ServiceException.class,()->f.service.requireOwnReturned(176L,413L,91L,0L,342L,"PQC"));
    }

    @ParameterizedTest @ValueSource(strings={"frozenMinimum","stricterActual"})
    void returnedPqcDetailPreservesDifferentPerItemSampleCounts(String sampling) {
        Fixture f = pqcDetailFixture();
        int a = "stricterActual".equals(sampling) ? 3 : 2;
        int b = "stricterActual".equals(sampling) ? 6 : 5;
        var task = f.tasks.selectByIdForUpdate(51L).setActualInspectionQuantity(b);
        when(f.pieces.selectListByTaskIdForUpdate(51L)).thenReturn(pqcPieces(a,b));
        var detail = f.service.getOwnReturned(176L,413L,91L,0L,342L,"PQC");
        assertEquals(b, detail.pqc().actualInspectionQuantity());
        assertEquals(List.of(a,b),detail.pqc().items().stream().map(i->i.sampleValues().size()).toList());
        assertEquals(1,detail.pqc().scrapQuantity());
        assertEquals(task.getInspectionItemPlanJson(),"{\"A\":2,\"B\":5}");
        verify(f.handoff,never()).completeReturnAndScheduleReview(anyLong(),anyLong(),anyLong(),anyLong());
    }

    @ParameterizedTest @ValueSource(strings={"belowMinimum","missingItem","extraItem","wrongMaximum","duplicateSample","sampleGap"})
    void returnedPqcDetailRejectsIncompleteOrInconsistentSamples(String defect) {
        Fixture f = pqcDetailFixture();
        var samples = new java.util.ArrayList<>(pqcPieces(2,5));
        switch(defect) {
            case "belowMinimum" -> samples.remove(0);
            case "missingItem" -> samples.removeIf(p->"A".equals(p.getItemCode()));
            case "extraItem" -> samples.add(pqcPiece("C",1));
            case "wrongMaximum" -> f.tasks.selectByIdForUpdate(51L).setActualInspectionQuantity(6);
            case "duplicateSample" -> samples.get(1).setSampleNo(1);
            case "sampleGap" -> samples.get(1).setSampleNo(3);
            default -> throw new IllegalArgumentException(defect);
        }
        when(f.pieces.selectListByTaskIdForUpdate(51L)).thenReturn(samples);
        assertThrows(ServiceException.class,()->f.service.getOwnReturned(176L,413L,91L,0L,342L,"PQC"));
        verify(f.handoff,never()).completeReturnAndScheduleReview(anyLong(),anyLong(),anyLong(),anyLong());
    }

    @Test void ownMaterialReturnIncludesFrozenFactorsOutsideSignedFields() throws Exception {
        Fixture f = new Fixture();
        long routeProcessId = 2121333283992751767L;
        long snapshotId = 2121333283992751768L;
        long spring = Long.MAX_VALUE;
        var writer = new ObjectMapper().registerModule(new SimpleModule().addSerializer(Long.class, NumberSerializer.INSTANCE));
        var process = Map.of("activeOrderId", 413L, "routeProcessId", routeProcessId, "processId", 61L,
                "activeOrderProcessSnapshotId", snapshotId);
        var raw = writer.writeValueAsString(Map.of("activeOrderId", 413L, "activeOrderProcess", process,
                "signatureIdentityDomain", "SYSTEM_USER", "outputQuantity", 17, "lossDetails", List.of(),
                "materialDetails", List.of(
                        Map.of("materialId", spring, "materialName", "弹簧", "outputQuantity", 17, "lossQuantity", 0),
                        Map.of("materialId", 7L, "materialName", "杠杆", "outputQuantity", 17, "lossQuantity", 0))));
        assertTrue(JsonUtils.parseTree(raw).at("/activeOrderProcess/routeProcessId").isTextual());
        f.event.setRouteProcessId(routeProcessId).setProcessId(61L).setRawPayload(raw);
        var snapshot = new MesProcessPoolActiveOrderProcessSnapshotDO().setId(snapshotId).setActiveOrderId(413L)
                .setRouteId(920001L).setWorkOrderId(990274L).setRouteVersionId(1L)
                .setRouteProcessId(routeProcessId).setProcessId(61L)
                .setProductionConfigSnapshotJson(writer.writeValueAsString(Map.of("outputMaterialIds", List.of(7L, spring),
                        "outputMaterialQuantityFactors", Map.of("7", 2, Long.toString(spring), 1))));
        snapshot.setTenantId(1L);
        var snapshots = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
        when(snapshots.selectById(snapshotId)).thenReturn(snapshot);
        var resolver = new MesProcessPoolProductionOutputQuantityResolver();
        ReflectionTestUtils.setField(resolver, "snapshotMapper", snapshots);
        var orders = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper.class);
        var order = cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder()
                .id(990274L).code("RETURN-MATERIAL").build();
        order.setTenantId(1L);
        when(orders.selectById(990274L)).thenReturn(order);
        var processes = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper.class);
        when(processes.selectById(61L)).thenReturn(cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO.builder()
                .id(61L).name("粗洗").build());
        org.springframework.test.util.ReflectionTestUtils.setField(f.service, "workOrders", orders);
        org.springframework.test.util.ReflectionTestUtils.setField(f.service, "processes", processes);
        org.springframework.test.util.ReflectionTestUtils.setField(f.service, "outputQuantities", resolver);
        var reasons = mock(MesProcessPoolDefectReasonMapper.class);
        when(reasons.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(
                MesProcessPoolDefectReasonDO.builder().id(12L).reasonType("LOSS").reasonCode("S1").reasonName("划伤")
                        .routeProcessId(routeProcessId).enabled(true).build()));
        ReflectionTestUtils.setField(f.service, "defectReasons", reasons);
        f.review.setLeaderUserId(341L);
        var users = mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
        var reviewer = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        reviewer.setId(341L);
        reviewer.setTenantId(1L);
        reviewer.setNickname("张组长");
        when(users.getUser(341L)).thenReturn(reviewer);
        org.springframework.test.util.ReflectionTestUtils.setField(f.service, "adminUserApi", users);
        var detail = f.service.getOwnReturned(176L, 413L, 91L, 0L, 342L, "PRODUCTION");
        assertEquals("张组长", detail.rejectedByName());
        reviewer.setTenantId(2L);
        assertThrows(ServiceException.class, () -> f.service.getOwnReturned(176L, 413L, 91L, 0L, 342L, "PRODUCTION"));
        assertEquals(Map.of(spring, BigDecimal.ONE, 7L, BigDecimal.valueOf(2)), detail.outputMaterialFactors());
        assertEquals(spring, detail.production().materialDetails().get(0).getMaterialId());
        assertEquals(List.of(12L, -1L), detail.newMaterialLossReasons().stream()
                .map(MesFrontlineDefectReasonOption::reasonId).toList());
        assertTrue(detail.productionDisplayNames().lossReasons().isEmpty());
        var command = new MesProcessPoolProductionReportCorrectionCommand().setOutputQuantity(BigDecimal.valueOf(17))
                .setMaterialDetails(detail.production().materialDetails());
        var loss = new MesProcessPoolProductionReportCorrectionCommand.LossDetailCommand()
                .setReasonId(12L).setQuantity(BigDecimal.ONE);
        command.setLossDetails(List.of(loss));
        command.getMaterialDetails().get(0).setLossQuantity(BigDecimal.ONE).setLossDetails(List.of(loss));
        f.service.validateProductionCorrection(f.event, command);
        assertEquals(raw, f.event.getRawPayload());
        command.getMaterialDetails().get(0).setMaterialId(spring - 1);
        assertThrows(ServiceException.class, () -> f.service.validateProductionCorrection(f.event, command));
        command.getMaterialDetails().get(0).setMaterialId(7L);
        assertThrows(ServiceException.class, () -> f.service.validateProductionCorrection(f.event, command));
        command.setMaterialDetails(List.of());
        assertThrows(ServiceException.class, () -> f.service.validateProductionCorrection(f.event, command));
        snapshot.setTenantId(2L);
        assertThrows(ServiceException.class, () -> resolver.requireOutputMaterialFactors(f.event));
        snapshot.setTenantId(1L);
        snapshot.setRouteProcessId(routeProcessId + 1);
        assertThrows(ServiceException.class, () -> resolver.requireOutputMaterialFactors(f.event));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "true", "{}", "[]", "0", "-1", "1.0", "1e0", "9223372036854775808",
            "\"\"", "\" 1\"", "\"1 \"", "\"01\"", "\"+1\"", "\"-1\"", "\"0\"", "\"1.0\"", "\"1e0\"",
            "\"9223372036854775808\"", "\"2121333283992751768\""})
    void invalidOrAdjacentRouteIdentityStopsBeforeSnapshotLookup(String rawId) {
        var f = new Fixture();
        f.event.setRouteProcessId(2121333283992751767L).setProcessId(61L).setRawPayload("""
                {"activeOrderId":413,"activeOrderProcess":{"activeOrderId":413,"processId":61,
                 "routeProcessId":%s,"activeOrderProcessSnapshotId":303},"materialDetails":[{"materialId":7}]}
                """.formatted(rawId));
        var snapshots = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
        var resolver = new MesProcessPoolProductionOutputQuantityResolver();
        ReflectionTestUtils.setField(resolver, "snapshotMapper", snapshots);
        var failure = assertThrows(ServiceException.class, () -> resolver.requireOutputMaterialFactors(f.event));
        String expected = rawId.contains("2121333283992751768") ? "identity" : "routeProcessId";
        assertTrue(failure.getMessage().contains("rawPayload.activeOrderProcess." + expected));
        verifyNoInteractions(snapshots);
    }

    @Test void noMaterialReturnDoesNotRequireOutputConfiguration() {
        var f = new Fixture();
        var command = new MesProcessPoolProductionReportCorrectionCommand().setMaterialDetails(List.of());
        assertDoesNotThrow(() -> f.service.validateProductionCorrection(f.event, command));
    }

    @Test void productionDisplayUsesTheFormalEventNamesWithoutChangingSignedPayload() {
        Fixture f = new Fixture();
        String payload = """
                {"materialDetails":[{"materialId":7,"materialName":"记录时的物料","materialCode":"MAT-7",
                  "lossDetails":[{"reasonId":9,"reasonName":"记录时的不良","reasonCode":"LOSS-9"}],
                  "selectedDevice":{"deviceId":12,"deviceName":"记录时的设备","deviceCode":"DEV-12"},
                  "deviceParameterReadings":[{"deviceId":12,"parameterCode":"TEMP","parameterName":"记录时的温度"}]}],
                 "lossDetails":[{"reasonId":-1,"reasonName":"其他损耗","reasonCode":"SYSTEM_OTHER_LOSS"}],
                 "selectedDevices":[{"deviceId":13,"deviceName":"主设备","deviceCode":"DEV-13"}],
                 "deviceParameterReadings":[{"deviceId":13,"parameterCode":"PRESS","parameterName":"压力"}]}
                """;
        f.event.setRawPayload(payload);
        var display = f.service.productionDisplayNames(f.event);
        assertEquals("记录时的物料", display.materials().get("7").name());
        assertEquals("MAT-7", display.materials().get("7").code());
        assertEquals("记录时的不良", display.lossReasons().get("9").name());
        assertEquals("其他损耗", display.lossReasons().get("-1").name());
        assertEquals("记录时的设备", display.devices().get("12").name());
        assertEquals("主设备", display.devices().get("13").name());
        assertEquals("记录时的温度", display.parameters().get("12:TEMP").name());
        assertEquals("压力", display.parameters().get("13:PRESS").name());
        assertEquals(payload, f.event.getRawPayload());
        verifyNoInteractions(f.events, f.activeOrders, f.handoff);
    }

    @Test void missingHistoricalNamesRemainMissingRatherThanBeingInferredFromIdsOrCurrentData() {
        Fixture f = new Fixture();
        f.event.setRawPayload("""
                {"materialDetails":[{"materialId":7,"lossDetails":[{"reasonId":9}],
                  "deviceParameterReadings":[{"deviceId":12,"parameterCode":"TEMP"}]}]}
                """);
        var display = f.service.productionDisplayNames(f.event);
        assertNull(display.materials().get("7").name());
        assertNull(display.lossReasons().get("9").name());
        assertNull(display.devices().get("12").name());
        assertNull(display.parameters().get("12:TEMP").name());
        assertEquals("TEMP", display.parameters().get("12:TEMP").code());
        verifyNoInteractions(f.events, f.activeOrders, f.handoff);
    }

    private static Fixture pqcDetailFixture() {
        Fixture f=new Fixture();
        f.event.setEventType("PQC_INSPECTION").setFeedbackSourceType("MES_PQC_INSPECTION_TASK")
                .setFeedbackSourceId(51L).setQaProcessId(61L).setRawPayload("{\"activeOrderId\":413,\"scrapQuantity\":1}");
        f.review.setLeaderType("PQC");f.evidence=evidence("SYSTEM_USER",342L,"PQC_SUBMIT");
        var task=MesPqcInspectionTaskDO.builder().id(51L).activeOrderId(413L).workOrderId(990274L)
                .routeId(920001L).qaProcessId(61L).submittedEventId(176L).inspectionType("FIRST")
                .plannedInspectionQuantity(5).actualInspectionQuantity(5).inspectionItemPlanJson("{\"A\":2,\"B\":5}").build();
        task.setTenantId(1L);when(f.tasks.selectByIdForUpdate(51L)).thenReturn(task);
        when(f.pqcReader.read(11L,176L,413L,"PQC_SUBMIT")).thenReturn(new MesTeamLeaderActiveOrderDetail.SignatureDetail());
        var orders=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper.class);
        var order=cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder().id(990274L).code("RETURN-PQC-TEST").build();order.setTenantId(1L);
        when(orders.selectById(990274L)).thenReturn(order);
        var processes=mock(cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper.class);
        var process=cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO.builder().id(61L).processName("首检工序").build();process.setTenantId(1L);
        when(processes.selectById(61L)).thenReturn(process);
        org.springframework.test.util.ReflectionTestUtils.setField(f.service,"workOrders",orders);
        org.springframework.test.util.ReflectionTestUtils.setField(f.service,"qaProcesses",processes);
        return f;
    }

    private static List<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO> pqcPieces(int a,int b) {
        var result=new java.util.ArrayList<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO>();
        for(int i=1;i<=a;i++)result.add(pqcPiece("A",i));
        for(int i=1;i<=b;i++)result.add(pqcPiece("B",i));
        return result;
    }

    private static cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO pqcPiece(String code,int number) {
        var piece=cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO.builder()
                .taskId(51L).itemCode(code).itemName(code).resultType("BOOLEAN").sampleNo(number).measuredValue("合格").build();
        piece.setTenantId(1L);return piece;
    }

    static ElectronicSignatureEvidenceDTO evidence(String domain,Long actor) {
        return evidence(domain,actor,"PRODUCTION_SUBMIT");
    }
    static ElectronicSignatureEvidenceDTO evidence(String domain,Long actor,String action) {
        String subject = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(
                176L, action, null, null, null, null, null, null, null,
                "PRODUCTION_SUBMIT".equals(action) ? "MES_PRO_PROCESS_POOL_EVENT" : "MES_PQC_INSPECTION_TASK",
                "PRODUCTION_SUBMIT".equals(action) ? 176L : 51L, "提交来源", action, null, null, null, null);
        String version = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject);
        var body = (com.fasterxml.jackson.databind.node.ObjectNode) cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(
                cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(subject, action, "reason"));
        var identity = body.putObject("signatureIdentity");
        identity.put("domain", domain).put("tenantId", 1L).put("signerId", actor).put("operatorId", 342L);
        String canonical = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(body);
        return new ElectronicSignatureEvidenceDTO(11L,"MES",action,"MES_BATCH_RECORD",
                subject,version,actor,"meaning","提交","reason",LocalDateTime.of(2026, 10, 7, 9, 0),
                "clock", "SYSTEM_USER".equals(domain) ? "SESSION_PLUS_SELECTED_USER_PASSWORD" : "SESSION_PLUS_EMPLOYEE_PROFILE_PASSWORD",
                cn.hutool.crypto.digest.DigestUtil.sha256Hex(canonical),"evidence","SHA-256","v1","v1","VALID",
                null,null,null,null,canonical,null,null,null,"actor","Asia/Shanghai", null, "V1");
    }

    static class Fixture {
        final GxpAuditService audit=mock(GxpAuditService.class);
        final MesProProcessPoolEventMapper events=mock(MesProProcessPoolEventMapper.class);
        final MesProcessPoolActiveOrderMapper activeOrders=mock(MesProcessPoolActiveOrderMapper.class);
        final MesProcessPoolSubmissionReviewMapper reviews=mock(MesProcessPoolSubmissionReviewMapper.class);
        final MesProProcessPoolEventRevisionMapper revisions=mock(MesProProcessPoolEventRevisionMapper.class);
        final MesPqcInspectionTaskMapper tasks=mock(MesPqcInspectionTaskMapper.class);
        final MesPqcInspectionPieceDetailMapper pieces=mock(MesPqcInspectionPieceDetailMapper.class);
        final ElectronicSignatureQueryService signatures=mock(ElectronicSignatureQueryService.class);
        final MesProductionSignatureEvidenceService productionEvidence=mock(MesProductionSignatureEvidenceService.class);
        final MesSubmissionSignatureIdentityReader pqcReader=mock(MesSubmissionSignatureIdentityReader.class);
        final MesProEdhrNonconformanceReviewService nonconformance=mock(MesProEdhrNonconformanceReviewService.class);
        final MesReportAllocationReleaseStateService releaseState=mock(MesReportAllocationReleaseStateService.class);
        final MesActiveOrderHandoffService handoff=mock(MesActiveOrderHandoffService.class);
        final MesProProcessPoolEventDO event=MesProProcessPoolEventDO.builder().id(176L).eventType("PRODUCTION_SUBMIT")
                .workOrderId(990274L).routeId(920001L).signatureUserId(342L).actualEmployeeId(342L)
                .deviceAccountId(342L).signatureId(11L).simulated(false)
                .rawPayload("{\"activeOrderId\":413,\"signatureIdentityDomain\":\"SYSTEM_USER\"}").build();
        final MesProcessPoolActiveOrderDO active=MesProcessPoolActiveOrderDO.builder().id(413L)
                .workOrderId(990274L).routeId(920001L).activeStatus("ACTIVE").businessStatus("ACTIVE").build();
        final MesProcessPoolSubmissionReviewDO review=MesProcessPoolSubmissionReviewDO.builder().id(91L)
                .eventId(176L).leaderType("PRODUCTION").reviewStatus("REJECTED").reviewedAt(LocalDateTime.now()).build();
        ElectronicSignatureEvidenceDTO evidence=evidence("SYSTEM_USER",342L);
        final MesFrontlineReturnCorrectionService service;
        Fixture() {
            TenantContextHolder.setTenantId(1L); event.setTenantId(1L);active.setTenantId(1L);review.setTenantId(1L);
            when(events.selectByIdForUpdate(176L)).thenReturn(event);
            when(activeOrders.selectByIdForUpdate(413L)).thenReturn(active);
            when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(review);
            when(revisions.selectListByEventId(176L)).thenReturn(List.of());
            when(revisions.selectListByEventIdForUpdate(176L)).thenReturn(List.of());
            when(signatures.getById(11L)).thenAnswer(i->evidence);
            when(signatures.verifyEvidence(11L)).thenAnswer(call -> new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO(
                    11L, "VALID", evidence.contentHash(), evidence.contentHash(), evidence.evidenceHash(), evidence.evidenceHash(),
                    "SHA-256", "v1", "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT", "CONSISTENT",
                    "SERVER_CLOCK", "NOT_BOUND", "CONSISTENT", List.of(), LocalDateTime.of(2026, 10, 7, 9, 1), "V1"));
            when(productionEvidence.isValidForEvent(event)).thenReturn(true);
            when(releaseState.findReleasedActiveOrderIdsForUpdate(List.of(413L))).thenReturn(Set.of());
            var pending=new MesActiveOrderHandoffTaskDO().setId(1900000000000000001L).setActiveOrderId(413L).setWorkOrderId(990274L);
            pending.setTenantId(1L);
            when(handoff.findOwnReturn(176L,91L,342L)).thenReturn(pending);
            service=new MesFrontlineReturnCorrectionService(events,activeOrders,reviews,revisions,tasks,pieces,
                    signatures,productionEvidence,pqcReader,nonconformance,releaseState,handoff);
            cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(service, signatures, 1L);
            org.springframework.test.util.ReflectionTestUtils.setField(service,"gxpAuditService",audit);
        }
    }
}
